package com.alideniz.adtmusic.core

import kotlin.math.abs

/**
 * Birlikte dinlemede dinleyenin konumunu dinletene yaklaştırma kuralları (saf mantık, testli).
 *
 * Eskiden 0,8 sn'yi aşan her kayma sarmayla (seek) kapatılıyordu: ses kısa kısa takılıyordu.
 * Şimdi küçük kaymalar hızı en fazla %4 oynatarak duyulmadan kapanır; yalnızca büyük kaymada sarılır.
 */
object SyncMath {

    /** Bu kadar yakınsa dokunma (ms). */
    const val DEAD_ZONE = 30L
    /** Bundan büyük kayma sarılarak kapatılır (ms). */
    const val HARD = 650L
    /** Hızla kapatılacak kayma için en büyük hız farkı (%4: tonu korunduğu için duyulmaz). */
    const val MAX_NUDGE = 0.04f
    /** Kaymanın kabaca kaç ms'de kapanacağı (yumuşaklık). */
    const val SETTLE_MS = 3_000f
    /** İki sarma arası en az süre: sarmadan sonraki tamponlama yeni sarma sanılmasın. */
    const val SEEK_COOLDOWN = 2_500L

    sealed interface Fix {
        /** Hızı bu çarpanla uygula (1 = normal). */
        data class Nudge(val factor: Float) : Fix
        /** Hedefe sar. */
        data object Seek : Fix
    }

    /**
     * [drift]: dinleyenin konumu eksi olması gereken konum (artı = dinleyen önde).
     * [playing]: dinleten çalıyor mu. [buffering]: dinleyen şu an tamponluyor mu.
     */
    fun decide(drift: Long, playing: Boolean, buffering: Boolean, sinceSeekMs: Long): Fix {
        val d = abs(drift)
        if (!playing) return if (d > 250 && sinceSeekMs > 600) Fix.Seek else Fix.Nudge(1f)
        if (buffering) return Fix.Nudge(1f)
        if (d > HARD) return if (sinceSeekMs > SEEK_COOLDOWN) Fix.Seek else Fix.Nudge(nudgeFor(drift))
        if (d <= DEAD_ZONE) return Fix.Nudge(1f)
        return Fix.Nudge(nudgeFor(drift))
    }

    /** Şarkı açıldıktan ya da sarıldıktan sonraki ilk ölçümde bundan büyük fark bir kez sarılarak kapatılır (ms). */
    const val FIRST_FIX = 220L

    /**
     * Katılınca ya da şarkı yeni açılınca kalan yarım saniyelik farkı hızla kapatmak 10 saniyeyi aşıyordu.
     * İlk ölçümde bir kereliğine sarılır; [corrected] ise (bir kez sarıldıysa) gerisi duyulmadan hızla kapanır.
     */
    fun needsFirstFix(drift: Long, corrected: Boolean): Boolean = !corrected && abs(drift) in (FIRST_FIX + 1)..4_000

    /** Sıradaki şarkıya erken geçilince dinletenin de geçmesi en çok bu kadar beklenir (ms). */
    const val EARLY_MS = 5_000L

    /**
     * Dinleyen, şarkı bitince sıradakine kendiliğinden geçti ama dinletenin haberi henüz gelmedi mi?
     * Öyleyse eski şarkıya geri dönme: dinleten de birazdan aynı şarkıya geçecek, arada boşluk olmasın.
     */
    fun wentAhead(currentId: String?, hostId: String, hostNextId: String?, positionMs: Long): Boolean =
        currentId != null && currentId != hostId && currentId == hostNextId && positionMs < EARLY_MS

    /** Öndeysek yavaşla, gerideysek hızlan; kayma küçüldükçe 1'e yaklaşır (aşmaz). */
    fun nudgeFor(drift: Long): Float =
        (1f - drift / SETTLE_MS).coerceIn(1f - MAX_NUDGE, 1f + MAX_NUDGE)

    /**
     * Sarmadan ya da yeni şarkı açılınca ne kadar ileri hedeflenmeli (yükleme payı), ölçüme göre öğrenilir.
     * [lead]: şimdiki pay, [driftAfter]: o sarmadan sonra ölçülen kayma.
     */
    fun learnLead(lead: Long, driftAfter: Long, min: Long = 0, max: Long = 2_500): Long =
        (lead - driftAfter / 2).coerceIn(min, max)
}
