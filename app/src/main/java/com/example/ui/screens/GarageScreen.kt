package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.GameCatalog
import com.example.data.GameRepository
import com.example.data.PlayerSaveState
import com.example.data.VehicleUpgradeState
import com.example.game.VehicleRenderer
import com.example.ui.components.GlassCard
import com.example.ui.components.ScreenTopBar
import com.example.ui.theme.GlassDarkStrong
import com.example.ui.theme.HimalayaCardBorder
import com.example.ui.theme.InkDark
import com.example.ui.theme.MistMuted
import com.example.ui.theme.MistWhite
import com.example.ui.theme.NepalCrimson
import com.example.ui.theme.PineEmerald
import com.example.ui.theme.SaffronGold
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun GarageScreen(
    save: PlayerSaveState,
    garageToast: String?,
    getUpgrade: (String) -> VehicleUpgradeState,
    onClearToast: () -> Unit,
    onSelectOrUnlock: (String) -> Unit,
    onPaintChange: (String, String) -> Unit,
    onUpgrade: (String, GameRepository.UpgradeStat) -> Unit,
    onTestHorn: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var previewVehicleId by remember { mutableStateOf(save.selectedVehicleId) }
    var lightsPreview by remember { mutableStateOf(true) }
    val spec = GameCatalog.vehicleById(previewVehicleId)
    val upgrade = getUpgrade(previewVehicleId)
    val swatch = GameCatalog.paintById(upgrade.paintId)
    val unlocked = save.unlockedVehicleIds.contains(previewVehicleId)
    val isEquipped = save.selectedVehicleId == previewVehicleId

    LaunchedEffect(garageToast) {
        if (garageToast != null) {
            delay(2000)
            onClearToast()
        }
    }

    val infinite = rememberInfiniteTransition(label = "garage_anim")
    val wheelSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "wheel_spin",
    )

    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_bg_pokhara) else null

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = R.drawable.img_bg_pokhara,
            contentDescription = stringResource(R.string.cd_main_menu_bg),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xD8071112), Color(0xCC091315), Color(0xEE060C0D)))),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            ScreenTopBar(
                title = "Garage",
                subtitle = "9 Himalayan Vehicles • Custom Paint & Upgrades",
                coins = save.coins,
                onBack = onBack,
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Left vehicle list
                LazyColumn(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 14.dp),
                ) {
                    items(GameCatalog.vehicles, key = { it.id }) { v ->
                        val isSelected = v.id == previewVehicleId
                        val isOwned = save.unlockedVehicleIds.contains(v.id)
                        GlassCard(
                            strong = isSelected,
                            borderColor = if (isSelected) SaffronGold else HimalayaCardBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { previewVehicleId = v.id }
                                .testTag("garage_vehicle_${v.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = v.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isSelected) SaffronGold else MistWhite,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "${v.category} • ${v.passengerCapacity} seats",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MistMuted,
                                    )
                                }
                                if (isOwned) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Owned",
                                        tint = if (save.selectedVehicleId == v.id) PineEmerald else MistMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = SaffronGold, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("${v.price}", style = MaterialTheme.typography.labelSmall, color = SaffronGold)
                                    }
                                }
                            }
                        }
                    }
                }

                // Right live preview + paint + upgrades
                Column(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Live Showroom Canvas
                    GlassCard(
                        strong = true,
                        borderColor = SaffronGold.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.05f),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val roadY = size.height * 0.78f
                                val nCanvas = drawContext.canvas.nativeCanvas
                                // Asphalt showroom strip
                                val roadPaint = android.graphics.Paint().apply {
                                    color = 0xFF262E31.toInt()
                                }
                                nCanvas.drawRect(0f, roadY, size.width, size.height, roadPaint)
                                roadPaint.color = 0xCCF5B82E.toInt()
                                nCanvas.drawRect(0f, roadY + 12f, size.width, roadY + 15f, roadPaint)

                                val fitScale = (size.width / (spec.bodyLengthPx * 1.95f)).coerceIn(0.85f, 1.55f)
                                VehicleRenderer.drawVehicle(
                                    canvas = nCanvas,
                                    spec = spec,
                                    swatch = swatch,
                                    centerX = size.width * 0.48f,
                                    groundY = roadY + 2f,
                                    pitchRad = sin(wheelSpin) * 0.008f,
                                    suspOffset = sin(wheelSpin * 2f) * 1.5f,
                                    wheelAngleRad = wheelSpin,
                                    doorAnim = 0f,
                                    passengersOnBoard = (spec.passengerCapacity / 3).coerceAtLeast(2),
                                    headlightsOn = lightsPreview,
                                    braking = false,
                                    reversing = false,
                                    blinkIndicator = false,
                                    isNightOrFog = true,
                                    scale = fitScale,
                                )
                            }

                            // Top overlay info + test controls
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column {
                                    Text(spec.name.uppercase(), style = MaterialTheme.typography.headlineMedium, color = MistWhite)
                                    Text(spec.description, style = MaterialTheme.typography.bodyMedium, color = MistMuted)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = { lightsPreview = !lightsPreview },
                                        modifier = Modifier.background(GlassDarkStrong, CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Highlight,
                                            contentDescription = "Preview headlights",
                                            tint = if (lightsPreview) SaffronGold else MistMuted,
                                        )
                                    }
                                    IconButton(
                                        onClick = onTestHorn,
                                        modifier = Modifier
                                            .background(GlassDarkStrong, CircleShape)
                                            .testTag("garage_horn_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.VolumeUp,
                                            contentDescription = "Test horn",
                                            tint = SaffronGold,
                                        )
                                    }
                                }
                            }

                            if (garageToast != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = PineEmerald,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 8.dp),
                                ) {
                                    Text(
                                        text = garageToast,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = InkDark,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Controls: Paint + Upgrades + Action Button
                    GlassCard(
                        strong = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Color Swatches & Select/Unlock Button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("PAINT", style = MaterialTheme.typography.labelSmall, color = MistMuted)
                                    GameCatalog.paintSwatches.forEach { sw ->
                                        val active = sw.id == upgrade.paintId
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(sw.primaryColor)
                                                .border(
                                                    width = if (active) 3.dp else 1.dp,
                                                    color = if (active) SaffronGold else Color.White.copy(alpha = 0.35f),
                                                    shape = CircleShape,
                                                )
                                                .clickable { onPaintChange(spec.id, sw.id) }
                                                .testTag("paint_${sw.id}"),
                                        )
                                    }
                                }

                                Button(
                                    onClick = { onSelectOrUnlock(spec.id) },
                                    enabled = !isEquipped,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (unlocked) PineEmerald else SaffronGold,
                                        contentColor = InkDark,
                                        disabledContainerColor = HimalayaCardBorder,
                                        disabledContentColor = MistMuted,
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("garage_select_button"),
                                ) {
                                    Text(
                                        text = when {
                                            isEquipped -> "EQUIPPED"
                                            unlocked -> "SELECT"
                                            else -> "UNLOCK (${spec.price})"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }

                            // Engine / Brake / Suspension Upgrades
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UpgradePill(
                                    label = "ENGINE",
                                    level = upgrade.engineLevel,
                                    enabled = unlocked,
                                    onUpgrade = { onUpgrade(spec.id, GameRepository.UpgradeStat.ENGINE) },
                                    modifier = Modifier.weight(1f),
                                )
                                UpgradePill(
                                    label = "BRAKES",
                                    level = upgrade.brakeLevel,
                                    enabled = unlocked,
                                    onUpgrade = { onUpgrade(spec.id, GameRepository.UpgradeStat.BRAKES) },
                                    modifier = Modifier.weight(1f),
                                )
                                UpgradePill(
                                    label = "SUSPENSION",
                                    level = upgrade.suspensionLevel,
                                    enabled = unlocked,
                                    onUpgrade = { onUpgrade(spec.id, GameRepository.UpgradeStat.SUSPENSION) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradePill(
    label: String,
    level: Int,
    enabled: Boolean,
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMax = level >= GameCatalog.MAX_UPGRADE_LEVEL
    val cost = GameCatalog.upgradeCost(level)
    Surface(
        modifier = modifier
            .clickable(enabled = enabled && !isMax, onClick = onUpgrade),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF142124),
        border = BorderStroke(1.dp, if (isMax) PineEmerald.copy(alpha = 0.6f) else HimalayaCardBorder),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MistWhite)
                Text("LV $level", style = MaterialTheme.typography.labelSmall, color = SaffronGold)
            }
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { level / GameCatalog.MAX_UPGRADE_LEVEL.toFloat() },
                color = if (isMax) PineEmerald else SaffronGold,
                trackColor = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50)),
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Build, contentDescription = null, tint = MistMuted, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isMax) "MAXED" else if (enabled) "$cost coins" else "LOCKED",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isMax) PineEmerald else if (enabled) SaffronGold else MistMuted,
                )
            }
        }
    }
}
