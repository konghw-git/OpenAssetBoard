package com.assetboard

import com.assetboard.domain.AppClock
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Screenshots are dated from today; this rule makes "today" one fixed Sunday evening, so a baseline
 * stays true on any day (a Sunday after 18:00 also shows the weekly review's nudge). Time still runs
 * monotonically from that instant, so anything that measures how long something took sees real
 * seconds without host NTP steps ever moving test time backwards. Demo data built in a test reads
 * [AppClock] too, or it would sit around the real date instead.
 */
class PinnedClock(private val at: LocalDateTime = PINNED) : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val previous = AppClock.clock
            val zone = ZoneId.systemDefault()
            val pinned = at.atZone(zone).toInstant()
            AppClock.clock = MonotonicClock(pinned, System.nanoTime(), zone)
            try {
                base.evaluate()
            } finally {
                AppClock.clock = previous
            }
        }
    }

    private class MonotonicClock(private val pinned: Instant, private val origin: Long, private val zone: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MonotonicClock(pinned, origin, zone)
        override fun instant(): Instant = pinned.plusNanos((System.nanoTime() - origin).coerceAtLeast(0L))
    }

    companion object {
        val PINNED: LocalDateTime = LocalDateTime.of(2026, 10, 25, 20, 30)
    }
}
