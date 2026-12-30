package dev.bkar81.nudgely.logic

// Nudgely · what the person asked for, in plain words · © BYK. All Rights Reserved.
// Pure Kotlin (no Android), so it is unit tested.
import java.util.Locale

/** One thing the person asked Nudgely to do. [q] is the spoken name of a reminder, matched later. */
sealed class Cmd {
    /** "What do I have tomorrow?" [days] > 1 for "this week". */
    data class Agenda(val dayStart: Long, val days: Int, val label: String) : Cmd()
    /** "Anything pending in shopping?" [list] is the spoken category name (null = everything open). */
    data class Pending(val list: String?) : Cmd()
    object Next : Cmd()
    object Overdue : Cmd()
    object DoneToday : Cmd()
    data class WhenIs(val q: String) : Cmd()
    /** "Did I take my tablets?" */
    data class DidI(val q: String) : Cmd()
    data class Reschedule(val q: String, val target: String) : Cmd()
    data class Shift(val q: String, val minutes: Long) : Cmd()
    data class MarkDone(val q: String) : Cmd()
    data class Undone(val q: String) : Cmd()
    data class Delete(val q: String, val list: String?) : Cmd()
    data class Rename(val q: String, val to: String) : Cmd()
    data class Snooze(val q: String, val minutes: Int?) : Cmd()
    data class Prio(val q: String, val prio: Int) : Cmd()
    data class StopNag(val q: String) : Cmd()
    object MoveLeftovers : Cmd()
    object Brief : Cmd()
    object WrapUp : Cmd()
    object Help : Cmd()
    /** "Remind me to buy vegetables when I reach the market." */
    data class AtPlace(val title: String, val place: String, val leave: Boolean, val every: Boolean) : Cmd()
}

object Commands {
    private fun norm(t: String) = " " + t.lowercase(Locale.ROOT).replace('\u2019', '\'').replace(Regex("[?!]+"), " ").replace(Regex("\\s+"), " ").trim().removeSuffix(".") + " "
    private fun clean(s: String) = s.trim().replace(Regex("^(?:the|my|our|a|an|that|this)\\s+"), "").replace(Regex("\\s+(?:please|now|for me)$"), "").replace(Regex("[\\s,.;:!?]+$"), "").trim()

    private const val Q = "(?:what|what's|whats|what is|what are|what all|anything|any|do i have|have i got|is there|are there|tell me|how many|how's|how is|am i)"
    private const val SHOW = "(?:read|show|list|tell|give)(?: me| out| me out)? (?:all |everything |what'?s |)(?:in |on )?(?:my |the |our |all |today'?s |tomorrow'?s |this week'?s )?"

