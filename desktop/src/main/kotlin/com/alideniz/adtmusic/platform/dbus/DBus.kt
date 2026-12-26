package com.alideniz.adtmusic.platform.dbus

import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path

internal const val CALL = 1
internal const val REPLY = 2
internal const val ERROR = 3
internal const val SIGNAL = 4

internal class DBusMessage(
    val type: Int,
    val serial: Int = 0,
    val path: String? = null,
    val iface: String? = null,
    val member: String? = null,
    val destination: String? = null,
    val sender: String? = null,
    val replySerial: Int = 0,
    val errorName: String? = null,
    val noReply: Boolean = false,
    val signature: String = "",
    val body: List<Any> = emptyList(),
) {
    fun encode(serial: Int): ByteArray {
        val b = Wire.Writer()
        Wire.split(signature).zip(body).forEach { (t, v) -> b.write(t, v) }
        val bodyBytes = b.bytes()
        val fields = buildList {
            path?.let { add(listOf(1, Variant("o", it))) }
            iface?.let { add(listOf(2, Variant("s", it))) }
            member?.let { add(listOf(3, Variant("s", it))) }
            errorName?.let { add(listOf(4, Variant("s", it))) }
            if (replySerial != 0) add(listOf(5, Variant("u", replySerial)))
            destination?.let { add(listOf(6, Variant("s", it))) }
            if (signature.isNotEmpty()) add(listOf(8, Variant("g", signature)))
        }
        val w = Wire.Writer()
        w.raw(byteArrayOf('l'.code.toByte(), type.toByte(), if (noReply || type != CALL) 1 else 0, 1))
        w.write("u", bodyBytes.size)
        w.write("u", serial)
        w.write("a(yv)", fields)
        w.pad(8)
        w.raw(bodyBytes)
        return w.bytes()
    }

    companion object {
        /** [read]: istenen sayıda baytı getirir. */
        fun decode(read: (Int) -> ByteArray): DBusMessage {
            val fixed = read(16)
            val order = if (fixed[0] == 'l'.code.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
            val head = ByteBuffer.wrap(fixed).order(order)
            val bodyLen = head.getInt(4)
            val fieldsLen = head.getInt(12)
            if (bodyLen !in 0..MAX || fieldsLen !in 0..MAX) throw IOException("Bozuk D-Bus iletisi")
            val rest = read((fieldsLen + 7) / 8 * 8)
            val r = Wire.Reader(fixed + rest, order)
            repeat(4) { r.read("y") }
            r.read("u"); val serial = (r.read("u") as Long).toInt()
            @Suppress("UNCHECKED_CAST")
            val f = (r.read("a(yv)") as List<List<Any>>).associate { it[0] as Int to (it[1] as Variant).value }
            val sig = f[8] as? String ?: ""
            val body = Wire.Reader(read(bodyLen), order)
            return DBusMessage(
                type = fixed[1].toInt(), serial = serial, noReply = fixed[2].toInt() and 1 != 0,
                path = f[1] as? String, iface = f[2] as? String, member = f[3] as? String, errorName = f[4] as? String,
                replySerial = (f[5] as? Long)?.toInt() ?: 0, destination = f[6] as? String, sender = f[7] as? String,
                signature = sig, body = Wire.split(sig).map { body.read(it) },
            )
        }

        private const val MAX = 16 * 1024 * 1024
    }
}

/**
 * Oturum veriyoluna (session bus) küçük, bağımlılıksız bir bağlantı. Medya tuşları için yeterli:
 * ad alır, gelen çağrıları [onCall]'a verir, sinyal yollar.
 */
internal class DBusConnection private constructor(private val ch: SocketChannel, private val onCall: (DBusConnection, DBusMessage) -> Unit) : AutoCloseable {

    private var serial = 0
    /** Ad dolu çıkarsa yapılacak iş, istek numarasına göre. */
    private val onTaken = java.util.concurrent.ConcurrentHashMap<Int, () -> Unit>()
    @Volatile var open = true
        private set

    @Synchronized
    fun send(m: DBusMessage): Int {
        val s = ++serial
        val buf = ByteBuffer.wrap(m.encode(s))
        while (buf.hasRemaining()) ch.write(buf)
        return s
    }

    fun signal(path: String, iface: String, member: String, signature: String, vararg body: Any) =
        send(DBusMessage(SIGNAL, path = path, iface = iface, member = member, signature = signature, body = body.toList()))

    fun reply(to: DBusMessage, signature: String = "", vararg body: Any) {
        if (!to.noReply) send(DBusMessage(REPLY, destination = to.sender, replySerial = to.serial, signature = signature, body = body.toList()))
    }

    fun error(to: DBusMessage, name: String, text: String) {
        if (!to.noReply) send(DBusMessage(ERROR, destination = to.sender, replySerial = to.serial, errorName = name, signature = "s", body = listOf(text)))
    }

    /** Veriyolunda [name] adını alır; başkası almışsa [taken] çağrılır. */
    @Synchronized
    fun requestName(name: String, taken: () -> Unit = {}) {
        onTaken[serial + 1] = taken
        send(
            DBusMessage(
                CALL, path = "/org/freedesktop/DBus", iface = "org.freedesktop.DBus", member = "RequestName",
                destination = "org.freedesktop.DBus", signature = "su", body = listOf(name, 4), // 4: ad doluysa sıraya girme
            )
        )
    }

    override fun close() {
        open = false
        runCatching { ch.close() }
    }

    private fun read(n: Int): ByteArray {
        val buf = ByteBuffer.allocate(n)
        while (buf.hasRemaining()) if (ch.read(buf) < 0) throw IOException("D-Bus bağlantısı kapandı")
        return buf.array()
    }

    private fun loop() {
        try {
            while (open) {
                val m = DBusMessage.decode(::read)
                if (m.type == REPLY || m.type == ERROR) {
                    onTaken.remove(m.replySerial)?.let { if (m.body.firstOrNull() != 1L) it() }
                    continue
                }
                if (m.type == CALL) runCatching { onCall(this, m) }.onFailure {
                    if (it is IOException) throw it
                    error(m, "org.freedesktop.DBus.Error.Failed", it.message ?: "hata")
                }
            }
        } catch (_: Exception) {
            close()
        }
    }

    private fun line(): String {
        val sb = StringBuilder()
        while (true) {
            val c = read(1)[0].toInt().toChar()
            if (c == '\n') return sb.toString().trimEnd('\r')
            sb.append(c)
            if (sb.length > 4096) throw IOException("D-Bus kimlik doğrulaması")
        }
    }

    private fun authenticate() {
        fun say(s: String) { val b = ByteBuffer.wrap(s.toByteArray()); while (b.hasRemaining()) ch.write(b) }
        val uid = Files.getAttribute(Path.of("/proc/self"), "unix:uid").toString()
        say("\u0000AUTH EXTERNAL " + uid.toByteArray().joinToString("") { "%02x".format(it) } + "\r\n")
        val answer = line()
        if (!answer.startsWith("OK")) throw IOException("D-Bus reddetti: $answer")
        say("BEGIN\r\n")
        send(DBusMessage(CALL, path = "/org/freedesktop/DBus", iface = "org.freedesktop.DBus", member = "Hello", destination = "org.freedesktop.DBus"))
    }

    companion object {
        /** Oturum veriyolunun soket dosyası; yoksa null. */
        fun sessionSocket(env: (String) -> String? = System::getenv): String? =
            env("DBUS_SESSION_BUS_ADDRESS").orEmpty().split(';')
                .filter { it.startsWith("unix:") }
                .firstNotNullOfOrNull { a -> a.removePrefix("unix:").split(',').firstOrNull { it.startsWith("path=") }?.removePrefix("path=") }
                ?.let { java.net.URLDecoder.decode(it.replace("+", "%2B"), Charsets.UTF_8) }
                ?: env("XDG_RUNTIME_DIR")?.let { "$it/bus" }

        fun connect(onCall: (DBusConnection, DBusMessage) -> Unit): DBusConnection? {
            val socket = sessionSocket()?.takeIf { Files.exists(Path.of(it)) } ?: return null
            val ch = SocketChannel.open(StandardProtocolFamily.UNIX)
            return try {
                ch.connect(UnixDomainSocketAddress.of(socket))
                DBusConnection(ch, onCall).also { c ->
                    c.authenticate()
                    Thread({ c.loop() }, "adt-dbus").apply { isDaemon = true }.start()
                }
            } catch (e: Exception) {
                runCatching { ch.close() }
                throw e
            }
        }
    }
}
