package com.example.game

import com.example.data.CollectibleCoin
import com.example.data.GameMode
import com.example.data.LocationSpec
import com.example.data.MissionSpec
import com.example.data.ParkingZone
import com.example.data.PassengerState
import com.example.data.RoadStop
import com.example.data.RoadSurface
import com.example.data.SceneryProp
import com.example.data.SceneryType
import com.example.data.WaitingPassenger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

const val PIXELS_PER_METER = 18f

class GeneratedWorld(
    val location: LocationSpec,
    val mode: GameMode,
    val mission: MissionSpec?,
    val routeLengthPx: Float,
    val maxWorldX: Float,
    val stops: List<RoadStop>,
    val initialPassengers: List<WaitingPassenger>,
    val props: List<SceneryProp>,
    val parkingZone: ParkingZone?,
    val initialCoins: List<CollectibleCoin>,
    val tunnelRanges: List<ClosedFloatingPointRange<Float>>,
    val bridgeRanges: List<ClosedFloatingPointRange<Float>>,
    val flatZones: List<ClosedFloatingPointRange<Float>>,
) {
    private val seedOffset = location.terrainSeed * 0.73f
    private val steepness = location.steepnessScale
    private val roughness = location.roughnessScale

    /**
     * Exact ground elevation in world pixels (+Y is downward in Canvas space).
     * Flat smooth zones are guaranteed at the spawn area, bus stops, fuel stops, and parking bays.
     */
    fun roadY(x: Float): Float {
        if (x < -120f) return 0f

        // Smooth blend down to zero inside flat zones (spawn, stops, parking bay)
        var flatten = 1f
        for (range in flatZones) {
            val margin = 240f
            val dist = when {
                x < range.start -> range.start - x
                x > range.endInclusive -> x - range.endInclusive
                else -> 0f
            }
            if (dist == 0f) {
                flatten = 0f
                break
            } else if (dist < margin) {
                val t = dist / margin
                val smooth = t * t * (3f - 2f * t)
                if (smooth < flatten) flatten = smooth
            }
        }

        // Start flat near x=0..480 so the vehicle always spawns level
        if (x < 480f) {
            val t = ((x - 120f) / 360f).coerceIn(0f, 1f)
            flatten *= (t * t * (3f - 2f * t))
        }

        // Bridge decks stay level with subtle suspension sag
        for (br in bridgeRanges) {
            if (x in br) {
                val mid = (br.start + br.endInclusive) * 0.5f
                val half = (br.endInclusive - br.start) * 0.5f
                val n = ((x - mid) / half).coerceIn(-1f, 1f)
                val baseH = rawHillHeight(br.start)
                return baseH + (1f - n * n) * 26f
            }
        }

        val h = rawHillHeight(x)
        return h * flatten + rawBaseDrift(x) * (1f - flatten)
    }

    private fun rawBaseDrift(x: Float): Float {
        // Gentle elevation curve retained under flat stops so stops sit on hills naturally
        return (sin((x * 0.00055f) + seedOffset) * 90f) * steepness * 0.45f
    }

    private fun rawHillHeight(x: Float): Float {
        val m = mode == GameMode.MOUNTAIN_DRIVING
        val modeBoost = if (m) 1.28f else if (mode == GameMode.PARKING_CHALLENGE) 0.55f else 1.0f
        val s = steepness * modeBoost
        val w1 = sin(x * 0.00085f + seedOffset) * 145f * s
        val w2 = sin(x * 0.0019f + seedOffset * 1.7f) * 74f * s
        val w3 = cos(x * 0.0041f + seedOffset * 0.5f) * 26f * s
        val bumps = if (mode == GameMode.PARKING_CHALLENGE) {
            0f
        } else {
            sin(x * 0.014f + seedOffset * 2.1f) * (5.5f * roughness) +
                sin(x * 0.031f + seedOffset * 3.3f) * (2.6f * roughness)
        }
        return w1 + w2 + w3 + bumps
    }

    fun roadSlopeAngleRad(x: Float): Float {
        val dx = 10f
        val y1 = roadY(x - dx)
        val y2 = roadY(x + dx)
        return kotlin.math.atan2(y2 - y1, dx * 2f)
    }

    fun surfaceAt(x: Float): RoadSurface {
        for (br in bridgeRanges) if (x in br) return RoadSurface.PAVED
        for (tr in tunnelRanges) if (x in tr) return RoadSurface.PAVED
        return when (location.id) {
            "pokhara" -> {
                val seg = ((x / 1900f).toInt()) % 4
                if (seg == 2) RoadSurface.GRAVEL else RoadSurface.PAVED
            }
            "mustang" -> {
                val seg = ((x / 1600f).toInt()) % 3
                if (seg == 1) RoadSurface.DIRT else RoadSurface.GRAVEL
            }
            "rural_nepal" -> {
                val seg = ((x / 1400f).toInt()) % 4
                when (seg) {
                    0 -> RoadSurface.DIRT
                    1 -> RoadSurface.GRAVEL
                    2 -> RoadSurface.BROKEN
                    else -> RoadSurface.DIRT
                }
            }
            "himalayan_highway" -> {
                val seg = ((x / 2200f).toInt()) % 5
                if (seg == 3) RoadSurface.GRAVEL else RoadSurface.PAVED
            }
            else -> {
                val seg = ((x / 1200f).toInt()) % 3
                if (seg == 1) RoadSurface.DIRT else RoadSurface.BROKEN
            }
        }
    }

    fun isInTunnel(x: Float): Boolean = tunnelRanges.any { x in it }
    fun isOnBridge(x: Float): Boolean = bridgeRanges.any { x in it }
}

