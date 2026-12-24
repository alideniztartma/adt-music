package com.alideniz.adtmusic.data.cloud

import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.core.SyncMath
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.platform.getSharedPreferences
import com.alideniz.adtmusic.playback.Player
import com.alideniz.adtmusic.playback.PlayerUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Süren birlikte dinleme oturumu. [hosting]: şarkıları ben mi seçiyorum.
 * [guest]: dinletirken arkadaşın durumu — "waiting" (davet gitti), "joined", "declined", "left".
 */
@Immutable
data class LiveSession(
    val pair: String,
    val friendUid: String,
    val friendName: String,
    val hosting: Boolean,
    val guest: String = "waiting",
)

/**
 * Birlikte dinleme (sunucusuz), Android sürümüyle aynı kurallar:
 * - Dinleten, şarkı/durdur/sar değişikliğini anında Firestore'a yazar; 8 sn'de bir de "buradayım" der.
 * - Dinleyen, değişiklikten sonra 0,7 sn'de, sakinken 1,5 sn'de bir bakar. (Telefondaki anlık sinyal burada yok.)
 * - Küçük kaymalar hız %4'e kadar oynatılarak duyulmadan kapanır, yalnızca büyük kaymada sarılır (SyncMath).
 *   Yükleme ve sarma payı ölçülerek öğrenilir.
 * - Dinleten sıradaki şarkıyı da yazar: dinleyen onu önceden hazırlar ve şarkı bitince aynı anda geçer.
 * - Dinleyen "sıradaki olarak çal / sıraya ekle" derse şarkı dinletenin sırasına eklenir.
 */
class ListenTogether(private val app: AppContainer) {

    private val _session = MutableStateFlow<LiveSession?>(null)
    val session: StateFlow<LiveSession?> = _session.asStateFlow()

    /** Arkadaşımın çaldığını dinliyorum: sırayı o yönetir (otomatik radyo karışmasın). */
    val following: Boolean get() = _session.value?.hosting == false

    private val prefs by lazy { app.context.getSharedPreferences("adt_listen") }

    /**
     * Senkron ince ayarı (ms, -400..400). Bluetooth hoparlör gibi ses gecikmesi farklarında elle düzeltme:
     * artı = sende biraz daha ileriden çalar.
     */
    var fineTuneMs: Long
        get() = prefs.getLong("fine_ms", 0L)
        set(v) { prefs.edit().putLong("fine_ms", v.coerceIn(-400L, 400L)).apply() }

    private var job: Job? = null
    /** Önceki oturumun kapanışı (yeni oturum bunun bitmesini bekler; eski silme yeni belgeyi silmesin). */
    private var ending: Job? = null

    // ------------------------------------------------------------ arkadaşın sırasına şarkı ekleme

    /** Dinlerken gönderdiğim son istekler (belge baştan yazıldığı için hep birlikte gider). */
    private var myAsks: List<Social.Ask> = emptyList()
    /** Dinletirken en son sıraya aldığım isteğin zamanı. */
    private var lastAskTaken = 0L
    /** Dinletenin sürümü (0: henüz bilinmiyor ya da eski). */
    private var hostProto = 0

    /** Dinletene "buradayım" (şarkı istekleriyle). */
    private suspend fun sayHere(pair: String) = app.social.writeGuest(pair, "joined", myAsks)

    /**
     * Arkadaşımı dinlerken bir şarkıyı sıraya eklemek istedim: benim sırama değil onunkine eklensin.
     * Dinlemiyorsam false döner ve şarkı her zamanki gibi kendi sırama eklenir.
     */
    fun offerToHost(songs: List<Song>, next: Boolean): Boolean {
        val s = _session.value ?: return false
        if (s.hosting || songs.isEmpty()) return false
        if (hostProto < 2) {
            app.toast("${s.friendName} uygulamayı güncelleyince sırasına şarkı ekleyebilirsin")
            return true
        }
        val picked = songs.take(MAX_ASKS)
        val from = maxOf(CloudClock.now(), (myAsks.lastOrNull()?.at ?: 0L) + 1)
        myAsks = (myAsks + picked.mapIndexed { i, x -> Social.Ask(x, from + i, next) }).takeLast(MAX_ASKS)
        app.appScope.launch {
            runCatching { sayHere(s.pair) }
                .onSuccess { app.toast(if (picked.size == 1) "${s.friendName} ile ortak sıraya eklendi: ${picked[0].title}" else "${picked.size} şarkı ortak sıraya eklendi") }
                .onFailure { app.toast("Şarkı gönderilemedi, bağlantını kontrol et") }
        }
        return true
    }

