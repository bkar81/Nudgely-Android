package dev.bkar81.nudgely.ui

// Nudgely · screens · © BYK. All Rights Reserved.
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.SyncCtl
import dev.bkar81.nudgely.alerts.Alarms
import dev.bkar81.nudgely.alerts.Alerts
import dev.bkar81.nudgely.data.Cat
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.google.Google
import dev.bkar81.nudgely.logic.DAYMS
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.PRIO
import dev.bkar81.nudgely.logic.Parser
import java.util.Calendar

interface Actions {
    fun mic()
    fun readDay()
    fun connect()
    fun chip()
    fun askNotifications()
    fun askExact()
    fun submitTyped()
    fun submitList()
    fun turnOnPlacesFromToday()
}

@Composable
fun TopBar(st: UiState, a: Actions) {
    Store.rev.intValue
    val (state, text0) = SyncCtl.state.value
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val narrow = maxWidth < 380.dp
    val text = if (maxWidth < 420.dp && text0 == "Connect Google") "Connect" else text0
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MascotImg(44.dp); Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("Nudgely", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = pal.text, maxLines = 1)
            if (!narrow) Text("Voice Reminder & Secretary", color = pal.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        val pend = Store.pendingCount()
        Row(Modifier.heightIn(min = 38.dp).clip(RoundedCornerShape(99.dp)).background(pal.card).border(1.dp, pal.line, RoundedCornerShape(99.dp))
            .clickable(onClickLabel = "Sync with Google") { a.chip() }.padding(horizontal = 11.dp).semantics { contentDescription = text },
            verticalAlignment = Alignment.CenterVertically) {
            val dot = when (state) { "on" -> pal.ok; "err" -> pal.warn; "busy" -> pal.p; else -> Color(0xFFC9B8AE) }
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp))
            Ico("sync", 15.dp, pal.muted)
            if (pend > 0 && Google.wasConnected()) Text(if (pend > 99) "99+" else "$pend", Modifier.padding(start = 4.dp).clip(RoundedCornerShape(99.dp)).background(pal.p).padding(horizontal = 6.dp),
                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(5.dp))
            Text(text, color = pal.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.widthIn(max = 120.dp), overflow = TextOverflow.Ellipsis)
        }
    }
    }
}

val TABS = listOf(Triple("home", "home", "Today"), Triple("upcoming", "cal", "Upcoming"), Triple("lists", "tag", "Categories"), Triple("done", "checkc", "Done"), Triple("settings", "gear", "Settings"))

