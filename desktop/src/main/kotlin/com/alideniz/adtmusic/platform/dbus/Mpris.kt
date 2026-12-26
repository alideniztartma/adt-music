package com.alideniz.adtmusic.platform.dbus

/** Masaüstünün gördüğü oynatıcı durumu. Süreler milisaniye. */
data class MprisState(
    val playing: Boolean = false,
    val trackId: String? = null,
    val title: String = "",
    val artist: String = "",
    val artUrl: String? = null,
    val url: String? = null,
    val lengthMs: Long = 0,
    val shuffle: Boolean = false,
    /** "None", "Track" ya da "Playlist" */
    val loop: String = "None",
    val volume: Double = 1.0,
    val rate: Double = 1.0,
    val canNext: Boolean = false,
    val canPrevious: Boolean = false,
)

/** Masaüstünden gelen istekler. D-Bus iş parçacığında çağrılır. */
interface MprisControls {
    fun raise()
    fun quit()
    fun playPause()
    fun play()
    fun pause()
    fun next()
    fun previous()
    fun seekBy(ms: Long)
    fun seekTo(ms: Long)
    fun setVolume(v: Double)
    fun setShuffle(on: Boolean)
    fun setLoop(mode: String)
    fun positionMs(): Long
}

/**
 * MPRIS: Linux masaüstünün ortak medya denetimi. Bununla klavyenin medya tuşları pencere arkadayken de çalışır,
 * KDE/GNOME panelinde ve kilit ekranında şarkı görünür, KDE Connect ile telefondan yönetilir.
 */
class Mpris(private val controls: MprisControls) : AutoCloseable {

    private var bus: DBusConnection? = null
    @Volatile private var state = MprisState()

    /** Veriyolu yoksa (Windows, sade oturum) false. */
    fun start(): Boolean {
        val b = DBusConnection.connect(::handle) ?: return false
        bus = b
        // Aynı anda ikinci bir kopya açıksa ad dolu olur: MPRIS böyle durumda sonuna sayı eklenmesini ister
        b.requestName(NAME) { b.requestName("$NAME.instance${ProcessHandle.current().pid()}") }
        return true
    }

    fun update(new: MprisState) {
        val old = state
        if (old == new) return
        state = new
        val b = bus?.takeIf { it.open } ?: return
        val before = playerProps(old)
        val changed = playerProps(new).filter { (k, v) -> before[k] != v && k != "Position" }
        if (changed.isNotEmpty()) runCatching {
            b.signal(PATH, PROPS, "PropertiesChanged", "sa{sv}as", PLAYER, changed, emptyList<String>())
        }
    }

    /** Konum sıçradı (kullanıcı ileri/geri sardı ya da şarkı değişti). */
    fun seeked(ms: Long) {
        bus?.takeIf { it.open }?.let { b -> runCatching { b.signal(PATH, PLAYER, "Seeked", "x", ms * 1000) } }
    }

    override fun close() { bus?.close() }

    private fun rootProps() = mapOf(
        "CanQuit" to Variant("b", true),
        "CanRaise" to Variant("b", true),
        "HasTrackList" to Variant("b", false),
        "Identity" to Variant("s", "ADT Music"),
        "DesktopEntry" to Variant("s", DESKTOP_ENTRY),
        "SupportedUriSchemes" to Variant("as", emptyList<String>()),
        "SupportedMimeTypes" to Variant("as", emptyList<String>()),
    )

    private fun playerProps(s: MprisState): Map<String, Variant> {
        val has = s.trackId != null
        return mapOf(
            "PlaybackStatus" to Variant("s", if (!has) "Stopped" else if (s.playing) "Playing" else "Paused"),
            "LoopStatus" to Variant("s", s.loop),
            "Rate" to Variant("d", s.rate),
            "Shuffle" to Variant("b", s.shuffle),
            "Metadata" to Variant("a{sv}", metadata(s)),
            "Volume" to Variant("d", s.volume),
            "MinimumRate" to Variant("d", s.rate),
            "MaximumRate" to Variant("d", s.rate),
            "CanGoNext" to Variant("b", s.canNext),
            "CanGoPrevious" to Variant("b", s.canPrevious),
            "CanPlay" to Variant("b", has),
            "CanPause" to Variant("b", has),
            "CanSeek" to Variant("b", has && s.lengthMs > 0),
            "CanControl" to Variant("b", true),
        )
    }

