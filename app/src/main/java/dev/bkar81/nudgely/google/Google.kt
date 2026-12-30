package dev.bkar81.nudgely.google

// Nudgely · Google Calendar link · © BYK. All Rights Reserved.
// Notes live in separate "Nudgely" calendars; other calendars are only read. Same data as the Nudgely web app.
import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import dev.bkar81.nudgely.data.Cat
import dev.bkar81.nudgely.data.COLORS
import dev.bkar81.nudgely.data.DayEvent
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Settings
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.Parser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ApiError(val code: Int, msg: String) : Exception(msg)

object Google {
    private const val API = "https://www.googleapis.com/calendar/v3"
    private const val CAL = "https://www.googleapis.com/auth/calendar"
    const val PREFIX = "Nudgely \u00b7 "
    private val NARROW = listOf("https://www.googleapis.com/auth/userinfo.profile", "$CAL.app.created", "$CAL.readonly", "$CAL.events", "$CAL.acls", "$CAL.calendarlist")
    private val FULL = listOf("https://www.googleapis.com/auth/userinfo.profile", CAL)
    private var access: String? = null
    private var exp = 0L
    private val lock = Mutex()

    fun wasConnected() = Store.str("gconnected") == "1"
    fun hasToken() = access != null && exp > System.currentTimeMillis() + 60_000
    fun hasScope(short: String): Boolean {
        val s = Store.str("gscope") ?: return true
        val full = s.split(" ")
        return CAL in full || "$CAL.$short" in full
    }

