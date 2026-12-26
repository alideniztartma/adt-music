package com.alideniz.adtmusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.rememberCoverAccent

/** Üst çubuğun boyu (durum çubuğu hariç). Kapaklı sayfalar içeriği bunun altından başlatır. */
val DETAIL_BAR = 52.dp

/**
 * Ayrıntı sayfalarının sabit üst çubuğu: geri düğmesi hep elin altındadır. Sayfa [from] kadar kayınca
 * çubuk dolar ve [title] görünür. [onArt]: çubuk boşken geri düğmesinin rengi (fotoğraf üstünde beyaz).
 */
@Composable
fun BoxScope.DetailBar(
    title: String,
    state: LazyListState,
    onBack: () -> Unit,
    from: Dp = 250.dp,
    onArt: Color? = null,
    /** Çubuğun zemini ne zaman dolmaya başlasın: altından kapak geçen sayfalarda başlıktan önce dolar ki düğmeler seçilsin. */
    fillFrom: Dp = from,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = AdtTheme.colors
    val start = with(LocalDensity.current) { from.toPx() }
    val range = with(LocalDensity.current) { 56.dp.toPx() }
    val progress by remember(state, start) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) 1f
            else ((state.firstVisibleItemScrollOffset - start) / range).coerceIn(0f, 1f)
        }
    }
    val fillStart = with(LocalDensity.current) { fillFrom.toPx() }
    val fill by remember(state, fillStart) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) 1f
            else ((state.firstVisibleItemScrollOffset - fillStart) / range).coerceIn(0f, 1f)
        }
    }
    val filled by remember { derivedStateOf { fill > 0.5f } }
    val tint by animateColorAsState(if (onArt != null && !filled) onArt else c.ink, tween(160), label = "barTint")
    Column(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .drawBehind {
                if (fill <= 0f) return@drawBehind
                drawRect(c.paper.copy(alpha = fill))
                drawRect(c.line.copy(alpha = c.line.alpha * fill), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()))
            }
            .statusBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().height(DETAIL_BAR).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(AdtIcons.Back, "Geri", onBack, tint = tint)
            Spacer(Modifier.width(4.dp))
            Txt(
                title, AdtTheme.type.title, maxLines = 1,
                modifier = Modifier.weight(1f).graphicsLayer {
                    alpha = progress
                    translationY = (1f - progress) * 10.dp.toPx()
                },
            )
            actions()
        }
    }
}

/** Albüm ve listelerin üst bölümü: kapağın renginden süzülen zemin, ortada büyük kapak, altında yazılar. */
@Composable
fun CoverHeader(
    coverUrl: String?,
    cover: @Composable (Modifier) -> Unit,
    text: @Composable ColumnScope.() -> Unit,
) {
    val c = AdtTheme.colors
    val accent = rememberCoverAccent(coverUrl, fallback = c.accent)
    val top by animateColorAsState(accent.copy(alpha = if (c.isDark) 0.38f else 0.30f).compositeOver(c.paper), tween(500), label = "coverTop")
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(Brush.verticalGradient(0f to top, 0.92f to c.paper)) }
            .statusBarsPadding()
            .padding(top = DETAIL_BAR + 4.dp),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { cover(Modifier.size(232.dp)) }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.padding(horizontal = 20.dp), content = text)
    }
}

/** Kapaklı bir sayfanın iskeleti. */
@Composable
fun SkeletonDetail() {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = DETAIL_BAR + 4.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Box(Modifier.size(232.dp).shimmer(AdtTheme.shape)) }
        Spacer(Modifier.height(28.dp))
        Box(Modifier.padding(horizontal = 20.dp).width(230.dp).height(30.dp).shimmer())
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 20.dp).width(140.dp).height(14.dp).shimmer())
        Spacer(Modifier.height(28.dp))
        SkeletonRows(6)
    }
}
