package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GameplayVideoAnalyzer
import com.example.data.auth.SecureTokenStore
import com.example.data.auth.XboxAuthRepository
import com.example.data.model.ClipAnalysisResult
import com.example.data.model.DeviceCodeSession
import com.example.data.model.GamepadState
import com.example.data.model.StreamTargetMode
import com.example.data.model.StreamTelemetry
import com.example.data.model.StreamingSessionState
import com.example.data.model.XboxAuthTokens
import com.example.data.model.XboxConsole
import com.example.data.model.XboxGame
import com.example.data.model.XboxUserProfile
import com.example.data.xbox.XboxCatalogAndLibraryRepository
import com.example.streaming.XboxWebRtcClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.webrtc.SurfaceViewRenderer
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "XboxAppViewModel"
private val Context.settingsDataStore by preferencesDataStore(name = "xlink_settings")

sealed interface AuthUiState {
    data object SignedOut : AuthUiState
    data class Loading(val statusMessage: String) : AuthUiState
    data class DeviceCodePending(val session: DeviceCodeSession) : AuthUiState
    data class Authenticated(val profile: XboxUserProfile, val tokens: XboxAuthTokens) : AuthUiState
    data class Error(val message: String) : AuthUiState
}

sealed interface DataUiState<out T> {
    data object Idle : DataUiState<Nothing>
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface ClipAnalysisUiState {
    data object Idle : ClipAnalysisUiState
    data object Analyzing : ClipAnalysisUiState
    data class Success(val result: ClipAnalysisResult) : ClipAnalysisUiState
    data class Error(val message: String) : ClipAnalysisUiState
}

data class ControllerSettings(
    val overlayOpacity: Float = 0.78f,
    val hapticsEnabled: Boolean = true,
    val showTelemetryHud: Boolean = true,
    val showVirtualPad: Boolean = true
)

class XboxAppViewModel(application: Application) : AndroidViewModel(application) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val tokenStore by lazy { SecureTokenStore(application) }
    val authRepository by lazy { XboxAuthRepository(httpClient, tokenStore) }
    private val xboxRepository by lazy { XboxCatalogAndLibraryRepository(httpClient, authRepository) }
    private val webRtcClient by lazy { XboxWebRtcClient(application, httpClient) }
    private val videoAnalyzer by lazy { GameplayVideoAnalyzer(application) }

    private val _authState = MutableStateFlow<AuthUiState>(AuthUiState.SignedOut)
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _catalogState = MutableStateFlow<DataUiState<List<XboxGame>>>(DataUiState.Idle)
    val catalogState: StateFlow<DataUiState<List<XboxGame>>> = _catalogState.asStateFlow()

    private val _libraryState = MutableStateFlow<DataUiState<List<XboxGame>>>(DataUiState.Idle)
    val libraryState: StateFlow<DataUiState<List<XboxGame>>> = _libraryState.asStateFlow()

    private val _installedState = MutableStateFlow<DataUiState<List<XboxGame>>>(DataUiState.Idle)
    val installedState: StateFlow<DataUiState<List<XboxGame>>> = _installedState.asStateFlow()

    private val _consolesState = MutableStateFlow<DataUiState<List<XboxConsole>>>(DataUiState.Idle)
    val consolesState: StateFlow<DataUiState<List<XboxConsole>>> = _consolesState.asStateFlow()

    private val _clipState = MutableStateFlow<ClipAnalysisUiState>(ClipAnalysisUiState.Idle)
    val clipState: StateFlow<ClipAnalysisUiState> = _clipState.asStateFlow()

    private val _selectedVideoUri = MutableStateFlow<Uri?>(null)
    val selectedVideoUri: StateFlow<Uri?> = _selectedVideoUri.asStateFlow()

    private val _controllerSettings = MutableStateFlow(ControllerSettings())
    val controllerSettings: StateFlow<ControllerSettings> = _controllerSettings.asStateFlow()

    private val _customClientId = MutableStateFlow(authRepository.getActiveClientId())
    val customClientId: StateFlow<String> = _customClientId.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val streamingState: StateFlow<StreamingSessionState> = webRtcClient.sessionState
    val streamTelemetry: StateFlow<StreamTelemetry> = webRtcClient.telemetry

    private var deviceCodePollJob: Job? = null

    private object PrefKeys {
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val TELEMETRY_HUD = booleanPreferencesKey("telemetry_hud")
        val VIRTUAL_PAD = booleanPreferencesKey("virtual_pad")
    }

    init {
        observeSettings()
        restoreSession()
        loadGamePassCatalog()
    }

