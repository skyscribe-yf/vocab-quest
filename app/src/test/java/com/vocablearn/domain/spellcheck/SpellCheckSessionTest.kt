package com.vocablearn.domain.spellcheck

import com.vocablearn.domain.practice.WordCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpellCheckSessionTest {

    private fun card(id: Long, text: String) =
        WordCard(id = id, text = text, definition = "释义")

    private fun cards(count: Int) = List(count) { card(it.toLong() + 1, "w$it") }

    @Test
    fun `all correct finishes in one round`() {
        val session = SpellCheckSession(cards(3))
        session.answer(true)
        session.answer(true)
        assertFalse(session.isDone)
        session.answer(true)
        assertTrue(session.isDone)
        assertEquals(1, session.round)
        assertEquals(3, session.correctOnFirstTry)
        assertTrue(session.wrongOnceIds.isEmpty())
        assertNull(session.current)
    }

    @Test
    fun `wrong word loops until correct and reaches 100 percent`() {
        val session = SpellCheckSession(cards(2))
        // w1 wrong, w2 correct
        session.answer(false)
        session.answer(true)
        assertEquals(2, session.round)
        assertEquals(1, session.remaining)
        // w1 correct now
        session.answer(true)
        assertTrue(session.isDone)
        assertEquals(2, session.round)
        assertEquals(setOf(1L), session.wrongOnceIds)
        assertEquals(1, session.correctOnFirstTry)
    }

    @Test
    fun `wrong multiple times increments a round each pass`() {
        val session = SpellCheckSession(cards(1))
        session.answer(false)
        assertEquals(2, session.round)
        session.answer(false)
        assertEquals(3, session.round)
        session.answer(true)
        assertTrue(session.isDone)
        assertEquals(3, session.round)
        assertEquals(setOf(1L), session.wrongOnceIds)
        assertEquals(0, session.correctOnFirstTry)
    }

    @Test
    fun `interleaved wrong answers keep other words on track`() {
        // a b c ; a wrong, b correct, c correct, then a again correct
        val session = SpellCheckSession(listOf(card(10, "a"), card(11, "b"), card(12, "c")))
        session.answer(false) // a wrong → tail
        session.answer(true)  // b correct
        session.answer(true)  // c correct
        assertEquals(2, session.round)
        assertEquals(1, session.remaining)
        assertEquals("a", session.current?.text)
        session.answer(true)
        assertTrue(session.isDone)
        assertEquals(setOf(10L), session.wrongOnceIds)
        assertEquals(2, session.round)
        assertEquals(2, session.correctOnFirstTry)
    }

    @Test
    fun `answer on empty session is a no-op`() {
        val session = SpellCheckSession(emptyList())
        assertTrue(session.isDone)
        session.answer(true)
        assertEquals(0, session.answered)
    }
}
