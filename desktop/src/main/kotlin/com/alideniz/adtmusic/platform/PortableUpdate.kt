package com.alideniz.adtmusic.platform

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Taşınabilir paketin (Linux tar.gz, Windows zip) kendini yenilemesi. Yeni sürüm uygulamanın yanına açılır; klasörler
 * ancak uygulama kapandıktan sonra değiştirilir. Yeni sürüm açılamazsa eskisi geri konur.
 * Kurulumla gelenlere (deb, rpm, msi, exe) dokunulmaz: onları sistemin kurulum aracı yönetir.
 */
object PortableUpdate {
    private const val EXE = "bin/ADT Music"
    private const val WIN_EXE = "ADT Music.exe"
    /** Windows'ta msi de kullanıcının klasörüne kurar; zip paketi bu dosyayla ayırt edilir (desktop.yml koyar). */
    private const val WIN_MARK = "app/tasinabilir"

    /** Uygulamanın klasörü; paketli değilse ya da bu kullanıcı değiştiremiyorsa null. */
    fun root(javaHome: String = System.getProperty("java.home").orEmpty()): File? {
        if (isWindows) {
            val root = File(javaHome).absoluteFile.parentFile ?: return null // <kök>/runtime
            return root.takeIf { File(it, WIN_EXE).isFile && File(it, WIN_MARK).isFile && writable(it.parentFile) }
        }
        if (!System.getProperty("os.name").orEmpty().startsWith("Linux")) return null
        // <kök>/lib/runtime
        val root = File(javaHome).absoluteFile.parentFile?.parentFile ?: return null
        return root.takeIf { File(it, EXE).canExecute() && File(it, "lib/app").isDirectory && it.canWrite() && it.parentFile?.canWrite() == true }
    }

    /** Windows'ta canWrite() izinleri görmez (ör. Program Files), denemek gerekir. */
    private fun writable(dir: File?): Boolean = dir != null && runCatching { File.createTempFile("adt", null, dir).delete() }.getOrDefault(false)

    /** İndirme ve açma yeri: aynı diskte olmalı ki klasör değişimi anlık olsun. */
    fun workDir(root: File): File = File(root.parentFile, ".adt-music-guncelleme")

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val buf = ByteArray(1 shl 16)
            while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Arşivi açar ve içinden çıkan uygulama klasörünü döndürür; eksikse hata verir. */
    fun unpack(archive: File, work: File): File {
        val out = File(work, "yeni")
        out.deleteRecursively()
        if (!out.mkdirs()) throw IOException("Klasör açılamadı: $out")
        if (archive.extension == "zip") {
            unzip(archive, out)
            val app = File(out, "ADT Music")
            if (!File(app, WIN_EXE).isFile || !File(app, "runtime").isDirectory) throw IOException("Arşiv eksik")
            return app
        }
        val p = ProcessBuilder("tar", "-xzf", archive.absolutePath, "-C", out.absolutePath).redirectErrorStream(true).start()
        val log = p.inputStream.bufferedReader().readText()
        if (p.waitFor() != 0) throw IOException("Arşiv açılamadı: ${log.takeLast(300)}")
        val app = File(out, "ADT Music")
        if (!File(app, EXE).canExecute() || !File(app, "lib/runtime").isDirectory) throw IOException("Arşiv eksik")
        return app
    }

    private fun unzip(archive: File, out: File) = ZipFile(archive).use { zip ->
        val base = out.canonicalFile.toPath()
        for (e in zip.entries()) {
            val to = File(out, e.name).canonicalFile
            if (!to.toPath().startsWith(base)) throw IOException("Arşivde geçersiz yol: ${e.name}")
            if (e.isDirectory) { to.mkdirs(); continue }
            to.parentFile.mkdirs()
            zip.getInputStream(e).use { i -> to.outputStream().use { i.copyTo(it, 1 shl 16) } }
            // Açılış arşivi jar'ların tarihine bakar; tarih değişirse arşiv kullanılmaz ve uygulama yavaş açılır
            e.lastModifiedTime?.let { to.setLastModified(it.toMillis()) }
        }
    }

    /** Bu süreç ([pid]) kapanınca klasörleri değiştirip uygulamayı yeniden açan betiği başlatır. */
    fun swapAfterExit(root: File, new: File, pid: Long = ProcessHandle.current().pid(), trialSec: Int = 20): Process {
        if (isWindows) return swapOnWindows(root, new, pid, trialSec)
        val script = File(workDir(root).apply { mkdirs() }, "degistir.sh")
        script.writeText(SCRIPT)
        val cmd = listOf("sh", script.absolutePath, "$pid", root.absolutePath, new.absolutePath, "$trialSec")
        val setsid = listOf("/usr/bin/setsid", "/bin/setsid").firstOrNull { File(it).canExecute() }
        val pb = ProcessBuilder(listOfNotNull(setsid) + cmd)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .directory(root.parentFile)
        // Başlatıcının bu süreç için bıraktığı değerler yeni sürüme geçmesin
        pb.environment().keys.removeIf { it.startsWith("_JPACKAGE") }
        pb.environment()["LD_LIBRARY_PATH"]?.let { old ->
            val kept = old.split(':').filterNot { it.startsWith(root.absolutePath) }
            if (kept.all { it.isBlank() }) pb.environment().remove("LD_LIBRARY_PATH") else pb.environment()["LD_LIBRARY_PATH"] = kept.joinToString(":")
        }
        return pb.start()
    }

