package com.example.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GameRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val adapter = moshi.adapter(PlayerSaveState::class.java)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<PlayerSaveState> = _state.asStateFlow()

    private fun load(): PlayerSaveState {
        val raw = prefs.getString(KEY_SAVE, null) ?: return PlayerSaveState()
        return runCatching { adapter.fromJson(raw) ?: PlayerSaveState() }.getOrDefault(PlayerSaveState())
    }

    private fun persist(newState: PlayerSaveState) {
        _state.value = newState
        runCatching {
            prefs.edit().putString(KEY_SAVE, adapter.toJson(newState)).apply()
        }
    }

    fun update(transform: (PlayerSaveState) -> PlayerSaveState) {
        persist(transform(_state.value))
    }

    fun getUpgradeState(vehicleId: String): VehicleUpgradeState {
        val current = _state.value
        val existing = current.vehicleUpgrades[vehicleId]
        if (existing != null) return existing
        val defaultPaint = GameCatalog.vehicleById(vehicleId).defaultPaintId
        return VehicleUpgradeState(paintId = defaultPaint)
    }

    fun selectVehicle(vehicleId: String) {
        if (!_state.value.unlockedVehicleIds.contains(vehicleId)) return
        update { it.copy(selectedVehicleId = vehicleId) }
    }

    fun unlockVehicle(vehicleId: String): Boolean {
        val spec = GameCatalog.vehicleById(vehicleId)
        val cur = _state.value
        if (cur.unlockedVehicleIds.contains(vehicleId)) return true
        if (cur.coins < spec.price) return false
        update {
            it.copy(
                coins = it.coins - spec.price,
                unlockedVehicleIds = it.unlockedVehicleIds + vehicleId,
                selectedVehicleId = vehicleId,
            )
        }
        return true
    }

    fun setVehiclePaint(vehicleId: String, paintId: String) {
        update { cur ->
            val u = getUpgradeState(vehicleId).copy(paintId = paintId)
            cur.copy(vehicleUpgrades = cur.vehicleUpgrades + (vehicleId to u))
        }
    }

    fun upgradeVehicleStat(vehicleId: String, stat: UpgradeStat): Boolean {
        val cur = _state.value
        val u = getUpgradeState(vehicleId)
        val currentLevel = when (stat) {
            UpgradeStat.ENGINE -> u.engineLevel
            UpgradeStat.BRAKES -> u.brakeLevel
            UpgradeStat.SUSPENSION -> u.suspensionLevel
        }
        if (currentLevel >= GameCatalog.MAX_UPGRADE_LEVEL) return false
        val cost = GameCatalog.upgradeCost(currentLevel)
        if (cur.coins < cost) return false
        val nextU = when (stat) {
            UpgradeStat.ENGINE -> u.copy(engineLevel = currentLevel + 1)
            UpgradeStat.BRAKES -> u.copy(brakeLevel = currentLevel + 1)
            UpgradeStat.SUSPENSION -> u.copy(suspensionLevel = currentLevel + 1)
        }
        update {
            it.copy(
                coins = it.coins - cost,
                vehicleUpgrades = it.vehicleUpgrades + (vehicleId to nextU),
            )
        }
        return true
    }

    fun selectLocation(locationId: String) {
        update { it.copy(selectedLocationId = locationId) }
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        update { it.copy(settings = transform(it.settings)) }
    }

    fun recordRunReward(
        coinsEarned: Int,
        xpEarned: Int,
        distanceMeters: Float,
        passengersDropped: Int,
        missionId: String? = null,
        stars: Int = 0,
    ) {
        update { cur ->
            var newXp = cur.xp + xpEarned
            var newLevel = cur.playerLevel
            while (newXp >= GameCatalog.xpForNextLevel(newLevel)) {
                newXp -= GameCatalog.xpForNextLevel(newLevel)
                newLevel++
            }
            val updatedStars = if (missionId != null && stars > 0) {
                val prev = cur.missionBestStars[missionId] ?: 0
                if (stars > prev) cur.missionBestStars + (missionId to stars) else cur.missionBestStars
            } else {
                cur.missionBestStars
            }
            cur.copy(
                coins = cur.coins + coinsEarned,
                xp = newXp,
                playerLevel = newLevel,
                totalDistanceMeters = cur.totalDistanceMeters + distanceMeters,
                totalPassengersDropped = cur.totalPassengersDropped + passengersDropped,
                missionBestStars = updatedStars,
            )
        }
    }

    fun isDailyRewardAvailable(): Boolean {
        val today = System.currentTimeMillis() / MILLIS_PER_DAY
        return _state.value.lastDailyRewardDay < today
    }

    fun claimDailyReward(): Int {
        val today = System.currentTimeMillis() / MILLIS_PER_DAY
        val cur = _state.value
        if (cur.lastDailyRewardDay >= today) return 0
        val streak = if (cur.lastDailyRewardDay == today - 1) cur.dailyStreak + 1 else 1
        val reward = 200 + (streak.coerceAtMost(7) - 1) * 75
        update {
            it.copy(
                coins = it.coins + reward,
                lastDailyRewardDay = today,
                dailyStreak = streak,
            )
        }
        return reward
    }

    fun resetProgress() {
        persist(PlayerSaveState())
    }

    enum class UpgradeStat { ENGINE, BRAKES, SUSPENSION }

    companion object {
        private const val PREFS_NAME = "nepal_hill_drive_prefs"
        private const val KEY_SAVE = "player_save_v1"
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}