    private fun observeSettings() {
        viewModelScope.launch {
            getApplication<Application>().settingsDataStore.data
                .map { prefs ->
                    ControllerSettings(
                        overlayOpacity = prefs[PrefKeys.OVERLAY_OPACITY] ?: 0.78f,
                        hapticsEnabled = prefs[PrefKeys.HAPTICS_ENABLED] ?: true,
                        showTelemetryHud = prefs[PrefKeys.TELEMETRY_HUD] ?: true,
                        showVirtualPad = prefs[PrefKeys.VIRTUAL_PAD] ?: true
                    )
                }
                .collect { _controllerSettings.value = it }
        }
    }

    private fun restoreSession() {
        val saved = authRepository.getSavedTokens()
        if (saved == null || !saved.isAuthenticated) {
            _authState.value = AuthUiState.SignedOut
            return
        }
        viewModelScope.launch {
            _authState.value = AuthUiState.Loading("Restoring Xbox Live session...")
            try {
                val refreshed = authRepository.refreshTokensIfNeeded()
                loadAuthenticatedUserData(refreshed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Saved session expired or invalid", e)
                _authState.value = AuthUiState.SignedOut
            }
        }
    }

    fun updateCustomClientId(clientId: String) {
        authRepository.saveCustomClientId(clientId)
        _customClientId.value = authRepository.getActiveClientId()
    }

    fun completeInteractiveOAuthCode(code: String) {
        viewModelScope.launch {
            _authState.value = AuthUiState.Loading("Exchanging Microsoft OAuth2 code for Xbox Live XSTS tokens...")
            try {
                val tokens = authRepository.exchangeAuthCodeAndAuthenticate(code)
                loadAuthenticatedUserData(tokens)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "OAuth exchange failed", e)
                _authState.value = AuthUiState.Error(
                    e.localizedMessage ?: "Microsoft Xbox Live authentication failed."
                )
            }
        }
    }

    fun startDeviceCodeLogin() {
        deviceCodePollJob?.cancel()
        deviceCodePollJob = viewModelScope.launch {
            _authState.value = AuthUiState.Loading("Requesting Microsoft verification code...")
            try {
                val session = authRepository.requestDeviceCode()
                _authState.value = AuthUiState.DeviceCodePending(session)
                val tokens = authRepository.pollDeviceCodeAndAuthenticate(session)
                loadAuthenticatedUserData(tokens)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Device code sign-in failed", e)
                _authState.value = AuthUiState.Error(
                    e.localizedMessage ?: "Device code sign-in failed."
                )
            }
        }
    }

    fun cancelDeviceCodeLogin() {
        deviceCodePollJob?.cancel()
        deviceCodePollJob = null
        _authState.value = AuthUiState.SignedOut
    }

    fun reportAuthError(message: String) {
        deviceCodePollJob?.cancel()
        deviceCodePollJob = null
        _authState.value = AuthUiState.Error(message)
        _statusBanner.value = message
    }

    fun signOut() {
        deviceCodePollJob?.cancel()
        webRtcClient.stopSession()
        authRepository.signOut()
        _authState.value = AuthUiState.SignedOut
        _libraryState.value = DataUiState.Idle
        _consolesState.value = DataUiState.Idle
        _installedState.value = DataUiState.Idle
    }

