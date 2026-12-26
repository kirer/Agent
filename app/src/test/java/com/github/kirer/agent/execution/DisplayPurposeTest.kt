package com.github.kirer.agent.execution

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class DisplayPurposeTest {
    private val names = listOf(
        "PUBLIC", "OWN_CONTENT_ONLY", "SUPPORTS_TOUCH", "TRUSTED", "OWN_FOCUS",
        "STEAL_TOP_FOCUS_DISABLED", "DESTROY_CONTENT_ON_REMOVAL", "PRESENTATION",
    ).map { "VIRTUAL_DISPLAY_FLAG_$it" }

    @Test fun eachPurposeRequestsOnlyItsRequiredFlags() {
        for ((purpose, count) in listOf(
            DisplayPurpose.TASK to 6, DisplayPurpose.MAINTENANCE to 7, DisplayPurpose.PROBE to 8,
        )) {
            val requested = mutableListOf<String>()
            val mask = purpose.platformFlags(37, true) { name ->
                requested.add(name)
                1 shl names.indexOf(name)
            }
            assertEquals(names.take(count), requested)
            assertEquals((1 shl count) - 1, mask)
        }
    }

    @Test fun missingFlagStopsResolutionImmediately() {
        for (missing in names) {
            val requested = mutableListOf<String>()
            val cause = NoSuchFieldException(missing)
            val failure = assertThrows(IllegalStateException::class.java) {
                DisplayPurpose.PROBE.platformFlags(37, true) {
                    requested.add(it)
                    if (it == missing) throw cause
                    1
                }
            }
            assertEquals("displayUnsupported", failure.message)
            assertSame(cause, failure.cause)
            assertEquals(missing, requested.last())
        }
    }

    @Test fun deniedReflectionFailsEvenForTasks() {
        val failure = assertThrows(IllegalStateException::class.java) {
            DisplayPurpose.TASK.platformFlags(35, true) { throw SecurityException() }
        }
        assertEquals("displayUnsupported", failure.message)
    }

    @Test fun oldPlatformsSkipFocusAndTrustedFlagsEvenWithPermission() {
        assertCompatibleFlags(31, false)
        assertCompatibleFlags(31, true)
        assertCompatibleFlags(34, true)
    }

    @Test fun modernOrdinaryAppsDoNotRequestPrivilegedFlags() {
        assertCompatibleFlags(35, false)
        assertCompatibleFlags(37, false)
    }

    private fun assertCompatibleFlags(sdk: Int, trusted: Boolean) {
        fun mask(purpose: DisplayPurpose) = purpose.platformFlags(sdk, trusted) {
            error("Unexpected reflection for $it")
        }
        assertEquals(1 or 8, mask(DisplayPurpose.TASK))
        assertEquals(1 or 8 or 256, mask(DisplayPurpose.MAINTENANCE))
        assertEquals(1 or 8 or 256 or 2, mask(DisplayPurpose.PROBE))
    }
}
