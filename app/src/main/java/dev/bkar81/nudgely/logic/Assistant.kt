package dev.bkar81.nudgely.logic

// Nudgely · the secretary: answers questions and makes changes by voice · © BYK. All Rights Reserved.
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.data.Cat
import dev.bkar81.nudgely.data.DayEvent
import dev.bkar81.nudgely.data.Extras
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import java.util.Locale

/** What Nudgely says back. A question with [yes] waits for a spoken or tapped yes. */
class Answer(
    val title: String,
    val text: String,
    val items: List<String> = emptyList(),
    val say: String = text,
    val yes: String? = null,
    val onYes: (() -> String?)? = null,
    val no: String? = null,
    val undo: (() -> Unit)? = null,
    /** small change: a toast is enough, no sheet */
    val toast: Boolean = false,
    val icon: String = "bell",
)

sealed class Out {
    class Show(val a: Answer) : Out()
    /** not a command: save it as a new reminder or note */
    object Add : Out()
    class Agenda(val c: Cmd.Agenda) : Out()
    class AtPlace(val c: Cmd.AtPlace) : Out()
    object Brief : Out()
    object Wrap : Out()
}

object Assistant {
    fun parse(text: String): Cmd? = Commands.parse(text, Store.lists.map { it.name.lowercase(Locale.ROOT) })

    /** A short label for the live preview while speaking. */
    fun describe(text: String): String? = when (val c = parse(text)) {
        null -> null
        is Cmd.Agenda -> "Question: your plan for ${c.label.ifEmpty { Logic.dayLabel(c.dayStart).lowercase(Locale.getDefault()) }}"
        is Cmd.Pending -> "Question: what\u2019s pending" + (c.list?.let { " in ${nice(it)}" } ?: "")
        Cmd.Next -> "Question: what\u2019s next"
        Cmd.Overdue -> "Question: what\u2019s overdue"
        Cmd.DoneToday -> "Question: what you finished today"
        is Cmd.WhenIs -> "Question: when is \u201c${c.q}\u201d"
        is Cmd.DidI -> "Question: did you \u201c${c.q}\u201d"
        is Cmd.Reschedule -> "Change: move \u201c${c.q}\u201d to ${c.target}"
        is Cmd.Shift -> "Change: push \u201c${c.q}\u201d by ${mins(c.minutes)}"
        is Cmd.MarkDone -> "Change: mark \u201c${c.q}\u201d done"
        is Cmd.Undone -> "Change: open \u201c${c.q}\u201d again"
        is Cmd.Delete -> "Change: delete \u201c${c.q}\u201d"
        is Cmd.Rename -> "Change: rename \u201c${c.q}\u201d"
        is Cmd.Snooze -> "Change: snooze \u201c${c.q}\u201d"
        is Cmd.Prio -> "Change: ${PRIO[c.prio].lowercase(Locale.ROOT)} priority for \u201c${c.q}\u201d"
        is Cmd.StopNag -> "Change: stop nagging about \u201c${c.q}\u201d"
        Cmd.MoveLeftovers -> "Change: move what\u2019s left to tomorrow"
        Cmd.Brief -> "Morning briefing"
        Cmd.WrapUp -> "Evening wrap-up"
        Cmd.Help -> "What I can do"
        is Cmd.AtPlace -> "Place reminder: " + (if (c.leave) "when you leave the " else "when you reach the ") + c.place
    }

    private fun nice(listName: String) = Store.lists.firstOrNull { it.name.lowercase(Locale.ROOT) == listName }?.name ?: listName
    private fun mins(m: Long) = if (m % 1440 == 0L) "${m / 1440} day" + (if (m == 1440L) "" else "s") else if (m % 60 == 0L) "${m / 60} hour" + (if (m == 60L) "" else "s") else "$m minutes"

