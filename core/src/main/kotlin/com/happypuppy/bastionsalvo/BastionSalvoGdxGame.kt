package com.happypuppy.bastionsalvo

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.bastionsalvo.audio.BastionAudioController
import com.happypuppy.bastionsalvo.render.BastionRenderHints
import com.happypuppy.bastionsalvo.render.BastionSprites
import com.happypuppy.bastionsalvo.render.BastionWorldRenderer
import com.happypuppy.bastionsalvo.sim.BastionEngine
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.GamePhase
import com.happypuppy.bastionsalvo.sim.SimAudioEvent
import com.happypuppy.bastionsalvo.sim.SimSpeed
import com.happypuppy.bastionsalvo.sim.Tuning
import com.happypuppy.bastionsalvo.sim.VfxEvent

/**
 * libGDX 1.14.2 entry point for Bastion Salvo.
 *
 * Wires the pure-Kotlin simulation (`BastionEngine`), 16-bit Toy-Box sprite holder
 * (`BastionSprites`), zero-allocation diorama renderer (`BastionWorldRenderer`), and
 * cooldown-throttled cartoon-brass audio controller (`BastionAudioController`).
 *
 * Until the HUD/controls ticket lands, boots into a live AI-vs-AI skirmish showcase so the
 * sunlit valley, modular fort bays, scaffolding, shields, shells, and puffball flak FX are
 * immediately visible and audible on launch.
 */
class BastionSalvoGdxGame(
    private val bridge: PlatformBridge = PlatformBridge(),
) : ApplicationAdapter() {

    private lateinit var viewport: ExtendViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var sprites: BastionSprites
    private lateinit var worldRenderer: BastionWorldRenderer
    private lateinit var audioController: BastionAudioController

    private val engine = BastionEngine(seed = 2026L)
    private val renderHints = BastionRenderHints()
    private val audioEventsBuffer = ArrayList<SimAudioEvent>(32)
    private val vfxEventsBuffer = ArrayList<VfxEvent>(32)

    private var notifiedFirstFrame = false
    private var paused = false

    override fun create() {
        viewport = ExtendViewport(Tuning.VIRTUAL_WIDTH, Tuning.VIRTUAL_HEIGHT)
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        sprites = BastionSprites()
        worldRenderer = BastionWorldRenderer(sprites)
        audioController = BastionAudioController(bridge.hapticDriver)

        renderHints.reducedMotion = bridge.systemReducedMotionProvider()
        renderHints.showTargetArcs = true

        engine.startMatch(
            rivalCommander = CommanderId.SHELL_RUSHER,
            seed = 2026L,
            playerAiCommander = CommanderId.FLAK_ACE,
            initialSpeed = SimSpeed.NORMAL_1X,
        )

        Gdx.input.setCatchKey(Input.Keys.BACK, true)
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
    }

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime.coerceIn(0f, Tuning.MAX_DT)

        if (!paused) {
            renderHints.animTime += rawDt
            engine.update(rawDt)

            // Restart live showcase seamlessly if a match concludes before the UI modal ticket lands.
            if (engine.state.phase == GamePhase.VICTORY || engine.state.phase == GamePhase.DEFEAT) {
                worldRenderer.resetEffects()
                engine.startMatch(
                    rivalCommander = CommanderId.SHELL_RUSHER,
                    seed = 2026L + engine.state.tickCount,
                    playerAiCommander = CommanderId.FLAK_ACE,
                    initialSpeed = SimSpeed.NORMAL_1X,
                )
            }

            engine.drainAudioEvents(audioEventsBuffer)
            if (audioEventsBuffer.size > 0) {
                audioController.onEvents(audioEventsBuffer)
                audioEventsBuffer.clear()
            }

            engine.drainVfxEvents(vfxEventsBuffer)
            if (vfxEventsBuffer.size > 0) {
                worldRenderer.ingestVfxEvents(vfxEventsBuffer)
                vfxEventsBuffer.clear()
            }

            worldRenderer.update(rawDt, renderHints.reducedMotion)
            audioController.updateMusic(engine.state.phase, rawDt)
        }

        Gdx.gl.glClearColor(CLEAR_R, CLEAR_G, CLEAR_B, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        viewport.apply()
        worldRenderer.render(viewport, batch, shapes, engine.state, renderHints)

        if (!notifiedFirstFrame) {
            notifiedFirstFrame = true
            bridge.onFirstFrameRendered()
        }
    }

    override fun pause() {
        paused = true
        if (::audioController.isInitialized) {
            audioController.onPause()
        }
    }

    override fun resume() {
        paused = false
        renderHints.reducedMotion = bridge.systemReducedMotionProvider()
        if (::audioController.isInitialized) {
            audioController.onResume()
        }
    }

    override fun dispose() {
        if (::audioController.isInitialized) audioController.dispose()
        if (::sprites.isInitialized) sprites.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
    }

    companion object {
        private const val CLEAR_R = 0xDC / 255f
        private const val CLEAR_G = 0xEA / 255f
        private const val CLEAR_B = 0xF5 / 255f
    }
}
