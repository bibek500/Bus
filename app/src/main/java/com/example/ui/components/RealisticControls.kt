package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.ActiveSimulation
import com.example.ui.theme.NepalCrimson
import com.example.ui.theme.PineEmerald
import com.example.ui.theme.GlassDarkStrong
import com.example.ui.theme.MistMuted
import com.example.ui.theme.MistWhite
import com.example.ui.theme.SaffronGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Large photorealistic rotary leather steering wheel using cumulative atan2 angle tracking.
 * Supports smooth ±220° rotation without snapping/jumping across the ±π boundary,
 * stitched grip rim, red 12-o'clock center marker, brushed metallic 3-spoke core, and horn emblem.
 */
@Composable
fun RealisticSteeringWheel(
    onAxisChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    wheelSize: Dp = 152.dp,
) {
    var targetAngleDeg by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val renderedAngleDeg by animateFloatAsState(
        targetValue = targetAngleDeg,
        animationSpec = if (isDragging) spring(stiffness = 1400f, dampingRatio = 1f)
        else spring(stiffness = 220f, dampingRatio = 0.72f),
        label = "steering_angle",
    )

    val maxWheelDeg = 220f

    Column(
        modifier = modifier.semantics { contentDescription = "Steering wheel control" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Angle readout pill above wheel when turning
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xCC0D1418),
            border = BorderStroke(
                1.dp,
                if (abs(renderedAngleDeg) > 10f) SaffronGold.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f),
            ),
        ) {
            val degInt = renderedAngleDeg.roundToInt()
            Text(
                text = when {
                    degInt < -6 -> "◄ ${abs(degInt)}°"
                    degInt > 6 -> "${degInt}° ►"
                    else -> "CENTER"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
                color = if (abs(degInt) > 6) SaffronGold else MistMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }

        Spacer(Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .size(wheelSize)
                .shadow(10.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .testTag("steering_wheel")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        var prevAngleRad = atan2(down.position.y - cy, down.position.x - cx)
                        var currentDeg = targetAngleDeg

                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.pressed) {
                                val nextAngleRad = atan2(change.position.y - cy, change.position.x - cx)
                                var delta = nextAngleRad - prevAngleRad
                                while (delta > PI.toFloat()) delta -= (2f * PI.toFloat())
                                while (delta < -PI.toFloat()) delta += (2f * PI.toFloat())
                                prevAngleRad = nextAngleRad

                                currentDeg = (currentDeg + delta * (180f / PI.toFloat())).coerceIn(-maxWheelDeg, maxWheelDeg)
                                targetAngleDeg = currentDeg
                                onAxisChanged((currentDeg / maxWheelDeg).coerceIn(-1f, 1f))
                                change.consume()
                            } else {
                                break
                            }
                        } while (true)

                        isDragging = false
                        targetAngleDeg = 0f
                        onAxisChanged(0f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension * 0.47f
                val rimStroke = size.minDimension * 0.115f
                val center = Offset(cx, cy)

                // Soft translucent backing ring for legibility against bright sunlit roads
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x55000000), Color(0x88080D10), Color(0x00000000)),
                        center = center,
                        radius = outerR * 1.15f,
                    ),
                    radius = outerR * 1.15f,
                    center = center,
                )

                rotate(degrees = renderedAngleDeg, pivot = center) {
                    // 1. Metallic brushed 3-spoke arms behind the leather rim
                    val spokeAngles = listOf(180f, 0f, 90f)
                    spokeAngles.forEachIndexed { idx, deg ->
                        rotate(degrees = deg, pivot = center) {
                            val spokeH = if (idx == 2) size.minDimension * 0.125f else size.minDimension * 0.10f
                            val spokeLen = outerR * 0.88f
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFF7D8991), Color(0xFF3E464C), Color(0xFF1F2428)),
                                    startY = cy - spokeH / 2f,
                                    endY = cy + spokeH / 2f,
                                ),
                                topLeft = Offset(cx, cy - spokeH / 2f),
                                size = Size(spokeLen, spokeH),
                                cornerRadius = CornerRadius(spokeH * 0.35f, spokeH * 0.35f),
                            )
                            // Brushed silver inlay cutout on spoke
                            drawRoundRect(
                                color = Color(0xFF15191C),
                                topLeft = Offset(cx + outerR * 0.38f, cy - spokeH * 0.18f),
                                size = Size(outerR * 0.24f, spokeH * 0.36f),
                                cornerRadius = CornerRadius(6f, 6f),
                            )
                            // Tiny steel bolt rivet
                            drawCircle(
                                color = Color(0xFFC8D2D8),
                                radius = spokeH * 0.11f,
                                center = Offset(cx + outerR * 0.71f, cy),
                            )
                        }
                    }

                    // 2. Outer dark leather steering rim base shadow
                    drawCircle(
                        color = Color(0xFF0A0D0F),
                        radius = outerR,
                        center = center,
                        style = Stroke(width = rimStroke + 6f),
                    )
                    // Leather grip body with directional shine
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFF282D31),
                                Color(0xFF424A50),
                                Color(0xFF1E2226),
                                Color(0xFF394046),
                                Color(0xFF1B1F23),
                                Color(0xFF474F56),
                                Color(0xFF282D31),
                            ),
                            center = center,
                        ),
                        radius = outerR,
                        center = center,
                        style = Stroke(width = rimStroke),
                    )

                    // Inner rim bevel highlight (gives real 3D rounded leather feel)
                    drawCircle(
                        color = Color(0x44FFFFFF),
                        radius = outerR - rimStroke * 0.32f,
                        center = center,
                        style = Stroke(width = 2.2f),
                    )
                    // Subtle grip stitching dashes around the wheel
                    val stitchCount = 36
                    for (i in 0 until stitchCount) {
                        val a = i * (2.0 * PI / stitchCount)
                        val r1 = outerR - rimStroke * 0.44f
                        val r2 = outerR - rimStroke * 0.30f
                        drawLine(
                            color = Color(0x55C8A96A),
                            start = Offset(cx + (cos(a) * r1).toFloat(), cy + (sin(a) * r1).toFloat()),
                            end = Offset(cx + (cos(a) * r2).toFloat(), cy + (sin(a) * r2).toFloat()),
                            strokeWidth = 1.6f,
                        )
                    }

                    // Ergonomic thick thumb grips at 10 & 2 o'clock
                    for (gripDeg in listOf(202f, 338f)) {
                        drawArc(
                            color = Color(0xFF181B1E),
                            startAngle = gripDeg - 18f,
                            sweepAngle = 36f,
                            useCenter = false,
                            topLeft = Offset(cx - outerR, cy - outerR),
                            size = Size(outerR * 2f, outerR * 2f),
                            style = Stroke(width = rimStroke * 1.18f, cap = StrokeCap.Round),
                        )
                    }

                    // Prominent red-saffron 12-o'clock top center stripe (real bus/rally wheel marker!)
                    drawArc(
                        color = NepalCrimson,
                        startAngle = 262f,
                        sweepAngle = 16f,
                        useCenter = false,
                        topLeft = Offset(cx - outerR, cy - outerR),
                        size = Size(outerR * 2f, outerR * 2f),
                        style = Stroke(width = rimStroke * 1.04f, cap = StrokeCap.Butt),
                    )
                    drawArc(
                        color = SaffronGold,
                        startAngle = 267f,
                        sweepAngle = 6f,
                        useCenter = false,
                        topLeft = Offset(cx - outerR, cy - outerR),
                        size = Size(outerR * 2f, outerR * 2f),
                        style = Stroke(width = rimStroke * 1.04f, cap = StrokeCap.Butt),
                    )

                    // 3. Padded central horn hub
                    val hubR = outerR * 0.42f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF3E464D), Color(0xFF1C2024), Color(0xFF101316)),
                            center = Offset(cx - hubR * 0.22f, cy - hubR * 0.24f),
                            radius = hubR * 1.25f,
                        ),
                        radius = hubR,
                        center = center,
                    )
                    drawCircle(
                        color = Color(0xFF6B767E),
                        radius = hubR,
                        center = center,
                        style = Stroke(width = 2.6f),
                    )
                    // Gold outer badge ring
                    drawCircle(
                        color = SaffronGold.copy(alpha = 0.85f),
                        radius = hubR * 0.56f,
                        center = center,
                        style = Stroke(width = 2.2f),
                    )
                    // Stylized twin Himalayan peak emblem inside center hub
                    val peakPath = Path().apply {
                        moveTo(cx - hubR * 0.34f, cy + hubR * 0.16f)
                        lineTo(cx - hubR * 0.10f, cy - hubR * 0.22f)
                        lineTo(cx + hubR * 0.04f, cy + hubR * 0.02f)
                        lineTo(cx + hubR * 0.18f, cy - hubR * 0.14f)
                        lineTo(cx + hubR * 0.36f, cy + hubR * 0.16f)
                        close()
                    }
                    drawPath(peakPath, color = MistWhite.copy(alpha = 0.92f))
                    // Small horn triangle bar below emblem
                    drawRoundRect(
                        color = NepalCrimson.copy(alpha = 0.9f),
                        topLeft = Offset(cx - hubR * 0.22f, cy + hubR * 0.24f),
                        size = Size(hubR * 0.44f, 4.5f),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }
        }
    }
}

