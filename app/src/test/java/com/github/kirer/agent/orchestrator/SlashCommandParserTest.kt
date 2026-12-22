package com.github.kirer.agent.orchestrator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlashCommandParserTest {
    @Test
    fun parsesKnownCommandsWithWhitespaceAndCase() {
        assertEquals(SlashCommand.TASKS, SlashCommandParser.parse("  /tasks "))
        assertEquals(SlashCommand.DOCTOR, SlashCommandParser.parse("/doctor"))
        assertEquals(SlashCommand.CANCEL, SlashCommandParser.parse("/CANCEL now"))
        assertEquals(SlashCommand.NOTIFICATIONS, SlashCommandParser.parse("/notifications"))
        assertEquals(SlashCommand.REPLY, SlashCommandParser.parse("/reply 0 hello"))
    }

    @Test
    fun rejectsUnknownCommand() {
        assertNull(SlashCommandParser.parse("/unknown"))
        assertNull(SlashCommandParser.parse("hello"))
    }
}
