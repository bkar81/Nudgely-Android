package dev.bkar81.nudgely.logic

// Nudgely · plain-English time parser · © BYK. All Rights Reserved.
import java.util.Calendar
import java.util.Locale

data class Parsed(val title: String, val due: Long, val repeat: String?, val hadTime: Boolean, val hadDate: Boolean, val relative: Boolean = false)
sealed class Reply { object Done : Reply(); object Tomorrow : Reply(); object Delete : Reply(); object Stop : Reply(); data class Snooze(val minutes: Int?) : Reply() }

object Parser {
    private val NUM = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "twenty five" to 25, "thirty" to 30,
        "forty" to 40, "forty five" to 45, "fifty" to 50, "sixty" to 60, "ninety" to 90, "couple" to 2, "few" to 3)
    private val DAYS = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")
    private const val DAY_RE = "(sun(?:day)?|mon(?:day)?|tue(?:s|sday)?|wed(?:nesday)?|thu(?:rs|rsday)?|fri(?:day)?|sat(?:urday)?)"
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private const val MON_RE = "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    const val NUMW = "(\\d+(?:\\.\\d+)?|a|an|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty(?: five)?|thirty|forty(?: five)?|fifty|sixty|ninety|couple(?: of)?|few)"
    private val PARTS = mapOf("morning" to 9, "afternoon" to 14, "evening" to 18, "night" to 21, "tonight" to 21)
    private const val DAY = 86_400_000L

    private fun dayIndex(w: String): Int = DAYS.indexOf(w.take(3))
    fun num(w0: String): Double { val w = w0.removeSuffix(" of"); return w.toDoubleOrNull() ?: (NUM[w] ?: 0).toDouble() }
    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }
    fun sod(t: Long): Long = cal(t).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    fun addDays(t: Long, n: Int): Long = cal(t).apply { add(Calendar.DAY_OF_MONTH, n) }.timeInMillis
    fun setHM(t: Long, h: Int, m: Int): Long = cal(t).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.HOUR_OF_DAY, h); add(Calendar.MINUTE, m) }.timeInMillis
    fun dow(t: Long): Int = cal(t).get(Calendar.DAY_OF_WEEK) - 1
    private fun hourOf(t: Long) = cal(t).get(Calendar.HOUR_OF_DAY)
    private fun ymdDate(y: Int, mo: Int, d: Int): Long = Calendar.getInstance().apply { clear(); set(y, mo, d, 0, 0, 0) }.timeInMillis
    private fun year(t: Long) = cal(t).get(Calendar.YEAR)
    private fun month(t: Long) = cal(t).get(Calendar.MONTH)

    fun parse(input: String, now: Long = System.currentTimeMillis(), defaultMinutes: Int = 15, morningHour: Int = 9): Parsed {
        val raw = input.trim()
        var t = " " + raw.lowercase(Locale.ROOT).replace('\u2019', '\'').replace(Regex("\\s+"), " ") + " "
        var keep = " " + raw.replace(Regex("\\s+"), " ") + " "
        if (keep.length != t.length) keep = t // a letter changed length when lower-cased; keep it simple
        var date: Long? = null; var hour: Int? = null; var minute = 0; var rel: Double? = null; var repeat: String? = null
        var explicitAmPm = false; var part: String? = null

        fun cut(re: Regex, fn: (MatchResult) -> Boolean): Boolean {
            val m = re.find(t) ?: return false
            if (!fn(m)) return false
            val a = m.range.first; val b = m.range.last + 1
            t = t.substring(0, a) + " " + t.substring(b)
            keep = keep.substring(0, a) + " " + keep.substring(b)
            return true
        }
        fun g(m: MatchResult, i: Int): String? = m.groups[i]?.value
        fun nextDow(i: Int, allowToday: Boolean): Long {
            val d = sod(now); var diff = (i - dow(d) + 7) % 7
            if (diff == 0 && !allowToday) diff = 7
            return addDays(d, diff)
        }
        fun mkDate(d: Int, mon: String, y: String?): Long {
            val mo = MONTHS.indexOf(mon.take(3))
            var x = ymdDate(y?.toInt() ?: year(now), mo, d)
            if (y == null && x < sod(now)) x = ymdDate(year(x) + 1, mo, d)
            return x
        }

        cut(Regex("^ (?:hey nudgely,? |ok nudgely,? )?(?:please )?(?:remind me (?:to |about |that i (?:have|need) to |that |of )?|nudge me (?:to |about )?|ping me (?:to |about )?|don't let me forget (?:to )?|don't forget (?:to )?|i (?:need|have|want|got) to |i should |tell me to |note:? |add )")) { true }

        // "Every Sunday remind me to clean the fridge": the ask can come after the time words too
        cut(Regex(" (?:please )?(?:remind|nudge|ping) me (?:to |about |of |that i (?:have|need) to |that )?")) { true }

        cut(Regex(" every (?:other|alternate|second) day ")) { repeat = "2880m"; true }
        cut(Regex(" every (\\d+|two|three|four|five|six|seven|ten|fifteen|twenty|thirty) (days?|weeks?) ")) { m ->
            val n = num(g(m, 1)!!).toInt(); if (n < 1) return@cut false
            repeat = "${n * (if (g(m, 2)!!.startsWith("w")) 10080 else 1440)}m"; true
        }
        cut(Regex(" every (?:fortnight|other week|alternate week|two weeks) ")) { repeat = "20160m"; true }
        cut(Regex(" (?:every ?day|daily)(?: at)? ")) { repeat = "daily"; true }
        cut(Regex(" every (?:week ?days?|weekday) ")) { repeat = "weekdays"; true }
        cut(Regex(" every $DAY_RE ")) { m -> repeat = "weekly"; date = nextDow(dayIndex(g(m, 1)!!), true); true }
        cut(Regex(" (?:every week|weekly) ")) { repeat = "weekly"; true }
        cut(Regex(" (?:every month|monthly) ")) { repeat = "monthly"; true }
        cut(Regex(" every (morning|afternoon|evening|night) ")) { m -> repeat = "daily"; part = g(m, 1); true }
        cut(Regex(" every (\\d+) (minutes?|mins?|hours?|hrs?) ")) { m ->
            val n = g(m, 1)!!.toInt(); val mins = if (g(m, 2)!!.startsWith("h")) n * 60 else n
            repeat = "${mins}m"; rel = mins.toDouble(); true
        }

        cut(Regex(" (?:in|after|within) (?:a |an )?half (?:an? )?hour ")) { rel = 30.0; true }
        cut(Regex(" (?:in|after) (?:an |one )?hour and (?:a )?half ")) { rel = 90.0; true }
        cut(Regex(" (?:in|after) $NUMW ?(minutes?|mins?|min|m|hours?|hrs?|hr|h|days?|weeks?)(?: time| from now)? ")) { m ->
            val n = num(g(m, 1)!!); if (n == 0.0) return@cut false
            val u = g(m, 2)!!
            when {
                u.startsWith("m") -> rel = n
                u.startsWith("h") -> rel = n * 60
                u.startsWith("d") -> { date = addDays(sod(now), n.toInt()); rel = null }
                else -> date = addDays(sod(now), n.toInt() * 7)
            }
            true
        }
        cut(Regex(" $NUMW (minutes?|mins|hours?|hrs) (?:from now|later) ")) { m ->
            val n = num(g(m, 1)!!); if (n == 0.0) return@cut false
            rel = if (g(m, 2)!!.startsWith("h")) n * 60 else n; true
        }

        cut(Regex(" (?:the )?day after tomorrow ")) { date = addDays(sod(now), 2); true }
        cut(Regex(" (?:tomorrow|tmrw|tmr|tomorow)(?: (morning|afternoon|evening|night))? ")) { m -> date = addDays(sod(now), 1); g(m, 1)?.let { part = it }; true }
        cut(Regex(" today ")) { date = sod(now); true }
        cut(Regex(" tonight ")) { date = sod(now); part = "tonight"; true }
        cut(Regex(" this (morning|afternoon|evening) ")) { m -> date = sod(now); part = g(m, 1); true }
        cut(Regex(" next week ")) { var d = nextDow(1, false); if (d - sod(now) < DAY * 2) d = addDays(d, 7); date = d; true }
        cut(Regex(" next month ")) { date = cal(sod(now)).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, 1) }.timeInMillis; true }
        cut(Regex(" (?:on )?(?:(next|this|coming) )?$DAY_RE(?: (morning|afternoon|evening|night))? ")) { m ->
            val i = dayIndex(g(m, 2)!!); if (i < 0) return@cut false
            var d = nextDow(i, false)
            if (g(m, 1) == "next" && d - sod(now) < DAY * 7 && i == dow(now)) d = addDays(sod(now), 7)
            date = d; g(m, 3)?.let { part = it }; true
        }
        cut(Regex(" (?:on )?(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? $MON_RE(?: (\\d{4}))? ")) { m -> date = mkDate(g(m, 1)!!.toInt(), g(m, 2)!!, g(m, 3)); true }
        cut(Regex(" (?:on )?$MON_RE (\\d{1,2})(?:st|nd|rd|th)?(?:,? (\\d{4}))? ")) { m -> date = mkDate(g(m, 2)!!.toInt(), g(m, 1)!!, g(m, 3)); true }
        cut(Regex(" (?:on )?(\\d{1,2})[/\\-.](\\d{1,2})(?:[/\\-.](\\d{2,4}))? ")) { m ->
            val d = g(m, 1)!!.toInt(); val mo = g(m, 2)!!.toInt() - 1; if (d > 31 || mo > 11 || mo < 0) return@cut false
            val ys = g(m, 3); val y = if (ys != null) (if (ys.toInt() < 100) 2000 + ys.toInt() else ys.toInt()) else year(now)
            var x = ymdDate(y, mo, d); if (ys == null && x < sod(now)) x = ymdDate(y + 1, mo, d); date = x; true
        }
        cut(Regex(" (?:on )?(?:the )?(\\d{1,2})(?:st|nd|rd|th) ")) { m ->
            val d = g(m, 1)!!.toInt(); if (d < 1 || d > 31) return@cut false
            var x = ymdDate(year(now), month(now), d)
            if (x < sod(now)) x = cal(x).apply { add(Calendar.MONTH, 1) }.timeInMillis
            date = x; true
        }

        cut(Regex(" (?:at |by |around )?(noon|midday|mid day) ")) { hour = 12; explicitAmPm = true; true }
        cut(Regex(" (?:at |by )?midnight ")) { hour = 23; minute = 59; explicitAmPm = true; true }
        cut(Regex(" (?:at |by |around |@ ?)?(\\d{1,2})(?:[:.](\\d{2}))? ?(a\\.?m\\.?|p\\.?m\\.?)(?= |$)")) { m ->
            val h = g(m, 1)!!.toInt(); if (h > 12) return@cut false
            hour = h % 12 + (if (g(m, 3)!!.startsWith("p")) 12 else 0); minute = g(m, 2)?.toInt() ?: 0; explicitAmPm = true; true
        }
        cut(Regex(" (?:at |by |around |@ ?)?(\\d{1,2})[:.](\\d{2})(?: (?:hrs|hours))? ")) { m ->
            val h = g(m, 1)!!.toInt(); val mi = g(m, 2)!!.toInt(); if (h > 23 || mi > 59) return@cut false
            hour = h; minute = mi; explicitAmPm = h > 12 || h == 0; true
        }
        cut(Regex(" (?:at |by |around )(\\d{1,2})(?: o'? ?clock)? ")) { m ->
            val h = g(m, 1)!!.toInt(); if (h > 23) return@cut false
            hour = h; minute = 0; explicitAmPm = h > 12 || h == 0; true
        }
        cut(Regex(" (\\d{1,2}) o'? ?clock ")) { m -> hour = g(m, 1)!!.toInt(); minute = 0; true }
        cut(Regex(" (?:in the )?(morning|afternoon|evening|night) ")) { m -> part = g(m, 1); true }
        if (hour == null) cut(Regex(" (?:at|by|before|after) (breakfast|lunch|dinner)(?: time)? ")) { m ->
            hour = mapOf("breakfast" to 8, "lunch" to 13, "dinner" to 20)[g(m, 1)]; explicitAmPm = true; true
        }

        if (part != null && hour != null && !explicitAmPm) {
            if (part != "morning" && hour!! < 12) hour = hour!! + 12
            explicitAmPm = true
        }
        if (part != null && hour == null) { hour = if (part == "morning") morningHour else PARTS[part] ?: 9; minute = 0; explicitAmPm = true }

        val hadTime = hour != null || rel != null; val hadDate = date != null
        var due: Long
        if (rel != null) due = now + (rel!! * 60000).toLong()
        else if (hour != null) {
            val h = hour!!
            val base = date ?: sod(now)
            due = setHM(base, h, minute)
            if (!explicitAmPm && h in 1..12) {
                if (date == null) {
                    var alt = setHM(base, h % 12 + 12, minute)
                    if (h == 12) alt = addDays(setHM(base, 0, minute), 1)
                    if (due <= now && alt > now) due = alt
                } else if (h <= 6) due = setHM(base, h + 12, minute)
            }
            if (date == null && due <= now) due = addDays(due, 1)
        } else if (date != null) {
            due = setHM(date!!, morningHour, 0)
            if (due <= now) due = now + defaultMinutes * 60000L
        } else due = now + defaultMinutes * 60000L
        if (repeat == "weekdays") while (dow(due) == 0 || dow(due) == 6) due = addDays(due, 1)

        var title = keep.replace(Regex("\\s+"), " ")
            .replaceFirst(Regex("^[\\s,.;:-]*(?:to |about |that |for )?", RegexOption.IGNORE_CASE), "")
            .replaceFirst(Regex("\\s+(?:at|on|by|in|for|to|and|the)\\s*$", RegexOption.IGNORE_CASE), "")
            .replaceFirst(Regex("^\\s*(?:at|on|by)\\s+", RegexOption.IGNORE_CASE), "")
            .replaceFirst(Regex("[\\s,.;:!-]+$"), "").trim()
        if (title.isNotEmpty()) title = title[0].uppercase() + title.substring(1)
        return Parsed(title.ifEmpty { raw }, due, repeat, hadTime, hadDate, rel != null)
    }

    fun nextRepeat(due: Long, repeat: String?, now: Long = System.currentTimeMillis()): Long? {
        val c = cal(due); var guard = 0
        do {
            when {
                repeat == "daily" -> c.add(Calendar.DAY_OF_MONTH, 1)
                repeat == "weekly" -> c.add(Calendar.DAY_OF_MONTH, 7)
                repeat == "monthly" -> c.add(Calendar.MONTH, 1)
                repeat == "weekdays" -> do { c.add(Calendar.DAY_OF_MONTH, 1) } while (c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY || c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY)
                repeat != null && Regex("^\\d+m$").matches(repeat) -> c.add(Calendar.MINUTE, repeat.dropLast(1).toInt())
                else -> return null
            }
        } while (c.timeInMillis <= now && ++guard < 2000)
        return c.timeInMillis
    }

    fun parseReply(text: String): Reply? {
        val t = " " + text.lowercase(Locale.ROOT).replace(Regex("[,.!?]"), " ") + " "
        if (Regex("^ *(no|nope|nah|not yet|not done|haven'?t|didn'?t|i haven'?t|i didn'?t|not now)\\b").containsMatchIn(t)) return Reply.Snooze(null)
        if (Regex(" (stop asking|stop reminding|don'?t ask) ").containsMatchIn(t)) return Reply.Stop
        if (Regex(" (done|did it|finished|completed|yes|ok done|got it|mark (it )?done|tick) ").containsMatchIn(t)) return Reply.Done
        if (Regex(" (tomorrow|move to tomorrow) ").containsMatchIn(t)) return Reply.Tomorrow
        Regex(" (?:snooze|later|remind me again|again)?(?: (?:for|in|after))? $NUMW ?(minutes?|mins?|hours?|hrs?) ").find(t)?.let { m ->
            val n = num(m.groupValues[1]); if (n > 0) return Reply.Snooze(if (m.groupValues[2].startsWith("h")) (n * 60).toInt() else n.toInt())
        }
        if (Regex(" (half an hour|half hour) ").containsMatchIn(t)) return Reply.Snooze(30)
        if (Regex(" (snooze|later|not now|remind me later|again) ").containsMatchIn(t)) return Reply.Snooze(null)
        if (Regex(" (delete|remove|cancel) ").containsMatchIn(t)) return Reply.Delete
        return null
    }

    /** "what's on today" → "today" / "tomorrow"; null when it isn't a question. */
    fun isQuery(text: String): String? {
        val t = text.lowercase(Locale.ROOT)
        if (Regex("^(what'?s|what is|what are|show|read|tell me|list|any|do i have)\\b").containsMatchIn(t) &&
            Regex("(today|tomorrow|schedule|agenda|plan|day|reminders?|events?|calendar|pending)").containsMatchIn(t)) {
            return if (t.contains("tomorrow")) "tomorrow" else "today"
        }
        return null
    }
}