@Composable
fun BottomNav(st: UiState) {
    Store.rev.intValue
    val up = upcomingCount()
    Row(Modifier.fillMaxWidth().background(pal.card).padding(top = 6.dp, bottom = 6.dp)) {
        TABS.forEach { (k, ic, t) ->
            val on = st.view == k || (k == "lists" && st.view == "list")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { st.go(k) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    Box(Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) pal.pSoft else Color.Transparent).padding(horizontal = 14.dp, vertical = 3.dp)) { Ico(ic, 22.dp, if (on) pal.pText else pal.muted) }
                    if (k == "upcoming" && up > 0) Text("$up", Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(99.dp)).background(pal.p).padding(horizontal = 5.dp), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Text(t, color = if (on) pal.pText else pal.muted, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun SideNav(st: UiState) {
    Store.rev.intValue
    Column(Modifier.width(220.dp).padding(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MascotImg(72.dp); Text("Nudgely", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = pal.text)
            Text("Voice Reminder & Personal Secretary", color = pal.muted, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        TABS.forEach { (k, ic, t) ->
            val on = st.view == k || (k == "lists" && st.view == "list")
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (on) pal.pSoft else Color.Transparent).clickable { st.go(k) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Ico(ic, 22.dp, if (on) pal.pText else pal.muted); Spacer(Modifier.width(10.dp))
                Text(t, color = if (on) pal.pText else pal.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (k == "upcoming" && upcomingCount() > 0) Badge("${upcomingCount()}")
            }
        }
    }
}

fun upcomingCount(): Int { val end = Parser.sod(System.currentTimeMillis()) + DAYMS; return Store.notes.count { !it.done && it.due != null && it.due!! >= end } }

private fun catOk(st: UiState, n: Note) = st.homeCat == "all" || n.list == st.homeCat
private fun matches(st: UiState, n: Note) = catOk(st, n) && (st.query.isEmpty() || (n.title + " " + n.notes).contains(st.query, true))

@Composable
fun ViewHead(title: String, icon: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(icon, 26.dp, pal.pText); Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        action?.invoke()
    }
}

@Composable
fun CatBar(st: UiState) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("All", null, null, st.homeCat == "all", 0) { st.homeCat = "all" }
        Store.lists.forEach { l -> Chip(l.name, l.icon, hex(l.color), st.homeCat == l.id, Store.notes.count { it.list == l.id && !it.done }) { st.homeCat = l.id } }
    }
}

@Composable
private fun Chip(t: String, ic: String?, c: Color?, on: Boolean, cnt: Int, onClick: () -> Unit) {
    val cc = c ?: pal.p
    Row(Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(99.dp)).background(if (on) cc.copy(alpha = .16f) else pal.card)
        .border(1.5.dp, if (on) cc else pal.line, RoundedCornerShape(99.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ic != null) { Ico(ic, 16.dp, cc); Spacer(Modifier.width(5.dp)) }
        Text(t, color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
        if (cnt > 0) Text("$cnt", Modifier.padding(start = 5.dp).clip(RoundedCornerShape(99.dp)).background(pal.bg2).padding(horizontal = 6.dp), color = pal.muted, fontSize = 11.sp)
    }
}

// ---------------- Today ----------------
@Composable
fun TodayScreen(st: UiState, a: Actions) {
    Store.rev.intValue
    val ctx = App.ctx; val now = System.currentTimeMillis(); val end = Parser.sod(now) + DAYMS
    val today = Store.notes.filter { !it.done && it.due != null && it.due!! < end && catOk(st, it) }.sortedBy { it.due }
    Column {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val g = if (h < 5) "Hello" else if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else "Good evening"
        val name = Store.myName(); val open = Logic.openToday().size
        Text(g + (if (name.isNotEmpty()) ", $name" else "") + "!", fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, modifier = Modifier.padding(top = 4.dp))
        Text(if (open > 0) "You have $open thing${if (open > 1) "s" else ""} to remember today." else "How can I help you today?", color = pal.muted, fontSize = 15.sp)

        if (!Alerts.canNotify(ctx) || !Alarms.canExact(ctx)) {
            Spacer(Modifier.height(12.dp))
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico("bell", 26.dp, pal.pText); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Let Nudgely ring on time", fontWeight = FontWeight.Bold, color = pal.text)
                        Text("So reminders sound and nag you even when the app is closed.", color = pal.muted, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!Alerts.canNotify(ctx)) PrimaryBtn("Allow alerts", small = true) { a.askNotifications() }
                    if (!Alarms.canExact(ctx)) GhostBtn("Allow exact time") { a.askExact() }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("kbd", "Type a reminder", 48.dp) { st.typing = !st.typing }
            Spacer(Modifier.width(18.dp)); BigMic { a.mic() }; Spacer(Modifier.width(18.dp))
            RoundBtn("speaker", "Read my day", 48.dp) { a.readDay() }
        }
        Text("Tap and speak to Nudgely", color = pal.muted, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TargetChip()
        if (st.typing) {
            SayBox(st.typed, { st.typed = it }, "Buy a milk packet at 6 pm", onSend = { a.submitTyped() })
            Preview(st.typed, null)
        }
        CatBar(st)
        Spacer(Modifier.height(4.dp))
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ico("note", 22.dp, pal.pText); Spacer(Modifier.width(8.dp))
                Text("Today's Notes", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = pal.text); Spacer(Modifier.width(8.dp))
                Badge(if (compact()) "${today.size}" else "${today.size} item${if (today.size == 1) "" else "s"}"); Spacer(Modifier.weight(1f))
                Row(Modifier.clip(RoundedCornerShape(99.dp)).background(pal.pSoft).clickable(onClickLabel = "Add note") { newNote(st, null) }.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ico("plus", 16.dp, pal.pText)
                    if (!compact()) { Spacer(Modifier.width(3.dp)); Text("Add", color = pal.pText, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
                }
            }
            Spacer(Modifier.height(6.dp))
            if (today.isEmpty()) Nothing("All clear for today", "Tap the mic and say what you need to remember.")
            today.forEachIndexed { i, n -> if (i > 0) HorizontalDivider(color = pal.line); TodayRow(st, n) }
        }
        PlacesCard(st) { a.turnOnPlacesFromToday() }
        if (Store.settings.showEvents) { Spacer(Modifier.height(14.dp)); AgendaCard(st, a) }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun TargetChip() {
    Store.rev.intValue
    var open by remember { mutableStateOf(false) }
    val cap = Logic.captureList; val l = if (cap == "auto") null else Store.listById(cap)
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.clip(RoundedCornerShape(99.dp)).background(pal.card).border(1.dp, pal.line, RoundedCornerShape(99.dp)).clickable { open = true }.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Ico(l?.icon ?: "tag", 16.dp, l?.let { hex(it.color) } ?: pal.pText); Spacer(Modifier.width(6.dp))
            Text("Saving to ", color = pal.muted, fontSize = 13.sp)
            Text(l?.name ?: "Auto (guess the category)", color = pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
            Spacer(Modifier.width(4.dp)); Ico("chev", 14.dp, pal.muted, Modifier.graphicsLayer { rotationZ = 90f })
        }
        DropdownMenu(open, { open = false }, containerColor = pal.card) {
            DropdownMenuItem(text = { Text("Auto (guess)" + if (cap == "auto") "  \u2713" else "", color = pal.text) }, leadingIcon = { Ico("tag", 18.dp, pal.pText) }, onClick = { open = false; Logic.captureList = "auto" })
            Store.lists.filter { Store.writable(it) }.forEach { x ->
                DropdownMenuItem(text = { Text(x.name + (if (Store.sharedList(x)) " · shared" else "") + if (x.id == cap) "  \u2713" else "", color = pal.text) },
                    leadingIcon = { Ico(x.icon, 18.dp, hex(x.color)) }, onClick = { open = false; Logic.captureList = x.id })
            }
        }
    }
}

@Composable
fun SayBox(value: String, onChange: (String) -> Unit, hint: String, onMic: (() -> Unit)? = null, onSend: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value, onChange, Modifier.weight(1f), singleLine = true, placeholder = { Text(hint, color = pal.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            shape = RoundedCornerShape(18.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onSend() }),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = pal.p, unfocusedBorderColor = pal.line, focusedContainerColor = pal.card, unfocusedContainerColor = pal.card,
                focusedTextColor = pal.text, unfocusedTextColor = pal.text, cursorColor = pal.p))
        if (onMic != null) { Spacer(Modifier.width(6.dp)); Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(pal.pSoft).clickable(onClickLabel = "Speak", onClick = onMic), contentAlignment = Alignment.Center) { Ico("mic", 22.dp, pal.pText) } }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(if (value.isBlank()) pal.bg2 else pal.p).clickable(enabled = value.isNotBlank(), onClickLabel = "Save", onClick = onSend),
            contentAlignment = Alignment.Center) { Ico("send", 22.dp, if (value.isBlank()) pal.muted else Color.White) }
    }
}

@Composable
fun Preview(t0: String, listId: String?) {
    val t = t0.trim(); if (t.isEmpty()) return
    Store.rev.intValue
    Flow {
        dev.bkar81.nudgely.logic.Assistant.describe(t)?.let { d -> Pill(d, if (d.startsWith("Question")) "speaker" else if (d.startsWith("Place")) "pin" else if (d.startsWith("Change")) "edit" else "sun"); return@Flow }
        val r = Logic.understand(t, listId)
        Pill(r.title, Logic.iconFor(r.title)); Pill(Logic.fmtWhen(r.due), "clock")
        if (!(r.list.def && !r.voiceList)) Pill(r.list.name, if (Store.sharedList(r.list)) "people" else if (r.list.def) "lock" else "list")
        if (r.prio > 0) Pill(PRIO[r.prio] + " priority", "flag", "warn")
        if (r.repeat != null) Pill(if (r.due != null) Logic.repSpoken(Note(id = "p", title = r.title, due = r.due, repeat = r.repeat)) else Logic.repTxt(r.repeat), "repeat", "grey")
        if (r.due != null && !r.hadTime && !r.hadDate && r.repeat == null) Pill("in ${Store.settings.defaultMinutes} min (default)", "clock", "grey")
    }
}

fun newNote(st: UiState, listId: String?) {
    val s = Store.settings
    var tl = Store.listById(listId) ?: Store.listById(Logic.captureList) ?: Store.lists.first()
    if (!Store.writable(tl)) tl = Store.lists.first()
    val now = System.currentTimeMillis()
    st.edit = Note(id = Logic.uid(), title = "", due = if (tl.def) now + s.defaultMinutes * 60_000L else null, nag = tl.def && s.nag, list = tl.id,
        order = Logic.maxOrder(tl.id) + 1000, by = Store.myName()) to true
}

@Composable
fun SnoozeMenu(n: Note, open: Boolean, onClose: () -> Unit, onPick: () -> Unit) {
    val now = System.currentTimeMillis()
    val tonight = Parser.setHM(Parser.sod(now), 20, 0)
    DropdownMenu(open, onClose, containerColor = pal.card) {
        listOf("10 minutes" to 10, "30 minutes" to 30, "1 hour" to 60, "3 hours" to 180).forEach { (t, m) ->
            DropdownMenuItem(text = { Text(t, color = pal.text) }, leadingIcon = { Ico("snooze", 18.dp, pal.pText) }, onClick = { onClose(); Logic.snooze(n, m)?.let { App.toast(it) } })
        }
        if (tonight > now) DropdownMenuItem(text = { Text("Tonight, " + Logic.fmtTime(tonight), color = pal.text) }, leadingIcon = { Ico("snooze", 18.dp, pal.pText) },
            onClick = { onClose(); Logic.snooze(n, 0, tonight)?.let { App.toast(it) } })
        DropdownMenuItem(text = { Text("Tomorrow morning", color = pal.text) }, leadingIcon = { Ico("calm", 18.dp, pal.pText) }, onClick = { onClose(); Logic.snooze(n, 0, Logic.tomorrowMorning())?.let { App.toast(it) } })
        HorizontalDivider(color = pal.line)
        DropdownMenuItem(text = { Text("Pick a time\u2026", color = pal.text) }, leadingIcon = { Ico("edit", 18.dp, pal.pText) }, onClick = { onClose(); onPick() })
    }
}

fun doneTap(n: Note) {
    if (!Store.canEdit(n)) return
    if (n.done) { Logic.undone(n); App.toast("Moved back to your list") }
    else Logic.markDone(n)?.let { (m, u) -> App.toast(m, u) }
}

@Composable
fun DoneBtn(n: Note) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(if (n.done) pal.ok else pal.okSoft).border(1.5.dp, pal.ok.copy(alpha = .35f), CircleShape)
        .clickable(onClickLabel = if (n.done) "Mark not done" else "Mark done") { doneTap(n) }, contentAlignment = Alignment.Center) {
        Ico("check", 20.dp, if (n.done) Color.White else pal.ok)
    }
}