    private fun swapOnWindows(root: File, new: File, pid: Long, trialSec: Int): Process {
        // Yollar ortam değişkeniyle geçer: Türkçe harfli kullanıcı adları komut satırında bozulabiliyor
        val pb = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", WIN_SCRIPT)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .directory(root.parentFile)
        pb.environment().keys.removeIf { it.startsWith("_JPACKAGE") }
        pb.environment() += mapOf(
            "ADT_PID" to "$pid", "ADT_KOK" to root.absolutePath, "ADT_YENI" to new.absolutePath,
            "ADT_IS" to workDir(root).absolutePath, "ADT_SURE" to "$trialSec",
        )
        return pb.start()
    }

    /** [SCRIPT]'in Windows karşılığı. İçinde çift tırnak kullanma: komut satırında kaybolur. */
    private val WIN_SCRIPT = """
        ${'$'}ErrorActionPreference = 'Stop';
        ${'$'}kok = ${'$'}env:ADT_KOK; ${'$'}yeni = ${'$'}env:ADT_YENI; ${'$'}is = ${'$'}env:ADT_IS; ${'$'}eski = ${'$'}kok + '.eski';
        ${'$'}exe = Join-Path ${'$'}kok '$WIN_EXE';
        function Tasi(${'$'}a, ${'$'}b) { for (${'$'}i = 0; ${'$'}i -lt 40; ${'$'}i++) { try { [IO.Directory]::Move(${'$'}a, ${'$'}b); return ${'$'}true } catch { Start-Sleep -Milliseconds 500 } }; return ${'$'}false };
        function Sil(${'$'}a) { for (${'$'}i = 0; ${'$'}i -lt 10; ${'$'}i++) { if (-not (Test-Path -LiteralPath ${'$'}a)) { return }; try { Remove-Item -LiteralPath ${'$'}a -Recurse -Force } catch { Start-Sleep -Milliseconds 500 } } };
        ${'$'}p = Get-Process -Id ${'$'}env:ADT_PID -ErrorAction SilentlyContinue;
        if (${'$'}p -and -not ${'$'}p.WaitForExit(30000)) { exit 1 };
        Sil ${'$'}eski;
        if (-not (Tasi ${'$'}kok ${'$'}eski)) { Start-Process -FilePath ${'$'}exe; exit 1 };
        if (-not (Tasi ${'$'}yeni ${'$'}kok)) { [void](Tasi ${'$'}eski ${'$'}kok); Start-Process -FilePath ${'$'}exe; exit 1 };
        ${'$'}iyi = ${'$'}false;
        try { ${'$'}u = Start-Process -FilePath ${'$'}exe -PassThru; [void]${'$'}u.Handle; ${'$'}iyi = -not ${'$'}u.WaitForExit([int]${'$'}env:ADT_SURE * 1000) -or ${'$'}u.ExitCode -eq 0 } catch { };
        if (${'$'}iyi) { Sil ${'$'}eski; Sil ${'$'}is; exit 0 };
        Sil ${'$'}kok; [void](Tasi ${'$'}eski ${'$'}kok); Start-Process -FilePath ${'$'}exe; exit 1
    """.trimIndent().replace("\n", " ")

    private val SCRIPT = """
        #!/bin/sh
        # ADT Music güncellemesi: uygulama kapanınca yeni sürümü yerine koyar, açılmazsa eskisine döner.
        pid="${'$'}{1:?}"; kok="${'$'}{2:?}"; yeni="${'$'}{3:?}"; sure="${'$'}{4:?}"
        i=0
        while kill -0 "${'$'}pid" 2>/dev/null; do
          i=${'$'}((i+1)); [ "${'$'}i" -gt 150 ] && exit 1
          sleep 0.2
        done
        eski="${'$'}kok.eski"
        rm -rf "${'$'}eski"
        mv "${'$'}kok" "${'$'}eski" || exit 1
        mv "${'$'}yeni" "${'$'}kok" || { mv "${'$'}eski" "${'$'}kok"; exec "${'$'}kok/$EXE"; }
        "${'$'}kok/$EXE" &
        app=${'$'}!
        sleep "${'$'}sure"
        if kill -0 "${'$'}app" 2>/dev/null || wait "${'$'}app"; then
          rm -rf "${'$'}eski" "${'$'}(dirname "${'$'}0")"
        else
          rm -rf "${'$'}kok" && mv "${'$'}eski" "${'$'}kok" && exec "${'$'}kok/$EXE"
        fi
    """.trimIndent() + "\n"
}
