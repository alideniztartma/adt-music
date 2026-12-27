package com.alideniz.adtmusic.ui.components

import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.ui.theme.AdtTheme

/** Sayfayı dolduran liste, sağında fareyle tutulabilen kaydırma çubuğuyla. İçerik sığıyorsa çubuk görünmez. */
@Composable
fun DeskList(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: LazyListScope.() -> Unit,
) = Box(modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding, content = content)
    Bar(rememberScrollbarAdapter(state))
}

/** [DeskList]'in tek parça sayfalar (ayarlar, hesap) için olanı. */
@Composable
fun DeskScrollColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Box(modifier.fillMaxSize()) {
    val state = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(state), content = content)
    Bar(rememberScrollbarAdapter(state))
}

@Composable
private fun BoxScope.Bar(adapter: ScrollbarAdapter) {
    val ink = AdtTheme.colors.ink
    VerticalScrollbar(
        adapter,
        Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 2.dp),
        style = ScrollbarStyle(
            minimalHeight = 40.dp, thickness = 7.dp, shape = RoundedCornerShape(4.dp), hoverDurationMillis = 160,
            unhoverColor = ink.copy(alpha = 0.16f), hoverColor = ink.copy(alpha = 0.5f),
        ),
    )
}
