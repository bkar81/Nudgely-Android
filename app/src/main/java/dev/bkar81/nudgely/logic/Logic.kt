package dev.bkar81.nudgely.logic

// Nudgely · © BYK. All Rights Reserved.
import android.text.format.DateFormat
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.data.Cat
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val MIN = 60_000L
const val DAYMS = 86_400_000L
val PRIO = listOf("None", "Low", "Medium", "High")

data class Understood(val title: String, val due: Long?, val repeat: String?, val prio: Int, val list: Cat, val hadTime: Boolean, val hadDate: Boolean, val voiceList: Boolean, val guessed: Boolean)

object Logic {
    /** 'auto' = guess the category; otherwise a category id. Saved across launches. */
    var captureList: String
        get() = Store.str("capture") ?: "auto"
        set(v) { Store.putStr("capture", v); Store.bump() }

    fun uid(): String = java.lang.Long.toString(System.currentTimeMillis(), 36) + java.lang.Long.toString((Math.random() * 2176782336.0).toLong(), 36)

    private fun escRe(x: String) = Regex.escape(x)
    private fun spokenNames(l: Cat): List<Pair<String, Boolean>> {
        if (l.def) return listOf("general" to true, "my notes" to false, "personal" to true, "private" to true)
        val nm = l.name.lowercase(Locale.ROOT); val out = mutableListOf(nm to false)
        val bare = nm.replace(Regex("\\s+(?:list|checklist|classes|class)$"), "")
        if (bare != nm && bare.isNotEmpty()) out.add(bare to (bare.length <= 3))
        return out
    }
    private fun pickList(text: String): Pair<Cat, String>? {
        val t = " $text "
        val cands = mutableListOf<Triple<Cat, String, Boolean>>()
        Store.lists.filter { Store.writable(it) }.forEach { l -> spokenNames(l).forEach { cands.add(Triple(l, it.first, it.second)) } }
        cands.sortByDescending { it.second.length }
        for ((l, name, needs) in cands) {
            val re = Regex("\\s(?:to|on|in|into|onto|for|under)\\s+(?:the\\s+|my\\s+|our\\s+)?" + escRe(name) +
                "(?:\\s+(?:list|checklist|category))" + (if (needs) "" else "?") + "(?=[\\s,.!?]|$)", RegexOption.IGNORE_CASE)
            val m = re.find(t) ?: continue
            return l to (t.substring(0, m.range.first) + " " + t.substring(m.range.last + 1)).replace(Regex("\\s+"), " ").trim()
        }
        return null
    }
    private val KW = mapOf(
        "shopping" to "\\b(milk|buy|grocer\\w*|vegetables?|fruits?|bread|eggs?|rice|oil|sugar|atta|dal|soap|shampoo|packet|kg|litre|curd|onions?|tomato\\w*|potato\\w*)\\b",
        "cleaning" to "\\b(clean\\w*|wash\\w*|sweep\\w*|mop\\w*|dust\\w*|laundry|dishes|vacuum|bathroom|toilet|fridge|declutter)\\b",
        "education" to "\\b(study|studies|homework|exam\\w*|assignment\\w*|school|revis\\w*|syllabus|chapter|lesson|project work|test paper)\\b",
        "market" to "\\b(stocks?|trading|trade|nifty|sensex|chart\\w*|candle\\w*|options?|futures|tradingview|share market|swing|intraday)\\b",
    )
    private val GENERIC = setOf("list", "checklist", "learning", "classes", "class", "notes", "category", "the", "and", "my")
    private fun guessList(text: String): Cat? {
        val t = " " + text.lowercase(Locale.ROOT) + " "; var best: Cat? = null; var bestScore = 0; var tie = false
        Store.lists.filter { Store.writable(it) && !it.def }.forEach { l ->
            var score = 0; val nm = l.name.lowercase(Locale.ROOT)
            KW.forEach { (k, re) -> if (nm.contains(k)) score += Regex(re).findAll(t).count() * 2 }
            nm.split(Regex("\\s+")).forEach { w -> if (w !in GENERIC && w.length >= 4 && Regex("\\b" + escRe(w) + "\\b").containsMatchIn(t)) score += 3 }
            if (score > bestScore) { best = l; bestScore = score; tie = false } else if (score > 0 && score == bestScore) tie = true
        }
        return if (tie) null else best
    }
    private fun pickPrio(text: String): Pair<Int, String> {
        var p = 0
        val re = Regex("\\s*[,-]?\\s*\\b(?:(high|top|urgent)\\s+priority|(urgent(?:ly)?)|(medium|normal)\\s+priority|(low)\\s+priority)\\b", RegexOption.IGNORE_CASE)
        val t = re.find(text)?.let { m ->
            p = if (m.groups[1] != null || m.groups[2] != null) 3 else if (m.groups[3] != null) 2 else if (m.groups[4] != null) 1 else 0
            text.substring(0, m.range.first) + " " + text.substring(m.range.last + 1)
        } ?: text
        return p to t.replace(Regex("\\s+"), " ").trim()
    }

