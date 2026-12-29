package com.happypuppy.bastionsalvo.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.SimSpeed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-allocation `ShapeRenderer` vector icons for Bastion Salvo's 3-tier HUD, tray,
 * rival commander crests, and modals.
 *
 * Uses precomputed unit trig tables so zero heap allocations occur inside `render()`.
 * Never substitutes raw ASCII glyphs (`"II"`, `"?"`, `"<-"`, `"X"`) for icons.
 */
object BastionIcons {
    private const val DEG_TO_RAD = (PI / 180.0).toFloat()

    private val GEAR_COS = FloatArray(8) { i -> cos(i * 45.0 * PI / 180.0).toFloat() }
    private val GEAR_SIN = FloatArray(8) { i -> sin(i * 45.0 * PI / 180.0).toFloat() }

    private val STAR_COS = FloatArray(10) { i -> cos((90.0 + i * 36.0) * PI / 180.0).toFloat() }
    private val STAR_SIN = FloatArray(10) { i -> sin((90.0 + i * 36.0) * PI / 180.0).toFloat() }

    private val ARCH_COS = FloatArray(11) { i -> cos((i * 18.0) * PI / 180.0).toFloat() }
    private val ARCH_SIN = FloatArray(11) { i -> sin((i * 18.0) * PI / 180.0).toFloat() }

    private const val DIAG = 0.70710677f

