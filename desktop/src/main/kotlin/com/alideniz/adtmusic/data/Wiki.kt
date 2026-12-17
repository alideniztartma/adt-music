package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.platform.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.Locale

data class Bio(
    val title: String,
    val text: String,
    val url: String,
    val image: String?,
    val lang: String,
)

/**
 * Sanatçı ve albüm biyografileri (Wikipedia).
 * Önce Türkçe Vikipedi denenir, yoksa ya da çok kısaysa İngilizce'ye düşülür.
 * Sonuçlar 14 gün önbellekte tutulur.
 */
class Wiki(private val context: Context, private val client: OkHttpClient) {

    // "bio2": eski sürümlerin "bulunamadı" önbelleği atlanır
    private val dir by lazy { File(context.cacheDir, "bio5").apply { mkdirs() } }
    private val memory = HashMap<String, Bio?>()

    // "grub" de var: Türkçede "grup" ek alınca "grubu/grubudur" olur (ör. "Adamlar … Türk rock grubudur")
    private val musicTr = listOf(
        "şarkıcı", "müzisyen", "grup", "grub", "rapçi", "rap", "besteci", "albüm", "şarkı", "müzik", "söz yazarı",
        "prodüktör", "rock", "pop", "orkestra", "solist", "vokal", "gitarist", "türkü", "arabesk", "hip hop", "dj", "sanatçı",
    )
    private val musicEn = listOf("singer", "band", "rapper", "musician", "album", "song", "music", "producer", "dj", "songwriter", "duo")

    suspend fun artist(name: String): Bio? = cached("artist:$name") {
        val q = quoteless(name.removeSuffix(" - Topic").trim())
        // 1) Doğrudan sayfa adı (en isabetli): "Adamlar (müzik grubu)", "Sezen Aksu", "Drake (musician)" …
        val tr = listOf(q, "$q (grup)", "$q (müzik grubu)", "$q (şarkıcı)", "$q (rapçi)", "$q (müzisyen)", "$q (rock grubu)")
        val en = listOf("$q (singer)", "$q (band)", "$q (rapper)", "$q (musician)", q)
        // Hepsi aynı anda sorulur (404'ler art arda beklenmesin); öncelik sırası korunur
        val fast = coroutineScope {
            val jobs = tr.map { t -> async { runCatching { summary("tr", t, musicTr) } } } +
                en.map { t -> async { runCatching { summary("en", t, musicEn) } } }
            val results = jobs.map { it.await() }
            results.firstNotNullOfOrNull { it.getOrNull() }
                ?: results.firstOrNull { it.isFailure }?.let { throw it.exceptionOrNull()!! }
        }
        fast
            // 2) Arama (eski yöntem)
            ?: search("tr", "intitle:\"$q\"", q, musicTr, null)
            ?: search("en", "intitle:\"$q\"", q, musicEn, null)
            ?: search("tr", "$q şarkıcı", q, musicTr, null)
    }

    /** Vikipedi özet servisi: tek sayfa; anlam ayrımı ya da müzikle ilgisizse null. */
    private suspend fun summary(lang: String, title: String, keywords: List<String>): Bio? = withContext(Dispatchers.IO) {
        val url = "https://$lang.wikipedia.org/api/rest_v1/page/summary/" + java.net.URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
        val req = Request.Builder().url(url).header("User-Agent", "ADTMusic/1.4 (https://github.com/alideniztartma/adt-music; Android)").build()
        val body = client.newCall(req).execute().use {
            if (it.code == 404) return@withContext null
            if (!it.isSuccessful) throw java.io.IOException("HTTP ${it.code}")
            it.body?.string()
        } ?: return@withContext null
        val o = JSONObject(body)
        if (o.optString("type") != "standard") return@withContext null
        val extract = o.optString("extract").trim()
        val about = norm(o.optString("description") + " " + extract.take(400))
        if (extract.length < 40 || keywords.none { about.contains(norm(it)) }) return@withContext null
        Bio(
            title = o.optString("title"),
            text = extract.replace(Regex("\\s*\\([^()]*\\d{4}[^()]*\\)"), ""),
            url = o.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page") ?: "https://$lang.wikipedia.org/wiki/${title.replace(' ', '_')}",
            image = bigImage(o),
            lang = lang,
        )
    }

    suspend fun album(title: String, artist: String): Bio? = cached("album:$artist:$title") {
        val clean = cleanAlbum(title)
        val t = quoteless(clean)
        val a = quoteless(artist)
        search("tr", "intitle:\"$t\" \"$a\"", clean, listOf("albüm", "ep", "single", "teklisi"), artist)
            ?.takeIf { it.text.length >= 100 }
            ?: search("en", "intitle:\"$t\" \"$a\"", clean, listOf("album", "ep", "single", "mixtape"), artist)
            ?: search("en", "$t $a album", clean, listOf("album", "ep", "mixtape"), artist)
    }