/**
 * Photorealistic floor-mounted Hydraulic Brake Pedal with metallic pedal arm,
 * anti-slip horizontal rubber grip slats, crimson brake-pressure LED strip, and 3D depression animation.
 */
@Composable
fun RealisticBrakePedal(
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 750f, dampingRatio = 0.78f),
        label = "brake_press",
    )

    Column(
        modifier = modifier.semantics { contentDescription = "Brake pedal" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "BRAKE",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 1.sp),
            color = if (pressed) NepalCrimson else MistWhite.copy(alpha = 0.8f),
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(78.dp)
                .height(92.dp)
                .graphicsLayer {
                    scaleX = 1f - pressAnim * 0.05f
                    scaleY = 1f - pressAnim * 0.08f
                    translationY = pressAnim * 10f
                }
                .testTag("brake_button")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onPressedChange(true)
                        down.consume()
                        waitForUpOrCancellation()
                        onPressedChange(false)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Steel pedal stalk / arm rising from bottom floor mount
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF282D32), Color(0xFF6A757D), Color(0xFF1F2428)),
                    ),
                    topLeft = Offset(w * 0.36f, h * 0.65f),
                    size = Size(w * 0.28f, h * 0.35f),
                    cornerRadius = CornerRadius(6f, 6f),
                )

                // Dark ground shadow cast beneath pedal pad
                drawRoundRect(
                    color = Color(0xAA000000),
                    topLeft = Offset(6f, 10f - pressAnim * 5f),
                    size = Size(w - 12f, h * 0.78f),
                    cornerRadius = CornerRadius(14f, 14f),
                )

                // Brushed chrome outer backing plate
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (pressed) listOf(Color(0xFFB82A35), Color(0xFF454C52), Color(0xFF252A2E))
                        else listOf(Color(0xFFA0AAB2), Color(0xFF4D555C), Color(0xFF252A2E)),
                    ),
                    topLeft = Offset(4f, 4f),
                    size = Size(w - 8f, h * 0.76f),
                    cornerRadius = CornerRadius(12f, 12f),
                )

                // Inner textured heavy rubber pad
                val padLeft = 10f
                val padTop = 10f
                val padW = w - 20f
                val padH = h * 0.76f - 12f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF262A2E), Color(0xFF14171A), Color(0xFF0C0E10)),
                    ),
                    topLeft = Offset(padLeft, padTop),
                    size = Size(padW, padH),
                    cornerRadius = CornerRadius(8f, 8f),
                )

                // Top brake pressure status LED bar
                drawRoundRect(
                    color = if (pressed) Color(0xFFFF2436) else Color(0xFF6B1E24),
                    topLeft = Offset(padLeft + 10f, padTop + 5f),
                    size = Size(padW - 20f, 6f),
                    cornerRadius = CornerRadius(3f, 3f),
                )

                // Horizontal anti-slip ribbed rubber treads (real heavy truck/bus brake pedal)
                val rows = 5
                val startY = padTop + 20f
                val stepY = (padH - 28f) / rows
                for (i in 0 until rows) {
                    val ry = startY + i * stepY
                    drawRoundRect(
                        color = Color(0xFF3E454B),
                        topLeft = Offset(padLeft + 6f, ry),
                        size = Size(padW - 12f, 5.5f),
                        cornerRadius = CornerRadius(2.5f, 2.5f),
                    )
                    drawLine(
                        color = Color(0xFF060708),
                        start = Offset(padLeft + 7f, ry + 6.5f),
                        end = Offset(padLeft + padW - 7f, ry + 6.5f),
                        strokeWidth = 2f,
                    )
                }

                // Active red rim highlight when stepped on
                if (pressed) {
                    drawRoundRect(
                        color = Color(0xFFFF3647),
                        topLeft = Offset(4f, 4f),
                        size = Size(w - 8f, h * 0.76f),
                        cornerRadius = CornerRadius(12f, 12f),
                        style = Stroke(width = 3.5f),
                    )
                }
            }
        }
    }
}

