package com.example.game

import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.data.PaintSwatch
import com.example.data.VehicleKind
import com.example.data.VehicleSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object VehicleRenderer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tempRect = RectF()
    private val tempPath = Path()

    fun drawVehicle(
        canvas: android.graphics.Canvas,
        spec: VehicleSpec,
        swatch: PaintSwatch,
        centerX: Float,
        groundY: Float,
        pitchRad: Float,
        suspOffset: Float,
        wheelAngleRad: Float,
        doorAnim: Float,
        passengersOnBoard: Int,
        headlightsOn: Boolean,
        braking: Boolean,
        reversing: Boolean,
        blinkIndicator: Boolean,
        isNightOrFog: Boolean,
        scale: Float = 1f,
    ) {
        canvas.save()
        canvas.translate(centerX, groundY)
        canvas.scale(scale, scale)

        // Contact ground shadow (remains aligned on road)
        canvas.save()
        canvas.rotate(pitchRad * 180f / PI.toFloat())
        val shadowLen = spec.bodyLengthPx * 0.56f
        paint.shader = RadialGradient(
            0f, -2f, shadowLen,
            intArrayOf(0xAA000000.toInt(), 0x55000000, 0x00000000),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        tempRect.set(-shadowLen, -10f, shadowLen, 10f)
        canvas.drawOval(tempRect, paint)
        paint.shader = null
        canvas.restore()

        // Rotate whole vehicle by suspension pitch around wheel baseline
        canvas.rotate(pitchRad * 180f / PI.toFloat())

        val halfL = spec.bodyLengthPx * 0.5f
        val r = spec.wheelRadiusPx
        val halfWB = spec.wheelBasePx * 0.5f
        val wheelY = -r
        val bodyBottom = -spec.groundClearancePx + suspOffset * 0.55f
        val bodyTop = bodyBottom - spec.bodyHeightPx

        // Draw volumetric headlight beam behind front glass (additive look)
        if (headlightsOn) {
            val hlX = halfL - 3f
            val hlY = bodyBottom - spec.bodyHeightPx * 0.28f
            val beamLen = if (isNightOrFog) 420f else 190f
            val beamAlpha = if (isNightOrFog) 0x99 else 0x38
            val beamGrad = LinearGradient(
                hlX, hlY, hlX + beamLen, hlY + 26f,
                intArrayOf((beamAlpha shl 24) or 0xFFF3C4, ((beamAlpha / 3) shl 24) or 0xFFF1C0, 0x00FFF1C0),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            glowPaint.shader = beamGrad
            tempPath.reset()
            tempPath.moveTo(hlX, hlY - 6f)
            tempPath.lineTo(hlX + beamLen, hlY - 48f)
            tempPath.lineTo(hlX + beamLen, hlY + 78f)
            tempPath.lineTo(hlX, hlY + 8f)
            tempPath.close()
            canvas.drawPath(tempPath, glowPaint)
            glowPaint.shader = null
        }

        // Draw undercarriage chassis frame & leaf springs
        paint.color = 0xFF1A1E21.toInt()
        tempRect.set(-halfL + 16f, bodyBottom - 6f, halfL - 16f, wheelY + 2f)
        canvas.drawRoundRect(tempRect, 4f, 4f, paint)

        // Draw exhaust pipe
        paint.color = 0xFF3E4548.toInt()
        canvas.drawRect(-halfL + 4f, bodyBottom - 2f, -halfL + 22f, bodyBottom + 4f, paint)

        // Colors derived from paint swatch for photorealistic metallic shading
        val baseColor = swatch.primaryColor.toArgb()
        val accentColor = swatch.accentColor.toArgb()
        val lighter = shiftBrightness(baseColor, 1.24f)
        val darker = shiftBrightness(baseColor, 0.62f)
        val deep = shiftBrightness(baseColor, 0.42f)

        // Wheel arch cutouts positions
        val rearAxleX = -halfWB
        val frontAxleX = halfWB
        val extraRearAxleX = if (spec.kind == VehicleKind.COACH_BUS) rearAxleX + r * 2.15f else null

        // Draw body silhouette specific to vehicle kind
        when (spec.kind) {
            VehicleKind.LOCAL_BUS -> drawLocalBusBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard, doorAnim)
            VehicleKind.TOURIST_BUS -> drawTouristBusBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard, doorAnim)
            VehicleKind.COACH_BUS -> drawCoachBusBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard, doorAnim)
            VehicleKind.MINI_BUS -> drawMiniBusBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard, doorAnim)
            VehicleKind.SCORPIO -> drawScorpioBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard)
            VehicleKind.BOLERO -> drawBoleroBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard)
            VehicleKind.PASSENGER_JEEP -> drawJeepBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard)
            VehicleKind.PICKUP_TRUCK -> drawPickupBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard)
            VehicleKind.RURAL_TEMPO -> drawRuralTempoBody(canvas, halfL, bodyTop, bodyBottom, lighter, baseColor, darker, deep, accentColor, passengersOnBoard)
        }

        // Dark recessed wheel wells so tires sit convincingly inside body
        drawWheelWell(canvas, rearAxleX, bodyBottom, r * 1.24f)
        drawWheelWell(canvas, frontAxleX, bodyBottom, r * 1.24f)
        if (extraRearAxleX != null) {
            drawWheelWell(canvas, extraRearAxleX, bodyBottom, r * 1.24f)
        }

        // Headlight lens + glow
        val hlX = halfL - 5f
        val hlY = bodyBottom - spec.bodyHeightPx * 0.25f
        paint.color = if (headlightsOn) 0xFFFFF7CC.toInt() else 0xFFDADCD8.toInt()
        tempRect.set(hlX - 5f, hlY - 6f, hlX + 5f, hlY + 6f)
        canvas.drawRoundRect(tempRect, 3f, 3f, paint)
        if (headlightsOn) {
            glowPaint.shader = RadialGradient(hlX + 2f, hlY, 26f, 0xCCFFF2A6.toInt(), 0x00FFF2A6, Shader.TileMode.CLAMP)
            canvas.drawCircle(hlX + 2f, hlY, 26f, glowPaint)
            glowPaint.shader = null
        }

        // Tail / Brake light
        val tlX = -halfL + 4f
        val tlY = bodyBottom - spec.bodyHeightPx * 0.27f
        paint.color = if (braking) 0xFFFF1E28.toInt() else 0xFF8C1418.toInt()
        tempRect.set(tlX - 4f, tlY - 7f, tlX + 4f, tlY + 7f)
        canvas.drawRoundRect(tempRect, 2f, 2f, paint)
        if (braking) {
            glowPaint.shader = RadialGradient(tlX - 2f, tlY, 28f, 0xCCFF1A24.toInt(), 0x00FF1A24, Shader.TileMode.CLAMP)
            canvas.drawCircle(tlX - 2f, tlY, 28f, glowPaint)
            glowPaint.shader = null
        }

        // Reverse white lamp
        if (reversing) {
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(tlX + 1f, tlY + 11f, 3.8f, paint)
            glowPaint.shader = RadialGradient(tlX, tlY + 11f, 16f, 0x99FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawCircle(tlX, tlY + 11f, 16f, glowPaint)
            glowPaint.shader = null
        }

        // Amber indicator lights (front & rear)
        if (blinkIndicator) {
            paint.color = 0xFFFFB020.toInt()
            canvas.drawCircle(hlX - 4f, hlY + 9f, 4f, paint)
            canvas.drawCircle(tlX + 3f, tlY - 10f, 3.6f, paint)
            glowPaint.shader = RadialGradient(hlX - 4f, hlY + 9f, 14f, 0xAAFFB020.toInt(), 0x00FFB020, Shader.TileMode.CLAMP)
            canvas.drawCircle(hlX - 4f, hlY + 9f, 14f, glowPaint)
            glowPaint.shader = null
        }

        // Side mirror arm
        paint.color = 0xFF1E2226.toInt()
        strokePaint.color = 0xFF1E2226.toInt()
        strokePaint.strokeWidth = 2.6f
        val mirX = halfL - 10f
        val mirY = bodyTop + spec.bodyHeightPx * 0.34f
        canvas.drawLine(mirX - 2f, mirY + 8f, mirX + 7f, mirY + 2f, strokePaint)
        tempRect.set(mirX + 5f, mirY - 4f, mirX + 10f, mirY + 10f)
        canvas.drawRoundRect(tempRect, 2f, 2f, paint)

        // Realistic rotating wheels (front, rear, plus dual-axle for coach)
        drawWheel(canvas, rearAxleX, wheelY, r, wheelAngleRad, isHeavy = spec.massKg > 4000f)
        if (extraRearAxleX != null) {
            drawWheel(canvas, extraRearAxleX, wheelY, r, wheelAngleRad, isHeavy = true)
        }
        drawWheel(canvas, frontAxleX, wheelY, r, wheelAngleRad, isHeavy = spec.massKg > 4000f)

        canvas.restore()
    }

    private fun drawWheelWell(canvas: android.graphics.Canvas, axX: Float, bodyBottom: Float, wellR: Float) {
        paint.color = 0xFF0E1113.toInt()
        tempRect.set(axX - wellR, bodyBottom - wellR * 0.92f, axX + wellR, bodyBottom + 6f)
        canvas.drawArc(tempRect, 180f, 180f, true, paint)
        strokePaint.color = 0xFF2E3438.toInt()
        strokePaint.strokeWidth = 3.5f
        canvas.drawArc(tempRect, 180f, 180f, false, strokePaint)
    }

    private fun drawWheel(canvas: android.graphics.Canvas, x: Float, y: Float, radius: Float, angleRad: Float, isHeavy: Boolean) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(angleRad * 180f / PI.toFloat())

        // Rubber tire outer gradient
        paint.shader = RadialGradient(
            0f, 0f, radius,
            intArrayOf(0xFF1A1C1E.toInt(), 0xFF272B2E.toInt(), 0xFF111315.toInt()),
            floatArrayOf(0.55f, 0.82f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(0f, 0f, radius, paint)
        paint.shader = null

        // Subtle tire tread notches along perimeter
        strokePaint.color = 0xFF0B0C0D.toInt()
        strokePaint.strokeWidth = 2.4f
        for (i in 0 until 12) {
            val a = i * (PI / 6.0)
            val ix = cos(a).toFloat() * (radius - 3.2f)
            val iy = sin(a).toFloat() * (radius - 3.2f)
            val ox = cos(a).toFloat() * radius
            val oy = sin(a).toFloat() * radius
            canvas.drawLine(ix, iy, ox, oy, strokePaint)
        }

        // Metallic rim
        val rimR = radius * (if (isHeavy) 0.56f else 0.62f)
        paint.shader = RadialGradient(
            -rimR * 0.25f, -rimR * 0.25f, rimR * 1.15f,
            intArrayOf(0xFFE7ECEF.toInt(), 0xFF9AA3A8.toInt(), 0xFF454C52.toInt()),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(0f, 0f, rimR, paint)
        paint.shader = null

        // Spokes / vent holes
        paint.color = 0xFF2B3136.toInt()
        val spokes = if (isHeavy) 8 else 6
        for (i in 0 until spokes) {
            val a = i * (2.0 * PI / spokes)
            val hx = cos(a).toFloat() * rimR * 0.60f
            val hy = sin(a).toFloat() * rimR * 0.60f
            canvas.drawCircle(hx, hy, rimR * (if (isHeavy) 0.14f else 0.18f), paint)
        }

        // Hub cap & lug nuts
        paint.color = if (isHeavy) 0xFF394046.toInt() else 0xFFCFD6DA.toInt()
        canvas.drawCircle(0f, 0f, rimR * 0.30f, paint)
        paint.color = 0xFFDC2638.toInt()
        canvas.drawCircle(0f, 0f, rimR * 0.10f, paint)

        canvas.restore()
    }

    private fun drawBodyGradient(
        canvas: android.graphics.Canvas,
        rect: RectF,
        topRadius: Float,
        lighter: Int,
        baseColor: Int,
        darker: Int,
        deep: Int,
    ) {
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(lighter, baseColor, darker, deep),
            floatArrayOf(0f, 0.22f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, topRadius, topRadius, paint)
        paint.shader = null
    }

    private fun drawWindowStripWithPassengers(
        canvas: android.graphics.Canvas,
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        count: Int,
        passengersOnBoard: Int,
        hasDriver: Boolean = true,
    ) {
        val gap = 4.5f
        val winW = ((right - left) - gap * (count - 1)) / count
        val passengerColors = intArrayOf(0xFF2B6CB0.toInt(), 0xFFC53030.toInt(), 0xFF2F855A.toInt(), 0xFFD69E2E.toInt(), 0xFF805AD5.toInt(), 0xFFDD6B20.toInt())
        for (i in 0 until count) {
            val wl = left + i * (winW + gap)
            val wr = wl + winW
            tempRect.set(wl, top, wr, bottom)
            // Tinted interior glass backdrop
            paint.shader = LinearGradient(
                wl, top, wl, bottom,
                intArrayOf(0xFF1E3240.toInt(), 0xFF101C24.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(tempRect, 4f, 4f, paint)
            paint.shader = null

            // Draw seated driver in frontmost window
            val isDriverWin = hasDriver && i == count - 1
            if (isDriverWin) {
                drawSilhouettePassenger(canvas, wl + winW * 0.56f, bottom - 1f, (bottom - top) * 0.72f, 0xFFE5A93C.toInt(), isDriver = true)
            } else if (passengersOnBoard > 0) {
                val seatIndex = i * 2
                if (seatIndex < passengersOnBoard) {
                    drawSilhouettePassenger(canvas, wl + winW * 0.36f, bottom - 1f, (bottom - top) * 0.68f, passengerColors[i % passengerColors.size])
                }
                if (seatIndex + 1 < passengersOnBoard && winW > 20f) {
                    drawSilhouettePassenger(canvas, wl + winW * 0.70f, bottom - 1f, (bottom - top) * 0.66f, passengerColors[(i + 2) % passengerColors.size])
                }
            }

            // Diagonal glass reflection highlight
            paint.color = 0x38DCEEFF
            tempPath.reset()
            tempPath.moveTo(wl + 3f, bottom - 2f)
            tempPath.lineTo(wl + winW * 0.34f, top + 2f)
            tempPath.lineTo(wl + winW * 0.52f, top + 2f)
            tempPath.lineTo(wl + winW * 0.16f, bottom - 2f)
            tempPath.close()
            canvas.drawPath(tempPath, paint)

            // Rubber window seal
            strokePaint.color = 0xFF111518.toInt()
            strokePaint.strokeWidth = 1.6f
            canvas.drawRoundRect(tempRect, 4f, 4f, strokePaint)
        }
    }

    private fun drawSilhouettePassenger(
        canvas: android.graphics.Canvas,
        cx: Float,
        seatY: Float,
        h: Float,
        shirtColor: Int,
        isDriver: Boolean = false,
    ) {
        // Shoulders
        paint.color = shirtColor
        tempRect.set(cx - h * 0.32f, seatY - h * 0.52f, cx + h * 0.32f, seatY)
        canvas.drawRoundRect(tempRect, 4f, 4f, paint)
        // Head
        paint.color = 0xFFD2A17E.toInt()
        canvas.drawCircle(cx, seatY - h * 0.70f, h * 0.21f, paint)
        // Hair / cap
        paint.color = if (isDriver) 0xFF1E293B.toInt() else 0xFF1F1A17.toInt()
        tempRect.set(cx - h * 0.22f, seatY - h * 0.92f, cx + h * 0.22f, seatY - h * 0.68f)
        canvas.drawArc(tempRect, 180f, 180f, true, paint)
    }

    private fun drawRoofLuggageRack(canvas: android.graphics.Canvas, left: Float, right: Float, roofY: Float) {
        strokePaint.color = 0xFF282D30.toInt()
        strokePaint.strokeWidth = 2.5f
        val rackH = 11f
        canvas.drawLine(left, roofY - rackH, right, roofY - rackH, strokePaint)
        var px = left
        while (px <= right) {
            canvas.drawLine(px, roofY, px, roofY - rackH, strokePaint)
            px += 24f
        }
        // Luggage bundles, tarpaulin sacks & spare tire
        val sackColors = intArrayOf(0xFF1E5689.toInt(), 0xFFA35B2B.toInt(), 0xFF2E6B47.toInt(), 0xFF7B3F22.toInt())
        var bx = left + 8f
        var idx = 0
        while (bx < right - 34f) {
            val bw = 24f + (idx % 3) * 8f
            val bh = 12f + (idx % 2) * 5f
            paint.color = sackColors[idx % sackColors.size]
            tempRect.set(bx, roofY - bh - 2f, bx + bw, roofY - 1f)
            canvas.drawRoundRect(tempRect, 5f, 5f, paint)
            strokePaint.color = 0x55000000
            strokePaint.strokeWidth = 1f
            canvas.drawRoundRect(tempRect, 5f, 5f, strokePaint)
            bx += bw + 6f
            idx++
        }
    }

    private fun drawPassengerDoor(canvas: android.graphics.Canvas, left: Float, top: Float, bottom: Float, w: Float, doorAnim: Float, bodyColor: Int) {
        // Dark cabin interior doorway
        paint.color = 0xFF0E1316.toInt()
        tempRect.set(left, top, left + w, bottom)
        canvas.drawRoundRect(tempRect, 3f, 3f, paint)
        // Step lights inside doorway
        if (doorAnim > 0.1f) {
            paint.color = 0xFFFFD166.toInt()
            canvas.drawRect(left + 3f, bottom - 7f, left + w - 3f, bottom - 4f, paint)
            canvas.drawRect(left + 3f, bottom - 14f, left + w - 3f, bottom - 11f, paint)
        }
        // Sliding door panel moves left/folds as doorAnim -> 1
        val slideOffset = doorAnim * (w * 0.88f)
        paint.color = shiftBrightness(bodyColor, 0.86f)
        tempRect.set(left - slideOffset, top, left + w - slideOffset, bottom)
        canvas.drawRoundRect(tempRect, 2f, 2f, paint)
        paint.color = 0xFF1A2A35.toInt()
        tempRect.set(left + 3f - slideOffset, top + 4f, left + w - 3f - slideOffset, top + (bottom - top) * 0.50f)
        canvas.drawRoundRect(tempRect, 2f, 2f, paint)
        strokePaint.color = 0xFF101417.toInt()
        strokePaint.strokeWidth = 1.5f
        tempRect.set(left - slideOffset, top, left + w - slideOffset, bottom)
        canvas.drawRoundRect(tempRect, 2f, 2f, strokePaint)
    }

    private fun drawLocalBusBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
        doorAnim: Float,
    ) {
        // Ornate roof rack typical of Nepali highway/hill buses
        drawRoofLuggageRack(canvas, -halfL + 18f, halfL - 52f, top)
        // Rear steel access ladder
        strokePaint.color = 0xFF424A50.toInt()
        strokePaint.strokeWidth = 2.2f
        canvas.drawLine(-halfL - 3f, top + 8f, -halfL - 3f, bottom - 16f, strokePaint)
        for (ry in 0..4) {
            val yy = top + 14f + ry * 12f
            canvas.drawLine(-halfL - 3f, yy, -halfL + 2f, yy, strokePaint)
        }

        // Main box body
        tempRect.set(-halfL, top, halfL, bottom)
        drawBodyGradient(canvas, tempRect, 10f, lighter, base, darker, deep)

        // Nepali folk-art decorative stripes along flank
        paint.color = accent
        canvas.drawRect(-halfL + 2f, bottom - 34f, halfL - 2f, bottom - 26f, paint)
        paint.color = 0xFF1E8449.toInt()
        canvas.drawRect(-halfL + 2f, bottom - 26f, halfL - 2f, bottom - 21f, paint)
        paint.color = 0xFFECEFF1.toInt()
        canvas.drawRect(-halfL + 2f, bottom - 38f, halfL - 2f, bottom - 34f, paint)

        // Windows + visible seated passengers
        drawWindowStripWithPassengers(canvas, -halfL + 14f, halfL - 38f, top + 10f, top + 40f, count = 6, passengersOnBoard = passengersOnBoard)

        // Front windshield curve
        paint.color = 0xFF182C38.toInt()
        tempRect.set(halfL - 28f, top + 10f, halfL - 3f, top + 42f)
        canvas.drawRoundRect(tempRect, 4f, 4f, paint)
        drawSilhouettePassenger(canvas, halfL - 16f, top + 41f, 24f, 0xFF3182CE.toInt(), isDriver = true)

        // Folding passenger door near front
        drawPassengerDoor(canvas, halfL - 54f, top + 12f, bottom - 4f, 22f, doorAnim, base)

        // Steel front bumper
        paint.color = 0xFF282D30.toInt()
        tempRect.set(halfL - 10f, bottom - 11f, halfL + 4f, bottom + 2f)
        canvas.drawRoundRect(tempRect, 3f, 3f, paint)
        paint.color = accent
        canvas.drawRect(halfL - 10f, bottom - 6f, halfL + 3f, bottom - 3f, paint)
    }

    private fun drawTouristBusBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
        doorAnim: Float,
    ) {
        // Rooftop AC unit pods
        paint.color = 0xFFE6ECEE.toInt()
        tempRect.set(-halfL + 44f, top - 11f, 18f, top + 2f)
        canvas.drawRoundRect(tempRect, 6f, 6f, paint)

        tempRect.set(-halfL, top, halfL, bottom)
        drawBodyGradient(canvas, tempRect, 14f, lighter, base, darker, deep)

        // Sleek sweeping tourist swoosh
        paint.color = accent
        tempPath.reset()
        tempPath.moveTo(-halfL + 4f, bottom - 22f)
        tempPath.quadTo(0f, bottom - 46f, halfL - 4f, bottom - 20f)
        tempPath.lineTo(halfL - 4f, bottom - 12f)
        tempPath.quadTo(0f, bottom - 34f, -halfL + 4f, bottom - 14f)
        tempPath.close()
        canvas.drawPath(tempPath, paint)

        // Under-floor luggage compartment seams
        strokePaint.color = 0x55000000
        strokePaint.strokeWidth = 1.4f
        canvas.drawRect(-52f, bottom - 25f, 52f, bottom - 4f, strokePaint)
        canvas.drawLine(0f, bottom - 25f, 0f, bottom - 4f, strokePaint)

        // Panoramic tall windows
        drawWindowStripWithPassengers(canvas, -halfL + 12f, halfL - 10f, top + 9f, top + 46f, count = 6, passengersOnBoard = passengersOnBoard)

        // Sleek front door
        drawPassengerDoor(canvas, halfL - 42f, top + 14f, bottom - 3f, 22f, doorAnim, base)
    }

    private fun drawCoachBusBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
        doorAnim: Float,
    ) {
        // Double AC pods
        paint.color = 0xFFEFF3F4.toInt()
        tempRect.set(-70f, top - 11f, 38f, top + 2f)
        canvas.drawRoundRect(tempRect, 6f, 6f, paint)

        tempRect.set(-halfL, top, halfL, bottom)
        drawBodyGradient(canvas, tempRect, 15f, lighter, base, darker, deep)

        // Upper chrome accent strip
        paint.color = 0xFFD9E1E5.toInt()
        canvas.drawRect(-halfL + 6f, top + 49f, halfL - 6f, top + 53f, paint)
        paint.color = accent
        canvas.drawRect(-halfL + 6f, bottom - 34f, halfL - 6f, bottom - 26f, paint)

        // 7 deluxe tinted windows
        drawWindowStripWithPassengers(canvas, -halfL + 12f, halfL - 12f, top + 9f, top + 48f, count = 7, passengersOnBoard = passengersOnBoard)

        drawPassengerDoor(canvas, halfL - 46f, top + 16f, bottom - 3f, 22f, doorAnim, base)
    }

    private fun drawMiniBusBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
        doorAnim: Float,
    ) {
        drawRoofLuggageRack(canvas, -halfL + 18f, 18f, top)
        tempPath.reset()
        tempPath.moveTo(-halfL, bottom)
        tempPath.lineTo(-halfL, top + 8f)
        tempPath.quadTo(-halfL, top, -halfL + 10f, top)
        tempPath.lineTo(halfL - 22f, top)
        tempPath.quadTo(halfL - 6f, top + 4f, halfL, top + 34f)
        tempPath.lineTo(halfL, bottom)
        tempPath.close()
        paint.shader = LinearGradient(-halfL, top, -halfL, bottom, intArrayOf(lighter, base, darker, deep), floatArrayOf(0f, 0.25f, 0.78f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(tempPath, paint)
        paint.shader = null

        paint.color = accent
        canvas.drawRect(-halfL + 2f, bottom - 24f, halfL - 2f, bottom - 18f, paint)

        drawWindowStripWithPassengers(canvas, -halfL + 12f, halfL - 18f, top + 10f, top + 36f, count = 5, passengersOnBoard = passengersOnBoard)
        drawPassengerDoor(canvas, halfL - 52f, top + 13f, bottom - 3f, 19f, doorAnim, base)
    }

    private fun drawScorpioBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
    ) {
        // Rear mounted spare tire
        paint.color = 0xFF1A1D20.toInt()
        tempRect.set(-halfL - 9f, top + 20f, -halfL + 2f, bottom - 10f)
        canvas.drawRoundRect(tempRect, 4f, 4f, paint)

        // Roof rails
        strokePaint.color = 0xFF282E33.toInt()
        strokePaint.strokeWidth = 3f
        canvas.drawLine(-halfL + 18f, top - 5f, 16f, top - 5f, strokePaint)

        // Aggressive SUV body + hood
        tempPath.reset()
        tempPath.moveTo(-halfL, bottom)
        tempPath.lineTo(-halfL, top + 5f)
        tempPath.lineTo(14f, top)
        tempPath.lineTo(36f, top + 26f)
        tempPath.lineTo(halfL - 6f, top + 30f)
        tempPath.quadTo(halfL, top + 32f, halfL, bottom - 4f)
        tempPath.lineTo(halfL, bottom)
        tempPath.close()
        paint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(lighter, base, darker, deep), floatArrayOf(0f, 0.28f, 0.78f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(tempPath, paint)
        paint.shader = null

        // Lower body cladding & side step
        paint.color = 0xFF22272B.toInt()
        canvas.drawRect(-halfL + 4f, bottom - 10f, halfL - 4f, bottom, paint)
        paint.color = accent
        canvas.drawRect(-halfL + 6f, bottom - 15f, halfL - 8f, bottom - 11f, paint)

        // Front bull bar
        strokePaint.color = 0xFFCFD8DC.toInt()
        strokePaint.strokeWidth = 3.2f
        canvas.drawLine(halfL + 1f, bottom - 4f, halfL + 7f, bottom - 22f, strokePaint)

        drawWindowStripWithPassengers(canvas, -halfL + 10f, 26f, top + 7f, top + 28f, count = 3, passengersOnBoard = passengersOnBoard)
    }

    private fun drawBoleroBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
    ) {
        // Rear spare tire
        paint.color = 0xFF1A1D20.toInt()
        tempRect.set(-halfL - 8f, top + 22f, -halfL + 2f, bottom - 12f)
        canvas.drawRoundRect(tempRect, 4f, 4f, paint)

        // Iconic boxy Bolero utility profile
        tempPath.reset()
        tempPath.moveTo(-halfL, bottom)
        tempPath.lineTo(-halfL, top + 2f)
        tempPath.lineTo(18f, top + 2f)
        tempPath.lineTo(30f, top + 26f)
        tempPath.lineTo(halfL, top + 28f)
        tempPath.lineTo(halfL, bottom)
        tempPath.close()
        paint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(lighter, base, darker, deep), floatArrayOf(0f, 0.25f, 0.78f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(tempPath, paint)
        paint.shader = null

        paint.color = accent
        canvas.drawRect(-halfL + 2f, bottom - 20f, halfL - 2f, bottom - 15f, paint)

        drawWindowStripWithPassengers(canvas, -halfL + 9f, 25f, top + 8f, top + 27f, count = 3, passengersOnBoard = passengersOnBoard)
    }

    private fun drawJeepBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
    ) {
        drawRoofLuggageRack(canvas, -halfL + 12f, 16f, top)
        tempPath.reset()
        tempPath.moveTo(-halfL, bottom)
        tempPath.lineTo(-halfL, top + 3f)
        tempPath.lineTo(22f, top)
        tempPath.lineTo(35f, top + 27f)
        tempPath.lineTo(halfL, top + 30f)
        tempPath.lineTo(halfL, bottom)
        tempPath.close()
        paint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(lighter, base, darker, deep), floatArrayOf(0f, 0.28f, 0.80f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(tempPath, paint)
        paint.shader = null

        paint.color = accent
        canvas.drawRect(-halfL + 2f, bottom - 18f, halfL - 2f, bottom - 13f, paint)

        drawWindowStripWithPassengers(canvas, -halfL + 9f, 28f, top + 7f, top + 28f, count = 3, passengersOnBoard = passengersOnBoard)
    }

    private fun drawPickupBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
    ) {
        // Wooden slatted cargo bed in rear
        paint.color = 0xFF6B4226.toInt()
        tempRect.set(-halfL + 4f, top + 12f, 2f, bottom - 20f)
        canvas.drawRoundRect(tempRect, 3f, 3f, paint)
        strokePaint.color = 0xFF3E2414.toInt()
        strokePaint.strokeWidth = 2f
        canvas.drawLine(-halfL + 4f, top + 20f, 2f, top + 20f, strokePaint)
        canvas.drawLine(-halfL + 4f, top + 28f, 2f, top + 28f, strokePaint)
        // Cargo sacks in bed
        paint.color = 0xFFC8A978.toInt()
        tempRect.set(-halfL + 10f, top + 2f, -44f, top + 18f)
        canvas.drawRoundRect(tempRect, 5f, 5f, paint)
        paint.color = 0xFF2B6CB0.toInt()
        tempRect.set(-40f, top + 4f, -4f, top + 18f)
        canvas.drawRoundRect(tempRect, 4f, 4f, paint)

        // Cab & bed lower steel shell
        tempPath.reset()
        tempPath.moveTo(-halfL, bottom)
        tempPath.lineTo(-halfL, top + 28f)
        tempPath.lineTo(2f, top + 28f)
        tempPath.lineTo(4f, top)
        tempPath.lineTo(36f, top)
        tempPath.lineTo(50f, top + 26f)
        tempPath.lineTo(halfL, top + 28f)
        tempPath.lineTo(halfL, bottom)
        tempPath.close()
        paint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(lighter, base, darker, deep), floatArrayOf(0f, 0.25f, 0.78f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(tempPath, paint)
        paint.shader = null

        paint.color = accent
        canvas.drawRect(-halfL + 2f, bottom - 16f, halfL - 2f, bottom - 11f, paint)

        // Cab window with driver
        drawWindowStripWithPassengers(canvas, 10f, 44f, top + 6f, top + 26f, count = 1, passengersOnBoard = passengersOnBoard, hasDriver = true)
    }

    private fun drawRuralTempoBody(
        canvas: android.graphics.Canvas,
        halfL: Float,
        top: Float,
        bottom: Float,
        lighter: Int,
        base: Int,
        darker: Int,
        deep: Int,
        accent: Int,
        passengersOnBoard: Int,
    ) {
        // Colorful striped canvas awning roof
        paint.color = accent
        tempRect.set(-halfL + 2f, top, halfL - 18f, top + 10f)
        canvas.drawRoundRect(tempRect, 5f, 5f, paint)

        tempPath.reset()
        tempPath.moveTo(-halfL, bottom)
        tempPath.lineTo(-halfL, top + 8f)
        tempPath.lineTo(halfL - 16f, top + 8f)
        tempPath.lineTo(halfL, top + 34f)
        tempPath.lineTo(halfL, bottom)
        tempPath.close()
        paint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(lighter, base, darker, deep), floatArrayOf(0f, 0.25f, 0.80f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(tempPath, paint)
        paint.shader = null

        // Open rear passenger window area with visible riders
        drawWindowStripWithPassengers(canvas, -halfL + 8f, halfL - 16f, top + 12f, top + 36f, count = 4, passengersOnBoard = passengersOnBoard)

        // Traditional rear decorative stripe
        paint.color = 0xFFDC2638.toInt()
        canvas.drawRect(-halfL + 2f, bottom - 20f, halfL - 2f, bottom - 14f, paint)
    }

    private fun shiftBrightness(color: Int, factor: Float): Int {
        val a = (color ushr 24) and 0xFF
        val r = (((color ushr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((color ushr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
