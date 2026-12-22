package com.github.kirer.agent

import com.github.kirer.agent.runtime.BrowserSearch
import org.junit.Assert.*
import org.junit.Test

class BrowserSearchTest {
    @Test fun queryCannotChangeDestination() {
        assertEquals("https://m.baidu.com/s?word=a%26x%3D1+%23", BrowserSearch.url("a&x=1 #"))
        assertTrue(runCatching { BrowserSearch.url("a\nb") }.isFailure)
    }

    @Test fun requireEvidenceBeyondPageTitle() {
        val title = listOf("洗碗机_百度搜索", "百度一下，你就知道")
        assertNull(BrowserSearch.results(title, "洗碗机"))
        assertNotNull(BrowserSearch.results(title + listOf("家用洗碗机选购攻略", "如何选择合适容量"), "洗碗机"))
    }
}
