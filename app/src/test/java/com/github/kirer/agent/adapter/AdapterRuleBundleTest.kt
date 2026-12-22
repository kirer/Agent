package com.github.kirer.agent.adapter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdapterRuleBundleTest {
    private val base = AdapterRuleBundle(
        id = "demo-v1",
        packageName = "com.example.demo",
        minVersionCode = 10,
        maxVersionCode = 20,
        pageFingerprint = listOf("消息", "发送"),
        locators = listOf(RuleLocator("text", "发送")),
        textPatterns = listOf("消息.*"),
        signature = "",
    )

    @Test
    fun validSignedBundleParsesAndVerifies() {
        val signed = RuleBundleCodec.withSignature(base)
        val result = RuleBundleCodec.parse(RuleBundleCodec.toJson(signed))
        assertTrue(result is RuleBundleResult.Valid)
        assertEquals("demo-v1", (result as RuleBundleResult.Valid).bundle.id)
    }

    @Test
    fun invalidSignatureAndVersionRangeAreRejected() {
        val signed = RuleBundleCodec.withSignature(base)
        val tampered = RuleBundleCodec.toJson(signed.copy(signature = "bad"))
        assertTrue(RuleBundleCodec.parse(tampered) is RuleBundleResult.Invalid)

        val loader = RuleBundleHotLoader()
        assertTrue(loader.stage(RuleBundleCodec.toJson(signed), installedVersionCode = 15) is RuleBundleResult.Valid)
        assertTrue(loader.commit())
        assertTrue(loader.stage(RuleBundleCodec.toJson(signed), installedVersionCode = 30) is RuleBundleResult.Invalid)
        assertEquals("demo-v1", loader.current?.id)
        assertTrue(loader.resolve("com.example.demo", 30) is RuleBundleResult.Invalid)
    }

    @Test
    fun rollbackKeepsCurrentBundle() {
        val loader = RuleBundleHotLoader()
        val first = RuleBundleCodec.withSignature(base)
        loader.stage(RuleBundleCodec.toJson(first), 15)
        loader.commit()
        val second = RuleBundleCodec.withSignature(base.copy(id = "demo-v2"))
        loader.stage(RuleBundleCodec.toJson(second), 15)
        loader.rollback()
        assertFalse(loader.commit())
        assertEquals("demo-v1", loader.current?.id)
    }
}
