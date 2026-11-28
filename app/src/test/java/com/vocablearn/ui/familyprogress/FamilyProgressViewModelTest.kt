package com.vocablearn.ui.familyprogress

import com.vocablearn.data.repository.DailyActivity
import com.vocablearn.data.repository.FamilyProgressRepository
import com.vocablearn.data.repository.FamilyProgressSnapshot
import com.vocablearn.data.repository.LearnerWeeklyProgress
import com.vocablearn.testutil.fakeAppContext
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyProgressViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsSnapshotOnInit() = runTest(dispatcher) {
        val repository = mockk<FamilyProgressRepository>()
        val snapshot = sampleSnapshot()
        coEvery { repository.snapshot() } returns snapshot

        val viewModel = FamilyProgressViewModel(repository, fakeAppContext())
        advanceUntilIdle()

        assertFalse(viewModel.state.value.loading)
        assertEquals(snapshot, viewModel.state.value.snapshot)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun failureExposesRetryableError() = runTest(dispatcher) {
        val repository = mockk<FamilyProgressRepository>()
        coEvery { repository.snapshot() } throws IllegalStateException("boom")

        val viewModel = FamilyProgressViewModel(repository, fakeAppContext())
        advanceUntilIdle()

        assertFalse(viewModel.state.value.loading)
        assertNull(viewModel.state.value.snapshot)
        assertEquals("Couldn't load family progress.", viewModel.state.value.error)

        coEvery { repository.snapshot() } returns sampleSnapshot()
        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.snapshot != null)
        assertNull(viewModel.state.value.error)
        coVerify(exactly = 2) { repository.snapshot() }
    }

    private fun sampleSnapshot() = FamilyProgressSnapshot(
        weekStartEpochDay = 100,
        weekEndEpochDay = 106,
        learners = listOf(
            LearnerWeeklyProgress(
                userId = 1L,
                name = "Ada",
                avatarSeed = "fox",
                streakDays = 3,
                reviewCount = 4,
                correctCount = 3,
                activeDays = 2,
                newWords = 1,
                learned = 10,
                mastered = 4,
                dueNow = 2,
                days = (100..106).map { day ->
                    DailyActivity(
                        epochDay = day,
                        dayLabel = "D$day",
                        reviewCount = if (day == 106) 4 else 0,
                        correctCount = if (day == 106) 3 else 0,
                    )
                },
            ),
        ),
    )
}
