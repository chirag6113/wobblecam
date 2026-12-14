package com.wobblecam.app

import com.wobblecam.app.notify.Deck
import com.wobblecam.app.notify.NOTES
import com.wobblecam.app.notify.Reminders
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

class NotesTest {
    private val characters = File("src/main/assets/characters").listFiles()!!.map { JSONObject(File(it, "character.json").readText()) }

    @Test fun everyCharacterHasItsOwnNote() {
        assertEquals(characters.map { it.getString("id") }.toSet(), NOTES.map { it.id }.toSet())
        for (what in listOf(NOTES.map { it.id }, NOTES.map { it.title }, NOTES.map { it.text }, NOTES.map { it.shout })) assertEquals(what.size, what.toSet().size)
        for (n in NOTES) {
            val moves = characters.first { it.getString("id") == n.id }.getJSONArray("moves").let { m -> (0 until m.length()).map { m.getJSONObject(it).getString("label") } }
            assertTrue("${n.id} can't do ${n.move}", n.move in moves)
            assertTrue("${n.id} title too long", n.title.length <= 40); assertTrue("${n.id} text too long", n.text.length <= 48); assertTrue(n.shout.length <= 16)
        }
    }

    @Test fun nobodyComesBackBeforeEveryoneHadATurn() {
        val all = NOTES.map { it.id }; val random = Random(4)
        var left = emptyList<String>(); var last: String? = null
        repeat(20) {
            val round = all.map { Deck.deal(all, left, last, random)!!.let { (id, rest) -> assertNotEquals(last, id); left = rest; last = id; id } }
            assertEquals(all.toSet(), round.toSet())
        }
        assertNull(Deck.deal(emptyList(), emptyList(), null))
    }

    @Test fun christmasCharactersKeepToChristmas() {
        val festive = setOf(Category.FESTIVE, Category.VIRAL)
        assertTrue(Deck.allowed(festive, LocalDate.of(2026, 12, 14))); assertTrue(Deck.allowed(festive, LocalDate.of(2027, 1, 6)))
        assertFalse(Deck.allowed(festive, LocalDate.of(2027, 1, 7))); assertFalse(Deck.allowed(festive, LocalDate.of(2027, 7, 1)))
        assertTrue(Deck.allowed(setOf(Category.CATS), LocalDate.of(2027, 7, 1)))
    }

    @Test fun oneADayInTheEvening() {
        var now = LocalDateTime.of(2026, 12, 14, 9, 0)
        repeat(60) { day ->
            val next = Reminders.nextTime(now)
            assertTrue("$next", next.hour in 17..19); assertEquals(now.toLocalDate().plusDays(if (day == 0) 0 else 1), next.toLocalDate()); now = next
        }
    }
}
