package com.github.kirer.agent.orchestrator

enum class SlashCommand {
    TASKS,
    APPROVALS,
    SKILLS,
    MEMORY,
    PROFILES,
    DOCTOR,
    EXPORT,
    CANCEL,
    NOTIFICATIONS,
    REPLY,
}

object SlashCommandParser {
    fun parse(input: String): SlashCommand? {
        val trimmed = input.trim()
        if (trimmed.takeWhile { !it.isWhitespace() }.equals("/reply", ignoreCase = true)) return SlashCommand.REPLY
        val token = trimmed.substringBefore(' ').lowercase()
        return when (token) {
            "/tasks" -> SlashCommand.TASKS
            "/approvals" -> SlashCommand.APPROVALS
            "/skills" -> SlashCommand.SKILLS
            "/memory" -> SlashCommand.MEMORY
            "/profiles" -> SlashCommand.PROFILES
            "/doctor" -> SlashCommand.DOCTOR
            "/export" -> SlashCommand.EXPORT
            "/cancel" -> SlashCommand.CANCEL
            "/notifications" -> SlashCommand.NOTIFICATIONS
            else -> null
        }
    }
}
