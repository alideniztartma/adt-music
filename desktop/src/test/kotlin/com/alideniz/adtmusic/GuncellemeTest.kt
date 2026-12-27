package com.alideniz.adtmusic

import com.alideniz.adtmusic.platform.PortableUpdate
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Taşınabilir paketin kendini yenilemesi, uygulama yerine küçük programlarla (Linux'ta betik, Windows'ta sistem komutu). */
class GuncellemeTest {
    private val linux = System.getProperty("os.name").startsWith("Linux")
    private val windows = System.getProperty("os.name").startsWith("Windows")
    private val tmp: File = Files.createTempDirectory("adt güncelleme").toFile()
    private val runtime = if (windows) "runtime" else "lib/runtime"

    /** [works]: açılınca sorunsuz biten uygulama; değilse hata koduyla biter. */
    private fun app(dir: File, version: String, works: Boolean) {
        (if (windows) listOf("app", "runtime") else listOf("bin", "lib/app", "lib/runtime")).forEach { File(dir, it).mkdirs() }
        File(dir, "surum").writeText(version)
        if (windows) {
            File(dir, "app/tasinabilir").writeText("")
            File(System.getenv("SystemRoot"), "System32/" + if (works) "hostname.exe" else "where.exe").copyTo(File(dir, "ADT Music.exe"), overwrite = true)
        } else File(dir, "bin/ADT Music").apply { writeText("#!/bin/sh\nexit ${if (works) 0 else 1}\n"); setExecutable(true) }
    }

    private fun pack(dir: File): File {
        if (!windows) return File(tmp, "p.tar.gz").also {
            assertEquals(0, ProcessBuilder("tar", "-czf", it.path, "-C", dir.parent, dir.name).start().waitFor())
        }
        return zip(dir, File(tmp, "p.zip"))
    }

    private fun zip(dir: File, to: File): File = to.also {
        ZipOutputStream(to.outputStream()).use { z ->
            dir.walkTopDown().forEach { f ->
                val name = f.relativeTo(dir.parentFile).invariantSeparatorsPath + if (f.isDirectory) "/" else ""
                z.putNextEntry(ZipEntry(name).apply { time = f.lastModified() })
                if (f.isFile) f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    private fun update(works: Boolean): String {
        val root = File(tmp, "ADT Music")
        app(root, "eski", true)
        assertEquals(root, PortableUpdate.root(File(root, runtime).path))
        app(File(tmp, "paket/ADT Music"), "yeni", works)
        val fresh = PortableUpdate.unpack(pack(File(tmp, "paket/ADT Music")), PortableUpdate.workDir(root))
        val running = (if (windows) ProcessBuilder("ping", "-n", "4", "127.0.0.1") else ProcessBuilder("sleep", "1")).start()
        val swap = PortableUpdate.swapAfterExit(root, fresh, running.pid(), trialSec = 2)
        assertEquals("eski", File(root, "surum").readText(), "uygulama açıkken klasöre dokunuldu")
        assertTrue(swap.waitFor(90, TimeUnit.SECONDS), "değiştirme bitmedi")
        assertTrue(!File(tmp, "ADT Music.eski").exists())
        return File(root, "surum").readText()
    }

    @Test
    fun `yeni surum yerine konur`() { if (linux || windows) assertEquals("yeni", update(true)) }

    @Test
    fun `acilmayan surumden eskisine donulur`() { if (linux || windows) assertEquals("eski", update(false)) }

    @Test
    fun `zip dosya tarihlerini korur ve disari yazmaz`() {
        val dir = File(tmp, "z/ADT Music")
        listOf("app", "runtime").forEach { File(dir, it).mkdirs() }
        File(dir, "ADT Music.exe").writeText("x")
        val jar = File(dir, "app/a.jar").apply { writeText("içerik"); setLastModified(1_700_000_000_000) }
        val app = PortableUpdate.unpack(zip(dir, File(tmp, "z.zip")), File(tmp, "is"))
        assertEquals("içerik", File(app, "app/a.jar").readText())
        assertEquals(jar.lastModified(), File(app, "app/a.jar").lastModified())

        val evil = File(tmp, "kotu.zip")
        ZipOutputStream(evil.outputStream()).use { it.putNextEntry(ZipEntry("../kacak.txt")); it.write(1); it.closeEntry() }
        assertFailsWith<IOException> { PortableUpdate.unpack(evil, File(tmp, "is2")) }
        assertTrue(!File(tmp, "is2/kacak.txt").exists())
    }

    @Test
    fun `msi kurulumu tasinabilir sayilmaz`() {
        if (!windows) return
        val root = File(tmp, "msi/ADT Music")
        app(root, "1", true)
        assertTrue(File(root, "app/tasinabilir").delete())
        assertNull(PortableUpdate.root(File(root, "runtime").path))
    }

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
