package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ScreenRoute
import com.example.ui.GameViewModel
import com.example.ui.screens.GameScreen
import com.example.ui.screens.GarageScreen
import com.example.ui.screens.LocationsScreen
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.HimalayaObsidian
import com.example.ui.theme.NepalHillDriveTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Immersive fullscreen for landscape driving simulator
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        setContent {
            NepalHillDriveTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = HimalayaObsidian,
                ) {
                    val screen by viewModel.currentScreen.collectAsStateWithLifecycle()
                    val save by viewModel.saveState.collectAsStateWithLifecycle()
                    val sim by viewModel.activeSim.collectAsStateWithLifecycle()
                    val dailyMsg by viewModel.dailyRewardMessage.collectAsStateWithLifecycle()
                    val garageToast by viewModel.garageToast.collectAsStateWithLifecycle()

                    Crossfade(targetState = screen, label = "screen_transition") { route ->
                        when (route) {
                            ScreenRoute.MAIN_MENU -> MainMenuScreen(
                                save = save,
                                dailyRewardAvailable = viewModel.repository.isDailyRewardAvailable(),
                                dailyRewardMessage = dailyMsg,
                                onDismissDailyMessage = viewModel::dismissDailyRewardMessage,
                                onQuickPlay = viewModel::quickPlay,
                                onFreeDrive = { viewModel.startFreeDrive() },
                                onClaimDailyReward = viewModel::claimDailyReward,
                                onNavigate = viewModel::navigateTo,
                            )

                            ScreenRoute.GARAGE -> GarageScreen(
                                save = save,
                                garageToast = garageToast,
                                getUpgrade = viewModel::getUpgrade,
                                onClearToast = viewModel::clearGarageToast,
                                onSelectOrUnlock = viewModel::selectOrUnlockVehicle,
                                onPaintChange = viewModel::paintVehicle,
                                onUpgrade = viewModel::upgradeVehicle,
                                onTestHorn = viewModel::testHorn,
                                onBack = viewModel::navigateBack,
                            )

                            ScreenRoute.LOCATIONS -> LocationsScreen(
                                save = save,
                                onSelectAndDrive = { locId -> viewModel.startFreeDrive(locId) },
                                onBack = viewModel::navigateBack,
                            )

                            ScreenRoute.MISSIONS -> MissionsScreen(
                                save = save,
                                onStartMission = viewModel::startMission,
                                onBack = viewModel::navigateBack,
                            )

                            ScreenRoute.SETTINGS -> SettingsScreen(
                                save = save,
                                onUpdateSettings = viewModel::updateSettings,
                                onResetProgress = viewModel::resetProgress,
                                onBack = viewModel::navigateBack,
                            )

                            ScreenRoute.GAME -> {
                                val active = sim
                                if (active != null) {
                                    GameScreen(
                                        sim = active,
                                        save = save,
                                        renderer = viewModel.worldRenderer,
                                        viewModel = viewModel,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        viewModel.pauseAudioForLifecycle()
        super.onPause()
    }
}
