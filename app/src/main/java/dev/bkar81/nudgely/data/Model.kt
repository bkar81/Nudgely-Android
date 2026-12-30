package dev.bkar81.nudgely.data

// Nudgely · © BYK. All Rights Reserved. Contact bkar.dev@gmail.com for permission to reuse.
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject

/** One reminder, note or checklist item. Field names match the Nudgely web app, so backups and Google data are the same. */
class Note(
    var id: String,
    var title: String,
    var due: Long? = null,
    var repeat: String? = null,
    var done: Boolean = false,
    var doneAt: Long? = null,
    var nag: Boolean = false,
    var notes: String = "",
    var created: Long = System.currentTimeMillis(),
    var updated: Long = System.currentTimeMillis(),
    var dirty: Boolean = true,
    var eventId: String? = null,
    var lastAlert: Long? = null,
    var list: String = "me",
    var prio: Int = 0,
    var order: Long = 0,
    var by: String = "",
    var doneBy: String = "",
    var editBy: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("due", due ?: JSONObject.NULL); put("repeat", repeat ?: JSONObject.NULL)
        put("done", done); put("doneAt", doneAt ?: JSONObject.NULL); put("nag", nag); put("notes", notes)
        put("created", created); put("updated", updated); put("dirty", dirty); put("eventId", eventId ?: JSONObject.NULL)
        put("lastAlert", lastAlert ?: JSONObject.NULL); put("list", list); put("prio", prio); put("order", order)
        put("by", by); put("doneBy", doneBy); put("editBy", editBy)
    }

    fun copyFrom(o: Note) {
        title = o.title; due = o.due; repeat = o.repeat; done = o.done; doneAt = o.doneAt; nag = o.nag; notes = o.notes
        created = o.created; updated = o.updated; dirty = o.dirty; eventId = o.eventId; list = o.list; prio = o.prio
        order = o.order; by = o.by; doneBy = o.doneBy; editBy = o.editBy
    }

    companion object {
        fun from(j: JSONObject): Note? {
            val id = j.optString("id"); if (id.isEmpty()) return null
            return Note(
                id = id, title = j.optString("title"), due = j.optLongOrNull("due"), repeat = j.optStrOrNull("repeat"),
                done = j.optBoolean("done"), doneAt = j.optLongOrNull("doneAt"), nag = j.optBoolean("nag"), notes = j.optString("notes"),
                created = j.optLongOrNull("created") ?: System.currentTimeMillis(), updated = j.optLongOrNull("updated") ?: System.currentTimeMillis(),
                dirty = j.optBoolean("dirty"), eventId = j.optStrOrNull("eventId"), lastAlert = j.optLongOrNull("lastAlert"),
                list = j.optStrOrNull("list") ?: "me", prio = j.optInt("prio", 0), order = j.optLongOrNull("order") ?: (j.optLongOrNull("created") ?: 0L),
                by = j.optString("by"), doneBy = j.optString("doneBy"), editBy = j.optString("editBy"),
            )
        }
    }
}

/** A category. "General" (id "me", def = true) lives in the private "Nudgely" calendar; every other one is its own calendar. */
class Cat(
    var id: String,
    var name: String,
    var role: String = "owner",
    var def: Boolean = false,
    var calId: String? = null,
    var sort: String = "time",
    var alerts: Boolean = true,
    var icon: String = "list",
    var color: String = "#F26B2B",
    var order: Int = 0,
    var mode: String = "note",
    var seed: Boolean = false,
    var renameDirty: Boolean = false,
    var shared: Boolean = false,
    var showDone: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("role", role); put("def", def); put("calId", calId ?: JSONObject.NULL)
        put("sort", sort); put("alerts", alerts); put("icon", icon); put("color", color); put("order", order); put("mode", mode)
        if (seed) put("seed", true); if (renameDirty) put("renameDirty", true); if (shared) put("shared", true)
    }

    companion object {
        fun from(j: JSONObject) = Cat(
            id = j.optString("id"), name = j.optString("name"), role = j.optString("role", "owner"), def = j.optBoolean("def"),
            calId = j.optStrOrNull("calId"), sort = j.optString("sort", "time"), alerts = j.optBoolean("alerts", true),
            icon = j.optString("icon", "list"), color = j.optString("color", "#F26B2B"), order = j.optInt("order", 0),
            mode = j.optString("mode", "note"), seed = j.optBoolean("seed"), renameDirty = j.optBoolean("renameDirty"), shared = j.optBoolean("shared"),
        )
    }
}

