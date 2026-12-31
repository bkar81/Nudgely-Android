package dev.bkar81.nudgely.voice

// Nudgely · writes numbers and times out in words for the natural voices · © BYK. All Rights Reserved.
// Pure Kotlin, unit tested.

object SpeechText {
    private val ONES = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
        "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
    private val ORD = mapOf("one" to "first", "two" to "second", "three" to "third", "five" to "fifth", "eight" to "eighth", "nine" to "ninth", "twelve" to "twelfth")

    fun words(n0: Long): String {
        if (n0 < 0) return "minus " + words(-n0)
        val n = n0
        if (n < 20) return ONES[n.toInt()]
        if (n < 100) return TENS[(n / 10).toInt()] + if (n % 10 != 0L) " " + ONES[(n % 10).toInt()] else ""
        if (n < 1000) return ONES[(n / 100).toInt()] + " hundred" + if (n % 100 != 0L) " and " + words(n % 100) else ""
        // Indian style for lakhs and crores reads naturally here
        if (n < 100_000) return words(n / 1000) + " thousand" + rest(n % 1000)
        if (n < 10_000_000) return words(n / 100_000) + " lakh" + rest(n % 100_000)
        return words(n / 10_000_000) + " crore" + rest(n % 10_000_000)
    }
    private fun rest(r: Long) = if (r == 0L) "" else if (r < 100) " and " + words(r) else " " + words(r)

    fun ordinal(n: Long): String {
        val w = words(n); val last = w.substringAfterLast(' ')
        val o = ORD[last] ?: if (last.endsWith("y")) last.dropLast(1) + "ieth" else last + "th"
        return w.dropLast(last.length) + o
    }

    private fun year(y: Int): String = if (y in 2000..2009) words(y.toLong()) else if (y in 1100..2099) words((y / 100).toLong()) + " " + (if (y % 100 == 0) "hundred" else if (y % 100 < 10) "oh " + words((y % 100).toLong()) else words((y % 100).toLong())) else words(y.toLong())

    /** The person's "say it as" fixes: a word or phrase, and how Nudgely should say it. Set from Settings. */
    @Volatile var rules: List<Pair<String, String>> = emptyList()

    /** Applies the "say it as" fixes, whole words only, in any letter case. Used for every voice, the Android one too. */
    fun sayAs(text: String, r: List<Pair<String, String>> = rules): String {
        var t = text
        for ((w, say) in r.sortedByDescending { it.first.length }) {
            val word = w.trim(); if (word.isEmpty() || say.isBlank()) continue
            t = t.replace(Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE), Regex.escapeReplacement(say.trim()))
        }
        return t
    }

    /** Text ready for a neural voice: "Dentist at 5:30 PM, ₹500" → "Dentist at five thirty P M, five hundred rupees" */
    fun prepare(text: String): String {
        var t = " " + sayAs(text).replace('\u2019', '\'').replace('\u00b7', ',').replace(Regex("[\u201c\u201d\"]"), "") + " "
        t = t.replace("&", " and ").replace(Regex("(?<=\\d)\\s*%"), " percent")
        t = t.replace(Regex("(?:\u20b9|rs\\.?|inr)\\s*(\\d[\\d,]*(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)) { m -> m.groupValues[1] + " rupees" }
        t = t.replace(Regex("\\$\\s*(\\d[\\d,]*(?:\\.\\d+)?)")) { m -> m.groupValues[1] + " dollars" }
        // times: 5:30 pm, 10:05, 9 am
        t = t.replace(Regex("\\b(\\d{1,2})[:.](\\d{2})\\s*([ap])\\.?\\s?m\\b\\.?", RegexOption.IGNORE_CASE)) { m -> clock(m.groupValues[1].toInt(), m.groupValues[2].toInt()) + " " + ampm(m.groupValues[3]) }
        t = t.replace(Regex("\\b(\\d{1,2})\\s*([ap])\\.?\\s?m\\b\\.?", RegexOption.IGNORE_CASE)) { m -> words(m.groupValues[1].toLong()) + " " + ampm(m.groupValues[2]) }
        t = t.replace(Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b")) { m -> clock(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }
        // dates and ordinals: 5th, 21st
        t = t.replace(Regex("\\b(\\d{1,3})(?:st|nd|rd|th)\\b", RegexOption.IGNORE_CASE)) { m -> ordinal(m.groupValues[1].toLong()) }
        t = t.replace(Regex("\\b(1[1-9]\\d\\d|20\\d\\d)\\b")) { m -> year(m.groupValues[1].toInt()) }
        // plain numbers, with commas and decimals
        t = t.replace(Regex("\\b\\d[\\d,]*(?:\\.\\d+)?\\b")) { m ->
            val v = m.value.replace(",", "")
            val whole = v.substringBefore('.').toLongOrNull() ?: return@replace m.value
            words(whole) + if ('.' in v) " point " + v.substringAfter('.').map { ONES[it - '0'] }.joinToString(" ") else ""
        }
        t = t.replace(Regex("\\bkg\\b", RegexOption.IGNORE_CASE), "kilos").replace(Regex("\\bkm\\b", RegexOption.IGNORE_CASE), "kilometres")
            .replace(Regex("\\bmins?\\b", RegexOption.IGNORE_CASE), "minutes").replace(Regex("\\bhrs?\\b", RegexOption.IGNORE_CASE), "hours")
            .replace(Regex("\\bemi\\b", RegexOption.IGNORE_CASE), "E M I").replace(Regex("\\bdr\\.\\s", RegexOption.IGNORE_CASE), "doctor ")
        return t.replace(Regex("\\s+"), " ").replace(Regex(" ([,.;:!?])"), "$1").trim()
    }

    private fun ampm(c: String) = if (c.lowercase() == "a") "A M" else "P M"
    private fun clock(h: Int, m: Int): String = words(h.toLong()) + when { m == 0 -> ""; m < 10 -> " oh " + words(m.toLong()); else -> " " + words(m.toLong()) }

    /** Splits long text into sentences, so speech can start before all of it is made. */
    fun sentences(text: String): List<String> =
        text.split(Regex("(?<=[.!?;:])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }.flatMap { s ->
            if (s.length <= 220) listOf(s) else s.split(Regex(",\\s+")).fold(mutableListOf<String>()) { acc, p -> if (acc.isNotEmpty() && acc.last().length + p.length < 200) acc[acc.size - 1] = acc.last() + ", " + p else acc.add(p); acc }
        }
}
