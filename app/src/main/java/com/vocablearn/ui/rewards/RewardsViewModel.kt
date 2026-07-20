package com.vocablearn.ui.rewards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import dagger.hilt.android.lifecycle.HiltViewModel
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
) : ViewModel() {

    private val _state = MutableStateFlow(RewardsUiState())
    val state: StateFlow<RewardsUiState> = _state.asStateFlow()

    fun load(userId: Long) {
        viewModelScope.launch {
            rewardRepo.observeBalance(userId).collect { balance ->
                _state.value = _state.value.copy(loading = false, balance = balance)
            }
        }
        viewModelScope.launch {
            rewardRepo.observeBoostCounts(userId).collect { boosts ->
                _state.value = _state.value.copy(boosts = boosts)
            }
        }
        viewModelScope.launch {
            rewardRepo.observeOwnedFlairKeys(userId).collect { ownedKeys ->
                _state.value = _state.value.copy(ownedKeys = ownedKeys)
            }
        }
        viewModelScope.launch {
            rewardRepo.observeEquipped(userId).collect { equipped ->
                _state.value = _state.value.copy(
                    equippedFrame = equipped?.frameKey,
                    equippedTitle = equipped?.titleKey,
                )
            }
        }
    }

    fun buyBoost(userId: Long, type: BoostType) = viewModelScope.launch {
        val bought = rewardRepo.buyBoostPack(userId, type)
        _state.value = _state.value.copy(
            message = if (bought) "Boost pack added!" else "Not enough Stars for that boost yet.",
        )
    }

    fun buyFrame(userId: Long, frame: FlairFrame) = viewModelScope.launch {
        val bought = rewardRepo.buyFlairFrame(userId, frame)
        _state.value = _state.value.copy(
            message = if (bought) "${frame.label} unlocked!" else "Not enough Stars for that frame yet.",
        )
    }

    fun buyTitle(userId: Long, title: FlairTitle) = viewModelScope.launch {
        val bought = rewardRepo.buyFlairTitle(userId, title)
        _state.value = _state.value.copy(
            message = if (bought) "${title.label} unlocked!" else "Not enough Stars for that title yet.",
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
