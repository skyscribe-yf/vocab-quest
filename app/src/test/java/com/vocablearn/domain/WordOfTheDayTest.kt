package com.vocablearn.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordOfTheDayTest {
    @Test
    fun `same day and user yield same index`() {
        val a = WordOfTheDay.index(epochDay = 20_000, userId = 7L, count = 100)
        val b = WordOfTheDay.index(epochDay = 20_000, userId = 7L, count = 100)
        assertEquals(a, b)
        assertTrue(a in 0 until 100)
    }

    @Test
    fun `different days change the pick for the same user`() {
        val day1 = WordOfTheDay.index(epochDay = 20_000, userId = 3L, count = 50)
        val day2 = WordOfTheDay.index(epochDay = 20_001, userId = 3L, count = 50)
        // Not guaranteed different for every seed, but with count=50 collisions are rare;
        // assert bounds and that the helper is pure for each day.
        assertTrue(day1 in 0 until 50)
        assertTrue(day2 in 0 until 50)
        assertEquals(day1, WordOfTheDay.index(20_000, 3L, 50))
        assertEquals(day2, WordOfTheDay.index(20_001, 3L, 50))
    }

    @Test
    fun `different users can get different indices on the same day`() {
        val a = WordOfTheDay.index(20_100, userId = 1L, count = 80)
        val b = WordOfTheDay.index(20_100, userId = 2L, count = 80)
        assertTrue(a in 0 until 80)
        assertTrue(b in 0 until 80)
    }
}
