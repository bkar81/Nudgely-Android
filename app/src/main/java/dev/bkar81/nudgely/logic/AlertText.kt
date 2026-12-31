package dev.bkar81.nudgely.logic

// Nudgely · words for the alerts before a reminder · © BYK. All Rights Reserved.

object AlertText {
    /** The quick choices under "Add alert", in minutes before. */
    val PRESETS = listOf(5, 10, 15, 30, 45, 60, 180, 720, 1440, 10080)
    val UNITS = listOf(1 to "minutes", 60 to "hours", 1440 to "days", 10080 to "weeks")

    /** "30 minutes", "1 hour", "3 hours", "1 day", "2 weeks" */
    fun span(m: Int): String {
        fun p(k: Int, w: String) = "$k $w" + if (k == 1) "" else "s"
        return when {
            m >= 10080 && m % 10080 == 0 -> p(m / 10080, "week")
            m >= 1440 && m % 1440 == 0 -> p(m / 1440, "day")
            m >= 60 && m % 60 == 0 -> p(m / 60, "hour")
            else -> p(m, "minute")
        }
    }
    fun label(m: Int) = span(m) + " before"

    /** What the early alert says: "In 30 minutes. Buy a milk packet." A day or more ahead also names the time. */
    fun spoken(m: Int, title: String, at: String) = "In ${span(m)}" + (if (m >= 1440) ", at $at" else "") + ". " + title

    /** The early alerts that should ring now: their time has come in the last [grace] ms, after the note was last changed. */
    fun dueNow(offsets: List<Int>, due: Long, updated: Long, given: Set<String>, now: Long, grace: Long = 15 * MIN): List<Int> =
        offsets.filter { m -> val t = due - m * MIN; t <= now && now - t <= grace && t >= updated - 1_000 && due > now && "$due:$m" !in given }

    /** When the next early alert rings, or null. */
    fun nextAt(offsets: List<Int>, due: Long, updated: Long, given: Set<String>, now: Long): Long? =
        offsets.map { m -> m to due - m * MIN }.filter { (m, t) -> t > now && t >= updated - 1_000 && "$due:$m" !in given }.minOfOrNull { it.second }
}
