package com.github.kirer.agent.notification

internal enum class NotificationReadStatus { OK, DISCONNECTED, FAILED }

internal data class NotificationSnapshot<T>(val items: List<T>, val status: NotificationReadStatus)

internal fun <T, R : Any> readNotifications(
    read: (() -> Array<out T>?)?,
    parse: (T) -> R?,
): NotificationSnapshot<R> {
    if (read == null) return NotificationSnapshot(emptyList(), NotificationReadStatus.DISCONNECTED)
    val source = try {
        read()
    } catch (_: Exception) {
        null
    } ?: return NotificationSnapshot(emptyList(), NotificationReadStatus.FAILED)

    var failed = false
    val items = source.mapNotNull { item ->
        try {
            parse(item)
        } catch (_: Exception) {
            failed = true
            null
        }
    }
    val status = if (failed && items.isEmpty()) NotificationReadStatus.FAILED else NotificationReadStatus.OK
    return NotificationSnapshot(items, status)
}
