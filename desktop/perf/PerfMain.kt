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
    Thread {
        while (Window.getWindows().none { it.isShowing }) Thread.sleep(5)
        log("PENCERE")
        val edt = Thread.getAllStackTraces().keys.first { it.name.startsWith("AWT-EventQueue") }
        val stopAt = System.getProperty("perf.watchMs", "30000").toLong()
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
            Thread.sleep(4)
        }
        log("IZLEME BITTI")
    }.apply { isDaemon = true; name = "perf-watch"; priority = Thread.MAX_PRIORITY }.start()
    com.alideniz.adtmusic.main()
}