    private suspend fun cached(key: String, load: suspend () -> Bio?): Bio? {
        synchronized(memory) { if (memory.containsKey(key)) return memory[key] }
        val file = File(dir, key.lowercase(Locale.ROOT).hashCode().toString() + ".json")
        // Bulunan bio 14 gün, "bulunamadı" 3 gün saklanır
        val age = System.currentTimeMillis() - file.lastModified()
        if (file.exists() && (age < 3 * 86_400_000L || (age < 14 * 86_400_000L && file.length() > 4))) {
            val bio = runCatching { fromJson(JSONObject(file.readText())) }.getOrNull()
            synchronized(memory) { memory[key] = bio }
            return bio
        }
        val bio = try { load() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            return null // ağ hatası: "biyografi yok" diye önbelleğe yazma, sonra tekrar denensin
        }
        runCatching { file.writeText(bio?.let { toJson(it) }?.toString() ?: "{}") }
        synchronized(memory) { memory[key] = bio }
        return bio
    }

    private suspend fun search(
        lang: String,
        query: String,
        mustMatch: String,
        keywords: List<String>,
        mentions: String?,
    ): Bio? = withContext(Dispatchers.IO) {
        val url = "https://$lang.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("format", "json")
            .addQueryParameter("formatversion", "2")
            .addQueryParameter("generator", "search")
            .addQueryParameter("gsrsearch", query)
            .addQueryParameter("gsrlimit", "5")
            .addQueryParameter("prop", "extracts|pageimages|info")
            .addQueryParameter("exintro", "1")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("exsentences", "8")
            .addQueryParameter("piprop", "thumbnail|original")
            .addQueryParameter("pithumbsize", "960")
            .addQueryParameter("inprop", "url")
            .addQueryParameter("redirects", "1")
            .build()
        val req = Request.Builder().url(url)
            .header("User-Agent", "ADTMusic/1.4 (https://github.com/alideniztartma/adt-music; Android)")
            .build()
        // Sunucu hatası "biyografi yok" sayılmasın (14 gün önbelleğe yazılmasın): hata fırlat
        val body = client.newCall(req).execute().use {
            if (!it.isSuccessful) throw java.io.IOException("HTTP ${it.code}")
            it.body?.string()
        } ?: return@withContext null
        val pages = JSONObject(body).optJSONObject("query")?.optJSONArray("pages") ?: return@withContext null
        val list = (0 until pages.length()).map { pages.getJSONObject(it) }
            .sortedBy { it.optInt("index", 99) }
        val want = norm(mustMatch)
        val mention = mentions?.let { norm(it) }
        val page = list.firstOrNull { p ->
            val t = norm(p.optString("title"))
            val ex = norm(p.optString("extract"))
            val titleOk = t.isNotBlank() && (t.contains(want) || want.contains(t))
            val musicOk = keywords.any { k -> ex.contains(norm(k)) }
            val mentionOk = mention == null || ex.contains(mention)
            titleOk && musicOk && mentionOk
        } ?: return@withContext null
        val extract = page.optString("extract").trim()
        if (extract.length < 40 || extract.contains("may refer to") || extract.contains("şu anlamlara gelebilir")) {
            return@withContext null
        }
        Bio(
            title = page.optString("title"),
            text = extract.replace(Regex("\\s*\\([^()]*\\d{4}[^()]*\\)"), "").replace(Regex("\n{2,}"), "\n\n"),
            url = page.optString("fullurl"),
            image = page.optJSONObject("original")?.takeIf { it.optInt("width") >= MIN_W }
                ?.let { o -> page.optJSONObject("thumbnail")?.optString("source")?.replace(Regex("/\\d+px-"), "/${STEPS.lastOrNull { it <= minOf(o.optInt("width"), 1920) } ?: 960}px-") },
            lang = lang,
        )
    }

    private fun quoteless(s: String) = s.replace("\"", "").trim()

    /** "Albüm Adı (Deluxe Edition)" → "Albüm Adı" */
    private fun cleanAlbum(s: String) = s.replace(Regex("\\s*[\\(\\[][^\\)\\]]*(deluxe|edition|remaster|version|expanded|bonus)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE), "").trim()

    /** Wikimedia yalnızca standart küçük resim genişliklerini veriyor (diğerleri 429). */
    private companion object {
        const val MIN_W = 800
        val STEPS = intArrayOf(250, 330, 500, 960, 1280, 1920)
    }

    /** Sanatçı sayfası kapağı: orijinalden büyük olmayan en yüksek standart boyutta küçük resim. */
    private fun bigImage(o: JSONObject): String? {
        val orig = o.optJSONObject("originalimage")
        val thumb = o.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null }
        val ow = orig?.optInt("width") ?: 0
        if (ow < MIN_W) return null // düşük çözünürlüklü fotoğraf bulanık görünür: YouTube görseli kullanılsın
        val want = if (ow > 0) STEPS.lastOrNull { it <= minOf(ow, 1920) } else 1280
        if (thumb != null && thumb.contains("/thumb/") && want != null) {
            return thumb.replace(Regex("/\\d+px-"), "/${want}px-")
        }
        return orig?.optString("source")?.ifBlank { null } ?: thumb
    }

    private fun norm(s: String): String {
        val n = Normalizer.normalize(s.lowercase(Locale("tr")), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('ı', 'i')
        return n.replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }

    private fun toJson(b: Bio) = JSONObject().put("t", b.title).put("x", b.text).put("u", b.url).put("i", b.image ?: "").put("l", b.lang)

    private fun fromJson(o: JSONObject): Bio? {
        if (!o.has("x")) return null
        return Bio(o.getString("t"), o.getString("x"), o.getString("u"), o.optString("i").ifBlank { null }, o.optString("l", "tr"))
    }
}
