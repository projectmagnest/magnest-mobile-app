package io.projectmagnest.trash.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** CORE-TRASH-2. */
class DaysLeftTest {

    private val now = Instant.fromEpochSeconds(1_000_000)

    @Test
    fun `a day that has begun counts`() {
        assertEquals(30, daysLeft(now + 30.days, now))
        assertEquals(30, daysLeft(now + 29.days + 1.hours, now))
        assertEquals(1, daysLeft(now + 1.hours, now))
    }

    @Test
    fun `what is overdue but still there has its last day`() = assertEquals(1, daysLeft(now - 2.hours, now))
}
