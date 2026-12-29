package com.alideniz.adtmusic.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Kullanım istatistiği: bu telefonda bir günde biriken, henüz gönderilmemiş sayılar.
 * İçinde kişiyi tanıtan hiçbir şey yok; şarkı, arama, hesap ya da telefon kimliği tutulmaz.
 * Sunucuda da kişi başı kayıt yok: her günün tek bir toplam belgesi var, telefonlar yalnızca onu artırır.
 */
data class UsageDay(
    /** Yerel gün, ör. "2026-12-29". */
    val day: String,
    /** Bir önceki kullanılan günden bu yana geçen gün (1..31). 31: daha uzun ya da ilk kez. Haftalık ve aylık kişi sayısı bundan çıkar. */
    val gap: Int,
    /** Uygulama bugün kuruldu. */
    val fresh: Boolean = false,
    /** Bu gün "1 kişi" diye gönderildi mi. */
    val counted: Boolean = false,
    val opens: Int = 0,
    val plays: Int = 0,
    val listenedMs: Long = 0,
    val crashes: Int = 0,
    val errors: Int = 0,
    val limits: Int = 0,
    val features: Set<String> = emptySet(),
    val sentFeatures: Set<String> = emptySet(),
) {
    /** Gönderilecek artışlar. [last]: gün bitti, kalan saniyeler de yuvarlanıp yazılır. */
    fun batch(app: String, sdk: Int, last: Boolean): UsageBatch? {
        val add = LinkedHashMap<String, Long>()
        val set = LinkedHashMap<String, String>()
        if (!counted) {
            val g = "g${gap.coerceIn(1, 31)}"
            val v = appKey(app)
            val o = "s${sdk.coerceIn(10, 99)}"
            add["people"] = 1; if (fresh) add["fresh"] = 1
            add["gap.$g"] = 1; add["app.$v"] = 1; add["os.$o"] = 1
            set["gapKey"] = g; set["appKey"] = v; set["osKey"] = o
        }
        fun put(k: String, v: Long, max: Long) { if (v > 0) add[k] = minOf(v, max) }
        put("opens", opens.toLong(), 200)
        put("plays", plays.toLong(), 1000)
        put("min", (listenedMs + if (last) 30_000 else 0) / 60_000, 1440)
        put("crash", crashes.toLong(), 50)
        put("err", errors.toLong(), 500)
        put("limit", limits.toLong(), 200)
        // Kural motoru tek yazmada en çok 8 özelliğe izin veriyor; kalanı sonraki yazmada gider
        val f = (features - sentFeatures).filter { it in UsageFeature.KEYS }.take(8)
        f.forEach { add["feat.$it"] = 1 }
        return if (add.isEmpty()) null else UsageBatch(day, add, set, f)
    }

    /** [b] sunucuya yazıldı: kalan, o sırada yeni eklenenler. */
    fun minus(b: UsageBatch): UsageDay {
        fun n(k: String) = (b.add[k] ?: 0L).toInt()
        return copy(
            counted = counted || "people" in b.add,
            opens = (opens - n("opens")).coerceAtLeast(0),
            plays = (plays - n("plays")).coerceAtLeast(0),
            listenedMs = (listenedMs - (b.add["min"] ?: 0L) * 60_000).coerceAtLeast(0),
            crashes = (crashes - n("crash")).coerceAtLeast(0),
            errors = (errors - n("err")).coerceAtLeast(0),
            limits = (limits - n("limit")).coerceAtLeast(0),
            sentFeatures = sentFeatures + b.features,
        )
    }

    fun toJson(): JSONObject = JSONObject().put("day", day).put("gap", gap).put("fresh", fresh).put("counted", counted)
        .put("opens", opens).put("plays", plays).put("ms", listenedMs).put("crash", crashes).put("err", errors).put("limit", limits)
        .put("feat", JSONArray(features.toList())).put("sent", JSONArray(sentFeatures.toList()))

    companion object {
        fun fromJson(o: JSONObject): UsageDay {
            fun set(k: String) = o.optJSONArray(k).let { a -> if (a == null) emptySet() else (0 until a.length()).map { a.getString(it) }.toSet() }
            return UsageDay(
                o.getString("day"), o.optInt("gap", 31), o.optBoolean("fresh"), o.optBoolean("counted"), o.optInt("opens"), o.optInt("plays"),
                o.optLong("ms"), o.optInt("crash"), o.optInt("err"), o.optInt("limit"), set("feat"), set("sent"),
            )
        }

        /** "2.9.0" → "v2_9_0": Firestore alan adında nokta olamaz. */
        fun appKey(version: String): String =
            "v" + version.map { if (it.isDigit()) it else '_' }.joinToString("").trim('_').take(14).ifEmpty { "0" }
    }
}

/** Tek yazmada gidecek artışlar. */
class UsageBatch(val day: String, val add: Map<String, Long>, val set: Map<String, String>, val features: List<String>)

/** Sayılan özellikler: o gün kaç kişi kullandı. Buraya eklenen, firestore.rules'taki listeye de eklenmeli (test denetler). */
enum class UsageFeature(val key: String, val label: String) {
    LYRICS("lyrics", "Sözler"),
    SEARCH("search", "Arama"),
    DOWNLOAD("download", "İndirme"),
    TOGETHER("together", "Birlikte dinleme"),
    FRIENDS("friends", "Arkadaşlar"),
    MIXTAPE("mixtape", "Mixtape"),
    KARAOKE("karaoke", "Karaoke"),
    SPEED("speed", "Hız ve ton"),
    EQ("eq", "Ekolayzer"),
    SLEEP("sleep", "Uyku zamanlayıcısı"),
    ALARM("alarm", "Şarkıyla uyan"),
    DESK("desk", "Masa saati"),
    GAME("game", "Şarkıyı tahmin et"),
    CLIP("clip", "Klibi izle"),
    LIVE_COVER("livecover", "Hareketli kapak"),
    TRANSLATE("translate", "Sözlerin Türkçesi"),
    WRAPPED("wrapped", "Wrapped"),
    STATS("stats", "Dinleme istatistikleri"),
    MOMENTS("moments", "Anılar"),
    IMPORT("import", "Liste aktarma"),
    WIDGET("widget", "Widget"),
    CAR("car", "Araba (Android Auto)"),
    ACCOUNT("account", "Hesabı açık");

    companion object { val KEYS = entries.map { it.key }.toSet() }
}
