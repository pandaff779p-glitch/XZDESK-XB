package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.SubscriptionTier
import com.example.ui.AuthUiState
import com.example.ui.ControllerSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GamePassGold
import com.example.ui.theme.GamePassTeal
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XboxNeon
import kotlin.math.roundToInt

@Composable
fun AccountScreen(
    authState: AuthUiState,
    controllerSettings: ControllerSettings,
    customClientId: String,
    onStartInteractiveOAuth: () -> Unit,
    onStartDeviceCode: () -> Unit,
    onCancelDeviceCode: () -> Unit,
    onRefreshSession: () -> Unit,
    onSignOut: () -> Unit,
    onSaveClientId: (String) -> Unit,
    onUpdateSettings: (opacity: Float?, haptics: Boolean?, hud: Boolean?, virtualPad: Boolean?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAdvancedClientId by remember { mutableStateOf(false) }
    var clientIdInput by remember(customClientId) { mutableStateOf(customClientId) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Xbox Account & Controls",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // Authentication / Profile Section
        item {
            when (authState) {
                is AuthUiState.Authenticated -> {
                    val profile = authState.profile
                    val tokens = authState.tokens
                    Surface(
                        color = CarbonElevated,
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, XboxNeon.copy(alpha = 0.45f), MaterialTheme.shapes.extraLarge)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (profile.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = profile.avatarUrl,
                                        contentDescription = profile.gamertag,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .border(2.dp, XboxNeon, CircleShape)
                                    )
                                } else {
                                    Surface(
                                        modifier = Modifier.size(64.dp),
                                        shape = CircleShape,
                                        color = XboxNeon.copy(alpha = 0.18f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SportsEsports,
                                            contentDescription = null,
                                            tint = XboxNeon,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.gamertag,
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Text(
                                        text = "Gamerscore ${profile.gamerscore} G • XUID ${profile.xuid.take(8)}...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = XboxNeon
                                    )
                                    Text(
                                        text = "Tier: ${profile.accountTier} • Tenure: ${profile.tenureLevel} yrs",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }

                            val subColor = when (profile.subscription.tier) {
                                SubscriptionTier.GAME_PASS_ULTIMATE -> GamePassTeal
                                SubscriptionTier.GAME_PASS_CORE -> GamePassGold
                                else -> TextSecondary
                            }
                            Surface(
                                color = subColor.copy(alpha = 0.15f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = profile.subscription.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = subColor
                                    )
                                    Text(
                                        text = profile.subscription.entitlementDetails,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }

                            // Live Token Diagnostics
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(
                                    label = "XSTS",
                                    active = tokens.xstsXboxLiveToken.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(
                                    label = "xHome",
                                    active = tokens.xhomeGsToken.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(
                                    label = "xCloud",
                                    active = tokens.xcloudGsToken.isNotBlank(),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onRefreshSession,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("account_refresh_button")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sync Account")
                                }
                                OutlinedButton(
                                    onClick = onSignOut,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("account_sign_out_button")
                                ) {
                                    Icon(Icons.Default.Logout, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sign Out")
                                }
                            }
                        }
                    }
                }

                is AuthUiState.Loading -> {
                    Surface(
                        color = CarbonSurface,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CarbonBorder, MaterialTheme.shapes.large)
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(color = XboxNeon)
                            Text(
                                text = authState.statusMessage,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }

                is AuthUiState.DeviceCodePending -> {
                    val session = authState.session
                    Surface(
                        color = CarbonElevated,
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, XboxNeon.copy(alpha = 0.5f), MaterialTheme.shapes.extraLarge)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Enter Code on Microsoft Link",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Open ${session.verificationUri} in your browser and enter this verification code:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )

                            Surface(
                                color = ObsidianBg,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, XboxNeon, MaterialTheme.shapes.medium)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = session.userCode,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = XboxNeon
                                    )
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Microsoft Code", session.userCode))
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy code",
                                            tint = XboxNeon
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        runCatching {
                                            CustomTabsIntent.Builder().build()
                                                .launchUrl(context, Uri.parse(session.verificationUri))
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XboxNeon,
                                        contentColor = ObsidianBg
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Microsoft")
                                }
                                OutlinedButton(onClick = onCancelDeviceCode) {
                                    Text("Cancel")
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = XboxNeon,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Waiting for Microsoft approval...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                else -> {
                    Surface(
                        color = CarbonSurface,
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CarbonBorder, MaterialTheme.shapes.extraLarge)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = XboxNeon
                                )
                                Text(
                                    text = "Connect Microsoft Account",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            Text(
                                text = "Authenticate via official Microsoft & Xbox Live XSTS to sync your Gamertag, Game Pass Ultimate subscription, owned games, and Remote Play consoles.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )

                            if (authState is AuthUiState.Error) {
                                Surface(
                                    color = AlertCrimson.copy(alpha = 0.14f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = authState.message,
                                        color = AlertCrimson,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = onStartInteractiveOAuth,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = XboxNeon,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("sign_in_microsoft_button")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign in with Microsoft")
                            }

                            OutlinedButton(
                                onClick = onStartDeviceCode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("sign_in_device_code_button")
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Use Browser Device Code")
                            }

                            TextButton(
                                onClick = { showAdvancedClientId = !showAdvancedClientId },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Azure Client ID")
                                Icon(
                                    imageVector = if (showAdvancedClientId) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null
                                )
                            }

                            if (showAdvancedClientId) {
                                OutlinedTextField(
                                    value = clientIdInput,
                                    onValueChange = { clientIdInput = it },
                                    label = { Text("OAuth Client ID") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = { onSaveClientId(clientIdInput) },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("Apply Client ID")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Controller & Streaming Preferences
        item {
            Surface(
                color = CarbonSurface,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CarbonBorder, MaterialTheme.shapes.extraLarge)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = XboxNeon)
                        Text(
                            text = "Remote Play & Controller",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("On-Screen Controller Opacity", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "${(controllerSettings.overlayOpacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = XboxNeon
                            )
                        }
                        Slider(
                            value = controllerSettings.overlayOpacity,
                            onValueChange = { onUpdateSettings(it, null, null, null) },
                            valueRange = 0.25f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = XboxNeon,
                                activeTrackColor = XboxNeon
                            )
                        )
                    }

                    SettingToggleRow(
                        title = "On-Screen Virtual Gamepad",
                        subtitle = "Disable if using a physical Bluetooth/USB Xbox controller",
                        checked = controllerSettings.showVirtualPad,
                        onCheckedChange = { onUpdateSettings(null, null, null, it) }
                    )

                    SettingToggleRow(
                        title = "Zero-Delay Haptics & Rumble",
                        subtitle = "Vibrate on button press and Xbox impulse rumble packets",
                        checked = controllerSettings.hapticsEnabled,
                        onCheckedChange = { onUpdateSettings(null, it, null, null) }
                    )

                    SettingToggleRow(
                        title = "60 FPS Telemetry HUD",
                        subtitle = "Show live FPS, RTT latency, bitrate, and resolution",
                        checked = controllerSettings.showTelemetryHud,
                        onCheckedChange = { onUpdateSettings(null, null, it, null) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) XboxNeon.copy(alpha = 0.14f) else ObsidianBg,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.border(
            1.dp,
            if (active) XboxNeon.copy(alpha = 0.6f) else CarbonBorder,
            RoundedCornerShape(10.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (active) XboxNeon else TextMuted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) Color.White else TextMuted,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = XboxNeon
            )
        )
    }
}
