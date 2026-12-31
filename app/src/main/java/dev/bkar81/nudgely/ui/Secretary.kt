package dev.bkar81.nudgely.ui

// Nudgely · answers, places and voices · © BYK. All Rights Reserved.
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.data.Extras
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.places.Places
import dev.bkar81.nudgely.voice.Model
import dev.bkar81.nudgely.voice.Models
import dev.bkar81.nudgely.voice.Neural
import dev.bkar81.nudgely.voice.VoiceCache
import dev.bkar81.nudgely.voice.Wav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

interface SecretaryActions {
    fun answerYes(); fun answerNo(); fun replay()
    fun askLocation(after: () -> Unit)
    fun placeHere(name: String)
    fun placeTyped(name: String, text: String)
    fun skipPlace()
}

// ---------------- the answer card ----------------
@Composable
fun AnswerSheet(st: UiState, a: SecretaryActions) {
    val ans = st.answer ?: return
    Sheet({ a.answerNo() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(pal.pSoft), contentAlignment = Alignment.Center) { Ico(ans.icon, 22.dp, pal.pText) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(ans.title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (st.asked.isNotEmpty()) Text("You asked: \u201c${st.asked}\u201d", color = pal.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            RoundBtn("speaker", "Say it again", 40.dp, pal.pText) { a.replay() }
            Spacer(Modifier.width(6.dp))
            RoundBtn("x", "Close", 40.dp) { a.answerNo() }
        }
        Spacer(Modifier.height(10.dp))
        Text(ans.text, color = pal.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (ans.items.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.bg2).padding(horizontal = 12.dp, vertical = 6.dp)) {
                ans.items.take(30).forEachIndexed { i, s ->
                    if (i > 0) HorizontalDivider(color = pal.line)
                    Text(s, color = pal.text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                }
                if (ans.items.size > 30) Text("and ${ans.items.size - 30} more", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
            }
        }
        if (st.answerHint.isNotEmpty()) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico("mic", 16.dp, pal.pText); Spacer(Modifier.width(6.dp)); Text(st.answerHint, color = pal.muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(14.dp))
        if (ans.yes != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryBtn(ans.yes, "check", modifier = Modifier.weight(1f)) { a.answerYes() }
            GhostBtn(ans.no ?: "No", modifier = Modifier.weight(1f)) { a.answerNo() }
        } else PrimaryBtn("Okay", modifier = Modifier.fillMaxWidth()) { a.answerNo() }
    }
}

// ---------------- place reminders ----------------
@Composable
fun PlaceAskSheet(st: UiState, a: SecretaryActions) {
    val c = st.placeAsk ?: return
    var typed by remember(c) { mutableStateOf("") }
    Sheet({ a.skipPlace() }) {
        SheetTitle("Where is the ${c.place}?", { a.skipPlace() })
        Text("I\u2019ll remind you to \u201c${c.title}\u201d when you " + (if (c.leave) "leave" else "reach") + " it. Save the place once, and I\u2019ll know it next time.",
            color = pal.muted, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        PrimaryBtn(if (st.locBusy) "Finding where you are\u2026" else "I\u2019m there now: use this spot", "pin", enabled = !st.locBusy, modifier = Modifier.fillMaxWidth()) { a.placeHere(c.place) }
        Spacer(Modifier.height(12.dp))
        Field("Or paste a map link or \u201clatitude, longitude\u201d", typed, { typed = it }, "12.9716, 77.5946")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostBtn("Save this place", "check", modifier = Modifier.weight(1f)) { a.placeTyped(c.place, typed) }
            GhostBtn("Save without place", modifier = Modifier.weight(1f)) { a.skipPlace() }
        }
        Text("Tip: in Google Maps, long-press the spot and copy the numbers at the top.", color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun LocationDisclosure(st: UiState) {
    val go = st.locAsk ?: return
    AlertDialog(onDismissRequest = { st.locAsk = null }, containerColor = pal.card,
        title = { Text("Let Nudgely use your location for place reminders?", color = pal.text, fontWeight = FontWeight.Bold) },
        text = { Text("Nudgely uses your location in the background, even when the app is closed, only to remind you when you reach or leave the places you save. " +
            "Android checks the places itself. Your location stays on this phone and is never sent anywhere. Next, Android asks you: pick \u201cAllow all the time\u201d. " +
            "You can turn this off any time in Settings.", color = pal.muted) },
        confirmButton = { TextButton({ st.locAsk = null; go() }) { Text("Turn on", color = pal.pText, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ st.locAsk = null }) { Text("Not now", color = pal.muted) } })
}

/** Place reminders that are waiting, on the Today screen. */
@Composable
fun PlacesCard(st: UiState, onTurnOn: () -> Unit) {
    Store.rev.intValue
    val links = Extras.activeLinks(); if (links.isEmpty()) return
    val ctx = LocalContext.current
    Spacer(Modifier.height(14.dp))
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico("pin", 22.dp, pal.pText); Spacer(Modifier.width(8.dp))
            Text("At a place", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = pal.text, modifier = Modifier.weight(1f)); Badge("${links.size}")
        }
        if (!Places.ready(ctx)) Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(pal.warnSoft).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("These can\u2019t ring until place reminders are on.", color = pal.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            PrimaryBtn("Turn on", small = true) { onTurnOn() }
        }
        links.forEach { k ->
            val n = Store.byId(k.note) ?: return@forEach; val p = Extras.placeById(k.place)
            Row(Modifier.fillMaxWidth().clickable { st.edit = n to false }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(n.title, color = pal.text, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text((if (k.every) "Every time you " else "When you ") + (if (k.leave) "leave" else "reach") + " the " + (p?.name ?: "place"), color = pal.muted, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Saved places in Settings. */
@Composable
fun PlacesList() {
    Store.rev.intValue
    val ctx = LocalContext.current
    val ps = Extras.places()
    if (ps.isEmpty()) { Text("No places yet. Say \u201cremind me to buy vegetables when I reach the market\u201d and I\u2019ll ask where the market is.", color = pal.muted, fontSize = 13.sp); return }
    ps.forEach { p ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico(if (p.name.equals("home", true)) "home" else "pin", 20.dp, pal.pText); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, color = pal.text, fontWeight = FontWeight.SemiBold)
                Text("%.4f, %.4f \u00b7 within %d m".format(p.lat, p.lng, p.radius), color = pal.muted, fontSize = 12.sp)
            }
            Select("", listOf(100 to "100 m", 150 to "150 m", 250 to "250 m", 500 to "500 m"), p.radius, Modifier.width(110.dp)) { r ->
                Extras.savePlaces(Extras.places().map { if (it.id == p.id) it.copy(radius = r) else it }); Places.register(ctx); Store.bump()
            }
            RoundBtn("trash", "Remove ${p.name}", 38.dp, pal.warn) { Places.removePlace(ctx, p.id) }
        }
    }
}

// ---------------- voices ----------------
/** Plays [text] in voice [id] for a preview: makes it once (kept for the alarm too), then plays it. Returns a problem to show, or null. */
private suspend fun playPreview(ctx: android.content.Context, id: String, text: String, still: () -> Boolean, started: () -> Unit): String? = withContext(Dispatchers.IO) {
    runCatching {
        val f = VoiceCache.file(ctx, id, text)
        if (!(f.exists() && f.length() > 100)) { val (a, sr) = Neural.generate(ctx, id, text); if (a.isEmpty()) error("the voice made no sound"); Wav.write(f, a, sr) }
        if (!still()) return@runCatching null
        withContext(Dispatchers.Main) { started() }
        Neural.playFile(f, alarm = false)
        val (sent, played) = Neural.lastPlay
        if (still() && sent > 0 && played < sent / 2) "the sound didn\u2019t reach the speaker. Check the media volume." else null
    }.getOrElse { e -> e.message ?: e.javaClass.simpleName }
}

/** A reminder's own voice: shows the choice with how it sounds, a Play button that reads [text] in it, and opens the voice list. */
@Composable
fun VoiceField(st: UiState, label: String, value: String, text: String, onChange: (String) -> Unit) {
    Store.rev.intValue
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("") }   // "", making, playing
    val eff = value.ifEmpty { Store.settings.voice }.let { if (it == "system" || Neural.usable(ctx, it)) it else "system" }
    val say = text.ifBlank { "Reminder. Buy a milk packet on your way home." }
    fun play() {
        if (state != "") { Neural.stop(); dev.bkar81.nudgely.voice.Voice.stop(); state = ""; return }
        if (eff == "system") { dev.bkar81.nudgely.voice.Voice.speak(say, force = true, voice = "system"); return }
        Neural.stop(); state = "making"
        scope.launch {
            val err = playPreview(ctx, eff, say, { state != "" }) { state = "playing" }
            if (err != null) App.toast("Couldn\u2019t play that voice: $err")
            state = ""
        }
    }
    Text(label, color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).border(1.5.dp, pal.line, RoundedCornerShape(14.dp))
            .clickable { Neural.stop(); st.voiceChoose = VoiceChoice(value, true, say) { onChange(it) } }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (value.isEmpty()) "Same as Settings (" + Neural.name(ctx, Store.settings.voice) + ")" else Neural.name(ctx, value), color = pal.text, fontSize = 15.sp)
                Models.voice(eff)?.desc?.takeIf { it.isNotEmpty() }?.let { Text(it, color = pal.muted, fontSize = 12.sp) }
            }
            Ico("chev", 18.dp, pal.muted)
        }
        Spacer(Modifier.width(8.dp))
        if (state == "making") Box(Modifier.size(46.dp).clickable { play() }, contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = pal.p, strokeWidth = 2.5.dp) }
        else RoundBtn(if (state == "playing") "stop" else "play", "Hear this reminder in this voice", 46.dp, pal.pText) { play() }
    }
    Row { LinkBtn("Fix how a word sounds") { st.sayAsOpen = true } }
}

@Composable
private fun PackRow(m: Model, onGet: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(800); tick++ } }
    tick
    val prog = Models.progress(ctx, m)
    when {
        Models.ready(ctx, m) -> {}
        prog != null -> Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(prog.second, color = pal.muted, fontSize = 13.sp)
            LinearProgressIndicator(progress = { prog.first }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = pal.p, trackColor = pal.bg2)
            Row(Modifier.padding(top = 4.dp)) { LinkBtn("Cancel") { Models.cancel(ctx, m) } }
        }
        else -> Column {
            Models.error(m)?.let { Text(it, color = pal.warn, fontSize = 13.sp) }
            PrimaryBtn("Download (${m.mb} MB, once)", "download", small = true) { onGet() }
            Text("Uses about ${m.unpackedMb} MB on the phone. After this it works offline.", color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** The voice list: in Settings it sets the voice for everything; for a reminder ([UiState.voiceChoose]) it sets that reminder's voice.
 *  Each voice has a Play button (it reads the reminder's own text when there is one) and a few words on how it sounds. Playing never changes the pick. */
@Composable
fun VoicePickerSheet(st: UiState) {
    val choice = st.voiceChoose
    if (!st.voicePick && choice == null) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    Store.rev.intValue
    var playing by remember { mutableStateOf("") }
    var making by remember { mutableStateOf("") }
    val close = { Neural.stop(); st.voicePick = false; st.voiceChoose = null }
    val current = choice?.value ?: Store.settings.voice
    fun textFor(id: String) = choice?.text ?: "Hi, I\u2019m ${Models.voice(id)?.name ?: "Nudgely"}. I\u2019ll remind you to buy the milk packet at 6 PM."
    fun sample(id0: String) {
        val id = id0.ifEmpty { "_settings" }   // "" means "Same as Settings"; "" is also "nothing playing"
        if (playing == id || making == id) { Neural.stop(); playing = ""; making = ""; return }
        Neural.stop(); playing = ""
        val v = id0.ifEmpty { Store.settings.voice }
        if (v == "system" || !Neural.usable(ctx, v)) { dev.bkar81.nudgely.voice.Voice.speak(textFor(v), force = true, voice = "system"); return }
        making = id
        scope.launch {
            val err = playPreview(ctx, v, textFor(v), { making == id || playing == id }) { making = ""; playing = id }
            if (err != null) App.toast("Couldn\u2019t play that voice: $err")
            if (playing == id) playing = ""; if (making == id) making = ""
        }
    }
    fun pick(id: String) {
        Neural.stop()
        if (choice != null) { choice.onPick(id); st.voiceChoose = null; return }
        Store.settings.voice = id; Store.saveSettings(); VoiceCache.render(ctx); App.toast("Voice: " + Neural.name(ctx, id))
    }
    @Composable fun row(id: String, title: String, sub: String) {
        val on = current == id
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) pal.pSoft else Color.Transparent).clickable { pick(id) }.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) pal.p else pal.line, CircleShape), contentAlignment = Alignment.Center) {
                if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(pal.p))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { Text(title, color = pal.text, fontWeight = FontWeight.SemiBold); Text(sub, color = pal.muted, fontSize = 12.sp) }
            val k = id.ifEmpty { "_settings" }
            if (making == k) Box(Modifier.size(38.dp).clickable { sample(id) }, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = pal.p, strokeWidth = 2.5.dp)
            }
            else RoundBtn(if (playing == k) "stop" else "play", "Play $title", 38.dp, pal.pText) { sample(id) }
        }
    }
    Sheet(close) {
        SheetTitle(if (choice != null) "Voice for this reminder" else "Choose a voice", close)
        Text(if (choice != null) "Tap \u25b6 to hear your reminder in a voice. Tap a voice to choose it." else
            "This voice reads reminders, answers and briefings. Tap \u25b6 to hear a voice, tap a voice to choose it. Each reminder can also have its own voice.", color = pal.muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        if (choice?.withDefault == true) row("", "Same as Settings", Neural.name(ctx, Store.settings.voice))
        row("system", "Android voice", "Built into the phone. Always works.")
        Section("Natural voices (${Models.VOICES.size})")
        if (!Models.ready(ctx, Models.KOKORO)) {
            Text("Very natural English voices that run on the phone, even offline.", color = pal.muted, fontSize = 13.sp)
            PackRow(Models.KOKORO) { Models.download(ctx, Models.KOKORO) }
        } else {
            listOf("American female" to Models.VOICES.filter { !it.british && it.female }, "American male" to Models.VOICES.filter { !it.british && !it.female },
                "British female" to Models.VOICES.filter { it.british && it.female }, "British male" to Models.VOICES.filter { it.british && !it.female }).forEach { (g, vs) ->
                Text(g, color = pal.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                vs.forEach { v -> row(v.id, v.name, v.desc) }
            }
            Neural.speed("kokoro")?.let { r -> if (r > 2.5) Text("This phone makes natural speech slowly, so long answers use the Android voice. Reminders still ring in your chosen voice.", color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        Row(Modifier.padding(top = 8.dp)) { LinkBtn("Fix how a word sounds") { st.sayAsOpen = true } }
        Text("Voices: ${Models.KOKORO.credit}. Speech engine: sherpa-onnx, Apache 2.0.", color = pal.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

/** "Say it as": the person writes a word and how Nudgely should say it. Used by every voice, the Android one too. */
@Composable
fun SayAsSheet(st: UiState) {
    if (!st.sayAsOpen) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(dev.bkar81.nudgely.data.Extras.sayAs()) }
    var word by remember { mutableStateOf("") }
    var say by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val close = { Neural.stop(); st.sayAsOpen = false }
    val v = (st.voiceChoose?.value ?: "").ifEmpty { Store.settings.voice }.let { if (it == "system" || Neural.usable(ctx, it)) it else "system" }
    fun hear(t: String) {
        if (t.isBlank()) return
        if (v == "system") { dev.bkar81.nudgely.voice.Voice.speak(t, force = true, voice = "system"); return }
        Neural.stop(); busy = true
        scope.launch { playPreview(ctx, v, t, { busy }) {}?.let { App.toast("Couldn\u2019t play: $it") }; busy = false }
    }
    fun save(l: List<Pair<String, String>>) { list = l; dev.bkar81.nudgely.data.Extras.saveSayAs(l); VoiceCache.render(ctx) }
    Sheet(close) {
        SheetTitle("Say it as", close)
        Text("If a voice says a word wrongly, write the word and how it should sound. Nudgely then says it that way in every voice.", color = pal.muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        list.forEachIndexed { i, (w, s) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(w, color = pal.text, fontWeight = FontWeight.SemiBold); Text("says \u201c$s\u201d", color = pal.muted, fontSize = 12.sp) }
                RoundBtn("play", "Hear $w", 38.dp, pal.pText) { hear(s) }
                RoundBtn("trash", "Remove $w", 38.dp, pal.warn) { save(list.filterIndexed { k, _ -> k != i }) }
            }
        }
        if (list.isEmpty()) Text("No words yet.", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
        Spacer(Modifier.height(8.dp))
        Field("Word", word, { word = it }, "Karthik")
        Field("Say it as", say, { say = it }, "Kaar-thick")
        Text("Write it the way it sounds. Spaces or hyphens between the parts help.", color = pal.muted, fontSize = 12.sp)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostBtn(if (busy) "Making\u2026" else "Hear it", "play", modifier = Modifier.weight(1f)) { hear(say) }
            PrimaryBtn("Add", "check", enabled = word.isNotBlank() && say.isNotBlank(), modifier = Modifier.weight(1f)) {
                save(list.filter { !it.first.equals(word.trim(), true) } + (word.trim() to say.trim())); word = ""; say = ""
                App.toast("Saved. Nudgely will say it that way.")
            }
        }
    }
}

// ---------------- Google sign-in problems ----------------
@Composable
fun SignInDialog(st: UiState) {
    val p = st.signIn ?: return
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = { st.signIn = null }, containerColor = pal.card,
        title = { Text(p.title, color = pal.text, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Google said: ${p.code}", color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                if (p.detail.isNotEmpty()) Text(p.detail, color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(8.dp))
                Text("What usually fixes it:", color = pal.muted, fontSize = 13.sp)
                p.hint.forEachIndexed { i, h -> Text("${i + 1}. $h", color = pal.text, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                Spacer(Modifier.height(6.dp))
                Text("This install\u2019s SHA-1:", color = pal.muted, fontSize = 12.sp)
                Text(p.sha1, color = pal.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = { TextButton({ copy(ctx, p.copyText(), "Details copied") }) { Text("Copy details", color = pal.pText, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ st.signIn = null }) { Text("Close", color = pal.muted) } })
}