    /** Finds the reminder that was meant. Open ones first, then the nearest due time. */
    fun find(q: String, openOnly: Boolean = true, inList: Cat? = null): Note? {
        val pool = Store.notes.filter { (!openOnly || !it.done) && (inList == null || it.list == inList.id) }
        val scored = pool.map { it to Commands.score(q, it.title + " " + it.notes.take(40)) }.filter { it.second >= 0.5 }
        if (scored.isEmpty()) return null
        val best = scored.maxOf { it.second }
        val now = System.currentTimeMillis()
        return scored.filter { it.second >= best - 0.05 }.map { it.first }
            .sortedWith(compareBy<Note>({ if (it.done) 1 else 0 }, { val d = it.due; if (d == null) Long.MAX_VALUE else Math.abs(d - now) }))
            .first()
    }

    private fun notFound(q: String) = Out.Show(Answer("I couldn\u2019t find it", "I couldn\u2019t find a reminder called \u201c$q\u201d. You can check Upcoming or Categories.",
        say = "I couldn\u2019t find a reminder called $q.", icon = "search"))

    private fun listByName(name: String?): Cat? {
        if (name == null) return null
        val n = name.lowercase(Locale.ROOT).trim()
        return Store.lists.firstOrNull { it.name.lowercase(Locale.ROOT) == n }
            ?: Store.lists.firstOrNull { val b = it.name.lowercase(Locale.ROOT).replace(Regex("\\s+(?:list|checklist|classes|class|category)$"), ""); b == n || n.startsWith(b) || b.startsWith(n) }
    }

    fun handle(text: String): Out {
        val c = parse(text) ?: return Out.Add
        return when (c) {
            is Cmd.Agenda -> Out.Agenda(c)
            is Cmd.AtPlace -> Out.AtPlace(c)
            Cmd.Brief -> Out.Brief
            Cmd.WrapUp -> Out.Wrap
            Cmd.Help -> Out.Show(help())
            is Cmd.Pending -> Out.Show(pending(c.list))
            Cmd.Next -> Out.Show(next())
            Cmd.Overdue -> Out.Show(overdue())
            Cmd.DoneToday -> Out.Show(doneToday())
            is Cmd.WhenIs -> whenIs(c.q)
            is Cmd.DidI -> didI(c.q)
            is Cmd.Reschedule -> reschedule(c)
            is Cmd.Shift -> { val n = find(c.q) ?: return Out.Add; shift(n, c.minutes) }
            is Cmd.MarkDone -> { val n = find(c.q) ?: return notFound(c.q); markDone(n) }
            is Cmd.Undone -> { val n = find(c.q, false) ?: return notFound(c.q); if (!n.done) Out.Show(Answer("Already open", "\u201c${n.title}\u201d is still open.", toast = true))
                else { Logic.undone(n); Out.Show(Answer("Opened again", "\u201c${n.title}\u201d is open again.", toast = true)) } }
            is Cmd.Delete -> { val n = find(c.q, false, listByName(c.list)) ?: return Out.Add; delete(n) }
            is Cmd.Rename -> { val n = find(c.q, false) ?: return notFound(c.q); rename(n, c.to) }
            is Cmd.Snooze -> { val n = find(c.q) ?: return Out.Add; snooze(n, c.minutes) }
            is Cmd.Prio -> { val n = find(c.q) ?: return Out.Add; prio(n, c.prio) }
            is Cmd.StopNag -> { val n = find(c.q) ?: return notFound(c.q); stopNag(n) }
            Cmd.MoveLeftovers -> Out.Show(moveLeftoversAnswer())
        }
    }

    private fun ro(n: Note) = Out.Show(Answer("Read only", "\u201c${n.title}\u201d is in ${Store.listOf(n).name}, which is shared with you as read only.", toast = true))

    // ---------- questions ----------
    private fun spokenList(items: List<String>): String = when (items.size) {
        0 -> ""; 1 -> items[0]; 2 -> items[0] + " and " + items[1]
        else -> items.dropLast(1).joinToString(", ") + ", and " + items.last()
    }

