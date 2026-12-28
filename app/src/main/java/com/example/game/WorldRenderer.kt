package com.example.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.data.LocationSpec
import com.example.data.PaintSwatch
import com.example.data.PassengerState
import com.example.data.RoadSurface
import com.example.data.SceneryProp
import com.example.data.SceneryType
import com.example.data.TimeOfDay
import com.example.data.WeatherType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-performance photorealistic 2D side-view world renderer using:
 * - Generated real-world photographic Nepal landscape panoramas seamlessly mirrored at parallax speed
 * - Offscreen procedural asphalt / gravel / dirt / rocky cliff BitmapShader textures
 * - Multi-layered atmospheric sky, clouds, fog, rain, waterfalls, tunnels, suspension bridges
 * - Traditional Nepali houses, tea shops, grocery shops, prayer flags, pine/banana flora, road signs
 * - Animated waiting/boarding/exiting passengers, parking bays, coins, headlights, and particles
 */
class WorldRenderer(private val context: Context) {

    private val panoramaCache = mutableMapOf<Int, Bitmap>()
    private val roadTextures = mutableMapOf<RoadSurface, BitmapShader>()
    private var cliffShader: BitmapShader? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val texPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val tempPath = Path()
    private val tempRect = RectF()
    private val colorFilterCache = mutableMapOf<String, ColorMatrixColorFilter>()

    init {
        buildProceduralTextures()
    }

    private fun buildProceduralTextures() {
        roadTextures[RoadSurface.PAVED] = createNoiseShader(baseRgb = 0x3A3F42, noiseRange = 22, pebbleCount = 85)
        roadTextures[RoadSurface.GRAVEL] = createNoiseShader(baseRgb = 0x6E6254, noiseRange = 36, pebbleCount = 180)
        roadTextures[RoadSurface.DIRT] = createNoiseShader(baseRgb = 0x6A4F38, noiseRange = 30, pebbleCount = 130)
        roadTextures[RoadSurface.BROKEN] = createNoiseShader(baseRgb = 0x4E4A44, noiseRange = 40, pebbleCount = 200)
        cliffShader = createCliffShader()
    }