    private fun request(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes((if (Store.settings.fullScope) FULL else NARROW).map { Scope(it) }).build()

    /** Sealed answer of a sign-in try: done, or Google needs to show its consent screen. */
    sealed class Auth { object Ok : Auth(); class NeedsUi(val intent: PendingIntent) : Auth(); class Failed(val msg: String, val e: Throwable? = null) : Auth() }

    fun take(r: AuthorizationResult): Boolean {
        val tk = r.accessToken ?: return false
        access = tk; exp = System.currentTimeMillis() + 55 * 60_000L
        Store.putStr("gconnected", "1"); Store.putStr("gscope", r.grantedScopes.joinToString(" "))
        return true
    }

    /** Tries to get a token. When [interactive] is false, it never shows any screen (used in the background). */
    suspend fun authorize(ctx: Context): Auth = try {
        val r = Identity.getAuthorizationClient(ctx).authorize(request()).await()
        if (r.hasResolution()) { val pi = r.pendingIntent; if (pi != null) Auth.NeedsUi(pi) else Auth.Failed("Google sign-in needs your OK") }
        else if (take(r)) Auth.Ok else Auth.Failed("Google gave no access")
    } catch (e: Exception) { Auth.Failed(e.message ?: "Google sign-in failed", e) }

    /** A fresh token without showing anything, or null. */
    suspend fun token(ctx: Context): String? {
        if (hasToken()) return access
        if (!wasConnected()) return null
        return if (authorize(ctx) is Auth.Ok) access else null
    }

    suspend fun signOut() {
        val tk = access
        access = null; exp = 0
        Store.putStr("gconnected", null); Store.putStr("gscope", null); Store.putStr("calId", null)
        if (tk != null) withContext(Dispatchers.IO) {
            runCatching {
                val c = URL("https://oauth2.googleapis.com/revoke?token=" + enc(tk)).openConnection() as HttpURLConnection
                c.requestMethod = "POST"; c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded"); c.doOutput = true
                c.outputStream.use { }; c.responseCode; c.disconnect()
            }
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private suspend fun api(ctx: Context, method: String, path: String, body: JSONObject? = null): JSONObject? {
        val tk = token(ctx) ?: throw ApiError(401, "reconnect")
        return withContext(Dispatchers.IO) {
            val url = if (path.startsWith("https://")) path else API + path
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 20_000; c.readTimeout = 30_000
                if (method == "PATCH") { c.requestMethod = "POST"; c.setRequestProperty("X-HTTP-Method-Override", "PATCH") } else c.requestMethod = method
                c.setRequestProperty("Authorization", "Bearer $tk")
                if (body != null) {
                    c.doOutput = true; c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = c.responseCode
                if (code == 204) return@withContext null
                val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                val j = runCatching { JSONObject(txt) }.getOrElse { JSONObject() }
                if (code !in 200..299) {
                    if (code == 401) { access = null; exp = 0 }
                    throw ApiError(code, j.optJSONObject("error")?.optString("message")?.ifEmpty { null } ?: "Google error $code")
                }
                j
            } finally { c.disconnect() }
        }
    }

    private suspend fun call(ctx: Context, method: String, path: String, body: JSONObject? = null): JSONObject? = try {
        api(ctx, method, path, body)
    } catch (e: ApiError) {
        if (e.code == 401 && wasConnected()) api(ctx, method, path, body) else throw e
    }

    private suspend fun listAll(ctx: Context, path: String): List<JSONObject> {
        val out = mutableListOf<JSONObject>(); var pt: String? = null
        do {
            val p = path + (pt?.let { (if ('?' in path) "&" else "?") + "pageToken=" + enc(it) } ?: "")
            val j = call(ctx, "GET", p) ?: JSONObject()
            j.optJSONArray("items")?.let { a -> for (i in 0 until a.length()) out.add(a.getJSONObject(i)) }
            pt = j.optString("nextPageToken").ifEmpty { null }
        } while (pt != null)
        return out
    }

    suspend fun profile(ctx: Context): Pair<String, String>? = runCatching {
        val j = call(ctx, "GET", "https://www.googleapis.com/oauth2/v3/userinfo") ?: return null
        j.optString("given_name") to j.optString("email")
    }.getOrNull()

    private suspend fun ensureCalendar(ctx: Context): String {
        val tz = TimeZone.getDefault().id
        Store.str("calId")?.let { id -> if (runCatching { call(ctx, "GET", "/calendars/" + enc(id)) }.isSuccess) return id }
        val items = listAll(ctx, "/users/me/calendarList?minAccessRole=owner&maxResults=250")
        val cid = items.firstOrNull { it.optString("summary") == "Nudgely" }?.optString("id") ?: run {
            val cal = call(ctx, "POST", "/calendars", JSONObject().put("summary", "Nudgely").put("description", "Notes and reminders from the Nudgely app.").put("timeZone", tz))!!
            val id = cal.getString("id")
            runCatching { call(ctx, "PATCH", "/users/me/calendarList/" + enc(id) + "?colorRgbFormat=true", JSONObject().put("backgroundColor", "#5b5bf7").put("foregroundColor", "#ffffff")) }
            id
        }
        Store.putStr("calId", cid); return cid
    }

    // ---------- categories = calendars ----------
    class Found(val calId: String, val def: Boolean, val name: String, val role: String, val icon: String, val color: String, val order: Int?, val mode: String, val hasDefaults: Boolean)

    private fun readMeta(desc: String?): Map<String, String> {
        val m = Regex("nudgely:([^\n]*)").find(desc ?: "") ?: return emptyMap()
        return m.groupValues[1].trim().split(Regex("\\s+")).mapNotNull { kv -> val i = kv.indexOf('='); if (i > 0) kv.substring(0, i) to java.net.URLDecoder.decode(kv.substring(i + 1), "UTF-8") else null }.toMap()
    }
    private fun jsEnc(s: String) = enc(s).replace("%7E", "~").replace("%27", "'").replace("%28", "(").replace("%29", ")").replace("%21", "!").replace("%2A", "*")
    private fun metaDesc(l: Cat) = "A Nudgely category. Edit it in the Nudgely app.\nnudgely: icon=" + jsEnc(l.icon.ifEmpty { "list" }) + " color=" + jsEnc(l.color) +
        " order=" + l.order + " mode=" + l.mode.ifEmpty { "note" }

    private suspend fun discover(ctx: Context, defCal: String): List<Found> =
        listAll(ctx, "/users/me/calendarList?maxResults=250&showHidden=true").filter { it.optString("id") == defCal || it.optString("summary").startsWith(PREFIX) }.map { c ->
            val m = readMeta(c.optString("description")); val id = c.optString("id"); val def = id == defCal
            Found(id, def, if (def) "" else c.optString("summary").substring(PREFIX.length).trim().ifEmpty { "List" }, c.optString("accessRole"),
                m["icon"] ?: "", m["color"] ?: "", m["order"]?.toIntOrNull(), m["mode"] ?: "", (c.optJSONArray("defaultReminders")?.length() ?: 0) > 0)
        }

    private suspend fun hideInGoogle(ctx: Context, calId: String, color: String?) {
        val b = JSONObject().put("selected", false)
        if (color != null && Regex("^#[0-9a-fA-F]{6}$").matches(color)) b.put("backgroundColor", color).put("foregroundColor", "#ffffff")
        runCatching { call(ctx, "PATCH", "/users/me/calendarList/" + enc(calId) + "?colorRgbFormat=true", b) }
    }
    private suspend fun createList(ctx: Context, l: Cat): String {
        val c = call(ctx, "POST", "/calendars", JSONObject().put("summary", PREFIX + l.name).put("description", metaDesc(l)).put("timeZone", TimeZone.getDefault().id))!!
        val id = c.getString("id"); hideInGoogle(ctx, id, l.color); return id
    }
    private suspend fun renameList(ctx: Context, l: Cat) { call(ctx, "PATCH", "/calendars/" + enc(l.calId!!), JSONObject().put("summary", PREFIX + l.name).put("description", metaDesc(l))) }
    private suspend fun gone(block: suspend () -> Unit) { try { block() } catch (e: ApiError) { if (e.code != 404 && e.code != 410) throw e } }

    // ---------- sharing (only the owner, only when they press Share and confirm) ----------
    data class Person(val ruleId: String, val email: String, val role: String)
    suspend fun people(ctx: Context, calId: String): List<Person> = listAll(ctx, "/calendars/" + enc(calId) + "/acl")
        .filter { it.optJSONObject("scope")?.optString("type") == "user" }.map { Person(it.optString("id"), it.getJSONObject("scope").optString("value"), it.optString("role")) }
    suspend fun share(ctx: Context, calId: String, email: String, role: String) {
        call(ctx, "POST", "/calendars/" + enc(calId) + "/acl?sendNotifications=true", JSONObject().put("role", role).put("scope", JSONObject().put("type", "user").put("value", email)))
    }
    suspend fun changeRole(ctx: Context, calId: String, ruleId: String, role: String) { call(ctx, "PATCH", "/calendars/" + enc(calId) + "/acl/" + enc(ruleId), JSONObject().put("role", role)) }
    suspend fun unshare(ctx: Context, calId: String, ruleId: String) = gone { call(ctx, "DELETE", "/calendars/" + enc(calId) + "/acl/" + enc(ruleId)) }

    // ---------- events ----------
    fun alertsFor(n: Note, s: Settings, alertsOn: Boolean): List<Int> {
        if (n.done || n.due == null || !alertsOn) return emptyList()
        val nags = if (!n.nag) 0 else s.googleNags.coerceIn(0, 3); val gap = s.nagMinutes.takeIf { it > 0 } ?: 15
        return (0..nags).map { k -> (nags - k) * gap }
    }
    private fun ymd(t: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))
    private fun iso(t: Long) = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(t))

    private fun eventBody(n: Note, s: Settings, alertsOn: Boolean): JSONObject {
        val rem = alertsFor(n, s, alertsOn); val start: JSONObject; val end: JSONObject; var extra = ""
        val due = n.due
        if (due == null) {
            val d0 = Parser.sod(n.created)
            start = JSONObject().put("date", ymd(d0)); end = JSONObject().put("date", ymd(d0 + 86_400_000L + 3_600_000L))
        } else {
            val nags = if (rem.isNotEmpty()) rem.size - 1 else 0; val gap = s.nagMinutes.takeIf { it > 0 } ?: 15
            val st = due + nags * gap * 60_000L
            start = JSONObject().put("dateTime", iso(st)); end = JSONObject().put("dateTime", iso(st + 15 * 60_000L))
            extra = "Due " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(due))
        }
        val flag = if (n.prio == 3) "\u2757 " else ""
        val pre = if (n.done) "\u2713 " else if (due == null) "\u2022 " else "\u23f0 "
        val desc = (if (extra.isNotEmpty()) "$extra\n\n" else "") + (if (n.notes.isNotEmpty()) n.notes + "\n\n" else "") +
            (if (n.by.isNotEmpty()) "Added by ${n.by}. " else "") + "Saved by Nudgely. Edit it in the app so everyone stays in step."
        val priv = JSONObject().put("app", "nudgely").put("nid", n.id).put("due", due?.toString() ?: "").put("repeat", n.repeat ?: "")
            .put("done", if (n.done) "1" else "").put("doneAt", n.doneAt?.toString() ?: "").put("updated", n.updated.toString()).put("created", n.created.toString())
            .put("nag", if (n.nag) "1" else "").put("notes", n.notes.take(700)).put("prio", if (n.prio != 0) n.prio.toString() else "").put("order", n.order.toString())
            .put("by", n.by.take(40)).put("doneBy", n.doneBy.take(40)).put("editBy", n.editBy.take(40))
        return JSONObject().put("summary", pre + flag + n.title).put("description", desc).put("start", start).put("end", end)
            .put("transparency", "transparent")
            .put("reminders", JSONObject().put("useDefault", false).put("overrides", JSONArray().apply { rem.forEach { put(JSONObject().put("method", "popup").put("minutes", it)) } }))
            .put("extendedProperties", JSONObject().put("private", priv))
    }