/**
 * Photorealistic tall organ-style Accelerator / Gas Pedal with diagonal metallic grip slats,
 * eco/power LED strip, hinge base, and 3D depression animation.
 */
@Composable
fun RealisticGasPedal(
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 780f, dampingRatio = 0.76f),
        label = "gas_press",
    )

    Column(
        modifier = modifier.semantics { contentDescription = "Accelerator gas pedal" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "GAS",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 1.sp),
            color = if (pressed) PineEmerald else MistWhite.copy(alpha = 0.8f),
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(66.dp)
                .height(114.dp)
                .graphicsLayer {
                    scaleX = 1f - pressAnim * 0.05f
                    scaleY = 1f - pressAnim * 0.09f
                    translationY = pressAnim * 12f
                }
                .testTag("gas_button")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onPressedChange(true)
                        down.consume()
                        waitForUpOrCancellation()
                        onPressedChange(false)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Bottom floor hinge mount
                drawRoundRect(
                    color = Color(0xFF1F2428),
                    topLeft = Offset(w * 0.20f, h * 0.89f),
                    size = Size(w * 0.60f, h * 0.11f),
                    cornerRadius = CornerRadius(5f, 5f),
                )

                // Soft shadow under pedal
                drawRoundRect(
                    color = Color(0xAA000000),
                    topLeft = Offset(5f, 9f - pressAnim * 5f),
                    size = Size(w - 10f, h * 0.87f),
                    cornerRadius = CornerRadius(14f, 14f),
                )

                // Brushed aluminum body
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (pressed) listOf(Color(0xFF3FD689), Color(0xFF5D6B70), Color(0xFF23292D))
                        else listOf(Color(0xFFC5CFD6), Color(0xFF6B7780), Color(0xFF2A3136)),
                    ),
                    topLeft = Offset(4f, 3f),
                    size = Size(w - 8f, h * 0.86f),
                    cornerRadius = CornerRadius(14f, 14f),
                )

                // Inner rubber grip plate
                val padLeft = 10f
                val padTop = 9f
                val padW = w - 20f
                val padH = h * 0.86f - 12f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF22272B), Color(0xFF121518)),
                    ),
                    topLeft = Offset(padLeft, padTop),
                    size = Size(padW, padH),
                    cornerRadius = CornerRadius(9f, 9f),
                )

                // Active throttle eco-green bar
                drawRoundRect(
                    color = if (pressed) Color(0xFF2CE68A) else Color(0xFF1C5A3E),
                    topLeft = Offset(padLeft + 8f, padTop + 6f),
                    size = Size(padW - 16f, 6f),
                    cornerRadius = CornerRadius(3f, 3f),
                )

                // Diagonal race/coach style anti-slip metallic slots
                val slotCount = 7
                val stepY = (padH - 28f) / slotCount
                for (i in 0 until slotCount) {
                    val sy = startOffset(padTop + 20f, i, stepY)
                    drawLine(
                        color = if (pressed) Color(0xFF6CF2AC).copy(alpha = 0.7f) else Color(0xFF58636B),
                        start = Offset(padLeft + 8f, sy + 4f),
                        end = Offset(padLeft + padW - 8f, sy),
                        strokeWidth = 4.5f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color(0xFF07090A),
                        start = Offset(padLeft + 8f, sy + 9f),
                        end = Offset(padLeft + padW - 8f, sy + 5f),
                        strokeWidth = 1.8f,
                    )
                }

                if (pressed) {
                    drawRoundRect(
                        color = Color(0xFF2CE68A),
                        topLeft = Offset(4f, 3f),
                        size = Size(w - 8f, h * 0.86f),
                        cornerRadius = CornerRadius(14f, 14f),
                        style = Stroke(width = 3.2f),
                    )
                }
            }
        }
    }
}

