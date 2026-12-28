package com.alideniz.adtmusic.ui

import com.alideniz.adtmusic.data.cloud.ChatMessage
import com.alideniz.adtmusic.ui.screens.isBigEmoji
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BigEmojiTest {
    private fun big(text: String) = isBigEmoji(ChatMessage("1", "a", text, null, 0))

    @Test fun emojilerBuyuk() = listOf("❤️", "😂😂", "👍🏽", "👨‍👩‍👧", " 🔥 ").forEach { assertTrue(it, big(it)) }

    @Test fun noktalamaYazidir() = listOf("?!", "...", "…", ":)", "ok", "😂 ok", "").forEach { assertFalse(it, big(it)) }
}
