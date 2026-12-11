package com.expresstube.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.expresstube.app.ExpressTubeApp
import com.expresstube.app.data.model.StreamDetails
import com.expresstube.app.data.model.UserSession
import com.expresstube.app.data.model.VideoItem
import com.expresstube.app.player.PlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NavTab { HOME, SUBSCRIPTIONS, SEARCH, ACCOUNT }

data class MainUiState(
    val selectedTab: NavTab = NavTab.HOME,
    val homeVideos: List<VideoItem> = emptyList(),
    val subscriptionVideos: List<VideoItem> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<VideoItem> = emptyList(),
    val isLoadingFeed: Boolean = false,
    val isSearching: Boolean = false,
    val activeStream: StreamDetails? = null,
    val isLoadingStream: Boolean = false,
    val isPlayerExpanded: Boolean = false,
    val showLoginWebView: Boolean = false,
    val errorMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as ExpressTubeApp).repository
    val playerController = PlayerController(application)

    val userSession: StateFlow<UserSession> = repository.authStore.sessionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSession())

    val sponsorBlockEnabled: StateFlow<Boolean> = repository.authStore.sponsorBlockEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            sponsorBlockEnabled.collect { enabled ->
                playerController.setSponsorBlockEnabled(enabled)
            }
        }
        refreshHome()
        viewModelScope.launch {
            userSession.collect { session ->
                if (session.isLoggedIn) {
                    refreshHome()
                    refreshSubscriptions()
                }
            }
        }
    }

    fun selectTab(tab: NavTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == NavTab.SUBSCRIPTIONS && _uiState.value.subscriptionVideos.isEmpty()) {
            refreshSubscriptions()
        }
    }

    fun refreshHome() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeed = true, errorMessage = null) }
            val videos = repository.getHomeFeed()
            _uiState.update { it.copy(homeVideos = videos, isLoadingFeed = false) }
        }
    }

    fun refreshSubscriptions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeed = true) }
            val videos = repository.getSubscriptionsFeed()
            _uiState.update { it.copy(subscriptionVideos = videos, isLoadingFeed = false) }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun executeSearch() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, errorMessage = null) }
            val results = repository.search(q)
            _uiState.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    fun openVideo(videoId: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingStream = true,
                    isPlayerExpanded = true,
                    errorMessage = null
                )
            }
            runCatching {
                repository.getStreamDetails(videoId)
            }.onSuccess { details ->
                _uiState.update {
                    it.copy(
                        activeStream = details,
                        isLoadingStream = false
                    )
                }
                playerController.playStream(details, preferredHeight = 720)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        errorMessage = err.localizedMessage ?: "Failed to load video"
                    )
                }
            }
        }
    }

    fun setPlayerExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isPlayerExpanded = expanded) }
    }

    fun openLoginWebView(open: Boolean) {
        _uiState.update { it.copy(showLoginWebView = open) }
    }

    fun onGoogleCookiesCaptured(cookies: String) {
        viewModelScope.launch {
            repository.authStore.saveSession(cookies, "YouTube Account")
            _uiState.update { it.copy(showLoginWebView = false) }
            refreshHome()
            refreshSubscriptions()
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.authStore.clearSession()
            _uiState.update { it.copy(subscriptionVideos = emptyList()) }
            refreshHome()
        }
    }

    fun toggleSponsorBlock() {
        viewModelScope.launch {
            repository.authStore.setSponsorBlockEnabled(!sponsorBlockEnabled.value)
        }
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }
}
