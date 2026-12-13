package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.GamepadState
import com.example.data.model.StreamTelemetry
import com.example.data.model.StreamingSessionState
import com.example.streaming.VirtualXboxControllerOverlay
import com.example.ui.ControllerSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XboxNeon
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RemotePlayScreen(
    streamingState: StreamingSessionState,
    telemetry: StreamTelemetry,
    controllerSettings: ControllerSettings,
    onAttachRenderer: (SurfaceViewRenderer) -> Unit,
    onDetachRenderer: (SurfaceViewRenderer) -> Unit,
    onGamepadStateChanged: (GamepadState) -> Unit,
    onToggleVirtualPad: () -> Unit,
    onUpdateSettings: (opacity: Float?, haptics: Boolean?, hud: Boolean?) -> Unit,
    onExitStream: () -> Unit
) {
    val context = LocalContext.current
    var showQuickSettings by remember { mutableStateOf(false) }

    // Switch to landscape for authentic 16:9 60 FPS Xbox Remote Play
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = prevOrientation
        }
    }

    BackHandler {
        if (showQuickSettings) {
            showQuickSettings = false
        } else {
            onExitStream()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Hardware-accelerated 60 FPS WebRTC SurfaceViewRenderer
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceViewRenderer(ctx).apply {
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                    onAttachRenderer(this)
                }
            },
            onRelease = { renderer ->
                onDetachRenderer(renderer)
            }
        )

        // Zero-Delay Multi-Touch Virtual Xbox Controller Overlay
        if (controllerSettings.showVirtualPad && streamingState is StreamingSessionState.Connected) {
            VirtualXboxControllerOverlay(
                opacity = controllerSettings.overlayOpacity,
                hapticsEnabled = controllerSettings.hapticsEnabled,
                onStateChanged = onGamepadStateChanged,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Floating Telemetry & Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (controllerSettings.showTelemetryHud) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.border(1.dp, CarbonBorder, RoundedCornerShape(50))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val fpsText = if (telemetry.fps > 0) "${telemetry.fps} FPS" else "${telemetry.targetFps} FPS TARGET"
                        Text(
                            text = fpsText,
                            style = MaterialTheme.typography.labelMedium,
                            color = XboxNeon
                        )
                        Text(
                            text = "${telemetry.rttMs} ms",
                            style = MaterialTheme.typography.labelMedium,
                            color = TelemetryCyan
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f Mbps", telemetry.bitrateMbps),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${telemetry.resolution} • ${telemetry.inputHz}Hz",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.border(1.dp, CarbonBorder, RoundedCornerShape(50))
                ) {
                    IconButton(
                        onClick = { showQuickSettings = !showQuickSettings },
                        modifier = Modifier.testTag("stream_quick_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Stream controls settings",
                            tint = if (showQuickSettings) XboxNeon else Color.White
                        )
                    }
                }

                Surface(
                    color = ObsidianBg.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.border(1.dp, CarbonBorder, RoundedCornerShape(50))
                ) {
                    IconButton(
                        onClick = onToggleVirtualPad,
                        modifier = Modifier.testTag("stream_toggle_pad_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Gamepad,
                            contentDescription = "Toggle on-screen controller",
                            tint = if (controllerSettings.showVirtualPad) XboxNeon else TextSecondary
                        )
                    }
                }

                Surface(
                    color = AlertCrimson.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.border(1.dp, AlertCrimson.copy(alpha = 0.6f), RoundedCornerShape(50))
                ) {
                    IconButton(
                        onClick = onExitStream,
                        modifier = Modifier.testTag("stream_exit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Disconnect stream",
                            tint = AlertCrimson
                        )
                    }
                }
            }
        }

        if (showQuickSettings) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.92f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 68.dp, end = 16.dp)
                    .width(290.dp)
                    .border(1.dp, XboxNeon.copy(alpha = 0.45f), MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Stream & Touch Controls", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Pad Opacity", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${(controllerSettings.overlayOpacity * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = XboxNeon
                        )
                    }
                    Slider(
                        value = controllerSettings.overlayOpacity,
                        onValueChange = { onUpdateSettings(it, null, null) },
                        valueRange = 0.25f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = XboxNeon, activeTrackColor = XboxNeon)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Haptic Rumble", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = controllerSettings.hapticsEnabled,
                            onCheckedChange = { onUpdateSettings(null, it, null) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = XboxNeon)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("60 FPS Telemetry HUD", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = controllerSettings.showTelemetryHud,
                            onCheckedChange = { onUpdateSettings(null, null, it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = XboxNeon)
                        )
                    }
                }
            }
        }

        // Provisioning / Negotiating / Error Center Overlay
        when (streamingState) {
            is StreamingSessionState.Provisioning,
            is StreamingSessionState.NegotiatingWebRtc -> {
                val msg = when (streamingState) {
                    is StreamingSessionState.Provisioning -> streamingState.statusMessage
                    is StreamingSessionState.NegotiatingWebRtc -> streamingState.statusMessage
                    else -> ""
                }
                Surface(
                    color = ObsidianBg.copy(alpha = 0.88f),
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .border(1.dp, XboxNeon.copy(alpha = 0.5f), MaterialTheme.shapes.extraLarge)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = XboxNeon,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Button(
                            onClick = onExitStream,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CarbonBorder,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }

            is StreamingSessionState.Error -> {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.94f),
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .border(1.dp, AlertCrimson, MaterialTheme.shapes.extraLarge)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Streaming Connection Error",
                            style = MaterialTheme.typography.titleLarge,
                            color = AlertCrimson
                        )
                        Text(
                            text = streamingState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onExitStream,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = XboxNeon,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier.testTag("stream_error_back_button")
                        ) {
                            Text("Return to Hub")
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}
