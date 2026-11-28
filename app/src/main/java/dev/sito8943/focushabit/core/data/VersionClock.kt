package dev.sito8943.focushabit.core.data

import java.util.concurrent.atomic.AtomicLong

/**
 * Monotonic `local_version` (from SitoNotas). Starts from the clock so it
 * survives a process restart (stored versions are smaller) and never repeats
 * even if two edits land in the same millisecond.
 */
class VersionClock(private val now: () -> Long = System::currentTimeMillis) {
    private val last = AtomicLong(0)

    fun next(): Long = last.updateAndGet { previous -> maxOf(previous + 1, now()) }
}
