package com.alideniz.adtmusic.core

/**
 * Kütüphane eşitlemesi için üç yönlü birleştirme.
 *
 * [base]: iki tarafın en son aynı olduğu hâl. Bir öğe [base]'te varken bir tarafta yoksa orada
 * SİLİNMİŞTİR; [base]'te yokken bir tarafta varsa orada EKLENMİŞTİR. [base] bilinmiyorsa (ilk eşitleme)
 * hiçbir şey silinmez, iki taraf toplanır.
 */
object LibraryMerge {

    /** trustRemovals = false: karşı taraf silmeleri taşımayan eski bir sürüm; onda eksik olan silinmiş sayılmaz. */
    data class Result<K>(
        /** Birleşmiş küme. */
        val keep: Set<K>,
        /** Bu cihaza eklenecekler (öbür cihazdan gelen). */
        val addLocal: Set<K>,
        /** Bu cihazdan silinecekler (öbür cihazda silinmiş). */
        val removeLocal: Set<K>,
        /** Buluttaki hâl birleşmiş hâlden farklı: yazmak gerekir. */
        val remoteOutdated: Boolean,
    )

    fun <K> sets(base: Set<K>?, local: Set<K>, remote: Set<K>, trustRemovals: Boolean = true): Result<K> {
        val union = local + remote
        if (base == null) return Result(union, remote - local, emptySet(), union != remote)
        val removedRemotely = (base intersect local) - remote
        val removedLocally = (base intersect remote) - local
        // Güvenlik: buluttan birden çok şey kaybolmuşsa (bozuk/boş belge) toplu silme yapma
        val trusted = trustRemovals && !suspicious(base.size, removedRemotely.size)
        val gone = removedLocally + if (trusted) removedRemotely else emptySet()
        val keep = union - gone
        return Result(
            keep = keep,
            addLocal = keep - local,
            removeLocal = local - keep,
            remoteOutdated = keep != remote,
        )
    }

    /** Tek eşitlemede kütüphanenin yarısından fazlası (ve 10'dan çok öğe) gidiyorsa kuşkulu say. */
    fun suspicious(before: Int, removed: Int): Boolean = removed > 10 && removed * 2 > before

    /**
     * Sıralı liste (çalma listesindeki şarkılar): bu cihazın sırası korunur,
     * öbür cihazda eklenenler sona gelir, orada silinenler çıkar.
     */
    fun <K> ordered(base: List<K>?, local: List<K>, remote: List<K>, trustRemovals: Boolean = true): List<K> {
        val r = sets(base?.toSet(), local.toSet(), remote.toSet(), trustRemovals)
        // Yalnızca öbür cihaz sırayı değiştirdiyse onun sırasını al
        val localUntouched = base != null && base == local
        val lead = if (localUntouched) remote else local
        val tail = if (localUntouched) local else remote
        return (lead + tail).filter { it in r.keep }.distinct()
    }

    /** Tek değer (açıklama gibi): yalnızca bir taraf değiştirdiyse o kazanır, ikisi de değiştirdiyse bu cihaz. */
    fun <V> value(base: V?, local: V, remote: V): V = when {
        local == remote -> local
        base != null && local == base -> remote
        else -> local
    }
}
