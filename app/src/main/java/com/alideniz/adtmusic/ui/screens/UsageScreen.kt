package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.UsageReport
import com.alideniz.adtmusic.core.UsageTotals
import com.alideniz.adtmusic.data.StatBar
import com.alideniz.adtmusic.data.cloud.FirebaseApi
import com.alideniz.adtmusic.data.cloud.cloudMessage
import com.alideniz.adtmusic.data.dayStartMs
import com.alideniz.adtmusic.data.formatDay
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatListenTime
import java.time.LocalDate
import java.util.Locale

private sealed interface UsageView {
    data object Loading : UsageView
    /** Sunucu vermedi: bu hesap geliştirici olarak tanımlı değil. */
    data object Denied : UsageView
    data class Failed(val message: String) : UsageView
    class Ready(val rows: List<UsageTotals>) : UsageView
}

private enum class UsageMetric(val label: String, val empty: String) {
    PEOPLE("Kişi", "kimse yok"), TIME("Dinleme", "dinleme yok"), PLAYS("Şarkı", "şarkı yok"), OPENS("Açılış", "açılış yok")
}

private val TR = Locale("tr")
private fun n(v: Long): String = "%,d".format(TR, v)
/** Dar kutuya sığsın: uzun sürede dakika yazılmaz. */
private fun hours(min: Long): String = if (min >= 600) "${n(min / 60)} sa" else formatListenTime(min * 60_000)

/**
 * Bütün kullanıcıların isimsiz toplamları. Burada gizlenen bir şey yok: sayıları okuma iznini sunucudaki kural verir
 * (firestore.rules, stats), geliştirici olmayan hesaba boş değil "izin yok" döner.
 */
