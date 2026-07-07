package com.vocablearn.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.local.UserEntity
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.ui.RootViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val userRepo: UserRepository,
) : ViewModel() {
    val users: StateFlow<List<UserEntity>> = userRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun createUser(name: String, root: RootViewModel) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = userRepo.create(name, name)
            root.signIn(id)
        }
    }

    fun signIn(user: UserEntity, root: RootViewModel) = root.signIn(user.id)
}