class Settings(
    var defaultMinutes: Int = 15,
    var nagMinutes: Int = 15,
    var nag: Boolean = true,
    var googleNags: Int = 2,
    var readAloud: Boolean = true,
    var listenReply: Boolean = true,
    var lang: String = "en-IN",
    var theme: String = "auto",
    var name: String = "",
    var morningHour: Int = 9,
    var showEvents: Boolean = true,
    var fullScope: Boolean = false,
    var autoSave: Boolean = true,
    var rate: Float = 1f,
    var preferOffline: Boolean = true,
    var speakClosed: Boolean = true,
    // 1.0.1 secretary
    var briefMode: String = "open",      // open = first open in the morning, time = at briefHour:briefMin, off
    var briefHour: Int = 8,
    var briefMin: Int = 0,
    var wrapOn: Boolean = true,
    var wrapHour: Int = 21,
    var wrapMin: Int = 0,
    var followUps: Boolean = true,
    var followMinutes: Int = 60,
    var placesOn: Boolean = false,
    var voice: String = "system",        // system = Android voice, k:<id> = natural voice, me = my own voice
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("defaultMinutes", defaultMinutes); put("nagMinutes", nagMinutes); put("nag", nag); put("googleNags", googleNags)
        put("readAloud", readAloud); put("listenReply", listenReply); put("lang", lang); put("theme", theme); put("name", name)
        put("morningHour", morningHour); put("showEvents", showEvents); put("fullScope", fullScope); put("autoSave", autoSave)
        put("rate", rate.toDouble()); put("preferOffline", preferOffline); put("speakClosed", speakClosed)
        put("briefMode", briefMode); put("briefHour", briefHour); put("briefMin", briefMin); put("wrapOn", wrapOn); put("wrapHour", wrapHour); put("wrapMin", wrapMin)
        put("followUps", followUps); put("followMinutes", followMinutes); put("placesOn", placesOn); put("voice", voice)
    }

    companion object {
        fun from(j: JSONObject?): Settings {
            val s = Settings(); if (j == null) return s
            s.defaultMinutes = j.optInt("defaultMinutes", 15); s.nagMinutes = j.optInt("nagMinutes", 15); s.nag = j.optBoolean("nag", true)
            s.googleNags = j.optInt("googleNags", 2); s.readAloud = j.optBoolean("readAloud", true); s.listenReply = j.optBoolean("listenReply", true)
            s.lang = j.optString("lang", "en-IN"); s.theme = j.optString("theme", "auto"); s.name = j.optString("name", "")
            s.morningHour = j.optInt("morningHour", 9); s.showEvents = j.optBoolean("showEvents", true); s.fullScope = j.optBoolean("fullScope", false)
            s.autoSave = j.optBoolean("autoSave", true); s.rate = j.optDouble("rate", 1.0).toFloat(); s.preferOffline = j.optBoolean("preferOffline", true)
            s.speakClosed = j.optBoolean("speakClosed", true)
            s.briefMode = j.optString("briefMode", "open"); s.briefHour = j.optInt("briefHour", 8); s.briefMin = j.optInt("briefMin", 0)
            s.wrapOn = j.optBoolean("wrapOn", true); s.wrapHour = j.optInt("wrapHour", 21); s.wrapMin = j.optInt("wrapMin", 0)
            s.followUps = j.optBoolean("followUps", true); s.followMinutes = j.optInt("followMinutes", 60); s.placesOn = j.optBoolean("placesOn", false)
            s.voice = j.optString("voice", "system")
            return s
        }
    }
}

/** A Google event to delete on the next sync. */
data class Tomb(val cal: String, val eid: String)
data class ListDel(val calId: String, val own: Boolean)
data class DayEvent(val id: String, val title: String, val allDay: Boolean, val start: Long, val end: Long, val color: String, val cal: String, val where: String)

fun JSONObject.optLongOrNull(k: String): Long? = if (!has(k) || isNull(k)) null else {
    val v = opt(k)
    when (v) { is Number -> v.toLong(); is String -> v.toDoubleOrNull()?.toLong(); else -> null }
}
fun JSONObject.optStrOrNull(k: String): String? = if (!has(k) || isNull(k)) null else optString(k).ifEmpty { null }

val COLORS = listOf("#F26B2B", "#E8505B", "#D6457F", "#9B59D0", "#5B6CF0", "#2D8FD5", "#14A3A3", "#3AA35B", "#8DA33A", "#C9962B", "#8C6A5A", "#6B7280")
val CAT_ICONS = listOf("bell", "list", "cart", "broom", "book", "cap", "chart", "wallet", "pill", "gym", "food", "home", "car", "phone", "people", "plant", "film", "note", "cal", "music")
private val SEEDS = listOf(
    Triple("Education", "book", "#2D8FD5"), Triple("Market learning", "chart", "#3AA35B"), Triple("PK learning", "cap", "#9B59D0"),
    Triple("AK classes", "music", "#D6457F"), Triple("Shopping list", "cart", "#F26B2B"), Triple("Cleaning checklist", "broom", "#14A3A3"),
)

/** Everything is saved on the phone first. All changes happen on the main thread. */
object Store {
    private lateinit var p: SharedPreferences
    val notes = mutableListOf<Note>()
    var lists = mutableListOf<Cat>()
    var settings = Settings()
    /** Bumped on every change, so the screens redraw. */
    val rev = mutableIntStateOf(0)
    var ready = false