    fun understand(text: String, listId: String?): Understood {
        val s = Store.settings
        val lh = pickList(text); var guessed = false
        var l = lh?.first ?: Store.listById(listId)
        val cap = captureList
        if (l == null && cap != "auto") l = Store.listById(cap)
        if (l == null) { l = guessList(text); guessed = l != null }
        if (l == null || !Store.writable(l)) { l = Store.lists.first(); guessed = false }
        val (prio, ptext) = pickPrio(lh?.second ?: text)
        val asked = Regex("^\\s*(?:hey nudgely,?\\s+)?(?:please\\s+)?(remind|nudge|ping|alert)\\s+me\\b", RegexOption.IGNORE_CASE).containsMatchIn(ptext)
        val asNote = Regex("^\\s*(?:note|checklist|list)\\s*[:-]", RegexOption.IGNORE_CASE).containsMatchIn(ptext)
        val r = Parser.parse(ptext.replaceFirst(Regex("^\\s*(?:note|checklist|list)\\s*[:-]\\s*", RegexOption.IGNORE_CASE), ""), defaultMinutes = s.defaultMinutes, morningHour = s.morningHour)
        val timed = r.hadTime || r.hadDate || r.repeat != null || asked || (!asNote && l.mode == "remind")
        return Understood(r.title, if (timed) r.due else null, r.repeat, prio, l, r.hadTime, r.hadDate, lh != null, guessed)
    }

    fun maxOrder(lid: String): Long = Store.notes.filter { it.list == lid }.maxOfOrNull { it.order } ?: 0L

    fun touch(n: Note) { n.updated = System.currentTimeMillis(); n.dirty = true; n.editBy = Store.myName(); App.changed() }

    fun addNote(text: String, listId: String?): Note {
        val r = understand(text, listId); val now = System.currentTimeMillis()
        val n = Note(id = uid(), title = r.title, due = r.due, repeat = r.repeat, nag = r.due != null && Store.settings.nag, created = now, updated = now,
            list = r.list.id, prio = r.prio, order = maxOf(now, maxOrder(r.list.id) + 1000), by = Store.myName())
        r.list.seed = false; Store.saveLists()
        if (n.due != null) dev.bkar81.nudgely.data.Extras.setAlerts(n.id, dev.bkar81.nudgely.data.Extras.defaultAlerts())
        Store.notes.add(n); touch(n)
        return n
    }

    /** Returns the message to show and an undo action. */
    fun markDone(n: Note): Pair<String, () -> Unit>? {
        if (!Store.canEdit(n)) return null
        val due = n.due
        if (n.repeat != null && due != null) {
            Parser.nextRepeat(due, n.repeat)?.let { nx ->
                n.due = nx; n.lastAlert = null; touch(n)
                return "Done. Next one ${fmtWhen(nx)}" to { n.due = due; touch(n) }
            }
        }
        n.done = true; n.doneAt = System.currentTimeMillis(); n.doneBy = Store.myName(); touch(n)
        return "Marked done" to { n.done = false; n.doneAt = null; n.doneBy = ""; touch(n) }
    }
    fun undone(n: Note) { if (!Store.canEdit(n)) return; n.done = false; n.doneAt = null; n.doneBy = ""; touch(n) }

