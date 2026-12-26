package com.github.kirer.agent

import com.github.kirer.agent.runtime.AppAccess
import com.github.kirer.agent.runtime.BrowserSearch
import com.github.kirer.agent.orchestrator.Plan
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class AppAccessTest {
    @Test fun legacyTargetsRequireGrants() {
        val pkg = "com.taobao.taobao"
        assertFalse("淘宝" in AppAccess.targets(emptySet()))
        assertEquals(pkg, AppAccess.targets(setOf(pkg))["淘宝"])
        val steps = JSONArray("""[{"kind":"LOOKUP","input":"查询","title":"查询","app":"淘宝"}]""")
        Plan.parse(steps, emptyList(),AppAccess.targets(setOf(pkg)).keys)
        assertTrue(runCatching { Plan.parse(steps,emptyList(),AppAccess.targets(emptySet()).keys) }.isFailure)
    }

    @Test fun otherAppsAndBrowserFollowSameRules() {
        val grants = (1..25).map { "org.example.app$it" }.toSet() + BrowserSearch.pkg
        assertTrue(AppAccess.targets(grants).values.containsAll(grants))
        assertFalse(BrowserSearch.pkg in AppAccess.targets(emptySet()).values)
        assertFalse(AppAccess.eligible("moe.shizuku.privileged.api"))
        assertFalse(AppAccess.eligible("com.android.settings"))
        assertFalse(AppAccess.eligible(BuildConfig.APPLICATION_ID))
    }
}
