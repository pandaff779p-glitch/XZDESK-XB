package com.example.streaming

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GamepadState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.GamePassGold
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.XboxNeon
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Zero-delay multi-touch Xbox virtual controller overlay.
 * Processes raw pointer down/move/up events immediately without Compose tap-slop.
 */
@Composable
fun VirtualXboxControllerOverlay(
    opacity: Float,
    hapticsEnabled: Boolean,
    onStateChanged: (GamepadState) -> Unit,
    modifier: Modifier = Modifier
) {
    var buttonsMask by remember { mutableIntStateOf(0) }
    var leftTrigger by remember { mutableFloatStateOf(0f) }
    var rightTrigger by remember { mutableFloatStateOf(0f) }
    var leftThumbX by remember { mutableFloatStateOf(0f) }
    var leftThumbY by remember { mutableFloatStateOf(0f) }
    var rightThumbX by remember { mutableFloatStateOf(0f) }
    var rightThumbY by remember { mutableFloatStateOf(0f) }

    fun emit() {
        onStateChanged(
            GamepadState(
                buttonsMask = buttonsMask,
                leftTrigger = leftTrigger,
                rightTrigger = rightTrigger,
                leftThumbX = leftThumbX,
                leftThumbY = leftThumbY,
                rightThumbX = rightThumbX,
                rightThumbY = rightThumbY
            )
        )
    }

    fun setButton(bit: Int, pressed: Boolean) {
        val next = if (pressed) buttonsMask or bit else buttonsMask and bit.inv()
        if (next != buttonsMask) {
            buttonsMask = next
            emit()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(opacity)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top Shoulder Controls (LT / LB on left, RB / RT on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 36.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShoulderPadButton(
                    label = "LT",
                    width = 76.dp,
                    height = 48.dp,
                    accent = XboxNeon,
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { pressed ->
                        leftTrigger = if (pressed) 1f else 0f
                        emit()
                    }
                )
                ShoulderPadButton(
                    label = "LB",
                    width = 70.dp,
                    height = 48.dp,
                    accent = Color.White,
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { setButton(GamepadState.BTN_LB, it) }
                )
            }

            // Center View / Nexus / Menu cluster
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallSystemButton(
                    contentDesc = "View",
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { setButton(GamepadState.BTN_VIEW, it) }
                ) {
                    Icon(
                        imageVector = Icons.Default.ViewAgenda,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                SmallSystemButton(
                    contentDesc = "Xbox Guide",
                    accent = XboxNeon,
                    size = 48.dp,
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { setButton(GamepadState.BTN_NEXUS, it) }
                ) {
                    Text(
                        text = "X",
                        color = XboxNeon,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp
                    )
                }
                SmallSystemButton(
                    contentDesc = "Menu",
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { setButton(GamepadState.BTN_MENU, it) }
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShoulderPadButton(
                    label = "RB",
                    width = 70.dp,
                    height = 48.dp,
                    accent = Color.White,
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { setButton(GamepadState.BTN_RB, it) }
                )
                ShoulderPadButton(
                    label = "RT",
                    width = 76.dp,
                    height = 48.dp,
                    accent = XboxNeon,
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { pressed ->
                        rightTrigger = if (pressed) 1f else 0f
                        emit()
                    }
                )
            }
        }

        // Bottom Left: Left Analog Thumbstick + D-Pad
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnalogThumbstick(
                    label = "LS",
                    size = 128.dp,
                    accent = XboxNeon,
                    onMoved = { x, y ->
                        leftThumbX = x
                        leftThumbY = y
                        emit()
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                ShoulderPadButton(
                    label = "L3",
                    width = 52.dp,
                    height = 36.dp,
                    accent = XboxNeon,
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { setButton(GamepadState.BTN_LS, it) }
                )
            }

            DPadCluster(
                hapticsEnabled = hapticsEnabled,
                onDirectionChanged = { up, down, left, right ->
                    var mask = buttonsMask and (
                        GamepadState.BTN_DPAD_UP or
                            GamepadState.BTN_DPAD_DOWN or
                            GamepadState.BTN_DPAD_LEFT or
                            GamepadState.BTN_DPAD_RIGHT
                        ).inv()
                    if (up) mask = mask or GamepadState.BTN_DPAD_UP
                    if (down) mask = mask or GamepadState.BTN_DPAD_DOWN
                    if (left) mask = mask or GamepadState.BTN_DPAD_LEFT
                    if (right) mask = mask or GamepadState.BTN_DPAD_RIGHT
                    if (mask != buttonsMask) {
                        buttonsMask = mask
                        emit()
                    }
                }
            )
        }

        // Bottom Right: Right Analog Thumbstick + ABXY Diamond
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnalogThumbstick(
                    label = "RS",
                    size = 118.dp,
                    accent = TelemetryCyan,
                    onMoved = { x, y ->
                        rightThumbX = x
                        rightThumbY = y
                        emit()
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                ShoulderPadButton(
                    label = "R3",
                    width = 52.dp,
                    height = 36.dp,
                    accent = TelemetryCyan,
                    hapticsEnabled = hapticsEnabled,
                    onPressChanged = { setButton(GamepadState.BTN_RS, it) }
                )
            }

            AbxyDiamondCluster(
                hapticsEnabled = hapticsEnabled,
                onButtonChanged = { bit, pressed -> setButton(bit, pressed) }
            )
        }
    }
}

@Composable
private fun AnalogThumbstick(
    label: String,
    size: Dp,
    accent: Color,
    onMoved: (Float, Float) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isActive by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = "$label thumbstick" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    val radiusPx = this.size.width / 2f
                    val maxTravel = radiusPx * 0.65f
                    var activePointerId: Long? = null

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val changes = event.changes

                        if (activePointerId == null) {
                            val down = changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                activePointerId = down.id.value
                                isActive = true
                                val dx = down.position.x - radiusPx
                                val dy = down.position.y - radiusPx
                                val dist = hypot(dx, dy)
                                val clampedDist = dist.coerceAtMost(maxTravel)
                                val angle = atan2(dy, dx)
                                val kx = if (dist > 0f) cos(angle) * clampedDist else 0f
                                val ky = if (dist > 0f) sin(angle) * clampedDist else 0f
                                knobOffset = Offset(kx, ky)
                                val nx = (kx / maxTravel).coerceIn(-1f, 1f)
                                val ny = (ky / maxTravel).coerceIn(-1f, 1f)
                                val mag = hypot(nx, ny)
                                if (mag < 0.06f) onMoved(0f, 0f) else onMoved(nx, ny)
                                down.consume()
                            }
                        } else {
                            val tracked = changes.firstOrNull { it.id.value == activePointerId }
                            if (tracked == null || !tracked.pressed) {
                                activePointerId = null
                                isActive = false
                                knobOffset = Offset.Zero
                                onMoved(0f, 0f)
                                tracked?.consume()
                            } else {
                                val dx = tracked.position.x - radiusPx
                                val dy = tracked.position.y - radiusPx
                                val dist = hypot(dx, dy)
                                val clampedDist = dist.coerceAtMost(maxTravel)
                                val angle = atan2(dy, dx)
                                val kx = if (dist > 0f) cos(angle) * clampedDist else 0f
                                val ky = if (dist > 0f) sin(angle) * clampedDist else 0f
                                knobOffset = Offset(kx, ky)
                                val nx = (kx / maxTravel).coerceIn(-1f, 1f)
                                val ny = (ky / maxTravel).coerceIn(-1f, 1f)
                                val mag = hypot(nx, ny)
                                if (mag < 0.06f) onMoved(0f, 0f) else onMoved(nx, ny)
                                tracked.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val outerR = this.size.minDimension / 2f - 4f

            drawCircle(
                color = Color(0xAA0C120E),
                radius = outerR,
                center = center
            )
            drawCircle(
                color = if (isActive) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.28f),
                radius = outerR,
                center = center,
                style = Stroke(width = 3f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isActive) accent.copy(alpha = 0.55f) else Color(0xFF28332B),
                        Color(0xFF141B16)
                    ),
                    center = center + knobOffset,
                    radius = outerR * 0.45f
                ),
                radius = outerR * 0.42f,
                center = center + knobOffset
            )
            drawCircle(
                color = if (isActive) accent else Color.White.copy(alpha = 0.45f),
                radius = outerR * 0.42f,
                center = center + knobOffset,
                style = Stroke(width = 2.5f)
            )
        }
    }
}

