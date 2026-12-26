package com.alideniz.adtmusic.platform

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Linux'ta taşınabilir paketin (tar.gz) kendini yenilemesi. Yeni sürüm uygulamanın yanına açılır; klasörler ancak
 * uygulama kapandıktan sonra değiştirilir. Yeni sürüm açılamazsa eskisi geri konur.
 * deb/rpm kurulumlarını paket yöneticisi yönettiği için onlara dokunulmaz.
 */
object PortableUpdate {
    private const val EXE = "bin/ADT Music"

    /** Uygulamanın klasörü; paketli değilse ya da bu kullanıcı değiştiremiyorsa null. */
    fun root(javaHome: String = System.getProperty("java.home").orEmpty()): File? {
        if (!System.getProperty("os.name").orEmpty().startsWith("Linux")) return null
        // <kök>/lib/runtime
        val root = File(javaHome).absoluteFile.parentFile?.parentFile ?: return null
        return root.takeIf { File(it, EXE).canExecute() && File(it, "lib/app").isDirectory && it.canWrite() && it.parentFile?.canWrite() == true }
    }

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
        val p = ProcessBuilder("tar", "-xzf", archive.absolutePath, "-C", out.absolutePath).redirectErrorStream(true).start()
        val log = p.inputStream.bufferedReader().readText()
        if (p.waitFor() != 0) throw IOException("Arşiv açılamadı: ${log.takeLast(300)}")
        val app = File(out, "ADT Music")
        if (!File(app, EXE).canExecute() || !File(app, "lib/runtime").isDirectory) throw IOException("Arşiv eksik")
        return app
    }

    /** Bu süreç ([pid]) kapanınca klasörleri değiştirip uygulamayı yeniden açan betiği başlatır. */
    fun swapAfterExit(root: File, new: File, pid: Long = ProcessHandle.current().pid(), trialSec: Int = 20): Process {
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
