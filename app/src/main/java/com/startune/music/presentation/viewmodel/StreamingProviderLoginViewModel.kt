package com.startune.music.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.startune.music.data.jellyfin.JellyfinRepository
import com.startune.music.data.navidrome.NavidromeAccounts
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Login state of the streaming providers for screens that only show it, such as Home's
 * provider sheet. The dashboard ViewModels call the server and may start a full library sync
 * as soon as they are created, which Home must not do on every launch.
 */
@HiltViewModel
class StreamingProviderLoginViewModel @Inject constructor(
    navidromeAccounts: NavidromeAccounts,
    jellyfinRepository: JellyfinRepository,
) : ViewModel() {
    /** True when at least one Navidrome account is saved and switched on. */
    val isNavidromeLoggedIn: StateFlow<Boolean> = navidromeAccounts.hasEnabledAccountFlow
        .stateIn(
            viewModelScope,
            SharingStarted.Lazily,
            navidromeAccounts.hasEnabledAccount
        )
    val isJellyfinLoggedIn: StateFlow<Boolean> = jellyfinRepository.isLoggedInFlow
}