@Composable
private fun AbxyDiamondCluster(
    hapticsEnabled: Boolean,
    onButtonChanged: (Int, Boolean) -> Unit
) {
    Box(modifier = Modifier.size(144.dp)) {
        FaceButton(
            label = "Y",
            color = GamePassGold,
            hapticsEnabled = hapticsEnabled,
            onPressChanged = { onButtonChanged(GamepadState.BTN_Y, it) },
            modifier = Modifier.align(Alignment.TopCenter)
        )
        FaceButton(
            label = "X",
            color = TelemetryCyan,
            hapticsEnabled = hapticsEnabled,
            onPressChanged = { onButtonChanged(GamepadState.BTN_X, it) },
            modifier = Modifier.align(Alignment.CenterStart)
        )
        FaceButton(
            label = "B",
            color = AlertCrimson,
            hapticsEnabled = hapticsEnabled,
            onPressChanged = { onButtonChanged(GamepadState.BTN_B, it) },
            modifier = Modifier.align(Alignment.CenterEnd)
        )
        FaceButton(
            label = "A",
            color = XboxNeon,
            hapticsEnabled = hapticsEnabled,
            onPressChanged = { onButtonChanged(GamepadState.BTN_A, it) },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun FaceButton(
    label: String,
    color: Color,
    hapticsEnabled: Boolean,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val view = LocalView.current

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (pressed) color.copy(alpha = 0.42f) else Color(0xBB101712))
            .border(
                width = if (pressed) 2.5.dp else 1.5.dp,
                color = if (pressed) color else color.copy(alpha = 0.6f),
                shape = CircleShape
            )
            .semantics { contentDescription = "$label button" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val anyPressed = event.changes.any { it.pressed }
                        if (anyPressed != pressed) {
                            pressed = anyPressed
                            if (anyPressed && hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onPressChanged(anyPressed)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (pressed) Color.White else color,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
    }
}

@Composable
private fun DPadCluster(
    hapticsEnabled: Boolean,
    onDirectionChanged: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit
) {
    var activeDir by remember { mutableStateOf(Pair(0, 0)) }
    val view = LocalView.current

    Box(
        modifier = Modifier
            .size(116.dp)
            .clip(CircleShape)
            .background(Color(0x99101712))
            .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .semantics { contentDescription = "D-Pad" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    val half = this.size.width / 2f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val touch = event.changes.firstOrNull { it.pressed }
                        val nextDir = if (touch == null) {
                            0 to 0
                        } else {
                            val dx = touch.position.x - half
                            val dy = touch.position.y - half
                            val sx = if (kotlin.math.abs(dx) > half * 0.25f) {
                                if (dx > 0) 1 else -1
                            } else 0
                            val sy = if (kotlin.math.abs(dy) > half * 0.25f) {
                                if (dy > 0) 1 else -1
                            } else 0
                            sx to sy
                        }
                        if (nextDir != activeDir) {
                            if (nextDir != (0 to 0) && hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            activeDir = nextDir
                            onDirectionChanged(
                                nextDir.second < 0,
                                nextDir.second > 0,
                                nextDir.first < 0,
                                nextDir.first > 0
                            )
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Cross visual
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(86.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF222D25))
        )
        Box(
            modifier = Modifier
                .width(86.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF222D25))
        )
        Text(
            text = "▲",
            color = if (activeDir.second < 0) XboxNeon else Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
        )
        Text(
            text = "▼",
            color = if (activeDir.second > 0) XboxNeon else Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
        )
        Text(
            text = "◀",
            color = if (activeDir.first < 0) XboxNeon else Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp)
        )
        Text(
            text = "▶",
            color = if (activeDir.first > 0) XboxNeon else Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
        )
    }
}

@Composable
private fun ShoulderPadButton(
    label: String,
    width: Dp,
    height: Dp,
    accent: Color,
    hapticsEnabled: Boolean,
    onPressChanged: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val view = LocalView.current

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) accent.copy(alpha = 0.38f) else Color(0xBB111814))
            .border(
                width = if (pressed) 2.dp else 1.2.dp,
                color = if (pressed) accent else Color.White.copy(alpha = 0.35f),
                shape = RoundedCornerShape(14.dp)
            )
            .semantics { contentDescription = "$label button" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val anyPressed = event.changes.any { it.pressed }
                        if (anyPressed != pressed) {
                            pressed = anyPressed
                            if (anyPressed && hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onPressChanged(anyPressed)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (pressed) Color.White else accent,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun SmallSystemButton(
    contentDesc: String,
    accent: Color = Color.White,
    size: Dp = 44.dp,
    hapticsEnabled: Boolean,
    onPressChanged: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val view = LocalView.current

    Box(
        modifier = Modifier
            .size(size.coerceAtLeast(48.dp))
            .clip(CircleShape)
            .background(if (pressed) accent.copy(alpha = 0.35f) else Color(0xAA111814))
            .border(
                width = if (pressed) 2.dp else 1.2.dp,
                color = if (pressed) accent else accent.copy(alpha = 0.4f),
                shape = CircleShape
            )
            .semantics { contentDescription = contentDesc }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val anyPressed = event.changes.any { it.pressed }
                        if (anyPressed != pressed) {
                            pressed = anyPressed
                            if (anyPressed && hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onPressChanged(anyPressed)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