@Composable
fun ReadOnlyTag() = Row(verticalAlignment = Alignment.CenterVertically) { Ico("eye", 15.dp, pal.muted); Spacer(Modifier.width(3.dp)); Text("Read only", color = pal.muted, fontSize = 12.sp) }

@Composable
fun TodayRow(st: UiState, n: Note) {
    val now = System.currentTimeMillis(); val due = n.due ?: now; val over = due < now
    var snz by remember { mutableStateOf(false) }
    val cp = compact()
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Logic.fmtTime(due), Modifier.widthIn(min = if (cp) 0.dp else 72.dp).clip(RoundedCornerShape(12.dp)).background(if (over) pal.warnSoft else pal.pSoft).padding(horizontal = 8.dp, vertical = 6.dp),
            color = if (over) pal.warn else pal.pText, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
        Spacer(Modifier.width(if (cp) 8.dp else 10.dp))
        Column(Modifier.weight(1f).clickable { openNote(st, n) }) {
            Row(verticalAlignment = Alignment.CenterVertically) { PrioDot(n); Text(n.title, color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            MetaFlow {
                Text((if (over) "Due " + Logic.relTxt(due) else Logic.relTxt(due)) + (if (n.repeat != null) " · " + Logic.repTxt(n.repeat) else ""), color = if (over) pal.warn else pal.muted, fontSize = 12.sp)
                ListTag(Store.listOf(n))
            }
        }
        if (Store.canEdit(n)) {
            Spacer(Modifier.width(if (cp) 4.dp else 6.dp)); DoneBtn(n); Spacer(Modifier.width(if (cp) 4.dp else 6.dp))
            Box {
                Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(99.dp)).border(1.5.dp, pal.p.copy(alpha = .45f), RoundedCornerShape(99.dp)).background(pal.card)
                    .clickable(onClickLabel = "Snooze") { snz = true }.padding(horizontal = if (cp) 8.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) { Ico("snooze", 18.dp, pal.pText) }
                SnoozeMenu(n, snz, { snz = false }) { openNote(st, n) }
            }
        } else ReadOnlyTag()
    }
}