    fun pending(listName: String?): Answer {
        val l = listByName(listName)
        val items = Store.notes.filter { !it.done && (l == null || it.list == l.id) && (l != null || it.due == null || it.due!! < Parser.sod(System.currentTimeMillis()) + DAYMS) }
            .let { if (l != null) dev.bkar81.nudgely.ui.sortedItems(l, it) else it.sortedBy { n -> n.due ?: Long.MAX_VALUE } }
        val where = l?.name ?: "your lists"
        if (items.isEmpty()) return Answer(if (l != null) l.name else "Pending", "Nothing is pending in $where.", icon = l?.icon ?: "checkc")
        val lines = items.map { it.title + (it.due?.let { d -> " \u00b7 " + Logic.fmtWhen(d) } ?: "") }
        val say = (if (l != null) "${l.name} has ${items.size} thing${s(items.size)} left: " else "You have ${items.size} thing${s(items.size)} pending: ") +
            spokenList(items.take(8).map { it.title }) + (if (items.size > 8) ", and ${items.size - 8} more." else ".")
        return Answer(l?.name ?: "Pending", "${items.size} thing${s(items.size)} left" + (if (l != null) " in ${l.name}" else ""), lines, say, icon = l?.icon ?: "list")
    }

    private fun s(n: Int) = if (n == 1) "" else "s"

    fun next(): Answer {
        val now = System.currentTimeMillis()
        val n = Store.notes.filter { !it.done && it.due != null && it.due!! >= now - 60_000 }.minByOrNull { it.due!! }
            ?: return Answer("Next", "Nothing else is coming up. You\u2019re all clear.", icon = "checkc")
        return Answer("Next", "${n.title}, ${Logic.fmtWhen(n.due)} (${Logic.relTxt(n.due!!)})", say = "Next is ${n.title}, ${Logic.spokenWhen(n.due!!)}.", icon = Logic.iconFor(n.title))
    }

    fun overdue(): Answer {
        val now = System.currentTimeMillis()
        val items = Store.notes.filter { !it.done && it.due != null && it.due!! < now - 60_000 }.sortedBy { it.due }
        if (items.isEmpty()) return Answer("Overdue", "Nothing is overdue. Nice work!", icon = "checkc")
        return Answer("Overdue", "${items.size} thing${s(items.size)} overdue", items.map { it.title + " \u00b7 " + Logic.fmtWhen(it.due) },
            "You have ${items.size} overdue: " + spokenList(items.take(8).map { it.title }) + ".", icon = "clock")
    }

    fun doneTodayList(): List<Note> { val sod = Parser.sod(System.currentTimeMillis()); return Store.notes.filter { it.done && (it.doneAt ?: 0) >= sod }.sortedBy { it.doneAt } }
    fun doneToday(): Answer {
        val d = doneTodayList()
        if (d.isEmpty()) return Answer("Done today", "Nothing is ticked off yet today.", icon = "checkc")
        return Answer("Done today", "You finished ${d.size} thing${s(d.size)} today", d.map { it.title + " \u00b7 " + Logic.fmtTime(it.doneAt!!) },
            "You finished ${d.size} today: " + spokenList(d.take(8).map { it.title }) + ".", icon = "checkc")
    }

    private fun whenIs(q: String): Out {
        val n = find(q, false) ?: return notFound(q)
        val d = n.due
        val text = when {
            n.done -> "\u201c${n.title}\u201d is already done" + (n.doneAt?.let { " (" + Logic.fmtWhen(it) + ")" } ?: "") + "."
            Extras.linkFor(n.id) != null -> { val k = Extras.linkFor(n.id)!!; "\u201c${n.title}\u201d rings when you " + (if (k.leave) "leave" else "reach") + " the " + (Extras.placeById(k.place)?.name ?: "place") + "." }
            d == null -> "\u201c${n.title}\u201d is a note in ${Store.listOf(n).name}, with no time."
            else -> "\u201c${n.title}\u201d is ${Logic.spokenWhen(d)}" + (if (n.repeat != null) ", " + Logic.repSpoken(n).lowercase(Locale.getDefault()) else "") + "."
        }
        return Out.Show(Answer(n.title, text, say = text.replace("\u201c", "").replace("\u201d", ""), icon = Logic.iconFor(n.title)))
    }

