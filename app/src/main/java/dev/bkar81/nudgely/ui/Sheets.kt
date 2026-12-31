package dev.bkar81.nudgely.ui

// Nudgely · sheets and dialogs · © BYK. All Rights Reserved.
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.data.CAT_ICONS
import dev.bkar81.nudgely.data.COLORS
import dev.bkar81.nudgely.data.Cat
import dev.bkar81.nudgely.data.ListDel
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.google.Google
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.MIN
import dev.bkar81.nudgely.logic.PRIO
import dev.bkar81.nudgely.logic.Parser
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun SheetTitle(t: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        RoundBtn("x", "Close", 38.dp) { onClose() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = pal.card, dragHandle = null) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp).navigationBarsPadding().imePadding()) { content() }
    }
}

// ---------------- edit a note ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSheet(st: UiState) {
    val (n, isNew) = st.edit ?: return
    val close = { st.edit = null }
    val l0 = Store.listOf(n)
    if (!isNew && !Store.writable(l0)) { ViewOnly(n) { close() }; return }
    val s = Store.settings
    var title by remember(n.id) { mutableStateOf(n.title) }
    var list by remember(n.id) { mutableStateOf(n.list) }
    var prio by remember(n.id) { mutableStateOf(n.prio) }
    var has by remember(n.id) { mutableStateOf(n.due != null) }
    var due by remember(n.id) { mutableStateOf(n.due ?: (System.currentTimeMillis() + s.defaultMinutes * MIN)) }
    var rep by remember(n.id) { mutableStateOf(n.repeat ?: "") }
    var nag by remember(n.id) { mutableStateOf(n.nag) }
    var notes by remember(n.id) { mutableStateOf(n.notes) }
    var voice by remember(n.id) { mutableStateOf(dev.bkar81.nudgely.data.Extras.voiceOf(n.id)) }
    // a new note starts with the Settings alerts; an old one keeps its own
    var early by remember(n.id) { mutableStateOf(if (isNew) dev.bkar81.nudgely.data.Extras.defaultAlerts() else dev.bkar81.nudgely.data.Extras.alertsOf(n)) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    Sheet(close) {
        SheetTitle(if (isNew) "New note" else "Edit note", close)
        Field("What to remember", title, { title = it.replace("\n", " ") }, "Buy a milk packet", singleLine = false, minLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Select("Category", Store.lists.filter { Store.writable(it) }.map { it.id to (it.name + if (Store.sharedList(it)) " (shared)" else "") }, list, Modifier.weight(1.4f)) { list = it }
            Select("Priority", PRIO.mapIndexed { i, p -> i to p }, prio, Modifier.weight(1f)) { prio = it }
        }
        Toggle("Remind me", "Off: just keep it on the list, no alert", has) { has = it; if (it && n.due == null) nag = s.nag }
        if (has) {
            Text("When", color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostBtn(Logic.dayLabel(due), "cal", modifier = Modifier.weight(1f)) { pickDate = true }
                GhostBtn(Logic.fmtTime(due), "clock", modifier = Modifier.weight(1f)) { pickTime = true }
            }
            Flow {
                val now = System.currentTimeMillis()
                listOf("+15 min" to { now + 15 * MIN }, "+1 hour" to { now + 60 * MIN },
                    "Tonight 8 PM" to { Parser.setHM(Parser.sod(now), 20, 0).let { if (it < now) Parser.addDays(it, 1) else it } },
                    "Tomorrow ${s.morningHour} AM" to { Logic.tomorrowMorning() },
                    "Next Monday" to { Parser.parse("next monday", morningHour = s.morningHour).due }).forEach { (t, f) ->
                    Text(t, Modifier.padding(3.dp).clip(RoundedCornerShape(99.dp)).background(pal.pSoft).clickable { due = f() }.padding(horizontal = 11.dp, vertical = 7.dp),
                        color = pal.pText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            val reps = mutableListOf("" to "Never", "daily" to "Every day", "weekdays" to "Weekdays", "weekly" to "Every week", "monthly" to "Every month",
                "2880m" to "Every 2 days", "20160m" to "Every 2 weeks", "30m" to "Every 30 min", "60m" to "Every hour", "120m" to "Every 2 hours")
            if (rep.isNotEmpty() && reps.none { it.first == rep }) reps.add(rep to Logic.repTxt(rep))
            Select("Repeat", reps, rep) { rep = it }
            AlertsEditor("Alerts", early) { early = it }
            Toggle("Nag me", "Ask again every ${s.nagMinutes} min until I tick it off", nag) { nag = it }
        }
        dev.bkar81.nudgely.data.Extras.linkFor(n.id)?.let { k ->
            val pl = dev.bkar81.nudgely.data.Extras.placeById(k.place)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(pal.pSoft).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico("pin", 20.dp, pal.pText); Spacer(Modifier.width(8.dp))
                Text((if (k.every) "Every time you " else "When you ") + (if (k.leave) "leave" else "reach") + " the " + (pl?.name ?: "place"), color = pal.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("Remove", Modifier.clip(RoundedCornerShape(10.dp)).clickable { dev.bkar81.nudgely.data.Extras.dropLink(n.id); dev.bkar81.nudgely.places.Places.register(App.ctx); Store.bump() }.padding(8.dp), color = pal.pText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        VoiceField(st, "Voice for this reminder", voice, if (title.isBlank()) "" else "Reminder. " + title) { voice = it }
        Field("Notes", notes, { notes = it }, "Optional details", singleLine = false)
        if (Store.sharedList(l0) && !isNew) whoLine(n)?.let { Text(it, color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp)) }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isNew) RoundBtn("trash", "Delete", 46.dp, pal.warn) { close(); Logic.remove(n)?.let { App.toast("Deleted", it) } }
            Spacer(Modifier.weight(1f))
            if (!isNew) {
                if (n.done) GhostBtn("Not done") { close(); Logic.undone(n) }
                else GhostBtn("Done", "check") { close(); Logic.markDone(n)?.let { (m, u) -> App.toast(m, u) } }
            }
            PrimaryBtn("Save") {
                val t = title.trim(); if (t.isEmpty()) { App.toast("Type what to remember"); return@PrimaryBtn }
                n.title = t
                if (!has) { n.due = null; n.repeat = null; n.nag = false; n.lastAlert = null }
                else { if (due != n.due) { n.due = due; n.lastAlert = null }; n.repeat = rep.ifEmpty { null }; n.nag = nag }
                n.notes = notes.trim(); n.prio = prio
                dev.bkar81.nudgely.data.Extras.setVoice(n.id, voice)
                dev.bkar81.nudgely.data.Extras.setAlerts(n.id, if (has) early else emptyList())
                if (isNew) { n.list = list; n.order = Logic.maxOrder(list) + 1000; Store.notes.add(n); Logic.touch(n) }
                else if (list != n.list) Logic.move(n, list) else Logic.touch(n)
                close()
                val nl = Store.listOf(n)
                App.toast("Saved · " + Logic.fmtWhen(n.due) + if (nl.def) "" else " · " + nl.name)
            }
        }
    }
    if (pickDate) {
        val dp = rememberDatePickerState(initialSelectedDateMillis = Parser.sod(due) + java.util.TimeZone.getDefault().getOffset(due))
        DatePickerDialog(onDismissRequest = { pickDate = false }, confirmButton = {
            TextButton({ pickDate = false; dp.selectedDateMillis?.let { utc ->
                val c = Calendar.getInstance().apply { timeInMillis = due }; val h = c.get(Calendar.HOUR_OF_DAY); val m = c.get(Calendar.MINUTE)
                val d = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
                due = Calendar.getInstance().apply { clear(); set(d.get(Calendar.YEAR), d.get(Calendar.MONTH), d.get(Calendar.DAY_OF_MONTH), h, m) }.timeInMillis } }) { Text("OK", color = pal.pText) }
        }, dismissButton = { TextButton({ pickDate = false }) { Text("Cancel", color = pal.muted) } }) { DatePicker(dp) }
    }
    if (pickTime) {
        val c = Calendar.getInstance().apply { timeInMillis = due }
        val tp = rememberTimePickerState(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), Logic.is24h())
        AlertDialog(onDismissRequest = { pickTime = false }, containerColor = pal.card,
            confirmButton = { TextButton({ pickTime = false; due = Parser.setHM(Parser.sod(due), tp.hour, tp.minute) }) { Text("OK", color = pal.pText) } },
            dismissButton = { TextButton({ pickTime = false }) { Text("Cancel", color = pal.muted) } },
            text = { TimePicker(tp) })
    }
}

fun whoLine(n: Note): String? {
    val w = mutableListOf<String>()
    if (n.by.isNotEmpty()) w.add("Added by ${n.by}")
    if (n.editBy.isNotEmpty() && n.editBy != n.by) w.add("last changed by ${n.editBy}")
    if (n.done && n.doneBy.isNotEmpty()) w.add("ticked by ${n.doneBy}")
    return w.joinToString(" · ").ifEmpty { null }
}

@Composable
private fun ViewOnly(n: Note, close: () -> Unit) {
    val l = Store.listOf(n)
    Sheet(close) {
        SheetTitle(l.name, close)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(pal.bg2).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico("eye", 18.dp, pal.muted); Spacer(Modifier.width(6.dp)); Text("This list is shared with you as read only.", color = pal.muted, fontSize = 13.sp)
        }
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) { PrioDot(n); Text(n.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = pal.text) }
        Text(Logic.fmtWhen(n.due) + (if (n.repeat != null) " · " + Logic.repTxt(n.repeat) else "") + (if (n.prio > 0) " · " + PRIO[n.prio] + " priority" else "") + if (n.done) " · done" else "",
            color = pal.muted, modifier = Modifier.padding(top = 4.dp))
        if (n.notes.isNotEmpty()) Text(n.notes, color = pal.text, modifier = Modifier.padding(top = 10.dp))
        whoLine(n)?.let { Text(it, color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.End) { PrimaryBtn("Close") { close() } }
    }
}

// ---------------- category editor ----------------
@Composable
fun CatSheet(st: UiState) {
    val l = st.catEdit; val isNew = st.catNew
    if (l == null && !isNew) return
    val close = { st.catEdit = null; st.catNew = false }
    val own = isNew || l?.role == "owner"
    var name by remember(l?.id) { mutableStateOf(l?.name ?: "") }
    var icon by remember(l?.id) { mutableStateOf(l?.icon ?: "list") }
    var color by remember(l?.id) { mutableStateOf(l?.color ?: COLORS[Store.lists.size % COLORS.size]) }
    var mode by remember(l?.id) { mutableStateOf(l?.mode ?: "note") }
    Sheet(close) {
        SheetTitle(if (isNew) "New category" else "Edit ${l!!.name}", close)
        if (own && l?.def != true) Field("Name", name, { name = it.take(40) }, "Shopping list")
        if (own) {
            Text("Icon", color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            Flow { CAT_ICONS.forEach { i ->
                Box(Modifier.padding(3.dp).size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (i == icon) pal.pSoft else pal.bg2)
                    .border(2.dp, if (i == icon) pal.p else Color.Transparent, RoundedCornerShape(12.dp)).clickable(onClickLabel = i) { icon = i }, contentAlignment = Alignment.Center) { Ico(i, 22.dp, if (i == icon) pal.pText else pal.muted) }
            } }
            Text("Colour", color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            Flow { COLORS.forEach { c ->
                Box(Modifier.padding(4.dp).size(38.dp).clip(CircleShape).background(hex(c)).border(3.dp, if (c == color) pal.text else Color.Transparent, CircleShape).clickable(onClickLabel = "Colour $c") { color = c },
                    contentAlignment = Alignment.Center) { if (c == color) Ico("check", 18.dp, Color.White) }
            } }
            Select("When I don\u2019t say a time", listOf("note" to "Save it as a note or checklist item (no alert)", "remind" to "Remind me in ${Store.settings.defaultMinutes} min"), mode) { mode = it }
        }
        if (!isNew && l != null && !l.def) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostBtn("Move up") { moveCat(l, -1) }; GhostBtn("Move down") { moveCat(l, 1) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.End) {
            PrimaryBtn(if (isNew) "Add category" else "Save") {
                val nm = if (own && l?.def != true) Logic.validName(name) else l!!.name
                if (nm.isEmpty()) { App.toast("Type a name"); return@PrimaryBtn }
                if (Store.lists.any { it !== l && it.name.equals(nm, true) }) { App.toast("You already have a category called $nm"); return@PrimaryBtn }
                if (isNew) {
                    val c = Cat(Logic.uid(), nm, icon = icon, color = color, mode = mode, order = Store.lists.size)
                    Store.lists.add(c); Store.saveLists(); close(); st.openList(c.id); App.changed()
                    App.toast(if (Google.wasConnected()) "Category added. Use Share to share it." else "Category added on this phone.")
                } else {
                    val changed = l!!.name != nm || l.icon != icon || l.color != color || l.mode != mode
                    l.name = nm; l.icon = icon; l.color = color; l.mode = mode; l.seed = false
                    if (changed && own && !l.def) l.renameDirty = true
                    Store.saveLists(); close(); App.changed(); App.toast("Saved")
                }
            }
        }
    }
}

private fun moveCat(l: Cat, by: Int) {
    val others = Store.lists.filter { !it.def }.toMutableList(); val i = others.indexOf(l); val j = i + by
    if (j < 0 || j >= others.size) return
    others.removeAt(i); others.add(j, l)
    others.forEachIndexed { k, x -> if (x.order != k + 1) { x.order = k + 1; if (x.role == "owner" && x.calId != null) x.renameDirty = true } }
    Store.sortLists(); Store.saveLists(); App.changed(); App.toast("Moved")
}

@Composable
fun ListMenu(st: UiState, l: Cat, open: Boolean, close: () -> Unit) {
    val ctx = LocalContext.current
    DropdownMenu(open, close, containerColor = pal.card) {
        DropdownMenuItem(text = { Text(if (l.role == "owner") (if (l.def) "Edit icon and colour" else "Edit name, icon and colour") else "Move up or down", color = pal.text) },
            leadingIcon = { Ico("edit", 18.dp, pal.pText) }, onClick = { close(); st.catEdit = l })
        DropdownMenuItem(text = { Text((if (l.alerts) "Turn off" else "Turn on") + " my alerts for this list", color = pal.text) }, leadingIcon = { Ico("bell", 18.dp, pal.pText) }, onClick = {
            close(); l.alerts = !l.alerts; Store.saveLists()
            if (Store.writable(l)) Store.notes.filter { it.list == l.id && !it.done && it.due != null }.forEach { it.dirty = true }
            App.changed(); App.toast(if (l.alerts) "Alerts on for ${l.name}" else "Alerts off for ${l.name} (on this account)")
        })
        if (!l.def && l.calId != null) DropdownMenuItem(text = { Text("Copy list code", color = pal.text) }, leadingIcon = { Ico("note", 18.dp, pal.pText) }, onClick = { close(); copy(ctx, l.calId!!, "List code copied") })
        if (!l.def) {
            val own = l.role == "owner"
            DropdownMenuItem(text = { Text(if (own) "Delete this category" else "Leave this shared category", color = pal.warn) }, leadingIcon = { Ico(if (own) "trash" else "x", 18.dp, pal.warn) }, onClick = {
                close()
                val cnt = Store.notes.count { it.list == l.id }
                st.confirm = Confirm(if (own) "Delete \u201c${l.name}\u201d?" else "Leave \u201c${l.name}\u201d?",
                    if (own) "This deletes the category and its $cnt items for everyone it is shared with. It can\u2019t be undone." else "It stays with its owner. You can join again with its code.",
                    if (own) "Delete" else "Leave", true) {
                    l.calId?.let { Store.addListDelete(ListDel(it, own)) }
                    Store.notes.removeAll { it.list == l.id }; Store.lists.remove(l); Store.saveLists()
                    if (Logic.captureList == l.id) Logic.captureList = "auto"
                    st.curList = null; st.view = "lists"; App.changed(); App.toast(if (own) "Category deleted" else "You left the category")
                }
            })
        }
    }
}

fun copy(ctx: android.content.Context, text: String, msg: String) {
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Nudgely", text)); App.toast(msg)
}

// ---------------- share a category ----------------
fun openShare(st: UiState, l: Cat) {
    if (!Google.wasConnected()) { App.toast("Connect Google first to share a category"); return }
    if (l.calId == null) { App.toast("Syncing the category first\u2026 try Share again in a moment"); dev.bkar81.nudgely.SyncCtl.syncNow(App.ctx); return }
    if (!Google.hasScope("acls")) { App.toast("Google sharing permission was not allowed. Disconnect and connect Google again, and allow all boxes."); return }
    st.share = l
}

@Composable
fun ShareSheet(st: UiState) {
    val l = st.share ?: return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val close = { st.share = null }
    var people by remember(l.id) { mutableStateOf<List<Google.Person>?>(null) }
    var err by remember(l.id) { mutableStateOf<String?>(null) }
    var mail by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("writer") }
    var busy by remember { mutableStateOf(false) }
    val rn = mapOf("owner" to "Owner", "writer" to "Can edit", "reader" to "Read only", "freeBusyReader" to "Busy times only")
    fun load() = scope.launch {
        try { val ps = Google.people(ctx, l.calId!!); people = ps; val v = ps.any { it.role != "owner" }; if (v != l.shared) { l.shared = v; Store.saveLists() } }
        catch (e: Exception) { err = e.message }
    }
    LaunchedEffect(l.id) { load() }
    Sheet(close) {
        SheetTitle("Share \u201c${l.name}\u201d", close)
        Text("The person signs in to Nudgely with their own Google account. Everyone sees the same items, order and ticks.", color = pal.muted, fontSize = 13.sp)
        Section("People")
        when {
            err != null -> Text("Could not load people: $err", color = pal.muted)
            people == null -> Text("Loading\u2026", color = pal.muted)
            else -> people!!.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(pal.pSoft), contentAlignment = Alignment.Center) { Text(p.email.take(1).uppercase(), color = pal.pText, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(8.dp))
                    Text(p.email, color = pal.text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (p.role == "owner") Badge("Owner") else {
                        Select("", listOf("writer" to "Can edit", "reader" to "Read only") + if (p.role != "writer" && p.role != "reader") listOf(p.role to (rn[p.role] ?: p.role)) else emptyList(),
                            p.role, Modifier.width(130.dp)) { v -> st.confirm = Confirm("Change access?", "Change ${p.email} to ${rn[v]} for \u201c${l.name}\u201d?", "Change") {
                                scope.launch { try { Google.changeRole(ctx, l.calId!!, p.ruleId, v); App.toast("Updated"); load() } catch (e: Exception) { App.toast(e.message ?: "Failed") } } } }
                        RoundBtn("trash", "Stop sharing with ${p.email}", 38.dp, pal.warn) {
                            st.confirm = Confirm("Stop sharing?", "Stop sharing \u201c${l.name}\u201d with ${p.email}? It disappears from their Nudgely.", "Stop sharing", true) {
                                scope.launch { try { Google.unshare(ctx, l.calId!!, p.ruleId); App.toast("Stopped sharing with ${p.email}"); load() } catch (e: Exception) { App.toast(e.message ?: "Failed") } } }
                        }
                    }
                }
            }.also { if (people!!.none { it.role != "owner" }) Text("Only you.", color = pal.muted, fontSize = 13.sp) }
        }
        Section("Add a person")
        Field("Their Gmail address", mail, { mail = it.trim() }, "name@gmail.com", keyboard = KeyboardOptions(keyboardType = KeyboardType.Email))
        Seg(listOf(Triple("writer", "edit", "Can edit"), Triple("reader", "eye", "Read only")), role) { role = it }
        Text(if (role == "writer") "Can edit: add, change, delete, tick and reorder items." else "Read only: they see the list and get its alerts, but can\u2019t change it.", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            PrimaryBtn("Share", "people", enabled = !busy) {
                val em = mail.lowercase()
                if (!Regex("^[^\\s@<>,;]+@[^\\s@<>,;]+\\.[a-z]{2,}$").matches(em)) { App.toast("Type a full email address"); return@PrimaryBtn }
                st.confirm = Confirm("Share \u201c${l.name}\u201d?", "Share it with $em as ${rn[role]}? Google will email them an invitation to this category.", "Share") {
                    busy = true
                    scope.launch { try { Google.share(ctx, l.calId!!, em, role); mail = ""; App.toast("Shared with $em"); load() } catch (e: Exception) { App.toast("Could not share: ${e.message}") } finally { busy = false } }
                }
            }
        }
        Section("Help them open it")
        Text("Google emails them an invitation. You can also send them the category\u2019s code from your phone: in Nudgely they open Categories \u203a Join it and paste it.", color = pal.muted, fontSize = 13.sp)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostBtn("Send code", "send") {
                val text = "Join my Nudgely category \u201c${l.name}\u201d. In Nudgely, open Categories \u203a Join it and paste this code:\n${l.calId}"
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Send the code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            GhostBtn("Copy code") { copy(ctx, l.calId!!, "List code copied") }
        }
        Text("Before they can sign in, add their Gmail as a Test user in your Google Cloud project (Google Auth Platform \u203a Audience), while the app is in Testing.", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
fun JoinDialog(st: UiState) {
    if (!st.joinOpen) return
    var code by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { st.joinOpen = false }, containerColor = pal.card,
        title = { Text("Join a shared category", color = pal.text, fontWeight = FontWeight.Bold) },
        text = { Column { Text("Paste the code (or invite link) you were sent.", color = pal.muted); Field("", code, { code = it }, "\u2026@group.calendar.google.com") } },
        confirmButton = { TextButton({
            if (Logic.joinCode(code)) { st.joinOpen = false; App.toast(if (Google.wasConnected()) "Opening the shared category\u2026" else "Connect Google, and the shared category will open") }
            else App.toast("That doesn\u2019t look like a Nudgely category code")
        }) { Text("Join", color = pal.pText, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ st.joinOpen = false }) { Text("Cancel", color = pal.muted) } })
}

@Composable
fun ConfirmDialog(st: UiState) {
    val c = st.confirm ?: return
    AlertDialog(onDismissRequest = { st.confirm = null }, containerColor = pal.card,
        title = { Text(c.title, color = pal.text, fontWeight = FontWeight.Bold) }, text = { Text(c.text, color = pal.muted) },
        confirmButton = { TextButton({ st.confirm = null; c.onYes() }) { Text(c.yes, color = if (c.danger) pal.warn else pal.pText, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ st.confirm = null }) { Text("Cancel", color = pal.muted) } })
}

// ---------------- listening ----------------
@Composable
fun ListeningOverlay(st: UiState, listId: String?, onStop: () -> Unit, onCancel: () -> Unit, onKeyboard: () -> Unit) {
    if (!st.listening) return
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
        val inf = rememberInfiniteTransition(label = "pulse")
        val sc by inf.animateFloat(1f, 1.08f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "s")
        val ph by inf.animateFloat(0f, 6.283f, infiniteRepeatable(tween(1600)), label = "p")
        val small = LocalContext.current.resources.configuration.screenHeightDp < 640
        Column(Modifier.fillMaxSize().background(pal.bg).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (small) 8.dp else 40.dp))
            Box(Modifier.graphicsLayer { scaleX = sc; scaleY = sc }) { BigMic(if (small) 84.dp else 120.dp) { onStop() } }
            Spacer(Modifier.height(18.dp))
            Text("Listening\u2026", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = pal.text)
            Text("Speak your reminder, task or plan", color = pal.muted)
            val wave = pal.p
            Canvas(Modifier.fillMaxWidth().height(60.dp).padding(vertical = 8.dp)) {
                listOf(0f to 1f, 2f to .6f, 4f to .35f).forEach { (off, a) ->
                    val p = Path(); val w = size.width; val h = size.height
                    for (x in 0..80) { val t = x / 80f; val y = h / 2 + kotlin.math.sin(t * 12.566f + ph + off) * h * .32f * (1 - kotlin.math.abs(t - .5f) * 1.4f)
                        if (x == 0) p.moveTo(0f, y) else p.lineTo(t * w, y) }
                    drawPath(p, wave.copy(alpha = a), style = Stroke(width = 4f))
                }
            }
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) { Ico("mic", 16.dp, pal.pText); Spacer(Modifier.width(5.dp)); Text("You\u2019re saying\u2026", color = pal.pText, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                Text(st.heard.ifEmpty { "\u2026" }, color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 8.dp))
                Preview(st.heard, listId)
            }
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RoundBtn("x", "Cancel", 52.dp) { onCancel() }
                PrimaryBtn("Stop listening", "stop") { onStop() }
                RoundBtn("kbd", "Type instead", 52.dp) { onKeyboard() }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun Snack(msg: String) = Text(msg, color = pal.text, textAlign = TextAlign.Start)

@Composable
fun Divider() = HorizontalDivider(color = pal.line)
