package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DoorSliding
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GameCatalog
import com.example.data.GameMode
import com.example.data.MissionOutcome
import com.example.data.PlayerSaveState
import com.example.data.TimeOfDay
import com.example.game.ActiveSimulation
import com.example.game.ControlInput
import com.example.game.WorldRenderer
import com.example.ui.GameViewModel
import com.example.ui.components.AirBrakeSwitch
import com.example.ui.components.AnalogSpeedGauge
import com.example.ui.components.ChromeHornButton
import com.example.ui.components.GearShifterPill
import com.example.ui.components.GlassCard
import com.example.ui.components.LiveHillMinimap
import com.example.ui.components.RealisticBrakePedal
import com.example.ui.components.RealisticGasPedal
import com.example.ui.components.RealisticSteeringWheel
import com.example.ui.components.StarRow
import com.example.ui.theme.NepalCrimson
import com.example.ui.theme.PineEmerald
import com.example.ui.theme.GlassDarkStrong
import com.example.ui.theme.HimalayaObsidian
import com.example.ui.theme.MistMuted
import com.example.ui.theme.MistWhite
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.AnnapurnaBlue

@Composable
fun GameScreen(
    sim: ActiveSimulation,
    save: PlayerSaveState,
    renderer: WorldRenderer,
    viewModel: GameViewModel,
) {
    // Live multi-touch input state
    var gasPressed by remember { mutableStateOf(false) }
    var brakePressed by remember { mutableStateOf(false) }
    var steerLeftPressed by remember { mutableStateOf(false) }
    var steerRightPressed by remember { mutableStateOf(false) }
    var wheelAxis by remember { mutableFloatStateOf(0f) }
    var hornPressed by remember { mutableStateOf(false) }
    var reverseGear by remember { mutableStateOf(false) }
    var handbrake by remember { mutableStateOf(false) }
    var headlightsOn by remember(sim) { mutableStateOf(sim.timeOfDay == TimeOfDay.NIGHT) }
    var indicatorsOn by remember { mutableStateOf(false) }
    var frameTick by remember { mutableLongStateOf(0L) }

    val selectedPaintId = save.vehicleUpgrades[sim.vehicle.id]?.paintId ?: sim.vehicle.defaultPaintId
    val swatch = remember(selectedPaintId) { GameCatalog.paintById(selectedPaintId) }

    val zoomScale = when (save.settings.cameraZoomMode) {
        0 -> 0.90f
        1 -> 1.06f
        else -> 1.20f
    }

    val currentInput = ControlInput(
        accelerate = gasPressed,
        brake = brakePressed,
        steerLeft = steerLeftPressed,
        steerRight = steerRightPressed,
        steeringWheelAxis = wheelAxis,
        horn = hornPressed,
        reverseGear = reverseGear,
        handbrake = handbrake,
        headlightsOn = headlightsOn,
        indicatorsOn = indicatorsOn,
    )

    BackHandler {
        if (sim.outcome == MissionOutcome.RUNNING) viewModel.pauseGame()
        else viewModel.exitToMenu()
    }

    // 60 FPS driving simulation loop driven directly by Choreographer frames
    LaunchedEffect(sim) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    viewModel.stepSimulation(
                        dt,
                        ControlInput(
                            accelerate = gasPressed,
                            brake = brakePressed,
                            steerLeft = steerLeftPressed,
                            steerRight = steerRightPressed,
                            steeringWheelAxis = wheelAxis,
                            horn = hornPressed,
                            reverseGear = reverseGear,
                            handbrake = handbrake,
                            headlightsOn = headlightsOn,
                            indicatorsOn = indicatorsOn,
                        ),
                    )
                }
                lastNanos = nanos
                frameTick++
            }
        }
    }

    val hud = remember(frameTick, sim, currentInput) {
        sim.toHudSnapshot(currentInput)
    }

    Box(modifier = Modifier.fillMaxSize().background(HimalayaObsidian)) {
        // 1. Photorealistic 2D Side-View Nepal World Canvas (FULL BLEED — NO 3D)
        Canvas(modifier = Modifier.fillMaxSize().testTag("game_canvas")) {
            // Observe frameTick to redraw at 60 FPS
            if (frameTick >= 0L) {
                drawIntoCanvas { drawCanvas ->
                    renderer.render(
                        canvas = drawCanvas.nativeCanvas,
                        width = size.width,
                        height = size.height,
                        sim = sim,
                        swatch = swatch,
                        input = currentInput,
                        zoomScale = zoomScale,
                        highDetail = save.settings.highDetail,
                    )
                }
            }
        }

        // 2. Top HUD Overlay + Live Hill Elevation Minimap
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left telemetry cluster: Analog Speedometer + Fuel + Passengers + Coins
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AnalogSpeedGauge(
                        speedKmh = hud.speedKmh,
                        maxSpeedKmh = sim.effectiveMaxSpeedKmh,
                        gearLabel = hud.gearLabel,
                        rpmFraction = hud.rpmFraction,
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GlassDarkStrong,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Fuel gauge
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.LocalGasStation,
                                    contentDescription = "Fuel",
                                    tint = if (hud.fuelFraction < 0.25f) NepalCrimson else SaffronGold,
                                    modifier = Modifier.size(14.dp),
                                )
                                LinearProgressIndicator(
                                    progress = { hud.fuelFraction },
                                    modifier = Modifier
                                        .width(38.dp)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = if (hud.fuelFraction < 0.25f) NepalCrimson else PineEmerald,
                                    trackColor = Color(0xFF28333A),
                                )
                            }
                            // Passengers
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.Groups,
                                    contentDescription = "Passengers",
                                    tint = AnnapurnaBlue,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "${hud.passengersOnBoard}/${hud.passengersCapacity}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MistWhite,
                                )
                            }
                            // Coins earned
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.MonetizationOn,
                                    contentDescription = "Coins",
                                    tint = SaffronGold,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "${hud.totalCoins}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SaffronGold,
                                )
                            }
                            // Time Trial clock
                            if (sim.world.mode == GameMode.TIME_TRIAL) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Icon(
                                        imageVector = Icons.Filled.Timer,
                                        contentDescription = "Time remaining",
                                        tint = if (hud.timeRemainingSec < 12f) NepalCrimson else MistWhite,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "${hud.timeRemainingSec.toInt()}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hud.timeRemainingSec < 12f) NepalCrimson else MistWhite,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Center: Live 2D Hill Contour & Route Minimap
                LiveHillMinimap(
                    sim = sim,
                    frameTick = frameTick,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .widthIn(min = 120.dp, max = 270.dp),
                )

                // Right quick utility icons
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HudMiniIcon(
                        icon = Icons.Filled.ZoomIn,
                        contentDescription = "Cycle camera zoom",
                        active = false,
                        testTag = "zoom_button",
                        onClick = viewModel::cycleCameraZoom,
                    )
                    HudMiniIcon(
                        icon = Icons.Filled.Highlight,
                        contentDescription = "Toggle headlights",
                        active = headlightsOn,
                        testTag = "headlights_button",
                        onClick = { headlightsOn = !headlightsOn },
                    )
                    HudMiniIcon(
                        icon = Icons.Filled.SwapHoriz,
                        contentDescription = "Toggle indicators",
                        active = indicatorsOn,
                        testTag = "indicators_button",
                        onClick = { indicatorsOn = !indicatorsOn },
                    )
                    if (sim.world.mode == GameMode.FREE_DRIVE) {
                        HudMiniIcon(
                            icon = Icons.Filled.Cloud,
                            contentDescription = "Change weather",
                            active = false,
                            testTag = "weather_button",
                            onClick = viewModel::cycleWeatherInGame,
                        )
                        HudMiniIcon(
                            icon = Icons.Filled.WbSunny,
                            contentDescription = "Change time of day",
                            active = false,
                            testTag = "time_button",
                            onClick = viewModel::cycleTimeInGame,
                        )
                    }
                    HudMiniIcon(
                        icon = if (save.settings.musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                        contentDescription = "Toggle music",
                        active = save.settings.musicEnabled,
                        testTag = "music_toggle_button",
                        onClick = viewModel::toggleMusic,
                    )
                    HudMiniIcon(
                        icon = Icons.Filled.Pause,
                        contentDescription = "Pause game",
                        active = false,
                        testTag = "pause_button",
                        onClick = viewModel::pauseGame,
                    )
                }
            }

            // Contextual status pill (stop hint / parking accuracy / surface)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0x9E0B1216),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = hud.missionBanner,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MistWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${hud.surfaceLabel} • ${hud.slopeDegrees}°",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = SaffronGold,
                        )
                    }
                }
            }

            // Parking challenge hold bar (only shown when Parking Challenge active)
            if (sim.world.mode == GameMode.PARKING_CHALLENGE && hud.parkingHoldProgress > 0.01f) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xCC0D231A),
                    border = BorderStroke(1.dp, PineEmerald),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "PARKING ${hud.parkingAccuracyPct}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = PineEmerald,
                            fontWeight = FontWeight.Bold,
                        )
                        LinearProgressIndicator(
                            progress = { hud.parkingHoldProgress },
                            modifier = Modifier
                                .width(110.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = PineEmerald,
                            trackColor = Color(0xFF1D3A2D),
                        )
                    }
                }
            }
        }

        // 3. Bottom Controls — Large Realistic Steering Wheel (Left) & Real Hydraulic Pedals (Right)
        // Center corridor stays 100% open so the player's vehicle is ALWAYS clearly visible!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            // Left: Large realistic rotary steering wheel + compact pitch trim buttons
            Row(
                modifier = Modifier.align(Alignment.BottomStart),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RealisticSteeringWheel(
                    onAxisChanged = { axis -> wheelAxis = axis },
                    wheelSize = 152.dp,
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 14.dp),
                ) {
                    TrimTiltButton(
                        label = "◄",
                        contentDescription = "Tilt vehicle left",
                        pressed = steerLeftPressed,
                        testTag = "steer_left_button",
                        onPressedChange = { steerLeftPressed = it },
                    )
                    TrimTiltButton(
                        label = "►",
                        contentDescription = "Tilt vehicle right",
                        pressed = steerRightPressed,
                        testTag = "steer_right_button",
                        onPressedChange = { steerRightPressed = it },
                    )
                }
            }

            // Right: Contextual Door, Air Brake (P), Gear Shifter (D/R), Horn + Realistic Brake & Gas Pedals
            Column(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Upper control row: Contextual DOOR + (P) Air Brake + Gear D/R + Chrome Horn
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (hud.canOpenDoor) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("door_button")
                                .clickable { viewModel.soundEngine.let { sim.toggleDoor(it) } },
                            shape = RoundedCornerShape(10.dp),
                            color = if (hud.doorOpen) PineEmerald else SaffronGold,
                            border = BorderStroke(1.5.dp, Color.White),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DoorSliding,
                                    contentDescription = "Toggle passenger door",
                                    tint = Color(0xFF0D1418),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (hud.doorOpen) "CLOSE" else "DOOR",
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                    color = Color(0xFF0D1418),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    ChromeHornButton(
                        pressed = hornPressed,
                        onPressedChange = { hornPressed = it },
                    )
                    AirBrakeSwitch(
                        engaged = handbrake,
                        onToggle = { handbrake = !handbrake },
                    )
                    GearShifterPill(
                        reverseGear = reverseGear,
                        onToggle = { reverseGear = !reverseGear },
                    )
                }

                // Bottom floor-mounted realistic metal/rubber pedals
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RealisticBrakePedal(
                        pressed = brakePressed,
                        onPressedChange = { brakePressed = it },
                    )
                    RealisticGasPedal(
                        pressed = gasPressed,
                        onPressedChange = { gasPressed = it },
                    )
                }
            }
        }

        // 4. Pause Overlay
        if (sim.outcome == MissionOutcome.PAUSED) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA070B0E)),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(
                    strong = true,
                    borderColor = SaffronGold.copy(alpha = 0.55f),
                    modifier = Modifier.width(300.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "PAUSED",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MistWhite,
                        )
                        Text(
                            text = "${hud.locationName} • ${hud.modeLabel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistMuted,
                        )
                        Button(
                            onClick = viewModel::resumeGame,
                            modifier = Modifier.fillMaxWidth().testTag("resume_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SaffronGold, contentColor = Color(0xFF0E1414)),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("RESUME")
                        }
                        OutlinedButton(
                            onClick = viewModel::retryCurrentRun,
                            modifier = Modifier.fillMaxWidth().testTag("retry_pause_button"),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        ) {
                            Icon(Icons.Filled.Replay, contentDescription = null, tint = MistWhite)
                            Spacer(Modifier.width(6.dp))
                            Text("RESTART", color = MistWhite)
                        }
                        OutlinedButton(
                            onClick = viewModel::exitToMenu,
                            modifier = Modifier.fillMaxWidth().testTag("exit_menu_button"),
                            border = BorderStroke(1.dp, NepalCrimson.copy(alpha = 0.7f)),
                        ) {
                            Text("MAIN MENU", color = NepalCrimson)
                        }
                    }
                }
            }
        }

        // 5. Mission Complete / Failed Summary Dialog
        val summary = hud.summary
        if (summary != null && sim.outcome != MissionOutcome.RUNNING && sim.outcome != MissionOutcome.PAUSED) {
            val won = sim.outcome == MissionOutcome.COMPLETED
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8070B0E)),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(
                    strong = true,
                    borderColor = if (won) PineEmerald else NepalCrimson,
                    modifier = Modifier.width(340.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = summary.headline,
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (won) PineEmerald else NepalCrimson,
                        )
                        if (won) {
                            StarRow(stars = summary.stars, starSizeDp = 28)
                        }
                        Text(
                            text = summary.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistWhite,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            SummaryStat("COINS", "+${summary.coinsEarned}", SaffronGold)
                            SummaryStat("XP", "+${summary.xpEarned}", AnnapurnaBlue)
                            SummaryStat("DIST", "${summary.distanceMeters.toInt()}m", MistWhite)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = viewModel::exitToMenu,
                                modifier = Modifier.weight(1f).testTag("summary_menu_button"),
                            ) {
                                Text("MENU", color = MistWhite)
                            }
                            Button(
                                onClick = viewModel::retryCurrentRun,
                                modifier = Modifier.weight(1f).testTag("summary_retry_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (won) PineEmerald else SaffronGold,
                                    contentColor = Color(0xFF0E1414),
                                ),
                            ) {
                                Text(if (won) "DRIVE AGAIN" else "RETRY")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudMiniIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(
                    if (active) SaffronGold.copy(alpha = 0.9f) else Color(0xC20D1418),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) Color(0xFF0E1414) else MistWhite,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun TrimTiltButton(
    label: String,
    contentDescription: String,
    pressed: Boolean,
    testTag: String,
    onPressedChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag)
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
        color = if (pressed) SaffronGold.copy(alpha = 0.92f) else Color(0xB80E1519),
        border = BorderStroke(1.2.dp, if (pressed) Color.White else Color.White.copy(alpha = 0.25f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = if (pressed) Color(0xFF0E1414) else MistWhite,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MistMuted,
        )
    }
}
