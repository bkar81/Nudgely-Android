package dev.bkar81.nudgely.logic

// Nudgely · © BYK. All Rights Reserved.
import dev.bkar81.nudgely.voice.SpeechText
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTextTest {
    @Test fun sayAs() {
        val r = listOf("Karthik" to "Kar-thik", "EMI" to "E M I", "Dr. Rao" to "Doctor Rao")
        assertEquals("Call Kar-thik about the E M I", SpeechText.sayAs("Call karthik about the emi", r))
        assertEquals("Karthiks bag", SpeechText.sayAs("Karthiks bag", r))      // whole words only
        assertEquals("See Doctor Rao at 5", SpeechText.sayAs("See Dr. Rao at 5", r))
        assertEquals("Call Kar-thik", SpeechText.prepare("Call Karthik").let { SpeechText.sayAs("Call Karthik", r) })
    }
    @Test fun numbers() {
        assertEquals("Dentist at five thirty P M", SpeechText.prepare("Dentist at 5:30 PM"))
        assertEquals("Wake up at seven A M", SpeechText.prepare("Wake up at 7 am"))
        assertEquals("Meeting at ten oh five", SpeechText.prepare("Meeting at 10:05"))
        assertEquals("Pay five hundred rupees rent", SpeechText.prepare("Pay ₹500 rent"))
        assertEquals("Rice five kilos", SpeechText.prepare("Rice 5 kg"))
        assertEquals("Revise chapter twenty one, pages sixty one to seventy four", SpeechText.prepare("Revise chapter 21 · pages 61 to 74"))
        assertEquals("Pay on the fifth", SpeechText.prepare("Pay on the 5th"))
        assertEquals("one lakh twenty five thousand", SpeechText.words(125000))
        assertEquals("two point five", SpeechText.prepare("2.5"))
        assertEquals("twenty twenty six", SpeechText.prepare("2026"))
        assertEquals("twenty first", SpeechText.ordinal(21))
        assertEquals(3, SpeechText.sentences("Hi there. You have three. Okay!").size)
    }
}
