package com.vocablearn.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyGoalTest {

    @Test
    fun `progress computes fraction remaining and met`() {
        val p = DailyGoal.progress(done = 3, target = 10)
        assertEquals(3, p.done)
        assertEquals(10, p.target)
        assertEquals(7, p.remaining)
        assertEquals(0.3f, p.fraction, 0.001f)
        assertFalse(p.met)
    }

    @Test
    fun `progress caps fraction at 1 and remaining at 0 when over target`() {
        val p = DailyGoal.progress(done = 15, target = 10)
        assertEquals(0, p.remaining)
        assertEquals(1f, p.fraction, 0.001f)
        assertTrue(p.met)
    }

    @Test
    fun `progress exactly at target is met`() {
        assertTrue(DailyGoal.progress(done = 10, target = 10).met)
    }

    @Test
    fun `progress with zero target is met and fraction is 1`() {
        val p = DailyGoal.progress(done = 0, target = 0)
        assertTrue(p.met)
        assertEquals(1f, p.fraction, 0.001f)
        assertEquals(0, p.remaining)
    }

    @Test
    fun `shouldNotify is false when disabled`() {
        assertFalse(DailyGoal.shouldNotify(enabled = false, done = 0, target = 10))
    }

    @Test
    fun `shouldNotify is false when goal already met`() {
        assertFalse(DailyGoal.shouldNotify(enabled = true, done = 10, target = 10))
    }

    @Test
    fun `shouldNotify is true when enabled and goal unmet`() {
        assertTrue(DailyGoal.shouldNotify(enabled = true, done = 2, target = 10))
    }
}