    /** Arkadaşın istediği yeni şarkıları kendi sırama al. */
    private fun takeAsks(asks: List<Social.Ask>, friendName: String) {
        val fresh = asks.filter { it.at > lastAskTaken }.sortedBy { it.at }
        if (fresh.isEmpty()) return
        lastAskTaken = fresh.last().at
        val (next, later) = fresh.partition { it.next }
        // Hepsi "sıradaki" olsun ama kendi aralarında seçildikleri düzende çalsın
        next.asReversed().forEach { app.player.playNext(it.song, quiet = true) }
        if (later.isNotEmpty()) app.player.addToQueue(later.map { it.song }, quiet = true)
        app.toast(if (fresh.size == 1) "$friendName sıraya ekledi: ${fresh[0].song.title}" else "$friendName sıraya ${fresh.size} şarkı ekledi")
    }

    // ------------------------------------------------------------ dinletme

    /** Gerçekten ses geliyor mu (yeni şarkı yüklenirken hayır: arkadaş boşa ileri gitmesin). */
    private fun sounding(st: PlayerUiState) = st.isPlaying && !app.player.loading

    private fun sigOf(st: PlayerUiState) = "${st.current?.id}|${sounding(st)}|${st.speed}|${st.semitones}|${nextOf(st)?.id}"

    /** Dinletende gerçekten sırada olan şarkı ("tekrarla: bir" açıksa aynı şarkı döner, sıradaki yoktur). */
    private fun nextOf(st: PlayerUiState): Song? =
        if (st.repeatMode == Player.REPEAT_MODE_ONE) null else st.queue.getOrNull(st.index + 1)

    fun startHosting(pair: String, friendUid: String, friendName: String) {
        stop(silent = true)
        val me = app.account.uid ?: return
        _session.value = LiveSession(pair, friendUid, friendName, hosting = true)
        val startedAt = CloudClock.now()
        lastAskTaken = startedAt
        job = app.appScope.launch {
            ending?.join()
            runCatching { app.social.clearGuest(pair) }
            var lastSig = ""
            var lastWrite = 0L
            var lastPos = 0L
            var lastPlaying = false
            var lastJumps = app.player.jumps.value
            var lastGuestRead = 0L
            // Sarınca/şarkı değişince ses birkaç yüz ms geç başlar: biraz sonra gerçek konumu bir kez daha yaz
            var confirmAt = 0L
            while (isActive) {
                val now = System.currentTimeMillis() // yerel süre ölçümü (sunucu saati düzeltmesinden etkilenmesin)
                // Arkadaş katıldı mı / reddetti mi / ayrıldı mı / şarkı istedi mi? (~2,8 sn'de bir)
                if (now - lastGuestRead > 2_800) {
                    lastGuestRead = now
                    val read = runCatching { app.social.readGuest(pair) }
                    val g = read.getOrNull()
                    val status = when {
                        read.isFailure -> _session.value?.guest ?: "waiting" // internet anlık koptu: bildiğimiz durum sürsün
                        g == null || g.at < startedAt -> "waiting"
                        g.status == "joined" && CloudClock.now() - g.at > 60_000 -> "left" // kalp atışı kesildi
                        else -> g.status
                    }
                    if (g != null && g.at >= startedAt) takeAsks(g.asks, friendName)
                    val cur = _session.value
                    if (cur != null && cur.hosting && cur.guest != status) {
                        _session.value = cur.copy(guest = status)
                        when (status) {
                            "joined" -> app.toast("$friendName katıldı! Artık birlikte dinliyorsunuz")
                            "declined" -> app.toast("$friendName davetini reddetti")
                            "left" -> app.toast("$friendName ayrıldı")
                        }
                    }
                }
                val st = app.player.state.value
                val pos = app.player.positionMs()
                val sig = sigOf(st)
                val jumps = app.player.jumps.value
                // Sarma (seek) algıla: oynatıcı sıçrama bildirdiyse ya da konum beklenenden 1 sn'den fazla saptıysa
                val expected = if (lastPlaying) lastPos + ((now - lastWrite) * st.speed).toLong() else lastPos
                // Tamponlanırken konum durur; bunu her an "sarma" sanıp sürekli yazmasın (en sık 2,5 sn'de bir)
                val confirm = confirmAt in 1..now
                if (confirm) confirmAt = 0L
                val drifted = (abs(pos - expected) > 1000 && now - lastWrite > 2500) || (confirm && abs(pos - expected) > 60)
                val important = sig != lastSig || jumps != lastJumps
                if (important || drifted || now - lastWrite > 8_000) {
                    // Konum ve zaman aynı anda alınır; yazmanın sürdüğü süre yanlışlıkla "sarma" sanılmaz
                    val at = CloudClock.now()
                    val localAt = System.currentTimeMillis()
                    val p = app.player.positionMs()
                    val playing = sounding(st)
                    val ok = runCatching {
                        app.social.writeLive(pair, LiveState(me, st.current, p, playing, at, st.speed, st.semitones, next = nextOf(st)))
                    }.isSuccess
                    if (ok) {
                        if (important) confirmAt = localAt + 1_500
                        lastWrite = localAt; lastSig = sig; lastPos = p; lastPlaying = playing; lastJumps = jumps
                    } else {
                        delay(700) // bağlantı yok: boşa dönme
                    }
                }
                // Bir şey değişene (şarkı, durdur/oynat, sarma) ya da 0,7 sn geçene kadar bekle
                val sig0 = sigOf(app.player.state.value)
                val j0 = app.player.jumps.value
                withTimeoutOrNull(700) {
                    combine(app.player.state, app.player.jumps) { s, j -> sigOf(s) != sig0 || j != j0 }.first { it }
                }
            }
        }
    }