    private fun didI(q: String): Out {
        val n = find(q, false) ?: return Out.Show(Answer("I\u2019m not sure", "I don\u2019t have a reminder for \u201c$q\u201d, so I can\u2019t tell.", say = "I don\u2019t have a reminder for $q, so I can\u2019t tell.", icon = "search"))
        val dt = n.doneAt
        if (n.done) return Out.Show(Answer("Yes", "Yes. You marked \u201c${n.title}\u201d done" + (dt?.let { " " + Logic.fmtWhen(it).replaceFirst("Today, ", "today at ").replaceFirst("Yesterday, ", "yesterday at ") } ?: "") + ".", icon = "checkc"))
        if (n.repeat != null && n.updated >= Parser.sod(System.currentTimeMillis()) && n.due != null && n.due!! > System.currentTimeMillis() && n.lastAlert == null)
            return Out.Show(Answer("Yes", "Yes, it looks done for now. The next \u201c${n.title}\u201d is ${Logic.spokenWhen(n.due!!)}.", icon = "checkc"))
        return Out.Show(Answer("Not yet", "Not yet. \u201c${n.title}\u201d is still open. Shall I mark it done?", say = "Not yet. ${n.title} is still open. Shall I mark it done?",
            yes = "Mark done", no = "Leave it", onYes = { Logic.markDone(n)?.first }, icon = "clock"))
    }

    // ---------- changes ----------
    private fun reschedule(c: Cmd.Reschedule): Out {
        val n = find(c.q) ?: return Out.Add
        if (!Store.canEdit(n)) return ro(n)
        // "move milk to shopping list" is a category move
        listByName(c.target.replace(Regex("\\s+(?:list|category)$"), ""))?.takeIf { it.id != n.list && Store.writable(it) && !Regex("\\d").containsMatchIn(c.target) }?.let { to ->
            val from = n.list
            if (!Logic.move(n, to.id)) return Out.Show(Answer("Couldn\u2019t move", "I couldn\u2019t move it to ${to.name}.", toast = true))
            return Out.Show(Answer("Moved", "Moved \u201c${n.title}\u201d to ${to.name}.", toast = true, undo = { Logic.move(n, from) }))
        }
        val r = Parser.parse(c.target, defaultMinutes = Store.settings.defaultMinutes, morningHour = Store.settings.morningHour)
        if (!r.hadTime && !r.hadDate) return Out.Show(Answer("Which time?", "I found \u201c${n.title}\u201d but couldn\u2019t understand \u201c${c.target}\u201d as a time. Try \u201cmove ${c.q} to 5 PM\u201d.", icon = "clock"))
        val old = n.due; var due = r.due
        // "move dentist to 5 PM": keep the dentist's day, change only the time
        if (r.hadTime && !r.hadDate && !r.relative && old != null && Parser.sod(old) > Parser.sod(System.currentTimeMillis())) {
            val c2 = java.util.Calendar.getInstance().apply { timeInMillis = r.due }
            due = Parser.setHM(Parser.sod(old), c2.get(java.util.Calendar.HOUR_OF_DAY), c2.get(java.util.Calendar.MINUTE))
        }
        // "move dentist to Friday": keep its time of day
        if (r.hadDate && !r.hadTime && old != null) {
            val c2 = java.util.Calendar.getInstance().apply { timeInMillis = old }
            due = Parser.setHM(Parser.sod(r.due), c2.get(java.util.Calendar.HOUR_OF_DAY), c2.get(java.util.Calendar.MINUTE))
        }
        val oldAlert = n.lastAlert
        n.due = due; n.lastAlert = null; n.done = false
        if (n.list == "me" || Store.listOf(n).mode == "remind") n.nag = n.nag || Store.settings.nag
        Logic.touch(n)
        val msg = "Moved \u201c${n.title}\u201d to ${Logic.fmtWhen(due)}."
        return Out.Show(Answer("Moved", msg, say = "Okay. ${n.title} is now ${Logic.spokenWhen(due)}.", toast = true,
            undo = { n.due = old; n.lastAlert = oldAlert; Logic.touch(n) }))
    }

    private fun shift(n: Note, minutes: Long): Out {
        if (!Store.canEdit(n)) return ro(n)
        val old = n.due; val base = maxOf(old ?: System.currentTimeMillis(), if (old == null) System.currentTimeMillis() else old)
        n.due = base + minutes * MIN; n.lastAlert = null; Logic.touch(n)
        return Out.Show(Answer("Moved", "Pushed \u201c${n.title}\u201d to ${Logic.fmtWhen(n.due)}.", say = "Okay. ${n.title} is now ${Logic.spokenWhen(n.due!!)}.", toast = true,
            undo = { n.due = old; Logic.touch(n) }))
    }