object TerrainGenerator {

    private val passengerCoats = listOf(
        0xFF2B6CB0L, 0xFFC53030L, 0xFF2F855AL, 0xFFD69E2EL,
        0xFF6B46C1L, 0xFFDD6B20L, 0xFF2C7A7BL, 0xFF9B2C2CL,
        0xFF4A5568L, 0xFFB7791FL,
    )
    private val passengerPants = listOf(0xFF1A202CL, 0xFF2D3748L, 0xFF3B2F2FL, 0xFF1E3A5FL)
    private val scarfColors = listOf(0xFFF6AD55L, 0xFFFC8181L, 0xFF63B3EDL, 0xFFFBD38DL, 0xFF68D391L)

    fun generate(
        location: LocationSpec,
        mode: GameMode,
        mission: MissionSpec?,
    ): GeneratedWorld {
        val rng = Random(location.terrainSeed * 997 + mode.ordinal * 131 + (mission?.id?.hashCode() ?: 0))
        val routeMeters = mission?.routeLengthMeters ?: when (mode) {
            GameMode.FREE_DRIVE -> 2600f
            GameMode.PARKING_CHALLENGE -> 200f
            else -> 600f
        }
        val routeLengthPx = routeMeters * PIXELS_PER_METER
        val maxWorldX = routeLengthPx + 1400f

        val flatZones = mutableListOf<ClosedFloatingPointRange<Float>>()
        val tunnelRanges = mutableListOf<ClosedFloatingPointRange<Float>>()
        val bridgeRanges = mutableListOf<ClosedFloatingPointRange<Float>>()
        val stops = mutableListOf<RoadStop>()
        val passengers = mutableListOf<WaitingPassenger>()
        val props = mutableListOf<SceneryProp>()
        val coins = mutableListOf<CollectibleCoin>()

        // Initial spawn zone
        flatZones.add(-200f..550f)

        // Generate bridges on Rural Nepal / Hill Village
        if (location.hasSuspensionBridge && mode != GameMode.PARKING_CHALLENGE) {
            var bx = 2600f
            while (bx < routeLengthPx - 1200f) {
                val len = 620f
                bridgeRanges.add(bx..(bx + len))
                flatZones.add((bx - 120f)..(bx + len + 120f))
                props.add(SceneryProp(x = bx + len * 0.5f, type = SceneryType.SUSPENSION_BRIDGE, spanWidth = len))
                bx += 4200f
            }
        }

        // Generate mountain tunnels on Himalayan Highway
        if (location.hasTunnels && mode != GameMode.PARKING_CHALLENGE) {
            var tx = 3100f
            while (tx < routeLengthPx - 1400f) {
                val len = 760f
                tunnelRanges.add(tx..(tx + len))
                flatZones.add((tx - 90f)..(tx + len + 90f))
                props.add(SceneryProp(x = tx, type = SceneryType.TUNNEL_SPAN, spanWidth = len))
                tx += 4700f
            }
        }

        // Parking zone if Parking Challenge
        var parkingZone: ParkingZone? = null
        if (mode == GameMode.PARKING_CHALLENGE && mission?.parkingStyle != null) {
            val bayX = routeLengthPx
            val bayLen = when (mission.parkingStyle) {
                com.example.data.ParkingStyle.NARROW_MOUNTAIN -> 275f
                com.example.data.ParkingStyle.JEEP_PARKING -> 290f
                com.example.data.ParkingStyle.BUS_STATION -> 340f
                else -> 320f
            }
            flatZones.add((bayX - 500f)..(bayX + bayLen + 550f))
            parkingZone = ParkingZone(
                x = bayX,
                lengthPx = bayLen,
                style = mission.parkingStyle,
                requireReverse = mission.parkingStyle == com.example.data.ParkingStyle.REVERSE_PARKING,
            )
            props.add(
                SceneryProp(
                    x = bayX + bayLen * 0.5f,
                    type = SceneryType.BUS_STOP,
                    scale = 1.05f,
                    label = mission.parkingStyle.label.uppercase(),
                ),
            )
        }

        // Passenger stops & fuel stations
        var pId = 1
        val stopNames = when (location.id) {
            "pokhara" -> listOf("Lakeside", "Hallanchowk", "Bindhyabasini", "Sarangkot", "Mahendrapul", "Pumdikot")
            "mustang" -> listOf("Jomsom", "Kagbeni", "Marpha", "Lo Manthang", "Muktinath", "Chhusang")
            "rural_nepal" -> listOf("Ghandruk", "Besi Bazar", "Chautara", "Dhampus", "Tansen Gate", "Panchase")
            "himalayan_highway" -> listOf("Mugling", "Malekhu", "Kurintar", "Naubise", "Dharke", "Abu Khaireni")
            else -> listOf("Deurali", "Koldanda", "Bhanjyang", "Salla Ghar", "Ghatte", "Top Ridge")
        }

        if (mode == GameMode.PASSENGER_TRANSPORT) {
            val goal = mission?.targetPassengers ?: 6
            val numPickupStops = 2
            val spacing = routeLengthPx / (numPickupStops + 1)
            val perStop = (goal / numPickupStops).coerceAtLeast(2)
            var assigned = 0
            for (i in 0 until numPickupStops) {
                val sx = spacing * (i + 0.85f)
                val count = if (i == numPickupStops - 1) (goal - assigned).coerceAtLeast(2) else perStop
                assigned += count
                flatZones.add((sx - 240f)..(sx + 260f))
                stops.add(
                    RoadStop(
                        index = i,
                        x = sx,
                        name = stopNames[i % stopNames.size],
                        isPickup = true,
                        isDestination = false,
                        passengerCount = count,
                    ),
                )
                props.add(SceneryProp(x = sx, type = SceneryType.BUS_STOP, label = stopNames[i % stopNames.size]))
                for (p in 0 until count) {
                    val px = sx - 52f + p * 22f + rng.nextFloat() * 6f
                    passengers.add(
                        WaitingPassenger(
                            id = pId++,
                            stopIndex = i,
                            x = px,
                            targetX = sx,
                            coatColor = passengerCoats[rng.nextInt(passengerCoats.size)],
                            pantColor = passengerPants[rng.nextInt(passengerPants.size)],
                            scarfColor = scarfColors[rng.nextInt(scarfColors.size)],
                            hasBackpack = rng.nextFloat() < 0.55f,
                            hasCap = rng.nextFloat() < 0.45f,
                            heightScale = 0.90f + rng.nextFloat() * 0.22f,
                            state = PassengerState.WAITING,
                        ),
                    )
                }
            }
            // Final destination drop-off stop
            flatZones.add((routeLengthPx - 280f)..(routeLengthPx + 360f))
            stops.add(
                RoadStop(
                    index = numPickupStops,
                    x = routeLengthPx,
                    name = stopNames.last(),
                    isPickup = false,
                    isDestination = true,
                    passengerCount = 0,
                ),
            )
            props.add(SceneryProp(x = routeLengthPx, type = SceneryType.BUS_STOP, scale = 1.15f, label = "DESTINATION"))
        } else if (mode == GameMode.FREE_DRIVE) {
            // Endless-feeling alternating passenger pickup/drop-off stops & fuel stations along the free route
            var idx = 0
            var sx = 1750f
            while (sx < routeLengthPx - 800f) {
                flatZones.add((sx - 200f)..(sx + 240f))
                val isFuel = idx % 3 == 2
                if (isFuel) {
                    stops.add(
                        RoadStop(
                            index = idx,
                            x = sx,
                            name = "Fuel & Tea",
                            isPickup = false,
                            isDestination = false,
                            isFuelStop = true,
                        ),
                    )
                    props.add(SceneryProp(x = sx, type = SceneryType.FUEL_STATION, label = "DIESEL / PETROL"))
                } else {
                    val isPickup = idx % 2 == 0
                    val count = if (isPickup) rng.nextInt(2, 5) else 0
                    stops.add(
                        RoadStop(
                            index = idx,
                            x = sx,
                            name = stopNames[idx % stopNames.size],
                            isPickup = isPickup,
                            isDestination = !isPickup,
                            passengerCount = count,
                        ),
                    )
                    props.add(SceneryProp(x = sx, type = SceneryType.BUS_STOP, label = stopNames[idx % stopNames.size]))
                    for (p in 0 until count) {
                        passengers.add(
                            WaitingPassenger(
                                id = pId++,
                                stopIndex = idx,
                                x = sx - 42f + p * 22f,
                                targetX = sx,
                                coatColor = passengerCoats[rng.nextInt(passengerCoats.size)],
                                pantColor = passengerPants[rng.nextInt(passengerPants.size)],
                                scarfColor = scarfColors[rng.nextInt(scarfColors.size)],
                                hasBackpack = rng.nextFloat() < 0.5f,
                                hasCap = rng.nextFloat() < 0.4f,
                                heightScale = 0.92f + rng.nextFloat() * 0.18f,
                            ),
                        )
                    }
                }
                idx++
                sx += 2900f + rng.nextFloat() * 900f
            }
        } else if (mode == GameMode.MOUNTAIN_DRIVING || mode == GameMode.TIME_TRIAL) {
            flatZones.add((routeLengthPx - 260f)..(routeLengthPx + 350f))
            stops.add(
                RoadStop(
                    index = 0,
                    x = routeLengthPx,
                    name = if (mode == GameMode.TIME_TRIAL) "FINISH" else "SUMMIT",
                    isPickup = false,
                    isDestination = true,
                ),
            )
            // Midpoint fuel station for longer mountain runs
            if (routeLengthPx > 8500f) {
                val fx = routeLengthPx * 0.5f
                flatZones.add((fx - 180f)..(fx + 220f))
                stops.add(
                    RoadStop(index = 1, x = fx, name = "Roadside Fuel", isPickup = false, isDestination = false, isFuelStop = true),
                )
                props.add(SceneryProp(x = fx, type = SceneryType.FUEL_STATION, label = "FUEL"))
            }
            props.add(SceneryProp(x = routeLengthPx, type = SceneryType.BUS_STOP, label = if (mode == GameMode.TIME_TRIAL) "FINISH" else "SUMMIT"))
        }

        // Collectible coins along driving line
        var cx = 920f
        while (cx < routeLengthPx - 420f) {
            if (rng.nextFloat() < 0.65f) {
                val arcCount = if (mode == GameMode.TIME_TRIAL) 5 else 3
                for (a in 0 until arcCount) {
                    val px = cx + a * 76f
                    val arcLift = sin((a.toFloat() / (arcCount - 1).coerceAtLeast(1)) * PI.toFloat()) * 18f
                    coins.add(CollectibleCoin(x = px, yOffset = -44f - arcLift, value = 20))
                }
            }
            cx += 1050f + rng.nextFloat() * 680f
        }

        // Populate rich authentic Nepali roadside scenery
        var x = -250f
        var kmCount = 1
        while (x < maxWorldX) {
            val inTunnel = tunnelRanges.any { x in (it.start - 100f)..(it.endInclusive + 100f) }
            val onBridge = bridgeRanges.any { x in (it.start - 100f)..(it.endInclusive + 100f) }
            val nearStop = stops.any { abs(x - it.x) < 220f } || (parkingZone != null && abs(x - parkingZone.x) < 260f)

            if (!inTunnel && !onBridge) {
                // Distant waterfalls on lush locations
                if (location.hasWaterfalls && rng.nextFloat() < 0.06f) {
                    props.add(SceneryProp(x = x, type = SceneryType.WATERFALL_DISTANT, scale = 0.8f + rng.nextFloat() * 0.6f))
                }

                // Vegetation suited to Nepal geography
                if (!nearStop) {
                    val vegRoll = rng.nextFloat()
                    if (location.isArid) {
                        when {
                            vegRoll < 0.38f -> props.add(SceneryProp(x = x, type = SceneryType.ROCK_OUTCROP, scale = 0.7f + rng.nextFloat() * 0.9f, variant = rng.nextInt(3)))
                            vegRoll < 0.56f -> props.add(SceneryProp(x = x, type = SceneryType.BUSH, scale = 0.7f + rng.nextFloat() * 0.5f, variant = 2))
                        }
                    } else {
                        when {
                            vegRoll < 0.36f -> props.add(SceneryProp(x = x, type = SceneryType.PINE_TREE, scale = 0.75f + rng.nextFloat() * 0.65f, variant = rng.nextInt(3)))
                            vegRoll < 0.54f -> props.add(SceneryProp(x = x, type = SceneryType.BANANA_PLANT, scale = 0.85f + rng.nextFloat() * 0.45f, variant = rng.nextInt(2)))
                            vegRoll < 0.72f -> props.add(SceneryProp(x = x, type = SceneryType.BUSH, scale = 0.75f + rng.nextFloat() * 0.55f, variant = rng.nextInt(2)))
                            vegRoll < 0.83f -> props.add(SceneryProp(x = x, type = SceneryType.ROCK_OUTCROP, scale = 0.65f + rng.nextFloat() * 0.8f, variant = rng.nextInt(3)))
                        }
                    }
                }

                // Nepali villages, tea shops, grocery shops, prayer flags
                if (!nearStop && rng.nextFloat() < 0.22f) {
                    val bRoll = rng.nextFloat()
                    when {
                        bRoll < 0.32f -> props.add(SceneryProp(x = x, type = SceneryType.TRADITIONAL_HOUSE, scale = 0.9f + rng.nextFloat() * 0.25f, variant = rng.nextInt(3)))
                        bRoll < 0.58f -> props.add(SceneryProp(x = x, type = SceneryType.COLORFUL_HOUSE, scale = 0.9f + rng.nextFloat() * 0.25f, variant = rng.nextInt(4)))
                        bRoll < 0.78f -> props.add(SceneryProp(x = x, type = SceneryType.TEA_SHOP, label = if (rng.nextBoolean()) "CHAIYA PASAL" else "TEA & MOMO"))
                        else -> props.add(SceneryProp(x = x, type = SceneryType.GROCERY_SHOP, label = "KIRANA STORE"))
                    }
                }

                // Fluttering prayer flags overhead between poles
                if (rng.nextFloat() < 0.14f) {
                    props.add(SceneryProp(x = x, type = SceneryType.PRAYER_FLAGS, spanWidth = 220f + rng.nextFloat() * 140f))
                }

                // Street lamps for dramatic night illumination
                if (x > 200f && rng.nextFloat() < 0.13f) {
                    props.add(SceneryProp(x = x, type = SceneryType.STREET_LAMP))
                }

                // Curve / steep grade warning signs
                if (rng.nextFloat() < 0.10f) {
                    val st = if (rng.nextBoolean()) SceneryType.ROAD_SIGN_CURVE else SceneryType.ROAD_SIGN_HILL
                    props.add(SceneryProp(x = x, type = st))
                }
            }

            // Kilometer milestones
            if (x >= kmCount * 1000f * 1.4f && !inTunnel) {
                val prefix = location.name.take(3).uppercase()
                props.add(SceneryProp(x = x, type = SceneryType.MILE_MARKER, label = "$prefix ${kmCount}KM"))
                kmCount++
            }

            x += 170f + rng.nextFloat() * 150f
        }

        // Sort props back-to-front: waterfalls/tunnels behind houses/trees behind signs
        val sortedProps = props.sortedBy { propPriority(it.type) }

        return GeneratedWorld(
            location = location,
            mode = mode,
            mission = mission,
            routeLengthPx = routeLengthPx,
            maxWorldX = maxWorldX,
            stops = stops,
            initialPassengers = passengers,
            props = sortedProps,
            parkingZone = parkingZone,
            initialCoins = coins,
            tunnelRanges = tunnelRanges,
            bridgeRanges = bridgeRanges,
            flatZones = flatZones,
        )
    }

    private fun propPriority(type: SceneryType): Int = when (type) {
        SceneryType.WATERFALL_DISTANT -> 0
        SceneryType.SUSPENSION_BRIDGE -> 1
        SceneryType.TRADITIONAL_HOUSE, SceneryType.COLORFUL_HOUSE -> 2
        SceneryType.TEA_SHOP, SceneryType.GROCERY_SHOP, SceneryType.FUEL_STATION -> 3
        SceneryType.BUS_STOP -> 4
        SceneryType.PINE_TREE, SceneryType.BANANA_PLANT -> 5
        SceneryType.ROCK_OUTCROP, SceneryType.BUSH -> 6
        SceneryType.STREET_LAMP, SceneryType.ROAD_SIGN_CURVE, SceneryType.ROAD_SIGN_HILL, SceneryType.MILE_MARKER -> 7
        SceneryType.PRAYER_FLAGS -> 8
        SceneryType.TUNNEL_SPAN -> 9
    }
}
