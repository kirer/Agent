package com.github.kirer.agent

import com.github.kirer.agent.runtime.*
import com.github.kirer.agent.orchestrator.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AppQueryTest {
    @Test fun exactQuery() {
        val goal = "去拼多多搜洗衣机价格"
        val app = AppQuery.parse(goal)!!
        assertEquals(AppQuery(AppQuery.PDD,"洗衣机",true), app)
        val plan = Plan(listOf(Step("搜索","LOOKUP",app.term,"",JSONObject(),app.app,emptyList())))
        assertFalse(ExecutionRisk.needsApproval(plan,goal,emptyList()))
        assertTrue(ExecutionRisk.needsApproval(plan,"搜索别的内容",emptyList()))
        assertNull(AppQuery.parse("不要去拼多多搜洗衣机价格"))
        assertNull(AppQuery.parse("去拼多多搜洗衣机并下单"))
    }

    @Test fun splitPriceStaysInOneCard() {
        val title = "全自动洗衣机"
        assertEquals("$title · ¥ 699",SearchRows.card(listOf(title,"¥","699"),"洗衣机"))
        assertNull(SearchRows.card(listOf(title,"其他洗衣机","¥100"),"洗衣机"))
        assertNull(SearchRows.card(listOf(title,"已拼100"),"洗衣机"))
    }
}
