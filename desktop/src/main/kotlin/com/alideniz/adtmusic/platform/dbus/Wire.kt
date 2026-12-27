package com.alideniz.adtmusic.platform.dbus

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Türü yanında gelen değer (D-Bus "variant"). */
data class Variant(val sig: String, val value: Any)

/**
 * D-Bus ikili biçimi: değerleri imzasına göre yazar ve okur. Yalnız gereken türler var:
 * y b n q i u x t d s o g v, diziler, sözlükler ve yapılar.
 * Kotlin karşılıkları: sayı → Int/Long/Double, b → Boolean, dizi → List, sözlük → Map, yapı → List.
 */
internal object Wire {

    /** "a{sv}as(ii)" → ["a{sv}", "as", "(ii)"] */
    fun split(sig: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < sig.length) {
            val end = end(sig, i)
            out += sig.substring(i, end)
            i = end
        }
        return out
    }

    private fun end(sig: String, at: Int): Int {
        require(at < sig.length) { "Eksik D-Bus imzası: $sig" }
        return when (val ch = sig[at]) {
            'a' -> end(sig, at + 1)
            '(', '{' -> {
                val close = if (ch == '(') ')' else '}'
                var i = at + 1
                while (i < sig.length && sig[i] != close) i = end(sig, i)
                require(i < sig.length) { "Kapanmayan D-Bus imzası: $sig" }
                i + 1
            }
            else -> at + 1
        }
    }

    fun align(type: Char): Int = when (type) {
        'y', 'g', 'v' -> 1
        'n', 'q' -> 2
        'b', 'i', 'u', 's', 'o', 'a' -> 4
        else -> 8 // x t d ( {
    }

    class Writer {
        private val out = ByteArrayOutputStream()
        val size: Int get() = out.size()
        fun bytes(): ByteArray = out.toByteArray()
        fun pad(n: Int) { while (out.size() % n != 0) out.write(0) }
        fun raw(b: ByteArray) = out.write(b, 0, b.size)

        private fun num(size: Int, v: Long) { pad(size); for (i in 0 until size) out.write((v shr (8 * i)).toInt() and 0xFF) }

        fun write(type: String, v: Any) {
            when (type[0]) {
                'y' -> num(1, (v as Number).toLong())
                'n', 'q' -> num(2, (v as Number).toLong())
                'i', 'u' -> num(4, (v as Number).toLong())
                'x', 't' -> num(8, (v as Number).toLong())
                'd' -> num(8, java.lang.Double.doubleToRawLongBits((v as Number).toDouble()))
                'b' -> num(4, if (v as Boolean) 1 else 0)
                's', 'o' -> { val b = (v as String).toByteArray(); num(4, b.size.toLong()); raw(b); out.write(0) }
                'g' -> { val b = (v as String).toByteArray(); out.write(b.size); raw(b); out.write(0) }
                'v' -> { v as Variant; write("g", v.sig); write(v.sig, v.value) }
                '(' -> { pad(8); split(type.substring(1, type.length - 1)).zip(v as List<*>).forEach { (t, x) -> write(t, x!!) } }
                'a' -> {
                    val el = type.substring(1)
                    // Uzunluk, ilk öğeden önceki hizalama boşluğunu saymaz
                    val inner = Writer()
                    pad(4)
                    val start = out.size() + 4
                    val skew = (align(el[0]) - start % align(el[0])) % align(el[0])
                    val base = start + skew
                    repeat(base % 8) { inner.out.write(0) }
                    if (el[0] == '{') {
                        val (k, x) = split(el.substring(1, el.length - 1))
                        (v as Map<*, *>).forEach { (key, value) -> inner.pad(8); inner.write(k, key!!); inner.write(x, value!!) }
                    } else (v as List<*>).forEach { inner.write(el, it!!) }
                    val data = inner.bytes().drop(base % 8).toByteArray()
                    num(4, data.size.toLong())
                    repeat(skew) { out.write(0) }
                    raw(data)
                }
                else -> error("Desteklenmeyen D-Bus türü: $type")
            }
        }
    }

    /** [buf]'ın 0. baytı 8'e hizalı kabul edilir (ileti ya da gövde başı). */
    class Reader(bytes: ByteArray, order: ByteOrder) {
        private val buf: ByteBuffer = ByteBuffer.wrap(bytes).order(order)
        val position: Int get() = buf.position()
        fun pad(n: Int) { while (buf.position() % n != 0) buf.get() }

        fun read(type: String): Any = when (type[0]) {
            'y' -> buf.get().toInt() and 0xFF
            'n' -> { pad(2); buf.short.toInt() }
            'q' -> { pad(2); buf.short.toInt() and 0xFFFF }
            'i' -> { pad(4); buf.int }
            'u' -> { pad(4); buf.int.toLong() and 0xFFFFFFFFL }
            'x', 't' -> { pad(8); buf.long }
            'd' -> { pad(8); buf.double }
            'b' -> { pad(4); buf.int != 0 }
            's', 'o' -> { pad(4); text(buf.int) }
            'g' -> text(buf.get().toInt() and 0xFF)
            'v' -> { val sig = read("g") as String; Variant(sig, read(sig)) }
            '(' -> { pad(8); split(type.substring(1, type.length - 1)).map { read(it) } }
            'a' -> {
                pad(4)
                val len = buf.int
                val el = type.substring(1)
                pad(align(el[0]))
                val end = buf.position() + len
                require(len >= 0 && end <= buf.limit()) { "Bozuk D-Bus dizisi" }
                if (el[0] == '{') {
                    val (k, x) = split(el.substring(1, el.length - 1))
                    LinkedHashMap<Any, Any>().also { m -> while (buf.position() < end) { pad(8); m[read(k)] = read(x) } }
                } else ArrayList<Any>().also { l -> while (buf.position() < end) l += read(el) }
            }
            else -> error("Desteklenmeyen D-Bus türü: $type")
        }

        private fun text(len: Int): String {
            require(len >= 0 && len < buf.remaining()) { "Bozuk D-Bus metni" }
            val b = ByteArray(len)
            buf.get(b); buf.get() // sondaki sıfır
            return String(b)
        }
    }
}
