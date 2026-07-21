package com.vocablearn.ui.rewards

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.ui.i18n.flairFrameLabel
import com.vocablearn.ui.i18n.flairTitleLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RewardsUiState(
    val loading: Boolean = true,
    val balance: Int = 0,
    val boosts: Map<BoostType, Int> = emptyMap(),
    val ownedKeys: Set<String> = emptySet(),
    val equippedFrame: String? = null,
    val equippedTitle: String? = null,
    val message: String? = null,
)

/** Backs the rewards shop/closet: boost packs, cosmetic frames, and titles bought with Stars. */
@HiltViewModel
class RewardsViewModel @Inject constructor(
    private val rewardRepo: RewardRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(RewardsUiState())
    val state: StateFlow<RewardsUiState> = _state.asStateFlow()

    private var activeUserId: Long? = null
    private var loadJob: Job? = null

    /**
     * Cancels any observers from a previously loaded user before starting new ones, so a
     * still-emitting flow for the old user can never clobber the newly active user's state
     * (see AGENTS.md #6, multi-user correctness).
     */
    fun load(userId: Long) {
        loadJob?.cancel()
        activeUserId = userId
        _state.value = RewardsUiState()
        loadJob = viewModelScope.launch {
            launch {
                rewardRepo.observeBalance(userId).collect { balance ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(loading = false, balance = balance)
                }
            }
            launch {
                rewardRepo.observeBoostCounts(userId).collect { boosts ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(boosts = boosts)
                }
            }
            launch {
                rewardRepo.observeOwnedFlairKeys(userId).collect { ownedKeys ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(ownedKeys = ownedKeys)
                }
            }
            launch {
                rewardRepo.observeEquipped(userId).collect { equipped ->
                    if (activeUserId != userId) return@collect
                    _state.value = _state.value.copy(
                        equippedFrame = equipped?.frameKey,
                        equippedTitle = equipped?.titleKey,
                    )
                }
            }
        }
    }

    fun buyBoost(userId: Long, type: BoostType) = viewModelScope.launch {
        val bought = rewardRepo.buyBoostPack(userId, type)
        _state.value = _state.value.copy(
            message = if (bought) {
                appContext.getString(R.string.msg_boost_bought)
            } else {
                appContext.getString(R.string.msg_not_enough_boost)
            },
        )
    }

    fun buyFrame(userId: Long, frame: FlairFrame) = viewModelScope.launch {
        val bought = rewardRepo.buyFlairFrame(userId, frame)
        _state.value = _state.value.copy(
            message = if (bought) {
                appContext.getString(R.string.msg_flair_unlocked, appContext.flairFrameLabel(frame))
            } else {
                appContext.getString(R.string.msg_not_enough_frame)
            },
        )
    }

    fun buyTitle(userId: Long, title: FlairTitle) = viewModelScope.launch {
        val bought = rewardRepo.buyFlairTitle(userId, title)
        _state.value = _state.value.copy(
            message = if (bought) {
                appContext.getString(R.string.msg_flair_unlocked, appContext.flairTitleLabel(title))
            } else {
                appContext.getString(R.string.msg_not_enough_title)
            },
        )
    }

    fun equipFrame(userId: Long, frameKey: String?) = viewModelScope.launch {
        rewardRepo.equipFrame(userId, frameKey)
    }

    fun equipTitle(userId: Long, titleKey: String?) = viewModelScope.launch {
        rewardRepo.equipTitle(userId, titleKey)
    }

    fun dismissMessage() {
        _state.value = _state.value.copy(message = null)
    }
}