    /**
     * Turns what was said into a command, or null when it is something to remember.
     * [lists] are the category names (lower case) so "in shopping" can be found.
     */
    fun parse(text: String, lists: List<String> = emptyList(), now: Long = System.currentTimeMillis()): Cmd? {
        val t = norm(text)
        val s = t.trim()
        if (s.isEmpty()) return null

        // ---- briefings ----
        if (Regex("^(?:hey nudgely,? )?(?:good morning|morning briefing|brief me|give me (?:my|the) (?:briefing|brief|morning briefing)|read (?:me )?my (?:briefing|brief)|start my day|plan my day)$").matches(s)) return Cmd.Brief
        if (Regex("^(?:good night|wrap up(?: my day| the day)?|evening (?:wrap ?up|summary)|day summary|how did (?:my|the) day go|end (?:my|the) day)$").matches(s)) return Cmd.WrapUp
        if (Regex("^(?:help|what can you do|what can i say|how do i use (?:you|this|nudgely))$").matches(s)) return Cmd.Help

        // ---- move what's left ----
        if (Regex("^(?:please )?(?:move|push|shift|postpone|carry|carry over|put) (?:all|everything|all of (?:them|it)|them|those|these|the rest|what'?s left|what is left|the leftovers|leftovers|pending (?:ones|items|things)|(?:all )?the pending (?:ones|items|things|reminders)|all (?:the )?(?:pending |open )?(?:reminders|tasks|items|things))(?: (?:that are|i didn'?t do|left|pending|open|not done))?(?: over)? to tomorrow$").matches(s)) return Cmd.MoveLeftovers

        // "when I reach the market ..." is a place reminder, not a question
        if (Regex("^(?:(?:please )?(?:remind|nudge|ping) me )?(?:when|once|as soon as|whenever|every time|each time) i ").containsMatchIn(s)) place(t)?.let { return it }

        // "did I take my tablets?"
        Regex("^(?:did|have) i (?:already )?(.+?)(?: today| yet| already)?$").find(s)?.let { m ->
            val w = m.groupValues[1]
            if (!Regex("^(?:miss|missed|finish|finished|do|done|complete|completed|get done)\\b").containsMatchIn(w) || w.split(' ').size > 2) {
                val parts = w.split(' ', limit = 2)
                val verb = Commands.PAST[parts[0]] ?: parts[0]
                if (parts.size == 2 && !w.startsWith("got ")) return Cmd.DidI(verb + " " + clean(parts[1]))
            }
        }

        // ---- questions ----
        val shows = Regex("^$SHOW").containsMatchIn(s)
        if (shows) {
            listName(s, lists)?.let { return Cmd.Pending(it) }
            if (Regex("^$SHOW(?:day|agenda|schedule|plan|reminders|notes|tasks|calendar|events)\\b").containsMatchIn(s)) return day(s, now) ?: dayCmd(0, now, "today")
            if (Regex("^$SHOW(?:pending|open|left|list|things|to ?do)\\b").containsMatchIn(s)) return Cmd.Pending(null)
        }
        val isQ = Regex("^$Q\\b").containsMatchIn(s) || text.trim().endsWith("?") || Regex("^(?:when|where|did i|have i)\\b").containsMatchIn(s)
        if (isQ) {
            Regex("^when (?:is|are|was|do i have|should i|am i supposed to|will i|'s|do i need to) (?:my |the |our )?(.+?)$").find(s)?.let { m ->
                val q = clean(m.groupValues[1]); if (q.isNotEmpty() && !Regex("^(?:it|that|this)$").matches(q)) return Cmd.WhenIs(q)
            }
            if (Regex("\\b(?:what'?s|what is|anything|any|is there|do i have) (?:my )?next\\b|\\bnext (?:reminder|thing|task|one)\\b|\\bwhat'?s coming up\\b|\\bwhat is coming up\\b").containsMatchIn(s)) return Cmd.Next
            if (Regex("\\b(?:overdue|missed|did i miss|have i missed|late)\\b").containsMatchIn(s)) return Cmd.Overdue
            if (Regex("\\b(?:what did i (?:do|finish|complete|get done)|what have i (?:done|finished|completed)|what'?s done|what is done|how much did i (?:do|finish))\\b").containsMatchIn(s)) return Cmd.DoneToday

            // a category by name: "anything pending in shopping", "what's on my shopping list", "read my education list"
            listName(s, lists)?.let { return Cmd.Pending(it) }

            day(s, now)?.let { return it }
            if (Regex("\\b(?:pending|left|open|to do|todo|remaining|outstanding|on my plate|on my list)\\b").containsMatchIn(s)) return Cmd.Pending(null)
            if (Regex("\\b(?:schedule|agenda|plan|reminders?|events?|calendar|busy|free)\\b").containsMatchIn(s)) return dayCmd(0, now, "today")
            if (text.trim().endsWith("?") || Regex("^(?:what|what'?s|what is|what are|how many|do i have|have i got|is there|are there|am i)\\b").containsMatchIn(s)) return Cmd.Help
        }

        // ---- changes ----
        Regex("^(?:please )?(?:rename|change the name of|call) (?:the |my )?(?:reminder |note )?(.+?) (?:to|as) (.+)$").find(s)?.let { m ->
            if (!s.startsWith("call ")) return Cmd.Rename(clean(m.groupValues[1]), clean(m.groupValues[2]))
        }
        Regex("^(?:please )?(?:stop|quit|don'?t keep|do not keep|no more) (?:nagging|bugging|reminding|asking|pinging)(?: me)? (?:about|to|for|on) (.+)$").find(s)?.let { return Cmd.StopNag(clean(it.groupValues[1])) }
        Regex("^(?:please )?(?:push|move|postpone|delay|shift|snooze|put off) (?:the |my )?(.+?) by (${Parser.NUMW}) ?(minutes?|mins?|min|hours?|hrs?|hr|days?|weeks?)$").find(s)?.let { m ->
            val n = Parser.num(m.groupValues[2]); val u = m.groupValues[3]
            if (n > 0) return Cmd.Shift(clean(m.groupValues[1]), (when { u.startsWith("h") -> n * 60; u.startsWith("d") -> n * 1440; u.startsWith("w") -> n * 10080; else -> n }).toLong())
        }
        Regex("^(?:please )?snooze (?:the |my )?(.+?)(?: (?:for|by) (${Parser.NUMW}) ?(minutes?|mins?|min|hours?|hrs?|hr))?$").find(s)?.let { m ->
            val q = clean(m.groupValues[1])
            val mins = m.groupValues[2].takeIf { it.isNotEmpty() }?.let { val n = Parser.num(it); if (m.groupValues[3].startsWith("h")) (n * 60).toInt() else n.toInt() }
            if (q.isNotEmpty()) return Cmd.Snooze(q, mins)
        }
        Regex("^(?:please )?(?:make|set|mark|change) (?:the |my )?(.+?) (?:as |to )?(high|top|urgent|medium|normal|low|no) priority$").find(s)?.let { m ->
            val p = when (m.groupValues[2]) { "high", "top", "urgent" -> 3; "medium", "normal" -> 2; "low" -> 1; else -> 0 }
            return Cmd.Prio(clean(m.groupValues[1]), p)
        }
        Regex("^(?:please )?(?:make|mark) (?:the |my )?(.+?) (?:as )?urgent$").find(s)?.let { return Cmd.Prio(clean(it.groupValues[1]), 3) }
        Regex("^(?:please )?(?:mark|set) (?:the |my )?(.+?) (?:as )?(?:not done|undone|not finished|pending|open|incomplete)$").find(s)?.let { return Cmd.Undone(clean(it.groupValues[1])) }
        Regex("^(?:please )?(?:mark|tick|check|cross) (?:off )?(?:the |my )?(.+?)(?: as)? (?:done|complete|completed|finished|off)$").find(s)?.let { return Cmd.MarkDone(clean(it.groupValues[1])) }
        Regex("^(?:please )?(?:tick|check|cross) off (?:the |my )?(.+)$").find(s)?.let { return Cmd.MarkDone(clean(it.groupValues[1])) }
        Regex("^(?:i'?ve |i have |i'?m |i am )?(?:done|finished|completed|through) (?:with )?(?:the |my )?(.+)$").find(s)?.let { m ->
            val q = clean(m.groupValues[1]); if (q.isNotEmpty() && !Regex("^(?:it|that|this)$").matches(q)) return Cmd.MarkDone(q)
        }
        Regex("^(?:the |my )?(.+?) (?:is|are|was|were|has been|have been) (?:done|finished|complete|completed|over|sorted|taken care of)$").find(s)?.let { return Cmd.MarkDone(clean(it.groupValues[1])) }
        Regex("^(?:i |i'?ve |i have |i already |i've already |i have already )(${PAST.keys.joinToString("|")}) (.+)$").find(s)?.let { m ->
            if (!(m.groupValues[1] == "got" && m.groupValues[2].startsWith("to "))) return Cmd.MarkDone(PAST.getValue(m.groupValues[1]) + " " + clean(m.groupValues[2]))
        }
        Regex("^(?:please )?(?:delete|remove|erase|drop|cancel|forget about|forget|scrap) (?:the |my )?(?:reminder |note |item )?(?:for |about |to )?(.+?)(?: (?:from|in|off) (?:the |my |our )?(.+?)(?: list| category)?)?$").find(s)?.let { m ->
            return Cmd.Delete(clean(m.groupValues[1]), m.groupValues[2].takeIf { it.isNotEmpty() })
        }
        Regex("^(?:please )?(?:move|reschedule|shift|change|push|postpone|put off|delay|set) (?:the |my )?(?:reminder |note )?(?:for |about )?(.+?) (?:to|till|until|for|at|on) (.+)$").find(s)?.let { m ->
            val q = clean(m.groupValues[1]); val to = clean(m.groupValues[2])
            if (q.isNotEmpty() && to.isNotEmpty() && !Regex("^(?:all|everything|them|it|those|these)$").matches(q)) return Cmd.Reschedule(q, to)
        }

        // ---- places ----
        place(t)?.let { return it }
        return null
    }

