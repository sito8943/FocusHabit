package dev.sito8943.focushabit.core.data

import android.util.Log
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime

private const val TAG = "HabitStorage"

/**
 * Parses a stored ISO date. A value that does not parse is logged (table, column and row id;
 * never the value) and returns `null`: the caller decides what to drop or flag.
 */
internal fun parseStoredDate(raw: String, table: String, column: String, rowId: Long): LocalDate? =
    try {
        LocalDate.parse(raw)
    } catch (error: DateTimeException) {
        Log.w(TAG, "Unreadable date in $table.$column (row $rowId)", error)
        null
    }

/** Same as [parseStoredDate] for a stored `HH:mm` time. */
internal fun parseStoredTime(raw: String, table: String, column: String, rowId: Long): LocalTime? =
    try {
        LocalTime.parse(raw)
    } catch (error: DateTimeException) {
        Log.w(TAG, "Unreadable time in $table.$column (row $rowId)", error)
        null
    }
