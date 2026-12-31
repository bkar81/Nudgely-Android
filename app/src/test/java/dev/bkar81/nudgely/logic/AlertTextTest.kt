package dev.bkar81.nudgely.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertTextTest {
    @Test fun labels() {
        assertEquals("5 minutes before", AlertText.label(5))
        assertEquals("1 hour before", AlertText.label(60))
        assertEquals("3 hours before", AlertText.label(180))
        assertEquals("90 minutes before", AlertText.label(90))
        assertEquals("1 day before", AlertText.label(1440))
        assertEquals("2 weeks before", AlertText.label(20160))
        assertEquals("In 30 minutes. Buy milk", AlertText.spoken(30, "Buy milk", "6:00 PM"))
        assertEquals("In 1 day, at 6:00 PM. Buy milk", AlertText.spoken(1440, "Buy milk", "6:00 PM"))
    }

    @Test fun whenTheyRing() {
        val due = 100 * 60 * MIN; val made = due - 10 * 60 * MIN
        // 30 minutes before rings at its time, once
        assertEquals(listOf(30), AlertText.dueNow(listOf(30, 1440), due, made, emptySet(), due - 30 * MIN + 5_000))
        assertEquals(emptyList<Int>(), AlertText.dueNow(listOf(30), due, made, setOf("$due:30"), due - 29 * MIN))
        // the day-before alert had passed before the note was made, so it never rings
        assertEquals(due - 30 * MIN, AlertText.nextAt(listOf(30, 1440), due, made, emptySet(), made + MIN))
        // a snooze made after the alert's time does not ring a late "in 30 minutes"
        assertEquals(emptyList<Int>(), AlertText.dueNow(listOf(30), due, due - 20 * MIN, emptySet(), due - 19 * MIN))
        // asleep for an hour: too late to say "in 30 minutes"
        assertEquals(emptyList<Int>(), AlertText.dueNow(listOf(90), due, made, emptySet(), due - 20 * MIN))
        assertNull(AlertText.nextAt(listOf(30), due, made, setOf("$due:30"), made))
    }
}