    private fun dayCmd(offset: Int, now: Long, label: String, days: Int = 1) = Cmd.Agenda(Parser.addDays(Parser.sod(now), offset), days, label)

    private fun day(s: String, now: Long): Cmd? {
        val t = " $s "
        if (Regex(" day after tomorrow ").containsMatchIn(t)) return dayCmd(2, now, "the day after tomorrow")
        if (Regex(" (?:tomorrow|tmrw|tomorow) ").containsMatchIn(t)) return dayCmd(1, now, "tomorrow")
        if (Regex(" (?:today|tonight|this morning|this afternoon|this evening|now) ").containsMatchIn(t)) return dayCmd(0, now, "today")
        if (Regex(" (?:this|the|rest of the|rest of this) week ").containsMatchIn(t)) return dayCmd(0, now, "this week", 7)
        if (Regex(" next week ").containsMatchIn(t)) {
            val d = Parser.parse("next week", now).due
            return Cmd.Agenda(Parser.sod(d), 7, "next week")
        }
        val r = Parser.parse(s, now)
        if (r.hadDate) {
            val d = Parser.sod(r.due); val diff = Math.round((d - Parser.sod(now)) / 86_400_000.0).toInt()
            return Cmd.Agenda(d, 1, if (diff == 0) "today" else if (diff == 1) "tomorrow" else "")
        }
        return null
    }

