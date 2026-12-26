package com.alideniz.adtmusic.core

/** Parmakla sürüklenen sayfaların (oynatıcı, alt paneller) bırakılınca ne yapacağı. Saf hesap, testli. */
object SheetMath {
    /** Bu hızın üstünde (saniyede sayfa boyu) yön, konuma bakılmadan hızdan anlaşılır. */
    const val FLING = 0.9f

    /**
     * Oynatıcı açık mı kalsın? [fraction] 0 kapalı, 1 açık; [velocity] açılma yönünde artı, saniyede oran.
     * Kapatırken az bir çekiş, açarken az bir itiş yeter: geldiği yerin tersine giden küçük hareket kabul edilir.
     */
    fun settlesOpen(fraction: Float, velocity: Float, wasOpen: Boolean): Boolean = when {
        velocity > FLING -> true
        velocity < -FLING -> false
        wasOpen -> fraction > 0.80f
        else -> fraction > 0.22f
    }

    /** Alt panel kapansın mı? [offset] aşağı çekilen mesafe, [height] panel boyu, [velocity] aşağı artı (piksel/sn). */
    fun dismisses(offset: Float, height: Float, velocity: Float): Boolean = when {
        height <= 0f -> false
        velocity > 1_400f -> offset > 0f
        velocity < -700f -> false
        else -> offset > height * 0.32f
    }

    /** Yana kaydırmada direnç: [limit] aşılınca parmağın yalnızca dörtte biri kadar ilerler; sola gitmez. */
    fun rubber(value: Float, delta: Float, limit: Float): Float =
        (value + if (value > limit && delta > 0f) delta * 0.25f else delta).coerceAtLeast(0f)

    /** Sürüklenen satır bırakılırsa kaçıncı sıraya girer. [top] satırın üst kenarı; ilk görünen satır [first], yeri [firstOffset]. */
    fun dropIndex(top: Float, first: Int, firstOffset: Float, row: Float, count: Int): Int =
        if (count <= 0 || row <= 0f) -1
        else (first + kotlin.math.floor((top - firstOffset) / row + 0.5f).toInt()).coerceIn(0, count - 1)

    /** Kenara yaklaşan satır için kendiliğinden kaydırma hızı (piksel/sn); kenara yakınlaştıkça artar. */
    fun edgeScroll(top: Float, row: Float, viewport: Float): Float {
        val zone = row * 0.8f
        val max = row * 16f
        val above = zone - top
        val below = top + row - (viewport - zone)
        return when {
            viewport <= row * 2f -> 0f
            above > 0f -> -max * (above / zone).coerceAtMost(1f)
            below > 0f -> max * (below / zone).coerceAtMost(1f)
            else -> 0f
        }
    }
}
