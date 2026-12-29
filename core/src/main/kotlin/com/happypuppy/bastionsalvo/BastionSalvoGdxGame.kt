package com.happypuppy.bastionsalvo

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.bastionsalvo.sim.Tuning

/**
 * Minimal libGDX 1.14.2 starter entry point for Bastion Salvo.
 *
 * Renders the daytime Toy-Box Brass & Timber placeholder horizon with zero per-frame allocations
 * and clean lifecycle disposal. Follow-up tickets replace this scene with the full simulation,
 * sprite renderer, input controller, and 3-tier icon HUD.
 */
class BastionSalvoGdxGame(
    private val bridge: PlatformBridge = PlatformBridge(),
) : ApplicationAdapter() {

    private lateinit var viewport: ExtendViewport
    private lateinit var shapes: ShapeRenderer
    private var notifiedFirstFrame = false

    // Pre-allocated colors from sim/Tuning.kt (zero allocations in render()).
    private val skyTop = rgb(Tuning.SKY_TOP_HEX)
    private val skyBottom = rgb(Tuning.SKY_BOTTOM_HEX)
    private val meadowBack = Color(0.56f, 0.72f, 0.41f, 1f)
    private val meadowFront = Color(0.45f, 0.64f, 0.30f, 1f)
    private val playerFort = rgb(Tuning.PLAYER_FACTION_HEX)
    private val rivalFort = rgb(Tuning.RIVAL_FACTION_HEX)
    private val brass = rgb(Tuning.BRASS_ACCENT_HEX)
    private val timber = rgb(Tuning.TIMBER_BEAM_HEX)
    private val hudBg = rgb(Tuning.HUD_BG_HEX)
    private val ink = rgb(Tuning.INK_OUTLINE_HEX)

    override fun create() {
        viewport = ExtendViewport(Tuning.VIRTUAL_WIDTH, Tuning.VIRTUAL_HEIGHT)
        shapes = ShapeRenderer()
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
    }

    override fun render() {
        Gdx.gl.glClearColor(skyBottom.r, skyBottom.g, skyBottom.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        viewport.apply()
        shapes.projectionMatrix = viewport.camera.combined

        val worldW = viewport.worldWidth
        val worldH = viewport.worldHeight
        val originX = viewport.camera.position.x - worldW * 0.5f
        val originY = viewport.camera.position.y - worldH * 0.5f

        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // Daytime sky gradient
        shapes.rect(originX, originY, worldW, worldH, skyBottom, skyBottom, skyTop, skyTop)

        // Rolling valley hills
        shapes.color = meadowBack
        shapes.ellipse(originX - 80f, 40f, 640f, 220f)
        shapes.ellipse(originX + worldW - 560f, 40f, 660f, 230f)
        shapes.color = meadowFront
        shapes.rect(originX, originY, worldW, 130f)

        // Left Cobalt Blue fort silhouette (placeholder)
        drawFortPlaceholder(110f, 128f, playerFort, facingRight = true)
        // Right Coral Red fort silhouette (placeholder)
        drawFortPlaceholder(Tuning.VIRTUAL_WIDTH - 340f, 128f, rivalFort, facingRight = false)

        // Top and bottom slate-navy HUD chrome bars
        shapes.color = hudBg
        shapes.rect(originX, Tuning.VIRTUAL_HEIGHT - 56f, worldW, 56f + (originY + worldH - Tuning.VIRTUAL_HEIGHT))
        shapes.rect(originX, originY, worldW, 88f - originY)
        shapes.color = brass
        shapes.rect(originX, Tuning.VIRTUAL_HEIGHT - 58f, worldW, 2f)
        shapes.rect(originX, 88f, worldW, 2f)
        shapes.end()

        if (!notifiedFirstFrame) {
            notifiedFirstFrame = true
            bridge.onFirstFrameRendered()
        }
    }

    private fun drawFortPlaceholder(x: Float, y: Float, factionColor: Color, facingRight: Boolean) {
        val bayW = Tuning.SLOT_WIDTH
        val bayH = Tuning.SLOT_HEIGHT
        val gap = Tuning.SLOT_GAP

        shapes.color = timber
        shapes.rect(x - 8f, y - 6f, bayW * 3f + gap * 2f + 16f, 12f)

        // Bottom deck (3 bays)
        for (col in 0 until 3) {
            val bx = x + col * (bayW + gap)
            drawBay(bx, y + 6f, bayW, bayH, factionColor)
        }
        // Upper deck (2 terraced bays on rear/mid side)
        val upperStart = if (facingRight) 0 else 1
        for (col in upperStart until upperStart + 2) {
            val bx = x + col * (bayW + gap)
            drawBay(bx, y + 6f + bayH + gap, bayW, bayH, factionColor)
        }
    }

    private fun drawBay(x: Float, y: Float, w: Float, h: Float, fill: Color) {
        shapes.color = ink
        shapes.rect(x - 2f, y - 2f, w + 4f, h + 4f)
        shapes.color = fill
        shapes.rect(x, y, w, h)
        shapes.color = brass
        shapes.rect(x, y + h - 6f, w, 6f)
    }

    override fun dispose() {
        if (::shapes.isInitialized) {
            shapes.dispose()
        }
    }

    private fun rgb(hex: Int): Color = Color(
        ((hex shr 16) and 0xFF) / 255f,
        ((hex shr 8) and 0xFF) / 255f,
        (hex and 0xFF) / 255f,
        1f,
    )
}