    // ------------------------------------------------------------ dinleme

    fun join(pair: String, friendUid: String, friendName: String) {
        stop(silent = true)
        myAsks = emptyList()
        hostProto = 0
        learn = Learn.NONE
        _session.value = LiveSession(pair, friendUid, friendName, hosting = false, guest = "joined")
        // Kendi hız/ton ayarımı sakla; oturum bitince geri koy (oturumda kalıcı ayara hiç yazılmaz)
        val st0 = app.player.state.value
        savedSpeed = st0.speed to st0.semitones
        job = app.appScope.launch {
            runCatching { sayHere(pair) }
            var misses = 0
            var lastOk = System.currentTimeMillis()
            var beat = System.currentTimeMillis()
            var fastUntil = System.currentTimeMillis() + 10_000
            var lastSong: String? = null
            var lastPlaying: Boolean? = null
            while (isActive) {
                val now = System.currentTimeMillis()
                if (now - beat > 20_000) {
                    beat = now
                    runCatching { sayHere(pair) } // dinletene "hâlâ buradayım"
                }
                val res = runCatching { app.social.readLive(pair) }
                val live = res.getOrNull()
                var loading = false
                if (res.isFailure) {
                    // İnternet anlık koptu: oturumu bitirme; 45 sn boyunca hiç okunamazsa bitir
                    if (now - lastOk > 45_000) { endAsGuest("Bağlantı koptu, birlikte dinleme bitti"); break }
                } else if (live == null || !live.alive) {
                    lastOk = now
                    if (++misses >= 4) { endAsGuest("$friendName dinletmeyi bitirdi ya da bağlantısı koptu"); break }
                } else {
                    lastOk = now
                    misses = 0
                    hostProto = live.proto
                    // Şarkı ya da durdur/oynat değiştiyse bir süre sık bak (geçiş akıcı olsun)
                    if (live.song?.id != lastSong || live.playing != lastPlaying) fastUntil = now + 8_000
                    // Dinleten yeni şarkıyı yüklüyor (henüz çalmıyor): biz de yükleyelim, çalmaya başlayınca hemen görelim
                    loading = !live.playing && now < fastUntil
                    lastSong = live.song?.id
                    lastPlaying = live.playing
                    apply(live)
                }
                delay(if (loading) 450L else if (now < fastUntil) 700L else 1_500L)
            }
        }
    }

    /** Dinleyen tarafta oturum kendiliğinden bitince: hız/ton geri gelsin, davet bir daha çıkmasın. */
    private fun endAsGuest(message: String) {
        val s = _session.value
        _session.value = null
        restoreSpeed()
        if (s != null) app.social.dismissInvite(s.pair)
        app.toast(message)
    }

    private fun restoreSpeed() {
        savedSpeed?.let { (sp, se) -> app.player.setSpeedAndPitch(sp, se) }
        savedSpeed = null
    }

    private companion object {
        /** Tek seferde en çok kaç şarkı gönderilir (belge küçük kalsın). */
        const val MAX_ASKS = 12
    }

    /** İlk ölçümden ne öğrenilecek: yükleme payı, sarma payı ya da hiçbiri (yalnızca fark kapatılır). */
    private enum class Learn { NONE, LOAD, SEEK, CHECK }

