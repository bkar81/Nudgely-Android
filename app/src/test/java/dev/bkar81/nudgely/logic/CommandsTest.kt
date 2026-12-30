package dev.bkar81.nudgely.logic

// Nudgely · © BYK. All Rights Reserved.
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CommandsTest {
    private val lists = listOf("general", "education", "market learning", "shopping list", "cleaning checklist")
    // Wednesday 30 Dec 2026, 10:00 local
    private val now = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 30, 10, 0, 0) }.timeInMillis
    private fun p(t: String) = Commands.parse(t, lists, now)

    @Test fun questions() {
        val a = p("What do I have tomorrow?") as Cmd.Agenda
        assertEquals(Parser.addDays(Parser.sod(now), 1), a.dayStart); assertEquals(1, a.days)
        assertEquals(Cmd.Pending("shopping list"), p("Anything pending in shopping?"))
        assertEquals(Cmd.Pending("shopping list"), p("what's on my shopping list"))
        assertEquals(Cmd.Pending("shopping list"), p("read my shopping list"))
        assertEquals(7, (p("what's planned this week") as Cmd.Agenda).days)
        assertTrue(p("do I have anything on Friday") is Cmd.Agenda)
        assertEquals(Cmd.Next, p("what's next"))
        assertEquals(Cmd.Overdue, p("did I miss anything"))
        assertEquals(Cmd.WhenIs("dentist appointment"), p("When is my dentist appointment?"))
        assertEquals(Cmd.DidI("take tablets"), p("did I take my tablets"))
        assertEquals(Cmd.DidI("pay rent"), p("have I paid the rent"))
        assertEquals(Cmd.Pending(null), p("what's pending"))
        assertTrue(p("read my day") is Cmd.Agenda)
        assertEquals(Cmd.Help, p("what's the weather"))
    }

    @Test fun changes() {
        assertEquals(Cmd.Reschedule("dentist", "5 pm"), p("Move dentist to 5 PM"))
        assertEquals(Cmd.Reschedule("dentist appointment", "friday"), p("reschedule my dentist appointment to Friday"))
        assertEquals(Cmd.MarkDone("milk"), p("Mark milk done"))
        assertEquals(Cmd.MarkDone("milk"), p("mark the milk as done"))
        assertEquals(Cmd.MarkDone("buy milk"), p("I bought the milk"))
        assertEquals(Cmd.MarkDone("homework"), p("done with homework"))
        assertEquals(Cmd.MarkDone("laundry"), p("the laundry is done"))
        assertEquals(Cmd.Delete("dentist appointment", null), p("cancel my dentist appointment"))
        assertEquals(Cmd.Delete("tomatoes", "shopping"), p("remove tomatoes from shopping list"))
        assertEquals(Cmd.Shift("gym", 30), p("push gym by 30 minutes"))
        assertEquals(Cmd.Snooze("milk", 10), p("snooze milk for 10 minutes"))
        assertEquals(Cmd.Prio("electricity bill", 3), p("make electricity bill high priority"))
        assertEquals(Cmd.Rename("milk", "milk packet and bread"), p("rename milk to milk packet and bread"))
        assertEquals(Cmd.StopNag("water"), p("stop nagging me about water"))
        assertEquals(Cmd.Undone("curd"), p("mark curd as not done"))
        assertEquals(Cmd.MoveLeftovers, p("move everything to tomorrow"))
        assertEquals(Cmd.MoveLeftovers, p("move the rest to tomorrow"))
        assertEquals(Cmd.Brief, p("good morning"))
        assertEquals(Cmd.WrapUp, p("wrap up my day"))
    }

    @Test fun addsStayAdds() {
        assertNull(p("Remind me to buy milk at 6 pm"))
        assertNull(p("Read chapter 5 tomorrow"))
        assertNull(p("I got to call mom tonight"))
        assertNull(p("Every Sunday remind me to clean the fridge"))
        assertNull(p("Call the bank tomorrow at 11"))
        assertNull(p("Pay the electricity bill"))
    }

    @Test fun places() {
        assertEquals(Cmd.AtPlace("Buy vegetables", "market", false, false), p("Remind me to buy vegetables when I reach the market"))
        assertEquals(Cmd.AtPlace("Call mom", "home", false, false), p("When I get home remind me to call mom"))
        assertEquals(Cmd.AtPlace("Switch off the lights", "office", true, false), p("remind me to switch off the lights when I leave the office"))
        assertEquals(Cmd.AtPlace("Fill the water bottle", "gym", false, true), p("every time I reach the gym remind me to fill the water bottle"))
        assertEquals("market", (p("Remind me when I reach the market") as Cmd.AtPlace).place)
        assertNull(p("remind me to call mom when I get time"))
    }

    @Test fun matching() {
        assertTrue(Commands.score("milk", "Buy a milk packet") > 0.8)
        assertTrue(Commands.score("buy milk", "Buy a milk packet") > Commands.score("buy milk", "Buy bread"))
        assertTrue(Commands.score("dentist", "Dentist appointment") > 0.8)
        assertTrue(Commands.score("tablets", "Take my tablet") > 0.6)
        assertEquals(0.0, Commands.score("dentist", "Buy a milk packet"), 0.0001)
    }

    @Test fun yesNoAndFollowUp() {
        assertEquals(true, Commands.yesNo("yes please"))
        assertEquals(true, Commands.yesNo("okay move them"))
        assertEquals(false, Commands.yesNo("no, leave them"))
        assertEquals(false, Commands.yesNo("not now"))
        assertNull(Commands.yesNo("banana"))
        assertEquals("Did you buy a milk packet?", Commands.followUp("Buy a milk packet"))
        assertEquals("Did you call your mom?", Commands.followUp("Call my mom"))
        assertEquals("Is this done: Dentist appointment?", Commands.followUp("Dentist appointment"))
    }

    @Test fun repeats() {
        val r = Parser.parse("Every Sunday remind me to clean the fridge", now)
        assertEquals("Clean the fridge", r.title); assertEquals("weekly", r.repeat)
        assertEquals(Calendar.SUNDAY, Calendar.getInstance().apply { timeInMillis = r.due }.get(Calendar.DAY_OF_WEEK))
        val d = Parser.parse("water the plants every other day at 7 am", now)
        assertEquals("2880m", d.repeat); assertEquals("Water the plants", d.title)
        assertEquals("4320m", Parser.parse("every 3 days check the tyres", now).repeat)
        assertEquals("monthly", Parser.parse("pay rent every month on the 5th", now).repeat)
        assertEquals("20160m", Parser.parse("every fortnight clean the fan", now).repeat)
    }
}
