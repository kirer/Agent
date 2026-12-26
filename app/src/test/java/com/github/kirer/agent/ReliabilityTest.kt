package com.github.kirer.agent

import com.github.kirer.agent.runtime.WebPage
import com.github.kirer.agent.orchestrator.*
import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.data.settings.ModelProviderConfig
import com.github.kirer.agent.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReliabilityTest {
    @Test fun modelRequiresHttpsByDefault() {
        assertTrue(AppSettings.DEFAULT_BASE_URL.startsWith("https://"))
    }
    @Test fun legacyHttpRequiresConsent() {
        val legacy = "http://192.168.1.71:3425/v1"
        assertNull(ModelCatalog.base(legacy))
        assertEquals(if (BuildConfig.DEBUG) legacy else null, ModelCatalog.base(legacy, allowDevHttp = true))
        for (host in listOf("example.com", "192.168.1.72", "192.168.1.71.example.com", "user@192.168.1.71")) {
            assertNull(ModelCatalog.base("http://$host", allowDevHttp = true))
        }
    }

    @Test fun directModelCallsRejectStoredHttpBeforeConnecting() = runBlocking {
        val config = ModelProviderConfig("http://127.0.0.1:1/v1", "test", AppSettings.DEFAULT_MODEL, false, true)
        val gateway = OpenAiCompatibleModelGateway({ config })
        val request = ModelRequest(null, ModelTier.FAST, "", "", emptyList(), emptyList(), null,
            TokenBudget(1, 1, 1), PiiRedactionPolicy())
        val chat = runCatching { gateway.complete(request) }.exceptionOrNull()
        val catalog = runCatching { ModelCatalog.fetch(config.baseUrl, config.apiKey) }.exceptionOrNull()
        assertEquals("请使用 HTTPS 模型地址", chat?.message)
        assertEquals("请使用 HTTPS 模型地址", catalog?.message)
    }
    @Test fun modelRequestSnapshotOverridesChangedProvider() {
        // The provider returns a different (http) config; the snapshot is https and must win.
        val changed = ModelProviderConfig("http://127.0.0.1:1/v1", "test", AppSettings.DEFAULT_MODEL, false, true)
        val snapshot = ModelProviderConfig("https://example.invalid/v1", "snap", AppSettings.DEFAULT_MODEL, false, true)
        val gateway = OpenAiCompatibleModelGateway({ changed })
        val request = ModelRequest(null, ModelTier.FAST, "", "", emptyList(), emptyList(), null,
            TokenBudget(1, 1, 1), PiiRedactionPolicy(), configSnapshot = snapshot)
        val err = runBlocking { runCatching { gateway.complete(request) }.exceptionOrNull() }
        // It must not fail the https check (it would if it used the changed http provider).
        assertNotEquals("请使用 HTTPS 模型地址", err?.message)
    }

    private fun parse(raw: String) = Plan.parse(PlannerReply.decode(raw).getJSONArray("steps"), emptyList(), emptySet())
    @Test fun explicitBrowserReading() {
        assertEquals(listOf("https://example.com"), WebPage.links("Use virtual screen browser to read https://example.com and summarize in Chinese"))
        assertEquals(2, WebPage.links("请帮我用虚拟屏浏览器对比 https://example.com 和 https://example.org，整理表格").size)
        assertTrue(WebPage.links("不要用浏览器打开 https://example.com").isEmpty())
    }
    @Test fun normalizeOnlyFormatting() {
        val step = """{"kind":"think","input":"整理","app":null}"""
        assertEquals("THINK", parse(step).steps.single().kind)
        assertEquals(listOf(0), parse("""[$step,{"kind":"THINK","input":"复查","after":[0]}]""").steps.last().after)
        assertTrue(runCatching { parse("""{"steps":[$step],"blocked":"不要执行"}""") }.isFailure)
        assertTrue(runCatching { parse("$step $step") }.isFailure)
    }
    @Test fun rejectInvalidDependencyOrTarget() {
        for (deps in listOf("1","[0]","[-1]","[0.5]","{}"))
            assertTrue(runCatching { parse("""{"kind":"THINK","input":"写","after":$deps}""") }.isFailure)
        assertTrue(runCatching { parse("""{"kind":"LOOKUP","input":"查","app":"猜测"}""") }.isFailure)
    }
    @Test fun isolatedActivity() {
        val main = "Display #0 (activities from top to bottom):\n  * Hist #0: ActivityRecord{a123 u0 example.home/.Home t1}"
        val target = "\n  * Hist #0: ActivityRecord{b123 u0 example.browser/.Main t12}"
        fun allows(snapshot: String, launched: Boolean) =
            com.github.kirer.agent.execution.DisplayGuard.allows(snapshot,"example.browser",7,launched)
        assertTrue(allows(main,false))
        assertFalse(allows(main + target,false))
        assertFalse(allows(main + target,true))
        assertFalse(allows(main,true))
        assertFalse(allows("",false))
        assertTrue(allows(main + "\nDisplay #7 (activities):" + target,true))
        assertFalse(allows(main + target + "\nDisplay #7 (activities):" + target,true))
    }
    @Test fun modelDirectory() {
        assertEquals("https://example.com/v1", ModelCatalog.base("https://example.com/"))
        assertEquals("https://example.com/api/v1", ModelCatalog.base("https://example.com/api/v1/chat/completions"))
        assertNull(ModelCatalog.base("https://name@example.com"))
        assertEquals(listOf("a","b/c"),ModelCatalog.ids("""{"data":[{"id":"b/c"},{"id":"a"},{"id":"a"},{"id":" "},{"id":1}]}"""))
    }
}
