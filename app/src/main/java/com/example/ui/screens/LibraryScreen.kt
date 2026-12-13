package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.XboxConsole
import com.example.data.model.XboxGame
import com.example.ui.DataUiState
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GamePassTeal
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XboxNeon

enum class LibraryTab(val label: String) {
    GAME_PASS("Game Pass"),
    CLOUD_READY("Cloud Ready"),
    MY_LIBRARY("My Library"),
    CONSOLE_INSTALLED("Console Installed")
}

@Composable
fun LibraryScreen(
    catalogState: DataUiState<List<XboxGame>>,
    libraryState: DataUiState<List<XboxGame>>,
    installedState: DataUiState<List<XboxGame>>,
    consoles: List<XboxConsole>,
    isSignedIn: Boolean,
    selectedGame: XboxGame?,
    onSelectGame: (XboxGame?) -> Unit,
    onLaunchCloud: (XboxGame) -> Unit,
    onLaunchRemotePlay: (XboxConsole) -> Unit,
    onRetryCatalog: () -> Unit,
    onGoToAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(LibraryTab.GAME_PASS) }
    var searchQuery by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Games & Catalog",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search Game Pass, owned, or installed titles") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search games")
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LibraryTab.entries) { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = XboxNeon.copy(alpha = 0.2f),
                        selectedLabelColor = XboxNeon
                    ),
                    modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val activeState: DataUiState<List<XboxGame>> = when (activeTab) {
            LibraryTab.GAME_PASS -> catalogState
            LibraryTab.CLOUD_READY -> when (catalogState) {
                is DataUiState.Success -> DataUiState.Success(
                    catalogState.data.filter { it.isCloudPlayable }
                )
                else -> catalogState
            }
            LibraryTab.MY_LIBRARY -> libraryState
            LibraryTab.CONSOLE_INSTALLED -> installedState
        }

        if (!isSignedIn && (activeTab == LibraryTab.MY_LIBRARY || activeTab == LibraryTab.CONSOLE_INSTALLED)) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SportsEsports,
                        contentDescription = null,
                        tint = XboxNeon,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Connect Microsoft Account to view ${activeTab.label}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(
                        onClick = onGoToAccount,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = XboxNeon,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Text("Sign in with Microsoft")
                    }
                }
            }
        } else {
            when (activeState) {
                is DataUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = XboxNeon)
                    }
                }

                is DataUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = activeState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(onClick = onRetryCatalog) {
                                Text("Retry")
                            }
                        }
                    }
                }

                is DataUiState.Success -> {
                    val filtered = remember(activeState.data, searchQuery) {
                        if (searchQuery.isBlank()) activeState.data
                        else activeState.data.filter {
                            it.title.contains(searchQuery, ignoreCase = true) ||
                                it.publisher.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No games match your current filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    } else {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val columns = when {
                                maxWidth >= 840.dp -> 4
                                maxWidth >= 600.dp -> 3
                                else -> 2
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(filtered, key = { "${it.source}_${it.productId}_${it.title}" }) { game ->
                                    LibraryGridCard(
                                        game = game,
                                        onClick = { onSelectGame(game) }
                                    )
                                }
                            }
                        }
                    }
                }

                DataUiState.Idle -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Loading catalog...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }

    if (selectedGame != null) {
        GameDetailSheet(
            game = selectedGame,
            consoles = consoles,
            onDismiss = { onSelectGame(null) },
            onLaunchCloud = { onLaunchCloud(selectedGame) },
            onLaunchRemotePlay = { console -> onLaunchRemotePlay(console) }
        )
    }
}

@Composable
private fun LibraryGridCard(
    game: XboxGame,
    onClick: () -> Unit
) {
    Surface(
        color = CarbonSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CarbonBorder, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("library_card_${game.productId}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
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
                        color = ObsidianBg.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudQueue,
                            contentDescription = "Cloud Ready",
                            tint = XboxNeon,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = game.publisher.ifBlank { game.categories.firstOrNull().orEmpty().ifBlank { "Xbox" } },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailSheet(
    game: XboxGame,
    consoles: List<XboxConsole>,
    onDismiss: () -> Unit,
    onLaunchCloud: () -> Unit,
    onLaunchRemotePlay: (XboxConsole) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (game.heroArtUrl.isNotBlank()) {
                AsyncImage(
                    model = game.heroArtUrl,
                    contentDescription = game.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(MaterialTheme.shapes.large)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = buildString {
                        if (game.publisher.isNotBlank()) append(game.publisher)
                        if (game.categories.isNotEmpty()) {
                            if (isNotEmpty()) append(" • ")
                            append(game.categories.take(2).joinToString(", "))
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            if (game.totalAchievements > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Achievements: ${game.currentAchievements}/${game.totalAchievements}",
                            style = MaterialTheme.typography.labelMedium,
                            color = GamePassTeal
                        )
                        Text(
                            text = "${game.currentGamerscore}/${game.totalGamerscore} G",
                            style = MaterialTheme.typography.labelMedium,
                            color = XboxNeon
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            (game.currentAchievements.toFloat() / game.totalAchievements.coerceAtLeast(1))
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = XboxNeon
                    )
                }
            }

            if (game.description.isNotBlank()) {
                Text(
                    text = game.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (game.isCloudPlayable) {
                    Button(
                        onClick = {
                            onDismiss()
                            onLaunchCloud()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = XboxNeon,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_cloud_play_button")
                    ) {
                        Icon(Icons.Default.CloudQueue, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cloud Play 60 FPS")
                    }
                }

                val firstConsole = consoles.firstOrNull()
                if (firstConsole != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onLaunchRemotePlay(firstConsole)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_remote_play_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remote Play")
                    }
                }
            }
        }
    }
}