    private fun markDone(n: Note): Out {
        if (!Store.canEdit(n)) return ro(n)
        val r = Logic.markDone(n) ?: return ro(n)
        return Out.Show(Answer("Done", "${r.first} \u00b7 ${n.title}", say = if (r.first.startsWith("Done. Next")) "Done. The next one is ${Logic.spokenWhen(n.due!!)}." else "Nice. ${n.title} is done.",
            toast = true, undo = r.second))
    }

    private fun delete(n: Note): Out {
        if (!Store.canEdit(n)) return ro(n)
        val undo = Logic.remove(n) ?: return ro(n)
        Extras.dropLink(n.id)
        return Out.Show(Answer("Deleted", "Deleted \u201c${n.title}\u201d.", say = "Deleted ${n.title}. Tap undo if that was a mistake.", toast = true, undo = undo))
    }

    private fun rename(n: Note, to0: String): Out {
        if (!Store.canEdit(n)) return ro(n)
        val to = to0.replaceFirstChar { it.uppercase() }; val old = n.title
        n.title = to; Logic.touch(n)
        return Out.Show(Answer("Renamed", "Renamed \u201c$old\u201d to \u201c$to\u201d.", toast = true, undo = { n.title = old; Logic.touch(n) }))
    }

    private fun snooze(n: Note, minutes: Int?): Out {
        val old = n.due
        val m = Logic.snooze(n, minutes ?: Store.settings.nagMinutes) ?: return ro(n)
        return Out.Show(Answer("Snoozed", "$m \u00b7 ${n.title}", say = "Okay. I\u2019ll remind you about ${n.title} ${Logic.spokenWhen(n.due!!)}.", toast = true, undo = { n.due = old; Logic.touch(n) }))
    }

    private fun prio(n: Note, p: Int): Out {
        if (!Store.canEdit(n)) return ro(n)
        val old = n.prio; n.prio = p; Logic.touch(n)
        return Out.Show(Answer("Priority", "\u201c${n.title}\u201d is now ${PRIO[p].lowercase(Locale.ROOT)} priority.", toast = true, undo = { n.prio = old; Logic.touch(n) }))
    }

    private fun stopNag(n: Note): Out {
        if (!Store.canEdit(n)) return ro(n)
        val old = n.nag; n.nag = false; Extras.setNoFollow(n.id, true); Logic.touch(n)
        return Out.Show(Answer("Okay", "I\u2019ll ring once for \u201c${n.title}\u201d and stop asking after that.", toast = true,
            undo = { n.nag = old; Extras.setNoFollow(n.id, false); Logic.touch(n) }))
    }

    // ---------- leftovers ----------
    fun leftovers(): List<Note> {
        val end = Parser.sod(System.currentTimeMillis()) + DAYMS
        return Store.notes.filter { !it.done && it.due != null && it.due!! < end && it.repeat == null && Store.canEdit(it) }.sortedBy { it.due }
    }

