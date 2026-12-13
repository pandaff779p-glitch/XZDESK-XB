package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.ClipAnalysisResult
import com.example.data.model.ClipKeyMoment
import com.example.ui.ClipAnalysisUiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GamePassGold
import com.example.ui.theme.GamePassTeal
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XboxNeon

@Composable
fun ClipLabScreen(
    selectedVideoUri: Uri?,
    clipState: ClipAnalysisUiState,
    onVideoPicked: (Uri) -> Unit,
    onAnalyzeClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var focusQuestion by remember { mutableStateOf("") }

    // Zero-permission Android Photo Picker for gameplay clips
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onVideoPicked(uri)
            }
        }
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = XboxNeon
                    )
                    Text(
                        text = "Gameplay Clip AI Lab",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                Text(
                    text = "Powered by Gemini 4 Neon • Extract key moments, timestamps, and tactical coaching from your Xbox clips.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        if (selectedVideoUri == null) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CarbonBorder, MaterialTheme.shapes.extraLarge)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_clips),
                            contentDescription = "Select a gameplay clip",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(MaterialTheme.shapes.large)
                        )
                        Text(
                            text = "Analyze Xbox Captures & Clips",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Pick any recorded MP4 gameplay clip (up to 20 MB) to break down highlights, aim discipline, and key decision timestamps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = XboxNeon,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_video_button")
                        ) {
                            Icon(Icons.Default.VideoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pick Gameplay Video")
                        }
                    }
                }
            }
        } else {
            item {
                GameplayVideoPreviewCard(
                    uri = selectedVideoUri,
                    onChangeVideo = {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                )
            }

            item {
                OutlinedTextField(
                    value = focusQuestion,
                    onValueChange = { focusQuestion = it },
                    label = { Text("Focus prompt (optional)") },
                    placeholder = { Text("e.g., Find my best clutch moments and positioning mistakes") },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clip_focus_prompt_input")
                )
            }

            item {
                Button(
                    onClick = { onAnalyzeClick(focusQuestion) },
                    enabled = clipState !is ClipAnalysisUiState.Analyzing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XboxNeon,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("analyze_video_button")
                ) {
                    if (clipState is ClipAnalysisUiState.Analyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = ObsidianBg,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Analyzing with Gemini 4 Neon...")
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyze with Gemini 4 Neon")
                    }
                }
            }
        }

        when (clipState) {
            is ClipAnalysisUiState.Error -> {
                item {
                    Surface(
                        color = AlertCrimson.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AlertCrimson.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                    ) {
                        Text(
                            text = clipState.message,
                            color = AlertCrimson,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            is ClipAnalysisUiState.Success -> {
                item {
                    AnalysisSummarySection(result = clipState.result)
                }

                items(clipState.result.keyMoments) { moment ->
                    KeyMomentCard(moment = moment)
                }
            }

            else -> Unit
        }
    }
}

@Composable
private fun GameplayVideoPreviewCard(
    uri: Uri,
    onChangeVideo: () -> Unit
) {
    val context = LocalContext.current
    val exoPlayer = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    Surface(
        color = CarbonSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CarbonBorder, MaterialTheme.shapes.large)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(ObsidianBg)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    update = { view ->
                        view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ready for Gemini 4 Neon inspection",
                    style = MaterialTheme.typography.labelMedium,
                    color = GamePassTeal
                )
                OutlinedButton(
                    onClick = onChangeVideo,
                    modifier = Modifier.testTag("change_video_button")
                ) {
                    Text("Change Clip")
                }
            }
        }
    }
}

@Composable
private fun AnalysisSummarySection(result: ClipAnalysisResult) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = CarbonElevated,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, XboxNeon.copy(alpha = 0.45f), MaterialTheme.shapes.large)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = result.gameDetected,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = XboxNeon.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = result.overallRating,
                            style = MaterialTheme.typography.labelLarge,
                            color = XboxNeon,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        if (result.tacticalStrengths.isNotEmpty()) {
            Surface(
                color = CarbonSurface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CarbonBorder, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = XboxNeon)
                        Text("Tactical Strengths", style = MaterialTheme.typography.titleMedium)
                    }
                    result.tacticalStrengths.forEach { item ->
                        Text(
                            text = "• $item",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        if (result.improvementTips.isNotEmpty()) {
            Surface(
                color = CarbonSurface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CarbonBorder, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = GamePassGold)
                        Text("Coaching Tips", style = MaterialTheme.typography.titleMedium)
                    }
                    result.improvementTips.forEach { tip ->
                        Text(
                            text = "• $tip",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        if (result.keyMoments.isNotEmpty()) {
            Text(
                text = "Key Moments Breakdown",
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}

@Composable
private fun KeyMomentCard(moment: ClipKeyMoment) {
    val badgeColor = when (moment.category) {
        "Highlight" -> XboxNeon
        "Tactical" -> TelemetryCyan
        "Mistake" -> AlertCrimson
        else -> GamePassGold
    }

    Surface(
        color = CarbonSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CarbonBorder, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = moment.timestamp,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor
                    )
                    Text(
                        text = moment.title,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = moment.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = moment.description,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}