    fun refreshAllAuthenticatedData() {
        val current = (_authState.value as? AuthUiState.Authenticated)?.tokens
            ?: authRepository.getSavedTokens()
            ?: return
        viewModelScope.launch {
            try {
                val refreshed = authRepository.refreshTokensIfNeeded(force = false)
                loadAuthenticatedUserData(refreshed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Refresh failed", e)
                _statusBanner.value = e.localizedMessage ?: "Failed to refresh Xbox Live data."
            }
        }
    }

    private suspend fun loadAuthenticatedUserData(tokens: XboxAuthTokens) {
        val profile = xboxRepository.fetchUserProfile(tokens)
        _authState.value = AuthUiState.Authenticated(profile, tokens)
        loadGamePassCatalog(tokens.market)
        loadUserLibrary(tokens)
        loadConsoles(tokens)
    }

    fun loadGamePassCatalog(market: String? = null) {
        val targetMarket = market
            ?: (_authState.value as? AuthUiState.Authenticated)?.tokens?.market
            ?: Locale.getDefault().country.ifBlank { "US" }
        viewModelScope.launch {
            _catalogState.value = DataUiState.Loading
            try {
                val games = xboxRepository.fetchLiveGamePassCatalog(targetMarket)
                _catalogState.value = DataUiState.Success(games)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load Game Pass catalog", e)
                _catalogState.value = DataUiState.Error(
                    e.localizedMessage ?: "Could not load Microsoft Game Pass catalog."
                )
            }
        }
    }

    private fun loadUserLibrary(tokens: XboxAuthTokens) {
        viewModelScope.launch {
            _libraryState.value = DataUiState.Loading
            try {
                val games = xboxRepository.fetchUserTitleHistory(tokens)
                _libraryState.value = DataUiState.Success(games)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load user title history", e)
                _libraryState.value = DataUiState.Error(
                    e.localizedMessage ?: "Failed to load Xbox game history."
                )
            }
        }
    }

    private fun loadConsoles(tokens: XboxAuthTokens) {
        viewModelScope.launch {
            _consolesState.value = DataUiState.Loading
            try {
                val consoles = xboxRepository.fetchRegisteredConsoles(tokens)
                _consolesState.value = DataUiState.Success(consoles)
                consoles.firstOrNull()?.let { primaryConsole ->
                    loadInstalledApps(primaryConsole.serverId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load consoles", e)
                _consolesState.value = DataUiState.Error(
                    e.localizedMessage ?: "Unable to fetch registered Xbox consoles."
                )
            }
        }
    }

    fun loadInstalledApps(consoleId: String) {
        viewModelScope.launch {
            _installedState.value = DataUiState.Loading
            try {
                val games = xboxRepository.fetchConsoleInstalledGames(consoleId)
                _installedState.value = DataUiState.Success(games)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load installed games on console", e)
                _installedState.value = DataUiState.Error(
                    e.localizedMessage ?: "Could not fetch installed console games."
                )
            }
        }
    }

    fun wakeConsole(console: XboxConsole) {
        viewModelScope.launch {
            try {
                val ok = xboxRepository.wakeUpConsole(console)
                _statusBanner.value = if (ok) {
                    "Wake-up command sent to ${console.deviceName}."
                } else {
                    "Console wake command was rejected. Ensure Instant-On / Remote Features are enabled on Xbox."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Failed to send Wake-Up command."
            }
        }
    }

    fun startRemotePlayConsole(console: XboxConsole) {
        val tokens = (_authState.value as? AuthUiState.Authenticated)?.tokens
            ?: authRepository.getSavedTokens()
        if (tokens == null) {
            _statusBanner.value = "Sign in with your Microsoft account first to connect to your Xbox."
            return
        }
        webRtcClient.startSession(
            tokens = tokens,
            mode = StreamTargetMode.REMOTE_PLAY_CONSOLE,
            targetId = console.serverId,
            targetName = console.deviceName
        )
    }

    fun startCloudGame(game: XboxGame) {
        val tokens = (_authState.value as? AuthUiState.Authenticated)?.tokens
            ?: authRepository.getSavedTokens()
        if (tokens == null) {
            _statusBanner.value = "Sign in with your Microsoft account first to stream."
            return
        }
        if (tokens.xcloudGsToken.isBlank()) {
            // If user has a home console instead of Game Pass Ultimate cloud, start Remote Play on primary console
            val console = (_consolesState.value as? DataUiState.Success)?.data?.firstOrNull()
            if (console != null) {
                startRemotePlayConsole(console)
            } else {
                _statusBanner.value = "Cloud Play requires Game Pass Ultimate, or pair an Xbox console for Remote Play."
            }
            return
        }
        webRtcClient.startSession(
            tokens = tokens,
            mode = StreamTargetMode.CLOUD_GAMING,
            targetId = game.productId,
            targetName = game.title
        )
    }

    fun stopStreaming() {
        webRtcClient.stopSession()
    }

    fun attachVideoRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient.initRenderer(renderer)
    }

    fun detachVideoRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient.detachRenderer(renderer)
    }

    fun updateGamepadState(state: GamepadState) {
        webRtcClient.updateGamepadState(state)
    }

    fun updateControllerSettings(
        opacity: Float? = null,
        haptics: Boolean? = null,
        hud: Boolean? = null,
        virtualPad: Boolean? = null
    ) {
        viewModelScope.launch {
            getApplication<Application>().settingsDataStore.edit { prefs ->
                opacity?.let { prefs[PrefKeys.OVERLAY_OPACITY] = it }
                haptics?.let { prefs[PrefKeys.HAPTICS_ENABLED] = it }
                hud?.let { prefs[PrefKeys.TELEMETRY_HUD] = it }
                virtualPad?.let { prefs[PrefKeys.VIRTUAL_PAD] = it }
            }
        }
    }

    fun selectVideoForAnalysis(uri: Uri) {
        _selectedVideoUri.value = uri
        _clipState.value = ClipAnalysisUiState.Idle
    }

    fun analyzeSelectedVideo(focusQuestion: String) {
        val uri = _selectedVideoUri.value ?: return
        viewModelScope.launch {
            _clipState.value = ClipAnalysisUiState.Analyzing
            try {
                val result = videoAnalyzer.analyzeGameplayVideo(uri, focusQuestion)
                _clipState.value = ClipAnalysisUiState.Success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini 4 Neon video analysis failed", e)
                _clipState.value = ClipAnalysisUiState.Error(
                    e.localizedMessage ?: "Gameplay video analysis failed."
                )
            }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    override fun onCleared() {
        super.onCleared()
        webRtcClient.release()
    }
}
