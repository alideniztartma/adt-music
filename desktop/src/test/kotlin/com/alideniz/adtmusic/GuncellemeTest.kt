package com.alideniz.adtmusic

import com.alideniz.adtmusic.platform.PortableUpdate
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Taşınabilir Linux paketinin kendini yenilemesi, uygulama yerine küçük kabuk betikleriyle. */
class GuncellemeTest {
    private val linux = System.getProperty("os.name").startsWith("Linux")
    private val tmp: File = Files.createTempDirectory("adt güncelleme").toFile()

    private fun app(dir: File, version: String, body: String) {
        listOf("bin", "lib/app", "lib/runtime").forEach { File(dir, it).mkdirs() }
        File(dir, "surum").writeText(version)
        File(dir, "bin/ADT Music").apply { writeText("#!/bin/sh\n$body\n"); setExecutable(true) }
    }

    private fun update(body: String): String {
        val root = File(tmp, "ADT Music")
        app(root, "eski", "exit 0")
        assertEquals(root, PortableUpdate.root(File(root, "lib/runtime").path))
        app(File(tmp, "paket/ADT Music"), "yeni", body)
        val archive = File(tmp, "p.tar.gz")
        assertEquals(0, ProcessBuilder("tar", "-czf", archive.path, "-C", File(tmp, "paket").path, "ADT Music").start().waitFor())
        val fresh = PortableUpdate.unpack(archive, PortableUpdate.workDir(root))
        val running = ProcessBuilder("sleep", "1").start()
        val swap = PortableUpdate.swapAfterExit(root, fresh, running.pid(), trialSec = 1)
        assertEquals("eski", File(root, "surum").readText(), "uygulama açıkken klasöre dokunuldu")
        swap.waitFor()
        assertTrue(!File(tmp, "ADT Music.eski").exists())
        return File(root, "surum").readText()
    }

    @Test
    fun `yeni surum yerine konur`() { if (linux) assertEquals("yeni", update("exit 0")) }

    @Test
    fun `acilmayan surumden eskisine donulur`() { if (linux) assertEquals("eski", update("exit 1")) }

    @Test
    fun `bozuk arsiv kabul edilmez`() {
        if (!linux) return
        val bad = File(tmp, "bozuk.tar.gz").apply { writeText("arşiv değil") }
        assertFailsWith<IOException> { PortableUpdate.unpack(bad, File(tmp, "is")) }
    }

    @Test
    fun `paketsiz calisirken kapali`() = assertNull(PortableUpdate.root("/usr/lib/jvm/java-21"))

    @Test
    fun `surum notunda yalniz degisiklikler gorunur`() {
        val body = "Masaüstü: küçük pencere\r\n\r\n- **Hep üstte** duran `oynatıcı`\n- Hızlı açılış\n\nCo-Authored-By: Biri <a@b.c>\n\n---\n\n**Windows:** `.msi` indir"
        assertEquals("Masaüstü: küçük pencere\n\n• Hep üstte duran oynatıcı\n• Hızlı açılış", com.alideniz.adtmusic.data.releaseNotes(body))
        assertEquals("", com.alideniz.adtmusic.data.releaseNotes(""))
    }
}