fun openNote(st: UiState, n: Note) { st.edit = n to false }

@Composable
fun AgendaCard(st: UiState, a: Actions) {
    val evs = if (st.demo) st.demoEvents else st.events
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico("cal", 22.dp, pal.pText); Spacer(Modifier.width(8.dp))
            Text("Today's Calendar", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = pal.text, modifier = Modifier.weight(1f))
            if (!evs.isNullOrEmpty()) Badge("${evs.size} event${if (evs.size == 1) "" else "s"}")
        }
        Spacer(Modifier.height(8.dp))
        if (!st.demo && !Google.wasConnected()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.pSoft).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico("cal", 24.dp, pal.pText); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("See your day here", fontWeight = FontWeight.Bold, color = pal.text)
                    Text("Connect Google to show today\u2019s events and sync with your PC.", color = pal.muted, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp)); PrimaryBtn("Connect", small = true) { a.connect() }
            }
            return@CardBox
        }
        if (evs == null) { Text("Loading\u2026", color = pal.muted); return@CardBox }
        if (evs.isEmpty()) { Text("No events on your calendar today" + (if (st.eventsStale) " (offline copy)" else "") + ".", color = pal.muted); return@CardBox }
        val now = System.currentTimeMillis()
        evs.forEach { e ->
            val isNow = !e.allDay && e.start <= now && e.end > now; val past = !e.allDay && e.end in 1..now
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (isNow) pal.p else if (past) pal.line else hex(e.color)))
                Spacer(Modifier.width(10.dp))
                Text(if (e.allDay) "All day" else Logic.fmtTime(e.start) + (if (e.end > 0) " \u2013 " + Logic.fmtTime(e.end) else ""), color = if (past) pal.muted else pal.text,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.widthIn(min = 120.dp))
                Spacer(Modifier.width(10.dp))
                Text(e.title + if (e.where.isNotEmpty()) " · " + e.where else "", color = if (past) pal.muted else pal.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        evs.firstOrNull { !it.allDay && it.start > now }?.let { nx ->
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.pSoft).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("NEXT EVENT", color = pal.pText, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                    Text(nx.title, color = pal.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Today at " + Logic.fmtTime(nx.start) + " · " + Logic.relTxt(nx.start), color = pal.muted, fontSize = 13.sp)
                }
            }
        }
    }
}

