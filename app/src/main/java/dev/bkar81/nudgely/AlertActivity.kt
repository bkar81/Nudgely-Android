package dev.bkar81.nudgely

// Nudgely · the alert screen: done, snooze or tomorrow, by tap or by voice · © BYK. All Rights Reserved.
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.bkar81.nudgely.alerts.Alerts
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.MIN
import dev.bkar81.nudgely.logic.Parser
import dev.bkar81.nudgely.logic.Reply
import dev.bkar81.nudgely.ui.CardBox
import dev.bkar81.nudgely.ui.GhostBtn
import dev.bkar81.nudgely.ui.Ico
import dev.bkar81.nudgely.ui.MascotImg
import dev.bkar81.nudgely.ui.NudgelyTheme
import dev.bkar81.nudgely.ui.PrimaryBtn
import dev.bkar81.nudgely.ui.pal
import dev.bkar81.nudgely.voice.Listener
import dev.bkar81.nudgely.voice.Voice

class AlertActivity : ComponentActivity() {
    private var note by mutableStateOf<Note?>(null)
    private var hint by mutableStateOf("")
    private var listener: Listener? = null
    private var demo = false
    private var follow by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this); Voice.init(this)
        show(intent)
        setContent { NudgelyTheme { Screen() } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); show(intent) }

    private fun show(i: Intent?) {
        if (BuildConfig.DEBUG && i?.getStringExtra("demo") != null) {
            demo = true; follow = i.getStringExtra("demo") == "follow"; note = Logic.openToday().firstOrNull() ?: Store.notes.firstOrNull(); return
        }
        val n = i?.getStringExtra("id")?.let { Store.byId(it) }
        if (n == null || n.done) { next(); return }
        listener?.cancel(); listener = null; hint = ""
        note = n; Alerts.queue.remove(n.id); follow = n.id in Alerts.follow && Store.canEdit(n)
        val say = if (follow) dev.bkar81.nudgely.voice.VoiceCache.followText(n) else dev.bkar81.nudgely.voice.VoiceCache.ringText(n)
        Voice.speak(say, after = { listen() }, voice = dev.bkar81.nudgely.voice.VoiceCache.voiceFor(this, n))
    }

    private fun listen() {
        val n = note ?: return
        if (demo || !Store.canEdit(n) || !Store.settings.listenReply || !Voice.available(this) || isFinishing) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        hint = if (follow) "Say \u201cyes\u201d or \u201cnot yet\u201d\u2026" else "Say \u201cdone\u201d, \u201csnooze 10 minutes\u201d or \u201ctomorrow\u201d\u2026"
        val l = Listener(this, onText = { hint = "\u201c$it\u201d" }, onEnd = { t ->
            when (val r = Parser.parseReply(t)) {
                null -> hint = if (t.isNotEmpty()) "Sorry, tap a button instead." else ""
                is Reply.Done -> act("done"); is Reply.Tomorrow -> act("tomorrow"); is Reply.Delete -> act("delete")
                is Reply.Stop -> act("stop")
                is Reply.Snooze -> if (follow && r.minutes == null) act("notyet") else act("snooze", r.minutes)
            }
        }, onError = { hint = "" })
        listener = l; l.start(7_000)
    }

    private fun act(a: String, minutes: Int? = null) {
        val n = note ?: return finish()
        listener?.cancel(); listener = null; Voice.stop()
        if (demo) { finish(); return }
        when (a) {
            "later" -> Alerts.cancel(this, n.id)
            "edit" -> { Alerts.cancel(this, n.id); startActivity(Intent(this, MainActivity::class.java).putExtra("edit", n.id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)); finish(); return }
            else -> Alerts.apply(this, a, n.id, minutes)?.let { App.toast(it) }
        }
        next()
    }

    private fun next() {
        while (Alerts.queue.isNotEmpty()) {
            val id = Alerts.queue.removeFirst(); val n = Store.byId(id)
            if (n != null && !n.done) { show(Intent().putExtra("id", id)); return }
        }
        finish()
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        val n = note ?: return
        val l = Store.listOf(n); val due = n.due ?: System.currentTimeMillis(); val late = due < System.currentTimeMillis() - MIN; val ro = !Store.canEdit(n)
        Box(Modifier.fillMaxSize().background(pal.bg).safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
                CardBox(pad = 22.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        MascotImg(96.dp)
                        Text(if (follow) "Just checking:" else if (l.def) "You asked me to remember:" else "From the list ${l.name}:", color = pal.muted, fontSize = 15.sp, textAlign = TextAlign.Center)
                        Row(Modifier.padding(vertical = 12.dp).clip(RoundedCornerShape(18.dp)).background(pal.pSoft).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ico(Logic.iconFor(n.title), 26.dp, pal.pText); Spacer(Modifier.width(10.dp))
                            Text(if (follow) dev.bkar81.nudgely.logic.Commands.followUp(n.title) else n.title, color = pal.text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Text((if (late) "Due " + Logic.relTxt(due) + " · " else "Now · ") + Logic.fmtTime(due) + (if (ro && n.by.isNotEmpty()) " · added by ${n.by}" else ""), color = if (late) pal.warn else pal.muted, fontSize = 14.sp)
                        if (n.notes.isNotEmpty()) Text(n.notes, color = pal.text, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(16.dp))
                        if (ro) PrimaryBtn("Got it", "checkc", modifier = Modifier.fillMaxWidth()) { act("later") }
                        else if (follow) {
                            PrimaryBtn("Yes, done", "checkc", modifier = Modifier.fillMaxWidth()) { act("done") }
                            Spacer(Modifier.height(8.dp))
                            GhostBtn("Not yet", "snooze", modifier = Modifier.fillMaxWidth()) { act("notyet") }
                            Spacer(Modifier.height(8.dp))
                            GhostBtn("Move to tomorrow", "calm", modifier = Modifier.fillMaxWidth()) { act("tomorrow") }
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                listOf("Stop asking" to "stop", "Edit" to "edit").forEach { (t, k) ->
                                    Text(t, Modifier.clip(RoundedCornerShape(10.dp)).clickable { act(k) }.padding(horizontal = 12.dp, vertical = 8.dp), color = pal.pText, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            PrimaryBtn("Done", "checkc", modifier = Modifier.fillMaxWidth()) { act("done") }
                            Spacer(Modifier.height(8.dp))
                            GhostBtn("Snooze 10 min", "snooze", modifier = Modifier.fillMaxWidth()) { act("snooze", 10) }
                            Spacer(Modifier.height(8.dp))
                            GhostBtn("Move to tomorrow", "calm", modifier = Modifier.fillMaxWidth()) { act("tomorrow") }
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                listOf("+30 min" to "s30", "Edit" to "edit", "Later" to "later").forEach { (t, k) ->
                                    Text(t, Modifier.clip(RoundedCornerShape(10.dp)).clickable { if (k == "s30") act("snooze", 30) else act(k) }.padding(horizontal = 12.dp, vertical = 8.dp),
                                        color = pal.pText, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (hint.isNotEmpty()) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ico("mic", 16.dp, pal.pText, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(hint, color = pal.muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    override fun onStop() { super.onStop(); listener?.cancel(); listener = null }
}
