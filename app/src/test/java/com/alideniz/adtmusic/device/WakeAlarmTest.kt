package com.alideniz.adtmusic.device

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.core.WakePlan
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.playback.WakeAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class WakeAlarmTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val plan = WakePlan(true, 7, 0, emptySet(), "id1", "Gece \"Vapuru\"", "Lale Sokağı", "https://x/y.jpg", 150, gentle = false)

    @Before fun izin() = ShadowAlarmManager.setCanScheduleExactAlarms(true)

    @Test fun kurulurVeSaklanir() {
        val s = Settings(context); val a = WakeAlarm(context, s)
        a.set(plan)
        val next = shadowOf(manager).peekNextScheduledAlarm()
        assertEquals(plan.next(ZonedDateTime.now()).toInstant().toEpochMilli(), next!!.triggerAtMs)
        assertNotNull("saat simgesi görünsün diye alarm saati olarak kurulur", manager.nextAlarmClock)
        // Uygulama yeniden açılınca aynı alarm okunur
        assertEquals(plan, WakeAlarm(context, Settings(context)).plan.value)
        a.turnOff()
        assertNull(shadowOf(manager).peekNextScheduledAlarm())
        assertFalse(a.plan.value!!.on)
    }

    @Test fun birKezCalanKapanirGunluKalir() {
        val a = WakeAlarm(context, Settings(context))
        a.set(plan); a.fired()
        assertFalse(a.plan.value!!.on)
        assertNull(shadowOf(manager).peekNextScheduledAlarm())
        a.set(plan.copy(days = setOf(1, 2, 3, 4, 5, 6, 7))); a.fired()
        assertTrue(a.plan.value!!.on)
        assertNotNull(shadowOf(manager).peekNextScheduledAlarm())
    }

    @Test fun ertelemeAsilAlarmiBozmaz() {
        val a = WakeAlarm(context, Settings(context))
        a.set(plan.copy(days = setOf(1, 2, 3, 4, 5, 6, 7)))
        a.snooze()
        assertEquals(2, shadowOf(manager).scheduledAlarms.size)
        a.cancelSnooze()
        assertEquals(1, shadowOf(manager).scheduledAlarms.size)
    }

    @Test fun ertelenenAlarmdanVazgecilir() {
        val s = Settings(context); val a = WakeAlarm(context, s)
        val nm = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        a.set(plan); a.fired(); a.snooze()
        assertTrue(a.snoozed)
        assertEquals("ertelenen alarmın bildirimi", 1, nm.size())
        // Tek seferlik alarm çalınca kapanmış sayılır; "kapat" yine de ertelemeyi susturur
        a.turnOff()
        assertFalse(a.snoozed)
        assertEquals(0, nm.size())
        assertNull(shadowOf(manager).peekNextScheduledAlarm())
        // Telefon yeniden başlarsa erteleme geri kurulur, zamanı geçtiyse unutulur
        a.snooze(); shadowOf(manager).scheduledAlarms.clear()
        val again = WakeAlarm(context, s)
        again.afterBoot()
        assertEquals(1, shadowOf(manager).scheduledAlarms.size)
        s.snoozeAt.set(System.currentTimeMillis() - 1_000)
        again.afterBoot()
        assertEquals(0L, s.snoozeAt.value)
    }

    @Test fun kapaliykenGecenTekSeferlikErtesiGuneSarkmaz() {
        val s = Settings(context); val a = WakeAlarm(context, s)
        a.set(plan); s.wakeAt.set(System.currentTimeMillis() - 60_000)
        a.afterBoot()
        assertFalse(a.plan.value!!.on)
        assertNull(shadowOf(manager).peekNextScheduledAlarm())
        // Zamanı gelmemişse yeniden kurulur
        a.set(plan); a.afterBoot()
        assertTrue(a.plan.value!!.on)
    }

    @Test fun bozukKayitYokSayilir() {
        val s = Settings(context); s.wakeAlarm.set("{bozuk")
        assertNull(WakeAlarm(context, s).plan.value)
    }
}