// ---------------- Upcoming / Done ----------------
@Composable
fun SearchBox(st: UiState) {
    OutlinedTextField(st.query, { st.query = it }, Modifier.fillMaxWidth().padding(vertical = 6.dp), singleLine = true, leadingIcon = { Ico("search", 20.dp, pal.muted) },
        placeholder = { Text("Search notes", color = pal.muted) }, shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = pal.p, unfocusedBorderColor = pal.line, focusedContainerColor = pal.card, unfocusedContainerColor = pal.card, focusedTextColor = pal.text, unfocusedTextColor = pal.text))
}

@Composable
fun UpcomingScreen(st: UiState) {
    Store.rev.intValue
    val end = Parser.sod(System.currentTimeMillis()) + DAYMS
    val items = Store.notes.filter { !it.done && it.due != null && it.due!! >= end && matches(st, it) }.sortedBy { it.due }
    Column {
        ViewHead("Upcoming", "cal") { PrimaryBtn("Add", "plus", small = true) { newNote(st, null) } }
        CatBar(st); SearchBox(st)
        if (items.isEmpty()) Nothing(if (st.query.isNotEmpty()) "Nothing matches" else "Nothing coming up", if (st.query.isNotEmpty()) "Try another word." else "Try \u201ccall the bank tomorrow at 11\u201d.")
        Groups(st, items, { it.due!! }, false)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun DoneScreen(st: UiState) {
    Store.rev.intValue
    val items = Store.notes.filter { it.done && matches(st, it) }.sortedByDescending { it.doneAt ?: 0 }
    Column {
        ViewHead("Done", "checkc") {
            GhostBtn("Clear all") {
                val c = Store.notes.count { it.done && Store.canEdit(it) }
                if (c == 0) App.toast("No done notes") else st.confirm = Confirm("Clear done notes?", "Delete $c done notes on all your devices?", "Delete", true) { App.toast("Cleared ${Logic.clearDone()}") }
            }
        }
        SearchBox(st)
        if (items.isEmpty()) Nothing(if (st.query.isNotEmpty()) "Nothing matches" else "Nothing done yet", if (st.query.isNotEmpty()) "Try another word." else "Notes you tick off land here.")
        Groups(st, items, { it.doneAt ?: it.updated }, true)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Groups(st: UiState, items: List<Note>, key: (Note) -> Long, isDone: Boolean) {
    val groups = items.groupBy { Parser.sod(key(it)) }
    groups.forEach { (day, list) ->
        val lbl = Logic.dayLabel(day)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico("cal", 18.dp, pal.pText); Spacer(Modifier.width(6.dp))
            Text(lbl, fontWeight = FontWeight.Bold, color = pal.text, fontSize = 16.sp)
            val full = Logic.shortDate(day)
            if (!lbl.startsWith(full.take(3)) || lbl in listOf("Today", "Tomorrow", "Yesterday")) Text(" · $full", color = pal.muted, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f, false))
            Spacer(Modifier.weight(1f)); Badge("${list.size} item${if (list.size == 1) "" else "s"}")
        }
        CardBox(pad = 6.dp) { list.forEachIndexed { i, n -> if (i > 0) HorizontalDivider(color = pal.line, modifier = Modifier.padding(horizontal = 8.dp)); ItemRow(st, n, isDone) } }
    }
}

@Composable
private fun ItemRow(st: UiState, n: Note, isDone: Boolean) {
    var snz by remember { mutableStateOf(false) }
    val l = Store.listOf(n)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(pal.pSoft), contentAlignment = Alignment.Center) { Ico(Logic.iconFor(n.title), 21.dp, pal.pText) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).clickable { openNote(st, n) }) {
            Row(verticalAlignment = Alignment.CenterVertically) { PrioDot(n)
                Text(n.title, color = if (isDone) pal.muted else pal.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (isDone) androidx.compose.ui.text.style.TextDecoration.LineThrough else null) }
            MetaFlow {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico("clock", 13.dp, pal.muted); Spacer(Modifier.width(3.dp))
                    Text((n.due?.let { Logic.fmtTime(it) } ?: "No reminder") + (if (n.repeat != null) " · " + Logic.repTxt(n.repeat) else "") + (if (n.notes.isNotEmpty()) " · note" else "") +
                        (if (isDone && n.doneBy.isNotEmpty() && Store.sharedList(l)) " · ticked by ${n.doneBy}" else ""), color = pal.muted, fontSize = 12.sp)
                }
                ListTag(l)
            }
        }
        if (Store.canEdit(n)) {
            Spacer(Modifier.width(4.dp)); DoneBtn(n); Spacer(Modifier.width(4.dp))
            if (isDone) RoundBtn("trash", "Delete", 40.dp, pal.warn) { Logic.remove(n)?.let { App.toast("Deleted", it) } }
            else Box { RoundBtn("snooze", "Snooze", 40.dp, pal.pText) { snz = true }; SnoozeMenu(n, snz, { snz = false }) { openNote(st, n) } }
        } else ReadOnlyTag()
    }
}

