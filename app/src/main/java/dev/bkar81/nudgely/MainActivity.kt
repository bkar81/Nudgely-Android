package dev.bkar81.nudgely

// Nudgely · © BYK. All Rights Reserved. Contact bkar.dev@gmail.com for permission to reuse.
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.identity.Identity
import dev.bkar81.nudgely.alerts.Alerts
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.google.Google
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.Parser
import dev.bkar81.nudgely.ui.Actions
import dev.bkar81.nudgely.ui.BottomNav
import dev.bkar81.nudgely.ui.CatSheet
import dev.bkar81.nudgely.ui.CategoriesScreen
import dev.bkar81.nudgely.ui.CategoryScreen
import dev.bkar81.nudgely.ui.Confirm
import dev.bkar81.nudgely.ui.ConfirmDialog
import dev.bkar81.nudgely.ui.DoneScreen
import dev.bkar81.nudgely.ui.EditSheet
import dev.bkar81.nudgely.ui.JoinDialog
import dev.bkar81.nudgely.ui.ListeningOverlay
import dev.bkar81.nudgely.ui.NudgelyTheme
import dev.bkar81.nudgely.ui.SettingsActions
import dev.bkar81.nudgely.ui.SettingsScreen
import dev.bkar81.nudgely.ui.ShareSheet
import dev.bkar81.nudgely.ui.SideNav
import dev.bkar81.nudgely.ui.TodayScreen
import dev.bkar81.nudgely.ui.TopBar
import dev.bkar81.nudgely.ui.UiState
import dev.bkar81.nudgely.ui.UpcomingScreen
import dev.bkar81.nudgely.ui.isDark
import dev.bkar81.nudgely.ui.pal
import dev.bkar81.nudgely.voice.Listener
import dev.bkar81.nudgely.voice.Voice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity(), Actions, SettingsActions {
    private val st = UiState()
    private var listener: Listener? = null
    private var afterMic: (() -> Unit)? = null

    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        try {
            val res = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(r.data)
            if (Google.take(res)) afterConnect() else { SyncCtl.idle(this); App.toast("Google gave no access") }
        } catch (e: Exception) { SyncCtl.idle(this); App.toast(if (r.resultCode == RESULT_CANCELED) "Sign-in was closed" else "Google sign-in failed: ${e.message}") }
    }
    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        Store.bump(); if (!ok) App.toast("Notifications not allowed. You can turn them on in Android settings.")
    }
    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) afterMic?.invoke() else { App.toast("Allow the microphone to use voice. You can type instead."); st.typing = true }
        afterMic = null
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        runCatching { contentResolver.openOutputStream(uri)?.use { it.write(Store.backupJson(App.VERSION).toByteArray()) } }
            .onSuccess { App.toast("Backup saved") }.onFailure { App.toast("Could not save the backup") }
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        try {
            val j = JSONObject(contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
            val a = j.optJSONArray("notes"); var c = 0
            if (a != null) for (i in 0 until a.length()) Note.from(a.getJSONObject(i))?.let { n ->
                if (n.title.isNotEmpty() && Store.byId(n.id) == null) { n.dirty = true; n.eventId = null; if (Store.listById(n.list) == null) n.list = "me"; Store.notes.add(n); c++ }
            }
            App.changed(); App.toast("Imported $c notes")
        } catch (e: Exception) { App.toast("That file is not a Nudgely backup") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this); Voice.init(this)
        handle(intent)
        setContent {
            NudgelyTheme {
                val dark = isDark()
                LaunchedEffect(dark) {
                    enableEdgeToEdge(statusBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                        navigationBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
                }
                Root()
            }
        }
        SyncCtl.idle(this)
        if (Google.wasConnected() && !st.demo) lifecycleScope.launch { SyncCtl.sync(this@MainActivity, false); loadDay() }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        i ?: return
        if (BuildConfig.DEBUG) Demo.handle(this, i, st)
        if (i.getBooleanExtra("new", false) || i.action == "dev.bkar81.nudgely.NEW") { st.go("home"); st.typing = true }
        i.getStringExtra("edit")?.let { id -> Store.byId(id)?.let { st.edit = it to false } }
    }

    override fun onResume() {
        super.onResume()
        Store.bump(); Alerts.fireDue(this)
        if (Google.wasConnected() && !st.demo) { SyncCtl.syncNow(this); loadDay() }
    }

    @Composable
    private fun Root() {
        val snack = remember { SnackbarHostState() }
        LaunchedEffect(Unit) {
            App.toasts.collect { t ->
                snack.currentSnackbarData?.dismiss()
                launch {
                    val r = snack.showSnackbar(t.msg, actionLabel = if (t.undo != null) "Undo" else null, withDismissAction = false,
                        duration = if (t.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) t.undo?.invoke()
                }
            }
        }
        LaunchedEffect(Unit) { while (true) { delay(10_000); Alerts.fireDue(this@MainActivity) } }
        LaunchedEffect(Unit) {
            var k = 0
            while (true) { delay(30_000); Store.bump(); SyncCtl.idle(this@MainActivity); if (Google.wasConnected() && !st.demo) { SyncCtl.sync(this@MainActivity, false); if (++k % 10 == 0) loadDay() } }
        }
        BackHandler(enabled = st.view != "home") { if (st.view == "list") st.go("lists") else st.go("home") }
        BoxWithConstraints(Modifier.fillMaxSize().background(pal.bg)) {
            val wide = maxWidth >= 720.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) Box(Modifier.statusBarsPadding()) { SideNav(st) }
                Column(Modifier.weight(1f).fillMaxSize()) {
                    Box(Modifier.statusBarsPadding()) { TopBar(st, this@MainActivity) }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.widthIn(max = 760.dp).fillMaxSize().verticalScroll(rememberScrollState(), true).imePadding().padding(horizontal = 16.dp)) {
                            when (st.view) {
                                "upcoming" -> UpcomingScreen(st)
                                "lists" -> CategoriesScreen(st)
                                "list" -> CategoryScreen(st, this@MainActivity)
                                "done" -> DoneScreen(st)
                                "settings" -> SettingsScreen(this@MainActivity)
                                else -> TodayScreen(st, this@MainActivity)
                            }
                        }
                        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(12.dp)) { d ->
                            Snackbar(d, containerColor = if (isDark()) Color(0xFF2A3042) else Color(0xFF2B1E1A), contentColor = Color.White, actionColor = Color(0xFFFFA65C))
                        }
                    }
                    if (!wide) Box(Modifier.background(pal.card).navigationBarsPadding()) { BottomNav(st) }
                }
            }
        }
        EditSheet(st); CatSheet(st); ShareSheet(st); JoinDialog(st); ConfirmDialog(st)
        ListeningOverlay(st, if (st.view == "list") st.curList else null, onStop = { listener?.stop() ?: run { st.listening = false } },
            onCancel = { listener?.cancel(); listener = null; st.listening = false },
            onKeyboard = {
                val t = st.heard; listener?.cancel(); listener = null; st.listening = false
                if (st.view == "list") st.listInput = t else { st.typed = t; st.typing = true }
            })
    }

    // ---------- voice ----------
    override fun mic() {
        if (!Voice.available(this)) { App.toast("This phone has no voice typing service. Type it instead."); if (st.view != "list") st.typing = true; return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            afterMic = { mic() }; micLauncher.launch(Manifest.permission.RECORD_AUDIO); return
        }
        Voice.stop()
        st.heard = ""; st.listening = true
        val inList = st.view == "list"
        val l = Listener(this, onText = { st.heard = it }, onEnd = { t ->
            listener = null; st.listening = false
            if (t.isBlank()) { App.toast("I didn\u2019t catch that. Tap the mic and try again."); return@Listener }
            if (inList) { st.listInput = t; if (Store.settings.autoSave) submitList(true) }
            else { st.typed = t; if (Store.settings.autoSave) submit(true) else st.typing = true }
        }, onError = { e ->
            listener = null; st.listening = false
            when (e) {
                "not-allowed" -> App.toast("Allow the microphone for Nudgely to use voice")
                "network" -> { App.toast("Voice needs internet here, or download offline English in voice settings. You can type instead."); if (!inList) st.typing = true }
                "no-speech", "aborted" -> App.toast("I didn\u2019t catch that. Tap the mic and try again.")
                else -> App.toast("Could not hear that ($e)")
            }
        })
        listener = l; l.start()
    }

    override fun submitTyped() = submit(false)
    private fun submit(fromVoice: Boolean) {
        val t = st.typed.trim(); if (t.isEmpty()) return
        Parser.isQuery(t)?.let { q -> st.typed = ""; tellAgenda(q); return }
        val n = Logic.addNote(t, if (st.view == "list") st.curList else null)
        st.typed = ""; afterAdd(n, fromVoice)
        if (st.view == "done") st.go(if (n.due == null) "lists" else if (n.due!! < Parser.sod(System.currentTimeMillis()) + 86_400_000L) "home" else "upcoming")
    }
    override fun submitList() = submitList(false)
    private fun submitList(fromVoice: Boolean) {
        val t = st.listInput.trim(); if (t.isEmpty()) return
        val l = Store.listById(st.curList); if (!Store.writable(l)) return
        val n = Logic.addNote(t, l!!.id); st.listInput = ""; afterAdd(n, fromVoice)
    }
    private fun afterAdd(n: Note, fromVoice: Boolean) {
        val l = Store.listOf(n)
        App.toasts.tryEmit(Toast("Got it \u00b7 ${n.title} \u00b7 ${l.name} \u00b7 " + if (n.due == null) "note" else Logic.fmtWhen(n.due), undo = {
            if (Store.notes.remove(n)) { Store.addTombstone(n); App.changed() }
        }))
        if (fromVoice) Voice.speak(if (n.due == null) "Okay. Added to ${l.name}." else "Okay. I\u2019ll remind you " + Logic.spokenWhen(n.due!!) + (if (l.def) "" else ", in ${l.name}") + ".")
    }

    private fun tellAgenda(whenS: String) {
        lifecycleScope.launch {
            val start = Parser.sod(System.currentTimeMillis()) + if (whenS == "tomorrow") 86_400_000L else 0
            val evs = if (st.demo) st.demoEvents.toList() else if (Google.wasConnected()) runCatching { Google.readDay(this@MainActivity, start) }.getOrNull() else null
            val msg = Logic.agendaText(evs, whenS)
            App.toast(if (msg.length > 140) msg.take(137) + "\u2026" else msg)
            Voice.speak(msg, force = true)
        }
    }
    override fun readDay() = tellAgenda("today")

    // ---------- Google ----------
    override fun connect() {
        SyncCtl.state.value = "busy" to "Connecting\u2026"
        lifecycleScope.launch {
            when (val r = Google.authorize(this@MainActivity)) {
                is Google.Auth.Ok -> afterConnect()
                is Google.Auth.NeedsUi -> authLauncher.launch(IntentSenderRequest.Builder(r.intent.intentSender).build())
                is Google.Auth.Failed -> { SyncCtl.idle(this@MainActivity); App.toast("Could not connect Google: ${r.msg}") }
            }
        }
    }
    private fun afterConnect() {
        App.toast("Google connected")
        lifecycleScope.launch {
            Google.profile(this@MainActivity)?.let { (n, _) -> if (n.isNotEmpty()) Store.putStr("gname", n); Store.bump() }
            SyncCtl.sync(this@MainActivity, false); loadDay()
        }
    }
    override fun chip() {
        if (!Google.wasConnected()) { connect(); return }
        if (Google.hasToken() || !SyncCtl.online(this)) { SyncCtl.syncNow(this, true); loadDay(); return }
        lifecycleScope.launch { if (Google.token(this@MainActivity) != null) { SyncCtl.sync(this@MainActivity, true); loadDay() } else connect() }
    }
    private fun loadDay() {
        if (!Store.settings.showEvents || !Google.wasConnected() || st.demo) return
        lifecycleScope.launch {
            try {
                val evs = Google.readDay(this@MainActivity, Parser.sod(System.currentTimeMillis()))
                st.events = evs; st.eventsStale = false
            } catch (e: Exception) { if (st.events == null) { st.events = emptyList(); st.eventsStale = true } }
        }
    }
    override fun disconnect() {
        st.confirm = Confirm("Disconnect Google?", "Your own notes stay on this phone. Categories shared with you are removed from this phone until you connect again.", "Disconnect", true) {
            val gone = Store.lists.filter { it.role != "owner" }.map { it.id }
            Store.notes.removeAll { it.list in gone }
            Store.lists.removeAll { it.role != "owner" }; Store.lists.forEach { it.calId = null }
            Store.saveLists(); Store.save()
            lifecycleScope.launch { Google.signOut(); SyncCtl.idle(this@MainActivity); st.events = null; Store.bump(); App.toast("Disconnected. Your notes stay on this phone.") }
        }
    }
    override fun syncNow() { SyncCtl.syncNow(this, true); loadDay() }

    // ---------- phone permissions ----------
    override fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            (Store.str("askedNotif") == null || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            Store.putStr("askedNotif", "1"); notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS); return
        }
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }
    override fun askExact() {
        if (Build.VERSION.SDK_INT >= 31) runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }
    }
    override fun testAlert() {
        val n = Note(id = "test", title = "Test reminder from Nudgely", due = System.currentTimeMillis(), list = Store.lists.first().id)
        if (!Alerts.canNotify(this)) { App.toast("Turn on notifications first"); return }
        Alerts.notify(this, n); Voice.speak("Reminder. Test reminder from Nudgely")
    }
    override fun testVoice() = Voice.speak("Hi! This is Nudgely. Don\u2019t forget the milk packet.", force = true)
    override fun voiceSettings() {
        val tries = listOf(Intent("com.google.android.settings.SPEECH_SETTINGS"), Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        for (i in tries) if (runCatching { startActivity(i) }.isSuccess) return
    }
    override fun exportBackup() = exportLauncher.launch("nudgely-backup-" + java.time.LocalDate.now() + ".json")
    override fun importBackup() = importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    override fun clearDone() {
        val c = Store.notes.count { it.done && Store.canEdit(it) }
        if (c == 0) { App.toast("No done notes"); return }
        st.confirm = Confirm("Clear done notes?", "Delete $c done notes on all your devices?", "Delete", true) { App.toast("Cleared ${Logic.clearDone()}") }
    }

    override fun onDestroy() { listener?.cancel(); super.onDestroy() }
}