    private fun metadata(s: MprisState): Map<String, Variant> = buildMap {
        put("mpris:trackid", Variant("o", trackPath(s.trackId)))
        if (s.trackId == null) return@buildMap
        put("xesam:title", Variant("s", s.title))
        put("xesam:artist", Variant("as", listOf(s.artist)))
        if (s.lengthMs > 0) put("mpris:length", Variant("x", s.lengthMs * 1000))
        s.artUrl?.takeIf { it.isNotBlank() }?.let { put("mpris:artUrl", Variant("s", it)) }
        s.url?.let { put("xesam:url", Variant("s", it)) }
    }

    private fun handle(b: DBusConnection, m: DBusMessage) {
        when (m.iface ?: ifaceOf(m.member)) {
            PROPS -> properties(b, m)
            INTROSPECT -> b.reply(m, "s", if (m.path == PATH) XML else parentXml(m.path.orEmpty()))
            PEER -> if (m.member == "GetMachineId") unknown(b, m) else b.reply(m)
            ROOT -> when (m.member) {
                "Raise" -> { b.reply(m); controls.raise() }
                "Quit" -> { b.reply(m); controls.quit() }
                else -> unknown(b, m)
            }
            PLAYER -> {
                when (m.member) {
                    "PlayPause" -> controls.playPause()
                    "Play" -> controls.play()
                    "Pause", "Stop" -> controls.pause()
                    "Next" -> controls.next()
                    "Previous" -> controls.previous()
                    "Seek" -> controls.seekBy(m.body[0] as Long / 1000)
                    // Şarkı bu arada değiştiyse eski şarkı için gelen istek yok sayılır (MPRIS kuralı)
                    "SetPosition" -> {
                        val ms = m.body[1] as Long / 1000
                        val len = state.lengthMs
                        if (m.body[0] == trackPath(state.trackId) && ms >= 0 && (len <= 0 || ms <= len)) controls.seekTo(ms)
                    }
                    "OpenUri" -> {}
                    else -> return unknown(b, m)
                }
                b.reply(m)
            }
            else -> unknown(b, m)
        }
    }

    private fun properties(b: DBusConnection, m: DBusMessage) {
        val iface = m.body.firstOrNull() as? String
        fun all(): Map<String, Variant>? = when (iface) {
            ROOT -> rootProps()
            PLAYER -> playerProps(state) + ("Position" to Variant("x", controls.positionMs() * 1000))
            else -> null
        }
        when (m.member) {
            "GetAll" -> b.reply(m, "a{sv}", all() ?: emptyMap<String, Variant>())
            "Get" -> all()?.get(m.body[1])?.let { b.reply(m, "v", it) }
                ?: b.error(m, "org.freedesktop.DBus.Error.UnknownProperty", "${m.body[1]} yok")
            "Set" -> {
                val v = (m.body[2] as Variant).value
                when (m.body[1]) {
                    "Volume" -> controls.setVolume((v as Double).coerceIn(0.0, 1.0))
                    "Shuffle" -> controls.setShuffle(v as Boolean)
                    "LoopStatus" -> controls.setLoop(v as String)
                    "Rate" -> {}
                    else -> return b.error(m, "org.freedesktop.DBus.Error.PropertyReadOnly", "${m.body[1]} değiştirilemez")
                }
                b.reply(m)
            }
            else -> unknown(b, m)
        }
    }

    private fun unknown(b: DBusConnection, m: DBusMessage) =
        b.error(m, "org.freedesktop.DBus.Error.UnknownMethod", "${m.iface}.${m.member} yok")

    private fun ifaceOf(member: String?) = when (member) {
        "Get", "GetAll", "Set" -> PROPS
        "Introspect" -> INTROSPECT
        "Ping" -> PEER
        "Raise", "Quit" -> ROOT
        else -> PLAYER
    }

