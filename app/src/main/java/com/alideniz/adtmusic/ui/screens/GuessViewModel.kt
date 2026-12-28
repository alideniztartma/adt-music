package com.alideniz.adtmusic.ui.screens

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.core.GuessGame
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.playback.DlState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/** Soruların seçildiği yer: dinledikleri, beğendikleri, bir listesi… */
class GuessSource(val key: String, val label: String, val songs: List<Song>, val count: Int)

class GuessAnswer(val round: GuessGame.Round, val picked: GuessGame.Track?, val elapsedMs: Long, val points: Int) {
    val correct: Boolean get() = picked?.id == round.answer.id
}

/** "Şarkıyı tahmin et" oyununun gidişi. Ekran dönse de sürer; sayfadan çıkınca müzik geri gelir. */
class GuessViewModel(private val app: AppContainer) : ViewModel() {
    enum class Phase { SETUP, LOADING, LISTEN, ANSWERED, RESULT }

    var phase by mutableStateOf(Phase.SETUP)
        private set
    /** null: kaynaklar henüz okunuyor. */
    var sources by mutableStateOf<List<GuessSource>?>(null)
        private set
    var selected by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
        private set
    var round by mutableStateOf<GuessGame.Round?>(null)
        private set
    /** Parça duyulmaya başladı mı; başlamadan süre işlemez, yanıt alınmaz. */
    var heard by mutableStateOf(false)
        private set
    /** Sürenin başladığı an ([SystemClock.elapsedRealtime]); duraklatınca ileri kayar. */
    var startedAt by mutableLongStateOf(0L)
        private set
    var paused by mutableStateOf(false)
        private set
    val answers = mutableStateListOf<GuessAnswer>()
    var total by mutableIntStateOf(GuessGame.ROUNDS)
        private set
    /** Son oyun rekor kırdı mı. */
    var record by mutableStateOf(false)
        private set

    val score: Int get() = answers.sumOf { it.points }
    val streak: Int get() = answers.reversed().takeWhile { it.correct }.size
    val best: Int get() = app.settings.guessBest.value

    private val sound = app.guessSound()
    private var songs: Map<String, Song> = emptyMap()
    private val queue = ArrayDeque<GuessGame.Round>()
    private val asked = HashSet<String>()
    private var timer: Job? = null
    private var pausedAt = 0L
    private var failures = 0
    private var resumeMusic = false

    init {
        sound.onHeard = ::onHeard
        sound.onFailed = ::onFailed
        refresh()
        viewModelScope.launch {
            // Trendler internetten gelir: öbür kaynaklar onu beklemesin
            var before: Boolean? = null
            app.network.online.collect { on -> if (before != null && before != on && phase == Phase.SETUP) refresh(); before = on }
        }
    }

    fun songOf(t: GuessGame.Track): Song? = songs[t.id]

    fun refresh() {
        viewModelScope.launch {
            val online = app.network.online.value
            suspend fun source(key: String, label: String, all: List<Song>): GuessSource? {
                val usable = withContext(Dispatchers.IO) {
                    app.notWanted.filter(all).filter { online || app.media.isFullyCached(it.id) }.take(POOL)
                }
                val count = GuessGame.pool(usable.map { it.track() }).size
                return if (count >= GuessGame.MIN_SONGS) GuessSource(key, label, usable, count) else null
            }
            val all = app.dao.allSongsOnce()
            val own = listOfNotNull(
                source("heard", "Dinlediklerim", all.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.map { it.toSong() }),
                source("liked", "Beğendiklerim", app.dao.likedSongsOnce().map { it.toSong() }),
                source("down", "İndirdiklerim", app.downloads.states.value.filterValues { it.state == DlState.DONE }.keys.let { ids -> all.filter { it.id in ids } }.map { it.toSong() }),
            ) + app.dao.playlistsOnce().mapNotNull { p -> source("list-${p.id}", p.name, app.dao.playlistSongsOnce(p.id).map { it.toSong() }) }
            show(own)
            if (online) {
                val trend = runCatching { app.youtube.trending() }.getOrDefault(emptyList())
                source("trend", "Trendler", trend)?.let { show(own + it) }
            }
        }
    }

    private fun show(list: List<GuessSource>) {
        sources = list
        if (list.none { it.key == selected }) selected = list.firstOrNull()?.key
    }

    private fun Song.track() = GuessGame.Track(id, title, artist, durationSec)

    // ---------------------------------------------------------------- oyun

    fun start() {
        val source = sources?.firstOrNull { it.key == selected } ?: return
        val rounds = GuessGame.rounds(source.songs.map { it.track() }, Random.Default, asked)
        if (rounds.isEmpty()) return
        // Birlikte dinlerken müzik iki telefonda birden yürür: oyunun sesiyle karışmasın
        if (app.listen.session.value != null) { app.toast("Önce birlikte dinlemeyi bitir, sonra oynayalım"); return }
        if (app.player.state.value.active) { resumeMusic = true; app.player.pause() }
        songs = source.songs.associateBy { it.id }
        answers.clear(); queue.clear(); queue += rounds
        total = minOf(GuessGame.ROUNDS, rounds.size)
        failures = 0; record = false; message = null
        next()
    }

