package dev.bkar81.nudgely

// Nudgely · sample data for screenshots (only used by the debug build) · © BYK. All Rights Reserved.
import android.content.Intent
import dev.bkar81.nudgely.data.DayEvent
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.MIN
import dev.bkar81.nudgely.logic.Parser
import dev.bkar81.nudgely.ui.UiState

object Demo {
    fun handle(a: MainActivity, i: Intent, st: UiState) {
        if (i.getBooleanExtra("demo", false)) seed(st)
        if (Store.str("demo") == "1") { st.demo = true; if (st.demoEvents.isEmpty()) events(st) }
        if (i.getBooleanExtra("testAlarm", false)) {
            val now = System.currentTimeMillis()
            Store.notes.add(Note(id = "alarmtest", title = "Take the clothes off the line", due = now + 40_000, nag = true, list = "me", dirty = false))
            App.changed()
        }
        if (i.getStringExtra("screen") != null) { st.edit = null; st.listening = false; st.share = null; st.catEdit = null; st.catNew = false }
        when (val s = i.getStringExtra("screen")) {
            null -> {}
            "today" -> st.go("home")
            "categories" -> st.go("lists")
            "category" -> Store.lists.firstOrNull { it.name == "Shopping list" }?.let { st.openList(it.id) }
            "listening" -> { st.go("home"); st.heard = "Remind me to call the bank tomorrow at 11"; st.listening = true }
            "edit" -> { st.go("upcoming"); Store.notes.firstOrNull { it.title.startsWith("Revise") }?.let { st.edit = it to false } }
            "alert" -> a.startActivity(Intent(a, AlertActivity::class.java).putExtra("demo", "first"))
            else -> st.go(s)
        }
    }

    private fun events(st: UiState) {
        val d = Parser.sod(System.currentTimeMillis())
        st.demoEvents.clear()
        st.demoEvents.add(DayEvent("e1", "Team stand-up", false, Parser.setHM(d, 9, 30), Parser.setHM(d, 9, 45), "#5B6CF0", "Work", ""))
        st.demoEvents.add(DayEvent("e2", "Parent\u2013teacher meeting", false, Parser.setHM(d, 16, 0), Parser.setHM(d, 16, 30), "#14A3A3", "Family", "School"))
        st.demoEvents.add(DayEvent("e3", "Badminton", false, Parser.setHM(d, 23, 0), Parser.setHM(d, 23, 50), "#3AA35B", "Family", ""))
    }

    private fun seed(st: UiState) {
        Store.notes.clear(); Store.putStr("demo", "1"); Store.settings.name = ""; Store.saveSettings()
        val now = System.currentTimeMillis(); val d = Parser.sod(now)
        fun cat(n: String) = Store.lists.firstOrNull { it.name == n }?.id ?: "me"
        var k = 0
        fun add(t: String, due: Long?, list: String = "me", rep: String? = null, prio: Int = 0, done: Boolean = false, notes: String = "") {
            Store.notes.add(Note(id = "demo${k++}", title = t, due = due, repeat = rep, prio = prio, done = done, doneAt = if (done) now - k * 3_600_000L else null, nag = due != null,
                notes = notes, list = list, order = (k * 1000).toLong(), dirty = false, created = now - 86_400_000L, lastAlert = now))
        }
        add("Call the bank about the EMI", now - 20 * MIN, prio = 3)
        add("Buy a milk packet", now + 45 * MIN, cat("Shopping list"))
        add("Pay the electricity bill", Parser.setHM(d, 23, 30), prio = 2)
        add("Revise chapter 5 for the science test", Parser.setHM(Parser.addDays(d, 1), 18, 0), cat("Education"), notes = "Pages 61 to 74")
        add("Weekly market review", Parser.setHM(Parser.addDays(d, 2), 10, 0), cat("Market learning"), rep = "weekly")
        add("Dentist appointment", Parser.setHM(Parser.addDays(d, 4), 11, 30))
        add("Car service", Parser.setHM(Parser.addDays(d, 6), 9, 0))
        add("Rice 5 kg", null, cat("Shopping list")); add("Tomatoes", null, cat("Shopping list"), prio = 2); add("Dish soap", null, cat("Shopping list"))
        add("Curd", null, cat("Shopping list"), done = true)
        add("Clean the fridge", null, cat("Cleaning checklist"))
        add("Water the plants", now - 3 * 3_600_000L, done = true)
        add("Morning walk", now - 6 * 3_600_000L, done = true)
        Store.save()
        Logic.captureList = "auto"
        st.demo = true; events(st)
    }
}
