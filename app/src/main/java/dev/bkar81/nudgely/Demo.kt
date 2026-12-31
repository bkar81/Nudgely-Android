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
        if (i.getBooleanExtra("testFollow", false)) {
            // a reminder that rang 2 hours ago and was not ticked: the follow-up must ask "Did you…?"
            val now = System.currentTimeMillis()
            Store.notes.add(Note(id = "followtest", title = "Buy a milk packet", due = now - 3 * 3_600_000L, nag = false, list = "me", dirty = false, lastAlert = now - 2 * 3_600_000L))
            Store.settings.followUps = true; Store.settings.followMinutes = 60; Store.saveSettings()
            App.changed()
        }
        if (i.getBooleanExtra("testPlace", false)) {
            val p = dev.bkar81.nudgely.places.Places.addPlace("Market", 12.9716, 77.5946)
            val n = dev.bkar81.nudgely.logic.Assistant.addAtPlace(dev.bkar81.nudgely.logic.Cmd.AtPlace("Buy vegetables", "market", false, false), p.id)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ dev.bkar81.nudgely.places.Places.arrived(a.applicationContext, p.id, false) }, 4_000)
            n.dirty = false
        }
        i.getStringExtra("voiceGet")?.let { id -> dev.bkar81.nudgely.voice.Models.download(a, dev.bkar81.nudgely.voice.Models.byId(id)) }
        i.getStringExtra("voiceGen")?.let { v ->
            // makes test speech into files/voicecache/test_<voice>.wav and writes how long it took
            dev.bkar81.nudgely.voice.Neural.exec.execute {
                val out = java.io.File(a.filesDir, "voicetest.txt")
                runCatching {
                    val t0 = System.currentTimeMillis()
                    val (s0, sr) = dev.bkar81.nudgely.voice.Neural.generate(a, v, "Good morning Meenakshi! You have three reminders today. The dentist is at 5:30 PM, Venkat's tickets, and \u20b9500 for the milk packets.")
                    val ms = System.currentTimeMillis() - t0
                    dev.bkar81.nudgely.voice.Wav.write(java.io.File(a.filesDir, "voicecache/test_" + v.replace(':', '_') + ".wav"), s0, sr)
                    out.appendText("$v ok samples=${s0.size} sr=$sr secs=${"%.2f".format(s0.size / sr.toDouble())} took_ms=$ms\n")
                }.onFailure { out.appendText("$v FAIL ${it.javaClass.simpleName}: ${it.message}\n") }
            }
        }
        i.getStringExtra("sayAsTest")?.let { v ->
            // a "say it as" fix must change what the voice says: same sentence, with and without the fix
            dev.bkar81.nudgely.voice.Neural.exec.execute {
                val out = java.io.File(a.filesDir, "voicetest.txt")
                runCatching {
                    val text = "Call Karthik about the car loan."
                    dev.bkar81.nudgely.data.Extras.saveSayAs(emptyList())
                    val (s1, sr) = dev.bkar81.nudgely.voice.Neural.generate(a, v, text)
                    dev.bkar81.nudgely.data.Extras.saveSayAs(listOf("Karthik" to "Kaar-thick"))
                    val (s2, _) = dev.bkar81.nudgely.voice.Neural.generate(a, v, text)
                    dev.bkar81.nudgely.voice.Wav.write(java.io.File(a.filesDir, "voicecache/test_sayas_off.wav"), s1, sr)
                    dev.bkar81.nudgely.voice.Wav.write(java.io.File(a.filesDir, "voicecache/test_sayas_on.wav"), s2, sr)
                    out.appendText("sayas $v prepared=\"${dev.bkar81.nudgely.voice.SpeechText.prepare(text)}\" off_secs=${"%.2f".format(s1.size / sr.toDouble())} on_secs=${"%.2f".format(s2.size / sr.toDouble())} same=${s1.contentEquals(s2)}\n")
                }.onFailure { out.appendText("sayas $v FAIL ${it.message}\n") }
            }
        }
        i.getStringExtra("voicePlay")?.let { v ->
            // plays the test file twice, each time after a stop, the way the Play button does; records what reached the speaker
            dev.bkar81.nudgely.voice.Neural.exec.execute {
                val out = java.io.File(a.filesDir, "voicetest.txt")
                val f = java.io.File(a.filesDir, "voicecache/test_" + v.replace(':', '_') + ".wav")
                for (n in 1..2) runCatching {
                    dev.bkar81.nudgely.voice.Neural.stop()
                    val t0 = System.currentTimeMillis()
                    dev.bkar81.nudgely.voice.Neural.playFile(f, alarm = false)
                    val (sent, played) = dev.bkar81.nudgely.voice.Neural.lastPlay
                    out.appendText("play $v try$n sent=$sent played=$played ms=${System.currentTimeMillis() - t0}\n")
                }.onFailure { out.appendText("play $v try$n FAIL ${it.message}\n") }
            }
        }
        i.getStringExtra("voiceAlarm")?.let { v ->
            // a reminder ringing in this voice from pre-made audio, as the alarm does
            dev.bkar81.nudgely.voice.Neural.exec.execute {
                val out = java.io.File(a.filesDir, "voicetest.txt")
                runCatching {
                    val text = "Reminder. Take the clothes off the line before it rains, and call the plumber about the kitchen tap."
                    val (s0, sr) = dev.bkar81.nudgely.voice.Neural.generate(a, v, text)
                    dev.bkar81.nudgely.voice.Wav.write(dev.bkar81.nudgely.voice.VoiceCache.file(a, v, text), s0, sr)
                    dev.bkar81.nudgely.voice.Wav.write(java.io.File(a.filesDir, "voicecache/test_alarm_" + v.replace(':', '_') + ".wav"), s0, sr)
                    val t0 = System.currentTimeMillis()
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        dev.bkar81.nudgely.voice.Voice.speakAlarm(a.applicationContext, text, v) {
                            val (sent, played) = dev.bkar81.nudgely.voice.Neural.lastPlay
                            out.appendText("alarm $v audio_secs=${"%.2f".format(s0.size / sr.toDouble())} sent=$sent played=$played ended_after_ms=${System.currentTimeMillis() - t0}\n")
                        }
                    }
                }.onFailure { out.appendText("alarm $v FAIL ${it.message}\n") }
            }
        }
        i.getStringExtra("earlyTest")?.let { v ->
            // a reminder with an alert 2 minutes before, rung by the real alarm with the app in the background
            val out = java.io.File(a.filesDir, "voicetest.txt")
            val E = dev.bkar81.nudgely.data.Extras
            // old reminders keep one alert; new ones start with the Settings alerts
            val old = Note(id = Logic.uid(), title = "Old reminder", due = System.currentTimeMillis() + 86_400_000, created = E.alertsFrom() - 60_000)
            E.saveDefaultAlerts(listOf(10, 1440))
            val fresh = Note(id = Logic.uid(), title = "Fresh reminder", due = System.currentTimeMillis() + 86_400_000)
            out.appendText("migrate old=${E.alertsOf(old)} new=${E.alertsOf(fresh)} default=${E.defaultAlerts()}\n")
            E.saveDefaultAlerts(emptyList())
            val now = System.currentTimeMillis()
            val n = Note(id = Logic.uid(), title = "Pay the school fees", due = now + 180_000, created = now, updated = now)
            E.setAlerts(n.id, listOf(2)); E.setVoice(n.id, v)
            dev.bkar81.nudgely.voice.Neural.exec.execute {
                runCatching {
                    val text = dev.bkar81.nudgely.alerts.Alerts.earlyText(n, 2)
                    val (s0, sr) = dev.bkar81.nudgely.voice.Neural.generate(a, v, text)
                    dev.bkar81.nudgely.voice.Wav.write(dev.bkar81.nudgely.voice.VoiceCache.file(a, v, text), s0, sr)
                    dev.bkar81.nudgely.voice.Wav.write(java.io.File(a.filesDir, "voicecache/test_early_" + v.replace(':', '_') + ".wav"), s0, sr)
                    out.appendText("early made text=\"$text\" secs=${"%.2f".format(s0.size / sr.toDouble())}\n")
                }.onFailure { out.appendText("early FAIL ${it.message}\n") }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Store.notes.add(n); App.changed()
                    out.appendText("early set at=${dev.bkar81.nudgely.alerts.Alarms.nextEarlyAt(n)?.let { (it - now) / 1000 }}s_after_start due=${(n.due!! - now) / 1000}s\n")
                }
            }
        }
        if (i.getStringExtra("screen") != null) { st.edit = null; st.listening = false; st.share = null; st.catEdit = null; st.catNew = false
            st.answer = null; st.placeAsk = null; st.voicePick = false; st.voiceChoose = null; st.sayAsOpen = false; st.signIn = null; st.locAsk = null }
        when (val s = i.getStringExtra("screen")) {
            null -> {}
            "today" -> st.go("home")
            "categories" -> st.go("lists")
            "category" -> Store.lists.firstOrNull { it.name == "Shopping list" }?.let { st.openList(it.id) }
            "listening" -> { st.go("home"); st.heard = "Remind me to call the bank tomorrow at 11"; st.listening = true }
            "edit" -> { st.go("upcoming"); Store.notes.firstOrNull { it.title.startsWith("Revise") }?.let { st.edit = it to false } }
            "alerts" -> { st.go("upcoming"); Store.notes.firstOrNull { it.title.startsWith("Revise") }?.let { n -> dev.bkar81.nudgely.data.Extras.setAlerts(n.id, listOf(30, 1440))
                // opened a moment later, so the sheet reads the alerts afresh
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ st.edit = n to false }, 800) } }
            "settingsalerts" -> { dev.bkar81.nudgely.data.Extras.saveDefaultAlerts(listOf(30)); Store.bump(); st.go("settings") }
            "alert" -> a.startActivity(Intent(a, AlertActivity::class.java).putExtra("demo", "first"))
            "follow" -> a.startActivity(Intent(a, AlertActivity::class.java).putExtra("demo", "follow"))
            "answer" -> { st.go("home"); st.asked = "Anything pending in shopping?"; st.answer = dev.bkar81.nudgely.logic.Assistant.pending("shopping list") }
            "agenda" -> { st.go("home"); st.asked = "What do I have tomorrow?"; st.answer = dev.bkar81.nudgely.logic.Assistant.agenda(dev.bkar81.nudgely.logic.Cmd.Agenda(Parser.addDays(Parser.sod(System.currentTimeMillis()), 1), 1, "tomorrow"), null) }
            "brief" -> { st.go("home"); st.asked = ""; st.answer = dev.bkar81.nudgely.brief.Briefing.morning(st.demoEvents.toList()) }
            "wrap" -> { st.go("home"); st.asked = ""; st.answer = dev.bkar81.nudgely.brief.Briefing.evening() }
            "placeask" -> { st.go("home"); st.placeAsk = dev.bkar81.nudgely.logic.Cmd.AtPlace("Buy vegetables", "market", false, false) }
            "places" -> { places(); st.go("home") }
            "locask" -> { st.go("settings"); st.locAsk = {} }
            "voices" -> { st.go("settings"); st.voicePick = true }
            "voicechoose" -> { st.go("upcoming"); Store.notes.firstOrNull { it.title.startsWith("Revise") }?.let { n -> st.edit = n to false
                // opened a moment later, as when the voice field is tapped in the open reminder
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ st.voiceChoose = dev.bkar81.nudgely.ui.VoiceChoice("", true, "Reminder. " + n.title) {} }, 1200) } }
            "sayas" -> { st.go("settings"); if (dev.bkar81.nudgely.data.Extras.sayAs().isEmpty()) dev.bkar81.nudgely.data.Extras.saveSayAs(listOf("Karthik" to "Kaar-thick", "EMI" to "E M I")); st.sayAsOpen = true }
            "signin" -> { st.go("settings"); st.signIn = dev.bkar81.nudgely.google.SignInError.explain(a,
                com.google.android.gms.common.api.ApiException(com.google.android.gms.common.api.Status(10)), false) }
            "widget" -> a.startActivity(Intent().setClassName(a, "dev.bkar81.nudgely.WidgetPreviewActivity"))
            else -> st.go(s)
        }
    }

    private fun places() {
        if (dev.bkar81.nudgely.data.Extras.places().isNotEmpty()) return
        val m = dev.bkar81.nudgely.places.Places.addPlace("Market", 12.9716, 77.5946); val o = dev.bkar81.nudgely.places.Places.addPlace("Office", 12.9352, 77.6245)
        dev.bkar81.nudgely.logic.Assistant.addAtPlace(dev.bkar81.nudgely.logic.Cmd.AtPlace("Buy vegetables", "market", false, false), m.id).dirty = false
        dev.bkar81.nudgely.logic.Assistant.addAtPlace(dev.bkar81.nudgely.logic.Cmd.AtPlace("Switch off the AC", "office", true, false), o.id).dirty = false
        Store.save()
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
