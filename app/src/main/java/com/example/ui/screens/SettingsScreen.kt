package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.GameSettings
import com.example.data.PlayerSaveState
import com.example.data.TimeOfDay
import com.example.data.WeatherType
import com.example.ui.components.GlassCard
import com.example.ui.components.ScreenTopBar
import com.example.ui.theme.GlassDarkStrong
import com.example.ui.theme.HimalayaCardBorder
import com.example.ui.theme.InkDark
import com.example.ui.theme.MistMuted
import com.example.ui.theme.MistWhite
import com.example.ui.theme.NepalCrimson
import com.example.ui.theme.SaffronGold

@Composable
fun SettingsScreen(
    save: PlayerSaveState,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onResetProgress: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val s = save.settings
    var showResetConfirm by remember { mutableStateOf(false) }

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
                title = "Settings",
                subtitle = "Audio, Music, Weather & Graphics",
                coins = save.coins,
                onBack = onBack,
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Audio & Music Card
                GlassCard(strong = true, modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("SOUND & MUSIC", style = MaterialTheme.typography.titleLarge, color = SaffronGold)
                        ToggleRow(
                            label = "Engine & SFX",
                            checked = s.soundEnabled,
                            onChange = { v -> onUpdateSettings { it.copy(soundEnabled = v) } },
                        )
                        Text("SFX Volume (${(s.sfxVolume * 100).toInt()}%)", style = MaterialTheme.typography.bodyMedium, color = MistMuted)
                        Slider(
                            value = s.sfxVolume,
                            onValueChange = { v -> onUpdateSettings { it.copy(sfxVolume = v) } },
                            colors = SliderDefaults.colors(thumbColor = SaffronGold, activeTrackColor = SaffronGold),
                        )
                        ToggleRow(
                            label = "Nepali Background Music",
                            checked = s.musicEnabled,
                            onChange = { v -> onUpdateSettings { it.copy(musicEnabled = v) } },
                        )
                        Text("Music Volume (${(s.musicVolume * 100).toInt()}%)", style = MaterialTheme.typography.bodyMedium, color = MistMuted)
                        Slider(
                            value = s.musicVolume,
                            onValueChange = { v -> onUpdateSettings { it.copy(musicVolume = v) } },
                            colors = SliderDefaults.colors(thumbColor = SaffronGold, activeTrackColor = SaffronGold),
                        )
                    }
                }

                // Environment & Display Card
                GlassCard(strong = true, modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("FREE DRIVE ENVIRONMENT", style = MaterialTheme.typography.titleLarge, color = SaffronGold)
                        Text("Default Weather", style = MaterialTheme.typography.bodyMedium, color = MistMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WeatherType.entries.forEach { w ->
                                val active = s.preferredWeather == w.name
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) SaffronGold else GlassDarkStrong,
                                    border = BorderStroke(1.dp, if (active) SaffronGold else HimalayaCardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onUpdateSettings { it.copy(preferredWeather = w.name) } },
                                ) {
                                    Text(
                                        text = w.label.split(" ").last(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) InkDark else MistWhite,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    )
                                }
                            }
                        }

                        Text("Time of Day", style = MaterialTheme.typography.bodyMedium, color = MistMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TimeOfDay.entries.forEach { t ->
                                val active = s.preferredTime == t.name
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) SaffronGold else GlassDarkStrong,
                                    border = BorderStroke(1.dp, if (active) SaffronGold else HimalayaCardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onUpdateSettings { it.copy(preferredTime = t.name) } },
                                ) {
                                    Text(
                                        text = t.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) InkDark else MistWhite,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    )
                                }
                            }
                        }

                        ToggleRow(
                            label = "High Weather Detail",
                            checked = s.highDetail,
                            onChange = { v -> onUpdateSettings { it.copy(highDetail = v) } },
                        )

                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { showResetConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = NepalCrimson, contentColor = MistWhite),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reset_progress_button"),
                        ) {
                            Text("RESET SAVED PROGRESS", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Progress?") },
            text = { Text("This clears all coins, unlocked vehicles, upgrades, and mission stars stored on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    onResetProgress()
                    showResetConfirm = false
                }) { Text("RESET", color = NepalCrimson) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("CANCEL") }
            },
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MistWhite)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = InkDark, checkedTrackColor = SaffronGold),
        )
    }
}
