package com.example.game

import com.example.data.CollectibleCoin
import com.example.data.GameMode
import com.example.data.HudSnapshot
import com.example.data.MissionOutcome
import com.example.data.MissionSummary
import com.example.data.ParkingZone
import com.example.data.Particle
import com.example.data.ParticleKind
import com.example.data.PassengerState
import com.example.data.RoadStop
import com.example.data.TimeOfDay
import com.example.data.VehicleSpec
import com.example.data.VehicleUpgradeState
import com.example.data.WaitingPassenger
import com.example.data.WeatherType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class ControlInput(
    val accelerate: Boolean = false,
    val brake: Boolean = false,
    val steerLeft: Boolean = false,
    val steerRight: Boolean = false,
    val steeringWheelAxis: Float = 0f, // -1f..1f
    val horn: Boolean = false,
    val reverseGear: Boolean = false,
    val handbrake: Boolean = false,
    val headlightsOn: Boolean = false,
    val indicatorsOn: Boolean = false,
)

class ActiveSimulation(
    val world: GeneratedWorld,
    val vehicle: VehicleSpec,
    val upgrades: VehicleUpgradeState,
    val weather: WeatherType,
    val timeOfDay: TimeOfDay,
    val totalCoinsStart: Int,
) {
    // Kinematics
    var vehicleX: Float = 260f
    var vehicleY: Float = world.roadY(260f)
    var vx: Float = 0f // px/s
    var pitchRad: Float = 0f
    var pitchVel: Float = 0f
    var suspOffset: Float = 0f
    var suspVel: Float = 0f
    var wheelAngleRad: Float = 0f
    var steerVisualAngle: Float = 0f
    var laneTrimOffset: Float = 0f // visual lateral shift from steering input
    var speedKmh: Float = 0f
    var currentGear: Int = 1
    var rpmFraction: Float = 0.16f
    var fuel: Float = vehicle.fuelCapacity
    var distanceMeters: Float = 0f
    var elapsedSeconds: Float = 0f
    var timeRemainingSec: Float = world.mission?.timeLimitSec ?: 0f

    // Camera & feel
    var cameraX: Float = 260f
    var cameraY: Float = world.roadY(260f)
    var cameraShake: Float = 0f
    var blinkTimer: Float = 0f
    var blinkOn: Boolean = false
    var indicatorEdge: Boolean = false
    var animTime: Float = 0f

    // Passengers & doors
    val stops: MutableList<RoadStop> = world.stops.toMutableList()
    val passengers: MutableList<WaitingPassenger> = world.initialPassengers.toMutableList()
    val coins: MutableList<CollectibleCoin> = world.initialCoins.toMutableList()
    var parkingZone: ParkingZone? = world.parkingZone
    var doorOpen: Boolean = false
    var doorAnim: Float = 0f // 0..1
    var passengersOnBoard: Int = 0
    var passengersDelivered: Int = 0
    var coinsThisRun: Int = 0
    var lastStopHint: String = ""
    var bumpPenaltyAccum: Float = 0f

    // Particles
    val particles: MutableList<Particle> = mutableListOf()

    // Status
    var outcome: MissionOutcome = MissionOutcome.RUNNING
    var summary: MissionSummary? = null

    // Upgraded physics multipliers
    private val engineMult = 1f + (upgrades.engineLevel - 1) * 0.11f
    private val brakeMult = 1f + (upgrades.brakeLevel - 1) * 0.12f
    private val suspMult = 1f + (upgrades.suspensionLevel - 1) * 0.14f

    val effectiveMaxSpeedKmh = vehicle.baseMaxSpeedKmh * (1f + (upgrades.engineLevel - 1) * 0.08f)
    val effectiveEngineForce = vehicle.baseEngineForce * engineMult
    val effectiveBrakeForce = vehicle.baseBrakeForce * brakeMult
    val effectiveStiffness = vehicle.baseSuspensionStiffness * suspMult
    val effectiveDamping = vehicle.baseSuspensionDamping * suspMult

    fun step(
        rawDt: Float,
        input: ControlInput,
        sound: SoundEngine,
    ) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        animTime += dt
        if (outcome != MissionOutcome.RUNNING) {
            updateParticles(dt)
            return
        }

        elapsedSeconds += dt

        // Blinker tick for indicators & hazard lights
        val prevBlink = blinkOn
        blinkTimer += dt
        if (blinkTimer >= 0.42f) {
            blinkTimer = 0f
            blinkOn = !blinkOn
        }
        indicatorEdge = input.indicatorsOn && blinkOn && !prevBlink

        // Steering wheel visual & lane trim feel
        val steerCmd = (input.steeringWheelAxis +
            (if (input.steerLeft) -1f else 0f) +
            (if (input.steerRight) 1f else 0f)).coerceIn(-1f, 1f)
        steerVisualAngle += (steerCmd * 110f - steerVisualAngle) * (dt * 7f).coerceAtMost(1f)
        laneTrimOffset += (steerCmd * 14f - laneTrimOffset) * (dt * 3f).coerceAtMost(1f)

        // Slope & surface grip under front/rear wheels
        val halfWB = vehicle.wheelBasePx * 0.5f
        val rearX = vehicleX - halfWB
        val frontX = vehicleX + halfWB
        val rearY = world.roadY(rearX)
        val frontY = world.roadY(frontX)
        val targetGroundY = (rearY + frontY) * 0.5f
        val roadAngle = kotlin.math.atan2(frontY - rearY, vehicle.wheelBasePx)
        val surface = world.surfaceAt(vehicleX)
        val grip = surface.gripFactor * weather.gripFactor

        // Force calculation
        val maxVx = effectiveMaxSpeedKmh * (PIXELS_PER_METER / 3.6f) * 1.45f
        val gravityForce = -sin(roadAngle) * 380f // downhill (+angle) accelerates right (+x)
        val rollingRes = -vx * (0.28f + (1f - surface.gripFactor) * 0.35f)
        val aeroDrag = -vx * abs(vx) * 0.00048f

        var driveAccel = 0f
        val hasFuel = fuel > 0.05f || world.mode == GameMode.FREE_DRIVE

        // Check passenger boarding/exit lock (hold gentle brake while door open)
        val activeMovingPassengers = passengers.any {
            it.state == PassengerState.BOARDING || it.state == PassengerState.EXITING
        }
        val effectiveThrottle = if (input.accelerate && hasFuel && !doorOpen) 1f else 0f

        if (effectiveThrottle > 0f && !input.handbrake) {
            val dir = if (input.reverseGear) -1f else 1f
            val weightFactor = (3400f / vehicle.massKg.coerceAtLeast(1800f)).coerceIn(0.62f, 1.15f)
            val accelScale = (effectiveEngineForce * 4.4f) * weightFactor * grip * (if (input.reverseGear) 0.55f else 1f)
            driveAccel = dir * accelScale
            if (world.mode != GameMode.FREE_DRIVE) {
                fuel = (fuel - vehicle.fuelBurnRate * dt * 1.25f).coerceAtLeast(0f)
            } else {
                fuel = (fuel - vehicle.fuelBurnRate * dt * 0.4f).coerceAtLeast(15f)
            }
        } else if (world.mode != GameMode.FREE_DRIVE && fuel > 0f) {
            fuel = (fuel - 0.06f * dt).coerceAtLeast(0f)
        }

        // Brakes & Handbrake
        val isBraking = input.brake || input.handbrake || activeMovingPassengers
        if (isBraking) {
            val bForce = effectiveBrakeForce * 5.2f * grip * (if (input.handbrake) 1.35f else 1.0f)
            if (abs(vx) < bForce * dt) {
                vx = 0f
            } else {
                vx -= kotlin.math.sign(vx) * bForce * dt
            }
        }

        // Integrate longitudinal velocity
        vx += (driveAccel + gravityForce + rollingRes + aeroDrag) * dt
        vx = vx.coerceIn(-maxVx * 0.42f, maxVx)

        // Prevent reversing off left world start
        val prevX = vehicleX
        vehicleX = (vehicleX + vx * dt).coerceIn(140f, world.maxWorldX - 300f)
        if (vehicleX == 140f && vx < 0f) vx = 0f

        // Track forward distance
        if (vehicleX > prevX) {
            distanceMeters += (vehicleX - prevX) / PIXELS_PER_METER
        }

        // Speedometer & gear shift logic
        speedKmh = abs(vx) / (PIXELS_PER_METER / 3.6f * 1.45f)
        if (input.reverseGear) {
            currentGear = -1
            rpmFraction = (0.18f + (speedKmh / 32f) * 0.72f + effectiveThrottle * 0.14f).coerceIn(0.16f, 1.05f)
        } else {
            val ratio = (speedKmh / effectiveMaxSpeedKmh).coerceIn(0f, 1.15f)
            currentGear = when {
                ratio < 0.18f -> 1
                ratio < 0.36f -> 2
                ratio < 0.56f -> 3
                ratio < 0.78f -> 4
                else -> 5
            }
            val gearBase = (currentGear - 1) * 0.18f
            rpmFraction = (0.16f + (ratio - gearBase) * 3.1f + effectiveThrottle * 0.16f).coerceIn(0.16f, 1.08f)
        }

        // Rotate wheels accurately by arc length / radius
        wheelAngleRad += (vx * dt) / vehicle.wheelRadiusPx

        // Dual-wheel Spring-Damper Suspension & Body Squat/Dive
        val roadBumpImpulse = (roadAngle - pitchRad) * (abs(vx) * 0.008f) * surface.bumpiness
        val squatDive = (-driveAccel * 0.00018f) + (if (input.brake && abs(vx) > 25f) kotlin.math.sign(vx) * 0.055f else 0f)
        // Subtle pitch trim with steering buttons on steep hills
        val trimTorque = steerCmd * 0.045f
        val targetPitch = roadAngle + squatDive + trimTorque
        val pitchSpring = (targetPitch - pitchRad) * effectiveStiffness * 1.45f
        pitchVel += (pitchSpring - pitchVel * effectiveDamping * 0.78f + roadBumpImpulse) * dt
        pitchRad += pitchVel * dt
        pitchRad = pitchRad.coerceIn(-0.48f, 0.48f)

        // Vertical heave suspension reacting to road roughness
        val bumpForce = if (abs(vx) > 25f) {
            sin(vehicleX * 0.045f) * surface.bumpiness * (abs(vx) / 220f) * 32f
        } else 0f
        val suspTarget = 0f
        val suspAccel = (suspTarget - suspOffset) * effectiveStiffness * 2.2f - suspVel * effectiveDamping * 1.1f + bumpForce
        suspVel += suspAccel * dt
        suspOffset = (suspOffset + suspVel * dt).coerceIn(-12f, 12f)
        vehicleY = targetGroundY + suspOffset * 0.45f

        // Camera shake on harsh bumps
        if (abs(suspOffset) > 6.5f && abs(vx) > 100f) {
            cameraShake = (cameraShake + 1.8f).coerceAtMost(7f)
            bumpPenaltyAccum += dt * 4f
        } else {
            cameraShake = (cameraShake - dt * 16f).coerceAtLeast(0f)
        }

        // Smooth camera follow keeping our vehicle prominently visible between left wheel and right pedals
        val lookAhead = if (input.reverseGear) -70f else 58f + (vx * 0.16f).coerceIn(-35f, 80f)
        val targetCamX = vehicleX + lookAhead
        cameraX += (targetCamX - cameraX) * (dt * 5.2f).coerceAtMost(1f)
        cameraY += (vehicleY - 32f - cameraY) * (dt * 4.8f).coerceAtMost(1f)

        // Door animation
        val targetDoor = if (doorOpen) 1f else 0f
        doorAnim += (targetDoor - doorAnim) * (dt * 4.5f).coerceAtMost(1f)
        if (abs(vx) > 28f && doorOpen) {
            doorOpen = false
        }

        // Check nearby stops & refuel
        updateStopsAndPassengers(dt, sound)

        // Collectible coins
        updateCoins(sound)

        // Parking zone evaluation
        updateParking(dt, input, sound)

        // Particles (exhaust, dust, rain splash)
        emitDrivingParticles(dt, effectiveThrottle, isBraking, surface.bumpiness)
        updateParticles(dt)

        // Time trial countdown
        if (world.mode == GameMode.TIME_TRIAL) {
            timeRemainingSec = (timeRemainingSec - dt).coerceAtLeast(0f)
            if (timeRemainingSec <= 0f) {
                finishMission(MissionOutcome.FAILED_TIME, sound)
            }
        }

        // Out of fuel check
        if (world.mode != GameMode.FREE_DRIVE && fuel <= 0.01f && abs(vx) < 8f) {
            finishMission(MissionOutcome.FAILED_FUEL, sound)
        }

        // Check destination arrival for Mountain Driving / Time Trial
        if (world.mode == GameMode.MOUNTAIN_DRIVING || world.mode == GameMode.TIME_TRIAL) {
            val dest = stops.find { it.isDestination }
            if (dest != null && vehicleX >= dest.x - 40f) {
                finishMission(MissionOutcome.COMPLETED, sound)
            }
        }

        // Update Audio Synth
        sound.updateDrivingState(
            active = true,
            rpmFraction = rpmFraction,
            throttle = effectiveThrottle,
            vehicleClass = vehicle.soundClass,
            horn = input.horn,
            brakingHard = input.brake && abs(vx) > 35f,
            rain = if (weather == WeatherType.RAIN) 0.9f else 0f,
            indicatorBlinkEdge = indicatorEdge,
        )
    }

    fun toggleDoor(sound: SoundEngine) {
        if (abs(vx) > 28f) {
            lastStopHint = "Stop fully before opening door"
            return
        }
        doorOpen = !doorOpen
        sound.playDoorHiss()
        if (doorOpen) {
            val nearStop = findNearStop()
            if (nearStop != null && !nearStop.completed) {
                if (nearStop.isPickup) {
                    val waiting = passengers.filter { it.stopIndex == nearStop.index && it.state == PassengerState.WAITING }
                    if (waiting.isNotEmpty()) {
                        waiting.forEachIndexed { idx, p ->
                            val i = passengers.indexOfFirst { it.id == p.id }
                            if (i >= 0) {
                                passengers[i] = p.copy(
                                    state = PassengerState.BOARDING,
                                    animProgress = -idx * 0.25f,
                                )
                            }
                        }
                        lastStopHint = "Passengers boarding..."
                    }
                } else if (nearStop.isDestination && passengersOnBoard > 0) {
                    spawnExitingPassengers(nearStop)
                    lastStopHint = "Passengers exiting..."
                }
            }
        }
    }

    private fun spawnExitingPassengers(stop: RoadStop) {
        val toExit = passengersOnBoard
        val baseId = 1000 + stop.index * 50
        for (k in 0 until toExit) {
            passengers.add(
                WaitingPassenger(
                    id = baseId + k,
                    stopIndex = stop.index,
                    x = vehicleX + vehicle.bodyLengthPx * 0.22f,
                    targetX = stop.x - 40f + k * 24f,
                    coatColor = 0xFF2B6CB0L + (k * 0x181020L and 0x007F7F7FL),
                    pantColor = 0xFF1A202CL,
                    scarfColor = 0xFFF5A623L,
                    hasBackpack = k % 2 == 0,
                    hasCap = k % 3 == 0,
                    heightScale = 0.94f + (k % 3) * 0.05f,
                    state = PassengerState.EXITING,
                    animProgress = -k * 0.22f,
                ),
            )
        }
        passengersOnBoard = 0
    }

    fun findNearStop(): RoadStop? =
        stops.firstOrNull { !it.isFuelStop && abs(vehicleX - it.x) < 175f }

    private fun updateStopsAndPassengers(dt: Float, sound: SoundEngine) {
        // Automatic fuel refill at fuel stations
        stops.filter { it.isFuelStop && abs(vehicleX - it.x) < 150f }.forEach {
            if (fuel < vehicle.fuelCapacity * 0.98f) {
                fuel = (fuel + dt * 36f).coerceAtMost(vehicle.fuelCapacity)
                lastStopHint = "Refueling at ${it.name}..."
            }
        }

        // Gentle auto-open hint when stopped at a stop
        val nearStop = findNearStop()
        if (nearStop != null && !nearStop.completed && abs(vx) < 20f) {
            if (!doorOpen) {
                lastStopHint = if (nearStop.isPickup) {
                    "Tap DOOR to board ${nearStop.name} passengers"
                } else {
                    "Tap DOOR to drop passengers at ${nearStop.name}"
                }
            }
        } else if (nearStop == null && !doorOpen) {
            lastStopHint = ""
        }

        // Animate boarding & exiting passengers
        val busDoorX = vehicleX + vehicle.bodyLengthPx * 0.22f
        var boardingActive = false
        var exitingActive = false
        for (i in passengers.indices) {
            val p = passengers[i]
            when (p.state) {
                PassengerState.BOARDING -> {
                    boardingActive = true
                    val nextProg = p.animProgress + dt * 0.85f
                    if (nextProg < 0f) {
                        passengers[i] = p.copy(animProgress = nextProg)
                    } else if (nextProg >= 1f) {
                        passengers[i] = p.copy(state = PassengerState.ON_BOARD, animProgress = 1f, x = busDoorX)
                        if (passengersOnBoard < vehicle.passengerCapacity) {
                            passengersOnBoard++
                            coinsThisRun += 30
                            sound.playPassenger()
                        }
                    } else {
                        val nx = p.x + (busDoorX - p.x) * (dt * 3.8f).coerceAtMost(1f)
                        passengers[i] = p.copy(x = nx, animProgress = nextProg, walkPhase = p.walkPhase + dt * 11f)
                    }
                }
                PassengerState.EXITING -> {
                    exitingActive = true
                    val nextProg = p.animProgress + dt * 0.78f
                    if (nextProg < 0f) {
                        passengers[i] = p.copy(animProgress = nextProg)
                    } else if (nextProg >= 1f) {
                        passengers[i] = p.copy(state = PassengerState.DROPPED_OFF, animProgress = 1f, x = p.targetX)
                        passengersDelivered++
                        coinsThisRun += 55
                        sound.playCoin()
                    } else {
                        val nx = p.x + (p.targetX - p.x) * (dt * 3.2f).coerceAtMost(1f)
                        passengers[i] = p.copy(x = nx, animProgress = nextProg, walkPhase = p.walkPhase + dt * 10f)
                    }
                }
                PassengerState.WAITING -> {
                    passengers[i] = p.copy(walkPhase = p.walkPhase + dt * 2.5f)
                }
                else -> Unit
            }
        }

        // Check stop completion
        if (doorOpen && nearStop != null && !nearStop.completed && !boardingActive && !exitingActive) {
            if (nearStop.isPickup) {
                val stillWaiting = passengers.any { it.stopIndex == nearStop.index && it.state == PassengerState.WAITING }
                if (!stillWaiting) {
                    val idx = stops.indexOfFirst { it.index == nearStop.index }
                    if (idx >= 0) stops[idx] = stops[idx].copy(completed = true)
                    doorOpen = false
                    sound.playDoorHiss()
                    lastStopHint = "All aboard! Drive safely."
                }
            } else if (nearStop.isDestination && passengersOnBoard == 0) {
                val idx = stops.indexOfFirst { it.index == nearStop.index }
                if (idx >= 0) stops[idx] = stops[idx].copy(completed = true)
                doorOpen = false
                sound.playDoorHiss()
                if (world.mode == GameMode.PASSENGER_TRANSPORT) {
                    finishMission(MissionOutcome.COMPLETED, sound)
                }
            }
        }
    }

    private fun updateCoins(sound: SoundEngine) {
        val hitR = vehicle.bodyLengthPx * 0.45f
        for (i in coins.indices) {
            val c = coins[i]
            if (!c.collected) {
                val dx = abs(c.x - vehicleX)
                if (dx < hitR) {
                    coins[i] = c.copy(collected = true)
                    coinsThisRun += c.value
                    sound.playCoin()
                    for (k in 0 until 6) {
                        val a = k * (PI.toFloat() * 2f / 6f)
                        particles.add(
                            Particle(
                                x = c.x,
                                y = world.roadY(c.x) + c.yOffset,
                                vx = cos(a) * 65f,
                                vy = sin(a) * 65f - 40f,
                                life = 0f,
                                maxLife = 0.45f,
                                size = 6f,
                                color = 0xFFFFD54FL,
                                kind = ParticleKind.COIN_POP,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun updateParking(dt: Float, input: ControlInput, sound: SoundEngine) {
        val zone = parkingZone ?: return
        val bayCenter = zone.x + zone.lengthPx * 0.5f
        val dist = abs(vehicleX - bayCenter)
        val halfAllowed = (zone.lengthPx - vehicle.bodyLengthPx * 0.35f).coerceAtLeast(36f)
        val accuracy = (100f - (dist / (halfAllowed * 1.15f)) * 100f).toInt().coerceIn(0, 100)
        val reverseOk = !zone.requireReverse || input.reverseGear || vx < -2f || dist < 45f
        val inside = dist < halfAllowed * 0.85f && abs(vx) < 14f && reverseOk

        val newHold = if (inside) {
            (zone.holdProgress + dt * 0.65f).coerceAtMost(1f)
        } else {
            (zone.holdProgress - dt * 1.5f).coerceAtLeast(0f)
        }
        parkingZone = zone.copy(holdProgress = newHold, accuracyPct = accuracy)

        if (newHold >= 1f) {
            finishMission(MissionOutcome.COMPLETED, sound)
        }
    }

    private fun emitDrivingParticles(dt: Float, throttle: Float, braking: Boolean, bumpiness: Float) {
        if (particles.size > 140) return
        val rearWheelX = vehicleX - vehicle.wheelBasePx * 0.5f
        val rearY = world.roadY(rearWheelX)

        // Diesel exhaust puffs under throttle
        if (throttle > 0.2f && Random.nextFloat() < dt * 18f) {
            val exX = vehicleX - vehicle.bodyLengthPx * 0.48f
            val exY = vehicleY - vehicle.groundClearancePx * 0.8f
            particles.add(
                Particle(
                    x = exX,
                    y = exY,
                    vx = vx * 0.1f - 55f - Random.nextFloat() * 30f,
                    vy = -18f - Random.nextFloat() * 20f,
                    life = 0f,
                    maxLife = 0.65f + Random.nextFloat() * 0.35f,
                    size = 7f + Random.nextFloat() * 6f,
                    color = 0x99353B3CL,
                    kind = ParticleKind.EXHAUST,
                ),
            )
        }

        // Dust or rain water splash behind tires
        if (abs(vx) > 35f && Random.nextFloat() < dt * (22f * bumpiness.coerceAtLeast(0.45f))) {
            val isRain = weather == WeatherType.RAIN
            particles.add(
                Particle(
                    x = rearWheelX - 8f,
                    y = rearY - 4f,
                    vx = -vx * 0.28f + Random.nextFloat() * 25f - 12f,
                    vy = -25f - Random.nextFloat() * (if (isRain) 70f else 38f),
                    life = 0f,
                    maxLife = if (isRain) 0.38f else 0.62f,
                    size = if (isRain) 4f else 6f + Random.nextFloat() * 7f,
                    color = if (isRain) 0xB8CBE4F0L else if (world.location.isArid) 0xAAAD8A62L else 0x886E6557L,
                    kind = if (isRain) ParticleKind.SPLASH else ParticleKind.DUST,
                ),
            )
        }

        if (braking && abs(vx) > 120f && Random.nextFloat() < dt * 24f) {
            particles.add(
                Particle(
                    x = vehicleX + vehicle.wheelBasePx * 0.45f,
                    y = world.roadY(vehicleX + vehicle.wheelBasePx * 0.45f) - 2f,
                    vx = -vx * 0.15f,
                    vy = -22f - Random.nextFloat() * 20f,
                    life = 0f,
                    maxLife = 0.35f,
                    size = 5f,
                    color = 0xAAEEEEEE,
                    kind = ParticleKind.DUST,
                ),
            )
        }
    }

    private fun updateParticles(dt: Float) {
        val iter = particles.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life += dt
            if (p.life >= p.maxLife) {
                iter.remove()
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                if (p.kind == ParticleKind.SPLASH) {
                    p.vy += 260f * dt
                } else if (p.kind == ParticleKind.EXHAUST || p.kind == ParticleKind.DUST) {
                    p.size += dt * 11f
                    p.vy -= dt * 12f
                }
            }
        }
    }

    private fun finishMission(result: MissionOutcome, sound: SoundEngine) {
        outcome = result
        vx = 0f
        if (result == MissionOutcome.COMPLETED) {
            sound.playVictory()
            val missionReward = world.mission?.rewardCoins ?: 180
            val xp = world.mission?.rewardXp ?: 100
            val parkAcc = parkingZone?.accuracyPct ?: 0
            val stars = when (world.mode) {
                GameMode.PARKING_CHALLENGE -> when {
                    parkAcc >= 85 -> 3
                    parkAcc >= 62 -> 2
                    else -> 1
                }
                GameMode.TIME_TRIAL -> when {
                    timeRemainingSec >= 18f -> 3
                    timeRemainingSec >= 7f -> 2
                    else -> 1
                }
                else -> when {
                    bumpPenaltyAccum < 12f -> 3
                    bumpPenaltyAccum < 28f -> 2
                    else -> 1
                }
            }
            val bonusCoins = coinsThisRun + missionReward + stars * 40
            summary = MissionSummary(
                outcome = result,
                stars = stars,
                coinsEarned = bonusCoins,
                xpEarned = xp + stars * 25,
                distanceMeters = distanceMeters,
                passengersDropped = passengersDelivered,
                parkingAccuracyPct = parkAcc,
                elapsedSeconds = elapsedSeconds,
                headline = "MISSION COMPLETE",
                detail = if (world.mode == GameMode.PARKING_CHALLENGE) {
                    "Parked with $parkAcc% precision at ${parkingZone?.style?.label}."
                } else if (world.mode == GameMode.PASSENGER_TRANSPORT) {
                    "Delivered $passengersDelivered passengers safely across ${world.location.name}."
                } else {
                    "Arrived safely across ${world.location.name} mountain roads."
                },
            )
        } else {
            val reason = if (result == MissionOutcome.FAILED_TIME) "Time expired before reaching the finish gate." else "Ran out of fuel on the mountain climb."
            summary = MissionSummary(
                outcome = result,
                stars = 0,
                coinsEarned = coinsThisRun,
                xpEarned = 20,
                distanceMeters = distanceMeters,
                passengersDropped = passengersDelivered,
                parkingAccuracyPct = 0,
                elapsedSeconds = elapsedSeconds,
                headline = if (result == MissionOutcome.FAILED_TIME) "TIME EXPIRED" else "OUT OF FUEL",
                detail = reason,
            )
        }
    }

    fun toHudSnapshot(input: ControlInput): HudSnapshot {
        val nearStop = findNearStop()
        val canDoor = nearStop != null && abs(vx) < 28f
        val movingPass = passengers.any { it.state == PassengerState.BOARDING || it.state == PassengerState.EXITING }
        val pz = parkingZone
        val pzDist = pz?.let { (it.x + it.lengthPx * 0.5f) - vehicleX }
        val slopeDeg = (world.roadSlopeAngleRad(vehicleX) * 180f / PI.toFloat()).toInt()
        val banner = when {
            lastStopHint.isNotEmpty() -> lastStopHint
            world.mode == GameMode.PARKING_CHALLENGE && pz != null ->
                if (pz.requireReverse) "Reverse smoothly into ${pz.style.label}" else "Stop inside ${pz.style.label}"
            world.mode == GameMode.PASSENGER_TRANSPORT && passengersOnBoard == 0 -> "Drive to bus stop & pick up passengers"
            world.mode == GameMode.PASSENGER_TRANSPORT -> "Deliver $passengersOnBoard passengers to destination"
            world.mode == GameMode.TIME_TRIAL -> "Race to finish gate before time runs out!"
            world.mode == GameMode.MOUNTAIN_DRIVING -> "Conquer steep mountain climbs to the summit"
            else -> "Explore ${world.location.name} freely"
        }
        return HudSnapshot(
            speedKmh = speedKmh.toInt(),
            gearLabel = if (currentGear == -1) "R" else "$currentGear",
            rpmFraction = rpmFraction.coerceIn(0f, 1f),
            fuelFraction = (fuel / vehicle.fuelCapacity).coerceIn(0f, 1f),
            distanceMeters = distanceMeters,
            targetDistanceMeters = world.routeLengthPx / PIXELS_PER_METER,
            passengersOnBoard = passengersOnBoard,
            passengersCapacity = vehicle.passengerCapacity,
            passengersDelivered = passengersDelivered,
            passengersGoal = world.mission?.targetPassengers ?: 0,
            coinsThisRun = coinsThisRun,
            totalCoins = totalCoinsStart + coinsThisRun,
            timeRemainingSec = timeRemainingSec,
            elapsedSeconds = elapsedSeconds,
            slopeDegrees = slopeDeg,
            surfaceLabel = world.surfaceAt(vehicleX).label,
            locationName = world.location.name,
            modeLabel = world.mode.label,
            missionTitle = world.mission?.title ?: "${world.location.name} Free Drive",
            missionBanner = banner,
            nearStopName = nearStop?.name ?: "",
            canOpenDoor = canDoor || doorOpen,
            doorOpen = doorOpen,
            isBoardingOrExiting = movingPass,
            headlightsOn = input.headlightsOn,
            indicatorsOn = input.indicatorsOn,
            reverseGear = input.reverseGear,
            handbrakeOn = input.handbrake,
            weather = weather,
            timeOfDay = timeOfDay,
            parkingZoneDistancePx = pzDist,
            parkingAccuracyPct = pz?.accuracyPct ?: 0,
            parkingHoldProgress = pz?.holdProgress ?: 0f,
            parkingRequireReverse = pz?.requireReverse ?: false,
            outcome = outcome,
            summary = summary,
        )
    }
}
