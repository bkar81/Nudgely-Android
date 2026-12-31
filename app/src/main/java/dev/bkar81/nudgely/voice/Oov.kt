package dev.bkar81.nudgely.voice

// Nudgely · says words the natural voice's word list doesn't know (names, plurals, new words) · © BYK. All Rights Reserved.
// Pure Kotlin, unit tested. The natural voice skips any word missing from its word list, so "Call Karthik"
// would come out as "Call". These rules build a pronunciation for such words, which is saved in an extra word list.

object Oov {
    private val WORD = Regex("[A-Za-z]+(?:'[A-Za-z]+)*")
    private val VOWELS = setOf("æ", "ɑ", "ɛ", "ɪ", "i", "ʊ", "u", "ʌ", "ə", "ɔ", "ɜ", "A", "I", "O", "W", "Y", "ɚ", "ᵻ", "ɐ", "ɒ")
    private val VOICELESS = setOf("p", "t", "k", "f", "θ")
    private val SIBILANT = setOf("s", "z", "ʃ", "ʒ", "ʧ", "ʤ")
    private val PAST_T = setOf("p", "k", "f", "θ", "s", "ʃ", "ʧ")

    /** The words in [text] as the voice looks them up (lower case), with whether they were written in capitals. */
    fun words(text: String): Map<String, Boolean> {
        val out = LinkedHashMap<String, Boolean>()
        for (m in WORD.findAll(text)) {
            val w = m.value
            val caps = w.length in 2..5 && w.all { it.isUpperCase() }
            val k = w.lowercase()
            out[k] = (out[k] ?: false) || caps
        }
        return out
    }

    /** Every word list entry that might help say [w]: stems, parts and letters. */
    fun candidates(w: String): Set<String> {
        val s = LinkedHashSet<String>()
        s.add(w)
        for (st in stems(w)) { s.add(st.first); for (st2 in stems(st.first)) s.add(st2.first) }
        if (w.length >= 6) for (i in 3..w.length - 3) { s.add(w.substring(0, i)); s.add(w.substring(i)) }
        for (c in w) if (c.isLetter()) s.add(c.toString())
        return s
    }

    /** (stem, suffix kind) pairs to try, in order. */
    private fun stems(w: String): List<Pair<String, String>> {
        val l = mutableListOf<Pair<String, String>>()
        fun add(st: String, k: String) { if (st.length >= 2) l.add(st to k) }
        if (w.endsWith("'s")) add(w.dropLast(2), "s")
        if (w.endsWith("s'")) add(w.dropLast(1), "s")
        if (w.endsWith("ies")) add(w.dropLast(3) + "y", "s")
        if (w.endsWith("s") && !w.endsWith("ss")) { add(w.dropLast(1), "s"); if (w.endsWith("es")) add(w.dropLast(2), "s") }
        if (w.endsWith("ied")) add(w.dropLast(3) + "y", "d")
        if (w.endsWith("ed")) { add(w.dropLast(1), "d"); add(w.dropLast(2), "d"); if (w.length > 5 && w[w.length - 3] == w[w.length - 4]) add(w.dropLast(3), "d") }
        if (w.endsWith("ing")) { add(w.dropLast(3), "ing"); add(w.dropLast(3) + "e", "ing"); if (w.length > 6 && w[w.length - 4] == w[w.length - 5]) add(w.dropLast(4), "ing") }
        if (w.endsWith("ily")) add(w.dropLast(3) + "y", "ly")
        if (w.endsWith("ly")) add(w.dropLast(2), "ly")
        if (w.endsWith("ers")) { add(w.dropLast(3), "ers"); add(w.dropLast(2), "ers") }
        if (w.endsWith("er")) { add(w.dropLast(2), "er"); add(w.dropLast(1), "er") }
        if (w.endsWith("ness")) add(w.dropLast(4), "ness")
        if (w.endsWith("ful")) add(w.dropLast(3), "ful")
        return l
    }

    private fun toks(p: String) = p.trim().split(' ').filter { it.isNotEmpty() }
    private fun lastSound(p: String) = toks(p).lastOrNull { it != "ˈ" && it != "ˌ" && it != "ː" } ?: ""

    private fun suffix(stem: String, kind: String): String {
        val last = lastSound(stem)
        return when (kind) {
            "s" -> stem + if (last in SIBILANT) " ɪ z" else if (last in VOICELESS) " s" else " z"
            "d" -> stem + if (last == "t" || last == "d") " ɪ d" else if (last in PAST_T) " t" else " d"
            "ing" -> "$stem ɪ ŋ"
            "ly" -> "$stem l i"
            "er" -> "$stem ə ɹ"
            "ers" -> "$stem ə ɹ z"
            "ness" -> "$stem n ə s"
            "ful" -> "$stem f ə l"
            else -> stem
        }
    }

