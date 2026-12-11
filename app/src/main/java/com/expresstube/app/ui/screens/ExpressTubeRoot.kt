package com.expresstube.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.expresstube.app.ui.viewmodel.MainViewModel
import com.expresstube.app.ui.viewmodel.NavTab

@Composable
fun ExpressTubeRoot(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val session by viewModel.userSession.collectAsState()
    val sponsorBlockEnabled by viewModel.sponsorBlockEnabled.collectAsState()
    val playbackState by viewModel.playerController.state.collectAsState()

    if (uiState.showLoginWebView) {
        GoogleLoginScreen(
            onCookiesCaptured = { viewModel.onGoogleCookiesCaptured(it) },
            onDismiss = { viewModel.openLoginWebView(false) }
        )
        return
    }

    BackHandler(enabled = uiState.isPlayerExpanded) {
        viewModel.setPlayerExpanded(false)
    }

    val bottomInset = if (uiState.activeStream != null) 160.dp else 96.dp

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            when (uiState.selectedTab) {
                NavTab.HOME -> HomeFeedScreen(
                    videos = uiState.homeVideos,
                    isLoading = uiState.isLoadingFeed,
                    isLoggedIn = session.isLoggedIn,
                    onRefresh = { viewModel.refreshHome() },
                    onVideoClick = { viewModel.openVideo(it) },
                    onLoginClick = { viewModel.openLoginWebView(true) },
                    bottomPadding = PaddingValues(bottom = bottomInset)
                )

                NavTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                    videos = uiState.subscriptionVideos,
                    isLoading = uiState.isLoadingFeed,
                    isLoggedIn = session.isLoggedIn,
                    onRefresh = { viewModel.refreshSubscriptions() },
                    onVideoClick = { viewModel.openVideo(it) },
                    onLoginClick = { viewModel.openLoginWebView(true) },
                    bottomPadding = PaddingValues(bottom = bottomInset)
                )

                NavTab.SEARCH -> SearchScreen(
                    query = uiState.searchQuery,
                    results = uiState.searchResults,
                    isSearching = uiState.isSearching,
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    onSearch = { viewModel.executeSearch() },
                    onVideoClick = { viewModel.openVideo(it) },
                    bottomPadding = PaddingValues(bottom = bottomInset)
                )

                NavTab.ACCOUNT -> AccountSettingsScreen(
                    session = session,
                    sponsorBlockEnabled = sponsorBlockEnabled,
                    onToggleSponsorBlock = { viewModel.toggleSponsorBlock() },
                    onSignInClick = { viewModel.openLoginWebView(true) },
                    onSignOutClick = { viewModel.signOut() },
                    bottomPadding = PaddingValues(bottom = bottomInset)
                )
            }

            // Bottom floating stack: Mini-player + M3 Expressive Floating Navigation Pill
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val activeStream = uiState.activeStream
                if (activeStream != null && !uiState.isPlayerExpanded) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setPlayerExpanded(true) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = activeStream.thumbnailUrl,
                                contentDescription = activeStream.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 64.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeStream.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = activeStream.channelName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.playerController.togglePlayPause() }) {
                                Icon(
                                    if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause"
                                )
                            }
                        }
                    }
                }

                // Floating M3 Expressive Navigation Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FloatingNavItem(
                            icon = Icons.Rounded.Home,
                            label = "Home",
                            selected = uiState.selectedTab == NavTab.HOME,
                            onClick = { viewModel.selectTab(NavTab.HOME) }
                        )
                        FloatingNavItem(
                            icon = Icons.Rounded.Subscriptions,
                            label = "Subs",
                            selected = uiState.selectedTab == NavTab.SUBSCRIPTIONS,
                            onClick = { viewModel.selectTab(NavTab.SUBSCRIPTIONS) }
                        )
                        FloatingNavItem(
                            icon = Icons.Rounded.Search,
                            label = "Search",
                            selected = uiState.selectedTab == NavTab.SEARCH,
                            onClick = { viewModel.selectTab(NavTab.SEARCH) }
                        )
                        FloatingNavItem(
                            icon = Icons.Rounded.AccountCircle,
                            label = "You",
                            selected = uiState.selectedTab == NavTab.ACCOUNT,
                            onClick = { viewModel.selectTab(NavTab.ACCOUNT) }
                        )
                    }
                }
            }

            // Fullscreen Expandable Player Overlay
            AnimatedVisibility(
                visible = uiState.isPlayerExpanded,
                enter = slideInVertically { it },
                exit = slideOutVertically { it }
            ) {
                PlayerScreen(
                    stream = uiState.activeStream,
                    isLoadingStream = uiState.isLoadingStream,
                    errorMessage = uiState.errorMessage,
                    sponsorBlockEnabled = sponsorBlockEnabled,
                    playerController = viewModel.playerController,
                    onCollapse = { viewModel.setPlayerExpanded(false) },
                    onSelectRelated = { viewModel.openVideo(it) },
                    onToggleSponsorBlock = { viewModel.toggleSponsorBlock() }
                )
            }
        }
    }
}

@Composable
private fun FloatingNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (selected) 16.dp else 12.dp,
                vertical = 10.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selected) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
