package com.example.data

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.squareup.moshi.JsonClass

enum class ScreenRoute {
    MAIN_MENU,
    GARAGE,
    LOCATIONS,
    MISSIONS,
    SETTINGS,
    GAME,
}

enum class GameMode(val label: String, val shortLabel: String) {
    FREE_DRIVE("Free Drive", "FREE"),
    PASSENGER_TRANSPORT("Passenger Transport", "PASSENGER"),
    PARKING_CHALLENGE("Parking Challenge", "PARKING"),
    MOUNTAIN_DRIVING("Mountain Driving", "MOUNTAIN"),
    TIME_TRIAL("Time Trial", "TIME TRIAL"),
}

enum class WeatherType(val label: String, val gripFactor: Float, val visibilityAlpha: Float) {
    SUNNY("Sunny", 1.0f, 0.0f),
    CLOUDY("Cloudy", 0.96f, 0.14f),
    RAIN("Rain", 0.68f, 0.28f),
    HEAVY_FOG("Heavy Fog", 0.85f, 0.56f),
}

enum class TimeOfDay(val label: String) {
    MORNING("Morning"),
    AFTERNOON("Afternoon"),
    SUNSET("Sunset"),
    NIGHT("Night"),
}

enum class RoadSurface(val label: String, val gripFactor: Float, val bumpiness: Float) {
    PAVED("Paved Highway", 1.0f, 0.18f),
    GRAVEL("Gravel Road", 0.78f, 0.55f),
    DIRT("Rural Dirt", 0.70f, 0.75f),
    BROKEN("Broken Village", 0.65f, 1.05f),
}

enum class VehicleKind {
    LOCAL_BUS,
    TOURIST_BUS,
    COACH_BUS,
    SCORPIO,
    BOLERO,
    PASSENGER_JEEP,
    PICKUP_TRUCK,
    MINI_BUS,
    RURAL_TEMPO,
}

enum class EngineSoundClass {
    HEAVY_DIESEL_BUS,
    LIGHT_DIESEL_MINI,
    RUGGED_SUV_4X4,
    UTILITY_PICKUP,
}

data class PaintSwatch(
    val id: String,
    val name: String,
    val primaryHex: Long,
    val accentHex: Long,
) {
    val primaryColor: Color get() = Color(primaryHex)
    val accentColor: Color get() = Color(accentHex)
}

data class VehicleSpec(
    val id: String,
    val name: String,
    val category: String,
    val kind: VehicleKind,
    val soundClass: EngineSoundClass,
    val price: Int,
    val defaultPaintId: String,
    val massKg: Float,
    val baseEngineForce: Float,
    val baseBrakeForce: Float,
    val baseMaxSpeedKmh: Float,
    val baseSuspensionStiffness: Float,
    val baseSuspensionDamping: Float,
    val wheelBasePx: Float,
    val wheelRadiusPx: Float,
    val bodyLengthPx: Float,
    val bodyHeightPx: Float,
    val groundClearancePx: Float,
    val passengerCapacity: Int,
    val fuelCapacity: Float,
    val fuelBurnRate: Float,
    val description: String,
    val powerRating: Int,    // 1..100
    val handlingRating: Int, // 1..100
    val comfortRating: Int,  // 1..100
)

data class LocationSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val elevationMeters: Int,
    val primarySurface: RoadSurface,
    val defaultWeather: WeatherType,
    val defaultTime: TimeOfDay,
    val steepnessScale: Float,
    val roughnessScale: Float,
    val terrainSeed: Int,
    val hasTunnels: Boolean,
    val hasSuspensionBridge: Boolean,
    val hasWaterfalls: Boolean,
    val isArid: Boolean,
    val tintHex: Long,
    @DrawableRes val panoramaRes: Int,
    val highlightTag: String,
    val description: String,
)

enum class ParkingStyle(val label: String) {
    BUS_STATION("Bus Station Bay"),
    REVERSE_PARKING("Reverse Parking"),
    JEEP_PARKING("Jeep Bay"),
    NARROW_MOUNTAIN("Narrow Cliff Bay"),
    ROADSIDE_PICKUP("Roadside Pickup Bay"),
    MINI_BUS_BAY("Mini Bus Bay"),
    MARKED_LINES("Marked Lines"),
}

data class MissionSpec(
    val id: String,
    val title: String,
    val mode: GameMode,
    val locationId: String,
    val routeLengthMeters: Float,
    val targetPassengers: Int = 0,
    val timeLimitSec: Float = 0f,
    val parkingStyle: ParkingStyle? = null,
    val weather: WeatherType,
    val timeOfDay: TimeOfDay,
    val difficulty: Int, // 1..5
    val rewardCoins: Int,
    val rewardXp: Int,
    val description: String,
    val suggestedVehicleId: String? = null,
)

@JsonClass(generateAdapter = true)
data class VehicleUpgradeState(
    val engineLevel: Int = 1,
    val brakeLevel: Int = 1,
    val suspensionLevel: Int = 1,
    val paintId: String = "nepal_green",
)

@JsonClass(generateAdapter = true)
data class GameSettings(
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val sfxVolume: Float = 0.85f,
    val musicVolume: Float = 0.45f,
    val highDetail: Boolean = true,
    val autoShift: Boolean = true,
    val cameraZoomMode: Int = 1, // 0=Close, 1=Normal, 2=Wide
    val preferredWeather: String = WeatherType.SUNNY.name,
    val preferredTime: String = TimeOfDay.AFTERNOON.name,
)