    /** Moves today's open reminders to the same time tomorrow (or tomorrow morning if that's earlier). */
    fun moveLeftovers(): Int {
        val l = leftovers(); val tomorrow = Parser.addDays(Parser.sod(System.currentTimeMillis()), 1)
        l.forEach { n ->
            val c = java.util.Calendar.getInstance().apply { timeInMillis = n.due!! }
            var at = Parser.setHM(tomorrow, c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
            if (at < Parser.setHM(tomorrow, Store.settings.morningHour, 0)) at = Parser.setHM(tomorrow, Store.settings.morningHour, 0)
            n.due = at; n.lastAlert = null; n.updated = System.currentTimeMillis(); n.dirty = true; n.editBy = Store.myName()
        }
        if (l.isNotEmpty()) App.changed()
        return l.size
    }

    private fun moveLeftoversAnswer(): Answer {
        val l = leftovers()
        if (l.isEmpty()) return Answer("Nothing to move", "Nothing is left for today. Well done!", toast = true)
        return Answer("Move to tomorrow?", "Move ${l.size} thing${s(l.size)} to tomorrow?", l.map { it.title + " \u00b7 " + Logic.fmtTime(it.due!!) },
            "Move ${l.size} thing${s(l.size)} to tomorrow: " + spokenList(l.take(6).map { it.title }) + "?", yes = "Move to tomorrow", no = "Leave them",
            onYes = { val k = moveLeftovers(); "Moved $k to tomorrow" }, icon = "calm")
    }

    private fun help() = Answer("What I can do", "Ask me things or tell me to change things. For example:", listOf(
        "\u201cWhat do I have tomorrow?\u201d", "\u201cAnything pending in shopping?\u201d", "\u201cWhen is the dentist?\u201d", "\u201cMove dentist to 5 PM\u201d",
        "\u201cMark milk done\u201d", "\u201cEvery Sunday remind me to clean the fridge\u201d", "\u201cRemind me to buy vegetables when I reach the market\u201d",
        "\u201cGood morning\u201d for your briefing, \u201cwrap up my day\u201d in the evening"),
        say = "You can ask me what you have tomorrow, what's pending in a list, or when something is. You can also say move dentist to 5 PM, mark milk done, or remind me when I reach the market.", icon = "mic")

    // ---------- agenda ----------
    fun agenda(c: Cmd.Agenda, evs: List<DayEvent>?): Answer {
        val now = System.currentTimeMillis(); val end = Parser.addDays(c.dayStart, c.days)
        val label = c.label.ifEmpty { "on " + Logic.dayLabel(c.dayStart) }
        val mine = Store.notes.filter { !it.done && it.due != null && it.due!! < end && (it.due!! >= c.dayStart || (c.dayStart <= Parser.sod(now) && it.due!! >= c.dayStart - DAYMS * 30)) }.sortedBy { it.due }
        val lines = mutableListOf<String>(); val parts = mutableListOf<String>()
        val ev = if (c.days == 1) evs.orEmpty() else emptyList()
        ev.forEach { lines.add((if (it.allDay) "All day" else Logic.fmtTime(it.start)) + " \u00b7 " + it.title + " (calendar)") }
        mine.forEach { lines.add((if (c.days > 1) Logic.dayLabel(it.due!!) + ", " else "") + Logic.fmtTime(it.due!!) + " \u00b7 " + it.title + if (it.due!! < now) " (overdue)" else "") }
        if (ev.isNotEmpty()) parts.add("You have ${ev.size} event${s(ev.size)} $label: " + spokenList(ev.take(6).map { it.title + if (it.allDay) ", all day" else " at " + Logic.fmtTime(it.start) }) + ".")
        if (mine.isNotEmpty()) parts.add((if (parts.isNotEmpty()) "And " else "You have ") + "${mine.size} reminder${s(mine.size)}: " +
            spokenList(mine.take(6).map { it.title + if (it.due!! < now) ", overdue" else (if (c.days > 1) " " + Logic.spokenWhen(it.due!!) else " at " + Logic.fmtTime(it.due!!)) }) + ".")
        val say = parts.joinToString(" ").ifEmpty { "Nothing planned $label. Enjoy!" }
        val head = label.replaceFirstChar { it.uppercase() }
        return Answer(head, if (lines.isEmpty()) "Nothing planned $label." else "${lines.size} thing${s(lines.size)} $label", lines, say, icon = "cal")
    }

    // ---------- place reminders ----------
    /** Saves a place reminder once the place is known. */
    fun addAtPlace(c: Cmd.AtPlace, placeId: String): Note {
        val r = Logic.understand(c.title, null)
        val now = System.currentTimeMillis()
        val n = Note(id = Logic.uid(), title = r.title.ifEmpty { c.title }, due = null, nag = false, created = now, updated = now,
            list = r.list.id, prio = r.prio, order = maxOf(now, Logic.maxOrder(r.list.id) + 1000), by = Store.myName(),
            notes = (if (c.leave) "When you leave the " else "When you reach the ") + (Extras.placeById(placeId)?.name ?: c.place))
        Store.notes.add(n)
        Extras.setLink(dev.bkar81.nudgely.data.PlaceLink(n.id, placeId, c.leave, c.every))
        Logic.touch(n)
        return n
    }
}