// ---------------- Categories ----------------
@Composable
fun CategoriesScreen(st: UiState) {
    Store.rev.intValue
    Column {
        ViewHead("Categories", "tag") { PrimaryBtn("New", "plus", small = true) { st.catNew = true } }
        Text("Reminders have a time and nudge you. Notes and checklists don\u2019t, unless you add a time. Any category can stay private, or be shared to edit or read only.",
            color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
        Store.lists.forEach { l ->
            val open = Store.notes.count { it.list == l.id && !it.done }; val done = Store.notes.count { it.list == l.id && it.done }; val c = hex(l.color)
            CardBox(Modifier.padding(vertical = 5.dp).clickable { st.openList(l.id) }, pad = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = .18f)), contentAlignment = Alignment.Center) { Ico(l.icon, 22.dp, c) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.name, fontWeight = FontWeight.Bold, color = pal.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (Store.sharedList(l)) { Ico("people", 13.dp, pal.muted); Spacer(Modifier.width(3.dp)) } else if (l.role == "owner") { Ico("lock", 13.dp, pal.muted); Spacer(Modifier.width(3.dp)) }
                            Text(Logic.roleTxt(l), color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 48.dp)) {
                        Text("$open", fontWeight = FontWeight.Bold, color = pal.text, fontSize = 18.sp)
                        Text(if (done > 0) "$done ticked" else "open", color = pal.muted, fontSize = 11.sp, maxLines = 1)
                    }
                    Ico("chev", 18.dp, pal.muted)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { st.joinOpen = true }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico("people", 18.dp, pal.pText); Spacer(Modifier.width(6.dp)); Text("Got a code for a shared category? Join it", color = pal.pText, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun CategoryScreen(st: UiState, a: Actions) {
    Store.rev.intValue
    val l = Store.listById(st.curList) ?: run { st.view = "lists"; return }
    val ed = Store.writable(l)
    val items = Store.notes.filter { it.list == l.id }
    val open = sortedItems(l, items.filter { !it.done }); val done = items.filter { it.done }.sortedByDescending { it.doneAt ?: 0 }
    var menu by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("back", "Back to categories") { st.go("lists") }; Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(l.name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Logic.roleTxt(l), color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (l.role == "owner" && !l.def) {
                if (App.ctx.resources.configuration.screenWidthDp < 400 || App.ctx.resources.configuration.fontScale > 1.15f) RoundBtn("people", "Share", 42.dp, pal.pText) { openShare(st, l) }
                else PrimaryBtn("Share", "people", small = true) { openShare(st, l) }
                Spacer(Modifier.width(6.dp))
            }
            Box { RoundBtn("more", "More") { menu = true }; ListMenu(st, l, menu) { menu = false } }
        }
        if (ed) SayBox(st.listInput, { st.listInput = it }, "Add to ${l.name}", onMic = { a.mic() }, onSend = { a.submitList() })
        else Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(16.dp)).background(pal.bg2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico("eye", 20.dp, pal.muted); Spacer(Modifier.width(8.dp)); Text("Shared with you as read only. You see every change and get its alerts.", color = pal.muted, fontSize = 13.sp)
        }
        if (ed && st.listInput.isNotBlank()) Preview(st.listInput, l.id)
        Spacer(Modifier.height(10.dp))
        Seg(listOf(Triple("time", "clock", "Time"), Triple("prio", "flag", "Priority"), Triple("manual", "grip", "My order")), l.sort) { l.sort = it; Store.saveLists() }
        Spacer(Modifier.height(10.dp))
        if (open.isEmpty()) Nothing("Nothing here yet", if (ed) "Type or say what to add." else "Items added by the owner show up here.")
        else CardBox(pad = 4.dp) { DragList(st, l, open, ed && l.sort == "manual") }
        if (done.isNotEmpty()) {
            var show by remember(l.id) { mutableStateOf(l.showDone) }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp)).clickable { show = !show; l.showDone = show }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico("chev", 16.dp, pal.muted, Modifier.graphicsLayer { rotationZ = if (show) 90f else 0f }); Spacer(Modifier.width(6.dp))
                Text("Ticked (${done.size})", color = pal.muted, fontWeight = FontWeight.Bold)
            }
            if (show) CardBox(pad = 4.dp) { done.forEachIndexed { i, n -> if (i > 0) HorizontalDivider(color = pal.line); LRow(st, n, l, false, null) } }
        }
        Spacer(Modifier.height(20.dp))
    }
}