    fun snooze(n: Note, minutes: Int, at: Long? = null): String? {
        if (!Store.canEdit(n)) return null
        n.due = at ?: (System.currentTimeMillis() + minutes * MIN); n.lastAlert = null; n.done = false; touch(n)
        return "Snoozed till ${fmtWhen(n.due)}"
    }
    fun tomorrowMorning(): Long = Parser.setHM(Parser.addDays(Parser.sod(System.currentTimeMillis()), 1), Store.settings.morningHour, 0)

    fun remove(n: Note): (() -> Unit)? {
        if (!Store.canEdit(n)) return null
        if (!Store.notes.remove(n)) return null
        Store.addTombstone(n); App.changed()
        return { if (n.eventId != null) Store.undoTombstone(n); Store.notes.add(n); touch(n) }
    }

    fun move(n: Note, lid: String): Boolean {
        val to = Store.listById(lid) ?: return false
        if (to.id == n.list || !Store.writable(to) || !Store.canEdit(n)) return false
        Store.addTombstone(n); n.eventId = null; n.list = to.id; n.order = maxOrder(to.id) + 1000; to.seed = false; Store.saveLists()
        if (to.def && n.due == null) { n.due = System.currentTimeMillis() + Store.settings.defaultMinutes * MIN; n.nag = Store.settings.nag }
        touch(n); return true
    }
    fun cyclePrio(n: Note) { if (!Store.canEdit(n)) return; n.prio = (n.prio + 1) % 4; touch(n) }

    fun clearDone(): Int {
        val d = Store.notes.filter { it.done && Store.canEdit(it) }
        d.forEach { Store.notes.remove(it); Store.addTombstone(it) }
        App.changed(); return d.size
    }

