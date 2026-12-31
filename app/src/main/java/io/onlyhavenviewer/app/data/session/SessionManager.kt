package io.onlyhavenviewer.app.data.session

import io.onlyhavenviewer.app.data.local.FavoritesRepository
import io.onlyhavenviewer.app.data.local.SettingsRepository
import io.onlyhavenviewer.app.data.model.SessionState
import io.onlyhavenviewer.app.data.model.SyncSummary
import io.onlyhavenviewer.app.data.network.CookieBridge
import io.onlyhavenviewer.app.data.source.OhvParsedSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * Tracks WebView authentication cookies, Cloudflare clearance state and account favorite sync.
 */
class SessionManager(
    private val cookieBridge: CookieBridge,
    private val settingsRepository: SettingsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val source: OhvParsedSource
) {
    private val _sessionState = MutableStateFlow(SessionState())
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    suspend fun refreshStatus() {
        val settings = settingsRepository.getSnapshot()
        val (savedLoggedIn, accountName, lastSync) = settingsRepository.sessionMetaFlow.first()
        val cookieCount = cookieBridge.countCookiesFor(settings.baseUrl)
        val hasCf = cookieBridge.hasCloudflareClearance(settings.baseUrl)
        val hasAuth = cookieBridge.hasLikelyAuthCookie(settings.baseUrl)
        val loggedIn = savedLoggedIn || hasAuth

        _sessionState.value = SessionState(
            isLoggedIn = loggedIn,
            accountName = accountName,
            cookieCount = cookieCount,
            hasCloudflareClearance = hasCf,
            userAgent = settings.customUserAgent,
            lastSyncEpochMs = lastSync
        )
    }

    /** Called by the WebView login dialog (Block 5) when cookies or verification finish. */
    suspend fun onWebViewSessionCaptured(
        userAgent: String,
        accountHint: String = "",
        markLoggedIn: Boolean = true
    ) {
        cookieBridge.flush()
        if (userAgent.isNotBlank()) {
            settingsRepository.setCustomUserAgent(userAgent)
        }
        val settings = settingsRepository.getSnapshot()
        val hasCf = cookieBridge.hasCloudflareClearance(settings.baseUrl)
        val hasAuth = cookieBridge.hasLikelyAuthCookie(settings.baseUrl)
        val resolvedLoggedIn = markLoggedIn && (hasAuth || cookieBridge.countCookiesFor(settings.baseUrl) > 0)

        settingsRepository.updateSessionMeta(
            isLoggedIn = resolvedLoggedIn,
            accountName = accountHint.ifBlank { _sessionState.value.accountName },
            lastSyncMs = 0L
        )
        _sessionState.update {
            it.copy(
                isLoggedIn = resolvedLoggedIn,
                accountName = accountHint.ifBlank { it.accountName },
                cookieCount = cookieBridge.countCookiesFor(settings.baseUrl),
                hasCloudflareClearance = hasCf,
                userAgent = userAgent.ifBlank { it.userAgent },
                lastSyncError = null
            )
        }
    }

    suspend fun syncAccountFavorites(): Result<SyncSummary> = runCatching {
        val profiles = source.fetchAccountFavoriteProfiles()
        val newProfiles = favoritesRepository.mergeRemoteProfiles(profiles)

        val posts = runCatching { source.fetchAccountFavoritePosts() }.getOrDefault(emptyList())
        val newPosts = favoritesRepository.mergeRemotePosts(posts)

        val now = System.currentTimeMillis()
        settingsRepository.updateSessionMeta(
            isLoggedIn = true,
            accountName = _sessionState.value.accountName,
            lastSyncMs = now
        )
        _sessionState.update {
            it.copy(
                isLoggedIn = true,
                lastSyncEpochMs = now,
                lastSyncError = null
            )
        }
        SyncSummary(
            profilesFetched = profiles.size,
            newProfilesAdded = newProfiles,
            postsFetched = posts.size,
            newPostsAdded = newPosts,
            syncedAtEpochMs = now
        )
    }.onFailure { err ->
        _sessionState.update { it.copy(lastSyncError = err.message) }
    }

    suspend fun logout() {
        cookieBridge.clearAll()
        settingsRepository.updateSessionMeta(isLoggedIn = false, accountName = "", lastSyncMs = 0L)
        _sessionState.value = SessionState()
    }
}
