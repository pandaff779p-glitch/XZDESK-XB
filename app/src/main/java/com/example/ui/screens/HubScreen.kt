package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ConsolePowerState
import com.example.data.model.SubscriptionTier
import com.example.data.model.XboxConsole
import com.example.data.model.XboxGame
import com.example.ui.AuthUiState
import com.example.ui.DataUiState
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GamePassGold
import com.example.ui.theme.GamePassTeal
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XboxEmerald
import com.example.ui.theme.XboxNeon

@Composable
fun HubScreen(
    authState: AuthUiState,
    consolesState: DataUiState<List<XboxConsole>>,
    catalogState: DataUiState<List<XboxGame>>,
    libraryState: DataUiState<List<XboxGame>>,
    onConnectMicrosoftClick: () -> Unit,
    onRemotePlayConsole: (XboxConsole) -> Unit,
    onWakeConsole: (XboxConsole) -> Unit,
    onGameClick: (XboxGame) -> Unit,
    onRefreshClick: () -> Unit,
    onSeeAllGamesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top Header + Hero Remote Play Card
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(XboxEmerald.copy(alpha = 0.25f))
                                .border(1.5.dp, XboxNeon, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SportsEsports,
                                contentDescription = "XLink Play",
                                tint = XboxNeon,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "XLINK PLAY",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "60 FPS ZERO-DELAY STREAMING",
                                style = MaterialTheme.typography.labelSmall,
                                color = XboxNeon
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefreshClick,
                        modifier = Modifier.testTag("hub_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Xbox Live data",
                            tint = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                HeroRemotePlayCard(
                    authState = authState,
                    consolesState = consolesState,
                    onConnectMicrosoftClick = onConnectMicrosoftClick,
                    onRemotePlayConsole = onRemotePlayConsole
                )
            }
        }

        // Consoles Section
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "Xbox Consoles (Remote Play)",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(10.dp))

                when {
                    authState !is AuthUiState.Authenticated -> {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CarbonBorder, MaterialTheme.shapes.large),
                            color = CarbonSurface,
                            shape = MaterialTheme.shapes.large
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CastConnected,
                                    contentDescription = null,
                                    tint = XboxNeon,
                                    modifier = Modifier.size(32.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Pair Your Console",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Connect your Microsoft account to discover your registered Xbox Series X|S or Xbox One consoles.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    consolesState is DataUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = XboxNeon,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Discovering registered Xbox consoles...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    consolesState is DataUiState.Error -> {
                        Surface(
                            color = CarbonSurface,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CarbonBorder, MaterialTheme.shapes.medium)
                        ) {
                            Text(
                                text = consolesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    consolesState is DataUiState.Success -> {
                        if (consolesState.data.isEmpty()) {
                            Surface(
                                color = CarbonSurface,
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, CarbonBorder, MaterialTheme.shapes.large)
                            ) {
                                Text(
                                    text = "No Remote Play consoles found on this account. Enable Remote Features in Settings > Devices & connections on your Xbox.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                consolesState.data.forEach { console ->
                                    ConsoleCard(
                                        console = console,
                                        onPlayClick = { onRemotePlayConsole(console) },
                                        onWakeClick = { onWakeConsole(console) }
                                    )
                                }
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }

        // User's Recent / Owned Library (when authenticated)
        if (authState is AuthUiState.Authenticated) {
            item {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Your Xbox Library",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelLarge,
                            color = XboxNeon,
                            modifier = Modifier
                                .clickable { onSeeAllGamesClick() }
                                .padding(8.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    when (libraryState) {
                        is DataUiState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = XboxNeon)
                            }
                        }

                        is DataUiState.Success -> {
                            if (libraryState.data.isEmpty()) {
                                Text(
                                    text = "No recently played games found on this profile yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(libraryState.data.take(15), key = { it.productId + it.title }) { game ->
                                        CompactGameTile(
                                            game = game,
                                            onClick = { onGameClick(game) }
                                        )
                                    }
                                }
                            }
                        }

                        is DataUiState.Error -> {
                            Text(
                                text = libraryState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        else -> Unit
                    }
                }
            }
        }

        // Live Game Pass Catalog Row
        item {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Game Pass Live Catalog",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Surface(
                            color = GamePassTeal.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "ULTIMATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = GamePassTeal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Browse",
                        style = MaterialTheme.typography.labelLarge,
                        color = XboxNeon,
                        modifier = Modifier
                            .clickable { onSeeAllGamesClick() }
                            .padding(8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                when (catalogState) {
                    is DataUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = XboxNeon)
                        }
                    }

                    is DataUiState.Success -> {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalogState.data.take(16), key = { it.productId }) { game ->
                                CompactGameTile(
                                    game = game,
                                    onClick = { onGameClick(game) }
                                )
                            }
                        }
                    }

                    is DataUiState.Error -> {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = catalogState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(onClick = onRefreshClick) {
                                Text("Retry Catalog")
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun HeroRemotePlayCard(
    authState: AuthUiState,
    consolesState: DataUiState<List<XboxConsole>>,
    onConnectMicrosoftClick: () -> Unit,
    onRemotePlayConsole: (XboxConsole) -> Unit
) {
    val primaryConsole = (consolesState as? DataUiState.Success)?.data?.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(224.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .border(1.dp, CarbonBorder, MaterialTheme.shapes.extraLarge)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_remote_play),
            contentDescription = "Xbox Remote Play 60 FPS Hero",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianBg.copy(alpha = 0.25f),
                            ObsidianBg.copy(alpha = 0.88f),
                            ObsidianBg.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.border(1.dp, XboxNeon.copy(alpha = 0.5f), RoundedCornerShape(50))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = null,
                            tint = XboxNeon,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "WEBRTC 60 FPS • 125HZ INPUT",
                            style = MaterialTheme.typography.labelSmall,
                            color = XboxNeon
                        )
                    }
                }

                if (authState is AuthUiState.Authenticated) {
                    val sub = authState.profile.subscription
                    val badgeColor = when (sub.tier) {
                        SubscriptionTier.GAME_PASS_ULTIMATE -> GamePassTeal
                        SubscriptionTier.GAME_PASS_CORE -> GamePassGold
                        else -> TextSecondary
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = sub.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (authState) {
                    is AuthUiState.Authenticated -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = authState.profile.gamertag,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Connected",
                                tint = XboxNeon,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "Gamerscore ${authState.profile.gamerscore} • ${authState.profile.subscription.entitlementDetails}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (primaryConsole != null) {
                            Button(
                                onClick = { onRemotePlayConsole(primaryConsole) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = XboxNeon,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier.testTag("hero_remote_play_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stream ${primaryConsole.deviceName}")
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "Play Xbox Directly on Android",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Connect your Microsoft account for real-time Remote Play, Game Pass Ultimate & library sync.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 2
                        )
                        Button(
                            onClick = onConnectMicrosoftClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = XboxNeon,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier.testTag("hero_connect_microsoft_button")
                        ) {
                            Icon(Icons.Default.Gamepad, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Connect Microsoft Account")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleCard(
    console: XboxConsole,
    onPlayClick: () -> Unit,
    onWakeClick: () -> Unit
) {
    val isOnline = console.powerState == ConsolePowerState.ON ||
        console.powerState == ConsolePowerState.CONNECTED_STANDBY
    val statusText = when (console.powerState) {
        ConsolePowerState.ON -> "Online & Ready"
        ConsolePowerState.CONNECTED_STANDBY -> "Standby (Instant-On)"
        ConsolePowerState.OFF -> "Powered Off"
        ConsolePowerState.UNKNOWN -> "Registered"
    }

    Surface(
        color = CarbonElevated,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CarbonBorder, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = console.deviceName,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${console.consoleType} • $statusText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isOnline) XboxNeon else TextMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isOnline) XboxNeon else TextMuted)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPlayClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XboxNeon,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("console_stream_button_${console.serverId}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remote Play 60 FPS")
                }

                FilledTonalButton(
                    onClick = onWakeClick,
                    modifier = Modifier.testTag("console_wake_button_${console.serverId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = "Wake console"
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactGameTile(
    game: XboxGame,
    onClick: () -> Unit
) {
    Surface(
        color = CarbonSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .width(148.dp)
            .border(1.dp, CarbonBorder, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("game_tile_${game.productId}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(CarbonHighlight)
            ) {
                if (game.boxArtUrl.isNotBlank()) {
                    AsyncImage(
                        model = game.boxArtUrl,
                        contentDescription = game.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (game.isCloudPlayable) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudQueue,
                                contentDescription = "Cloud Playable",
                                tint = XboxNeon,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "CLOUD",
                                style = MaterialTheme.typography.labelSmall,
                                color = XboxNeon
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = game.publisher.ifBlank { "Xbox" },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