@Composable
fun UsageScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val user by app.account.user.collectAsState()
    var days by rememberSaveable { mutableIntStateOf(7) }
    var metric by rememberSaveable { mutableStateOf(UsageMetric.PEOPLE) }
    var again by remember { mutableIntStateOf(0) }
    var view by remember(user?.uid) { mutableStateOf<UsageView>(UsageView.Loading) }
    var downloads by remember(user?.uid) { mutableStateOf<Pair<Long, Long>?>(null) }
    val today = remember(again) { LocalDate.now() }

    LaunchedEffect(user?.uid, again) {
        if (user == null) return@LaunchedEffect
        view = UsageView.Loading
        view = try {
            // 90 günlük dönem + aylık kişi sayısı için 30 gün öncesi
            val docs = app.account.api.idsFrom(app.account.token(), "stats", today.minusDays(120).toString(), 130)
            app.usage.reportOpened = true
            UsageView.Ready(docs.mapNotNull { UsageTotals.of(it.id, it.fields) })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: FirebaseApi.CloudException) {
            if (e.status == 403) UsageView.Denied else UsageView.Failed(cloudMessage(e))
        } catch (e: Exception) {
            UsageView.Failed(cloudMessage(e))
        }
        if (view is UsageView.Ready) downloads = runCatching { app.updater.downloadCounts() }.getOrNull()
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "bas") {
            ScreenHeader("Uygulamanın kullanımı", "Bütün kullanıcıların isimsiz toplamı", onBack = { ui.back() }) {
                if (view is UsageView.Ready) IconBtn(AdtIcons.Refresh, "Yenile", { again++ })
            }
        }
        if (user == null) {
            item(key = "giris") {
                MessageBlock("Önce giriş yap", "Bu sayfa yalnızca geliştiricinin hesabıyla açılır.", icon = AdtIcons.Stats, action = "Giriş yap", onAction = { ui.navigate(Routes.account()) })
            }
            return@LazyColumn
        }
        when (val v = view) {
            UsageView.Loading -> item(key = "bekle") { SkeletonRows(6) }
            UsageView.Denied -> item(key = "izin") { Denied(user!!.uid) { again++ } }
            is UsageView.Failed -> item(key = "hata") {
                MessageBlock("Sayılar gelmedi", v.message, icon = AdtIcons.Stats, action = "Yeniden dene", onAction = { again++ })
            }
            is UsageView.Ready -> {
                val r = UsageReport(v.rows, today, days)
                item(key = "donem") {
                    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 30, 90).forEach { d -> Chip("$d gün", d == days, { days = d }) }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (r.empty) item(key = "bos") {
                    Txt(
                        "Bu dönemde sayı yok. Sayılar, kullanıcılar bu sürüme güncelledikçe gelmeye başlar.",
                        AdtTheme.type.body, color = AdtTheme.colors.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                }
                item(key = "kisi") {
                    Tiles("Bugün" to n(r.people(1)), "7 gün" to n(r.people(7)), "30 gün" to n(r.people(30)))
                    Txt("Uygulamayı açan ayrı kişi", AdtTheme.type.caption, color = AdtTheme.colors.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                    Spacer(Modifier.height(10.dp))
                }
                item(key = "grafik") { Chart(r, metric) { metric = it } }
                item(key = "sayilar") {
                    Spacer(Modifier.height(12.dp))
                    Tiles("Dinleme" to hours(r.minutes), "Şarkı" to n(r.plays), "Açılış" to n(r.opens))
                    Spacer(Modifier.height(12.dp))
                    Tiles("Yeni kurulum" to n(r.fresh), "Kişi başı günde" to formatListenTime(r.minutesPerPerson * 60_000))
                    Spacer(Modifier.height(12.dp))
                    Tiles("Çökme" to n(r.crashes), "Hata" to n(r.errors), "YT sınırı" to n(r.limits))
                    downloads?.let { (last, all) ->
                        Spacer(Modifier.height(12.dp))
                        Tiles("Son sürüm indirme" to n(last), "Tüm indirme" to n(all))
                    }
                }
                shares("Özellikler", "O gün uygulamayı açanların kaçta kaçı kullandı", r.features.map { it.first.label to it.second })
                shares("Uygulama sürümü", null, r.apps)
                shares("Android sürümü", null, r.systems)
                item(key = "not") {
                    Txt(
                        "Yalnızca 2.9 ve sonrasını kuran, kullanım sayılarını kapatmayan telefonlar sayılır. İnternetsiz kalan telefonun sayısı sonradan eklenir. " +
                            "Hata, açılamayan şarkıdır; YT sınırı, YouTube'un ağı geçici olarak kısıtladığı anlardır. " +
                            "İndirme sayıları GitHub'dan (son 100 sürüm) gelir; güncellemeler ve denemeler de içindedir.",
                        AdtTheme.type.caption, color = AdtTheme.colors.faint, modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                }
            }
        }
        item(key = "son") { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

@Composable
private fun Denied(uid: String, onRetry: () -> Unit) {
    val app = LocalContext.current.container
    val clipboard = LocalClipboardManager.current
    MessageBlock(
        "Bu sayfa geliştiriciye özel",
        "Sayıları sunucu yalnızca geliştirici olarak tanımlı hesaba verir. Bu hesap tanımlı değil.",
        icon = AdtIcons.Stats, action = "Yeniden dene", onAction = onRetry,
    )
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(AdtTheme.shape).background(AdtTheme.colors.surface).padding(18.dp)) {
        Txt("HESAP KİMLİĞİN", AdtTheme.type.label, color = AdtTheme.colors.muted)
        Spacer(Modifier.height(6.dp))
        Txt(uid, AdtTheme.type.bodyStrong)
        Spacer(Modifier.height(14.dp))
        Btn("Kimliği kopyala", { clipboard.setText(AnnotatedString(uid)); app.toast("Kopyalandı") }, style = BtnStyle.OUTLINE, height = 44.dp)
    }
}

@Composable
private fun Tiles(vararg t: Pair<String, String>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        t.forEach { (label, value) -> StatTile(value, label, Modifier.weight(1f)) }
    }
}

@Composable
private fun Chart(r: UsageReport, metric: UsageMetric, onMetric: (UsageMetric) -> Unit) {
    val c = AdtTheme.colors
    LazyRow(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(UsageMetric.entries.toList()) { m -> Chip(m.label, m == metric, { onMetric(m) }) }
    }
    Spacer(Modifier.height(12.dp))
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.surface).padding(18.dp)) {
        val last = r.period.lastIndex
        val every = when { r.days <= 7 -> 1; r.days <= 30 -> 7; else -> 15 }
        BarChart(
            r.period.mapIndexed { i, d ->
                val title = when (last - i) { 0 -> "Bugün"; 1 -> "Dün"; else -> formatDay(dayStartMs(d.day.toEpochDay())) }
                StatBar(
                    if ((last - i) % every == 0) "${d.day.dayOfMonth}" else "", title,
                    when (metric) {
                        UsageMetric.PEOPLE -> d.people
                        UsageMetric.TIME -> d.minutes * 60_000
                        UsageMetric.PLAYS -> d.plays
                        UsageMetric.OPENS -> d.opens
                    },
                )
            },
            period = r.days to metric, empty = metric.empty,
        ) { v -> if (metric == UsageMetric.TIME) formatListenTime(v) else "${n(v)} ${metric.label.lowercase(TR)}" }
    }
}

/** Yüzde çubukları. */
private fun androidx.compose.foundation.lazy.LazyListScope.shares(title: String, subtitle: String?, rows: List<Pair<String, Float>>) {
    if (rows.isEmpty()) return
    item(key = "b-$title") {
        Spacer(Modifier.height(28.dp)); SectionTitle(title)
        if (subtitle != null) Txt(subtitle, AdtTheme.type.caption, color = AdtTheme.colors.muted, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(8.dp))
    }
    items(rows.take(24), key = { "$title-${it.first}" }) { (label, share) ->
        val c = AdtTheme.colors
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(label, AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f), maxLines = 1)
                Txt(if (share < 0.01f) "%1'den az" else "%${Math.round(share * 100)}", AdtTheme.type.caption, color = c.muted)
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.surface)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0.01f, 1f)).clip(RoundedCornerShape(3.dp)).background(c.ink))
            }
        }
    }
}
