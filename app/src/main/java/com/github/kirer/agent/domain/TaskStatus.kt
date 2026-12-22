package com.github.kirer.agent.domain

enum class TaskStatus {
    QUEUED,
    RUNNING,
    WAITING_RESOURCE,
    WAITING_USER,
    PAUSED_BY_USER,
    CHECKPOINTED,
    RECOVERING,
    NEEDS_RECONCILIATION,
    SUCCEEDED,
    FAILED,
    CANCELLED,
    ;

    val isTerminal: Boolean
        get() = this == SUCCEEDED || this == FAILED || this == CANCELLED

    val isWaiting: Boolean
        get() = this == WAITING_RESOURCE ||
            this == WAITING_USER ||
            this == PAUSED_BY_USER ||
            this == NEEDS_RECONCILIATION ||
            this == CHECKPOINTED
}
