package com.github.kirer.agent

import com.github.kirer.agent.execution.ScreenControl
import com.github.kirer.agent.orchestrator.Conclusion
import com.github.kirer.agent.policy.ApprovalSource
import com.github.kirer.agent.policy.DisplayClicks
import com.github.kirer.agent.runtime.PublicArticle
import com.github.kirer.agent.runtime.WebPage
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class HandoffTest {
    @Test fun gestureStartsOffCallerThread() = runBlocking {
        val control = ScreenControl()
        val caller = Thread.currentThread()
        control.take()
        try {
            assertTrue(control.send {
                withContext(Dispatchers.IO) { assertNotSame(caller, Thread.currentThread()) }
                true
            })
        } finally {
            control.close()
        }
    }

    @Test fun gestureCardSurvivesLeavingTaskDetails() = runBlocking {
        val control = ScreenControl()
        val clicks = DisplayClicks()
        val shown = CompletableDeferred<Unit>()
        val dispatched = CompletableDeferred<Unit>()
        control.take()
        try {
            val details = launch(start = CoroutineStart.UNDISPATCHED) {
                control.send {
                    clicks.await("tap", System.currentTimeMillis() + 5000) { shown.complete(Unit) }.also {
                        if (it) dispatched.complete(Unit)
                    }
                }
            }
            details.cancelAndJoin()
            assertFalse(dispatched.isCompleted)
            assertFalse(control.send { true })
            withTimeout(2000) { shown.await() }
            assertTrue(clicks.decide("tap", true, ApprovalSource.UI_CARD))
            withTimeout(2000) { dispatched.await() }
            assertFalse(clicks.decide("tap", true, ApprovalSource.UI_CARD))
        } finally {
            control.close()
        }
    }

    @Test fun closingTaskDisplayInvalidatesPendingGesture() = runBlocking {
        val control = ScreenControl()
        val clicks = DisplayClicks()
        val shown = CompletableDeferred<Unit>()
        control.take()
        val gesture = async(start = CoroutineStart.UNDISPATCHED) {
            control.send { clicks.await("tap", System.currentTimeMillis() + 5000) { shown.complete(Unit) } }
        }
        withTimeout(2000) { shown.await() }
        control.close()
        withTimeout(2000) { gesture.join() }
        assertTrue(gesture.isCancelled)
        assertFalse(clicks.decide("tap", true, ApprovalSource.UI_CARD))
    }

    @Test fun agentWaitsForHumanAndInputCompletesBeforeResume() = runBlocking {
        val control = ScreenControl()
        control.take()
        val resume = async(start = CoroutineStart.UNDISPATCHED) {
            control.begin()
            try { control.generation } finally { control.end() }
        }
        val finish = CompletableDeferred<Unit>()
        val tap = async(start = CoroutineStart.UNDISPATCHED) { control.send { finish.await(); true } }
        val back = launch(start = CoroutineStart.UNDISPATCHED) { control.handBack() }
        assertFalse(resume.isCompleted)
        assertFalse(back.isCompleted)
        finish.complete(Unit)
        assertTrue(tap.await())
        assertEquals(1, resume.await())
        assertFalse(control.send { true })
    }

    @Test fun closingWhileManualCannotReviveScreen() = runBlocking {
        val control = ScreenControl()
        control.take()
        control.close()
        assertFalse(control.manual.value)
        assertFalse(control.send { true })
    }

    @Test fun directLinksRestrictedAndPreserveOrder() {
        val links = WebPage.links("对比 https://example.com 和 https://www.iana.org/domains/reserved")
        assertEquals(2, links.size)
        for (bad in listOf("http://example.com", "https://127.0.0.1", "https://user@example.com",
            "https://site.local", "https://example.com/logout", "https://example.com/?token=abc",
            "https://example.com/%64elete", "https://example.com:8080")) assertFalse(WebPage.accepts(bad))
        assertTrue(WebPage.links("不要打开 https://example.com").isEmpty())
    }

    @Test fun articleExcludesNavigationAndSensitiveForms() {
        val html = "<nav>Menu links</nav><article><p>Useful public content long enough for a short article.</p><table><tr><td>name</td><td>value</td></tr></table></article>"
        val text = PublicArticle.extract(html)!!
        assertFalse(text.contains("Menu"))
        assertTrue(text.contains("name | value"))
        assertNull(PublicArticle.extract(html + "<input type=password>"))
    }

    @Test fun genericTextAndDynamicBlocks() {
        assertEquals(listOf("sample text"), WebPage.clean(listOf("sample  text", "sample text", "登录")))
        assertNull(WebPage.article(listOf("404 Not Found".repeat(10))))
        val report = Conclusion.parse("""{"conclusion":"摘要","sections":[
            {"type":"table","rows":[["甲","乙"],["壹","贰"]]},
            {"type":"bars","rows":[["a",5],["bad",-3]]},
            {"type":"steps","rows":[["一"],["二"]]},
            {"type":"script","rows":[["run"]]}]}""")!!
        assertEquals(listOf("table","bars","steps"), report.sections.map { it.type })
        assertEquals(1, report.sections[1].rows.size)
    }
}
