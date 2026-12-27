package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.platform.Context
import com.alideniz.adtmusic.platform.PortableUpdate
import com.alideniz.adtmusic.platform.isWindows
import com.alideniz.adtmusic.platform.openUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val build: Int,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    /** Uygulama kendini yenileyebiliyorsa inecek paket ve GitHub'ın bildirdiği SHA-256'sı. */
    val packageUrl: String? = null,
    val sha256: String? = null,
)

/**
 * Masaüstü güncelleme denetimi: GitHub'daki son masaüstü sürümüne ("desktop-<n>")
 * bakar. Taşınabilir paketler (tar.gz, zip) kendini yeniler; öbürlerinde indirme sayfası tarayıcıda açılır.
 */
class Updater(private val context: Context, private val client: OkHttpClient, private val settings: Settings) {

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available: StateFlow<UpdateInfo?> = _available.asStateFlow()

    /** -1: indirme yok, 0..1: ilerleme */
    private val _progress = MutableStateFlow(-1f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    val currentBuild: Int get() = BuildInfo.BUILD_NUMBER

    suspend fun check(force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - settings.lastUpdateCheck.value < 6 * 3600_000L) return@withContext _available.value
        settings.lastUpdateCheck.set(now)
        val req = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases?per_page=20")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ADT-Music-Desktop")
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return@withContext null
        val list = JSONArray(body)
        val portable = PortableUpdate.root() != null
        val suffix = when {
            isWindows -> if (portable) "-windows-portable.zip" else ".msi"
            else -> if (portable) "-linux-x64.tar.gz" else ".deb"
        }
        var info: UpdateInfo? = null
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            val tag = o.optString("tag_name")
            val build = tag.substringAfter("desktop-", "").toIntOrNull() ?: continue
            val assets = o.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (a.optString("name").endsWith(suffix)) {
                    if (build > currentBuild && currentBuild > 0) {
                        info = UpdateInfo(build, o.optString("name", tag), releaseNotes(o.optString("body")),
                            o.optString("html_url"), a.optLong("size"),
                            packageUrl = a.optString("browser_download_url").takeIf { portable && it.startsWith("https://github.com/$REPO/releases/download/") },
                            sha256 = a.optString("digest").substringAfter("sha256:", "").ifBlank { null })
                    }
                    break
                }
            }
            break // yalnızca en yeni masaüstü sürümü
        }
        _available.value = info
        info
    }

    /** Taşınabilir paketi indirip yerine koyar ve uygulamayı yeniden başlatır; öbürlerinde sürüm sayfasını açar. */
    suspend fun downloadAndInstall(info: UpdateInfo) {
        val root = PortableUpdate.root()
        if (root == null || info.packageUrl == null || info.sha256 == null) {
            openUrl(info.apkUrl.ifBlank { "https://github.com/$REPO/releases" })
            return
        }
        if (_progress.value >= 0f) return
        _progress.value = 0f
        try {
            withContext(Dispatchers.IO) {
                val work = PortableUpdate.workDir(root).apply { deleteRecursively(); mkdirs() }
                val archive = File(work, if (isWindows) "paket.zip" else "paket.tar.gz")
                download(info.packageUrl, archive, info.sizeBytes)
                if (!PortableUpdate.sha256(archive).equals(info.sha256, ignoreCase = true)) {
                    work.deleteRecursively()
                    throw java.io.IOException("İnen dosya eksik ya da bozuk")
                }
                val fresh = PortableUpdate.unpack(archive, work)
                archive.delete()
                PortableUpdate.swapAfterExit(root, fresh)
            }
            withContext(Dispatchers.Main) { requestExit() }
        } catch (e: Throwable) {
            _progress.value = -1f
            throw e
        }
    }

    private suspend fun download(url: String, to: File, size: Long) {
        // Paket ~100 MB: yavaş bağlantıda da bitsin, yalnız veri tamamen durursa vazgeç
        val slow = client.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
        slow.newCall(Request.Builder().url(url).header("User-Agent", "ADT-Music-Desktop").build()).execute().use { r ->
            val body = r.body?.takeIf { r.isSuccessful } ?: throw java.io.IOException("Sunucu ${r.code} döndürdü")
            val total = body.contentLength().takeIf { it > 0 } ?: size
            body.byteStream().use { input ->
                to.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) _progress.value = (done.toFloat() / total).coerceIn(0f, 1f)
                    }
                }
            }
        }
    }

    /** Pencerenin normal kapanış yolu; Main bağlar. */
    var requestExit: () -> Unit = {}

    fun canInstall(): Boolean = true

    fun openInstallPermission() {}

    companion object {
        const val REPO = "alideniztartma/adt-music"
    }
}

/** Sürüm sayfasındaki metinden yalnız "ne değişti" kısmı: "---" sonrası kurulum bilgisidir, imza satırları gösterilmez. */
internal fun releaseNotes(body: String): String =
    body.replace("\r", "").substringBefore("\n---").lines()
        .filterNot { it.startsWith("Co-Authored-By:", ignoreCase = true) }
        .joinToString("\n") { it.replace("**", "").replace("`", "").replace(Regex("^- "), "• ") }
        .replace(Regex("\n{3,}"), "\n\n").trim()