    private fun createNoiseShader(baseRgb: Int, noiseRange: Int, pebbleCount: Int): BitmapShader {
        val sz = 128
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF000000.toInt() or baseRgb)
        val rng = Random(baseRgb)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until pebbleCount) {
            val delta = rng.nextInt(-noiseRange, noiseRange)
            val r = (((baseRgb ushr 16) and 0xFF) + delta).coerceIn(0, 255)
            val g = (((baseRgb ushr 8) and 0xFF) + delta).coerceIn(0, 255)
            val b = ((baseRgb and 0xFF) + delta).coerceIn(0, 255)
            p.color = (0xCC shl 24) or (r shl 16) or (g shl 8) or b
            val x = rng.nextFloat() * sz
            val y = rng.nextFloat() * sz
            val rad = 1f + rng.nextFloat() * 3.4f
            c.drawCircle(x, y, rad, p)
        }
        return BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private fun createCliffShader(): BitmapShader {
        val sz = 160
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF3E3A33.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(77)
        // Stacked masonry stone / slate layers like real Himalayan retaining walls
        var y = 0f
        while (y < sz) {
            val rowH = 18f + rng.nextFloat() * 14f
            var x = -rng.nextFloat() * 16f
            while (x < sz) {
                val w = 24f + rng.nextFloat() * 28f
                val shade = rng.nextInt(-22, 24)
                val r = (74 + shade).coerceIn(30, 150)
                val g = (69 + shade).coerceIn(30, 145)
                val b = (60 + shade).coerceIn(25, 130)
                p.color = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                c.drawRoundRect(x + 1.5f, y + 1.5f, x + w - 1.5f, y + rowH - 1.5f, 3f, 3f, p)
                x += w
            }
            y += rowH
        }
        return BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private fun getPanorama(resId: Int): Bitmap? {
        panoramaCache[resId]?.let { return it }
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = 1
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)?.also {
                panoramaCache[resId] = it
            }
        }.getOrNull()
    }

    private fun atmosphereFilter(time: TimeOfDay, weather: WeatherType): ColorMatrixColorFilter {
        val key = "${time.name}_${weather.name}"
        colorFilterCache[key]?.let { return it }
        val cm = ColorMatrix()
        when (time) {
            TimeOfDay.MORNING -> cm.setScale(1.04f, 0.99f, 0.96f, 1f)
            TimeOfDay.AFTERNOON -> cm.setScale(1.02f, 1.01f, 0.99f, 1f)
            TimeOfDay.SUNSET -> cm.setScale(1.18f, 0.85f, 0.68f, 1f)
            TimeOfDay.NIGHT -> cm.setScale(0.24f, 0.28f, 0.44f, 1f)
        }
        if (weather == WeatherType.RAIN) {
            val rain = ColorMatrix().apply { setScale(0.76f, 0.80f, 0.88f, 1f) }
            cm.postConcat(rain)
        } else if (weather == WeatherType.HEAVY_FOG) {
            val fog = ColorMatrix().apply { setSaturation(0.55f) }
            cm.postConcat(fog)
        } else if (weather == WeatherType.CLOUDY) {
            val cl = ColorMatrix().apply { setScale(0.88f, 0.90f, 0.93f, 1f) }
            cm.postConcat(cl)
        }
        return ColorMatrixColorFilter(cm).also { colorFilterCache[key] = it }
    }

    fun render(
        canvas: Canvas,
        width: Float,
        height: Float,
        sim: ActiveSimulation,
        swatch: PaintSwatch,
        input: ControlInput,
        zoomScale: Float,
        highDetail: Boolean,
    ) {
        val world = sim.world
        val loc = world.location
        val time = sim.timeOfDay
        val weather = sim.weather
        val shakeX = if (sim.cameraShake > 0.1f) sin(sim.animTime * 68f) * sim.cameraShake else 0f
        val shakeY = if (sim.cameraShake > 0.1f) cos(sim.animTime * 54f) * sim.cameraShake * 0.7f else 0f

        // 1. Sky Dome + Sun / Moon / Stars
        drawSky(canvas, width, height, time, weather, sim.animTime)

        // 2. Seamless Mirrored Real Photographic Nepal Panorama (Parallax Layer 1)
        drawPanoramaParallax(canvas, width, height, loc, sim.cameraX, time, weather)

        // 3. Drifting Atmospheric Valley Mist & Distant Clouds
        drawMistAndClouds(canvas, width, height, sim.cameraX, sim.animTime, time, weather)

        // Transform into World Space Camera — road sits at 59% height so vehicle is clearly visible above big steering & pedals
        val worldScreenX = width * 0.44f + shakeX
        val worldScreenY = height * 0.59f + shakeY
        canvas.save()
        canvas.translate(worldScreenX, worldScreenY)
        canvas.scale(zoomScale, zoomScale)
        canvas.translate(-sim.cameraX, -sim.cameraY)

        val visibleLeft = sim.cameraX - (worldScreenX / zoomScale) - 340f
        val visibleRight = sim.cameraX + ((width - worldScreenX) / zoomScale) + 360f
        val bottomClip = sim.cameraY + ((height - worldScreenY) / zoomScale) + 280f

        // 4. Midground Scenery Props BEHIND the vehicle (houses, waterfalls, bridges, stops, trees)
        for (prop in world.props) {
            if (prop.type == SceneryType.TUNNEL_SPAN) continue
            val reach = prop.spanWidth.coerceAtLeast(240f)
            if (prop.x + reach < visibleLeft || prop.x - reach > visibleRight) continue
            drawProp(canvas, prop, world, time, sim.animTime, loc.isArid)
        }

        // 5. Textured Road Ribbon + Retaining Cliff Wall + Barriers + Lane Markings
        drawTerrainRoad(canvas, world, visibleLeft, visibleRight, bottomClip, weather, time)

        // 6. Parking Bay markings (if Parking Challenge)
        sim.parkingZone?.let { pz ->
            if (pz.x + pz.lengthPx >= visibleLeft && pz.x <= visibleRight) {
                drawParkingBay(canvas, world, pz, sim.animTime)
            }
        }

        // 7. Collectible Spinning Coins
        for (coin in sim.coins) {
            if (coin.collected || coin.x < visibleLeft || coin.x > visibleRight) continue
            val cy = world.roadY(coin.x) + coin.yOffset + sin(sim.animTime * 4f + coin.x * 0.02f) * 5f
            drawCoin(canvas, coin.x, cy, sim.animTime + coin.x * 0.01f)
        }

        // 8. Waiting / Boarding / Exiting Passengers
        for (p in sim.passengers) {
            if (p.state == PassengerState.ON_BOARD) continue
            if (p.x < visibleLeft - 60f || p.x > visibleRight + 60f) continue
            if (p.state == PassengerState.BOARDING && p.animProgress < 0f) continue
            if (p.state == PassengerState.EXITING && p.animProgress < 0f) continue
            val py = world.roadY(p.x)
            drawPassenger(canvas, p, py)
        }

        // 9. Vehicle (Photorealistic 2D Side-View Sprite)
        val isNightOrFog = time == TimeOfDay.NIGHT || weather == WeatherType.HEAVY_FOG || world.isInTunnel(sim.vehicleX)
        VehicleRenderer.drawVehicle(
            canvas = canvas,
            spec = sim.vehicle,
            swatch = swatch,
            centerX = sim.vehicleX,
            groundY = sim.vehicleY + sim.laneTrimOffset * 0.15f,
            pitchRad = sim.pitchRad,
            suspOffset = sim.suspOffset,
            wheelAngleRad = sim.wheelAngleRad,
            doorAnim = sim.doorAnim,
            passengersOnBoard = sim.passengersOnBoard,
            headlightsOn = input.headlightsOn,
            braking = input.brake || input.handbrake,
            reversing = input.reverseGear,
            blinkIndicator = input.indicatorsOn && sim.blinkOn,
            isNightOrFog = isNightOrFog,
            scale = 1.24f,
        )

        // 10. Tunnel arches over the vehicle (Himalayan Highway)
        for (prop in world.props) {
            if (prop.type == SceneryType.TUNNEL_SPAN) {
                if (prop.x + prop.spanWidth < visibleLeft || prop.x > visibleRight) continue
                drawTunnelSpan(canvas, prop, world, input.headlightsOn)
            }
        }

        // 11. World Particles (Dust, Exhaust, Rain Splashes, Coin Sparkles)
        drawParticles(canvas, sim)

        canvas.restore()

        // 12. Screen-space Weather Effects (Rain Streaks, Heavy Fog Veil, Tunnel Dim, Night Vignette)
        if (weather == WeatherType.RAIN && highDetail) {
            drawRainOverlay(canvas, width, height, sim.animTime)
        }
        if (weather == WeatherType.HEAVY_FOG) {
            drawFogOverlay(canvas, width, height, sim.animTime)
        }
        if (world.isInTunnel(sim.vehicleX)) {
            canvas.drawColor(0x55000000)
        }
        if (time == TimeOfDay.NIGHT) {
            drawNightVignette(canvas, width, height)
        }
    }

    private fun drawSky(canvas: Canvas, w: Float, h: Float, time: TimeOfDay, weather: WeatherType, animTime: Float) {
        val colors = when (time) {
            TimeOfDay.MORNING -> intArrayOf(0xFF285C8A.toInt(), 0xFF7FAAC4.toInt(), 0xFFF2C8A0.toInt())
            TimeOfDay.AFTERNOON -> intArrayOf(0xFF1D62A6.toInt(), 0xFF69A8D8.toInt(), 0xFFCDE7F5.toInt())
            TimeOfDay.SUNSET -> intArrayOf(0xFF27264D.toInt(), 0xFF9C4B52.toInt(), 0xFFF49D4E.toInt())
            TimeOfDay.NIGHT -> intArrayOf(0xFF050A18.toInt(), 0xFF0E1B33.toInt(), 0xFF1B2E4C.toInt())
        }
        paint.shader = LinearGradient(0f, 0f, 0f, h * 0.72f, colors, floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        if (time == TimeOfDay.NIGHT) {
            // Stars
            val rng = Random(42)
            for (i in 0 until 55) {
                val sx = rng.nextFloat() * w
                val sy = rng.nextFloat() * h * 0.42f
                val twinkle = 0.55f + 0.45f * sin(animTime * 2.5f + i)
                paint.color = ((twinkle * 220).toInt() shl 24) or 0xFFFFFF
                canvas.drawCircle(sx, sy, 1f + rng.nextFloat() * 1.4f, paint)
            }
            // Moon halo
            val mx = w * 0.76f
            val my = h * 0.19f
            paint.shader = RadialGradient(mx, my, 92f, 0x66DCEBFF, 0x00DCEBFF, Shader.TileMode.CLAMP)
            canvas.drawCircle(mx, my, 92f, paint)
            paint.shader = null
            paint.color = 0xFFF0F6FF.toInt()
            canvas.drawCircle(mx, my, 24f, paint)
        } else if (weather == WeatherType.SUNNY || time == TimeOfDay.SUNSET) {
            val sx = w * (if (time == TimeOfDay.SUNSET) 0.78f else 0.72f)
            val sy = h * (if (time == TimeOfDay.SUNSET) 0.36f else 0.18f)
            val glowCol = if (time == TimeOfDay.SUNSET) 0x88FF9E44.toInt() else 0x77FFF4C8
            paint.shader = RadialGradient(sx, sy, 160f, glowCol, 0x00FFF4C8, Shader.TileMode.CLAMP)
            canvas.drawCircle(sx, sy, 160f, paint)
            paint.shader = null
            paint.color = 0xFFFFF8DC.toInt()
            canvas.drawCircle(sx, sy, 28f, paint)
        }
    }

    private fun drawPanoramaParallax(
        canvas: Canvas,
        w: Float,
        h: Float,
        loc: LocationSpec,
        camX: Float,
        time: TimeOfDay,
        weather: WeatherType,
    ) {
        val bmp = getPanorama(loc.panoramaRes) ?: return
        val drawH = h * 0.80f
        val scale = drawH / bmp.height.toFloat()
        val tileW = bmp.width * scale
        val parallax = camX * 0.085f
        val offset = -((parallax % (tileW * 2f)) + tileW * 2f) % (tileW * 2f)

        texPaint.colorFilter = atmosphereFilter(time, weather)
        texPaint.alpha = 255
        var tileIdx = floor(parallax / tileW).toInt()
        var drawX = offset - tileW
        // Draw mirrored alternating tiles so mountain horizons NEVER have a hard seam!
        while (drawX < w + tileW) {
            canvas.save()
            val flip = (tileIdx and 1) == 1
            if (flip) {
                canvas.translate(drawX + tileW, 0f)
                canvas.scale(-scale, scale)
            } else {
                canvas.translate(drawX, 0f)
                canvas.scale(scale, scale)
            }
            canvas.drawBitmap(bmp, 0f, 0f, texPaint)
            canvas.restore()
            drawX += tileW
            tileIdx++
        }
        texPaint.colorFilter = null

        // Subtle sunlight rays on clear/morning/sunset scenes for photographic depth
        if (time != TimeOfDay.NIGHT && weather != WeatherType.RAIN && weather != WeatherType.HEAVY_FOG) {
            val rayCol = if (time == TimeOfDay.SUNSET) 0x26FFAA55 else 0x1EFFF6D6
            paint.shader = LinearGradient(w * 0.72f, 0f, w * 0.30f, h * 0.62f, intArrayOf(rayCol, 0x00000000), null, Shader.TileMode.CLAMP)
            tempPath.reset()
            tempPath.moveTo(w * 0.66f, 0f)
            tempPath.lineTo(w * 0.84f, 0f)
            tempPath.lineTo(w * 0.52f, h * 0.64f)
            tempPath.lineTo(w * 0.22f, h * 0.64f)
            tempPath.close()
            canvas.drawPath(tempPath, paint)
            paint.shader = null
        }

        // Gentle atmospheric valley fade only near bottom to keep real mountain photos vivid & sharp
        val mistColor = when (time) {
            TimeOfDay.NIGHT -> 0xB80E1A2A.toInt()
            TimeOfDay.SUNSET -> 0x884A302A.toInt()
            else -> if (loc.isArid) 0x8884674B.toInt() else 0x80254132.toInt()
        }
        paint.shader = LinearGradient(0f, h * 0.62f, 0f, h, intArrayOf(0x00000000, mistColor), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h * 0.62f, w, h, paint)
        paint.shader = null
    }

    private fun drawMistAndClouds(canvas: Canvas, w: Float, h: Float, camX: Float, animTime: Float, time: TimeOfDay, weather: WeatherType) {
        val cloudAlpha = when (weather) {
            WeatherType.SUNNY -> 0x24
            WeatherType.CLOUDY -> 0x66
            WeatherType.RAIN -> 0x8A
            WeatherType.HEAVY_FOG -> 0xB8
        }
        val rgb = when (time) {
            TimeOfDay.NIGHT -> 0x26384F
            TimeOfDay.SUNSET -> 0xF5B58A
            else -> 0xFFFFFF
        }
        paint.color = (cloudAlpha shl 24) or rgb
        val drift = animTime * 11f + camX * 0.03f
        for (i in 0 until 6) {
            val cw = 210f + (i % 3) * 85f
            val cx = (((i * 340f - drift) % (w + cw * 2f)) + (w + cw * 2f)) % (w + cw * 2f) - cw
            val cy = h * (0.12f + (i % 3) * 0.085f)
            tempRect.set(cx, cy, cx + cw, cy + 44f)
            canvas.drawOval(tempRect, paint)
            tempRect.set(cx + cw * 0.18f, cy - 18f, cx + cw * 0.72f, cy + 28f)
            canvas.drawOval(tempRect, paint)
        }
    }

    private fun drawTerrainRoad(
        canvas: Canvas,
        world: GeneratedWorld,
        left: Float,
        right: Float,
        bottomClip: Float,
        weather: WeatherType,
        time: TimeOfDay,
    ) {
        val step = 28f
        val startX = floor(left / step) * step

        // Build top road polygon path
        val fillPath = Path()
        val surfacePath = Path()
        var first = true
        var x = startX
        while (x <= right + step) {
            val y = world.roadY(x)
            if (first) {
                fillPath.moveTo(x, y)
                surfacePath.moveTo(x, y)
                first = false
            } else {
                fillPath.lineTo(x, y)
                surfacePath.lineTo(x, y)
            }
            x += step
        }
        fillPath.lineTo(right + step, bottomClip)
        fillPath.lineTo(startX, bottomClip)
        fillPath.close()

        // 1. Stone Retaining Cliff Wall underneath the road
        paint.shader = cliffShader
        canvas.drawPath(fillPath, paint)
        paint.shader = null

        // Depth shading beneath road lip
        strokePaint.color = 0x99000000.toInt()
        strokePaint.strokeWidth = 26f
        canvas.save()
        canvas.translate(0f, 34f)
        canvas.drawPath(surfacePath, strokePaint)
        canvas.restore()

        // 2. Road surface shoulder band (26px thick textured asphalt/gravel/dirt)
        val midSurface = world.surfaceAt((left + right) * 0.5f)
        val roadBand = Path()
        first = true
        x = startX
        while (x <= right + step) {
            val y = world.roadY(x)
            if (first) {
                roadBand.moveTo(x, y - 4f)
                first = false
            } else roadBand.lineTo(x, y - 4f)
            x += step
        }
        x = right + step
        while (x >= startX) {
            roadBand.lineTo(x, world.roadY(x) + 32f)
            x -= step
        }
        roadBand.close()

        paint.shader = roadTextures[midSurface]
        canvas.drawPath(roadBand, paint)
        paint.shader = null

        // Wet darkened reflective sheen when raining
        if (weather == WeatherType.RAIN) {
            paint.color = 0x55182936
            canvas.drawPath(roadBand, paint)
            strokePaint.color = 0x66BFE7FA
            strokePaint.strokeWidth = 2.6f
            canvas.drawPath(surfacePath, strokePaint)
        }

        // Crisp concrete white road edge & dashed yellow centerline (on paved roads)
        if (midSurface == RoadSurface.PAVED) {
            strokePaint.color = 0xCCE8EDF0.toInt()
            strokePaint.strokeWidth = 3f
            canvas.save()
            canvas.translate(0f, 1f)
            canvas.drawPath(surfacePath, strokePaint)
            canvas.restore()

            strokePaint.color = 0xCCF5B82E.toInt()
            strokePaint.strokeWidth = 3f
            var dx = floor(startX / 80f) * 80f
            while (dx < right) {
                if (!world.isOnBridge(dx)) {
                    canvas.drawLine(dx, world.roadY(dx) + 15f, dx + 38f, world.roadY(dx + 38f) + 15f, strokePaint)
                }
                dx += 80f
            }
        }

        // Roadside concrete safety guard posts every 260px
        var px = floor(startX / 260f) * 260f
        while (px < right) {
            if (!world.isInTunnel(px)) {
                val py = world.roadY(px)
                paint.color = 0xFFD9DEE0.toInt()
                canvas.drawRect(px - 4f, py - 24f, px + 4f, py + 4f, paint)
                paint.color = 0xFFDC2638.toInt()
                canvas.drawRect(px - 4f, py - 24f, px + 4f, py - 16f, paint)
                // Reflective dot at night
                if (time == TimeOfDay.NIGHT) {
                    paint.color = 0xFFFFD54F.toInt()
                    canvas.drawCircle(px, py - 20f, 2.6f, paint)
                }
            }
            px += 260f
        }
    }

    private fun drawProp(canvas: Canvas, prop: SceneryProp, world: GeneratedWorld, time: TimeOfDay, animTime: Float, isArid: Boolean) {
        val y = world.roadY(prop.x)
        canvas.save()
        canvas.translate(prop.x, y)
        val s = prop.scale

        when (prop.type) {
            SceneryType.PINE_TREE -> {
                canvas.scale(s, s)
                // Trunk
                paint.color = 0xFF4A3525.toInt()
                canvas.drawRect(-7f, -48f, 7f, 2f, paint)
                // Layered Himalayan pine foliage
                val greens = intArrayOf(0xFF153827.toInt(), 0xFF1E4C34.toInt(), 0xFF285F40.toInt())
                for (tier in 0..3) {
                    val tw = 50f - tier * 9f
                    val baseY = -36f - tier * 26f
                    tempPath.reset()
                    tempPath.moveTo(0f, baseY - 46f)
                    tempPath.lineTo(-tw, baseY)
                    tempPath.lineTo(tw, baseY)
                    tempPath.close()
                    paint.color = greens[tier % greens.size]
                    canvas.drawPath(tempPath, paint)
                }
            }
            SceneryType.BANANA_PLANT -> {
                canvas.scale(s, s)
                paint.color = 0xFF4E6B2E.toInt()
                canvas.drawRect(-5f, -44f, 5f, 2f, paint)
                val sway = sin(animTime * 1.8f + prop.x * 0.01f) * 4f
                for (side in listOf(-1f, 1f)) {
                    for (leaf in 0..2) {
                        tempPath.reset()
                        tempPath.moveTo(0f, -38f - leaf * 5f)
                        tempPath.quadTo(side * 28f, -66f - leaf * 8f, side * (46f + leaf * 6f) + sway, -32f - leaf * 4f)
                        tempPath.quadTo(side * 24f, -44f - leaf * 6f, 0f, -34f - leaf * 5f)
                        paint.color = if (leaf == 1) 0xFF3E7D2E.toInt() else 0xFF2E6122.toInt()
                        canvas.drawPath(tempPath, paint)
                    }
                }
            }
            SceneryType.BUSH -> {
                canvas.scale(s, s)
                paint.color = if (isArid) 0xFF7D6B4B.toInt() else 0xFF2C5E31.toInt()
                canvas.drawCircle(-14f, -10f, 15f, paint)
                canvas.drawCircle(12f, -10f, 14f, paint)
                paint.color = if (isArid) 0xFF96805B.toInt() else 0xFF3C753A.toInt()
                canvas.drawCircle(0f, -16f, 17f, paint)
            }
            SceneryType.ROCK_OUTCROP -> {
                canvas.scale(s, s)
                paint.color = if (isArid) 0xFF9E7B56.toInt() else 0xFF5D605E.toInt()
                tempPath.reset()
                tempPath.moveTo(-36f, 2f)
                tempPath.lineTo(-22f, -30f)
                tempPath.lineTo(8f, -38f)
                tempPath.lineTo(34f, -18f)
                tempPath.lineTo(42f, 2f)
                tempPath.close()
                canvas.drawPath(tempPath, paint)
                paint.color = 0x33000000
                canvas.drawLine(-22f, -30f, 8f, -38f, strokePaint)
            }
            SceneryType.TRADITIONAL_HOUSE, SceneryType.COLORFUL_HOUSE -> {
                canvas.scale(s, s)
                val wallColor = when {
                    prop.type == SceneryType.TRADITIONAL_HOUSE -> 0xFFB8A99A.toInt()
                    prop.variant == 0 -> 0xFFE5C8A0.toInt()
                    prop.variant == 1 -> 0xFF9CC0D4.toInt()
                    prop.variant == 2 -> 0xFFD9957E.toInt()
                    else -> 0xFFE8D5A8.toInt()
                }
                val roofColor = when (prop.variant % 3) {
                    0 -> 0xFF8C2D22.toInt()
                    1 -> 0xFF3B5A78.toInt()
                    else -> 0xFF474C52.toInt()
                }
                // Stone base
                paint.color = 0xFF6B655D.toInt()
                canvas.drawRect(-76f, -32f, 76f, 2f, paint)
                // Upper wall
                paint.color = wallColor
                canvas.drawRect(-74f, -92f, 74f, -32f, paint)
                // Sloped tin/slate roof
                paint.color = roofColor
                tempPath.reset()
                tempPath.moveTo(-88f, -88f)
                tempPath.lineTo(0f, -130f)
                tempPath.lineTo(88f, -88f)
                tempPath.close()
                canvas.drawPath(tempPath, paint)
                // Wooden balcony beam
                paint.color = 0xFF4E3422.toInt()
                canvas.drawRect(-74f, -52f, 74f, -45f, paint)
                // Windows (glowing warm yellow at night!)
                val winCol = if (time == TimeOfDay.NIGHT || time == TimeOfDay.SUNSET) 0xFFFFCA57.toInt() else 0xFF283A47.toInt()
                paint.color = winCol
                for (wx in listOf(-46f, 0f, 46f)) {
                    canvas.drawRect(wx - 11f, -80f, wx + 11f, -58f, paint)
                }
                // Wooden door
                paint.color = 0xFF3E2618.toInt()
                canvas.drawRect(-14f, -40f, 14f, 2f, paint)
            }
            SceneryType.TEA_SHOP, SceneryType.GROCERY_SHOP -> {
                val signBg = if (prop.type == SceneryType.TEA_SHOP) 0xFF1F5D40.toInt() else 0xFF9C2C24.toInt()
                paint.color = 0xFFD9CBB8.toInt()
                canvas.drawRect(-68f, -68f, 68f, 2f, paint)
                paint.color = 0xFF2F3E46.toInt()
                tempPath.reset()
                tempPath.moveTo(-78f, -64f)
                tempPath.lineTo(78f, -64f)
                tempPath.lineTo(70f, -84f)
                tempPath.lineTo(-70f, -84f)
                tempPath.close()
                canvas.drawPath(tempPath, paint)
                // Counter opening glowing warmly
                paint.color = if (time == TimeOfDay.NIGHT) 0xFFFFC145.toInt() else 0xFF4A3728.toInt()
                canvas.drawRect(-48f, -54f, 48f, -16f, paint)
                // Signboard
                paint.color = signBg
                canvas.drawRect(-58f, -82f, 58f, -60f, paint)
                textPaint.color = 0xFFFFF8E1.toInt()
                textPaint.textSize = 11f
                canvas.drawText(prop.label.ifEmpty { "CHAIYA PASAL" }, 0f, -67f, textPaint)
            }
            SceneryType.FUEL_STATION -> {
                // Overhead canopy
                paint.color = 0xFFDC2638.toInt()
                canvas.drawRect(-88f, -110f, 88f, -88f, paint)
                paint.color = 0xFFF5F7F8.toInt()
                canvas.drawRect(-88f, -94f, 88f, -88f, paint)
                textPaint.color = 0xFFFFFFFF.toInt()
                textPaint.textSize = 13f
                canvas.drawText(prop.label.ifEmpty { "FUEL STOP" }, 0f, -96f, textPaint)
                // Pillars & pumps
                paint.color = 0xFFCFD8DC.toInt()
                canvas.drawRect(-64f, -88f, -54f, 2f, paint)
                canvas.drawRect(54f, -88f, 64f, 2f, paint)
                paint.color = 0xFFF5A623.toInt()
                canvas.drawRect(-14f, -44f, 14f, 2f, paint)
                paint.color = 0xFF1A252B.toInt()
                canvas.drawRect(-10f, -38f, 10f, -24f, paint)
            }
            SceneryType.BUS_STOP -> {
                // Covered waiting shelter
                paint.color = 0xFF3E4B52.toInt()
                canvas.drawRect(-76f, -88f, -68f, 2f, paint)
                canvas.drawRect(68f, -88f, 76f, 2f, paint)
                paint.color = 0xFF1B5E7B.toInt()
                canvas.drawRect(-86f, -96f, 86f, -82f, paint)
                // Bench
                paint.color = 0xFF6B4226.toInt()
                canvas.drawRect(-56f, -18f, 56f, -10f, paint)
                // Stop signboard pole
                paint.color = 0xFFF5A623.toInt()
                canvas.drawRect(-62f, -118f, 62f, -96f, paint)
                textPaint.color = 0xFF0F171A.toInt()
                textPaint.textSize = 11.5f
                canvas.drawText(prop.label.ifEmpty { "BUS STOP" }, 0f, -103f, textPaint)
            }
            SceneryType.PRAYER_FLAGS -> {
                val span = prop.spanWidth.coerceAtLeast(180f)
                paint.color = 0xFF423A30.toInt()
                canvas.drawRect(-2f, -124f, 3f, 2f, paint)
                canvas.drawRect(span - 2f, -124f, span + 3f, 2f, paint)
                val flagColors = intArrayOf(0xFF1E88E5.toInt(), 0xFFFFFFFF.toInt(), 0xFFE53935.toInt(), 0xFF43A047.toInt(), 0xFFFDD835.toInt())
                val count = (span / 16f).toInt().coerceAtLeast(6)
                strokePaint.color = 0xFFDDD6C6.toInt()
                strokePaint.strokeWidth = 1.4f
                for (i in 0 until count) {
                    val t = i.toFloat() / count
                    val fx = t * span
                    val sag = sin(t * PI.toFloat()) * 22f
                    val flutter = sin(animTime * 4.5f + i * 0.8f) * 3.5f
                    val fy = -120f + sag
                    paint.color = flagColors[i % flagColors.size]
                    tempPath.reset()
                    tempPath.moveTo(fx, fy)
                    tempPath.lineTo(fx + 12f, fy)
                    tempPath.lineTo(fx + 11f + flutter, fy + 16f)
                    tempPath.lineTo(fx + flutter, fy + 15f)
                    tempPath.close()
                    canvas.drawPath(tempPath, paint)
                }
            }
            SceneryType.WATERFALL_DISTANT -> {
                canvas.scale(s, s)
                paint.shader = LinearGradient(0f, -260f, 0f, -10f, intArrayOf(0xAAECF7FF.toInt(), 0x998ED1E6.toInt(), 0x22FFFFFF), null, Shader.TileMode.CLAMP)
                val shimmer = sin(animTime * 6f + prop.x) * 4f
                canvas.drawRect(-14f + shimmer * 0.4f, -260f, 14f + shimmer * 0.4f, -8f, paint)
                paint.shader = null
                paint.color = 0x77FFFFFF
                canvas.drawCircle(0f, -14f, 24f + abs(shimmer), paint)
            }
            SceneryType.STREET_LAMP -> {
                paint.color = 0xFF3A4246.toInt()
                canvas.drawRect(-3f, -126f, 3f, 2f, paint)
                canvas.drawRect(-3f, -126f, 22f, -121f, paint)
                val bulbOn = time == TimeOfDay.NIGHT || time == TimeOfDay.SUNSET
                paint.color = if (bulbOn) 0xFFFFE599.toInt() else 0xFF9AA3A8.toInt()
                canvas.drawCircle(19f, -118f, 4.5f, paint)
                if (bulbOn) {
                    paint.shader = RadialGradient(19f, -114f, 88f, 0x77FFE082, 0x00FFE082, Shader.TileMode.CLAMP)
                    canvas.drawCircle(19f, -114f, 88f, paint)
                    paint.shader = null
                }
            }
            SceneryType.ROAD_SIGN_CURVE, SceneryType.ROAD_SIGN_HILL -> {
                paint.color = 0xFF3A3E40.toInt()
                canvas.drawRect(-2.5f, -68f, 2.5f, 2f, paint)
                tempPath.reset()
                tempPath.moveTo(0f, -96f)
                tempPath.lineTo(-22f, -62f)
                tempPath.lineTo(22f, -62f)
                tempPath.close()
                paint.color = 0xFFF5C518.toInt()
                canvas.drawPath(tempPath, paint)
                strokePaint.color = 0xFFDC2638.toInt()
                strokePaint.strokeWidth = 3f
                canvas.drawPath(tempPath, strokePaint)
                textPaint.color = 0xFF101010.toInt()
                textPaint.textSize = 14f
                canvas.drawText(if (prop.type == SceneryType.ROAD_SIGN_CURVE) "⇄" else "⛰", 0f, -69f, textPaint)
            }
            SceneryType.MILE_MARKER -> {
                paint.color = 0xFFECEFF1.toInt()
                tempRect.set(-19f, -34f, 19f, 2f)
                canvas.drawRoundRect(tempRect, 8f, 8f, paint)
                paint.color = 0xFF1B6E4A.toInt()
                tempRect.set(-19f, -34f, 19f, -18f)
                canvas.drawRoundRect(tempRect, 6f, 6f, paint)
                textPaint.color = 0xFF111111.toInt()
                textPaint.textSize = 8.5f
                canvas.drawText(prop.label, 0f, -7f, textPaint)
            }
            SceneryType.SUSPENSION_BRIDGE -> {
                val halfSpan = prop.spanWidth * 0.5f
                // Tall steel suspension towers
                paint.color = 0xFF455A64.toInt()
                canvas.drawRect(-halfSpan - 12f, -170f, -halfSpan + 12f, 30f, paint)
                canvas.drawRect(halfSpan - 12f, -170f, halfSpan + 12f, 30f, paint)
                // Main catenary cables
                strokePaint.color = 0xFFCFD8DC.toInt()
                strokePaint.strokeWidth = 4f
                tempPath.reset()
                tempPath.moveTo(-halfSpan, -158f)
                tempPath.quadTo(0f, -32f, halfSpan, -158f)
                canvas.drawPath(tempPath, strokePaint)
                // Vertical hanger cables
                strokePaint.strokeWidth = 1.6f
                var hx = -halfSpan + 32f
                while (hx < halfSpan) {
                    val n = (hx / halfSpan).coerceIn(-1f, 1f)
                    val cableY = -32f - (n * n) * 126f
                    canvas.drawLine(hx, cableY, hx, 0f, strokePaint)
                    hx += 38f
                }
            }
            SceneryType.TUNNEL_SPAN -> Unit
        }
        canvas.restore()
    }

    private fun drawTunnelSpan(canvas: Canvas, prop: SceneryProp, world: GeneratedWorld, headlightsOn: Boolean) {
        val sx = prop.x
        val len = prop.spanWidth
        val sy = world.roadY(sx)
        // Rocky mountain shell overhead
        paint.color = 0xFF282C2E.toInt()
        canvas.drawRect(sx, sy - 235f, sx + len, sy - 115f, paint)
        paint.color = 0xFF1A1E20.toInt()
        canvas.drawRect(sx, sy - 115f, sx + len, sy - 102f, paint)
        // Interior warm tunnel ceiling lamps
        var lx = sx + 80f
        while (lx < sx + len - 40f) {
            paint.color = 0xFFFFD166.toInt()
            canvas.drawRect(lx - 14f, sy - 110f, lx + 14f, sy - 104f, paint)
            paint.shader = RadialGradient(lx, sy - 92f, 92f, 0x55FFD166, 0x00FFD166, Shader.TileMode.CLAMP)
            canvas.drawCircle(lx, sy - 92f, 92f, paint)
            paint.shader = null
            lx += 160f
        }
        // Entry & Exit concrete portals
        paint.color = 0xFF7D8589.toInt()
        canvas.drawRect(sx - 18f, sy - 165f, sx + 10f, sy + 6f, paint)
        canvas.drawRect(sx + len - 10f, sy - 165f, sx + len + 18f, sy + 6f, paint)
        if (!headlightsOn) {
            paint.color = 0x33000000
            canvas.drawRect(sx, sy - 102f, sx + len, sy + 6f, paint)
        }
    }

    private fun drawParkingBay(canvas: Canvas, world: GeneratedWorld, pz: com.example.data.ParkingZone, animTime: Float) {
        val y = world.roadY(pz.x + pz.lengthPx * 0.5f)
        val pulse = 0.55f + 0.45f * sin(animTime * 4.5f)
        // Glowing translucent bay rectangle
        val col = if (pz.holdProgress > 0.05f) 0xFF23B26D.toInt() else 0xFFF5A623.toInt()
        paint.color = ((pulse * 75).toInt() shl 24) or (col and 0x00FFFFFF)
        canvas.drawRect(pz.x, y - 16f, pz.x + pz.lengthPx, y + 32f, paint)

        strokePaint.color = col
        strokePaint.strokeWidth = 4f
        canvas.drawRect(pz.x, y - 16f, pz.x + pz.lengthPx, y + 32f, strokePaint)

        // Overhead glowing beacon chevron
        val bx = pz.x + pz.lengthPx * 0.5f
        val bob = sin(animTime * 5f) * 8f
        paint.color = col
        tempPath.reset()
        tempPath.moveTo(bx, y - 125f + bob)
        tempPath.lineTo(bx - 16f, y - 150f + bob)
        tempPath.lineTo(bx + 16f, y - 150f + bob)
        tempPath.close()
        canvas.drawPath(tempPath, paint)

        textPaint.color = col
        textPaint.textSize = 15f
        val label = if (pz.requireReverse) "REVERSE IN" else "PARK HERE"
        canvas.drawText(label, bx, y - 158f + bob, textPaint)
    }

    private fun drawCoin(canvas: Canvas, x: Float, y: Float, phase: Float) {
        val spin = cos(phase * 3.8f).coerceAtLeast(0.25f)
        canvas.save()
        canvas.translate(x, y)
        // Glow halo
        paint.shader = RadialGradient(0f, 0f, 22f, 0x88FFD54F.toInt(), 0x00FFD54F, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, 22f, paint)
        paint.shader = null

        tempRect.set(-12f * spin, -12f, 12f * spin, 12f)
        paint.color = 0xFFF5A623.toInt()
        canvas.drawOval(tempRect, paint)
        strokePaint.color = 0xFFFFE57F.toInt()
        strokePaint.strokeWidth = 2f
        canvas.drawOval(tempRect, strokePaint)
        canvas.restore()
    }

    private fun drawPassenger(canvas: Canvas, p: com.example.data.WaitingPassenger, groundY: Float) {
        canvas.save()
        canvas.translate(p.x, groundY)
        canvas.scale(p.heightScale, p.heightScale)
        val stride = if (p.state == PassengerState.BOARDING || p.state == PassengerState.EXITING) {
            sin(p.walkPhase) * 6f
        } else 0f
        // Shadow
        paint.color = 0x66000000
        tempRect.set(-10f, -4f, 10f, 3f)
        canvas.drawOval(tempRect, paint)
        // Legs
        strokePaint.color = p.pantColor.toInt()
        strokePaint.strokeWidth = 4.6f
        canvas.drawLine(-3f, -20f, -3f - stride, -2f, strokePaint)
        canvas.drawLine(3f, -20f, 3f + stride, -2f, strokePaint)
        // Backpack
        if (p.hasBackpack) {
            paint.color = 0xFF3D342C.toInt()
            tempRect.set(-11f, -38f, -4f, -22f)
            canvas.drawRoundRect(tempRect, 3f, 3f, paint)
        }
        // Coat / Kurta torso
        paint.color = p.coatColor.toInt()
        tempRect.set(-7f, -40f, 7f, -19f)
        canvas.drawRoundRect(tempRect, 4f, 4f, paint)
        // Scarf accent
        paint.color = p.scarfColor.toInt()
        canvas.drawRect(-6f, -40f, 6f, -36f, paint)
        // Head
        paint.color = 0xFFD2A17E.toInt()
        canvas.drawCircle(0f, -47f, 6.2f, paint)
        // Dhaka cap / hair
        paint.color = if (p.hasCap) 0xFF9B2C2C.toInt() else 0xFF1F1A17.toInt()
        tempRect.set(-6.5f, -54f, 6.5f, -46f)
        canvas.drawArc(tempRect, 180f, 180f, true, paint)
        // Waving arm while waiting
        if (p.state == PassengerState.WAITING) {
            val wave = sin(p.walkPhase * 1.4f) * 6f
            strokePaint.color = p.coatColor.toInt()
            strokePaint.strokeWidth = 3.4f
            canvas.drawLine(5f, -36f, 12f, -48f + wave, strokePaint)
        }
        canvas.restore()
    }

    private fun drawParticles(canvas: Canvas, sim: ActiveSimulation) {
        for (p in sim.particles) {
            val frac = (1f - (p.life / p.maxLife)).coerceIn(0f, 1f)
            val a = (((p.color ushr 24) and 0xFF) * frac).toInt().coerceIn(0, 255)
            paint.color = (a shl 24) or (p.color.toInt() and 0x00FFFFFF)
            canvas.drawCircle(p.x, p.y, p.size, paint)
        }
    }

    private fun drawRainOverlay(canvas: Canvas, w: Float, h: Float, animTime: Float) {
        strokePaint.color = 0x55CBE4F5
        strokePaint.strokeWidth = 1.6f
        val count = 90
        for (i in 0 until count) {
            val rx = ((i * 97f + animTime * 210f * ((i % 3) + 1) * 0.4f) % w)
            val ry = ((i * 63f + animTime * 720f * ((i % 2) + 0.8f)) % h)
            canvas.drawLine(rx, ry, rx - 10f, ry + 26f, strokePaint)
        }
    }

    private fun drawFogOverlay(canvas: Canvas, w: Float, h: Float, animTime: Float) {
        val pulse = (0.42f + 0.08f * sin(animTime * 0.9f))
        val alpha = (pulse * 255).toInt()
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf((alpha shl 24) or 0xCBD8DE, ((alpha / 2) shl 24) or 0xDDE7EB, (alpha shl 24) or 0xC1CED6),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    private fun drawNightVignette(canvas: Canvas, w: Float, h: Float) {
        paint.shader = RadialGradient(
            w * 0.45f, h * 0.62f, w * 0.72f,
            intArrayOf(0x00050A18, 0x77050A18, 0xCC03060E.toInt()),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }
}