fun sortedItems(l: Cat, arr: List<Note>): List<Note> = when (l.sort) {
    "manual" -> arr.sortedBy { it.order }
    "prio" -> arr.sortedWith(compareBy<Note>({ -it.prio }, { it.due ?: Long.MAX_VALUE }, { it.order }))
    else -> arr.sortedWith(compareBy<Note>({ it.due ?: Long.MAX_VALUE }, { it.order }))
}

/** Rows that can be dragged by their grip in "My order". The new order syncs to everyone who shares the category. */
@Composable
private fun DragList(st: UiState, l: Cat, items: List<Note>, manual: Boolean) {
    var order by remember(items.map { it.id }) { mutableStateOf(items.map { it.id }) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    val heights = remember { HashMap<String, Int>() }
    Column {
        order.forEachIndexed { i, id ->
            val n = Store.byId(id) ?: return@forEachIndexed
            if (i > 0) HorizontalDivider(color = pal.line)
            val dragging = dragId == id
            Box(Modifier.zIndex(if (dragging) 1f else 0f).graphicsLayer { translationY = if (dragging) dy else 0f; shadowElevation = if (dragging) 12f else 0f }
                .background(if (dragging) pal.pSoft else Color.Transparent).onSizeChanged { heights[id] = it.height }) {
                LRow(st, n, l, manual, if (!manual) null else Modifier.pointerInput(id) {
                    detectDragGestures(onDragStart = { dragId = id; dy = 0f }, onDragEnd = {
                        dragId = null; dy = 0f
                        var changed = false
                        order.forEachIndexed { k, x -> Store.byId(x)?.let { m -> val o = (k + 1) * 1000L; if (m.order != o) { m.order = o; m.updated = System.currentTimeMillis(); m.dirty = true; m.editBy = Store.myName(); changed = true } } }
                        if (changed) App.changed()
                    }, onDragCancel = { dragId = null; dy = 0f }) { ch, d ->
                        ch.consume(); dy += d.y
                        val cur = order.indexOf(id)
                        if (dy > 0 && cur < order.size - 1) { val h = heights[order[cur + 1]] ?: 120; if (dy > h / 2f) { order = order.toMutableList().apply { add(cur + 1, removeAt(cur)) }; dy -= h } }
                        else if (dy < 0 && cur > 0) { val h = heights[order[cur - 1]] ?: 120; if (-dy > h / 2f) { order = order.toMutableList().apply { add(cur - 1, removeAt(cur)) }; dy += h } }
                    }
                })
            }
        }
    }
}

@Composable
private fun LRow(st: UiState, n: Note, l: Cat, manual: Boolean, grip: Modifier?) {
    val ed = Store.writable(l)
    val meta = mutableListOf<String>()
    n.due?.let { meta.add(if (it < System.currentTimeMillis() && !n.done) "Due " + Logic.relTxt(it) else Logic.fmtWhen(it)) }
    if (n.repeat != null) meta.add(Logic.repTxt(n.repeat))
    if (Store.sharedList(l) && n.by.isNotEmpty()) meta.add("added by ${n.by}")
    if (n.done && Store.sharedList(l) && n.doneBy.isNotEmpty()) meta.add("ticked by ${n.doneBy}")
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (manual && ed && !n.done && grip != null) { Box(grip.size(36.dp, 44.dp).semantics { contentDescription = "Drag to reorder" }, contentAlignment = Alignment.Center) { Ico("grip", 20.dp, pal.muted) } }
        if (ed) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(if (n.done) pal.ok else pal.card).border(2.dp, if (n.done) pal.ok else pal.line, RoundedCornerShape(9.dp))
                .clickable(onClickLabel = if (n.done) "Mark not done" else "Mark done") { doneTap(n) }, contentAlignment = Alignment.Center) { if (n.done) Ico("check", 18.dp, Color.White) }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f).clickable { openNote(st, n) }) {
            Row(verticalAlignment = Alignment.CenterVertically) { PrioDot(n)
                Text(n.title, color = if (n.done) pal.muted else pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (n.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null) }
            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = pal.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (ed && !n.done) {
            val c = when (n.prio) { 3 -> pal.warn; 2 -> Color(0xFFE0A21B); 1 -> Color(0xFF6BA6E0); else -> pal.line }
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = "Priority: " + PRIO[n.prio]) { Logic.cyclePrio(n); App.toast("Priority: " + PRIO[n.prio]) }, contentAlignment = Alignment.Center) { Ico("flag", 20.dp, c) }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MetaFlow(content: @Composable () -> Unit) = androidx.compose.foundation.layout.FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) { content() }

/** Narrow phone or large text: tighter rows. */
fun compact(): Boolean { val c = App.ctx.resources.configuration; return c.screenWidthDp < 400 || c.fontScale > 1.15f }
