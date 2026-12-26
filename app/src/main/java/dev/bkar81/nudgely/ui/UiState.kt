package dev.bkar81.nudgely.ui

// Nudgely · © BYK. All Rights Reserved.
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.bkar81.nudgely.data.Cat
import dev.bkar81.nudgely.data.DayEvent
import dev.bkar81.nudgely.data.Note

class Confirm(val title: String, val text: String, val yes: String, val danger: Boolean = false, val onYes: () -> Unit)

/** What the screen shows right now. */
class UiState {
    var view by mutableStateOf("home")
    var curList by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var homeCat by mutableStateOf("all")
    var typing by mutableStateOf(false)
    var typed by mutableStateOf("")
    var listInput by mutableStateOf("")
    var edit by mutableStateOf<Pair<Note, Boolean>?>(null)      // note, isNew
    var catEdit by mutableStateOf<Cat?>(null)
    var catNew by mutableStateOf(false)
    var share by mutableStateOf<Cat?>(null)
    var listening by mutableStateOf(false)
    var heard by mutableStateOf("")
    var joinOpen by mutableStateOf(false)
    var confirm by mutableStateOf<Confirm?>(null)
    var events by mutableStateOf<List<DayEvent>?>(null)
    var eventsStale by mutableStateOf(false)
    val demoEvents = mutableStateListOf<DayEvent>()
    var demo = false

    fun go(v: String) { view = v; query = "" }
    fun openList(id: String) { curList = id; view = "list"; listInput = "" }
}
