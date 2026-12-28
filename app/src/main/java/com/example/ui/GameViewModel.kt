package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.data.GameCatalog
import com.example.data.GameMode
import com.example.data.GameRepository
import com.example.data.GameSettings
import com.example.data.MissionOutcome
import com.example.data.MissionSpec
import com.example.data.PlayerSaveState
import com.example.data.ScreenRoute
import com.example.data.TimeOfDay
import com.example.data.VehicleUpgradeState
import com.example.data.WeatherType
import com.example.game.ActiveSimulation
import com.example.game.ControlInput
import com.example.game.SoundEngine
import com.example.game.TerrainGenerator
import com.example.game.WorldRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GameViewModel(app: Application) : AndroidViewModel(app) {

    val repository = GameRepository(app.applicationContext)
    val saveState: StateFlow<PlayerSaveState> = repository.state
    val soundEngine = SoundEngine()
    val worldRenderer = WorldRenderer(app.applicationContext)

    private val _currentScreen = MutableStateFlow(ScreenRoute.MAIN_MENU)
    val currentScreen: StateFlow<ScreenRoute> = _currentScreen.asStateFlow()

    private val _activeSim = MutableStateFlow<ActiveSimulation?>(null)
    val activeSim: StateFlow<ActiveSimulation?> = _activeSim.asStateFlow()

    private val _dailyRewardMessage = MutableStateFlow<String?>(null)
    val dailyRewardMessage: StateFlow<String?> = _dailyRewardMessage.asStateFlow()

    private val _garageToast = MutableStateFlow<String?>(null)
    val garageToast: StateFlow<String?> = _garageToast.asStateFlow()

    private var lastMissionPlayed: MissionSpec? = null
    private var lastLocationPlayed: String = "pokhara"
    private var rewardRecordedForRun = false

    init {
        val settings = saveState.value.settings
        soundEngine.sfxEnabled = settings.soundEnabled
        soundEngine.musicEnabled = settings.musicEnabled
        soundEngine.sfxVolume = settings.sfxVolume
        soundEngine.musicVolume = settings.musicVolume
        soundEngine.start()
    }

    fun navigateTo(route: ScreenRoute) {
        soundEngine.playClick()
        if (route != ScreenRoute.GAME) {
            soundEngine.updateDrivingState(
                active = false,
                rpmFraction = 0f,
                throttle = 0f,
                vehicleClass = GameCatalog.vehicleById(saveState.value.selectedVehicleId).soundClass,
                horn = false,
                brakingHard = false,
                rain = 0f,
                indicatorBlinkEdge = false,
            )
        }
        _currentScreen.value = route
    }

    fun navigateBack() {
        soundEngine.playClick()
        if (_currentScreen.value == ScreenRoute.GAME) {
            pauseGame()
            return
        }
        _currentScreen.value = ScreenRoute.MAIN_MENU
    }

    fun quickPlay() {
        val firstMission = GameCatalog.missions.firstOrNull {
            (saveState.value.missionBestStars[it.id] ?: 0) == 0
        } ?: GameCatalog.missions.first()
        startMission(firstMission)
    }

    fun startFreeDrive(locationId: String = saveState.value.selectedLocationId) {
        soundEngine.playClick()
        repository.selectLocation(locationId)
        val settings = saveState.value.settings
        val weather = runCatching { WeatherType.valueOf(settings.preferredWeather) }
            .getOrDefault(GameCatalog.locationById(locationId).defaultWeather)
        val time = runCatching { TimeOfDay.valueOf(settings.preferredTime) }
            .getOrDefault(GameCatalog.locationById(locationId).defaultTime)
        launchSimulation(GameMode.FREE_DRIVE, locationId, null, weather, time)
    }

    fun startMission(mission: MissionSpec) {
        soundEngine.playClick()
        repository.selectLocation(mission.locationId)
        launchSimulation(mission.mode, mission.locationId, mission, mission.weather, mission.timeOfDay)
    }

    fun retryCurrentRun() {
        soundEngine.playClick()
        val m = lastMissionPlayed
        if (m != null) startMission(m) else startFreeDrive(lastLocationPlayed)
    }

    private fun launchSimulation(
        mode: GameMode,
        locationId: String,
        mission: MissionSpec?,
        weather: WeatherType,
        timeOfDay: TimeOfDay,
    ) {
        val save = saveState.value
        val location = GameCatalog.locationById(locationId)
        val vehicle = GameCatalog.vehicleById(save.selectedVehicleId)
        val upgrades = repository.getUpgradeState(vehicle.id)
        val world = TerrainGenerator.generate(location, mode, mission)
        rewardRecordedForRun = false
        lastMissionPlayed = mission
        lastLocationPlayed = locationId
        _activeSim.value = ActiveSimulation(
            world = world,
            vehicle = vehicle,
            upgrades = upgrades,
            weather = weather,
            timeOfDay = timeOfDay,
            totalCoinsStart = save.coins,
        )
        _currentScreen.value = ScreenRoute.GAME
    }

    fun pauseGame() {
        val sim = _activeSim.value ?: return
        if (sim.outcome == MissionOutcome.RUNNING) {
            sim.outcome = MissionOutcome.PAUSED
            soundEngine.updateDrivingState(false, 0f, 0f, sim.vehicle.soundClass, false, false, 0f, false)
        }
    }

    fun resumeGame() {
        val sim = _activeSim.value ?: return
        if (sim.outcome == MissionOutcome.PAUSED) sim.outcome = MissionOutcome.RUNNING
    }

    fun exitToMenu() {
        val sim = _activeSim.value
        if (sim != null && !rewardRecordedForRun && sim.world.mode == GameMode.FREE_DRIVE) {
            repository.recordRunReward(
                coinsEarned = sim.coinsThisRun,
                xpEarned = (sim.distanceMeters / 12f).toInt(),
                distanceMeters = sim.distanceMeters,
                passengersDropped = sim.passengersDelivered,
            )
            rewardRecordedForRun = true
        }
        _activeSim.value = null
        navigateTo(ScreenRoute.MAIN_MENU)
    }

    fun onMissionFinishedIfNeeded(sim: ActiveSimulation) {
        if (rewardRecordedForRun) return
        val sum = sim.summary ?: return
        rewardRecordedForRun = true
        repository.recordRunReward(
            coinsEarned = sum.coinsEarned,
            xpEarned = sum.xpEarned,
            distanceMeters = sum.distanceMeters,
            passengersDropped = sum.passengersDropped,
            missionId = sim.world.mission?.id,
            stars = sum.stars,
        )
    }

    private fun cloneSimWithEnv(sim: ActiveSimulation, weather: WeatherType, time: TimeOfDay): ActiveSimulation {
        return ActiveSimulation(sim.world, sim.vehicle, sim.upgrades, weather, time, saveState.value.coins).apply {
            vehicleX = sim.vehicleX
            vehicleY = sim.vehicleY
            vx = sim.vx
            pitchRad = sim.pitchRad
            wheelAngleRad = sim.wheelAngleRad
            fuel = sim.fuel
            distanceMeters = sim.distanceMeters
            elapsedSeconds = sim.elapsedSeconds
            passengersOnBoard = sim.passengersOnBoard
            passengersDelivered = sim.passengersDelivered
            coinsThisRun = sim.coinsThisRun
            doorOpen = sim.doorOpen
            doorAnim = sim.doorAnim
            cameraX = sim.cameraX
            cameraY = sim.cameraY
            stops.clear(); stops.addAll(sim.stops)
            passengers.clear(); passengers.addAll(sim.passengers)
            coins.clear(); coins.addAll(sim.coins)
            parkingZone = sim.parkingZone
        }
    }

    fun cycleWeatherInGame() {
        val sim = _activeSim.value ?: return
        val all = WeatherType.entries
        val next = all[(all.indexOf(sim.weather) + 1) % all.size]
        repository.updateSettings { it.copy(preferredWeather = next.name) }
        _activeSim.value = cloneSimWithEnv(sim, next, sim.timeOfDay)
    }

    fun cycleTimeInGame() {
        val sim = _activeSim.value ?: return
        val all = TimeOfDay.entries
        val next = all[(all.indexOf(sim.timeOfDay) + 1) % all.size]
        repository.updateSettings { it.copy(preferredTime = next.name) }
        _activeSim.value = cloneSimWithEnv(sim, sim.weather, next)
    }

    fun cycleCameraZoom() {
        soundEngine.playClick()
        repository.updateSettings { it.copy(cameraZoomMode = (it.cameraZoomMode + 1) % 3) }
    }

    fun toggleMusic() {
        val next = !saveState.value.settings.musicEnabled
        soundEngine.musicEnabled = next
        repository.updateSettings { it.copy(musicEnabled = next) }
        soundEngine.playClick()
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        repository.updateSettings(transform)
        val s = saveState.value.settings
        soundEngine.sfxEnabled = s.soundEnabled
        soundEngine.musicEnabled = s.musicEnabled
        soundEngine.sfxVolume = s.sfxVolume
        soundEngine.musicVolume = s.musicVolume
    }

    fun claimDailyReward() {
        val earned = repository.claimDailyReward()
        if (earned > 0) {
            soundEngine.playVictory()
            _dailyRewardMessage.value = "Daily Reward Claimed: +$earned Coins (Day ${saveState.value.dailyStreak})"
        } else {
            _dailyRewardMessage.value = "Today's reward already claimed. Return tomorrow!"
        }
    }

    fun dismissDailyRewardMessage() { _dailyRewardMessage.value = null }

    fun getUpgrade(vehicleId: String): VehicleUpgradeState = repository.getUpgradeState(vehicleId)

    fun selectOrUnlockVehicle(vehicleId: String) {
        val save = saveState.value
        if (save.unlockedVehicleIds.contains(vehicleId)) {
            repository.selectVehicle(vehicleId)
            soundEngine.playClick()
            _garageToast.value = "Selected ${GameCatalog.vehicleById(vehicleId).name}"
        } else {
            val ok = repository.unlockVehicle(vehicleId)
            if (ok) {
                soundEngine.playVictory()
                _garageToast.value = "Unlocked ${GameCatalog.vehicleById(vehicleId).name}!"
            } else {
                soundEngine.playClick()
                _garageToast.value = "Not enough coins yet."
            }
        }
    }

    fun paintVehicle(vehicleId: String, paintId: String) {
        repository.setVehiclePaint(vehicleId, paintId)
        soundEngine.playClick()
    }

    fun upgradeVehicle(vehicleId: String, stat: GameRepository.UpgradeStat) {
        val ok = repository.upgradeVehicleStat(vehicleId, stat)
        if (ok) {
            soundEngine.playCoin()
            _garageToast.value = "${stat.name.lowercase().replaceFirstChar { it.uppercase() }} upgraded!"
        } else {
            soundEngine.playClick()
            _garageToast.value = "Max level or insufficient coins."
        }
    }

    fun clearGarageToast() { _garageToast.value = null }
    fun testHorn() { soundEngine.triggerHornPulse() }
    fun resetProgress() { repository.resetProgress(); soundEngine.playClick() }

    fun pauseAudioForLifecycle() {
        soundEngine.updateDrivingState(false, 0f, 0f, GameCatalog.vehicleById(saveState.value.selectedVehicleId).soundClass, false, false, 0f, false)
    }

    override fun onCleared() {
        soundEngine.release()
        super.onCleared()
    }

    fun stepSimulation(dt: Float, input: ControlInput) {
        val sim = _activeSim.value ?: return
        sim.step(dt, input, soundEngine)
        if (sim.outcome != MissionOutcome.RUNNING && sim.outcome != MissionOutcome.PAUSED) {
            onMissionFinishedIfNeeded(sim)
        }
    }
}