    private class Remote(val note: Note, val rem: JSONObject?)
    private fun fromEvent(ev: JSONObject, lid: String): Remote? {
        val p = ev.optJSONObject("extendedProperties")?.optJSONObject("private") ?: return null
        if (p.optString("app") != "nudgely" || p.optString("nid").isEmpty()) return null
        fun s(k: String) = p.optString(k)
        val created = s("created").toDoubleOrNull()?.toLong() ?: parseIso(ev.optString("created"))
        val n = Note(id = s("nid"), title = ev.optString("summary").replace(Regex("^(\u23f0|\u2713|\u2022)\\s*"), "").replace(Regex("^\u2757\\s*"), ""),
            due = s("due").toDoubleOrNull()?.toLong(), repeat = s("repeat").ifEmpty { null }, done = s("done") == "1", doneAt = s("doneAt").toDoubleOrNull()?.toLong(),
            updated = s("updated").toDoubleOrNull()?.toLong() ?: parseIso(ev.optString("updated")), created = created, nag = s("nag") == "1", notes = s("notes"),
            prio = s("prio").toIntOrNull() ?: 0, order = s("order").toDoubleOrNull()?.toLong() ?: created, by = s("by"), doneBy = s("doneBy"), editBy = s("editBy"),
            dirty = false, eventId = ev.optString("id"), list = lid)
        return Remote(n, ev.optJSONObject("reminders"))
    }
    private fun parseIso(s: String): Long = runCatching { java.time.Instant.parse(s).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
    private fun sameAlerts(r: JSONObject?, want: List<Int>): Boolean {
        if (r == null) return want.isEmpty()
        if (r.optBoolean("useDefault")) return false
        val a = r.optJSONArray("overrides") ?: JSONArray()
        val have = (0 until a.length()).map { a.getJSONObject(it).optInt("minutes") }.sorted()
        return have.map { it.toString() }.sorted() == want.map { it.toString() }.sorted()
    }

    /** Store work runs on the main thread, Google calls on IO. */
    private suspend fun <T> main(b: () -> T): T = withContext(Dispatchers.Main) { b() }

    data class Report(val lists: Int, val items: Int, val added: List<String>, val removed: List<String>)

    suspend fun sync(ctx: Context): Report = lock.withLock {
        val s = main { Store.settings }
        val defCal = ensureCalendar(ctx)
        for (x in main { Store.pendingListDeletes() }) {
            gone { if (x.own) call(ctx, "DELETE", "/calendars/" + enc(x.calId)) else call(ctx, "DELETE", "/users/me/calendarList/" + enc(x.calId)) }
            main { Store.clearListDelete(x) }
        }
        for (id in main { Store.pendingJoins() }) {
            try { call(ctx, "POST", "/users/me/calendarList", JSONObject().put("id", id).put("selected", false)) } catch (e: ApiError) { if (e.code != 409) throw e }
            main { Store.clearJoin(id) }
        }
        val found = discover(ctx, defCal)
        val (added, removed) = main { applyLists(found, defCal) }
        found.filter { it.role == "reader" && !it.hasDefaults }.forEach { f ->
            runCatching { call(ctx, "PATCH", "/users/me/calendarList/" + enc(f.calId), JSONObject().put("defaultReminders", JSONArray().put(JSONObject().put("method", "popup").put("minutes", 0)))) }
        }
        for (l in main { Store.lists.toList() }) {
            if (l.calId == null && !l.def) { val id = createList(ctx, l); main { l.calId = id; Store.saveLists() } }
            else if (l.renameDirty && l.role == "owner" && !l.def) { renameList(ctx, l); main { l.renameDirty = false; Store.saveLists() } }
        }
        for (t in main { Store.tombstones() }) {
            try { call(ctx, "DELETE", "/calendars/" + enc(t.cal) + "/events/" + enc(t.eid)) } catch (e: ApiError) { if (e.code != 404 && e.code != 410 && e.code != 403) throw e }
            main { Store.clearTombstone(t) }
        }
        var lists = 0; var items = 0
        for (l in main { Store.lists.toList() }) {
            val cal = l.calId ?: continue
            val base = "/calendars/" + enc(cal) + "/events"
            val canWrite = l.role == "owner" || l.role == "writer"
            if (canWrite) for (n in main { Store.notes.filter { it.dirty && it.list == l.id } }) {
                val (body, upd, eid) = main { Triple(eventBody(n, s, l.alerts), n.updated, n.eventId) }
                val ev = if (eid != null) try { call(ctx, "PUT", base + "/" + enc(eid), body) } catch (e: ApiError) {
                    if (e.code == 404 || e.code == 410) call(ctx, "POST", base, body) else throw e
                } else call(ctx, "POST", base, body)
                main { Store.byId(n.id)?.let { x -> x.eventId = ev?.optString("id"); if (x.updated == upd) x.dirty = false; Store.save() } }
            }
            val evs = listAll(ctx, base + "?privateExtendedProperty=" + enc("app=nudgely") + "&maxResults=2500&showDeleted=false")
            val remote = evs.mapNotNull { fromEvent(it, l.id) }
            lists++; items += remote.size
            val fix = mutableListOf<Pair<String, List<Int>>>()
            if (l.role != "reader") remote.forEach { r -> val want = alertsFor(r.note, s, l.alerts); if (!sameAlerts(r.rem, want) && fix.size < 25) fix.add(r.note.eventId!! to want) }
            main { mergeRemote(remote.map { it.note }, l.id) }
            fix.forEach { (eid, want) ->
                runCatching { call(ctx, "PATCH", base + "/" + enc(eid), JSONObject().put("reminders", JSONObject().put("useDefault", false).put("overrides", JSONArray().apply { want.forEach { put(JSONObject().put("method", "popup").put("minutes", it)) } }))) }
            }
        }
        Report(lists, items, added, removed)
    }

    private fun applyLists(found: List<Found>, defCal: String): Pair<List<String>, List<String>> {
        val def = Store.lists.first { it.def }; def.calId = defCal; def.role = "owner"
        val seen = HashSet<String>(); val added = mutableListOf<String>(); val removed = mutableListOf<String>()
        for (f in found) {
            if (f.def) continue
            seen.add(f.calId)
            var l = Store.lists.firstOrNull { it.calId == f.calId }
            if (l == null && f.role == "owner") l = Store.lists.firstOrNull { it.calId == null && !it.def && it.name.equals(f.name, true) }
            if (l == null) {
                val nl = Cat(id = Logic.uid(), calId = f.calId, name = f.name, role = f.role, icon = f.icon.ifEmpty { "list" },
                    color = f.color.ifEmpty { COLORS[Store.lists.size % COLORS.size] }, order = f.order ?: Store.lists.size, mode = f.mode.ifEmpty { "note" })
                Store.lists.add(nl)
                if (f.role != "owner") {
                    added.add(nl.name)
                    val twin = Store.lists.firstOrNull { x -> x !== nl && x.seed && x.role == "owner" && x.name.equals(f.name, true) && Store.notes.none { it.list == x.id } }
                    if (twin != null) {
                        twin.calId?.let { Store.addListDelete(dev.bkar81.nudgely.data.ListDel(it, true)) }
                        Store.lists.remove(twin); if (Logic.captureList == twin.id) Logic.captureList = "auto"
                    }
                }
            } else {
                l.calId = f.calId
                if (!l.renameDirty) {
                    l.name = f.name
                    if (f.icon.isNotEmpty()) l.icon = f.icon; if (f.color.isNotEmpty()) l.color = f.color
                    if (f.order != null && f.role == "owner") l.order = f.order; if (f.mode.isNotEmpty()) l.mode = f.mode
                }
                l.role = f.role
            }
        }
        Store.sortLists()
        val gone = Store.lists.filter { !it.def && it.calId != null && it.calId !in seen }
        gone.forEach { l -> removed.add(l.name); Store.notes.removeAll { it.list == l.id } }
        Store.lists.removeAll(gone)
        Store.saveLists(); Store.save()
        return added to removed
    }

    private fun mergeRemote(remote: List<Note>, lid: String) {
        val seen = HashSet<String>()
        for (r in remote) {
            seen.add(r.id)
            val l = Store.byId(r.id)
            if (l == null) { Store.notes.add(r); continue }
            if (l.list != lid) { if (l.dirty) continue; l.list = lid }
            if (!l.dirty && r.updated > l.updated) { val la = l.lastAlert; val dueChanged = l.due != r.due; l.copyFrom(r); l.lastAlert = if (dueChanged) null else la }
            if (l.eventId == null) l.eventId = r.eventId
        }
        Store.notes.removeAll { it.list == lid && it.id !in seen && !it.dirty && it.eventId != null }
        Store.save()
    }

    // today's events from the person's other calendars (read only)
    suspend fun readDay(ctx: Context, dayStart: Long): List<DayEvent> {
        val a = dayStart; val b = Parser.addDays(a, 1); val cid = Store.str("calId")
        val cals = listAll(ctx, "/users/me/calendarList?maxResults=250").filter { c ->
            c.optString("id") != cid && c.optString("summary") != "Nudgely" && !c.optString("summary").startsWith(PREFIX) && c.optBoolean("selected", true)
        }
        val out = mutableListOf<DayEvent>()
        for (c in cals) runCatching {
            val j = call(ctx, "GET", "/calendars/" + enc(c.optString("id")) + "/events?singleEvents=true&orderBy=startTime&maxResults=50&timeMin=" + enc(iso(a)) + "&timeMax=" + enc(iso(b))) ?: return@runCatching
            val arr = j.optJSONArray("items") ?: return@runCatching
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i); if (e.optString("status") == "cancelled") continue
                val st = e.optJSONObject("start") ?: continue; val en = e.optJSONObject("end")
                val allDay = !st.has("dateTime")
                fun t(o: JSONObject?): Long = if (o == null) 0 else if (o.has("dateTime")) runCatching { java.time.OffsetDateTime.parse(o.getString("dateTime")).toInstant().toEpochMilli() }.getOrDefault(0)
                    else runCatching { java.time.LocalDate.parse(o.getString("date")).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrDefault(0)
                out.add(DayEvent(e.optString("id"), e.optString("summary").ifEmpty { "(No title)" }, allDay, t(st), t(en), c.optString("backgroundColor", "#5b5bf7"),
                    c.optString("summaryOverride").ifEmpty { c.optString("summary") }, e.optString("location")))
            }
        }
        return out.sortedWith(compareBy({ if (it.allDay) 0 else 1 }, { it.start }))
    }

}
