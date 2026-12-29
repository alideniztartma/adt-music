package com.alideniz.adtmusic.shots

import com.alideniz.adtmusic.playback.GuessSound

/** Sessiz parça: çalınır çalınmaz "duyulur". [broken] içindekiler açılmaz. */
class SilentGuessSound : GuessSound {
    override var onHeard: (String) -> Unit = {}
    override var onFailed: (String) -> Unit = {}
    val broken = HashSet<String>()
    var allBroken = false
    /** Duyulmayı test kendisi bildirsin. */
    var manual = false
    val log = mutableListOf<String>()
    override fun prepare(id: String, startMs: Long) { log += "hazırla $id"; if (allBroken || id in broken) onFailed(id) }
    override fun play(id: String, startMs: Long) { log += "çal $id"; if (allBroken || id in broken) onFailed(id) else if (!manual) onHeard(id) }
    override fun pause() { log += "dur" }
    override fun resume() { log += "sür" }
    override fun stop() { log += "bitir" }
}
