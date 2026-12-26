package com.github.kirer.agent.memory

import org.junit.Assert.assertEquals
import org.junit.Test

class RecallTest {
    @Test fun manualPreferencesNeedTopicOverlapBeyondTheLabelAndCommonWords() {
        val coffee = "偏好：喜欢黑咖啡"
        val notes = listOf("偏好：喜欢跑步", "偏好：喜欢简短回答，订酒店要套房", coffee)
        assertEquals(emptyList<String>(), Recall.relevant("简短回答，查询天气", notes))
        assertEquals(listOf(coffee), Recall.relevant("我喜欢什么咖啡，按偏好推荐", notes))
    }

    @Test fun onlyCompleteStylePreferencesApplyAcrossTopics() {
        val styles = listOf("偏好：喜欢短回答", "偏好：回答简短一些", "偏好中文")
        assertEquals(styles, Recall.relevant("规划行程", listOf("偏好：咖啡少糖") + styles))
    }

    @Test fun englishTopicsRequireWholeWords() {
        val tea = "偏好：I prefer tea"
        assertEquals(listOf(tea), Recall.relevant("I prefer TEA", listOf("偏好：I prefer team sports", tea)))
    }
}
