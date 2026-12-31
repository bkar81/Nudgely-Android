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
import dev.bkar81.nudgely.voice.VoiceRecorder
import dev.bkar81.nudgely.voice.Wav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

interface SecretaryActions {
    fun answerYes(); fun answerNo(); fun replay()
    fun askMic(after: () -> Unit)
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
/** Voice choices for a drop-down. [withDefault] adds "Same as Settings". */
@Composable
fun VoiceSelect(label: String, value: String, withDefault: Boolean, onChange: (String) -> Unit) {
    Store.rev.intValue
    val ctx = LocalContext.current
    val opts = mutableListOf<Pair<String, String>>()
    if (withDefault) opts.add("" to "Same as Settings (" + Neural.name(ctx, Store.settings.voice) + ")")
    opts.add("system" to "Android voice")
    if (Neural.hasMyVoice(ctx)) opts.add("me" to "My voice")
    if (Models.ready(ctx, Models.KOKORO)) Models.VOICES.forEach { opts.add(it.id to it.name + " \u00b7 " + it.label) }
    if (opts.none { it.first == value }) opts.add(value to Neural.name(ctx, value))
    Select(label, opts, value) { onChange(it) }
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

/** Settings › Voice: pick the voice, hear samples, set up my voice. */
@Composable
fun VoicePickerSheet(st: UiState) {
    if (!st.voicePick) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    Store.rev.intValue
    var playing by remember { mutableStateOf("") }
    var making by remember { mutableStateOf("") }
    val close = { Neural.stop(); st.voicePick = false }
    fun sample(id: String) {
        if (playing == id || making == id) { Neural.stop(); playing = ""; making = ""; return }
        Neural.stop(); playing = ""; making = id
        scope.launch {
            val err = withContext(Dispatchers.IO) {
                runCatching {
                    val nm = Models.voice(id)?.name ?: "your voice"
                    val text = if (id == "me") "This is your own voice. I\u2019ll remind you to buy the milk packet at 6 PM." else "Hi, I\u2019m $nm. I\u2019ll remind you to buy the milk packet at 6 PM."
                    val f = File(VoiceCache.dir(ctx), "sample_${id.replace(':', '_')}.wav")
                    if (!f.exists() || id == "me") { val (a, sr) = Neural.generate(ctx, id, text); if (a.isEmpty()) error("the voice made no sound"); Wav.write(f, a, sr) }
                    if (making != id) return@runCatching null
                    withContext(Dispatchers.Main) { making = ""; playing = id }
                    Neural.playFile(f, alarm = false)
                    val (sent, played) = Neural.lastPlay
                    if (playing == id && sent > 0 && played < sent / 2) "the sound didn\u2019t reach the speaker. Check the media volume." else null
                }.getOrElse { e -> e.message ?: e.javaClass.simpleName }
            }
            if (err != null) App.toast("Couldn\u2019t play that voice: $err")
            if (playing == id) playing = ""; if (making == id) making = ""
        }
    }
    fun pick(id: String) { Store.settings.voice = id; Store.saveSettings(); VoiceCache.render(ctx); App.toast("Voice: " + Neural.name(ctx, id)) }
    @Composable fun row(id: String, title: String, sub: String) {
        val on = Store.settings.voice == id
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) pal.pSoft else Color.Transparent).clickable { pick(id) }.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) pal.p else pal.line, CircleShape), contentAlignment = Alignment.Center) {
                if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(pal.p))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { Text(title, color = pal.text, fontWeight = FontWeight.SemiBold); Text(sub, color = pal.muted, fontSize = 12.sp) }
            if (id != "system" && making == id) Box(Modifier.size(38.dp).clickable { sample(id) }, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = pal.p, strokeWidth = 2.5.dp)
            }
            else if (id != "system") RoundBtn(if (playing == id) "stop" else "play", "Play a sample of $title", 38.dp, pal.pText) { sample(id) }
            else RoundBtn("play", "Play a sample", 38.dp, pal.pText) { dev.bkar81.nudgely.voice.Voice.speak("Hi! I\u2019ll remind you to buy the milk packet at 6 PM.", force = true, voice = "system") }
        }
    }
    Sheet(close) {
        SheetTitle("Choose a voice", close)
        Text("This voice reads reminders, answers and briefings. Each reminder can also have its own voice: open it and pick one.", color = pal.muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        row("system", "Android voice", "Built into the phone. Always works.")
        if (Neural.MY_VOICE_ON) { Section("My voice")
        if (Neural.hasMyVoice(ctx)) {
            row("me", "My voice", "Made from your recording")
            Row {
                LinkBtn("Record again") { st.voicePick = false; st.voiceSetup = true }
                LinkBtn("Send my recording") {
                    Neural.share(ctx, listOf("my-recording.wav" to Neural.myRecordingFile(ctx), "my-voice-part.wav" to Neural.myVoiceFile(ctx),
                        "my-voice-test.wav" to File(VoiceCache.dir(ctx), "sample_me.wav")), "Send my voice recording")
                }
            }
        } else GhostBtn("Set up my voice", "mic") { st.voicePick = false; st.voiceSetup = true } }
        Section("Natural voices (${Models.VOICES.size})")
        if (!Models.ready(ctx, Models.KOKORO)) {
            Text("Very natural English voices that run on the phone, even offline.", color = pal.muted, fontSize = 13.sp)
            PackRow(Models.KOKORO) { Models.download(ctx, Models.KOKORO) }
        } else {
            listOf("American female" to Models.VOICES.filter { !it.british && it.female }, "American male" to Models.VOICES.filter { !it.british && !it.female },
                "British female" to Models.VOICES.filter { it.british && it.female }, "British male" to Models.VOICES.filter { it.british && !it.female }).forEach { (g, vs) ->
                Text(g, color = pal.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                vs.forEach { v -> row(v.id, v.name, v.label) }
            }
            Neural.speed("kokoro")?.let { r -> if (r > 2.5) Text("This phone makes natural speech slowly, so long answers use the Android voice. Reminders still ring in your chosen voice.", color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        Text("Voices: ${Models.KOKORO.credit}. Speech engine: sherpa-onnx, Apache 2.0.", color = pal.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
    }
}

/** Record once, hear a test sentence in your own voice, then decide. */
@Composable
fun VoiceSetupSheet(st: UiState, a: SecretaryActions) {
    if (!st.voiceSetup || !Neural.MY_VOICE_ON) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    Store.rev.intValue
    val rec = remember { VoiceRecorder(ctx) }
    var step by remember { mutableStateOf("record") }    // record, recording, making, preview
    var mine by remember { mutableStateOf(false) }
    var secs by remember { mutableFloatStateOf(0f) }
    var level by remember { mutableFloatStateOf(0f) }
    var part by remember { mutableStateOf<Pair<FloatArray, Int>?>(null) }
    var full by remember { mutableStateOf<Pair<FloatArray, Int>?>(null) }
    var lastTest by remember { mutableStateOf<Pair<FloatArray, Int>?>(null) }
    var quality by remember { mutableStateOf("") }
    var took by remember { mutableStateOf("") }
    var test by remember { mutableStateOf("Hi! This is your Nudgely voice. Don\u2019t forget to buy the milk packet on your way home.") }
    val close = { if (step == "recording") rec.stop(); Neural.stop(); st.voiceSetup = false }

    fun preview() {
        val p = part ?: return
        step = "making"
        scope.launch {
            val t0 = System.currentTimeMillis()
            val out = withContext(Dispatchers.IO) { runCatching { Neural.generate(ctx, "me", test, refOverride = p) }.getOrNull() }
            if (out == null || out.first.isEmpty()) { App.toast("Couldn\u2019t make the test sentence. Try recording again."); step = "record"; return@launch }
            took = "Made in %.1f s on this phone".format((System.currentTimeMillis() - t0) / 1000.0)
            lastTest = out
            step = "preview"
            withContext(Dispatchers.IO) { Neural.play(out.first, out.second, alarm = false) }
        }
    }
    LaunchedEffect(step) { while (step == "recording") { secs = rec.seconds; level = rec.level; if (secs >= 120) break; delay(100) } }

    Sheet(close) {
        SheetTitle("Set up my voice", close)
        if (!Models.ready(ctx, Models.POCKET)) {
            Text("First, download the voice pack that copies your voice. It runs on the phone, so your recording never leaves it.", color = pal.muted, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            PackRow(Models.POCKET) { Models.download(ctx, Models.POCKET) }
            return@Sheet
        }
        when (step) {
            "record", "recording" -> {
                Text("Read this aloud in your normal voice, at your normal speed. 30 to 60 seconds is best. Find a quiet room.", color = pal.muted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Text(PASSAGE, color = pal.text, fontSize = 16.sp, lineHeight = 24.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.bg2).padding(14.dp))
                Spacer(Modifier.height(10.dp))
                if (step == "record") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mine = !mine }) {
                        Checkbox(mine, { mine = it }, colors = CheckboxDefaults.colors(checkedColor = pal.p))
                        Text("This is my own voice", color = pal.text, fontSize = 14.sp)
                    }
                    Text("Only record your own voice. Nudgely keeps the recording on this phone and uses it only to speak to you.", color = pal.muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    PrimaryBtn("Start recording", "mic", enabled = mine, modifier = Modifier.fillMaxWidth()) {
                        a.askMic { if (rec.start()) { secs = 0f; step = "recording" } else App.toast("Couldn\u2019t start the microphone") }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(pal.warn)); Spacer(Modifier.width(8.dp))
                        Text("Recording \u00b7 %d s".format(secs.toInt()), color = pal.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    }
                    LinearProgressIndicator(progress = { (level * 6f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = pal.p, trackColor = pal.bg2)
                    Text(if (secs < 20) "Keep going\u2026 at least 20 seconds" else "Good. Stop when you\u2019re done.", color = pal.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    PrimaryBtn("Stop and make a test", "stop", enabled = secs >= 20, modifier = Modifier.fillMaxWidth()) {
                        val raw = rec.stop(); val sr = rec.rate
                        full = raw to sr
                        step = "making"
                        scope.launch {
                            val (p, q) = withContext(Dispatchers.Default) { VoiceRecorder.bestPart(raw, sr, 15f) }
                            part = p to sr; quality = q
                            preview()
                        }
                    }
                }
            }
            "making" -> Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MascotImg(72.dp)
                Text("Making a test sentence in your voice\u2026", color = pal.text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("This can take a few seconds.", color = pal.muted, fontSize = 13.sp)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), color = pal.p, trackColor = pal.bg2)
            }
            "preview" -> {
                Text("Listen: does it sound like you?", color = pal.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("I used the clearest %d seconds of your recording. ".format(((part?.first?.size ?: 0) / (part?.second ?: 24000)).coerceAtLeast(1)) +
                    (if (quality != "good") "The recording was $quality, so recording again in a quiet room may sound better. " else "") + took + ".", color = pal.muted, fontSize = 13.sp)
                Field("Test sentence", test, { test = it }, "Type any sentence", singleLine = false, minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostBtn("Play this sentence", "play", modifier = Modifier.weight(1f)) { Neural.stop(); preview() }
                    GhostBtn("Send recording", modifier = Modifier.weight(1f)) {
                        val d = File(ctx.cacheDir, "voicetest"); d.mkdirs()
                        val files = mutableListOf<Pair<String, File>>()
                        full?.let { val f = File(d, "my-recording.wav"); Wav.write(f, it.first, it.second); files.add("my-recording.wav" to f) }
                        part?.let { val f = File(d, "my-voice-part.wav"); Wav.write(f, it.first, it.second); files.add("my-voice-part.wav" to f) }
                        lastTest?.let { val f = File(d, "my-voice-test.wav"); Wav.write(f, it.first, it.second); files.add("my-voice-test.wav" to f) }
                        Neural.share(ctx, files, "Send my voice recording")
                    }
                }
                Text("A copied voice is close at best. A phone microphone in a noisy or echoey room can make it sound like someone else. If it doesn\u2019t sound like you, record again in a quiet room with the phone about a hand\u2019s length away, or use a natural voice.",
                    color = pal.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                PrimaryBtn("Use this voice", "check", modifier = Modifier.fillMaxWidth()) {
                    val p = part ?: return@PrimaryBtn
                    Wav.write(Neural.myVoiceFile(ctx), p.first, p.second); Neural.forgetReference()
                    full?.let { Wav.write(Neural.myRecordingFile(ctx), it.first, it.second) }
                    VoiceCache.dir(ctx).listFiles()?.forEach { if (it.name.startsWith("sample_me")) it.delete() }
                    Store.settings.voice = "me"; Store.saveSettings(); VoiceCache.render(ctx)
                    App.toast("Nudgely will speak in your voice"); st.voiceSetup = false
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostBtn("Record again", "mic", modifier = Modifier.weight(1f)) { Neural.stop(); part = null; step = "record" }
                    GhostBtn("Natural voice instead", modifier = Modifier.weight(1f)) { Neural.stop(); st.voiceSetup = false; st.voicePick = true }
                }
            }
        }
    }
}

private const val PASSAGE = "Good morning! Today I have a few things to do. I need to buy a milk packet, some tomatoes and a loaf of bread. " +
    "At five in the evening I have to call the bank about the payment. After dinner, I\u2019ll help with homework and water the plants. " +
    "On Sunday we\u2019re cleaning the fridge, and on Monday I have the dentist at half past eleven. " +
    "Don\u2019t forget: the electricity bill is due this week. Thank you, and have a lovely day."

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
