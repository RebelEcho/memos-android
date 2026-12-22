package com.whtis.memosly.core.common

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Parses an RFC-3339 / ISO-8601 timestamp into [LocalDateTime].
 * Returns `null` when the input is blank or cannot be parsed, so callers can
 * degrade gracefully instead of crashing (memos 26.10+ may omit timestamps).
 */
fun String?.toLocalDateTimeOrNull(): LocalDateTime? {
    val text = this?.trim().orEmpty()
    if (text.isEmpty()) return null
    return runCatching { LocalDateTime.ofInstant(Instant.parse(text), ZoneId.systemDefault()) }
        .recoverCatching { OffsetDateTime.parse(text).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime() }
        .recoverCatching { LocalDateTime.parse(text) }
        .getOrNull()
}

fun String.toLocalDateTime(): LocalDateTime = toLocalDateTimeOrNull() ?: LocalDateTime.now()

/** Relative time string that renders as empty when the timestamp is missing. */
fun String?.toRelativeTimeOrEmpty(): String = toLocalDateTimeOrNull()?.toRelativeTimeString().orEmpty()

fun LocalDateTime.toRelativeTimeString(): String {
    val now = LocalDateTime.now()
    val minutes = java.time.Duration.between(this, now).toMinutes()
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 1440 -> "${minutes / 60}h ago"
        minutes < 10080 -> "${minutes / 1440}d ago"
        else -> format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    }
}

fun String.extractTags(): List<String> {
    val regex = Regex("""(?:^|\s)#([a-zA-Z0-9_/\-]+)""")
    return regex.findAll(this).map { it.groupValues[1] }.distinct().toList()
}

/**
 * Escapes a string for safe embedding inside a CEL double-quoted string literal.
 *
 * Memos' ListMemos filter parameter is CEL — interpolating raw user input lets a
 * stray `"` or `\` produce malformed expressions, so the server rejects the request
 * and search silently returns nothing. Only `\` and `"` need escaping for the
 * double-quoted form we use.
 */
fun String.escapeCelStringLiteral(): String =
    replace("\\", "\\\\").replace("\"", "\\\"")