    // ---------- formatting ----------
    fun is24h() = DateFormat.is24HourFormat(App.ctx)
    fun fmtTime(t: Long): String = SimpleDateFormat(if (is24h()) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(t)).replace("am", "AM").replace("pm", "PM")
    fun dayLabel(t: Long): String {
        val d = Parser.sod(t); val today = Parser.sod(System.currentTimeMillis())
        val diff = Math.round((d - today) / DAYMS.toDouble())
        if (diff == 0L) return "Today"; if (diff == 1L) return "Tomorrow"; if (diff == -1L) return "Yesterday"
        if (diff in 2..6) return SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(t))
        val sameYear = java.util.Calendar.getInstance().apply { timeInMillis = t }.get(java.util.Calendar.YEAR) == java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        return SimpleDateFormat(if (sameYear) "EEE, d MMM" else "EEE, d MMM yyyy", Locale.getDefault()).format(Date(t))
    }
    fun shortDate(t: Long): String = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(t))
    fun fmtWhen(t: Long?): String = if (t == null) "No reminder" else dayLabel(t) + ", " + fmtTime(t)
    fun relTxt(t: Long): String {
        val m = Math.round((t - System.currentTimeMillis()) / MIN.toDouble())
        if (Math.abs(m) < 1) return "now"
        val a = Math.abs(m)
        val s = if (a < 60) "$a min" else if (a < 1440) "${Math.round(a / 6.0) / 10.0} h".replace(".0 h", " h") else "${Math.round(a / 1440.0)} d"
        return if (m > 0) "in $s" else "$s ago"
    }
    private val REP = mapOf("daily" to "Every day", "weekly" to "Every week", "weekdays" to "Weekdays", "monthly" to "Every month")
    fun repTxt(r: String?): String {
        if (r == null) return ""; REP[r]?.let { return it }
        val m = r.dropLast(1).toIntOrNull() ?: return r
        if (m % 1440 == 0) { val d = m / 1440; return if (d % 7 == 0) "Every ${d / 7} weeks" else "Every $d days" }
        return "Every " + if (m % 60 != 0) "$m min" else "${m / 60} h"
    }
    /** "Every Sunday", "Every month on the 5th", "Every 2 days" */
    fun repSpoken(n: Note): String {
        val r = n.repeat ?: return ""; val d = n.due
        return when {
            r == "weekly" && d != null -> "Every " + SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(d))
            r == "monthly" && d != null -> { val day = java.util.Calendar.getInstance().apply { timeInMillis = d }.get(java.util.Calendar.DAY_OF_MONTH); "Every month on the " + day + when { day in 11..13 -> "th"; day % 10 == 1 -> "st"; day % 10 == 2 -> "nd"; day % 10 == 3 -> "rd"; else -> "th" } }
            r == "daily" -> "Every day"; r == "weekdays" -> "Every weekday"
            else -> repTxt(r)
        }
    }
    fun spokenWhen(t: Long): String {
        val m = Math.round((t - System.currentTimeMillis()) / MIN.toDouble())
        if (m in 1..59) return "in $m minute" + if (m == 1L) "" else "s"
        val d = dayLabel(t)
        return (if (d == "Today") "today" else if (d == "Tomorrow") "tomorrow" else "on $d") + " at " + fmtTime(t)
    }

    private val ICONS = listOf(
        "milk|buy|grocer|shop|vegetable|fruit|market|order|bread|egg" to "cart", "medicin|tablet|pill|doctor|dentist|hospital|clinic" to "pill",
        "call|phone|ring|whatsapp" to "phone", "meet|team|standup|review|interview|parents?|family|friend" to "people",
        "study|read|book|assignment|homework|exam|revise|class|tuition|learn" to "book", "workout|gym|exercise|walk|run|yoga|cycle|ride" to "gym",
        "pay|bill|rent|bank|emi|loan|fee|insurance|tax|recharge" to "wallet", "water|plant|garden" to "plant", "movie|film|watch|show|match" to "film",
        "lunch|dinner|breakfast|cook|food|eat|tea|coffee" to "food", "car|bike|service|petrol|fuel|drive|pick ?up|drop" to "car",
    ).map { Regex(it.first) to it.second }
    fun iconFor(t: String): String { val s = t.lowercase(Locale.ROOT); return ICONS.firstOrNull { it.first.containsMatchIn(s) }?.second ?: "bell" }

    fun roleTxt(l: Cat): String = when {
        l.def -> "Private · reminders by default"
        l.role == "owner" -> if (l.shared) "Shared by you" else "Private · not shared"
        l.role == "writer" -> "Shared with you · can edit"
        else -> "Shared with you · read only"
    }

    fun validName(nm: String) = nm.replace(Regex("[\u00b7<>]"), " ").replace(Regex("\\s+"), " ").trim().take(40)

    fun joinCode(code: String): Boolean {
        val m = Regex("([\\w.\\-]+@group\\.calendar\\.google\\.com)").find(java.net.URLDecoder.decode(code.trim(), "UTF-8")) ?: return false
        Store.addJoin(m.groupValues[1]); App.changed(); return true
    }

    /** Today's open reminders, used by the greeting and "read my day". */
    fun openToday(): List<Note> {
        val end = Parser.sod(System.currentTimeMillis()) + DAYMS
        return Store.notes.filter { !it.done && it.due != null && it.due!! < end }.sortedBy { it.due }
    }

    fun agendaText(evs: List<dev.bkar81.nudgely.data.DayEvent>?, whenS: String): String {
        val start = Parser.sod(System.currentTimeMillis()) + if (whenS == "tomorrow") DAYMS else 0; val end = start + DAYMS; val now = System.currentTimeMillis()
        val mine = Store.notes.filter { !it.done && it.due != null && it.due!! < end && (whenS == "today" || it.due!! >= start) }.sortedBy { it.due }
        val parts = mutableListOf<String>()
        if (!evs.isNullOrEmpty()) parts.add("You have ${evs.size} event${if (evs.size > 1) "s" else ""} $whenS: " +
            evs.take(6).joinToString("; ") { it.title + if (it.allDay) ", all day" else " at " + fmtTime(it.start) } + ".")
        if (mine.isNotEmpty()) parts.add((if (parts.isNotEmpty()) "And " else "You have ") + "${mine.size} reminder${if (mine.size > 1) "s" else ""}: " +
            mine.take(6).joinToString("; ") { it.title + if (it.due!! < now) ", overdue" else " at " + fmtTime(it.due!!) } + ".")
        return parts.joinToString(" ").ifEmpty { "Nothing planned $whenS. Enjoy!" }
    }
}
