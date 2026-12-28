package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.data.PlayerSaveState
import com.example.data.ScreenRoute
import com.example.ui.components.CoinsBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.LevelBadge
import com.example.ui.theme.GlassDarkStrong
import com.example.ui.theme.HimalayaCardBorder
import com.example.ui.theme.InkDark
import com.example.ui.theme.MistMuted
import com.example.ui.theme.MistWhite
import com.example.ui.theme.NepalCrimson
import com.example.ui.theme.PineEmerald
import com.example.ui.theme.SaffronGold

@Composable
fun MainMenuScreen(
    save: PlayerSaveState,
    dailyRewardAvailable: Boolean,
    dailyRewardMessage: String?,
    onDismissDailyMessage: () -> Unit,
    onQuickPlay: () -> Unit,
    onFreeDrive: () -> Unit,
    onClaimDailyReward: () -> Unit,
    onNavigate: (ScreenRoute) -> Unit,
) {
    val selectedLocation = GameCatalog.locationById(save.selectedLocationId)
    val selectedVehicle = GameCatalog.vehicleById(save.selectedVehicleId)

    val infiniteTransition = rememberInfiniteTransition(label = "bg_pan")
    val panScale by infiniteTransition.animateFloat(
        initialValue = 1.04f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse),
        label = "pan_scale",
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_bg_pokhara)
    } else null

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed photorealistic Nepal landscape background
        AsyncImage(
            model = selectedLocation.panoramaRes,
            contentDescription = stringResource(R.string.cd_main_menu_bg),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = panScale
                    scaleY = panScale
                },
        )

        // Cinematic dark gradient scrim for crisp UI legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xD8071112),
                            Color(0x99081416),
                            Color(0x55081416),
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x66000000), Color.Transparent, Color(0xBB050B0C)),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Status Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LevelBadge(level = save.playerLevel)
                    CoinsBadge(coins = save.coins)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (dailyRewardAvailable) NepalCrimson else GlassDarkStrong,
                        border = BorderStroke(1.dp, if (dailyRewardAvailable) SaffronGold else HimalayaCardBorder),
                        modifier = Modifier
                            .clickable(onClick = onClaimDailyReward)
                            .testTag("daily_reward_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = "Daily Reward",
                                tint = if (dailyRewardAvailable) MistWhite else SaffronGold,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (dailyRewardAvailable) "CLAIM GIFT" else "DAY ${save.dailyStreak}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistWhite,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = GlassDarkStrong,
                        border = BorderStroke(1.dp, HimalayaCardBorder),
                        modifier = Modifier
                            .clickable { onNavigate(ScreenRoute.SETTINGS) }
                            .testTag("settings_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = MistWhite,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "SETTINGS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistWhite,
                            )
                        }
                    }
                }
            }

            // Center Hero Brand + Right Menu Tiles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left Title + Primary Play CTA
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NepalCrimson,
                    ) {
                        Text(
                            text = "PHOTOREALISTIC 2D SIMULATOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistWhite,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "NEPAL HILL\nDRIVING",
                        style = MaterialTheme.typography.displayLarge,
                        color = MistWhite,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsBus,
                            contentDescription = null,
                            tint = SaffronGold,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${selectedVehicle.name}  •  ${selectedLocation.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = SaffronGold,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onQuickPlay,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SaffronGold, contentColor = InkDark),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("play_game_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "PLAY GAME",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PineEmerald.copy(alpha = 0.92f),
                            modifier = Modifier
                                .height(54.dp)
                                .clickable(onClick = onFreeDrive)
                                .testTag("free_drive_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Explore, contentDescription = null, tint = InkDark)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "FREE DRIVE",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = InkDark,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(20.dp))

                // Right Navigation Hub Grid (Garage, Maps, Missions, Settings)
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MenuTileCard(
                            title = "GARAGE",
                            subtitle = "${save.unlockedVehicleIds.size}/9 Vehicles",
                            icon = Icons.Filled.Garage,
                            accent = SaffronGold,
                            onClick = { onNavigate(ScreenRoute.GARAGE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("garage_button"),
                        )
                        MenuTileCard(
                            title = "MAP",
                            subtitle = selectedLocation.name,
                            icon = Icons.Filled.Map,
                            accent = PineEmerald,
                            onClick = { onNavigate(ScreenRoute.LOCATIONS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("locations_button"),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MenuTileCard(
                            title = "MISSIONS",
                            subtitle = "${save.missionBestStars.size}/${GameCatalog.missions.size} Cleared",
                            icon = Icons.Filled.Flag,
                            accent = NepalCrimson,
                            onClick = { onNavigate(ScreenRoute.MISSIONS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("missions_button"),
                        )
                        MenuTileCard(
                            title = "VEHICLES",
                            subtitle = "Paint & Upgrades",
                            icon = Icons.Filled.DirectionsBus,
                            accent = Color(0xFF38BDF8),
                            onClick = { onNavigate(ScreenRoute.GARAGE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vehicles_button"),
                        )
                    }
                }
            }

            // Bottom subtle stats line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Distance: ${"%.1f".format(save.totalDistanceMeters / 1000f)} km   •   Passengers: ${save.totalPassengersDropped}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistMuted,
                )
                Text(
                    text = "Pokhara • Mustang • Rural Nepal • Highway • Hills",
                    style = MaterialTheme.typography.labelSmall,
                    color = MistMuted.copy(alpha = 0.85f),
                )
            }
        }
    }

    if (dailyRewardMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissDailyMessage,
            title = { Text("Daily Reward", style = MaterialTheme.typography.headlineMedium) },
            text = { Text(dailyRewardMessage, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = onDismissDailyMessage) { Text("OK", color = SaffronGold) }
            },
        )
    }
}

@Composable
private fun MenuTileCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier
            .height(92.dp)
            .clickable(onClick = onClick),
        strong = true,
        borderColor = accent.copy(alpha = 0.48f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(26.dp),
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accent, RoundedCornerShape(50)),
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MistWhite,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistMuted,
                    maxLines = 1,
                )
            }
        }
    }
}
