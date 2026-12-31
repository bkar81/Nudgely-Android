package dev.bkar81.nudgely.data

// Nudgely · things kept only on this phone (places, voice per note) · © BYK. All Rights Reserved.
// They are not sent to Google, so the web app's data stays exactly as it was.
import org.json.JSONArray
import org.json.JSONObject

/** A saved place, like "market" or "home". */
data class Place(val id: String, var name: String, var lat: Double, var lng: Double, var radius: Int = 150)

/** A note that rings when you reach (or leave) a place. */
data class PlaceLink(val note: String, val place: String, val leave: Boolean, val every: Boolean)

object Extras {
    // ---- places ----
    fun places(): List<Place> = arr("places").mapNotNull { o ->
        (o as? JSONObject)?.let { Place(it.optString("id"), it.optString("name"), it.optDouble("lat"), it.optDouble("lng"), it.optInt("radius", 150)) }
    }
    fun savePlaces(l: List<Place>) = Store.putStr("places", JSONArray().apply { l.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("lat", it.lat).put("lng", it.lng).put("radius", it.radius)) } }.toString())
    fun placeById(id: String) = places().firstOrNull { it.id == id }

    private val ALIAS = mapOf("home" to listOf("home", "house", "my house", "my place"), "office" to listOf("office", "work", "workplace", "my office"),
        "work" to listOf("office", "work"), "school" to listOf("school"), "market" to listOf("market", "vegetable market", "supermarket"))
    /** Finds a saved place by the name that was said. */
    fun findPlace(name: String): Place? {
        val n = name.lowercase().trim()
        val all = places()
        all.firstOrNull { it.name.lowercase() == n }?.let { return it }
        val al = ALIAS[n] ?: listOf(n)
        all.firstOrNull { p -> p.name.lowercase() in al || ALIAS[p.name.lowercase()]?.contains(n) == true }?.let { return it }
        return all.firstOrNull { it.name.lowercase().contains(n) || n.contains(it.name.lowercase()) }
    }

    fun links(): List<PlaceLink> = arr("placeLinks").mapNotNull { o ->
        (o as? JSONObject)?.let { PlaceLink(it.optString("n"), it.optString("p"), it.optBoolean("leave"), it.optBoolean("every")) }
    }
    fun saveLinks(l: List<PlaceLink>) = Store.putStr("placeLinks", JSONArray().apply { l.forEach { put(JSONObject().put("n", it.note).put("p", it.place).put("leave", it.leave).put("every", it.every)) } }.toString())
    fun linkFor(noteId: String) = links().firstOrNull { it.note == noteId }
    fun setLink(l: PlaceLink) = saveLinks(links().filter { it.note != l.note } + l)
    fun dropLink(noteId: String) = saveLinks(links().filter { it.note != noteId })
    /** Links whose note is still open (or rings every time). */
    fun activeLinks(): List<PlaceLink> = links().filter { k -> val n = Store.byId(k.note); n != null && (!n.done || k.every) && placeById(k.place) != null }

    // ---- voice per note: "" = the Settings voice ----
    fun voiceOf(noteId: String): String = obj("noteVoice").optString(noteId, "")
    fun setVoice(noteId: String, v: String) { val o = obj("noteVoice"); if (v.isEmpty()) o.remove(noteId) else o.put(noteId, v); Store.putStr("noteVoice", o.toString()) }

    // ---- "say it as": a word and how Nudgely should say it (kept on this phone) ----
    fun sayAs(): List<Pair<String, String>> = arr("sayAs").let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { it.optString(0) to it.optString(1) } }.filter { it.first.isNotBlank() } }
    fun saveSayAs(l: List<Pair<String, String>>) {
        Store.putStr("sayAs", JSONArray(l.map { JSONArray(listOf(it.first, it.second)) }).toString())
        dev.bkar81.nudgely.voice.SpeechText.rules = l
    }

    // ---- follow-ups the person asked to stop ----
    fun noFollow(noteId: String) = noteId in arr("noFollow").map { it.toString() }
    fun setNoFollow(noteId: String, on: Boolean) {
        val s = arr("noFollow").map { it.toString() }.toMutableSet(); if (on) s.add(noteId) else s.remove(noteId)
        Store.putStr("noFollow", JSONArray(s.toList()).toString())
    }

    /** Removes what belongs to notes that no longer exist. */
    fun tidy() {
        val ids = Store.notes.map { it.id }.toSet()
        val l = links(); if (l.any { it.note !in ids }) saveLinks(l.filter { it.note in ids })
        val o = obj("noteVoice"); val gone = o.keys().asSequence().filter { it !in ids }.toList(); if (gone.isNotEmpty()) { gone.forEach { o.remove(it) }; Store.putStr("noteVoice", o.toString()) }
    }

    private fun arr(k: String): List<Any> = runCatching { val a = JSONArray(Store.str(k) ?: "[]"); (0 until a.length()).map { a.get(it) } }.getOrDefault(emptyList())
    private fun obj(k: String): JSONObject = runCatching { JSONObject(Store.str(k) ?: "{}") }.getOrDefault(JSONObject())
}