private fun startOffset(base: Float, idx: Int, step: Float): Float = base + idx * step

@Composable
fun AirBrakeSwitch(
    engaged: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("handbrake_button")
            .clickable { onToggle() },
        shape = RoundedCornerShape(10.dp),
        color = if (engaged) Color(0xE8B91C28) else Color(0xD6182026),
        border = BorderStroke(1.5.dp, if (engaged) Color(0xFFFF7A85) else Color(0xFF6B7780)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Parking air brake",
                tint = if (engaged) Color.White else MistMuted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "(P)",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = if (engaged) Color.White else MistWhite,
            )
        }
    }
}

@Composable
fun GearShifterPill(
    reverseGear: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("reverse_button")
            .clickable { onToggle() },
        shape = RoundedCornerShape(10.dp),
        color = if (reverseGear) Color(0xE8B87014) else Color(0xD6182026),
        border = BorderStroke(1.5.dp, if (reverseGear) SaffronGold else Color(0xFF6B7780)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = if (reverseGear) "R" else "D",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                color = if (reverseGear) Color.White else PineEmerald,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (reverseGear) "REV" else "DRIVE",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MistWhite.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
fun ChromeHornButton(
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = if (pressed) 0.90f else 1f
                scaleY = if (pressed) 0.90f else 1f
            }
            .testTag("horn_button")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onPressedChange(true)
                    down.consume()
                    waitForUpOrCancellation()
                    onPressedChange(false)
                }
            },
        shape = CircleShape,
        color = if (pressed) SaffronGold else Color(0xD61E262C),
        border = BorderStroke(2.dp, if (pressed) Color.White else SaffronGold.copy(alpha = 0.85f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Campaign,
                contentDescription = "Dual-tone horn",
                tint = if (pressed) Color(0xFF101416) else SaffronGold,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Compact analog arc speedometer with digital km/h readout, RPM redline strip & gear badge.
 */
@Composable
fun AnalogSpeedGauge(
    speedKmh: Int,
    maxSpeedKmh: Float,
    gearLabel: String,
    rpmFraction: Float,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = GlassDarkStrong,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val frac = (speedKmh / maxSpeedKmh.coerceAtLeast(60f)).coerceIn(0f, 1f)
                    val strokeW = 5.dp.toPx()
                    val pad = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    drawArc(
                        color = Color(0xFF28333A),
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = if (rpmFraction > 0.82f) NepalCrimson else SaffronGold,
                        startAngle = 135f,
                        sweepAngle = 270f * frac,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$speedKmh",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = MistWhite,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "KM/H",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                        color = MistMuted,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(if (gearLabel == "R") NepalCrimson else Color(0xFF1F3640), RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = gearLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                    color = MistWhite,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Live 2D Hill Elevation Profile & Route Minimap showing real road contour,
 * bus stops, fuel stops, parking bay, destination flag with remaining distance, and vehicle position.
 */
@Composable
fun LiveHillMinimap(
    sim: ActiveSimulation,
    frameTick: Long,
    modifier: Modifier = Modifier,
) {
    // Re-read tick to trigger live minimap updates every frame
    val vehicleX = sim.vehicleX
    val world = sim.world
    val routeMaxX = (world.maxWorldX - 300f).coerceAtLeast(1000f)
    val startX = 140f
    val progressFrac = ((vehicleX - startX) / (routeMaxX - startX)).coerceIn(0f, 1f)
    val remainMeters = (((routeMaxX - vehicleX) / 18f).toInt()).coerceAtLeast(0)

    // Precompute actual hill contour once per world
    val profile = remember(world) {
        val samples = 48
        val ys = FloatArray(samples)
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0 until samples) {
            val sx = startX + (i.toFloat() / (samples - 1)) * (routeMaxX - startX)
            val y = world.roadY(sx)
            ys[i] = y
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        Triple(ys, minY, (maxY - minY).coerceAtLeast(40f))
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xCC0D1418),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${world.location.name.uppercase()} • ${if (frameTick >= 0) remainMeters else 0}m LEFT",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.4.sp),
                    color = SaffronGold,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${(progressFrac * 100f).toInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                    color = MistMuted,
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
            ) {
                val (ys, minY, spanY) = profile
                val w = size.width
                val h = size.height
                val padX = 5f
                val padY = 4f
                val drawW = w - padX * 2f
                val drawH = h - padY * 2f

                fun mapX(worldX: Float): Float = padX + (((worldX - startX) / (routeMaxX - startX)).coerceIn(0f, 1f)) * drawW
                fun mapY(worldY: Float): Float = padY + (((worldY - minY) / spanY).coerceIn(0f, 1f)) * drawH

                val fullPath = Path()
                val donePath = Path()
                val splitIdx = (progressFrac * (ys.size - 1)).toInt()
                for (i in ys.indices) {
                    val px = padX + (i.toFloat() / (ys.size - 1)) * drawW
                    val py = mapY(ys[i])
                    if (i == 0) {
                        fullPath.moveTo(px, py)
                        donePath.moveTo(px, py)
                    } else {
                        fullPath.lineTo(px, py)
                        if (i <= splitIdx) donePath.lineTo(px, py)
                    }
                }
                // Remaining hill contour
                drawPath(fullPath, color = Color(0x66B0BEC5), style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                // Driven segment highlighted in saffron gold
                drawPath(donePath, color = SaffronGold, style = Stroke(width = 3.2f, cap = StrokeCap.Round))

                // Stops, Fuel, Parking & Destination markers
                for (stop in sim.stops) {
                    val sx = mapX(stop.x)
                    val sy = mapY(world.roadY(stop.x))
                    val col = when {
                        stop.isFuelStop -> Color(0xFFFFB74D)
                        stop.isDestination -> NepalCrimson
                        stop.completed -> PineEmerald
                        else -> Color(0xFF4FC3F7)
                    }
                    drawCircle(color = col, radius = if (stop.isDestination) 4.6f else 3.3f, center = Offset(sx, sy))
                }
                sim.parkingZone?.let { pz ->
                    val px = mapX(pz.x + pz.lengthPx * 0.5f)
                    val py = mapY(world.roadY(pz.x))
                    drawCircle(color = PineEmerald, radius = 4.6f, center = Offset(px, py))
                }
                // Destination end flag dot
                drawCircle(color = NepalCrimson, radius = 4f, center = Offset(padX + drawW, mapY(ys.last())))

                // Player vehicle dot + glowing ring
                val vx = mapX(vehicleX)
                val vy = mapY(world.roadY(vehicleX))
                drawCircle(color = Color.White, radius = 5.8f, center = Offset(vx, vy))
                drawCircle(color = PineEmerald, radius = 3.5f, center = Offset(vx, vy))
            }
        }
    }
}
