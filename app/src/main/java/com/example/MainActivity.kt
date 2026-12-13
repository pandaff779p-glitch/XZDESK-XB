package com.example

import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Games
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Games
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.GamepadState
import com.example.data.model.StreamingSessionState
import com.example.data.model.XboxGame
import com.example.ui.AuthUiState
import com.example.ui.DataUiState
import com.example.ui.XboxAppViewModel
import com.example.ui.components.MicrosoftOAuthWebViewDialog
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.ClipLabScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.RemotePlayScreen
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XboxNeon
import com.example.ui.theme.XLinkTheme
import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable data object Hub : AppRoute
    @Serializable data object Library : AppRoute
    @Serializable data object Clips : AppRoute
    @Serializable data object Account : AppRoute
    @Serializable data object RemoteStream : AppRoute
}

private data class NavTab(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private val viewModel: XboxAppViewModel by viewModels()
    private var physicalGamepadState = GamepadState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            XLinkTheme {
                XLinkAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isGamepad = (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (isGamepad && viewModel.streamingState.value is StreamingSessionState.Connected) {
            val bit = when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_A -> GamepadState.BTN_A
                KeyEvent.KEYCODE_BUTTON_B -> GamepadState.BTN_B
                KeyEvent.KEYCODE_BUTTON_X -> GamepadState.BTN_X
                KeyEvent.KEYCODE_BUTTON_Y -> GamepadState.BTN_Y
                KeyEvent.KEYCODE_BUTTON_L1 -> GamepadState.BTN_LB
                KeyEvent.KEYCODE_BUTTON_R1 -> GamepadState.BTN_RB
                KeyEvent.KEYCODE_BUTTON_THUMBL -> GamepadState.BTN_LS
                KeyEvent.KEYCODE_BUTTON_THUMBR -> GamepadState.BTN_RS
                KeyEvent.KEYCODE_BUTTON_START -> GamepadState.BTN_MENU
                KeyEvent.KEYCODE_BUTTON_SELECT -> GamepadState.BTN_VIEW
                KeyEvent.KEYCODE_BUTTON_MODE -> GamepadState.BTN_NEXUS
                KeyEvent.KEYCODE_DPAD_UP -> GamepadState.BTN_DPAD_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> GamepadState.BTN_DPAD_DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> GamepadState.BTN_DPAD_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> GamepadState.BTN_DPAD_RIGHT
                else -> 0
            }
            if (bit != 0) {
                val pressed = event.action == KeyEvent.ACTION_DOWN
                val nextMask = if (pressed) {
                    physicalGamepadState.buttonsMask or bit
                } else {
                    physicalGamepadState.buttonsMask and bit.inv()
                }
                physicalGamepadState = physicalGamepadState.copy(buttonsMask = nextMask)
                viewModel.updateGamepadState(physicalGamepadState)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        val isJoystick = (ev.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (isJoystick && ev.action == MotionEvent.ACTION_MOVE &&
            viewModel.streamingState.value is StreamingSessionState.Connected
        ) {
            val lx = deadzone(ev.getAxisValue(MotionEvent.AXIS_X))
            val ly = deadzone(ev.getAxisValue(MotionEvent.AXIS_Y))
            val rx = deadzone(ev.getAxisValue(MotionEvent.AXIS_Z))
            val ry = deadzone(ev.getAxisValue(MotionEvent.AXIS_RZ))
            val lt = ev.getAxisValue(MotionEvent.AXIS_LTRIGGER).coerceIn(0f, 1f)
            val rt = ev.getAxisValue(MotionEvent.AXIS_RTRIGGER).coerceIn(0f, 1f)
            val hatX = ev.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = ev.getAxisValue(MotionEvent.AXIS_HAT_Y)

            var mask = physicalGamepadState.buttonsMask and (
                GamepadState.BTN_DPAD_LEFT or
                    GamepadState.BTN_DPAD_RIGHT or
                    GamepadState.BTN_DPAD_UP or
                    GamepadState.BTN_DPAD_DOWN
                ).inv()
            if (hatX < -0.5f) mask = mask or GamepadState.BTN_DPAD_LEFT
            if (hatX > 0.5f) mask = mask or GamepadState.BTN_DPAD_RIGHT
            if (hatY < -0.5f) mask = mask or GamepadState.BTN_DPAD_UP
            if (hatY > 0.5f) mask = mask or GamepadState.BTN_DPAD_DOWN

            physicalGamepadState = physicalGamepadState.copy(
                buttonsMask = mask,
                leftTrigger = lt,
                rightTrigger = rt,
                leftThumbX = lx,
                leftThumbY = ly,
                rightThumbX = rx,
                rightThumbY = ry
            )
            viewModel.updateGamepadState(physicalGamepadState)
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun deadzone(value: Float, threshold: Float = 0.08f): Float {
        return if (kotlin.math.abs(value) < threshold) 0f else value.coerceIn(-1f, 1f)
    }
}

@Composable
private fun XLinkAppRoot(viewModel: XboxAppViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val catalogState by viewModel.catalogState.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val installedState by viewModel.installedState.collectAsStateWithLifecycle()
    val consolesState by viewModel.consolesState.collectAsStateWithLifecycle()
    val streamingState by viewModel.streamingState.collectAsStateWithLifecycle()
    val streamTelemetry by viewModel.streamTelemetry.collectAsStateWithLifecycle()
    val clipState by viewModel.clipState.collectAsStateWithLifecycle()
    val selectedVideoUri by viewModel.selectedVideoUri.collectAsStateWithLifecycle()
    val controllerSettings by viewModel.controllerSettings.collectAsStateWithLifecycle()
    val customClientId by viewModel.customClientId.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var showOAuthWebView by remember { mutableStateOf(false) }
    var selectedGameForSheet by remember { mutableStateOf<XboxGame?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    // Automatically navigate to full-screen RemoteStream when streaming session starts
    LaunchedEffect(streamingState) {
        if (streamingState !is StreamingSessionState.Idle &&
            currentDest?.hasRoute<AppRoute.RemoteStream>() != true
        ) {
            navController.navigate(AppRoute.RemoteStream)
        }
    }

    val tabs = remember {
        listOf(
            NavTab(AppRoute.Hub, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_hub"),
            NavTab(AppRoute.Library, R.string.nav_library, Icons.Filled.Games, Icons.Outlined.Games, "nav_library"),
            NavTab(AppRoute.Clips, R.string.nav_clips, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_clips"),
            NavTab(AppRoute.Account, R.string.nav_account, Icons.Filled.Person, Icons.Outlined.Person, "nav_account")
        )
    }

    val isStreamingRoute = currentDest?.hasRoute<AppRoute.RemoteStream>() == true

    fun navigateToTab(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp && !isStreamingRoute

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = if (isStreamingRoute) WindowInsets(0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isStreamingRoute && !useNavRail) {
                    NavigationBar(
                        containerColor = CarbonSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = XboxNeon,
                                    selectedTextColor = XboxNeon,
                                    indicatorColor = XboxNeon.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = CarbonSurface) {
                        tabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = XboxNeon,
                                    selectedTextColor = XboxNeon,
                                    indicatorColor = XboxNeon.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Hub
                    ) {
                        composable<AppRoute.Hub> {
                            HubScreen(
                                authState = authState,
                                consolesState = consolesState,
                                catalogState = catalogState,
                                libraryState = libraryState,
                                onConnectMicrosoftClick = { showOAuthWebView = true },
                                onRemotePlayConsole = { console -> viewModel.startRemotePlayConsole(console) },
                                onWakeConsole = { console -> viewModel.wakeConsole(console) },
                                onGameClick = { game -> selectedGameForSheet = game },
                                onRefreshClick = {
                                    viewModel.loadGamePassCatalog()
                                    viewModel.refreshAllAuthenticatedData()
                                },
                                onSeeAllGamesClick = { navigateToTab(AppRoute.Library) }
                            )
                        }

                        composable<AppRoute.Library> {
                            val consoles = (consolesState as? DataUiState.Success)?.data.orEmpty()
                            LibraryScreen(
                                catalogState = catalogState,
                                libraryState = libraryState,
                                installedState = installedState,
                                consoles = consoles,
                                isSignedIn = authState is AuthUiState.Authenticated,
                                selectedGame = selectedGameForSheet,
                                onSelectGame = { selectedGameForSheet = it },
                                onLaunchCloud = { game -> viewModel.startCloudGame(game) },
                                onLaunchRemotePlay = { console -> viewModel.startRemotePlayConsole(console) },
                                onRetryCatalog = { viewModel.loadGamePassCatalog() },
                                onGoToAccount = { navigateToTab(AppRoute.Account) }
                            )
                        }

                        composable<AppRoute.Clips> {
                            ClipLabScreen(
                                selectedVideoUri = selectedVideoUri,
                                clipState = clipState,
                                onVideoPicked = { uri -> viewModel.selectVideoForAnalysis(uri) },
                                onAnalyzeClick = { prompt -> viewModel.analyzeSelectedVideo(prompt) }
                            )
                        }

                        composable<AppRoute.Account> {
                            AccountScreen(
                                authState = authState,
                                controllerSettings = controllerSettings,
                                customClientId = customClientId,
                                onStartInteractiveOAuth = { showOAuthWebView = true },
                                onStartDeviceCode = { viewModel.startDeviceCodeLogin() },
                                onCancelDeviceCode = { viewModel.cancelDeviceCodeLogin() },
                                onRefreshSession = { viewModel.refreshAllAuthenticatedData() },
                                onSignOut = { viewModel.signOut() },
                                onSaveClientId = { id -> viewModel.updateCustomClientId(id) },
                                onUpdateSettings = { opacity, haptics, hud, virtualPad ->
                                    viewModel.updateControllerSettings(opacity, haptics, hud, virtualPad)
                                }
                            )
                        }

                        composable<AppRoute.RemoteStream> {
                            RemotePlayScreen(
                                streamingState = streamingState,
                                telemetry = streamTelemetry,
                                controllerSettings = controllerSettings,
                                onAttachRenderer = { renderer -> viewModel.attachVideoRenderer(renderer) },
                                onDetachRenderer = { renderer -> viewModel.detachVideoRenderer(renderer) },
                                onGamepadStateChanged = { state -> viewModel.updateGamepadState(state) },
                                onToggleVirtualPad = {
                                    viewModel.updateControllerSettings(
                                        virtualPad = !controllerSettings.showVirtualPad
                                    )
                                },
                                onUpdateSettings = { opacity, haptics, hud ->
                                    viewModel.updateControllerSettings(
                                        opacity = opacity,
                                        haptics = haptics,
                                        hud = hud
                                    )
                                },
                                onExitStream = {
                                    viewModel.stopStreaming()
                                    navController.popBackStack()
                                }
                            )
                        }
                    }

                    // Show GameDetailSheet from Hub as well when a game tile is tapped
                    if (currentDest?.hasRoute<AppRoute.Hub>() == true && selectedGameForSheet != null) {
                        val consoles = (consolesState as? DataUiState.Success)?.data.orEmpty()
                        com.example.ui.screens.GameDetailSheet(
                            game = selectedGameForSheet!!,
                            consoles = consoles,
                            onDismiss = { selectedGameForSheet = null },
                            onLaunchCloud = { viewModel.startCloudGame(selectedGameForSheet!!) },
                            onLaunchRemotePlay = { console -> viewModel.startRemotePlayConsole(console) }
                        )
                    }
                }
            }
        }
    }

    if (showOAuthWebView) {
        MicrosoftOAuthWebViewDialog(
            authorizeUrl = viewModel.authRepository.buildAuthorizeUrl(),
            onAuthCodeReceived = { code ->
                showOAuthWebView = false
                viewModel.completeInteractiveOAuthCode(code)
            },
            onAuthError = { err ->
                showOAuthWebView = false
                viewModel.reportAuthError(err)
            },
            onDismiss = { showOAuthWebView = false }
        )
    }
}
