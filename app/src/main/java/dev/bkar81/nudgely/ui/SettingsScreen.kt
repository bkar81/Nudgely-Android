package dev.bkar81.nudgely.ui

// Nudgely · settings · © BYK. All Rights Reserved.
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.alerts.Alarms
import dev.bkar81.nudgely.alerts.Alerts
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.google.Google

interface SettingsActions {
    fun connect(); fun disconnect(); fun syncNow(); fun askNotifications(); fun askExact(); fun testAlert(); fun testVoice()
    fun exportBackup(); fun importBackup(); fun clearDone(); fun voiceSettings()
    fun turnOnPlaces(); fun turnOffPlaces(); fun openVoices(); fun openSayAs(); fun briefNow(); fun wrapNow(); fun timesChanged()
}

private fun hourName(h: Int) = when { h == 0 -> "12 AM"; h < 12 -> "$h AM"; h == 12 -> "12 PM"; else -> "${h - 12} PM" }
private fun hm(h: Int, m: Int) = if (m == 0) hourName(h) else hourName(h).replace(" ", ":%02d ".format(m))

@Composable
private fun Guide(title: String, steps: List<String>) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(pal.bg2)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico("chev", 16.dp, pal.pText, Modifier.graphicsLayer { rotationZ = if (open) 90f else 0f }); Spacer(Modifier.width(8.dp))
            Text(title, color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        if (open) Column(Modifier.padding(start = 14.dp, end = 12.dp, bottom = 12.dp)) {
            steps.forEachIndexed { i, s -> Text("${i + 1}. $s", color = pal.text, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
fun SettingsScreen(a: SettingsActions) {
    Store.rev.intValue
    val s = Store.settings; val ctx = App.ctx
    fun set(f: () -> Unit) { f(); Store.saveSettings() }
    val mins = listOf(5 to "5 min", 10 to "10 min", 15 to "15 min", 20 to "20 min", 30 to "30 min", 60 to "1 hour")
    Column {
        ViewHead("Settings", "gear")
        Section("Google Calendar")
        CardBox {
            val name = Store.str("gname")
            Text(if (Google.wasConnected()) "Connected" + (name?.let { " as $it" } ?: "") else "Not connected", fontWeight = FontWeight.Bold, color = pal.text)
            Text(if (Google.wasConnected()) "Notes sync with your Nudgely calendars, so your phone and PC stay in step." else "Nudgely works fully on this phone. Connect Google to sync with your PC and share categories.",
                color = pal.muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (Google.wasConnected()) { PrimaryBtn("Sync now", "cloud", small = true) { a.syncNow() }; GhostBtn("Disconnect") { a.disconnect() } }
                else PrimaryBtn("Connect Google", "google", small = true) { a.connect() }
            }
            Toggle("Show my calendar events", "Read only. Nudgely never writes to your main calendar.", s.showEvents) { set { s.showEvents = it } }
            Select("Extra Google Calendar alerts if I ignore a note", listOf(0 to "None, one alert only", 1 to "1 extra alert", 2 to "2 extra alerts", 3 to "3 extra alerts"), s.googleNags) { v -> set { s.googleNags = v } }
            Text("These are for your PC and Google Calendar. On this phone, Nudgely rings by itself. If Google Calendar on this phone also pops up, turn off its notifications for the Nudgely calendars.", color = pal.muted, fontSize = 12.sp)
            Toggle("Use full calendar permission", "Only if connecting fails with the normal permission.", s.fullScope) { set { s.fullScope = it } }
            val sha = remember { dev.bkar81.nudgely.google.SignInError.sha1(ctx) }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("This install’s SHA-1", fontWeight = FontWeight.SemiBold, color = pal.text, fontSize = 14.sp)
                    Text(sha, color = pal.muted, fontSize = 12.sp)
                }
                LinkBtn("Copy") { copy(ctx, sha, "SHA-1 copied") }
            }
            Guide("How to set up Google (one time)", listOf(
                "Open console.cloud.google.com on a computer and pick the Google Cloud project you made for Nudgely (the same one your PC uses).",
                "Go to Clients (or Credentials) \u203a Create client \u203a type Android.",
                "Package name: dev.bkar81.nudgely. SHA-1: the one shown just above (“This install’s SHA-1”). Press Create.",
                "If you install Nudgely from the Play Store, make one more Android client with the SHA-1 from Play Console \u203a App integrity.",
                "Under Audience \u203a Test users, make sure your Gmail is there.",
                "Come back here and press Connect Google. Google may say it hasn\u2019t verified the app: press Continue and allow every box."))
            Guide("How to share a category", listOf(
                "In Google Cloud, add the other person\u2019s Gmail under Google Auth Platform \u203a Audience \u203a Test users.",
                "Open Categories, pick one, press Share, type their Gmail, pick Can edit or Read only and confirm. Google emails them.",
                "Press Send code and send it to them yourself. Nudgely never sends anything by itself.",
                "They connect Google with their own account, then open Categories \u203a Join it and paste the code.",
                "To stop sharing, open Share and press the bin next to their address."))
        }
        Section("You")
        CardBox {
            var nm by remember { mutableStateOf(s.name) }
            Field("What should I call you?", nm, { nm = it; s.name = it.trim(); Store.saveSettings() }, "From your Google account")
        }
        Section("Reminders")
        CardBox {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Select("No time said? Remind me in", mins, s.defaultMinutes, Modifier.weight(1f)) { v -> set { s.defaultMinutes = v } }
                Select("Nag again every", mins, s.nagMinutes, Modifier.weight(1f)) { v -> set { s.nagMinutes = v }; Alarms.rescheduleAll(ctx) }
            }
            Select("\u201cMorning\u201d means", (6..10).map { it to "$it AM" }, s.morningHour) { v -> set { s.morningHour = v } }
            Toggle("Nag new notes", "Keep asking until I tick it off", s.nag) { set { s.nag = it } }
            var defs by remember { mutableStateOf(dev.bkar81.nudgely.data.Extras.defaultAlerts()) }
            AlertsEditor("Alerts for new reminders", defs) { defs = it; dev.bkar81.nudgely.data.Extras.saveDefaultAlerts(it) }
            Text("Every new reminder rings at its time and also at these times before. You can change them in each reminder.", color = pal.muted, fontSize = 12.sp)
            Toggle("Save as soon as I stop talking", "Off: check the text first, then press send", s.autoSave) { set { s.autoSave = it } }
        }
        Section("Your secretary")
        CardBox {
            Select("Morning briefing", listOf("open" to "When I first open Nudgely (before noon)", "time" to "At a set time", "off" to "Off"), s.briefMode) { v -> set { s.briefMode = v }; a.timesChanged() }
            if (s.briefMode == "time") Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Select("Hour", (5..11).map { it to hourName(it) }, s.briefHour, Modifier.weight(1f)) { v -> set { s.briefHour = v }; a.timesChanged() }
                Select("Minute", listOf(0, 15, 30, 45).map { it to ":%02d".format(it) }, s.briefMin, Modifier.weight(1f)) { v -> set { s.briefMin = v }; a.timesChanged() }
            }
            Toggle("Evening wrap-up", "What got done, what’s left, and an offer to move it to tomorrow", s.wrapOn) { set { s.wrapOn = it }; a.timesChanged() }
            if (s.wrapOn) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Select("Hour", (17..23).map { it to hourName(it) }, s.wrapHour, Modifier.weight(1f)) { v -> set { s.wrapHour = v }; a.timesChanged() }
                Select("Minute", listOf(0, 15, 30, 45).map { it to ":%02d".format(it) }, s.wrapMin, Modifier.weight(1f)) { v -> set { s.wrapMin = v }; a.timesChanged() }
            }
            Toggle("Follow up after reminders", "Asks “Did you buy the milk?” until you say yes", s.followUps) { set { s.followUps = it }; Alarms.rescheduleAll(ctx) }
            if (s.followUps) Select("Ask again after", listOf(15 to "15 min", 30 to "30 min", 60 to "1 hour", 120 to "2 hours", 180 to "3 hours"), s.followMinutes) { v -> set { s.followMinutes = v }; Alarms.rescheduleAll(ctx) }
            Text("Reminders with “Nag me” on ask every ${s.nagMinutes} min instead.", color = pal.muted, fontSize = 12.sp)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostBtn("Brief me now", "sun") { a.briefNow() }
                GhostBtn("Wrap up now", "moon") { a.wrapNow() }
            }
        }
        Section("Place reminders")
        CardBox {
            val ready = dev.bkar81.nudgely.places.Places.ready(ctx)
            Toggle("Remind me at places", if (ready) "On. Android checks your saved places, even when the app is closed." else if (s.placesOn) "Needs location “Allow all the time”. Tap to fix." else "Off. Turn on to use “when I reach the market”.", s.placesOn && ready) {
                if (it) a.turnOnPlaces() else a.turnOffPlaces()
            }
            PlacesList()
        }
        Section("Alerts on this phone")
        CardBox {
            StatusRow("Notifications", if (Alerts.canNotify(ctx)) "On" else "Off. Reminders can\u2019t show.", if (Alerts.canNotify(ctx)) null else "Turn on") { a.askNotifications() }
            StatusRow("Ring on time", if (Alarms.canExact(ctx)) "On. Reminders ring at the exact minute, even when the app is closed." else "Off. Android may delay reminders by a few minutes.",
                if (Alarms.canExact(ctx)) null else "Allow") { a.askExact() }
            Toggle("Read reminders aloud when the app is closed", "Says \u201cReminder. Buy a milk packet\u201d when the phone isn\u2019t on silent", s.speakClosed) { set { s.speakClosed = it } }
            Row(Modifier.padding(top = 6.dp)) { GhostBtn("Send a test alert", "bell") { a.testAlert() } }
        }
        Section("Voice")
        CardBox {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Speaking voice", fontWeight = FontWeight.SemiBold, color = pal.text, fontSize = 15.sp)
                    Text(dev.bkar81.nudgely.voice.Neural.name(ctx, s.voice), color = pal.muted, fontSize = 13.sp)
                }
                PrimaryBtn("Choose", "speaker", small = true) { a.openVoices() }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Say it as", fontWeight = FontWeight.SemiBold, color = pal.text, fontSize = 15.sp)
                    Text(dev.bkar81.nudgely.data.Extras.sayAs().size.let { if (it == 0) "Fix how a voice says a word" else "$it word" + (if (it == 1) "" else "s") + " fixed" }, color = pal.muted, fontSize = 13.sp)
                }
                GhostBtn("Open", "edit") { a.openSayAs() }
            }
            Toggle("Read reminders aloud", "Uses your phone\u2019s built-in voice", s.readAloud) { set { s.readAloud = it } }
            Toggle("Listen for my answer", "On the alert screen, say \u201cdone\u201d, \u201csnooze 10 minutes\u201d or \u201ctomorrow\u201d", s.listenReply) { set { s.listenReply = it } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Select("Accent", listOf("en-IN" to "English (India)", "en-US" to "English (US)", "en-GB" to "English (UK)"), s.lang, Modifier.weight(1f)) { v -> set { s.lang = v } }
                Select("Speaking speed", listOf(0.85f to "Slow", 1f to "Normal", 1.15f to "Fast"), s.rate, Modifier.weight(1f)) { v -> set { s.rate = v } }
            }
            Toggle("Use offline voice when it\u2019s ready", "Uses the phone\u2019s on-device speech if its English pack is downloaded. Otherwise the phone\u2019s normal voice typing (needs internet).", s.preferOffline) { set { s.preferOffline = it } }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostBtn("Test voice", "speaker") { a.testVoice() }
                GhostBtn("Offline voice settings", "download") { a.voiceSettings() }
            }
        }
        Section("Look")
        CardBox { Select("Theme", listOf("auto" to "Match my phone", "light" to "Light", "dark" to "Dark"), s.theme) { v -> set { s.theme = v } } }
        Section("Your data")
        CardBox {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostBtn("Export backup", modifier = Modifier.weight(1f)) { a.exportBackup() }
                GhostBtn("Import backup", modifier = Modifier.weight(1f)) { a.importBackup() }
            }
            Row(Modifier.padding(top = 8.dp)) { GhostBtn("Clear done notes", danger = true) { a.clearDone() } }
            Text("Your notes are saved on this phone and, if you connect Google, in your own Google Calendar. Nudgely has no server and sends your notes nowhere else.", color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MascotImg(64.dp)
            Text("Nudgely ${App.VERSION}", fontWeight = FontWeight.Bold, color = pal.text)
            Text("Made by BYK \u00b7 All Rights Reserved", color = pal.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Text("Natural voices: Kokoro v1.0 by hexgrad (Apache 2.0). Speech engine: sherpa-onnx (Apache 2.0).", color = pal.muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp))
            Text("Ask for permission to reuse: bkar.dev@gmail.com", color = pal.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun StatusRow(title: String, sub: String, btn: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold, color = pal.text, fontSize = 15.sp); Text(sub, color = pal.muted, fontSize = 13.sp) }
        if (btn != null) { Spacer(Modifier.width(8.dp)); PrimaryBtn(btn, small = true) { onClick() } }
    }
}
