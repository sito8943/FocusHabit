package dev.sito8943.focushabit.core.sync

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/**
 * Server dates (from SitoNotas). ISO-8601 with offset (`2026-11-28T10:00:00.123456Z`);
 * a plain `LocalDateTime` is read as UTC. Cursors are stored as the server
 * wrote them and sent back as they are: its clock is the one that counts.
 */
internal object ServerTime {

    fun parse(value: String?): Instant? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            OffsetDateTime.parse(text).toInstant()
        } catch (_: DateTimeParseException) {
            try {
                LocalDateTime.parse(text).toInstant(ZoneOffset.UTC)
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }

    fun toEpochMillis(value: String?): Long? = parse(value)?.toEpochMilli()

    /** The newer of the two, comparing instants, not text. */
    fun max(a: String?, b: String?): String? {
        val pa = parse(a) ?: return b.takeIf { parse(it) != null }
        val pb = parse(b) ?: return a
        return if (pb.isAfter(pa)) b else a
    }
}
