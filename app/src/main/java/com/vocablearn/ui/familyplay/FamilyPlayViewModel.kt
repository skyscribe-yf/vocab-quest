package com.vocablearn.ui.familyplay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.SessionManager
import com.vocablearn.data.local.FamilyMemberEntity
import com.vocablearn.data.p2p.PairingRepository
import com.vocablearn.data.p2p.PeerCoordinator
import com.vocablearn.data.p2p.PeerCoordinatorState
import com.vocablearn.data.p2p.RaceCoordinator
import com.vocablearn.data.p2p.RaceUiState
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.domain.race.RaceLevel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FamilyPlayViewModel @Inject constructor(
    private val peerCoordinator: PeerCoordinator,
    private val pairingRepository: PairingRepository,
    private val raceCoordinator: RaceCoordinator,
    private val userRepository: UserRepository,
    sessionManager: SessionManager,
) : ViewModel() {

    val peerState: StateFlow<PeerCoordinatorState> = peerCoordinator.state
    val raceState: StateFlow<RaceUiState> = raceCoordinator.state
    val members: StateFlow<List<FamilyMemberEntity>> = pairingRepository.observeMembers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val userId = sessionManager.currentUserId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun acceptPairing() = peerCoordinator.acceptPairing()
    fun rejectPairing() = peerCoordinator.rejectPairing()
    fun dismissPrompt(deviceId: String) = peerCoordinator.dismissPrompt(deviceId)

    fun revokeMember(deviceId: String) = viewModelScope.launch {
        pairingRepository.revoke(deviceId)
    }

    fun hostRace(level: RaceLevel) = viewModelScope.launch {
        val id = userId.value ?: return@launch
        val user = userRepository.get(id) ?: return@launch
        peerCoordinator.startRaceAsHost(level, user)
    }

    fun setReady(ready: Boolean) = viewModelScope.launch {
        raceCoordinator.setReady(ready)
    }

    fun beginQuestion(index: Int) = viewModelScope.launch {
        raceCoordinator.beginQuestion(index)
    }

    fun answerChoice(option: String) = viewModelScope.launch {
        raceCoordinator.answerChoice(option)
    }

    fun answerText(text: String) = viewModelScope.launch {
        raceCoordinator.answerText(text)
    }

    fun timeout() = viewModelScope.launch {
        raceCoordinator.timeout()
    }

    fun clearRace() = raceCoordinator.clear()
}
