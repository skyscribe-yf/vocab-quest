package com.vocablearn.testutil

import org.junit.Assert.assertEquals
import org.junit.Test
import com.vocablearn.R

class FakeAppContextTest {
    @Test
    fun `formats one and two args`() {
        val ctx = fakeAppContext()
        assertEquals("Back tomorrow", ctx.getString(R.string.review_hint_good_tomorrow))
        assertEquals("Back in ~3 days", ctx.getString(R.string.review_hint_good_days, 3))
        assertEquals(
            "⚔️ Quest done: Practice 5 words! +15 XP",
            ctx.getString(R.string.session_quest_done, "Practice 5 words", 15L),
        )
        assertEquals(
            "Session complete! ⭐ 87 XP earned.",
            ctx.getString(R.string.learn_session_complete, 87L),
        )
    }
}
