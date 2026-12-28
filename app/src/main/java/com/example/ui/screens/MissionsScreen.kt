package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.GameCatalog
import com.example.data.GameMode
import com.example.data.MissionSpec
import com.example.data.PlayerSaveState
import com.example.ui.components.GlassCard
import com.example.ui.components.ScreenTopBar
import com.example.ui.components.StarRow
import com.example.ui.theme.GlassDarkStrong
import com.example.ui.theme.HimalayaCardBorder
import com.example.ui.theme.InkDark
import com.example.ui.theme.MistMuted
import com.example.ui.theme.MistWhite
import com.example.ui.theme.NepalCrimson
import com.example.ui.theme.PineEmerald
import com.example.ui.theme.SaffronGold

@Composable
fun MissionsScreen(
    save: PlayerSaveState,
    onStartMission: (MissionSpec) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var selectedFilter by remember { mutableStateOf<GameMode?>(null) }

    val filters: List<Pair<String, GameMode?>> = listOf(
        "ALL" to null,
        "PASSENGER" to GameMode.PASSENGER_TRANSPORT,
        "PARKING" to GameMode.PARKING_CHALLENGE,
        "MOUNTAIN" to GameMode.MOUNTAIN_DRIVING,
        "TIME TRIAL" to GameMode.TIME_TRIAL,
    )

    val filtered = GameCatalog.missions.filter { selectedFilter == null || it.mode == selectedFilter }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF0A1415), Color(0xFF060B0C)))),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            ScreenTopBar(
                title = "Missions & Modes",
                subtitle = "Passenger Transport • Parking • Mountain • Time Trial",
                coins = save.coins,
                onBack = onBack,
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                items(filters) { (label, mode) ->
                    val active = selectedFilter == mode
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (active) SaffronGold else GlassDarkStrong,
                        border = BorderStroke(1.dp, if (active) SaffronGold else HimalayaCardBorder),
                        modifier = Modifier
                            .clickable { selectedFilter = mode }
                            .testTag("mission_filter_$label"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) InkDark else MistWhite,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 250.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filtered, key = { it.id }) { m ->
                    val loc = GameCatalog.locationById(m.locationId)
                    val bestStars = save.missionBestStars[m.id] ?: 0
                    val modeColor = when (m.mode) {
                        GameMode.PASSENGER_TRANSPORT -> PineEmerald
                        GameMode.PARKING_CHALLENGE -> SaffronGold
                        GameMode.MOUNTAIN_DRIVING -> NepalCrimson
                        else -> Color(0xFF38BDF8)
                    }

                    GlassCard(
                        strong = true,
                        borderColor = if (bestStars > 0) PineEmerald.copy(alpha = 0.55f) else HimalayaCardBorder,
                        modifier = Modifier
                            .clickable { onStartMission(m) }
                            .testTag("mission_${m.id}"),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = modeColor.copy(alpha = 0.22f),
                                ) {
                                    Text(
                                        text = m.mode.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = modeColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                StarRow(stars = bestStars, starSizeDp = 15)
                            }
                            Text(m.title, style = MaterialTheme.typography.titleLarge, color = MistWhite, maxLines = 1)
                            Text(
                                "${loc.name} • ${m.weather.label} • ${m.timeOfDay.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SaffronGold,
                            )
                            Text(m.description, style = MaterialTheme.typography.bodyMedium, color = MistMuted, maxLines = 2)
                            Spacer(Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = SaffronGold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+${m.rewardCoins}", style = MaterialTheme.typography.labelLarge, color = SaffronGold)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SaffronGold,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = InkDark, modifier = Modifier.size(15.dp))
                                        Text("START", style = MaterialTheme.typography.labelSmall, color = InkDark)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