    fun init(ctx: Context) {
        if (ready) return
        p = ctx.getSharedPreferences("nudgely", Context.MODE_PRIVATE)
        settings = Settings.from(p.getString("settings", null)?.let { runCatching { JSONObject(it) }.getOrNull() })
        notes.clear()
        p.getString("notes", null)?.let { s -> runCatching { JSONArray(s) }.getOrNull()?.let { a -> for (i in 0 until a.length()) Note.from(a.getJSONObject(i))?.let(notes::add) } }
        val ls = p.getString("lists", null)?.let { s -> runCatching { JSONArray(s) }.getOrNull() }
        lists = mutableListOf()
        if (ls == null) {
            lists.add(Cat("me", "General", def = true, icon = "bell", color = "#F26B2B", order = 0, mode = "remind"))
            val t = java.lang.Long.toString(System.currentTimeMillis(), 36)
            SEEDS.forEachIndexed { i, (n, ic, c) -> lists.add(Cat("c$i$t", n, icon = ic, color = c, order = i + 1, mode = "note", seed = true)) }
        } else for (i in 0 until ls.length()) lists.add(Cat.from(ls.getJSONObject(i)))
        if (lists.none { it.def }) lists.add(0, Cat("me", "General", def = true, icon = "bell", mode = "remind"))
        sortLists(); saveLists()
        ready = true
    }

    fun sortLists() { lists.sortWith(compareBy<Cat>({ if (it.def) 0 else 1 }, { it.order })) }
    fun bump() { rev.intValue++ }
    fun save() { p.edit().putString("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } }.toString()).apply(); bump() }
    fun saveLists() { p.edit().putString("lists", JSONArray().apply { lists.forEach { put(it.toJson()) } }.toString()).apply(); bump() }
    fun saveSettings() { p.edit().putString("settings", settings.toJson().toString()).apply(); bump() }

    fun str(k: String): String? = p.getString(k, null)
    fun putStr(k: String, v: String?) { p.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply() }
    fun long(k: String): Long = p.getLong(k, 0L)
    fun putLong(k: String, v: Long) { p.edit().putLong(k, v).apply() }

    fun byId(id: String) = notes.firstOrNull { it.id == id }
    fun listById(id: String?) = lists.firstOrNull { it.id == id }
    fun listOf(n: Note) = listById(n.list) ?: lists.first()
    fun writable(l: Cat?) = l != null && (l.role == "owner" || l.role == "writer")
    fun canEdit(n: Note) = writable(listOf(n))
    fun sharedList(l: Cat?) = l != null && !l.def && (l.role != "owner" || l.shared)
    fun myName() = settings.name.ifEmpty { str("gname") ?: "" }

    // ---- sync queues (same meaning as the web app) ----
    fun tombstones(): List<Tomb> = readArr("deleted").mapNotNull { o -> if (o is JSONObject) Tomb(o.optString("cal"), o.optString("eid")) else null }
    private fun writeTombs(t: List<Tomb>) = p.edit().putString("deleted", JSONArray().apply { t.forEach { put(JSONObject().put("cal", it.cal).put("eid", it.eid)) } }.toString()).apply()
    fun addTombstone(n: Note) {
        val l = listOf(n); val eid = n.eventId ?: return
        val cal = if (l.def) (l.calId ?: str("calId")) else l.calId
        if (cal == null) return
        writeTombs(tombstones() + Tomb(cal, eid))
    }
    fun clearTombstone(t: Tomb) = writeTombs(tombstones().filter { it != t })
    fun undoTombstone(n: Note) {
        val l = listOf(n); val cal = if (l.def) (l.calId ?: str("calId")) else l.calId
        writeTombs(tombstones().filter { !(it.eid == n.eventId && it.cal == cal) })
    }
    fun pendingListDeletes(): List<ListDel> = readArr("listdel").mapNotNull { o -> if (o is JSONObject) ListDel(o.optString("calId"), o.optBoolean("own")) else null }
    fun addListDelete(d: ListDel) = p.edit().putString("listdel", JSONArray().apply { (pendingListDeletes() + d).forEach { put(JSONObject().put("calId", it.calId).put("own", it.own)) } }.toString()).apply()
    fun clearListDelete(d: ListDel) = p.edit().putString("listdel", JSONArray().apply { pendingListDeletes().filter { it.calId != d.calId }.forEach { put(JSONObject().put("calId", it.calId).put("own", it.own)) } }.toString()).apply()
    fun pendingJoins(): List<String> = readArr("joins").mapNotNull { it as? String }
    fun addJoin(id: String) { val j = pendingJoins(); if (id !in j) p.edit().putString("joins", JSONArray(j + id).toString()).apply() }
    fun clearJoin(id: String) = p.edit().putString("joins", JSONArray(pendingJoins().filter { it != id }).toString()).apply()
    private fun readArr(k: String): List<Any> = runCatching { val a = JSONArray(p.getString(k, "[]")); (0 until a.length()).map { a.get(it) } }.getOrDefault(emptyList())

    fun pendingCount(): Int = notes.count { it.dirty } + tombstones().size + pendingListDeletes().size + pendingJoins().size +
        lists.count { !it.def && ((it.calId == null && it.role == "owner") || it.renameDirty) }

    fun backupJson(version: String): String = JSONObject().put("app", "nudgely").put("version", version)
        .put("at", java.time.Instant.now().toString()).put("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } }).toString(2)
}
