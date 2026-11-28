package com.vocablearn.ui.rewards

import com.vocablearn.data.local.RewardEquippedFlairEntity
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.testutil.fakeAppContext
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RewardsViewModelTest {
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
    fun `load populates balance boosts owned keys and equipped flair`() = runTest(dispatcher) {
        val harness = harness(balance = 50, boosts = mapOf(BoostType.HINT_TOKEN to 2))

        harness.viewModel.load(USER_ID)
        advanceUntilIdle()

        val state = harness.viewModel.state.value
        assertEquals(50, state.balance)
        assertEquals(2, state.boosts[BoostType.HINT_TOKEN])
        assertEquals(setOf(FlairFrame.BRONZE.key), state.ownedKeys)
        assertEquals(FlairFrame.BRONZE.key, state.equippedFrame)
        assertNull(state.equippedTitle)
    }

    @Test
    fun `buyBoost success updates balance flow and sets confirmation message`() = runTest(dispatcher) {
        val harness = harness(balance = 100)
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()
        coEvery { harness.repository.buyBoostPack(USER_ID, BoostType.XP_BOOST) } returns true

        harness.viewModel.buyBoost(USER_ID, BoostType.XP_BOOST)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.message!!.contains("added"))
    }

    @Test
    fun `buyBoost failure sets not-enough-stars message`() = runTest(dispatcher) {
        val harness = harness(balance = 0)
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()
        coEvery { harness.repository.buyBoostPack(USER_ID, BoostType.XP_BOOST) } returns false

        harness.viewModel.buyBoost(USER_ID, BoostType.XP_BOOST)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.message!!.contains("Not enough Stars"))
    }

    @Test
    fun `buyFrame success reports the frame label as unlocked`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()
        coEvery { harness.repository.buyFlairFrame(USER_ID, FlairFrame.GOLD) } returns true

        harness.viewModel.buyFrame(USER_ID, FlairFrame.GOLD)
        advanceUntilIdle()

        assertEquals("Gold Frame unlocked!", harness.viewModel.state.value.message)
    }

    @Test
    fun `buyTitle failure reports not-enough-stars message`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()
        coEvery { harness.repository.buyFlairTitle(USER_ID, FlairTitle.QUEST_CHAMP) } returns false

        harness.viewModel.buyTitle(USER_ID, FlairTitle.QUEST_CHAMP)
        advanceUntilIdle()

        assertTrue(harness.viewModel.state.value.message!!.contains("Not enough Stars"))
    }

    @Test
    fun `equipFrame and equipTitle delegate to repository`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()
        coEvery { harness.repository.equipFrame(USER_ID, FlairFrame.SILVER.key) } returns true
        coEvery { harness.repository.equipTitle(USER_ID, FlairTitle.WORD_SCOUT.key) } returns true

        harness.viewModel.equipFrame(USER_ID, FlairFrame.SILVER.key)
        harness.viewModel.equipTitle(USER_ID, FlairTitle.WORD_SCOUT.key)
        advanceUntilIdle()

        io.mockk.coVerify { harness.repository.equipFrame(USER_ID, FlairFrame.SILVER.key) }
        io.mockk.coVerify { harness.repository.equipTitle(USER_ID, FlairTitle.WORD_SCOUT.key) }
    }

    @Test
    fun `switching users cancels the previous user's reward observers`() = runTest(dispatcher) {
        val firstBalance = MutableSharedFlow<Int>()
        val secondBalance = MutableSharedFlow<Int>()
        val firstEquipped = MutableSharedFlow<RewardEquippedFlairEntity?>()
        val secondEquipped = MutableSharedFlow<RewardEquippedFlairEntity?>()
        val repository = mockk<RewardRepository>()
        every { repository.observeBalance(FIRST_USER) } returns firstBalance
        every { repository.observeBalance(SECOND_USER) } returns secondBalance
        every { repository.observeBoostCounts(any()) } returns MutableStateFlow(emptyMap())
        every { repository.observeOwnedFlairKeys(any()) } returns MutableStateFlow(emptySet())
        every { repository.observeEquipped(FIRST_USER) } returns firstEquipped
        every { repository.observeEquipped(SECOND_USER) } returns secondEquipped
        val viewModel = RewardsViewModel(repository, fakeAppContext())

        viewModel.load(FIRST_USER)
        runCurrent()
        firstBalance.emit(50)
        firstEquipped.emit(RewardEquippedFlairEntity(FIRST_USER, frameKey = FlairFrame.BRONZE.key))
        advanceUntilIdle()
        assertEquals(50, viewModel.state.value.balance)
        assertEquals(FlairFrame.BRONZE.key, viewModel.state.value.equippedFrame)

        viewModel.load(SECOND_USER)
        runCurrent()
        secondBalance.emit(200)
        secondEquipped.emit(RewardEquippedFlairEntity(SECOND_USER, frameKey = FlairFrame.GOLD.key))
        advanceUntilIdle()
        assertEquals(200, viewModel.state.value.balance)
        assertEquals(FlairFrame.GOLD.key, viewModel.state.value.equippedFrame)

        // Stale emissions for the first user must no longer reach the (now second-user) state.
        firstBalance.emit(999)
        firstEquipped.emit(RewardEquippedFlairEntity(FIRST_USER, frameKey = FlairFrame.SILVER.key))
        advanceUntilIdle()

        assertEquals(200, viewModel.state.value.balance)
        assertEquals(FlairFrame.GOLD.key, viewModel.state.value.equippedFrame)
    }

    @Test
    fun `dismissMessage clears the message without touching other state`() = runTest(dispatcher) {
        val harness = harness(balance = 10)
        harness.viewModel.load(USER_ID)
        advanceUntilIdle()
        coEvery { harness.repository.buyBoostPack(USER_ID, BoostType.XP_BOOST) } returns false
        harness.viewModel.buyBoost(USER_ID, BoostType.XP_BOOST)
        advanceUntilIdle()

        harness.viewModel.dismissMessage()

        val state = harness.viewModel.state.value
        assertNull(state.message)
        assertEquals(10, state.balance)
    }

    private fun harness(
        balance: Int = 0,
        boosts: Map<BoostType, Int> = emptyMap(),
        ownedKeys: Set<String> = setOf(FlairFrame.BRONZE.key),
        equipped: RewardEquippedFlairEntity? = RewardEquippedFlairEntity(USER_ID, frameKey = FlairFrame.BRONZE.key),
    ): Harness {
        val repository = mockk<RewardRepository>()
        every { repository.observeBalance(USER_ID) } returns MutableStateFlow(balance)
        every { repository.observeBoostCounts(USER_ID) } returns MutableStateFlow(boosts)
        every { repository.observeOwnedFlairKeys(USER_ID) } returns MutableStateFlow(ownedKeys)
        every { repository.observeEquipped(USER_ID) } returns MutableStateFlow(equipped)

        return Harness(repository, RewardsViewModel(repository, fakeAppContext()))
    }

    private data class Harness(val repository: RewardRepository, val viewModel: RewardsViewModel)

    private companion object {
        const val USER_ID = 7L
        const val FIRST_USER = 7L
        const val SECOND_USER = 8L
    }
}
