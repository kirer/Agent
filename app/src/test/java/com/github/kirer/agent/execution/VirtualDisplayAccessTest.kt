package com.github.kirer.agent.execution

import android.view.accessibility.AccessibilityNodeInfo as Node
import com.github.kirer.agent.BuildConfig
import com.github.kirer.agent.data.settings.AppRule
import com.github.kirer.agent.data.settings.AppRules
import com.github.kirer.agent.policy.ApprovalSource
import com.github.kirer.agent.policy.DisplayClicks
import com.github.kirer.agent.policy.PolicyDecision
import com.github.kirer.agent.runtime.ScreenOff
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualDisplayAccessTest {
    private val app = "example.app"
    private var locked = false
    private val allowed = mutableSetOf(app, "com.android.systemui", "com.android.settings")
    private var rules = AppRules()
    private val access = VirtualDisplayAccess({ allowed }, { locked }, { rules })

    @Test fun denyOverridesGrantUntilRuleIsRestored() {
        rules = rules.withRule(app, AppRule.DENY)
        assertFalse(dispatched(app))
        rules = rules.withRule(app, AppRule.NORMAL)
        assertTrue(dispatched(app))
    }

    @Test fun protectedExceptionIsPackageScopedAndCannotOverrideDenialOrRevocation() {
        val system = "com.android.systemui"
        rules = AppRules(allowProtected = setOf(app))
        assertFalse(dispatched(system))
        rules = AppRules(allowProtected = setOf(system))
        assertTrue(dispatched(system))
        rules = rules.withRule(system, AppRule.DENY)
        assertFalse(dispatched(system))
        allowed.remove(system)
        rules = rules.withRule(system, AppRule.NORMAL)
        assertFalse(dispatched(system))
    }

    @Test fun confirmIsDistinctFromDenial() {
        rules = rules.withRule(app, AppRule.CONFIRM)
        assertEquals(PolicyDecision.REQUIRE_APPROVAL, access.permitted(app))
    }

    @Test fun ordinaryGrantDoesNotCountAsStepApproval() {
        rules = rules.withRule(app, AppRule.CONFIRM)
        assertFalse(dispatched(app))
        assertFalse(dispatched(app))
        rules = rules.withRule(app, AppRule.NORMAL)
        assertTrue(dispatched(app))
    }

    @Test fun cancelledTaskBlocksApprovedGesture() = checkGesture(cancelTask = true)

    @Test fun nonInteractiveScreenBlocksGestureBeforeBroadcast() = checkGesture(screenOff = true)

    @Test fun liveTaskDispatchesApprovedGesture() = checkGesture()

    private fun checkGesture(cancelTask: Boolean = false, screenOff: Boolean = false) = runBlocking {
        rules = rules.withRule(app, AppRule.CONFIRM)
        val task = Job()
        val control = ScreenControl(task = task)
        var interactive = true
        var sent = 0
        control.take()
        try {
            val result = runCatching {
                control.send {
                    access.dispatch(app, {
                        if (cancelTask) task.cancel()
                        if (screenOff) interactive = false
                        true
                    }) {
                        control.dispatchGesture({ interactive }) { sent++; true }
                    }
                }
            }
            assertEquals(if (cancelTask || screenOff) 0 else 1, sent)
            if (cancelTask) assertTrue(result.exceptionOrNull() is CancellationException)
            else assertEquals(!screenOff, result.getOrThrow())
        } finally {
            control.close()
            task.cancel()
        }
    }

    @Test fun onlyMatchingCardResumesOneStep() = runBlocking {
        rules = rules.withRule(app, AppRule.CONFIRM)
        val clicks = DisplayClicks()
        val deadline = System.currentTimeMillis() + 5000
        val card = ApprovalSource.UI_CARD
        var sent = 0
        access.dispatch(app, {
            clicks.await("step:1:hash", deadline) {
                assertFalse(clicks.decide("step:1:other", true, card))
                assertFalse(clicks.decide("step:1:hash", true, ApprovalSource.MODEL))
                assertTrue(clicks.decide("step:1:hash", true, card))
                assertFalse(clicks.decide("step:1:hash", true, card))
            }
        }) { sent++ }
        assertFalse(access.authorize(app) {
            clicks.await("step:2:hash", deadline) {
                assertFalse(clicks.decide("step:1:hash", true, card))
                assertTrue(clicks.decide("step:2:hash", false, card))
            }
        })
        assertEquals(1, sent)
        assertFalse(clicks.await("expired", 0L) {})
        assertFalse(clicks.decide("expired", true, card))
    }

    @Test fun approvalCannotOverrideChangesWhileWaiting() = runBlocking {
        rules = rules.withRule(app, AppRule.CONFIRM)
        assertFalse(access.authorize(app) { locked = true; true })
        locked = false
        assertFalse(access.authorize(app) { allowed.remove(app); true })
        assertFalse(access.authorize(app) { error("revoked app must not prompt") })
    }

    @Test fun handBackRequiresFreshApprovalEvenForUnchangedClick() = runBlocking {
        for (prompt in listOf("请登录", "确认支付")) {
            val control = ScreenControl()
            val step = DisplayStep(Node.ACTION_CLICK, "搜索", "same-target", null)
            var visible = listOf("搜索")
            var approvals = 0
            var sent = false
            control.begin()
            try {
                assertFalse(control.awaitTakeover(visible))
                val result = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    runCatching {
                        step.dispatch(
                            authorize = { approvals++; visible = visible + prompt; true },
                            awaitTakeover = { control.awaitTakeover(visible) },
                            current = { step },
                            authorizedNow = { true },
                            interactive = { true },
                        ) { _, _ -> sent = true; true }
                    }
                }
                assertFalse(sent)
                assertTrue(control.manual.value)
                control.handBack()
                assertTrue(result.await().exceptionOrNull() is ReobserveAfterTakeover)
                assertFalse(sent)
            } finally {
                control.end()
            }
            control.begin()
            try {
                visible = listOf("搜索")
                val fresh = step.copy()
                assertTrue(fresh.dispatch(
                    authorize = { approvals++; true },
                    awaitTakeover = { control.awaitTakeover(visible) },
                    current = { fresh },
                    authorizedNow = { true },
                    interactive = { true },
                ) { _, _ -> sent = true; true })
                assertEquals(2, approvals)
                assertTrue(sent)
            } finally {
                control.close()
                control.end()
            }
        }
    }

    @Test fun ownPackageCanObserveWithoutShizukuOnlyInDebug() {
        assertFalse(ShizukuBridge.hasPermission())
        if (BuildConfig.BUILD_TYPE == "debug") {
            assertFalse(SecureWindow.onDisplay(12, BuildConfig.APPLICATION_ID))
        } else {
            assertThrows(IllegalStateException::class.java) {
                SecureWindow.onDisplay(12, BuildConfig.APPLICATION_ID)
            }
        }
    }

    @Test fun missingShizukuBlocksOtherPackagesEvenInDebug() {
        assertFalse(ShizukuBridge.hasPermission())
        val result = runCatching { SecureWindow.onDisplay(12, BuildConfig.APPLICATION_ID + ".other") }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    @Test fun missingShizukuPermissionStopsApprovedStep() = runBlocking {
        assertFalse(ShizukuBridge.hasPermission())
        val step = DisplayStep(Node.ACTION_CLICK, "搜索", "same-target", null)
        var sent = false
        val result = runCatching {
            step.dispatch({ true }, { step }, { true }, { true },
                awaitTakeover = { SecureWindow.onDisplay(12) }) { _, _ ->
                sent = true
                true
            }
        }
        assertFalse(sent)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    @Test fun screenOffDuringSynchronousRefreshStopsScroll() = runBlocking {
        val step = DisplayStep(Node.ACTION_SCROLL_FORWARD, "page", "window1", null)
        var sent = false
        val result = runCatching {
            coroutineScope {
                step.dispatch({ true }, { cancel(ScreenOff()); step }, { true }, { true }) { _, _ ->
                    sent = true
                    true
                }
            }
        }
        assertTrue(result.exceptionOrNull() is ScreenOff)
        assertFalse(sent)
    }

    @Test fun screenOffBeforeBroadcastOrRevocationDuringRefreshStopsScroll() = runBlocking {
        val step = DisplayStep(Node.ACTION_SCROLL_FORWARD, "page", "window1", null)
        for (screenOff in listOf(true, false)) {
            var interactive = true
            var sent = false
            val result = runCatching {
                step.dispatch(
                    authorize = { access.authorize(app) { false } },
                    current = {
                        if (screenOff) interactive = false else allowed.remove(app)
                        step
                    },
                    authorizedNow = { access.permitted(app) == PolicyDecision.ALLOW },
                    interactive = { interactive },
                ) { _, _ ->
                    sent = true
                    true
                }
            }
            val failure = result.exceptionOrNull()
            assertTrue(if (screenOff) failure is ScreenOff else failure is StepInvalid)
            assertFalse(sent)
        }
    }

    @Test fun changedControlMustNotDispatch() = runBlocking {
        rules = rules.withRule(app, AppRule.CONFIRM)
        val step = DisplayStep(Node.ACTION_CLICK, "search", "window1", null)
        for (replacement in listOf(null, step.copy(control = "delete"), step.copy(fingerprint = "window2"),
            step.copy(action = Node.ACTION_SCROLL_FORWARD), step.copy(input = "other"))) {
            var current: DisplayStep? = step
            var sent = false
            val result = runCatching {
                step.dispatch({ access.authorize(app) { current = replacement; true } }, { current }, { true }, { true }) { _, _ ->
                    sent = true
                    true
                }
            }
            assertTrue(result.exceptionOrNull() is StepInvalid)
            assertFalse(sent)
        }
    }

    @Test fun exactActionAndInputAreBoundWithoutStoringText() = runBlocking {
        val step = DisplayStep(Node.ACTION_SET_TEXT, "search", "field1", "private query")
        assertFalse(step.label.contains("private query"))
        assertFalse(step.detail.contains("private query"))
        assertTrue(step.detail != step.copy(input = "private  query").detail)
        assertTrue(step.detail != step.copy(fingerprint = "field2").detail)
        assertTrue(step.detail != step.copy(action = Node.ACTION_CLICK).detail)
        assertTrue(step.dispatch({ it == step }, { step }, { true }, { true }) { action, input ->
            action == Node.ACTION_SET_TEXT && input == "private query"
        })
        assertTrue(runCatching {
            step.dispatch({ false }, { step }, { true }, { true }) { _, _ -> error("denied") }
        }.exceptionOrNull() is StepInvalid)
    }

    private fun dispatched(pkg: String): Boolean {
        var sent = false
        runCatching { runBlocking { access.dispatch(pkg) { sent = true } } }
            .onFailure { if (it !is IllegalStateException) throw it }
        return sent
    }

    @Test fun lockingBetweenActionsBlocksNextAction() {
        assertTrue(dispatched(app))
        locked = true
        assertFalse(dispatched(app))
    }

    @Test fun ordinaryGrantCannotUnlockProtectedOrIneligiblePackage() {
        assertFalse(dispatched("com.android.systemui"))
        assertFalse(dispatched("com.android.settings"))
    }

    @Test fun revocationTakesEffectInSameSession() {
        assertTrue(dispatched(app))
        allowed.remove(app)
        assertFalse(dispatched(app))
    }
}
