package dev.bkar81.nudgely.logic

import dev.bkar81.nudgely.voice.Oov
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OovTest {
    private val known = mapOf(
        "reminder" to "ɹ ə m ˈ I n d ə ɹ", "ticket" to "t ˈ ɪ k ə t", "rupee" to "ɹ u p ˈ i", "box" to "b ˈ ɑ k s",
        "nudge" to "n ˈ ʌ ʤ", "call" to "k ˈ ɔ l", "k" to "k ˈ A", "f" to "ˈ ɛ f", "c" to "s ˈ i", "am" to "æ m",
        "kilo" to "k ˈ i l O", "metres" to "m ˈ i t ə ɹ z",
    )
    private val tokens = "ɹ ə m ˈ ˌ I n d t ɪ k u p i b ɑ s z ʌ ʤ ɔ l A ɛ f O æ θ ŋ ʃ ʧ g w j h v ɜ W Y ʊ".split(' ').toSet()
    private fun b(w: String, caps: Boolean = false) = Oov.build(w, caps, known.filterKeys { it in Oov.candidates(w) }, tokens)

    @Test fun knownWordsAreLeftAlone() { assertNull(b("call")); assertNull(b("am", caps = true)) }
    @Test fun plurals() {
        assertEquals("ɹ ə m ˈ I n d ə ɹ z", b("reminders"))
        assertEquals("t ˈ ɪ k ə t s", b("tickets"))
        assertEquals("ɹ u p ˈ i z", b("rupees"))
        assertEquals("b ˈ ɑ k s ɪ z", b("boxes"))
        assertEquals("ɹ ə m ˈ I n d ə ɹ z", b("reminder's"))
    }
    @Test fun suffixes() {
        assertEquals("n ˈ ʌ ʤ l i", b("nudgely"))
        assertEquals("k ˈ ɔ l ɪ ŋ", b("calling"))
        assertEquals("t ˈ ɪ k ə t ɪ d", b("ticketed"))
    }
    @Test fun capitalsAreSpelled() { assertEquals("k ˈ A ˈ ɛ f s ˈ i", b("kfc", caps = true)) }
    @Test fun joinedWords() { assertEquals("k ˈ i l O m ˌ i t ə ɹ z", b("kilometres")) }
    @Test fun namesAreGuessed() {
        assertEquals("k ˈ ɑ ɹ θ ɪ k", b("karthik"))
        val p = b("priya")!!; assertEquals("p ɹ ˈ i j ə", p)
    }
    @Test fun findsWords() {
        val w = Oov.words("Call KFC about Karthik's tickets, parent-teacher.")
        assertEquals(listOf("call", "kfc", "about", "karthik's", "tickets", "parent", "teacher"), w.keys.toList())
        assertTrue(w["kfc"]!!)
    }
}