    fun drawPauseBars(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val barW = 4.8f * scale
        val barH = 16.5f * scale
        val gap = 5.4f * scale
        val r = 1.6f * scale
        val by = cy - barH * 0.5f
        BastionUiPrimitives.drawRoundedRectFilled(shapes, cx - gap * 0.5f - barW, by, barW, barH, r, color)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, cx + gap * 0.5f, by, barW, barH, r, color)
    }

    fun drawPlayTriangle(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val hh = 8.4f * scale
        val lx = cx - 5.8f * scale
        val rx = cx + 7.6f * scale
        shapes.triangle(lx, cy - hh, lx, cy + hh, rx, cy)
    }

    fun drawFastForward(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val hh = 7.4f * scale
        val tw = 7.8f * scale
        val x1 = cx - tw * 0.96f
        shapes.triangle(x1, cy - hh, x1, cy + hh, x1 + tw, cy)
        val x2 = cx + 0.3f * scale
        shapes.triangle(x2, cy - hh, x2, cy + hh, x2 + tw, cy)
    }

    /**
     * Tier-1 vector Tactical Pause/Speed glyph: `||` for paused, single `>` for 1x, double `>>` for 2x.
     */
    fun drawSpeedState(shapes: ShapeRenderer, cx: Float, cy: Float, speed: SimSpeed, color: Color, scale: Float = 1f) {
        when (speed) {
            SimSpeed.PAUSED -> drawPauseBars(shapes, cx, cy, color, scale)
            SimSpeed.NORMAL_1X -> drawPlayTriangle(shapes, cx, cy, color, scale)
            SimSpeed.FAST_2X -> drawFastForward(shapes, cx, cy, color, scale)
        }
    }

    fun drawSpeaker(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, muted: Boolean, scale: Float = 1f) {
        shapes.color = color
        shapes.rect(cx - 8.2f * scale, cy - 3.4f * scale, 4.0f * scale, 6.8f * scale)
        drawQuad(
            shapes,
            cx - 4.4f * scale, cy - 3.4f * scale,
            cx + 0.9f * scale, cy - 7.8f * scale,
            cx + 0.9f * scale, cy + 7.8f * scale,
            cx - 4.4f * scale, cy + 3.4f * scale,
        )
        if (!muted) {
            drawArcStroke(shapes, cx + 1.5f * scale, cy, 3.0f * scale, 4.8f * scale, 48f, -48f, 8)
            drawArcStroke(shapes, cx + 1.5f * scale, cy, 6.4f * scale, 8.2f * scale, 52f, -52f, 10)
        } else {
            drawThickLine(shapes, cx + 3.4f * scale, cy - 4.0f * scale, cx + 9.4f * scale, cy + 4.0f * scale, 2.3f * scale)
            drawThickLine(shapes, cx + 3.4f * scale, cy + 4.0f * scale, cx + 9.4f * scale, cy - 4.0f * scale, 2.3f * scale)
        }
    }

    fun drawSettingsGear(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        val innerR = 6.8f * scale
        val outerR = 11.4f * scale
        val hw = 2.2f * scale
        for (i in 0 until 8) {
            val ux = GEAR_COS[i]
            val uy = GEAR_SIN[i]
            val px = -uy * hw
            val py = ux * hw
            val x1 = cx + ux * innerR
            val y1 = cy + uy * innerR
            val x2 = cx + ux * outerR
            val y2 = cy + uy * outerR
            drawQuad(
                shapes,
                x1 - px, y1 - py,
                x1 + px, y1 + py,
                x2 + px * 0.80f, y2 + py * 0.80f,
                x2 - px * 0.80f, y2 - py * 0.80f,
            )
        }
        shapes.circle(cx, cy, 8.4f * scale, 20)
        shapes.color = cutout
        shapes.circle(cx, cy, 4.0f * scale, 16)
    }

    fun drawInfoBadge(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx, cy, 11.2f * scale, 22)
        shapes.color = cutout
        shapes.circle(cx, cy, 8.8f * scale, 20)
        shapes.color = color
        shapes.circle(cx, cy + 4.6f * scale, 1.75f * scale, 10)
        BastionUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 1.55f * scale,
            cy - 6.0f * scale,
            3.1f * scale,
            8.0f * scale,
            1.2f * scale,
            color,
        )
    }

    /**
     * Crisp vector `?` badge drawn strictly with `ShapeRenderer` geometry (zero ASCII `"?"`).
     */
    fun drawHelpBadge(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx, cy, 11.2f * scale, 22)
        shapes.color = cutout
        shapes.circle(cx, cy, 8.8f * scale, 20)
        shapes.color = color
        // Top question hook arch
        drawArcStroke(shapes, cx, cy + 2.3f * scale, 2.5f * scale, 4.7f * scale, 170f, -35f, 10)
        // Curved neck dropping to center stem
        drawThickLine(shapes, cx + 2.8f * scale, cy + 0.3f * scale, cx, cy - 2.0f * scale, 2.2f * scale)
        // Dot beneath stem
        shapes.circle(cx, cy - 5.4f * scale, 1.65f * scale, 10)
    }

    /**
     * Crisp vector `X` close glyph (zero ASCII `"X"`).
     */
    fun drawCloseX(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val d = 7.4f * scale
        val t = 3.0f * scale
        drawThickLine(shapes, cx - d, cy - d, cx + d, cy + d, t)
        drawThickLine(shapes, cx - d, cy + d, cx + d, cy - d, t)
        shapes.circle(cx - d, cy - d, t * 0.5f, 8)
        shapes.circle(cx + d, cy + d, t * 0.5f, 8)
        shapes.circle(cx - d, cy + d, t * 0.5f, 8)
        shapes.circle(cx + d, cy - d, t * 0.5f, 8)
    }

    fun drawBackArrow(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val t = 3.0f * scale
        val lx = cx - 8.2f * scale
        val rx = cx + 8.4f * scale
        drawThickLine(shapes, lx + 1.8f * scale, cy, rx, cy, t)
        drawThickLine(shapes, lx, cy, cx - 1.0f * scale, cy + 6.8f * scale, t)
        drawThickLine(shapes, lx, cy, cx - 1.0f * scale, cy - 6.8f * scale, t)
        shapes.circle(lx, cy, t * 0.5f, 8)
        shapes.circle(rx, cy, t * 0.5f, 8)
        shapes.circle(cx - 1.0f * scale, cy + 6.8f * scale, t * 0.5f, 8)
        shapes.circle(cx - 1.0f * scale, cy - 6.8f * scale, t * 0.5f, 8)
    }

    /**
     * Crisp circular retry arrow icon for Victory/Defeat icon button.
     */
    fun drawRetryArrow(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        drawArcStroke(shapes, cx, cy, 5.4f * scale, 8.6f * scale, 225f, -55f, 12)
        // Arrowhead pointing clockwise along the upper-right arc exit
        val ax = cx + 5.8f * scale
        val ay = cy + 6.8f * scale
        shapes.triangle(
            ax - 5.2f * scale, ay + 2.4f * scale,
            ax + 3.2f * scale, ay + 1.8f * scale,
            ax + 0.6f * scale, ay - 5.4f * scale,
        )
    }

    /**
     * Crisp 2x2 stage map grid icon for Victory/Defeat `STAGE MAP` icon button.
     */
    fun drawStageMapGrid(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val tile = 6.8f * scale
        val gap = 3.4f * scale
        val r = 1.6f * scale
        val x0 = cx - tile - gap * 0.5f
        val x1 = cx + gap * 0.5f
        val y0 = cy - tile - gap * 0.5f
        val y1 = cy + gap * 0.5f
        BastionUiPrimitives.drawRoundedRectFilled(shapes, x0, y1, tile, tile, r, color)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, x1, y1, tile, tile, r, color)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, x0, y0, tile, tile, r, color)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, x1, y0, tile, tile, r, color)
    }

    /**
     * Crisp forward chevron arrow for primary `NEXT LEVEL` CTA.
     */
    fun drawNextChevron(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val hh = 7.2f * scale
        val lx = cx - 4.4f * scale
        val rx = cx + 5.6f * scale
        shapes.triangle(lx, cy - hh, lx, cy + hh, rx, cy)
    }

    /**
     * Crisp 4-point diamond sparkle particle for animated star pops.
     */
    fun drawSparkle(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, radius: Float) {
        if (radius <= 0.4f) return
        shapes.color = color
        val inner = radius * 0.28f
        shapes.triangle(cx, cy + radius, cx - inner, cy, cx + inner, cy)
        shapes.triangle(cx, cy - radius, cx - inner, cy, cx + inner, cy)
        shapes.triangle(cx + radius, cy, cx, cy - inner, cx, cy + inner)
        shapes.triangle(cx - radius, cy, cx, cy - inner, cx, cy + inner)
    }

    fun drawCheckmark(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val t = 2.8f * scale
        val x0 = cx - 6.2f * scale
        val y0 = cy - 0.5f * scale
        val x1 = cx - 1.6f * scale
        val y1 = cy - 5.0f * scale
        val x2 = cx + 6.6f * scale
        val y2 = cy + 4.8f * scale
        drawThickLine(shapes, x0, y0, x1, y1, t)
        drawThickLine(shapes, x1, y1, x2, y2, t)
        shapes.circle(x0, y0, t * 0.5f, 8)
        shapes.circle(x1, y1, t * 0.5f, 8)
        shapes.circle(x2, y2, t * 0.5f, 8)
    }

    /**
     * Brass artillery shell cartridge icon for Munitions readout and costs.
     */
    fun drawMunitionsShell(shapes: ShapeRenderer, cx: Float, cy: Float, brassColor: Color, tipColor: Color, scale: Float = 1f) {
        val fx = DIAG * scale
        val fy = DIAG * scale
        val px = -fy
        val py = fx

        shapes.color = brassColor
        // Rear cartridge base
        drawQuad(
            shapes,
            cx + fx * -7.5f + px * -3.6f, cy + fy * -7.5f + py * -3.6f,
            cx + fx * -7.5f + px * +3.6f, cy + fy * -7.5f + py * +3.6f,
            cx + fx * +1.6f + px * +3.6f, cy + fy * +1.6f + py * +3.6f,
            cx + fx * +1.6f + px * -3.6f, cy + fy * +1.6f + py * -3.6f,
        )
        // Copper warhead nose
        shapes.color = tipColor
        drawQuad(
            shapes,
            cx + fx * +1.6f + px * -3.6f, cy + fy * +1.6f + py * -3.6f,
            cx + fx * +1.6f + px * +3.6f, cy + fy * +1.6f + py * +3.6f,
            cx + fx * +5.2f + px * +2.4f, cy + fy * +5.2f + py * +2.4f,
            cx + fx * +5.2f + px * -2.4f, cy + fy * +5.2f + py * -2.4f,
        )
        shapes.triangle(
            cx + fx * +5.0f + px * -2.5f, cy + fy * +5.0f + py * -2.5f,
            cx + fx * +5.0f + px * +2.5f, cy + fy * +5.0f + py * +2.5f,
            cx + fx * +8.8f, cy + fy * +8.8f,
        )
    }

    /**
     * Golden lightning bolt icon for Power readout.
     */
    fun drawPowerBolt(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.triangle(
            cx + 2.2f * scale, cy + 10.5f * scale,
            cx - 6.2f * scale, cy - 0.8f * scale,
            cx + 1.4f * scale, cy - 0.8f * scale,
        )
        shapes.triangle(
            cx - 1.4f * scale, cy + 0.8f * scale,
            cx + 6.2f * scale, cy + 0.8f * scale,
            cx - 2.4f * scale, cy - 10.5f * scale,
        )
    }

    /**
     * Triple-shell synchronized volley icon for Salvo Sync ability button.
     */
    fun drawSalvoBurst(shapes: ShapeRenderer, cx: Float, cy: Float, shellColor: Color, trailColor: Color, scale: Float = 1f) {
        // Diagonal streaking flames behind three shells
        shapes.color = trailColor
        val offsetsX = -7.0f
        for (i in -1..1) {
            val ox = cx + i * 7.2f * scale
            val oy = cy - kotlin.math.abs(i) * 2.2f * scale
            drawThickLine(shapes, ox - 6.5f * scale, oy - 7.5f * scale, ox + 1.2f * scale, oy + 0.4f * scale, 2.2f * scale)
        }
        for (i in -1..1) {
            val ox = cx + i * 7.2f * scale
            val oy = cy - kotlin.math.abs(i) * 2.2f * scale + offsetsX * 0f
            drawMunitionsShell(shapes, ox, oy + 1.0f * scale, shellColor, trailColor, scale * 0.72f)
        }
    }

    /**
     * Crossed adhesive bandage + green medical cross for Emergency Patch ability button.
     */
    fun drawBandagePatch(shapes: ShapeRenderer, cx: Float, cy: Float, bandColor: Color, crossColor: Color, outline: Color, scale: Float = 1f) {
        val len = 12.2f * scale
        val halfW = 4.6f * scale
        // Two crossed strips with outline backing
        drawRotatedRect(shapes, cx, cy, len + 2.2f * scale, halfW + 1.4f * scale, 45f, outline)
        drawRotatedRect(shapes, cx, cy, len + 2.2f * scale, halfW + 1.4f * scale, -45f, outline)
        drawRotatedRect(shapes, cx, cy, len, halfW, 45f, bandColor)
        drawRotatedRect(shapes, cx, cy, len, halfW, -45f, bandColor)

        // Center emerald healing cross
        shapes.color = crossColor
        shapes.rect(cx - 4.4f * scale, cy - 1.6f * scale, 8.8f * scale, 3.2f * scale)
        shapes.rect(cx - 1.6f * scale, cy - 4.4f * scale, 3.2f * scale, 8.8f * scale)
    }

    /**
     * Tier-2 upgrade brass crown icon.
     */
    fun drawCrown(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val baseY = cy - 4.8f * scale
        shapes.rect(cx - 8.5f * scale, baseY, 17.0f * scale, 3.2f * scale)
        shapes.triangle(cx - 8.5f * scale, baseY + 2.8f * scale, cx - 2.2f * scale, baseY + 2.8f * scale, cx - 8.0f * scale, cy + 5.6f * scale)
        shapes.triangle(cx - 4.4f * scale, baseY + 2.8f * scale, cx + 4.4f * scale, baseY + 2.8f * scale, cx, cy + 7.2f * scale)
        shapes.triangle(cx + 2.2f * scale, baseY + 2.8f * scale, cx + 8.5f * scale, baseY + 2.8f * scale, cx + 8.0f * scale, cy + 5.6f * scale)
    }

    /**
     * Crisp directional wind chevrons (`>` / `>>` / `>>>` or `<` / `<<` / `<<<`) communicating
     * Chapter 2 `windForce` direction and strength without extra text.
     */
    fun drawWindChevrons(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        windForce: Float,
        color: Color,
        scale: Float = 1f,
    ) {
        val mag = kotlin.math.abs(windForce)
        val count = when {
            mag >= 0.68f -> 3
            mag >= 0.38f -> 2
            else -> 1
        }
        val dir = if (windForce >= 0f) 1f else -1f
        val spacing = 6.8f * scale
        val halfH = 5.4f * scale
        val armX = 4.2f * scale
        val thick = 2.4f * scale
        shapes.color = color
        for (i in 0 until count) {
            val ox = cx + (i - (count - 1) * 0.5f) * spacing
            val tipX = ox + dir * armX * 0.55f
            val baseX = ox - dir * armX * 0.55f
            drawThickLine(shapes, baseX, cy + halfH, tipX, cy, thick)
            drawThickLine(shapes, baseX, cy - halfH, tipX, cy, thick)
            shapes.circle(tipX, cy, thick * 0.45f, 8)
        }
    }

    /**
     * Stylized meadow sprout icon for Chapter 1 Sunlit Meadow tab.
     */
    fun drawMeadowLeaf(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        drawThickLine(shapes, cx, cy - 7.0f * scale, cx, cy + 2.0f * scale, 2.2f * scale)
        shapes.triangle(
            cx - 0.5f * scale, cy + 0.5f * scale,
            cx - 8.2f * scale, cy + 5.8f * scale,
            cx - 2.0f * scale, cy - 3.5f * scale,
        )
        shapes.triangle(
            cx + 0.5f * scale, cy + 0.5f * scale,
            cx + 8.2f * scale, cy + 5.8f * scale,
            cx + 2.0f * scale, cy - 3.5f * scale,
        )
    }

    /**
     * Stylized furnace flame icon for Chapter 3 Brass Foundry tab & Overdrive indicators.
     */
    fun drawFlameEmber(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        outerColor: Color,
        coreColor: Color,
        scale: Float = 1f,
    ) {
        shapes.color = outerColor
        shapes.circle(cx, cy - 2.5f * scale, 6.2f * scale, 14)
        shapes.triangle(
            cx - 6.0f * scale, cy - 1.5f * scale,
            cx + 6.0f * scale, cy - 1.5f * scale,
            cx + 0.6f * scale, cy + 9.2f * scale,
        )
        shapes.color = coreColor
        shapes.circle(cx, cy - 3.2f * scale, 3.3f * scale, 12)
        shapes.triangle(
            cx - 3.2f * scale, cy - 2.4f * scale,
            cx + 3.2f * scale, cy - 2.4f * scale,
            cx + 0.2f * scale, cy + 4.4f * scale,
        )
    }

    /**
     * Repair wrench icon for Repair priority button.
     */
    fun drawWrench(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        drawThickLine(shapes, cx - 7.0f * scale, cy - 7.0f * scale, cx + 3.2f * scale, cy + 3.2f * scale, 4.2f * scale)
        shapes.circle(cx - 7.0f * scale, cy - 7.0f * scale, 2.1f * scale, 8)
        shapes.circle(cx + 4.6f * scale, cy + 4.6f * scale, 5.2f * scale, 12)
        shapes.color = cutout
        drawRotatedRect(shapes, cx + 6.8f * scale, cy + 6.8f * scale, 4.0f * scale, 2.8f * scale, 45f, cutout)
    }

    /**
     * Counter-battery target lock crosshair icon.
     */
    fun drawCrosshair(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx, cy, 7.6f * scale, 18)
        shapes.color = cutout
        shapes.circle(cx, cy, 5.2f * scale, 16)
        shapes.color = color
        val t = 2.2f * scale
        shapes.rect(cx - t * 0.5f, cy + 3.8f * scale, t, 6.2f * scale)
        shapes.rect(cx - t * 0.5f, cy - 10.0f * scale, t, 6.2f * scale)
        shapes.rect(cx + 3.8f * scale, cy - t * 0.5f, 6.2f * scale, t)
        shapes.rect(cx - 10.0f * scale, cy - t * 0.5f, 6.2f * scale, t)
        shapes.circle(cx, cy, 2.0f * scale, 10)
    }

    /**
     * Scrap / salvage bin icon.
     */
    fun drawScrapIcon(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        BastionUiPrimitives.drawRoundedRectFilled(shapes, cx - 5.8f * scale, cy - 7.4f * scale, 11.6f * scale, 11.2f * scale, 1.8f * scale, color)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, cx - 7.6f * scale, cy + 4.4f * scale, 15.2f * scale, 2.4f * scale, 1.2f * scale, color)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, cx - 3.2f * scale, cy + 6.8f * scale, 6.4f * scale, 2.0f * scale, 1.0f * scale, color)
        shapes.color = cutout
        shapes.rect(cx - 2.6f * scale, cy - 5.0f * scale, 1.6f * scale, 6.8f * scale)
        shapes.rect(cx + 1.0f * scale, cy - 5.0f * scale, 1.6f * scale, 6.8f * scale)
    }

    fun drawStar(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color? = null, scale: Float = 1f) {
        val rOut = 10.8f * scale
        val rIn = 4.6f * scale
        shapes.color = color
        drawStarShape(shapes, cx, cy, rOut, rIn)
        if (cutout != null) {
            shapes.color = cutout
            drawStarShape(shapes, cx, cy, rOut * 0.62f, rIn * 0.56f)
        }
    }

    fun drawPadlock(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        val archCy = cy + 3.8f * scale
        val rIn = 3.4f * scale
        val rOut = 5.6f * scale
        val leg = 2.2f * scale
        shapes.color = color
        shapes.rect(cx - rOut, cy + 0.4f * scale, leg, 3.6f * scale)
        shapes.rect(cx + rIn, cy + 0.4f * scale, leg, 3.6f * scale)
        for (i in 0 until 10) {
            drawQuad(
                shapes,
                cx + ARCH_COS[i] * rIn, archCy + ARCH_SIN[i] * rIn,
                cx + ARCH_COS[i] * rOut, archCy + ARCH_SIN[i] * rOut,
                cx + ARCH_COS[i + 1] * rOut, archCy + ARCH_SIN[i + 1] * rOut,
                cx + ARCH_COS[i + 1] * rIn, archCy + ARCH_SIN[i + 1] * rIn,
            )
        }
        BastionUiPrimitives.drawRoundedRectFilled(shapes, cx - 7.4f * scale, cy - 8.8f * scale, 14.8f * scale, 10.4f * scale, 2.0f * scale, color)
        shapes.color = cutout
        shapes.circle(cx, cy - 2.6f * scale, 1.8f * scale, 10)
        shapes.rect(cx - 0.9f * scale, cy - 6.6f * scale, 1.8f * scale, 4.0f * scale)
    }

    /**
     * Unique heraldic vector crest for each of the 6 rival commanders.
     */
    fun drawCommanderCrest(
        shapes: ShapeRenderer,
        commander: CommanderId,
        cx: Float,
        cy: Float,
        shieldColor: Color,
        emblemColor: Color,
        scale: Float = 1f,
    ) {
        // Heraldic shield silhouette
        shapes.color = BastionUiPalette.INK
        drawShieldOutline(shapes, cx, cy, 17.5f * scale, 19.5f * scale)
        shapes.color = shieldColor
        drawShieldOutline(shapes, cx, cy, 15.0f * scale, 17.0f * scale)

        when (commander) {
            CommanderId.CADET -> {
                // Single bold brass chevron
                shapes.color = emblemColor
                drawThickLine(shapes, cx - 7f * scale, cy - 2f * scale, cx, cy + 5f * scale, 3.0f * scale)
                drawThickLine(shapes, cx, cy + 5f * scale, cx + 7f * scale, cy - 2f * scale, 3.0f * scale)
            }
            CommanderId.SHELL_RUSHER -> {
                // Crossed artillery shells
                drawMunitionsShell(shapes, cx, cy, emblemColor, BastionUiPalette.TEXT_PRIMARY, scale * 0.78f)
                shapes.color = emblemColor
                drawThickLine(shapes, cx - 7f * scale, cy + 6f * scale, cx + 7f * scale, cy - 6f * scale, 2.6f * scale)
            }
            CommanderId.IRON_TURTLE -> {
                // Fortified castle tower battlement
                shapes.color = emblemColor
                shapes.rect(cx - 6.5f * scale, cy - 6.5f * scale, 13.0f * scale, 10.0f * scale)
                shapes.rect(cx - 7.5f * scale, cy + 3.5f * scale, 3.6f * scale, 3.6f * scale)
                shapes.rect(cx - 1.8f * scale, cy + 3.5f * scale, 3.6f * scale, 3.6f * scale)
                shapes.rect(cx + 3.9f * scale, cy + 3.5f * scale, 3.6f * scale, 3.6f * scale)
            }
            CommanderId.FLAK_ACE -> {
                // Starburst flak reticle
                drawCrosshair(shapes, cx, cy, emblemColor, shieldColor, scale * 0.78f)
            }
            CommanderId.ECO_BARON -> {
                // Brass foundry gear-coin
                drawSettingsGear(shapes, cx, cy, emblemColor, shieldColor, scale * 0.72f)
                drawPowerBolt(shapes, cx, cy, BastionUiPalette.TEXT_PRIMARY, scale * 0.35f)
            }
            CommanderId.GRAND_MARSHAL -> {
                // Crowned 5-point command star
                drawCrown(shapes, cx, cy + 5.2f * scale, emblemColor, scale * 0.68f)
                drawStar(shapes, cx, cy - 4.0f * scale, emblemColor, null, scale * 0.56f)
            }
        }
    }

    private fun drawShieldOutline(shapes: ShapeRenderer, cx: Float, cy: Float, hw: Float, hh: Float) {
        shapes.rect(cx - hw, cy - hh * 0.08f, hw * 2f, hh * 0.92f)
        shapes.triangle(cx - hw, cy - hh * 0.08f, cx + hw, cy - hh * 0.08f, cx, cy - hh * 0.96f)
    }

    private fun drawStarShape(shapes: ShapeRenderer, cx: Float, cy: Float, rOut: Float, rIn: Float) {
        for (i in 0 until 10) {
            val next = (i + 1) % 10
            val r1 = if (i % 2 == 0) rOut else rIn
            val r2 = if (next % 2 == 0) rOut else rIn
            shapes.triangle(
                cx, cy,
                cx + STAR_COS[i] * r1, cy + STAR_SIN[i] * r1,
                cx + STAR_COS[next] * r2, cy + STAR_SIN[next] * r2,
            )
        }
    }

    private fun drawRotatedRect(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        halfLen: Float,
        halfThick: Float,
        angleDeg: Float,
        color: Color,
    ) {
        val rad = angleDeg * DEG_TO_RAD
        val ux = cos(rad)
        val uy = sin(rad)
        val px = -uy * halfThick
        val py = ux * halfThick
        val ax = ux * halfLen
        val ay = uy * halfLen
        shapes.color = color
        drawQuad(
            shapes,
            cx - ax - px, cy - ay - py,
            cx + ax - px, cy + ay - py,
            cx + ax + px, cy + ay + py,
            cx - ax + px, cy - ay + py,
        )
    }

    private fun drawArcStroke(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        startDeg: Float,
        endDeg: Float,
        segments: Int,
    ) {
        val step = (endDeg - startDeg) / segments.toFloat()
        for (i in 0 until segments) {
            val a0 = (startDeg + i * step) * DEG_TO_RAD
            val a1 = (startDeg + (i + 1) * step) * DEG_TO_RAD
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)
            drawQuad(
                shapes,
                cx + c0 * innerR, cy + s0 * innerR,
                cx + c0 * outerR, cy + s0 * outerR,
                cx + c1 * outerR, cy + s1 * outerR,
                cx + c1 * innerR, cy + s1 * innerR,
            )
        }
    }

    private fun drawThickLine(
        shapes: ShapeRenderer,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        thickness: Float,
    ) {
        shapes.rectLine(x0, y0, x1, y1, thickness)
    }

    private fun drawQuad(
        shapes: ShapeRenderer,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        x4: Float, y4: Float,
    ) {
        shapes.triangle(x1, y1, x2, y2, x3, y3)
        shapes.triangle(x1, y1, x3, y3, x4, y4)
    }
}