    private fun listName(s: String, lists: List<String>): String? {
        val t = " $s "
        val names = lists.flatMap { n -> val b = n.replace(Regex("\\s+(?:list|checklist|classes|class|category)$"), ""); listOf(n, b) }.filter { it.length >= 3 }.distinct().sortedByDescending { it.length }
        for (n in names) {
            val re = Regex(" (?:in|on|from|for|under|of|inside) (?:the |my |our )?" + Regex.escape(n) + "(?: list| checklist| category)? ")
            val re2 = Regex(" (?:my|the|our) " + Regex.escape(n) + "(?: list| checklist| category)? ")
            if (re.containsMatchIn(t) || re2.containsMatchIn(t)) return lists.first { it == n || it.startsWith(n) }
        }
        return null
    }

    private val ARRIVE = "(?:reach|get to|get into|arrive at|arrive in|arrive|am at|am near|come to|go to|get back to|am back at|am back|get back|get|step into|enter|walk into|am in)"
    private val LEAVE = "(?:leave|exit|get out of|go out of|step out of|walk out of|am leaving|head out of|head home from)"

    private fun place(t: String): Cmd.AtPlace? {
        val re = Regex(" (when|once|as soon as|whenever|every time|each time) i (?:$ARRIVE|($LEAVE)) (?:the |my |our |to the |at the )?([a-z0-9'][a-z0-9' ]*?)(?= (?:to|and|then|please|remind|so|i need|i have)\\b|[,.;:]| $)")
        val m = re.find(t) ?: return null
        val leave = m.groups[2] != null
        val every = m.groupValues[1] in listOf("whenever", "every time", "each time")
        var place = m.groupValues[3].trim()
        if (place.isEmpty() || place.split(" ").size > 4) return null
        if (place in NOT_PLACES || place.startsWith("a ") || place.startsWith("time ")) return null
        place = place.replace(Regex("^(?:home|house|my house|my home|my place)$"), "home")
        val rest = (t.substring(0, m.range.first) + " " + t.substring(m.range.last + 1)).replace(Regex("\\s+"), " ")
        var title = rest.replace(Regex("^ *(?:hey nudgely,? |ok nudgely,? )?(?:please )?"), " ")
            .replace(Regex(" (?:please )?(?:remind|nudge|ping|tell|alert) me (?:to |about |of |that i (?:have|need) to |that )?"), " ")
            .replace(Regex(" (?:don'?t let me forget|don'?t forget) (?:to )?"), " ")
            .replace(Regex("^ *(?:to|and|then|so) "), " ").replace(Regex(" (?:to|and|then)$"), " ")
            .replace(Regex("^ *i (?:need|have|want|got) to "), " ")
            .replace(Regex("[\\s,.;:!?]+"), " ").trim()
        if (title.isEmpty()) title = if (leave) "You\u2019re leaving the $place" else "You\u2019re at the $place"
        else title = title[0].uppercase() + title.substring(1)
        return Cmd.AtPlace(title, place, leave, every)
    }

    private val NOT_PLACES = setOf("there", "it", "time", "a chance", "chance", "the chance", "free", "up", "back", "paid", "done", "ready", "a minute", "a moment", "bored", "hungry", "tired", "late", "up tomorrow", "out")

    /** "I bought milk" → "buy milk", so it matches the reminder "Buy a milk packet". */
    val PAST = mapOf(
        "bought" to "buy", "paid" to "pay", "called" to "call", "rang" to "ring", "took" to "take", "taken" to "take", "did" to "do", "finished" to "finish",
        "cleaned" to "clean", "washed" to "wash", "got" to "get", "picked up" to "pick up", "sent" to "send", "booked" to "book", "watered" to "water",
        "fed" to "feed", "cooked" to "cook", "submitted" to "submit", "returned" to "return", "renewed" to "renew", "charged" to "charge",
        "collected" to "collect", "fixed" to "fix", "wrote" to "write", "written" to "write", "read" to "read", "posted" to "post", "emailed" to "email",
        "messaged" to "message", "texted" to "text", "visited" to "visit", "met" to "meet", "ordered" to "order", "dropped" to "drop", "brought" to "bring",
        "checked" to "check", "completed" to "complete", "filled" to "fill", "recharged" to "recharge", "printed" to "print", "signed" to "sign",
        "applied for" to "apply for", "applied" to "apply", "cancelled" to "cancel", "canceled" to "cancel", "updated" to "update", "went to" to "go to",
        "replied to" to "reply to", "replied" to "reply", "wished" to "wish", "packed" to "pack", "made" to "make", "studied" to "study", "revised" to "revise",
    )