    private var lastSeek = 0L
    private var lastPlayAtId: String? = null
    private var savedSpeed: Pair<Float, Float>? = null
    private var learn = Learn.NONE
    /** Bu şarkı/sarma için ilk ölçümdeki fark bir kez sarılarak kapatıldı mı. */
    private var corrected = false
    /** Yeni şarkı açılırken ne kadar ileriden başlatılsın (ölçerek öğrenilir, bu bilgisayara özel). */
    private var loadLead: Long
        get() = prefs.getLong("load_lead", 1_200L)
        set(v) { prefs.edit().putLong("load_lead", v).apply() }
    /** Sararken ne kadar ileri hedeflensin (ölçerek öğrenilir). */
    private var seekLead = 400L

    private fun apply(live: LiveState) {
        val song = live.song ?: return
        val st = app.player.state.value
        val now = System.currentTimeMillis()
        val target = live.expectedPosition() + fineTuneMs
        // Şarkı bitti ve sıradakine ben önce geçtim: dinleten de birazdan geçecek, geri dönme
        if (live.playing && SyncMath.wentAhead(st.current?.id, song.id, live.next?.id, app.player.positionMs())) return
        if (st.current?.id != song.id) {
            // Az önce bu şarkıyı açtıysak oynatıcının durumu henüz gelmemiş olabilir: baştan yükletme
            if (lastPlayAtId == song.id && now - lastSeek < 3_000) return
            lastPlayAtId = song.id
            corrected = false
            app.player.setSyncRate(live.speed, live.semitones)
            app.player.playAt(song, (target + if (live.playing) loadLead else 0).coerceAtLeast(0))
            if (!live.playing) app.player.pause() // dinleten duraklatmışsa (ya da yüklüyorsa) yeni şarkı çalmasın
            lastSeek = now
            learn = if (live.playing) Learn.LOAD else Learn.NONE
            return
        }
        if (live.playing && !app.player.wantsPlay) {
            app.player.resume()
            // Duraklatılmış (önceden yüklenmiş) şarkı çalmaya başlıyor: ilk ölçümde fark varsa kapansın.
            // Buradaki gecikme haberin geç gelmesindendir; sarma payı sanılıp öğrenilirse sonraki sarmalar ileri kaçar.
            learn = Learn.CHECK
            corrected = false
            lastSeek = now
        }
        if (!live.playing && app.player.wantsPlay) app.player.pause()
        if (live.proto >= 2) app.player.setSyncNext(live.next)

        val drift = app.player.positionMs() - target
        val ready = sounding(st) && !st.isBuffering
        // Sarmadan/yüklemeden sonraki ilk düzgün ölçüm: payı öğren (bir sonraki sefer daha isabetli olsun)
        if (learn != Learn.NONE && live.playing && ready && now - lastSeek > 1_500) {
            if (abs(drift) < 4_000) {
                if (learn == Learn.LOAD) loadLead = SyncMath.learnLead(loadLead, drift, 0, 5_000)
                else if (learn == Learn.SEEK) seekLead = SyncMath.learnLead(seekLead, drift, 0, 2_500)
            }
            learn = Learn.NONE
            if (SyncMath.needsFirstFix(drift, corrected)) {
                corrected = true
                app.player.setSyncRate(live.speed, live.semitones)
                app.player.seekTo((target + seekLead).coerceAtLeast(0))
                lastSeek = now
                learn = Learn.SEEK
                return
            }
        }
        when (val fix = SyncMath.decide(drift, live.playing, live.playing && !ready, now - lastSeek)) {
            SyncMath.Fix.Seek -> {
                app.player.setSyncRate(live.speed, live.semitones)
                app.player.seekTo((target + if (live.playing) seekLead else 0).coerceAtLeast(0))
                lastSeek = now
                corrected = false
                learn = if (live.playing) Learn.SEEK else Learn.NONE
            }
            is SyncMath.Fix.Nudge -> app.player.setSyncRate(live.speed, live.semitones, fix.factor)
        }
    }

    /** Daveti reddet: dinletenin ekranında "reddetti" görünür, davet bir daha çıkmaz. */
    fun decline(pair: String) {
        app.social.dismissInvite(pair)
        app.appScope.launch { runCatching { app.social.writeGuest(pair, "declined") } }
    }

    fun stop(silent: Boolean = false) {
        val s = _session.value
        job?.cancel()
        job = null
        _session.value = null
        if (s != null && s.hosting) ending = app.appScope.launch { runCatching { app.social.endLive(s.pair) } }
        if (s != null && !s.hosting) {
            app.appScope.launch { runCatching { app.social.writeGuest(s.pair, "left") } }
            app.social.dismissInvite(s.pair)
            restoreSpeed()
        }
        if (s != null && !silent) app.toast("Birlikte dinleme bitti")
    }
}