@JsonClass(generateAdapter = true)
data class PlayerSaveState(
    val coins: Int = 1200,
    val xp: Int = 0,
    val playerLevel: Int = 1,
    val unlockedVehicleIds: List<String> = listOf("local_bus", "passenger_jeep"),
    val selectedVehicleId: String = "local_bus",
    val selectedLocationId: String = "pokhara",
    val vehicleUpgrades: Map<String, VehicleUpgradeState> = emptyMap(),
    val missionBestStars: Map<String, Int> = emptyMap(),
    val totalDistanceMeters: Float = 0f,
    val totalPassengersDropped: Int = 0,
    val lastDailyRewardDay: Long = -1L,
    val dailyStreak: Int = 0,
    val settings: GameSettings = GameSettings(),
)

enum class SceneryType {
    PINE_TREE,
    BANANA_PLANT,
    BUSH,
    ROCK_OUTCROP,
    TRADITIONAL_HOUSE,
    COLORFUL_HOUSE,
    TEA_SHOP,
    GROCERY_SHOP,
    BUS_STOP,
    FUEL_STATION,
    PRAYER_FLAGS,
    ROAD_SIGN_CURVE,
    ROAD_SIGN_HILL,
    MILE_MARKER,
    WATERFALL_DISTANT,
    STREET_LAMP,
    TUNNEL_SPAN,
    SUSPENSION_BRIDGE,
}

data class SceneryProp(
    val x: Float,
    val type: SceneryType,
    val scale: Float = 1f,
    val variant: Int = 0,
    val spanWidth: Float = 0f,
    val label: String = "",
)

data class WaitingPassenger(
    val id: Int,
    val stopIndex: Int,
    val x: Float,
    val targetX: Float,
    val coatColor: Long,
    val pantColor: Long,
    val scarfColor: Long,
    val hasBackpack: Boolean,
    val hasCap: Boolean,
    val heightScale: Float,
    val state: PassengerState = PassengerState.WAITING,
    val animProgress: Float = 0f,
    val walkPhase: Float = 0f,
)

enum class PassengerState {
    WAITING,
    BOARDING,
    ON_BOARD,
    EXITING,
    DROPPED_OFF,
}

data class RoadStop(
    val index: Int,
    val x: Float,
    val name: String,
    val isPickup: Boolean,
    val isDestination: Boolean,
    val isFuelStop: Boolean = false,
    val completed: Boolean = false,
    val passengerCount: Int = 0,
)

data class ParkingZone(
    val x: Float,
    val lengthPx: Float,
    val style: ParkingStyle,
    val requireReverse: Boolean,
    val holdProgress: Float = 0f, // 0..1
    val accuracyPct: Int = 0,
)

data class CollectibleCoin(
    val x: Float,
    val yOffset: Float,
    val value: Int = 25,
    val collected: Boolean = false,
)

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    var maxLife: Float,
    var size: Float,
    var color: Long,
    var kind: ParticleKind,
)

enum class ParticleKind {
    DUST,
    EXHAUST,
    SPLASH,
    SPARK,
    COIN_POP,
    RAIN_DROP,
}

enum class MissionOutcome {
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED_TIME,
    FAILED_FUEL,
}

data class MissionSummary(
    val outcome: MissionOutcome,
    val stars: Int,
    val coinsEarned: Int,
    val xpEarned: Int,
    val distanceMeters: Float,
    val passengersDropped: Int,
    val parkingAccuracyPct: Int,
    val elapsedSeconds: Float,
    val headline: String,
    val detail: String,
)

data class HudSnapshot(
    val speedKmh: Int = 0,
    val gearLabel: String = "1",
    val rpmFraction: Float = 0.2f,
    val fuelFraction: Float = 1f,
    val distanceMeters: Float = 0f,
    val targetDistanceMeters: Float = 0f,
    val passengersOnBoard: Int = 0,
    val passengersCapacity: Int = 24,
    val passengersDelivered: Int = 0,
    val passengersGoal: Int = 0,
    val coinsThisRun: Int = 0,
    val totalCoins: Int = 0,
    val timeRemainingSec: Float = 0f,
    val elapsedSeconds: Float = 0f,
    val slopeDegrees: Int = 0,
    val surfaceLabel: String = "Paved Highway",
    val locationName: String = "Pokhara",
    val modeLabel: String = "Free Drive",
    val missionTitle: String = "",
    val missionBanner: String = "",
    val nearStopName: String = "",
    val canOpenDoor: Boolean = false,
    val doorOpen: Boolean = false,
    val isBoardingOrExiting: Boolean = false,
    val headlightsOn: Boolean = false,
    val indicatorsOn: Boolean = false,
    val reverseGear: Boolean = false,
    val handbrakeOn: Boolean = false,
    val weather: WeatherType = WeatherType.SUNNY,
    val timeOfDay: TimeOfDay = TimeOfDay.AFTERNOON,
    val parkingZoneDistancePx: Float? = null,
    val parkingAccuracyPct: Int = 0,
    val parkingHoldProgress: Float = 0f,
    val parkingRequireReverse: Boolean = false,
    val outcome: MissionOutcome = MissionOutcome.RUNNING,
    val summary: MissionSummary? = null,
)