    /** Nesne ağacında gezen araçlar (busctl, d-feet) kökten başlayıp buraya inebilsin. */
    private fun parentXml(path: String): String {
        val prefix = if (path == "/") "/" else "$path/"
        val child = if (PATH.startsWith(prefix)) "<node name=\"${PATH.removePrefix(prefix).substringBefore('/')}\"/>" else ""
        return "<node>$child</node>"
    }

    companion object {
        const val NAME = "org.mpris.MediaPlayer2.adtmusic"
        /** Paketin kurduğu menü girişinin adı: panel, simgeyi buradan bulur. */
        const val DESKTOP_ENTRY = "adt-music-ADT_Music"
        private const val PATH = "/org/mpris/MediaPlayer2"
        private const val ROOT = "org.mpris.MediaPlayer2"
        private const val PLAYER = "org.mpris.MediaPlayer2.Player"
        private const val PROPS = "org.freedesktop.DBus.Properties"
        private const val INTROSPECT = "org.freedesktop.DBus.Introspectable"
        private const val PEER = "org.freedesktop.DBus.Peer"

        /** D-Bus yolunda yalnız harf, rakam ve _ olabilir; video kimliğindeki "-" gibi harfler kodlanır. */
        internal fun trackPath(id: String?): String =
            if (id == null) "/org/mpris/MediaPlayer2/TrackList/NoTrack"
            else "/com/alideniz/adtmusic/sarki/" + id.toByteArray().joinToString("") { b ->
                val ch = b.toInt().toChar()
                if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9') "$ch" else "_%02x".format(b)
            }

        private val XML: String = buildString {
            fun prop(n: String, t: String, w: Boolean = false) = append("<property name=\"$n\" type=\"$t\" access=\"${if (w) "readwrite" else "read"}\"/>")
            fun method(n: String, vararg args: String) =
                append("<method name=\"$n\">" + args.joinToString("") { "<arg direction=\"in\" type=\"$it\"/>" } + "</method>")
            append("<!DOCTYPE node PUBLIC \"-//freedesktop//DTD D-BUS Object Introspection 1.0//EN\" \"http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd\"><node>")
            append("<interface name=\"$INTROSPECT\"><method name=\"Introspect\"><arg direction=\"out\" type=\"s\"/></method></interface>")
            append("<interface name=\"$PROPS\"><method name=\"Get\"><arg direction=\"in\" type=\"s\"/><arg direction=\"in\" type=\"s\"/><arg direction=\"out\" type=\"v\"/></method>")
            append("<method name=\"GetAll\"><arg direction=\"in\" type=\"s\"/><arg direction=\"out\" type=\"a{sv}\"/></method>")
            append("<method name=\"Set\"><arg direction=\"in\" type=\"s\"/><arg direction=\"in\" type=\"s\"/><arg direction=\"in\" type=\"v\"/></method>")
            append("<signal name=\"PropertiesChanged\"><arg type=\"s\"/><arg type=\"a{sv}\"/><arg type=\"as\"/></signal></interface>")
            append("<interface name=\"$ROOT\">")
            method("Raise"); method("Quit")
            listOf("CanQuit", "CanRaise", "HasTrackList").forEach { prop(it, "b") }
            listOf("Identity", "DesktopEntry").forEach { prop(it, "s") }
            listOf("SupportedUriSchemes", "SupportedMimeTypes").forEach { prop(it, "as") }
            append("</interface><interface name=\"$PLAYER\">")
            listOf("Next", "Previous", "Pause", "PlayPause", "Stop", "Play").forEach { method(it) }
            method("Seek", "x"); method("SetPosition", "o", "x"); method("OpenUri", "s")
            append("<signal name=\"Seeked\"><arg type=\"x\"/></signal>")
            prop("PlaybackStatus", "s"); prop("LoopStatus", "s", true); prop("Rate", "d", true); prop("Shuffle", "b", true)
            prop("Metadata", "a{sv}"); prop("Volume", "d", true); prop("Position", "x"); prop("MinimumRate", "d"); prop("MaximumRate", "d")
            listOf("CanGoNext", "CanGoPrevious", "CanPlay", "CanPause", "CanSeek", "CanControl").forEach { prop(it, "b") }
            append("</interface></node>")
        }
    }
}