    /** Sıradaki soru; bitince sonuç. */
    fun next() {
        timer?.cancel()
        val r = if (answers.size >= total) null else queue.removeFirstOrNull()
        if (r == null) { finish(); return }
        round = r
        heard = false
        phase = Phase.LISTEN
        // Önce bekçi: hazır parça play() içindeyken "duyuldu" diyebilir, onun kurduğu süre ezilmesin
        if (!paused) watch(r.answer.id)
        sound.play(r.answer.id, r.startMs)
        if (paused) sound.pause()
    }

    /** Parça bir türlü başlamıyorsa başka şarkıya geç. */
    private fun watch(id: String) {
        timer?.cancel()
        timer = viewModelScope.launch { delay(WAIT_MS); onFailed(id) }
    }

    private fun onHeard(id: String) {
        if (phase != Phase.LISTEN || heard || round?.answer?.id != id) return
        failures = 0
        heard = true
        startedAt = SystemClock.elapsedRealtime()
        countDown()
        // Bu parça çalarken sıradaki hazırlansın: sorular arasında bekleme olmaz
        if (answers.size + 1 < total) queue.firstOrNull()?.let { sound.prepare(it.answer.id, it.startMs) }
    }

    private fun countDown() {
        timer?.cancel()
        timer = viewModelScope.launch {
            delay((startedAt + GuessGame.LIMIT_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            answer(null)
        }
    }

    private fun onFailed(id: String) {
        if (round?.answer?.id == id && phase == Phase.LISTEN && !heard) {
            failures++
            if (failures >= 4 || queue.isEmpty()) {
                // Bağlantı kötü: eldeki yanıtlarla bitir, hiç yoksa başa dön
                if (answers.isEmpty()) {
                    timer?.cancel(); sound.stop(); phase = Phase.SETUP
                    message = if (app.network.online.value) "Şarkılar şu an yüklenemiyor. Biraz sonra yeniden dene." else "İnternet yok. İndirdiğin şarkılarla oynayabilirsin."
                } else { total = answers.size; finish() }
            } else next()
            return
        }
        // Hazırlanan parça açılmadı: sırası gelmeden çıkar, yerine sonrakini hazırla
        if (queue.removeAll { it.answer.id == id } && phase != Phase.RESULT) {
            val possible = answers.size + queue.size + if (phase == Phase.LISTEN) 1 else 0
            if (possible < total) total = maxOf(possible, 1)
            if (failures++ < 3) queue.firstOrNull()?.let { sound.prepare(it.answer.id, it.startMs) }
        }
    }

    /** [picked] null: süre doldu. */
    fun answer(picked: GuessGame.Track?) {
        val r = round ?: return
        if (phase != Phase.LISTEN || !heard || paused) return
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        val right = picked?.id == r.answer.id
        answers += GuessAnswer(r, picked, elapsed, GuessGame.points(right, elapsed, streak + 1))
        asked += r.answer.id
        phase = Phase.ANSWERED
        advance()
    }

    private fun advance() {
        timer?.cancel()
        // Yanlışta doğrusunu okumaya biraz daha vakit
        timer = viewModelScope.launch { delay(if (answers.lastOrNull()?.correct == true) 2_200L else 3_200L); next() }
    }

    private fun finish() {
        timer?.cancel()
        sound.stop()
        round = null
        if (answers.isEmpty()) { phase = Phase.SETUP; return }
        val before = best
        record = before > 0 && score > before // ilk oyunda "yeni rekor" demek anlamsız
        if (score > before) app.settings.guessBest.set(score)
        phase = Phase.RESULT
    }

    /** Geri tuşu: oyunun ortasında yanıtlananlarla sonucu gösterir. false: sayfadan çıkılsın. */
    fun back(): Boolean = when (phase) {
        Phase.LISTEN, Phase.ANSWERED -> { total = maxOf(answers.size, 1); finish(); true }
        Phase.RESULT -> { phase = Phase.SETUP; refresh(); true }
        else -> false
    }

    // ---------------------------------------------------------------- ekran arkaya geçince

    fun pause() {
        if (paused) return
        paused = true
        pausedAt = SystemClock.elapsedRealtime()
        timer?.cancel()
        if (phase == Phase.LISTEN || phase == Phase.ANSWERED) sound.pause()
    }

    fun resume() {
        if (!paused) return
        paused = false
        when (phase) {
            Phase.LISTEN -> {
                sound.resume()
                if (heard) { startedAt += SystemClock.elapsedRealtime() - pausedAt; countDown() } else round?.let { watch(it.answer.id) }
            }
            Phase.ANSWERED -> { sound.resume(); advance() }
            else -> {}
        }
    }

    override fun onCleared() {
        sound.onHeard = {}; sound.onFailed = {}
        sound.stop()
        if (resumeMusic) app.player.resume()
    }

    private companion object {
        /** Bir kaynaktan en çok bu kadar şarkı alınır. */
        const val POOL = 300
        const val WAIT_MS = 12_000L
    }
}