    /** Lowers the main stress of a second word part, so a joined word has one main stress. */
    private fun soften(p: String) = p.replace("ˈ", "ˌ")

    /**
     * A pronunciation for [w], or null when it is already known. [known] holds the word list entries for
     * [candidates] (word to sounds). [tokens] are the sounds the voice can make. [caps]: written in capitals (spell it out).
     */
    fun build(w: String, caps: Boolean, known: Map<String, String>, tokens: Set<String>): String? {
        if (known.containsKey(w)) return null  // the voice already knows it (never change a known word)
        val p = when {
            caps -> w.mapNotNull { known[it.toString()] }.takeIf { it.size == w.length }?.joinToString(" ")
            else -> null
        } ?: stems(w).firstNotNullOfOrNull { (st, k) -> known[st]?.let { suffix(it, k) } }
          ?: stems(w).firstNotNullOfOrNull { (st, k) -> stems(st).firstNotNullOfOrNull { (st2, k2) -> known[st2]?.let { suffix(suffix(it, k2), k) } } }
          ?: stems(w).firstNotNullOfOrNull { (st, k) -> if (k == "s" && st.length >= 4 && w.endsWith("'s")) suffix(joined(st, known) ?: guess(st), k) else null }
          ?: joined(w, known)
          ?: guess(w)
        val ok = toks(p).filter { it in tokens }
        return if (ok.any { it in VOWELS }) ok.joinToString(" ") else null
    }

    private fun joined(w: String, known: Map<String, String>): String? {
        if (w.length < 6) return null
        for (i in (3..w.length - 3).sortedByDescending { minOf(it, w.length - it) }) {
            val a = known[w.substring(0, i)]; val b = known[w.substring(i)]
            if (a != null && b != null) return a + " " + soften(b)
        }
        return null
    }

    // ---- spelling to sounds, for names and new words ----
    private val MULTI = listOf(
        "tch" to "ʧ", "sch" to "s k", "igh" to "I", "eigh" to "A",
        "th" to "θ", "sh" to "ʃ", "ch" to "ʧ", "ph" to "f", "ck" to "k", "ng" to "ŋ", "qu" to "k w", "wh" to "w",
        "kh" to "k", "gh" to "g", "dh" to "d", "bh" to "b", "zh" to "ʒ",
        "iy" to "i j", "ee" to "i", "ea" to "i", "oo" to "u", "ou" to "W", "ow" to "O", "ai" to "A", "ay" to "A", "ei" to "A", "ey" to "A",
        "oa" to "O", "oi" to "Y", "oy" to "Y", "au" to "ɔ", "aw" to "ɔ", "ie" to "i", "ue" to "u", "aa" to "ɑ", "ii" to "i", "uu" to "u",
        "ar" to "ɑ ɹ", "er" to "ɜ ɹ", "ir" to "ɜ ɹ", "ur" to "ɜ ɹ", "or" to "ɔ ɹ",
    ).sortedByDescending { it.first.length }

    /** A rough English reading of the spelling: "karthik" → k ˈɑ ɹ θ ɪ k. */
    fun guess(w0: String): String {
        var w = w0.lowercase().filter { it in 'a'..'z' }
        if (w.length > 3 && w.endsWith("e") && w[w.length - 2] !in "aeiouy") w = w.dropLast(1)
        val out = mutableListOf<String>()
        var i = 0
        while (i < w.length) {
            val m = MULTI.firstOrNull { w.startsWith(it.first, i) }
            if (m != null) { out.addAll(m.second.split(' ')); i += m.first.length; continue }
            val c = w[i]; val next = w.getOrNull(i + 1); val end = i == w.length - 1
            if (next == c && c !in "aeiou") { i++; continue }  // double letters
            val s = when (c) {
                'a' -> if (end) "ə" else "æ"
                'e' -> if (end) "i" else "ɛ"
                'i' -> if (end) "i" else "ɪ"
                'o' -> if (end) "O" else "ɑ"
                'u' -> "ʊ"
                'y' -> if (i == 0) "j" else if (end) "i" else "ɪ"
                'c' -> if (next != null && next in "eiy") "s" else "k"
                'g' -> "g"; 'j' -> "ʤ"; 'q' -> "k"; 'r' -> "ɹ"; 'x' -> "k s"
                else -> c.toString()
            }
            out.addAll(s.split(' ')); i++
        }
        val v = out.indexOfFirst { it in VOWELS }
        if (v >= 0) out.add(v, "ˈ")
        return out.joinToString(" ")
    }
}
