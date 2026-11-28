package com.vocablearn.domain.race

import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.RewardRepository
import io.mockk.mockk
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the P2P invariant in `docs/specs/2026-07-23-local-family-p2p-design.md`
 * §Locked product decisions 5: "speed affects race points only; SM-2 / XP / stars / quests /
 * streaks use normal learning rewards", and `docs/agents/build-and-test.md` §P2P smoke step 7.
 *
 * A timed race must never move due dates, award XP/stars, advance the streak, or settle quests.
 * Rushing answers under a clock would otherwise distort both the forgetting curve and the
 * reward economy. `RaceCoordinator` used to call `submitReview` per answer and `finishSession`
 * at the end, which did exactly that.
 *
 * This is a source-level guard because the coordinator needs a live transport to exercise
 * end-to-end; the structural assertion is the cheapest way to keep the invariant from silently
 * regressing.
 */
class RaceDoesNotTouchLearningProgressTest {

    @Test
    fun `RaceCoordinator never writes learning data`() {
        val source = File(
            "src/main/java/com/vocablearn/data/p2p/RaceCoordinator.kt",
        ).takeIf { it.exists() }
            ?: File("app/src/main/java/com/vocablearn/data/p2p/RaceCoordinator.kt")

        assertTrue("RaceCoordinator source must be readable at ${source.absolutePath}", source.exists())
        val text = source.readText()

        assertFalse(
            "a race must not grade reviews (writes SM-2 state, XP, stars)",
            text.contains("submitReview("),
        )
        assertFalse(
            "a race must not settle session rewards (streak, perfect bonus, quests)",
            text.contains("finishSession("),
        )
        assertFalse(
            "a race must not touch the reward economy directly",
            text.contains("grantStars("),
        )
    }

    @Test
    fun `reading the learner's queue to pick race words is still allowed`() {
        val source = File("app/src/main/java/com/vocablearn/data/p2p/RaceCoordinator.kt")
        val text = source.readText()

        assertTrue(
            "race question selection still needs the due/new queues",
            text.contains("reviewQueue(") && text.contains("newQueue("),
        )
    }

    @Test
    fun `race point scoring is independent of the scheduler`() {
        // Speed feeds points only: a perfect fast answer scores, a slow one scores less, and a
        // wrong answer scores nothing — none of which consults Sm2 or Xp.
        val fast = RaceScoring.pointsFor(correct = true, elapsedMs = 0L, timeLimitMs = 10_000L)
        val slow = RaceScoring.pointsFor(correct = true, elapsedMs = 9_000L, timeLimitMs = 10_000L)
        val wrong = RaceScoring.pointsFor(correct = false, elapsedMs = 0L, timeLimitMs = 10_000L)

        assertTrue("fast ($fast) should beat slow ($slow)", fast > slow)
        assertTrue("slow should still score", slow > 0)
        org.junit.Assert.assertEquals(0, wrong)
    }

    @Test
    fun `the p2p spec still states the isolation decision`() {
        val spec = File("docs/specs/2026-07-23-local-family-p2p-design.md")
            .takeIf { it.exists() }
            ?: File("../docs/specs/2026-07-23-local-family-p2p-design.md")
        assertTrue("P2P design spec must exist", spec.exists())
        val text = spec.readText()

        assertTrue(
            "the spec must keep the 'race points only' decision that this code depends on",
            text.contains("race points only"),
        )
    }

    @Suppress("unused")
    private fun unusedRepositoryTypesAreNotInjectedHere(
        reviewRepo: ReviewRepository,
        rewardRepo: RewardRepository,
    ) = Unit

    private companion object {
        val repositoryMocks = mockk<ReviewRepository>(relaxed = true)
    }
}
