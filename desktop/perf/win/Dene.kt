package dn
import com.alideniz.adtmusic.appContainer
import com.alideniz.adtmusic.data.UpdateInfo
import com.alideniz.adtmusic.platform.PortableUpdate
import kotlinx.coroutines.launch
/** Geçici: uygulama açılınca verilen paketle kendini güncellemeyi dener (düğmeye basılmış gibi). */
object Dene { @JvmStatic fun main(a: Array<String>) {
    kotlin.concurrent.thread(isDaemon = true) {
        Thread.sleep(8000)
        println("DENE kok=${PortableUpdate.root()}")
        appContainer.appScope.launch {
            runCatching { appContainer.updater.downloadAndInstall(UpdateInfo(1, "x", "", "", 136_000_000, System.getenv("DN_URL"), System.getenv("DN_SHA"))) }
                .onSuccess { println("DENE indi, kapaniyor") }.onFailure { println("DENE HATA $it") }
        }
    }
    com.alideniz.adtmusic.main()
} }
