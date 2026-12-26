package com.github.kirer.agent.ui.session

import androidx.compose.ui.unit.*
import com.github.kirer.agent.data.settings.ChatTextSize
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ChatTextSizeTest {
    @Test fun acceptsOnlySupportedSizes() {
        assertEquals(16, ChatTextSize().value)
        for (value in 8..32) assertEquals(value, ChatTextSize(value).value)
        for (value in listOf(7, 33)) {
            assertThrows(IllegalArgumentException::class.java) { ChatTextSize(value) }
        }
    }

    @Test fun scalesAfterApplyingNonlinearSystemCurve() {
        val nonlinear = object : Density {
            override val density = 2f
            override val fontScale = 1.5f
            override fun TextUnit.toDp() = (6f * sqrt(value)).dp
            override fun Dp.toSp() = (value * value / 36f).sp
        }
        with(nonlinear) {
            for ((size, expected) in listOf(8 to 12f, 16 to 24f, 32 to 48f)) {
                assertEquals(expected, chatFontSize(ChatTextSize(size)).toDp().value, 0.001f)
            }
        }
    }
}