    /** yes / no answer to a question Nudgely asked; null when unclear. */
    fun yesNo(text: String): Boolean? {
        val t = norm(text)
        if (Regex(" (?:no|nope|nah|not|don'?t|do not|leave|keep (?:it|them)|cancel|never mind|stop|later) ").containsMatchIn(t)) return false
        if (Regex(" (?:yes|yeah|yep|yup|sure|ok|okay|alright|please|do it|go ahead|move (?:it|them)|of course|definitely|correct|right) ").containsMatchIn(t)) return true
        return null
    }

    private val STOP = setOf("the", "a", "an", "my", "our", "to", "for", "of", "on", "at", "in", "and", "with", "about", "reminder", "note", "item", "task", "please", "that", "this", "is", "it", "me", "i")
    private fun stem(w: String): String { var x = w.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), ""); if (x.length > 4 && x.endsWith("ies")) x = x.dropLast(3) + "y" else if (x.length > 3 && x.endsWith("es") && !x.endsWith("ses")) x = x.dropLast(2) else if (x.length > 3 && x.endsWith("s")) x = x.dropLast(1); return x }
    fun words(s: String): List<String> = s.lowercase(Locale.ROOT).split(Regex("[^a-z0-9']+")).map { stem(it) }.filter { it.isNotEmpty() && it !in STOP }

    /** How well the spoken words [q] fit a title, from 0 to 1. */
    fun score(q: String, title: String): Double {
        val qw = words(q); if (qw.isEmpty()) return 0.0
        val tw = words(title); if (tw.isEmpty()) return 0.0
        var hit = 0.0
        for (w in qw) {
            hit += when {
                w in tw -> 1.0
                tw.any { (w.length >= 4 && it.startsWith(w)) || (it.length >= 4 && w.startsWith(it)) } -> 0.8
                else -> 0.0
            }
        }
        val qs = hit / qw.size
        // a little extra when most of the title was said, so "milk" picks "Milk" over "Milk the cows at the farm"
        val ts = tw.count { t -> qw.any { it == t || (it.length >= 4 && t.startsWith(it)) || (t.length >= 4 && it.startsWith(t)) } }.toDouble() / tw.size
        return qs * 0.85 + ts * 0.15
    }

    /** A follow-up question from a reminder's title: "Buy a milk packet" → "Did you buy a milk packet?" */
    fun followUp(title: String): String {
        val t = title.trim().trimEnd('.', '!', '?'); if (t.isEmpty()) return "Did you do it?"
        val first = t.substringBefore(' ').lowercase(Locale.ROOT)
        val rest = t.substringAfter(' ', "").replace(Regex("\\bmy\\b", RegexOption.IGNORE_CASE), "your").replace(Regex("\\bme\\b"), "you")
        if (first in VERBS) return "Did you $first" + (if (rest.isNotEmpty()) " $rest" else "") + "?"
        if (first == "go" || first == "goto") return "Did you go" + (if (rest.isNotEmpty()) " $rest" else "") + "?"
        return "Is this done: $t?"
    }
    private val VERBS = PAST.values.flatMap { it.split(' ').take(1) }.toSet() + setOf("buy", "call", "pay", "take", "book", "send", "email", "text", "clean", "wash", "water", "feed",
        "cook", "get", "pick", "bring", "collect", "check", "finish", "submit", "renew", "charge", "order", "fix", "write", "read", "post", "visit", "meet", "drink", "eat",
        "do", "drop", "return", "recharge", "print", "sign", "apply", "file", "update", "cancel", "reply", "wish", "pack", "make", "study", "revise", "practise", "practice",
        "prepare", "plan", "review", "watch", "listen", "learn", "transfer", "deposit", "withdraw", "attend", "join", "start", "stop", "turn", "switch", "put", "keep",
        "change", "move", "bake", "boil", "iron", "fold", "sweep", "mop", "dust", "vacuum", "throw", "empty", "fill", "refill", "remind", "ask", "tell", "give", "lend",
        "borrow", "share", "upload", "download", "install", "backup", "back", "lock", "unlock", "open", "close", "wake", "walk", "run", "exercise", "meditate", "pray",
        "thank", "congratulate", "invite", "confirm", "schedule", "register", "complete", "submit", "test", "measure", "weigh", "count", "note", "save", "sort", "tidy")
}
