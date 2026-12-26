package perf

import java.awt.EventQueue
import java.awt.Window
import java.lang.management.ManagementFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Yalnız ölçüm için (pakete girmez): uygulamayı aynen açar, arayüz iş parçacığının ne kadar
 * süre cevap vermediğini ve o sırada ne çalıştırdığını yazar.
 */
private val t0 = ManagementFactory.getRuntimeMXBean().startTime
private fun now() = System.currentTimeMillis() - t0
private fun log(s: String) { println("PERF %6d %s".format(now(), s)); System.out.flush() }

private fun frames(st: Array<StackTraceElement>): String {
    val app = st.filter { it.className.startsWith("com.alideniz") }.take(3).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }
    val top = st.take(4).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName }
    val key = st.firstOrNull { f -> listOf("vlcj", "sqlite", "newpipe", "skia", "skiko", "coil3", "org.json").any { f.className.contains(it) } }
        ?.let { it.className.substringAfterLast('.') + "." + it.methodName } ?: "-"
    return "app[$app] lib[$key] top[$top]"
}

fun main() {
    log("main")
    // Ölçüm aracının kendisi çökmesin: düzeltmesi olmayan sürümde de aynı ön yükleme yapılır
    runCatching { com.sun.jna.NativeLibrary.getInstance("libstdc++.so.6", mapOf("open-flags" to 0x101)) }
    Thread {
        // Pencereye kadar: hangi iş ne kadar sürdü (10 ms'de bir örnek)
        val phases = LinkedHashMap<String, Int>()
        while (Window.getWindows().isEmpty()) {
            Thread.getAllStackTraces().forEach { (t, st) ->
                if (t.name == "main" || t.name.startsWith("AWT-EventQueue") || t.name == "adt-isinma") {
                    if (st.isEmpty() || st[0].methodName in setOf("park", "wait", "wait0")) return@forEach
                    val a = st.firstOrNull { it.className.startsWith("com.alideniz") || it.className.startsWith("androidx.compose.ui.window") || it.className.startsWith("org.jetbrains.skiko") }
                    phases.merge("${t.name} ${a?.className?.substringAfterLast('.')}.${a?.methodName}:${a?.lineNumber}", 1, Int::plus)
                }
            }
            Thread.sleep(10)
        }
        log("PENCERE NESNESI")
        phases.entries.sortedByDescending { it.value }.take(14).forEach { println("PERF ONCE   %3dx %s".format(it.value, it.key)) }
        val edt = Thread.getAllStackTraces().keys.first { it.name.startsWith("AWT-EventQueue") }
        val shown = java.util.concurrent.atomic.AtomicBoolean(false)
        val stopAt = System.getProperty("perf.watchMs", "25000").toLong()
        val begin = System.nanoTime()
        while ((System.nanoTime() - begin) / 1_000_000 < stopAt) {
            val latch = CountDownLatch(1)
            val sent = System.nanoTime()
            val at = now()
            EventQueue.invokeLater { latch.countDown() }
            val samples = LinkedHashMap<String, Int>()
            while (!latch.await(10, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime() - sent > 40_000_000) samples.merge(frames(edt.stackTrace), 1, Int::plus)
            }
            val ms = (System.nanoTime() - sent) / 1_000_000
            if (ms >= 50) {
                log("DONMA %d ms (baslangic %d)".format(ms, at))
                samples.entries.sortedByDescending { it.value }.take(8).forEach { println("PERF        %3dx %s".format(it.value, it.key)) }
            }
            if (!shown.get() && Window.getWindows().any { it.isShowing }) { shown.set(true); log("HAZIR") }
            Thread.sleep(4)
        }
        log("IZLEME BITTI")
        System.getProperty("perf.click")?.split(",")?.map { it.toInt() }?.let { (x, y) ->
            java.awt.Robot().apply { mouseMove(x, y); delay(300); mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); delay(60); mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); delay(200); mouseMove(x, 1100) }
        }
        if (System.getProperty("perf.play") == "1") EventQueue.invokeLater { com.alideniz.adtmusic.appContainer.player.togglePlay() }
        System.getProperty("perf.close")?.toLong()?.let { Thread.sleep(it); log("KAPAT"); val w = Window.getWindows().first { it.isShowing }
            EventQueue.invokeLater { w.dispatchEvent(java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)) }
            while (w.isShowing) Thread.sleep(5); log("PENCERE GIZLENDI") }
    }.apply { isDaemon = true; name = "perf-watch"; priority = Thread.MAX_PRIORITY }.start()
    com.alideniz.adtmusic.main()
}
