package com.example.data.model

data class XboxAuthTokens(
    val msaAccessToken: String,
    val msaRefreshToken: String,
    val xblUserToken: String,
    val userHash: String,
    val xuid: String,
    val xstsXboxLiveToken: String,
    val xstsGssvToken: String,
    val xstsExpiresAtMs: Long,
    val xhomeGsToken: String = "",
    val xhomeBaseUrl: String = "https://xhome.gssv-play-prod.xboxlive.com",
    val xcloudGsToken: String = "",
    val xcloudBaseUrl: String = "https://xgpuweb.gssv-play-prod.xboxlive.com",
    val market: String = "US",
    val clientId: String = DEFAULT_XBOX_CLIENT_ID
) {
    val isAuthenticated: Boolean
        get() = xstsXboxLiveToken.isNotBlank() && userHash.isNotBlank()

    companion object {
        const val DEFAULT_XBOX_CLIENT_ID = "0000000048183522"
    }
}

data class DeviceCodeSession(
    val userCode: String,
    val deviceCode: String,
    val verificationUri: String,
    val expiresInSeconds: Int,
    val intervalSeconds: Int,
    val message: String
)

enum class SubscriptionTier {
    UNKNOWN,
    FREE,
    GAME_PASS_CORE,
    GAME_PASS_STANDARD,
    GAME_PASS_ULTIMATE
}

data class GamePassSubscriptionStatus(
    val tier: SubscriptionTier = SubscriptionTier.UNKNOWN,
    val label: String = "Not Connected",
    val cloudStreamingEnabled: Boolean = false,
    val remotePlayEnabled: Boolean = false,
    val entitlementDetails: String = ""
)

data class XboxUserProfile(
    val xuid: String,
    val gamertag: String,
    val displayName: String,
    val gamerscore: String,
    val avatarUrl: String,
    val accountTier: String,
    val tenureLevel: String,
    val subscription: GamePassSubscriptionStatus = GamePassSubscriptionStatus()
)

enum class ConsolePowerState {
    ON,
    CONNECTED_STANDBY,
    OFF,
    UNKNOWN
}

data class XboxConsole(
    val serverId: String,
    val deviceName: String,
    val consoleType: String,
    val powerState: ConsolePowerState,
    val outOfHomeWarning: Boolean = false,
    val wirelessWarning: Boolean = false,
    val locale: String = "en-US"
)

enum class GameSource {
    GAME_PASS_CATALOG,
    OWNED_RECENT,
    CONSOLE_INSTALLED
}

data class XboxGame(
    val productId: String,
    val titleId: String = "",
    val title: String,
    val publisher: String,
    val description: String,
    val boxArtUrl: String,
    val heroArtUrl: String,
    val categories: List<String> = emptyList(),
    val isGamePass: Boolean = false,
    val isCloudPlayable: Boolean = false,
    val isConsoleInstalled: Boolean = false,
    val lastPlayedIso: String = "",
    val currentAchievements: Int = 0,
    val totalAchievements: Int = 0,
    val currentGamerscore: Int = 0,
    val totalGamerscore: Int = 0,
    val source: GameSource = GameSource.GAME_PASS_CATALOG
)

enum class StreamTargetMode {
    REMOTE_PLAY_CONSOLE,
    CLOUD_GAMING
}

sealed interface StreamingSessionState {
    data object Idle : StreamingSessionState
    data class Provisioning(val statusMessage: String) : StreamingSessionState
    data class NegotiatingWebRtc(val statusMessage: String) : StreamingSessionState
    data class Connected(
        val sessionId: String,
        val targetName: String,
        val mode: StreamTargetMode
    ) : StreamingSessionState
    data class Error(val message: String) : StreamingSessionState
}

data class StreamTelemetry(
    val fps: Int = 0,
    val targetFps: Int = 60,
    val rttMs: Int = 0,
    val jitterMs: Double = 0.0,
    val bitrateMbps: Double = 0.0,
    val packetsLost: Int = 0,
    val resolution: String = "1920x1080",
    val codec: String = "H264",
    val inputHz: Int = 125,
    val dataChannelOpen: Boolean = false
)

data class GamepadState(
    val buttonsMask: Int = 0,
    val leftTrigger: Float = 0f,
    val rightTrigger: Float = 0f,
    val leftThumbX: Float = 0f,
    val leftThumbY: Float = 0f,
    val rightThumbX: Float = 0f,
    val rightThumbY: Float = 0f
) {
    companion object {
        const val BTN_MENU = 1 shl 2
        const val BTN_VIEW = 1 shl 3
        const val BTN_A = 1 shl 4
        const val BTN_B = 1 shl 5
        const val BTN_X = 1 shl 6
        const val BTN_Y = 1 shl 7
        const val BTN_DPAD_UP = 1 shl 8
        const val BTN_DPAD_DOWN = 1 shl 9
        const val BTN_DPAD_LEFT = 1 shl 10
        const val BTN_DPAD_RIGHT = 1 shl 11
        const val BTN_LB = 1 shl 12
        const val BTN_RB = 1 shl 13
        const val BTN_LS = 1 shl 14
        const val BTN_RS = 1 shl 15
        const val BTN_NEXUS = 1 shl 0
    }
}

data class ClipKeyMoment(
    val timestamp: String,
    val title: String,
    val description: String,
    val category: String
)

data class ClipAnalysisResult(
    val gameDetected: String,
    val overallRating: String,
    val summary: String,
    val tacticalStrengths: List<String>,
    val improvementTips: List<String>,
    val keyMoments: List<ClipKeyMoment>
)
