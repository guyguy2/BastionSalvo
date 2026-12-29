package com.happypuppy.bastionsalvo.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.bastionsalvo.sim.BastionMatchState
import com.happypuppy.bastionsalvo.sim.ChapterTheme
import com.happypuppy.bastionsalvo.sim.FortSlot
import com.happypuppy.bastionsalvo.sim.FortState
import com.happypuppy.bastionsalvo.sim.ModuleType
import com.happypuppy.bastionsalvo.sim.ProjectileKind
import com.happypuppy.bastionsalvo.sim.Side
import com.happypuppy.bastionsalvo.sim.SlotState
import com.happypuppy.bastionsalvo.sim.TargetIndices
import com.happypuppy.bastionsalvo.sim.Tuning
import com.happypuppy.bastionsalvo.sim.VfxEvent
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Reusable zero-allocation hints passed from input/UI controller into [BastionWorldRenderer].
 */
class BastionRenderHints {
    var selectedPlayerSlot: Int = -1
    var highlightedEnemyTarget: Int = NO_HIGHLIGHT
    var dragFromX: Float = 0f
    var dragFromY: Float = 0f
    var dragToX: Float = 0f
    var dragToY: Float = 0f
    var isDraggingTarget: Boolean = false
    var showTargetArcs: Boolean = true
    var reducedMotion: Boolean = false
    var animTime: Float = 0f

    companion object {
        const val NO_HIGHLIGHT = -99
    }
}

/**
 * Zero-allocation libGDX world renderer for Bastion Salvo's 16-bit Toy-Box Brass & Timber diorama.
 *
 * Strict painter's order minimizes GPU state switches:
 * 1. Backdrop pass (`SpriteBatch`): cover-aspect sunlit valley (no pillarboxes on ultra-wide screens).
 * 2. Fort grounding pass (`ShapeRenderer` with `GL_BLEND`): soft contact shadows, timber-brass
 *    terraced plinths, empty slot affordances, and overdrive horizon warmth.
 * 3. World sprite pass (`SpriteBatch`): flags, Core Reactors, bunker bay frames, crew, modules,
 *    Tier-2 crowns, scaffolding stages, rubble, rotating brass shells, flak puffballs, and rivet strips.
 * 4. Blended vector FX & telemetry pass (`ShapeRenderer` with `GL_BLEND` re-enabled after
 *    `SpriteBatch.end()`): dotted target arcs, shield domes & ripple rings, muzzle starbursts,
 *    selection highlights, Salvo Sync charge halos, HP bars, build/reload progress bars, and sparks.
 */
class BastionWorldRenderer(
    private val sprites: BastionSprites,
) {
    // Pre-allocated colors (zero allocations inside render()).
    private val tintWhite = Color(1f, 1f, 1f, 1f)
    private val tintBackdrop = Color(0.96f, 0.97f, 0.98f, 1f)
    private val tintBackdropOverdrive = Color(1.0f, 0.94f, 0.85f, 1f)
    private val tintBackdropRidge = Color(0.84f, 0.91f, 0.98f, 1f)
    private val tintBackdropRidgeOverdrive = Color(0.93f, 0.88f, 0.82f, 1f)
    private val tintBackdropFoundry = Color(1.0f, 0.82f, 0.62f, 1f)
    private val tintBackdropFoundryOverdrive = Color(1.0f, 0.74f, 0.50f, 1f)
    private val tintHitFlash = Color(1.0f, 0.96f, 0.82f, 1f)
    private val tintTemp = Color(1f, 1f, 1f, 1f)

    // Chapter 2 Windy Ridge & Chapter 3 Brass Foundry atmospheric colors (pre-allocated)
    private val colRidgeSkyWash = Color(0.68f, 0.82f, 0.94f, 0.30f)
    private val colRidgePeakFar = Color(0.51f, 0.66f, 0.78f, 0.44f)
    private val colRidgePeakNear = Color(0.39f, 0.54f, 0.68f, 0.50f)
    private val colRidgeCloud = Color(0.94f, 0.97f, 1.0f, 0.68f)
    private val colRidgeCloudShadow = Color(0.64f, 0.76f, 0.87f, 0.34f)
    private val colWindStreak = Color(0.95f, 0.99f, 1.0f, 0.52f)

    private val colFoundrySkyWash = Color(0.86f, 0.56f, 0.28f, 0.24f)
    private val colFoundryHorizonGlow = Color(1.0f, 0.58f, 0.18f, 0.26f)
    private val colFoundryStack = Color(0.32f, 0.22f, 0.18f, 0.58f)
    private val colFoundryStackTrim = Color(0.55f, 0.35f, 0.22f, 0.52f)
    private val colFoundryWindow = Color(1.0f, 0.72f, 0.22f, 0.76f)
    private val colFoundrySmoke = Color(0.45f, 0.36f, 0.30f, 0.26f)
    private val colFoundryEmber = Color(1.0f, 0.66f, 0.18f, 0.82f)
    private val colFoundryEmberCore = Color(1.0f, 0.92f, 0.58f, 0.88f)

    private val colInk = rgb(Tuning.INK_OUTLINE_HEX)
    private val colBrass = rgb(Tuning.BRASS_ACCENT_HEX)
    private val colTimber = rgb(Tuning.TIMBER_BEAM_HEX)
    private val colTimberDark = Color(0.41f, 0.27f, 0.12f, 1f)
    private val colShadow = Color(0.11f, 0.14f, 0.21f, 0.28f)
    private val colSlotEmptyFill = Color(0.08f, 0.12f, 0.20f, 0.28f)
    private val colSlotEmptyBorder = Color(0.85f, 0.61f, 0.15f, 0.68f)
    private val colSelectGlow = Color(0.98f, 0.82f, 0.22f, 0.92f)
    private val colSelectFill = Color(0.98f, 0.82f, 0.22f, 0.18f)
    private val colEnemyLock = Color(0.96f, 0.42f, 0.24f, 0.92f)
    private val colSalvoHalo = Color(1.0f, 0.84f, 0.25f, 0.85f)

    private val colArcPlayer = Color(1.0f, 0.72f, 0.12f, 0.96f)
    private val colArcPlayerDim = Color(1.0f, 0.68f, 0.10f, 0.86f)
    private val colArcRival = Color(1.0f, 0.48f, 0.16f, 0.72f)
    private val colArcOutline = Color(0.11f, 0.14f, 0.21f, 0.42f)
    private val colArcDrag = Color(0.37f, 0.91f, 1.0f, 0.95f)

    private val colShieldPlayerFill = Color(0.22f, 0.78f, 0.98f, 0.22f)
    private val colShieldPlayerRim = Color(0.58f, 0.94f, 1.0f, 0.88f)
    private val colShieldRivalFill = Color(0.96f, 0.46f, 0.28f, 0.20f)
    private val colShieldRivalRim = Color(1.0f, 0.72f, 0.52f, 0.84f)

    private val colHpBg = Color(0.08f, 0.11f, 0.20f, 0.88f)
    private val colHpGreen = Color(0.20f, 0.78f, 0.44f, 1f)
    private val colHpAmber = Color(0.96f, 0.68f, 0.14f, 1f)
    private val colHpRed = Color(0.88f, 0.28f, 0.28f, 1f)
    private val colReloadFill = Color(0.22f, 0.83f, 0.93f, 0.92f)
    private val colBuildFill = Color(0.98f, 0.75f, 0.14f, 0.95f)
    private val colRepairGreen = Color(0.24f, 0.90f, 0.52f, 0.95f)
    private val colMuzzleCore = Color(1.0f, 0.96f, 0.70f, 0.95f)
    private val colMuzzleOuter = Color(1.0f, 0.58f, 0.16f, 0.82f)
    private val colFlakFlashRing = Color(1.0f, 0.96f, 0.82f, 0.95f)
    private val colFlakFlashCore = Color(1.0f, 0.84f, 0.32f, 0.85f)
    private val colSmokeCloud = Color(0.95f, 0.96f, 0.98f, 0.82f)
    private val colSmokeShadow = Color(0.75f, 0.79f, 0.84f, 0.65f)
    private val colOverdriveTint = Color(1.0f, 0.55f, 0.14f, 0.16f)

    // Pre-allocated VFX pools (zero allocations in render()).
    private val flakPool = Array(MAX_FLAK_FX) { PuffFx() }
    private val flakRingPool = Array(MAX_FLAK_FX) { FlakRingFx() }
    private val rivetPool = Array(MAX_RIVET_FX) { StripFx() }
    private val rivetParticlePool = Array(MAX_RIVET_PARTICLES) { RivetParticle() }
    private val smokeParticlePool = Array(MAX_SMOKE_PARTICLES) { SmokeParticle() }
    private val muzzlePool = Array(MAX_MUZZLE_FX) { MuzzleFx() }
    private val ripplePool = Array(MAX_RIPPLE_FX) { RippleFx() }
    private val repairPool = Array(MAX_REPAIR_FX) { SparkFx() }
    private val arcXs = FloatArray(ARC_DOT_COUNT)
    private val arcYs = FloatArray(ARC_DOT_COUNT)
    private var fxSeed: Int = 1337

    // Pre-allocated ambient FX seed tables for Ch 2 clouds/wind & Ch 3 foundry embers (zero render allocs).
    private val cloudBaseXs = floatArrayOf(0.08f, 0.28f, 0.52f, 0.74f, 0.92f)
    private val cloudBaseYs = floatArrayOf(422f, 386f, 444f, 398f, 434f)
    private val cloudScales = floatArrayOf(1.10f, 0.85f, 1.25f, 0.92f, 0.78f)
    private val windPhaseOffsets = FloatArray(WIND_STREAK_COUNT) { i -> (i * 0.37f) % 1f }
    private val windYFrac = FloatArray(WIND_STREAK_COUNT) { i -> 0.34f + ((i * 29) % 100) / 100f * 0.52f }
    private val windLenScale = FloatArray(WIND_STREAK_COUNT) { i -> 0.65f + ((i * 17) % 10) / 10f * 0.75f }
    private val emberPhaseOffsets = FloatArray(EMBER_COUNT) { i -> (i * 0.41f) % 1f }
    private val emberXFrac = FloatArray(EMBER_COUNT) { i -> 0.08f + ((i * 53) % 84) / 100f }
    private val emberDrift = FloatArray(EMBER_COUNT) { i -> (((i * 23) % 21) - 10) * 1.8f }
    private val emberSize = FloatArray(EMBER_COUNT) { i -> 1.6f + (i % 4) * 0.65f }
    private val foundryStackXs = floatArrayOf(366f, 424f, 526f, 594f)
    private val foundryStackHs = floatArrayOf(68f, 92f, 82f, 62f)
    private val foundryStackWs = floatArrayOf(16f, 20f, 18f, 15f)

    // Pre-allocated unit region wrapper for flipped/unflipped draws without allocating.
    private val tmpRegion = TextureRegion()

    fun resetEffects() {
        for (i in flakPool.indices) flakPool[i].active = false
        for (i in flakRingPool.indices) flakRingPool[i].active = false
        for (i in rivetPool.indices) rivetPool[i].active = false
        for (i in rivetParticlePool.indices) rivetParticlePool[i].active = false
        for (i in smokeParticlePool.indices) smokeParticlePool[i].active = false
        for (i in muzzlePool.indices) muzzlePool[i].active = false
        for (i in ripplePool.indices) ripplePool[i].active = false
        for (i in repairPool.indices) repairPool[i].active = false
    }

    /**
     * Ingests visual effect events drained from `BastionEngine` into fixed-size object pools.
     */
    fun ingestVfxEvents(events: List<VfxEvent>, reducedMotion: Boolean = false) {
        val count = events.size
        for (i in 0 until count) {
            when (val ev = events[i]) {
                is VfxEvent.FlakPuffball -> {
                    spawnFlak(ev.x, ev.y, ev.radius * 1.45f)
                    spawnFlakRing(ev.x, ev.y, ev.radius * 1.25f)
                    if (!reducedMotion) {
                        spawnSmokeBurst(ev.x, ev.y, count = 3, baseRadius = 11f, spreadSpeed = 48f)
                    }
                }
                is VfxEvent.ShellImpact -> {
                    val isMortar = ev.kind == ProjectileKind.MORTAR
                    spawnRivet(ev.x, ev.y, if (isMortar) 62f else 48f, 0.42f)
                    spawnMuzzle(ev.x, ev.y, 0f, ev.radius * 0.85f, 0.16f, angledUp = true)
                    if (!reducedMotion) {
                        spawnRivetBurst(ev.x, ev.y, count = if (isMortar) 6 else 4, speedScale = 1.0f)
                        spawnSmokeBurst(ev.x, ev.y, count = if (isMortar) 4 else 2, baseRadius = if (isMortar) 13f else 9f, spreadSpeed = 42f)
                    }
                }
                is VfxEvent.RivetBurst -> {
                    val size = if (ev.isCore) 108f else 78f
                    spawnRivet(ev.x, ev.y, size, if (ev.isCore) 0.65f else 0.50f)
                    spawnFlak(ev.x, ev.y, if (ev.isCore) 76f else 52f)
                    spawnFlakRing(ev.x, ev.y, if (ev.isCore) 72f else 48f)
                    if (!reducedMotion) {
                        spawnRivetBurst(ev.x, ev.y, count = if (ev.isCore) 14 else 9, speedScale = if (ev.isCore) 1.45f else 1.15f)
                        spawnSmokeBurst(ev.x, ev.y, count = if (ev.isCore) 7 else 5, baseRadius = if (ev.isCore) 18f else 14f, spreadSpeed = 58f)
                    }
                }
                is VfxEvent.MuzzleFlash -> {
                    val dir = if (ev.side == Side.PLAYER) 1f else -1f
                    val isMortar = ev.kind == ProjectileKind.MORTAR
                    val r = if (isMortar) 19f else 16f
                    spawnMuzzle(ev.x, ev.y, dir, r, 0.15f, angledUp = isMortar)
                    if (!reducedMotion) {
                        spawnSmokeBurst(ev.x + dir * 6f, ev.y + if (isMortar) 6f else 0f, count = 2, baseRadius = 7f, spreadSpeed = 26f)
                    }
                }
                is VfxEvent.ShieldRipple -> spawnRipple(ev.side, ev.x, ev.y, ev.broken)
                is VfxEvent.RepairSpark -> spawnRepair(ev.x, ev.y)
                is VfxEvent.BuildComplete -> {
                    spawnRivet(ev.x, ev.y, if (ev.upgraded) 66f else 52f, 0.38f)
                    if (!reducedMotion) {
                        spawnRivetBurst(ev.x, ev.y, count = if (ev.upgraded) 6 else 4, speedScale = 0.75f)
                    }
                }
                is VfxEvent.SalvoCharge,
                is VfxEvent.SalvoVolley,
                is VfxEvent.OverdrivePulse,
                -> Unit
            }
        }
    }

    /**
     * Advances pooled FX timers. Call once per frame with clamped dt.
     */
    fun update(dt: Float, reducedMotion: Boolean) {
        val step = if (reducedMotion) dt * 1.4f else dt
        for (i in flakPool.indices) {
            val fx = flakPool[i]
            if (fx.active) {
                fx.age += step
                if (fx.age >= fx.duration) fx.active = false
            }
        }
        for (i in flakRingPool.indices) {
            val fx = flakRingPool[i]
            if (fx.active) {
                fx.age += step
                if (fx.age >= fx.duration) fx.active = false
            }
        }
        for (i in rivetPool.indices) {
            val fx = rivetPool[i]
            if (fx.active) {
                fx.age += step
                if (fx.age >= fx.duration) fx.active = false
            }
        }
        for (i in rivetParticlePool.indices) {
            val p = rivetParticlePool[i]
            if (p.active) {
                p.age += step
                if (!reducedMotion) {
                    p.vy -= 320f * step
                    p.x += p.vx * step
                    p.y += p.vy * step
                    p.angle += p.spin * step
                }
                if (p.age >= p.duration || p.y < Tuning.GROUND_Y - 24f) p.active = false
            }
        }
        for (i in smokeParticlePool.indices) {
            val p = smokeParticlePool[i]
            if (p.active) {
                p.age += step
                if (!reducedMotion) {
                    p.x += p.vx * step
                    p.y += p.vy * step
                    p.vx *= (1f - 2.4f * step).coerceAtLeast(0.5f)
                    p.vy += 18f * step
                }
                if (p.age >= p.duration) p.active = false
            }
        }
        for (i in muzzlePool.indices) {
            val fx = muzzlePool[i]
            if (fx.active) {
                fx.age += step
                if (fx.age >= fx.duration) fx.active = false
            }
        }
        for (i in ripplePool.indices) {
            val fx = ripplePool[i]
            if (fx.active) {
                fx.age += step
                if (fx.age >= fx.duration) fx.active = false
            }
        }
        for (i in repairPool.indices) {
            val fx = repairPool[i]
            if (fx.active) {
                fx.age += step
                if (!reducedMotion) {
                    fx.y += 28f * step
                }
                if (fx.age >= fx.duration) fx.active = false
            }
        }
    }

    /**
     * Renders the complete Toy-Box diorama battlefield with zero per-frame allocations.
     */
    fun render(
        viewport: ExtendViewport,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        state: BastionMatchState,
        hints: BastionRenderHints,
    ) {
        val worldW = viewport.worldWidth
        val worldH = viewport.worldHeight
        val leftX = viewport.camera.position.x - worldW * 0.5f
        val bottomY = viewport.camera.position.y - worldH * 0.5f

        var shakeX = 0f
        var shakeY = 0f
        if (!hints.reducedMotion && state.screenShake > 0.05f) {
            val mag = state.screenShake
            shakeX = sin(hints.animTime * 67f) * mag
            shakeY = cos(hints.animTime * 53f) * mag * 0.65f
        }

        // 1. BACKDROP PASS (SpriteBatch, cover-aspect scaled to fill ultra-wide screens)
        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        batch.color = backdropTintFor(state.chapterTheme, state.overdriveActive)
        drawCoverBackdrop(batch, leftX, bottomY, worldW, worldH)
        batch.color = tintWhite
        batch.end()

        // 2. FORT GROUNDING & CHAPTER ATMOSPHERE PASS (ShapeRenderer with GL_BLEND restored)
        enableAlphaBlend()
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        when (state.chapterTheme) {
            ChapterTheme.SUNLIT_MEADOW -> Unit
            ChapterTheme.WINDY_RIDGE -> drawWindyRidgeAtmosphere(
                shapes, leftX, bottomY, worldW, worldH, state.windForce, hints,
            )
            ChapterTheme.BRASS_FOUNDRY -> drawBrassFoundryAtmosphere(
                shapes, leftX, bottomY, worldW, worldH, hints,
            )
        }

        if (state.overdriveActive) {
            val pulse = if (hints.reducedMotion) 1f else 0.72f + 0.28f * sin(hints.animTime * 4.5f)
            tintTemp.set(colOverdriveTint.r, colOverdriveTint.g, colOverdriveTint.b, colOverdriveTint.a * pulse)
            shapes.color = tintTemp
            shapes.rect(leftX, bottomY, worldW, worldH)
        }

        drawFortPlinth(shapes, state.playerFort, shakeX, shakeY)
        drawFortPlinth(shapes, state.rivalFort, shakeX, shakeY)
        drawEmptySlotBases(shapes, state.playerFort, hints, shakeX, shakeY, isPlayer = true)
        drawEmptySlotBases(shapes, state.rivalFort, hints, shakeX, shakeY, isPlayer = false)
        shapes.end()

        // 3. WORLD SPRITE PASS (SpriteBatch)
        batch.begin()
        batch.color = tintWhite

        // Waving faction pennant flags behind rear Core Reactors (lean with Ch 2 windForce)
        drawFactionFlag(batch, state.playerFort, state.windForce, hints, shakeX, shakeY)
        drawFactionFlag(batch, state.rivalFort, state.windForce, hints, shakeX, shakeY)

        // Core Reactors
        drawCoreReactor(batch, state.playerFort, shakeX, shakeY)
        drawCoreReactor(batch, state.rivalFort, shakeX, shakeY)

        // Modular Fort Bays (frames, modules, scaffolding, crowns, rubble, crew)
        drawFortSlotsSprites(batch, state.playerFort, hints, shakeX, shakeY)
        drawFortSlotsSprites(batch, state.rivalFort, hints, shakeX, shakeY)

        // Flying Brass Shells (rotated along velocity vector)
        drawProjectiles(batch, state, shakeX, shakeY)

        // Pooled Cotton-Puff Flak Bursts
        drawFlakPool(batch, shakeX, shakeY)

        // Pooled 4-Frame Rivet/Spark FX Strips
        drawRivetPool(batch, shakeX, shakeY)

        batch.color = tintWhite
        batch.end()

        // 4. BLENDED VECTOR FX, ARCS, SHIELDS & DIEGETIC BARS (GL_BLEND re-enabled!)
        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Dotted target arcs (below shield rings and HP bars for clean reading; wind curves Mortar arcs)
        if (hints.showTargetArcs) {
            drawTargetArcs(shapes, state.playerFort, state.rivalFort, state.windForce, hints, shakeX, shakeY, isPlayer = true)
            drawTargetArcs(shapes, state.rivalFort, state.playerFort, state.windForce, hints, shakeX, shakeY, isPlayer = false)
        }
        if (hints.isDraggingTarget) {
            drawDottedArc(
                shapes,
                hints.dragFromX + shakeX,
                hints.dragFromY + shakeY,
                hints.dragToX + shakeX,
                hints.dragToY + shakeY,
                highArc = false,
                windForce = 0f,
                color = colArcDrag,
                dotRadius = 3.2f,
                animOffset = if (hints.reducedMotion) 0f else hints.animTime * 1.4f,
            )
        }

        // Translucent glowing Shield Domes & hit ripple rings
        drawShieldDome(shapes, state.playerFort, hints, shakeX, shakeY)
        drawShieldDome(shapes, state.rivalFort, hints, shakeX, shakeY)
        drawRipplePool(shapes, shakeX, shakeY)

        // Crisp expanding Flak ring flashes & drifting smoke/rivet particles
        drawFlakRingPool(shapes, hints.reducedMotion, shakeX, shakeY)
        drawSmokeParticlePool(shapes, shakeX, shakeY)
        drawRivetParticlePool(shapes, shakeX, shakeY)

        // Directional muzzle flash starbursts
        drawMuzzlePool(shapes, shakeX, shakeY)

        // Repair emerald cross sparks
        drawRepairPool(shapes, shakeX, shakeY)

        // Salvo Sync charging halos around holding weapons
        drawSalvoHoldHalos(shapes, state.playerFort, hints, shakeX, shakeY)
        drawSalvoHoldHalos(shapes, state.rivalFort, hints, shakeX, shakeY)

        // Slot selection & enemy target-lock corner brackets
        drawSelectionHighlights(shapes, state, hints, shakeX, shakeY)

        // Crisp diegetic HP bars, build/upgrade bars, and weapon reload pips
        drawFortBars(shapes, state.playerFort, shakeX, shakeY)
        drawFortBars(shapes, state.rivalFort, shakeX, shakeY)

        shapes.end()
    }

    private fun backdropTintFor(theme: ChapterTheme, overdrive: Boolean): Color = when (theme) {
        ChapterTheme.SUNLIT_MEADOW -> if (overdrive) tintBackdropOverdrive else tintBackdrop
        ChapterTheme.WINDY_RIDGE -> if (overdrive) tintBackdropRidgeOverdrive else tintBackdropRidge
        ChapterTheme.BRASS_FOUNDRY -> if (overdrive) tintBackdropFoundryOverdrive else tintBackdropFoundry
    }

    private fun drawWindyRidgeAtmosphere(
        shapes: ShapeRenderer,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        windForce: Float,
        hints: BastionRenderHints,
    ) {
        // Cool mountain-ridge upper sky wash
        shapes.color = colRidgeSkyWash
        shapes.rect(leftX, bottomY + worldH * 0.44f, worldW, worldH * 0.56f)

        // Distant alpine ridge silhouettes nestled behind the central valley bridge
        val ridgeBaseY = 186f
        shapes.color = colRidgePeakFar
        shapes.triangle(280f, ridgeBaseY, 410f, 304f, 520f, ridgeBaseY)
        shapes.triangle(440f, ridgeBaseY, 558f, 318f, 690f, ridgeBaseY)
        shapes.color = colRidgePeakNear
        shapes.triangle(330f, ridgeBaseY, 456f, 272f, 578f, ridgeBaseY)
        shapes.triangle(510f, ridgeBaseY, 616f, 266f, 710f, ridgeBaseY)

        // Drifting clouds telegraphed by windForce direction & speed
        val anim = if (hints.reducedMotion) 0f else hints.animTime
        val effectiveWind = if (abs(windForce) < 0.05f) 0.25f else windForce
        val cloudSpan = worldW + 180f
        for (i in cloudBaseXs.indices) {
            val drift = (anim * effectiveWind * (24f + (i % 3) * 8f))
            var cx = leftX - 90f + ((cloudBaseXs[i] * cloudSpan + drift) % cloudSpan)
            if (cx < leftX - 90f) cx += cloudSpan
            val cy = cloudBaseYs[i]
            val sc = cloudScales[i]
            shapes.color = colRidgeCloudShadow
            shapes.ellipse(cx - 26f * sc, cy - 10f * sc, 56f * sc, 16f * sc, 14)
            shapes.color = colRidgeCloud
            shapes.circle(cx - 14f * sc, cy, 13f * sc, 12)
            shapes.circle(cx + 2f * sc, cy + 5f * sc, 16f * sc, 12)
            shapes.circle(cx + 18f * sc, cy, 12f * sc, 12)
        }

        // Directional horizontal wind streaks across the sky/valley
        val windMag = abs(windForce).coerceIn(0f, 1f)
        val drawWind = if (windMag >= 0.05f) windMag else 0.35f
        val dir = if (windForce >= 0f) 1f else -1f
        val streakAlpha = colWindStreak.a * (0.35f + 0.65f * drawWind)
        val speed = (95f + 165f * drawWind) * dir
        val span = worldW + 160f

        for (i in 0 until WIND_STREAK_COUNT) {
            val rawX = if (hints.reducedMotion) {
                windPhaseOffsets[i] * span
            } else {
                (windPhaseOffsets[i] * span + anim * speed) % span
            }
            val wx = leftX - 80f + if (rawX < 0f) rawX + span else rawX
            val wy = bottomY + worldH * windYFrac[i]
            val len = (24f + 42f * drawWind) * windLenScale[i]
            val edgeFade = (minOf((wx - leftX + 40f) / 120f, (leftX + worldW + 40f - wx) / 120f)).coerceIn(0f, 1f)
            tintTemp.set(colWindStreak.r, colWindStreak.g, colWindStreak.b, streakAlpha * edgeFade)
            shapes.color = tintTemp
            shapes.rectLine(wx - dir * len * 0.5f, wy, wx + dir * len * 0.5f, wy, 2.2f)
        }
    }

    private fun drawBrassFoundryAtmosphere(
        shapes: ShapeRenderer,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        hints: BastionRenderHints,
    ) {
        val anim = if (hints.reducedMotion) 0f else hints.animTime

        // Warm amber/copper highlands sky wash and lower furnace glow band
        shapes.color = colFoundrySkyWash
        shapes.rect(leftX, bottomY + worldH * 0.38f, worldW, worldH * 0.62f)
        val glowPulse = if (hints.reducedMotion) 1f else 0.85f + 0.15f * sin(anim * 2.8f)
        tintTemp.set(colFoundryHorizonGlow.r, colFoundryHorizonGlow.g, colFoundryHorizonGlow.b, colFoundryHorizonGlow.a * glowPulse)
        shapes.color = tintTemp
        shapes.rect(leftX, 178f, worldW, 92f)

        // Distant silhouette smokestacks & gabled foundry roofs in the central valley horizon
        val baseY = 186f
        shapes.color = colFoundryStack
        shapes.rect(342f, baseY, 276f, 34f)
        // Sawtooth factory roofs
        shapes.triangle(348f, baseY + 34f, 408f, baseY + 54f, 408f, baseY + 34f)
        shapes.triangle(446f, baseY + 34f, 514f, baseY + 56f, 514f, baseY + 34f)
        shapes.triangle(548f, baseY + 34f, 610f, baseY + 52f, 610f, baseY + 34f)

        for (i in foundryStackXs.indices) {
            val sx = foundryStackXs[i]
            val sw = foundryStackWs[i]
            val sh = foundryStackHs[i]
            shapes.color = colFoundryStack
            shapes.rect(sx, baseY + 28f, sw, sh)
            shapes.color = colFoundryStackTrim
            shapes.rect(sx - 2.5f, baseY + 28f + sh - 7f, sw + 5f, 7f)

            // Subtle rising smoke plume from each stack
            val topY = baseY + 28f + sh + 4f
            for (p in 0 until 3) {
                val u = if (hints.reducedMotion) {
                    (p + 0.5f) / 3f
                } else {
                    ((anim * 0.22f + i * 0.19f + p / 3f) % 1f)
                }
                val px = sx + sw * 0.5f + u * 28f
                val py = topY + u * 64f
                val r = 6.5f + u * 11f
                tintTemp.set(colFoundrySmoke.r, colFoundrySmoke.g, colFoundrySmoke.b, colFoundrySmoke.a * (1f - u * 0.85f))
                shapes.color = tintTemp
                shapes.circle(px, py, r, 10)
            }
        }

        // Warm glowing furnace slits on the distant foundry silhouette
        tintTemp.set(colFoundryWindow.r, colFoundryWindow.g, colFoundryWindow.b, colFoundryWindow.a * glowPulse)
        shapes.color = tintTemp
        for (i in 0 until 6) {
            val wx = 360f + i * 44f
            shapes.rect(wx, baseY + 12f, 12f, 12f)
        }

        // Subtle rising ember sparks across the sky (static faint motes when reducedMotion)
        if (!hints.reducedMotion) {
            for (i in 0 until EMBER_COUNT) {
                val u = (emberPhaseOffsets[i] + anim * (0.14f + (i % 3) * 0.04f)) % 1f
                val ex = leftX + worldW * emberXFrac[i] + sin(anim * 2.2f + i) * emberDrift[i]
                val ey = 170f + u * 310f
                val alpha = sin(u * MathUtils.PI).coerceIn(0f, 1f)
                val sz = emberSize[i]
                tintTemp.set(colFoundryEmber.r, colFoundryEmber.g, colFoundryEmber.b, colFoundryEmber.a * alpha)
                shapes.color = tintTemp
                shapes.circle(ex, ey, sz * 1.35f, 8)
                tintTemp.set(colFoundryEmberCore.r, colFoundryEmberCore.g, colFoundryEmberCore.b, colFoundryEmberCore.a * alpha)
                shapes.color = tintTemp
                shapes.circle(ex, ey, sz * 0.65f, 6)
            }
        }
    }

    private fun drawCoverBackdrop(
        batch: SpriteBatch,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val tex = sprites.backdropValley
        val scale = maxOf(worldW / tex.width.toFloat(), worldH / tex.height.toFloat())
        val drawW = tex.width * scale
        val drawH = tex.height * scale
        batch.draw(
            tex,
            leftX + (worldW - drawW) * 0.5f,
            bottomY + (worldH - drawH) * 0.5f,
            drawW,
            drawH,
        )
    }

    private fun drawFortPlinth(shapes: ShapeRenderer, fort: FortState, sx: Float, sy: Float) {
        val isPlayer = fort.side == Side.PLAYER
        val left = if (isPlayer) fort.core.x - 10f else fort.slots[2].placement.x - 10f
        val right = if (isPlayer) {
            fort.slots[2].placement.x + Tuning.SLOT_WIDTH + 10f
        } else {
            fort.core.x + fort.core.width + 10f
        }
        val width = right - left
        val baseY = Tuning.FORT_BASE_Y - 12f + sy

        // Grounded timber cribwork trestle legs & dark earth backing beneath the plinth
        // so the fort sits physically anchored on the sloping valley hill across all aspects.
        val skirtH = 38f
        val legW = 14f
        val legPositions = 4
        shapes.color = colShadow
        shapes.ellipse(left - 12f + sx, baseY - skirtH - 6f, width + 24f, 22f, 24)

        for (i in 0 until legPositions) {
            val frac = i.toFloat() / (legPositions - 1).toFloat()
            val lx = left + 10f + frac * (width - 20f - legW) + sx
            shapes.color = colInk
            shapes.rect(lx - 2f, baseY - skirtH, legW + 4f, skirtH)
            shapes.color = colTimberDark
            shapes.rect(lx, baseY - skirtH + 2f, legW, skirtH - 2f)
            shapes.color = colTimber
            shapes.rect(lx + 3f, baseY - skirtH + 2f, legW - 6f, skirtH - 2f)
            shapes.color = colBrass
            shapes.circle(lx + legW * 0.5f, baseY - 10f, 2.2f, 8)
        }
        // Horizontal lower tie-beam connecting the trestle legs
        shapes.color = colInk
        shapes.rect(left + 4f + sx, baseY - 24f, width - 8f, 9f)
        shapes.color = colTimberDark
        shapes.rect(left + 6f + sx, baseY - 22f, width - 12f, 5f)

        // Thick ink-outlined timber-and-brass foundation deck beam
        shapes.color = colInk
        shapes.rect(left - 2f + sx, baseY - 2f, width + 4f, 16f)
        shapes.color = colTimberDark
        shapes.rect(left + sx, baseY, width, 6f)
        shapes.color = colTimber
        shapes.rect(left + sx, baseY + 6f, width, 6f)

        // Brass rivet studs spaced evenly along foundation plinth
        shapes.color = colBrass
        var rx = left + 12f
        while (rx < right - 8f) {
            shapes.circle(rx + sx, baseY + 6f, 2.5f, 8)
            rx += 28f
        }

        // Grounded timber trestle struts supporting any occupied upper-deck bay (deckRow > 0)
        // so elevated bays never appear floating when lower bays are still empty or rubble.
        val slots = fort.slots
        val deckFloorY = Tuning.FORT_BASE_Y + sy
        for (i in 0 until slots.size) {
            val slot = slots[i]
            if (slot.placement.deckRow <= 0) continue
            if (slot.state != SlotState.BUILDING && slot.state != SlotState.READY) continue
            val p = slot.placement
            val topY = p.y + 4f + sy
            val leftPostX = p.x + 8f + sx
            val rightPostX = p.x + p.width - 14f + sx
            val strutH = (topY - deckFloorY).coerceAtLeast(8f)

            // Vertical timber support posts with dark ink outline
            shapes.color = colInk
            shapes.rect(leftPostX - 1.5f, deckFloorY, 9f, strutH)
            shapes.rect(rightPostX - 1.5f, deckFloorY, 9f, strutH)
            shapes.color = colTimberDark
            shapes.rect(leftPostX, deckFloorY, 6f, strutH)
            shapes.rect(rightPostX, deckFloorY, 6f, strutH)
            shapes.color = colTimber
            shapes.rect(leftPostX + 1.5f, deckFloorY, 3f, strutH)
            shapes.rect(rightPostX + 1.5f, deckFloorY, 3f, strutH)

            // Diagonal cross-bracing under the bay for crisp tabletop diorama scaffolding
            val braceBottom = (topY - Tuning.SLOT_HEIGHT - Tuning.SLOT_GAP).coerceAtLeast(deckFloorY)
            shapes.color = colInk
            shapes.rectLine(leftPostX + 3f, braceBottom + 4f, rightPostX + 3f, topY - 4f, 5f)
            shapes.rectLine(rightPostX + 3f, braceBottom + 4f, leftPostX + 3f, topY - 4f, 5f)
            shapes.color = colTimber
            shapes.rectLine(leftPostX + 3f, braceBottom + 4f, rightPostX + 3f, topY - 4f, 2.5f)
            shapes.rectLine(rightPostX + 3f, braceBottom + 4f, leftPostX + 3f, topY - 4f, 2.5f)

            // Horizontal deck ledge beam directly underneath the upper bay
            shapes.color = colInk
            shapes.rect(p.x - 2f + sx, topY - 7f, p.width + 4f, 8f)
            shapes.color = colTimber
            shapes.rect(p.x + sx, topY - 5.5f, p.width, 5f)
            shapes.color = colBrass
            shapes.circle(leftPostX + 3f, topY - 3f, 2f, 8)
            shapes.circle(rightPostX + 3f, topY - 3f, 2f, 8)
        }
    }

    private fun drawEmptySlotBases(
        shapes: ShapeRenderer,
        fort: FortState,
        hints: BastionRenderHints,
        sx: Float,
        sy: Float,
        isPlayer: Boolean,
    ) {
        // Keep the rival skyline clean: only show empty build-slot affordances on the player side.
        if (!isPlayer) return
        for (i in fort.slots.indices) {
            val slot = fort.slots[i]
            if (slot.state != SlotState.EMPTY) continue
            val p = slot.placement
            val x = p.x + sx
            val y = p.y + sy
            val selected = hints.selectedPlayerSlot == i

            val alpha = if (selected) 0.44f else 0.16f
            tintTemp.set(colSlotEmptyFill.r, colSlotEmptyFill.g, colSlotEmptyFill.b, alpha)
            shapes.color = tintTemp
            shapes.rect(x + 2f, y + 2f, p.width - 4f, p.height - 4f)

            val borderAlpha = if (selected) 0.96f else 0.56f
            tintTemp.set(colSlotEmptyBorder.r, colSlotEmptyBorder.g, colSlotEmptyBorder.b, borderAlpha)
            shapes.color = tintTemp
            drawRectOutline(shapes, x + 2f, y + 2f, p.width - 4f, p.height - 4f, if (selected) 2.5f else 1.5f)
            val cx = x + p.width * 0.5f
            val cy = y + p.height * 0.5f
            shapes.rect(cx - 7f, cy - 1.5f, 14f, 3f)
            shapes.rect(cx - 1.5f, cy - 7f, 3f, 14f)
        }
    }

    private fun drawFactionFlag(
        batch: SpriteBatch,
        fort: FortState,
        windForce: Float,
        hints: BastionRenderHints,
        sx: Float,
        sy: Float,
    ) {
        val tex = sprites.flagFor(fort.side)
        val h = 72f
        val w = h * (tex.width.toFloat() / tex.height.toFloat())
        // Lean pennants visibly in Chapter 2 wind direction & strength; keep flutter gated on !reducedMotion.
        val windLean = -windForce * 18f
        val flutterSpeed = 3.1f + abs(windForce) * 5.2f
        val flutterAmp = 2.0f + abs(windForce) * 3.8f
        val flutter = if (hints.reducedMotion) {
            0f
        } else {
            sin(hints.animTime * flutterSpeed + if (fort.side == Side.PLAYER) 0f else 1.4f) * flutterAmp
        }
        // Mount flagpoles clearly on the outer edge of each Core Reactor so HP bars stay unobstructed.
        val fx = if (fort.side == Side.PLAYER) {
            fort.core.x - 18f + sx
        } else {
            fort.core.x + fort.core.width - w + 18f + sx
        }
        val fy = fort.core.y + fort.core.height - 10f + sy
        batch.draw(
            tex,
            fx, fy,
            w * 0.5f, 4f,
            w, h,
            1f, 1f,
            windLean + flutter * 0.8f,
            0, 0, tex.width, tex.height,
            false, false,
        )
    }

    private fun drawCoreReactor(batch: SpriteBatch, fort: FortState, sx: Float, sy: Float) {
        val core = fort.core
        val tex = sprites.coreReactorFor(fort.side)
        batch.color = if (core.flashTimer > 0f) tintHitFlash else tintWhite
        drawFitted(batch, tex, core.x - 4f + sx, core.y - 2f + sy, core.width + 8f, core.height + 12f, alignBottom = true, flipX = false)
        batch.color = tintWhite
    }

    private fun drawFortSlotsSprites(
        batch: SpriteBatch,
        fort: FortState,
        hints: BastionRenderHints,
        sx: Float,
        sy: Float,
    ) {
        val frameTex = sprites.fortFrameFor(fort.side)
        val isPlayer = fort.side == Side.PLAYER
        val crewTex = sprites.crewFor(fort.side)
        val slots = fort.slots

        // Pass A: Bunker bay frames (single shared texture per fort -> cuts batch flushes)
        for (i in 0 until slots.size) {
            val slot = slots[i]
            if (slot.state != SlotState.BUILDING && slot.state != SlotState.READY) continue
            val p = slot.placement
            batch.color = if (slot.flashTimer > 0f) tintHitFlash else tintWhite
            drawFitted(batch, frameTex, p.x - 3f + sx, p.y - 2f + sy, p.width + 6f, p.height + 6f, alignBottom = true, flipX = false)
        }
        batch.color = tintWhite

        // Pass B: Destroyed slot rubble (shared texture)
        for (i in 0 until slots.size) {
            val slot = slots[i]
            if (slot.state != SlotState.DESTROYED) continue
            val p = slot.placement
            drawFitted(batch, sprites.slotRubble, p.x + 2f + sx, p.y - 2f + sy, p.width - 4f, p.height * 0.78f, alignBottom = true, flipX = !isPlayer)
        }

        // Pass C: Tiny helmeted crew helpers (shared texture per fort, flipped to face valley for Rival)
        if (crewTex != null) {
            for (i in 0 until slots.size) {
                val slot = slots[i]
                if (slot.state != SlotState.READY) continue
                val type = slot.moduleType ?: continue
                if (type != ModuleType.LIGHT_MORTAR && type != ModuleType.DIRECT_CANNON && type != ModuleType.REPAIR_BAY) continue
                val p = slot.placement
                val bob = if (hints.reducedMotion) 0f else abs(sin(hints.animTime * 4.2f + i * 1.1f)) * 2.0f
                val ch = 26f
                val cw = ch * (crewTex.width.toFloat() / crewTex.height.toFloat())
                val cx = if (isPlayer) p.x - 1f + sx else p.x + p.width - cw + 1f + sx
                batch.color = if (slot.flashTimer > 0f) tintHitFlash else tintWhite
                tmpRegion.setRegion(crewTex)
                if (tmpRegion.isFlipX != !isPlayer) tmpRegion.flip(true, false)
                batch.draw(tmpRegion, cx, p.y + 12f + bob + sy, cw, ch)
            }
            batch.color = tintWhite
        }

        // Pass D: Active module sprites with directional weapon recoil kicks (strictly gated on !reducedMotion)
        for (i in 0 until slots.size) {
            val slot = slots[i]
            if (slot.state != SlotState.READY) continue
            val type = slot.moduleType ?: continue
            val p = slot.placement
            val x = p.x + sx
            val y = p.y + sy

            var recoilX = 0f
            var recoilY = 0f
            if (!hints.reducedMotion && slot.recoilTimer > 0f) {
                val maxDur = if (type == ModuleType.FLAK_TURRET) 0.22f else 0.25f
                val k = (slot.recoilTimer / maxDur).coerceIn(0f, 1f)
                val ease = k * k
                val backDir = if (isPlayer) -1f else 1f
                when (type) {
                    ModuleType.LIGHT_MORTAR -> {
                        recoilX = backDir * 3.2f * ease
                        recoilY = -4.8f * ease
                    }
                    ModuleType.DIRECT_CANNON -> {
                        recoilX = backDir * 7.5f * ease
                    }
                    ModuleType.FLAK_TURRET -> {
                        recoilY = -5.5f * ease
                    }
                    else -> Unit
                }
            }

            batch.color = if (slot.flashTimer > 0f) tintHitFlash else tintWhite
            val modTex = sprites.moduleTexture(type)
            val boxW = if (type == ModuleType.DIRECT_CANNON) p.width * 1.06f else p.width * 0.88f
            val boxH = p.height * 0.86f
            val mx = x + (p.width - boxW) * 0.5f + recoilX + if (type == ModuleType.DIRECT_CANNON) (if (isPlayer) 4f else -4f) else 0f
            val my = y + 9f + recoilY
            val flipX = !isPlayer && type != ModuleType.SHIELD_DOME && type != ModuleType.REPAIR_BAY && type != ModuleType.SUPPLY_DYNAMO
            drawFitted(batch, modTex, mx, my, boxW, boxH, alignBottom = true, flipX = flipX)
        }
        batch.color = tintWhite

        // Pass E: Timber & brass build/upgrade scaffolding
        for (i in 0 until slots.size) {
            val slot = slots[i]
            val p = slot.placement
            if (slot.state == SlotState.BUILDING && slot.buildProgress < 0.5f) {
                batch.color = if (slot.flashTimer > 0f) tintHitFlash else tintWhite
                drawFitted(batch, sprites.scaffoldTimber, p.x - 2f + sx, p.y + sy, p.width + 4f, p.height + 4f, alignBottom = true, flipX = false)
            }
        }
        for (i in 0 until slots.size) {
            val slot = slots[i]
            val p = slot.placement
            if (slot.state == SlotState.BUILDING && slot.buildProgress >= 0.5f) {
                batch.color = if (slot.flashTimer > 0f) tintHitFlash else tintWhite
                drawFitted(batch, sprites.scaffoldBrass, p.x - 2f + sx, p.y + sy, p.width + 4f, p.height + 4f, alignBottom = true, flipX = false)
            } else if (slot.state == SlotState.READY && slot.upgrading) {
                batch.color = if (slot.flashTimer > 0f) tintHitFlash else tintWhite
                drawFitted(batch, sprites.scaffoldBrass, p.x - 1f + sx, p.y + 1f + sy, p.width + 2f, p.height + 2f, alignBottom = true, flipX = false)
            }
        }
        batch.color = tintWhite

        // Pass F: Tier-2 golden brass crowns (shared texture)
        val crownTex = sprites.tier2Crown
        val ch = 16f
        val cw = ch * (crownTex.width.toFloat() / crownTex.height.toFloat())
        for (i in 0 until slots.size) {
            val slot = slots[i]
            if (slot.state != SlotState.READY || slot.tier < 2) continue
            val p = slot.placement
            batch.draw(crownTex, p.x + p.width * 0.5f - cw * 0.5f + sx, p.y + p.height - 6f + sy, cw, ch)
        }
    }

    private fun drawProjectiles(batch: SpriteBatch, state: BastionMatchState, sx: Float, sy: Float) {
        // Draw bucketed by ProjectileKind to avoid alternating mortar/cannon texture binds.
        drawProjectilesOfKind(batch, state, ProjectileKind.MORTAR, sx, sy)
        drawProjectilesOfKind(batch, state, ProjectileKind.CANNON, sx, sy)
    }

    private fun drawProjectilesOfKind(
        batch: SpriteBatch,
        state: BastionMatchState,
        kind: ProjectileKind,
        sx: Float,
        sy: Float,
    ) {
        val tex = sprites.shellTexture(kind)
        val w = if (kind == ProjectileKind.MORTAR) 26f else 30f
        val h = w * (tex.height.toFloat() / tex.width.toFloat())
        val count = state.projectiles.size
        for (i in 0 until count) {
            val proj = state.projectiles[i]
            if (!proj.active || proj.kind != kind) continue
            val angleDeg = MathUtils.atan2(proj.vy, proj.vx) * MathUtils.radiansToDegrees
            batch.draw(
                tex,
                proj.x - w * 0.5f + sx,
                proj.y - h * 0.5f + sy,
                w * 0.5f,
                h * 0.5f,
                w,
                h,
                1f,
                1f,
                angleDeg,
                0,
                0,
                tex.width,
                tex.height,
                false,
                false,
            )
        }
    }

    private fun drawFitted(
        batch: SpriteBatch,
        tex: com.badlogic.gdx.graphics.Texture,
        boxX: Float,
        boxY: Float,
        boxW: Float,
        boxH: Float,
        alignBottom: Boolean,
        flipX: Boolean,
    ) {
        val scale = minOf(boxW / tex.width.toFloat(), boxH / tex.height.toFloat())
        val drawW = tex.width * scale
        val drawH = tex.height * scale
        val drawX = boxX + (boxW - drawW) * 0.5f
        val drawY = if (alignBottom) boxY else boxY + (boxH - drawH) * 0.5f
        tmpRegion.setRegion(tex)
        if (tmpRegion.isFlipX != flipX) {
            tmpRegion.flip(true, false)
        }
        batch.draw(tmpRegion, drawX, drawY, drawW, drawH)
    }

    private fun drawFlakPool(batch: SpriteBatch, sx: Float, sy: Float) {
        val tex = sprites.fxFlakPuff
        for (i in flakPool.indices) {
            val fx = flakPool[i]
            if (!fx.active) continue
            val t = (fx.age / fx.duration).coerceIn(0f, 1f)
            val scale = 0.55f + 0.65f * sqrt(t)
            val alpha = 1f - t * t
            val size = fx.size * scale
            tintTemp.set(1f, 1f, 1f, alpha)
            batch.color = tintTemp
            batch.draw(tex, fx.x - size * 0.5f + sx, fx.y - size * 0.5f + sy, size, size)
        }
        batch.color = tintWhite
    }

    private fun drawRivetPool(batch: SpriteBatch, sx: Float, sy: Float) {
        val frames = sprites.rivetSparkFrames
        val maxFrame = frames.size - 1
        for (i in rivetPool.indices) {
            val fx = rivetPool[i]
            if (!fx.active) continue
            val t = (fx.age / fx.duration).coerceIn(0f, 1f)
            val frameIdx = (t * frames.size).toInt().coerceIn(0, maxFrame)
            val region = frames[frameIdx]
            val alpha = (1f - t * 0.65f).coerceIn(0f, 1f)
            tintTemp.set(1f, 1f, 1f, alpha)
            batch.color = tintTemp
            val size = fx.size
            batch.draw(region, fx.x - size * 0.5f + sx, fx.y - size * 0.5f + sy, size, size)
        }
        batch.color = tintWhite
    }

    private fun drawTargetArcs(
        shapes: ShapeRenderer,
        attackerFort: FortState,
        defenderFort: FortState,
        windForce: Float,
        hints: BastionRenderHints,
        sx: Float,
        sy: Float,
        isPlayer: Boolean,
    ) {
        val animOffset = if (hints.reducedMotion) 0f else hints.animTime * 0.85f
        for (i in attackerFort.slots.indices) {
            val slot = attackerFort.slots[i]
            if (!slot.isOperationalWeapon) continue
            val isSelected = isPlayer && hints.selectedPlayerSlot == i
            // Show all player weapon arcs clearly; show rival arcs softer to reduce clutter.
            val color = when {
                isSelected -> colArcPlayer
                isPlayer -> colArcPlayerDim
                else -> colArcRival
            }
            val dotR = if (isSelected) 3.8f else if (isPlayer) 3.1f else 2.4f
            val targetIdx = slot.targetIndex
            val tx: Float
            val ty: Float
            if (targetIdx == TargetIndices.CORE_REACTOR || targetIdx !in defenderFort.slots.indices) {
                tx = defenderFort.core.centerX
                ty = defenderFort.core.centerY
            } else {
                tx = defenderFort.slots[targetIdx].placement.centerX
                ty = defenderFort.slots[targetIdx].placement.centerY
            }
            drawDottedArc(
                shapes = shapes,
                fromX = slot.placement.muzzleX + sx,
                fromY = slot.placement.muzzleY + sy,
                toX = tx + sx,
                toY = ty + sy,
                highArc = slot.moduleType == ModuleType.LIGHT_MORTAR,
                windForce = windForce,
                color = color,
                dotRadius = dotR,
                animOffset = animOffset + i * 0.13f,
            )
        }
    }

    private fun drawDottedArc(
        shapes: ShapeRenderer,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        highArc: Boolean,
        windForce: Float,
        color: Color,
        dotRadius: Float,
        animOffset: Float,
    ) {
        computeArcSamples(fromX, fromY, toX, toY, highArc, windForce, arcXs, arcYs, ARC_DOT_COUNT, animOffset)
        for (i in 0 until ARC_DOT_COUNT) {
            val t = i.toFloat() / (ARC_DOT_COUNT - 1).toFloat()
            val edgeFade = (minOf(t, 1f - t) * 4.5f).coerceIn(0.35f, 1f)
            // Soft dark outline behind each bright dot so amber arcs stay crisp over sunlit sky.
            tintTemp.set(colArcOutline.r, colArcOutline.g, colArcOutline.b, colArcOutline.a * edgeFade)
            shapes.color = tintTemp
            shapes.circle(arcXs[i], arcYs[i], dotRadius + 1.2f, 10)
            tintTemp.set(color.r, color.g, color.b, color.a * edgeFade)
            shapes.color = tintTemp
            shapes.circle(arcXs[i], arcYs[i], dotRadius, 10)
        }
    }

    private fun drawShieldDome(
        shapes: ShapeRenderer,
        fort: FortState,
        hints: BastionRenderHints,
        sx: Float,
        sy: Float,
    ) {
        if (!fort.hasActiveShieldBarrier() || fort.shieldBarrierMaxHp <= 0f) return
        val ratio = (fort.shieldBarrierHp / fort.shieldBarrierMaxHp).coerceIn(0.15f, 1f)
        val pulse = if (hints.reducedMotion) 1f else 0.90f + 0.10f * sin(hints.animTime * 4.2f)
        val fillCol = if (fort.side == Side.PLAYER) colShieldPlayerFill else colShieldRivalFill
        val rimCol = if (fort.side == Side.PLAYER) colShieldPlayerRim else colShieldRivalRim
        val shieldX = fort.shieldX + sx
        val centerY = (Tuning.SHIELD_MIN_Y + Tuning.SHIELD_MAX_Y) * 0.5f + sy
        val halfH = (Tuning.SHIELD_MAX_Y - Tuning.SHIELD_MIN_Y) * 0.48f
        val facing = if (fort.side == Side.PLAYER) 1f else -1f

        // Layered semi-transparent curved shield barrier energy wall
        val segments = 14
        tintTemp.set(fillCol.r, fillCol.g, fillCol.b, fillCol.a * (0.6f + 0.4f * ratio) * pulse)
        shapes.color = tintTemp
        for (s in 0 until segments) {
            val a0 = -MathUtils.PI * 0.44f + (MathUtils.PI * 0.88f) * (s.toFloat() / segments)
            val a1 = -MathUtils.PI * 0.44f + (MathUtils.PI * 0.88f) * ((s + 1).toFloat() / segments)
            val x0 = shieldX + facing * cos(a0) * 14f
            val y0 = centerY + sin(a0) * halfH
            val x1 = shieldX + facing * cos(a1) * 14f
            val y1 = centerY + sin(a1) * halfH
            shapes.rectLine(x0 - facing * 5f, y0, x1 - facing * 5f, y1, 14f)
        }

        // Bright outer rim curve
        tintTemp.set(rimCol.r, rimCol.g, rimCol.b, rimCol.a * (0.55f + 0.45f * ratio) * pulse)
        shapes.color = tintTemp
        for (s in 0 until segments) {
            val a0 = -MathUtils.PI * 0.44f + (MathUtils.PI * 0.88f) * (s.toFloat() / segments)
            val a1 = -MathUtils.PI * 0.44f + (MathUtils.PI * 0.88f) * ((s + 1).toFloat() / segments)
            val x0 = shieldX + facing * cos(a0) * 14f
            val y0 = centerY + sin(a0) * halfH
            val x1 = shieldX + facing * cos(a1) * 14f
            val y1 = centerY + sin(a1) * halfH
            shapes.rectLine(x0, y0, x1, y1, 3.2f)
        }
    }

    private fun drawRipplePool(shapes: ShapeRenderer, sx: Float, sy: Float) {
        for (i in ripplePool.indices) {
            val fx = ripplePool[i]
            if (!fx.active) continue
            val t = (fx.age / fx.duration).coerceIn(0f, 1f)
            val baseCol = if (fx.side == Side.PLAYER) colShieldPlayerRim else colShieldRivalRim
            val radius = (if (fx.broken) 16f + t * 58f else 10f + t * 32f)
            val thickness = (if (fx.broken) 5.5f else 3.5f) * (1f - t * 0.7f)
            tintTemp.set(baseCol.r, baseCol.g, baseCol.b, (1f - t) * 0.92f)
            shapes.color = tintTemp
            drawRing(shapes, fx.x + sx, fx.y + sy, radius, thickness, 16)
        }
    }

    private fun drawFlakRingPool(shapes: ShapeRenderer, reducedMotion: Boolean, sx: Float, sy: Float) {
        for (i in flakRingPool.indices) {
            val fx = flakRingPool[i]
            if (!fx.active) continue
            val t = (fx.age / fx.duration).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t)
            val radius = if (reducedMotion) fx.maxRadius * 0.65f else fx.maxRadius * (0.28f + 0.72f * ease)
            val alpha = (1f - t) * (1f - t * 0.35f)
            val cx = fx.x + sx
            val cy = fx.y + sy
            if (t < 0.38f && !reducedMotion) {
                val coreAlpha = (1f - t / 0.38f) * 0.78f
                tintTemp.set(colFlakFlashCore.r, colFlakFlashCore.g, colFlakFlashCore.b, coreAlpha)
                shapes.color = tintTemp
                shapes.circle(cx, cy, radius * 0.52f, 12)
            }
            tintTemp.set(colFlakFlashRing.r, colFlakFlashRing.g, colFlakFlashRing.b, alpha * 0.94f)
            shapes.color = tintTemp
            drawRing(shapes, cx, cy, radius, (4.2f * (1f - t * 0.65f)).coerceAtLeast(1.4f), 16)
        }
    }

    private fun drawSmokeParticlePool(shapes: ShapeRenderer, sx: Float, sy: Float) {
        for (i in smokeParticlePool.indices) {
            val p = smokeParticlePool[i]
            if (!p.active) continue
            val t = (p.age / p.duration).coerceIn(0f, 1f)
            val alpha = (1f - t * t) * 0.85f
            val r = p.radius * (0.75f + 0.70f * t)
            val px = p.x + sx
            val py = p.y + sy
            tintTemp.set(colSmokeShadow.r, colSmokeShadow.g, colSmokeShadow.b, alpha * 0.55f)
            shapes.color = tintTemp
            shapes.circle(px, py - r * 0.18f, r * 1.05f, 10)
            tintTemp.set(colSmokeCloud.r, colSmokeCloud.g, colSmokeCloud.b, alpha)
            shapes.color = tintTemp
            shapes.circle(px, py, r, 10)
        }
    }

    private fun drawRivetParticlePool(shapes: ShapeRenderer, sx: Float, sy: Float) {
        for (i in rivetParticlePool.indices) {
            val p = rivetParticlePool[i]
            if (!p.active) continue
            val t = (p.age / p.duration).coerceIn(0f, 1f)
            val alpha = (1f - t * 0.7f).coerceIn(0f, 1f)
            val px = p.x + sx
            val py = p.y + sy
            val sz = p.size
            val cosA = cos(p.angle)
            val sinA = sin(p.angle)
            val dx = cosA * sz
            val dy = sinA * sz
            tintTemp.set(colInk.r, colInk.g, colInk.b, alpha)
            shapes.color = tintTemp
            shapes.rectLine(px - dx, py - dy, px + dx, py + dy, sz * 1.35f)
            tintTemp.set(colBrass.r, colBrass.g, colBrass.b, alpha)
            shapes.color = tintTemp
            shapes.rectLine(px - dx * 0.72f, py - dy * 0.72f, px + dx * 0.72f, py + dy * 0.72f, sz * 0.82f)
        }
    }

    private fun drawMuzzlePool(shapes: ShapeRenderer, sx: Float, sy: Float) {
        for (i in muzzlePool.indices) {
            val fx = muzzlePool[i]
            if (!fx.active) continue
            val t = (fx.age / fx.duration).coerceIn(0f, 1f)
            val alpha = 1f - t
            val r = fx.radius * (0.72f + 0.50f * t)
            val cx = fx.x + sx
            val cy = fx.y + sy
            val dir = fx.dir

            // Directional outer flame spikes
            tintTemp.set(colMuzzleOuter.r, colMuzzleOuter.g, colMuzzleOuter.b, colMuzzleOuter.a * alpha)
            shapes.color = tintTemp
            if (dir != 0f) {
                val baseAngle = if (fx.angledUp) (if (dir > 0f) 0.78f else MathUtils.PI - 0.78f) else (if (dir > 0f) 0f else MathUtils.PI)
                for (s in -1..1) {
                    val a = baseAngle + s * 0.42f
                    val len = r * (if (s == 0) 1.75f else 1.25f)
                    val tipX = cx + cos(a) * len
                    val tipY = cy + sin(a) * len
                    val perpX = -sin(a) * (r * 0.36f)
                    val perpY = cos(a) * (r * 0.36f)
                    shapes.triangle(cx + perpX, cy + perpY, cx - perpX, cy - perpY, tipX, tipY)
                }
            } else {
                // Impact starburst
                for (s in 0 until 5) {
                    val a = s * (MathUtils.PI2 / 5f) + 0.3f
                    val tipX = cx + cos(a) * (r * 1.45f)
                    val tipY = cy + sin(a) * (r * 1.45f)
                    val perpX = -sin(a) * (r * 0.32f)
                    val perpY = cos(a) * (r * 0.32f)
                    shapes.triangle(cx + perpX, cy + perpY, cx - perpX, cy - perpY, tipX, tipY)
                }
            }
            shapes.circle(cx + dir * r * 0.22f, cy, r * 0.85f, 10)
            tintTemp.set(colMuzzleCore.r, colMuzzleCore.g, colMuzzleCore.b, colMuzzleCore.a * alpha)
            shapes.color = tintTemp
            shapes.circle(cx + dir * r * 0.14f, cy, r * 0.50f, 8)
        }
    }

    private fun drawRepairPool(shapes: ShapeRenderer, sx: Float, sy: Float) {
        for (i in repairPool.indices) {
            val fx = repairPool[i]
            if (!fx.active) continue
            val t = (fx.age / fx.duration).coerceIn(0f, 1f)
            tintTemp.set(colRepairGreen.r, colRepairGreen.g, colRepairGreen.b, (1f - t) * 0.95f)
            shapes.color = tintTemp
            val cx = fx.x + sx
            val cy = fx.y + sy
            shapes.rect(cx - 5f, cy - 1.6f, 10f, 3.2f)
            shapes.rect(cx - 1.6f, cy - 5f, 3.2f, 10f)
        }
    }

    private fun drawSalvoHoldHalos(
        shapes: ShapeRenderer,
        fort: FortState,
        hints: BastionRenderHints,
        sx: Float,
        sy: Float,
    ) {
        if (fort.salvoSyncHoldTimer <= 0f) return
        val pulse = if (hints.reducedMotion) 1f else 0.78f + 0.22f * sin(hints.animTime * 18f)
        tintTemp.set(colSalvoHalo.r, colSalvoHalo.g, colSalvoHalo.b, colSalvoHalo.a * pulse)
        shapes.color = tintTemp
        for (i in fort.slots.indices) {
            val slot = fort.slots[i]
            if (!slot.holdingForSalvo) continue
            val p = slot.placement
            drawRing(shapes, p.centerX + sx, p.centerY + sy, 28f + 4f * pulse, 3.2f, 18)
        }
    }

    private fun drawSelectionHighlights(
        shapes: ShapeRenderer,
        state: BastionMatchState,
        hints: BastionRenderHints,
        sx: Float,
        sy: Float,
    ) {
        val sel = hints.selectedPlayerSlot
        if (sel in state.playerFort.slots.indices) {
            val p = state.playerFort.slots[sel].placement
            shapes.color = colSelectFill
            shapes.rect(p.x + sx, p.y + sy, p.width, p.height)
            shapes.color = colSelectGlow
            drawRectOutline(shapes, p.x - 1f + sx, p.y - 1f + sy, p.width + 2f, p.height + 2f, 2.8f)
        }
        val enemyHl = hints.highlightedEnemyTarget
        if (enemyHl == TargetIndices.CORE_REACTOR) {
            val c = state.rivalFort.core
            shapes.color = colEnemyLock
            drawRectOutline(shapes, c.x - 2f + sx, c.y - 2f + sy, c.width + 4f, c.height + 4f, 3.0f)
        } else if (enemyHl in state.rivalFort.slots.indices) {
            val p = state.rivalFort.slots[enemyHl].placement
            shapes.color = colEnemyLock
            drawRectOutline(shapes, p.x - 2f + sx, p.y - 2f + sy, p.width + 4f, p.height + 4f, 2.8f)
        }
    }

    private fun drawFortBars(shapes: ShapeRenderer, fort: FortState, sx: Float, sy: Float) {
        // Core Reactor HP bar aligned cleanly beneath Core (never clips waving faction pennant)
        val c = fort.core
        drawHpBar(shapes, c.x + 4f + sx, c.y - 8f + sy, c.width - 8f, 6.5f, c.hpRatio)

        // Slot HP + build/reload bars
        for (i in fort.slots.indices) {
            val slot = fort.slots[i]
            if (slot.state == SlotState.EMPTY || slot.state == SlotState.DESTROYED) continue
            val p = slot.placement
            val bx = p.x + 5f + sx
            val bw = p.width - 10f
            val by = p.y - 8f + sy
            drawHpBar(shapes, bx, by, bw, 5f, slot.hpRatio)

            if (slot.state == SlotState.BUILDING) {
                drawProgressBar(shapes, bx, by + 6f, bw, 3.5f, slot.buildProgress, colBuildFill)
            } else if (slot.upgrading) {
                drawProgressBar(shapes, bx, by + 6f, bw, 3.5f, slot.upgradeProgress, colBuildFill)
            } else if (slot.isOperationalWeapon) {
                val reloadTotal = if (slot.moduleType == ModuleType.LIGHT_MORTAR) {
                    Tuning.MORTAR_RELOAD_SECONDS
                } else {
                    Tuning.CANNON_RELOAD_SECONDS
                }
                val ratio = (1f - slot.reloadTimer / reloadTotal).coerceIn(0f, 1f)
                drawProgressBar(shapes, bx, by + 6f, bw, 3f, ratio, colReloadFill)
            }
        }
    }

    private fun drawHpBar(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        ratio: Float,
    ) {
        shapes.color = colHpBg
        shapes.rect(x - 1f, y - 1f, w + 2f, h + 2f)
        shapes.color = when {
            ratio > 0.55f -> colHpGreen
            ratio > 0.25f -> colHpAmber
            else -> colHpRed
        }
        shapes.rect(x, y, w * ratio.coerceIn(0f, 1f), h)
    }

    private fun drawProgressBar(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        ratio: Float,
        fill: Color,
    ) {
        shapes.color = colHpBg
        shapes.rect(x, y, w, h)
        shapes.color = fill
        shapes.rect(x, y, w * ratio.coerceIn(0f, 1f), h)
    }

    private fun drawRectOutline(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        thickness: Float,
    ) {
        shapes.rect(x, y, w, thickness)
        shapes.rect(x, y + h - thickness, w, thickness)
        shapes.rect(x, y, thickness, h)
        shapes.rect(x + w - thickness, y, thickness, h)
    }

    private fun drawRing(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        radius: Float,
        thickness: Float,
        segments: Int,
    ) {
        val step = MathUtils.PI2 / segments.toFloat()
        var a0 = 0f
        var x0 = cx + cos(a0) * radius
        var y0 = cy + sin(a0) * radius
        for (i in 1..segments) {
            val a1 = i * step
            val x1 = cx + cos(a1) * radius
            val y1 = cy + sin(a1) * radius
            shapes.rectLine(x0, y0, x1, y1, thickness)
            x0 = x1
            y0 = y1
        }
    }

    /**
     * Zero-allocation mirror of `BastionBallistics.solveArcInto` + dotted arc sampler, including
     * Chapter 2 wind curvature for high-arc Mortars while keeping Direct Cannons flat.
     */
    private fun computeArcSamples(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        highArc: Boolean,
        windForce: Float,
        outX: FloatArray,
        outY: FloatArray,
        count: Int,
        animOffset: Float,
    ) {
        val dx = toX - fromX
        val dy = toY - fromY
        val absDx = abs(dx).coerceAtLeast(1f)
        val spanRatio = (absDx / Tuning.REFERENCE_VALLEY_SPAN).coerceIn(0.4f, 1.8f)

        val clampedWind = if (windForce.isFinite()) {
            windForce.coerceIn(-Tuning.MAX_WIND_FORCE, Tuning.MAX_WIND_FORCE)
        } else {
            0f
        }
        val windAccelX = if (highArc && clampedWind != 0f) {
            clampedWind * Tuning.WIND_MORTAR_ACCEL_SCALE
        } else {
            0f
        }

        var flightTime = if (highArc) {
            val baseT = (Tuning.MORTAR_FLIGHT_SECONDS * spanRatio.toDouble().pow(0.35).toFloat())
                .coerceIn(Tuning.MORTAR_MIN_FLIGHT_SECONDS, Tuning.MORTAR_MAX_FLIGHT_SECONDS)
            if (clampedWind != 0f) {
                val dirSign = if (dx >= 0f) 1f else -1f
                val tailwind = clampedWind * dirSign
                val windTimeScale = 1f - tailwind * Tuning.WIND_MORTAR_FLIGHT_TIME_SCALE
                (baseT * windTimeScale).coerceIn(
                    Tuning.MORTAR_MIN_FLIGHT_SECONDS * 0.85f,
                    Tuning.MORTAR_MAX_FLIGHT_SECONDS * 1.15f,
                )
            } else {
                baseT
            }
        } else {
            (Tuning.CANNON_FLIGHT_SECONDS * spanRatio.toDouble().pow(0.65).toFloat())
                .coerceIn(Tuning.CANNON_MIN_FLIGHT_SECONDS, Tuning.CANNON_MAX_FLIGHT_SECONDS)
        }
        val g = Tuning.GRAVITY
        var vy = dy / flightTime + 0.5f * g * flightTime
        if (highArc && vy > 0f) {
            val apex = fromY + (vy * vy) / (2f * g)
            if (apex > MAX_MORTAR_APEX_Y) {
                val allowedRise = (MAX_MORTAR_APEX_Y - fromY).coerceAtLeast(48f)
                val maxVy = sqrt(2f * g * allowedRise)
                val disc = (maxVy * maxVy - 2f * g * dy).coerceAtLeast(0f)
                flightTime = ((maxVy + sqrt(disc)) / g).coerceIn(1.75f, flightTime)
                vy = dy / flightTime + 0.5f * g * flightTime
            }
        }
        val vx = if (windAccelX != 0f) {
            (dx - 0.5f * windAccelX * flightTime * flightTime) / flightTime
        } else {
            dx / flightTime
        }
        val fracShift = animOffset - animOffset.toInt().toFloat()
        for (i in 0 until count) {
            val u = ((i.toFloat() + fracShift) / count.toFloat()).coerceIn(0f, 1f)
            val t = flightTime * u
            outX[i] = fromX + vx * t + 0.5f * windAccelX * t * t
            outY[i] = fromY + vy * t - 0.5f * g * t * t
        }
    }

    private fun spawnFlak(x: Float, y: Float, size: Float) {
        val fx = nextSlot(flakPool)
        fx.active = true
        fx.x = x
        fx.y = y
        fx.size = size
        fx.age = 0f
        fx.duration = 0.42f
    }

    private fun spawnFlakRing(x: Float, y: Float, maxRadius: Float) {
        val fx = nextSlot(flakRingPool)
        fx.active = true
        fx.x = x
        fx.y = y
        fx.maxRadius = maxRadius
        fx.age = 0f
        fx.duration = 0.26f
    }

    private fun spawnRivet(x: Float, y: Float, size: Float, duration: Float) {
        val fx = nextSlot(rivetPool)
        fx.active = true
        fx.x = x
        fx.y = y
        fx.size = size
        fx.age = 0f
        fx.duration = duration
    }

    private fun spawnRivetBurst(x: Float, y: Float, count: Int, speedScale: Float) {
        for (i in 0 until count) {
            val p = nextSlot(rivetParticlePool)
            val angle = nextFxFloat(0.25f, MathUtils.PI - 0.25f)
            val speed = nextFxFloat(85f, 195f) * speedScale
            p.active = true
            p.x = x + nextFxFloat(-8f, 8f)
            p.y = y + nextFxFloat(-6f, 6f)
            p.vx = cos(angle) * speed
            p.vy = sin(angle) * speed + 35f
            p.angle = nextFxFloat(0f, MathUtils.PI2)
            p.spin = nextFxFloat(-10f, 10f)
            p.size = nextFxFloat(2.4f, 4.2f)
            p.age = 0f
            p.duration = nextFxFloat(0.45f, 0.78f)
        }
    }

    private fun spawnSmokeBurst(x: Float, y: Float, count: Int, baseRadius: Float, spreadSpeed: Float) {
        for (i in 0 until count) {
            val p = nextSlot(smokeParticlePool)
            val angle = nextFxFloat(0f, MathUtils.PI2)
            val speed = nextFxFloat(0.35f, 1.0f) * spreadSpeed
            p.active = true
            p.x = x + nextFxFloat(-6f, 6f)
            p.y = y + nextFxFloat(-4f, 6f)
            p.vx = cos(angle) * speed
            p.vy = abs(sin(angle)) * speed * 0.75f + 14f
            p.radius = baseRadius * nextFxFloat(0.75f, 1.25f)
            p.age = 0f
            p.duration = nextFxFloat(0.38f, 0.68f)
        }
    }

    private fun spawnMuzzle(x: Float, y: Float, dir: Float, radius: Float, duration: Float, angledUp: Boolean = false) {
        val fx = nextSlot(muzzlePool)
        fx.active = true
        fx.x = x
        fx.y = y
        fx.dir = dir
        fx.radius = radius
        fx.angledUp = angledUp
        fx.age = 0f
        fx.duration = duration
    }

    private fun nextFxFloat(min: Float, max: Float): Float {
        fxSeed = fxSeed * 1664525 + 1013904223
        val frac = ((fxSeed ushr 8) and 0xFFFFFF) / 16777216f
        return min + (max - min) * frac
    }

    private fun spawnRipple(side: Side, x: Float, y: Float, broken: Boolean) {
        val fx = nextSlot(ripplePool)
        fx.active = true
        fx.side = side
        fx.x = x
        fx.y = y
        fx.broken = broken
        fx.age = 0f
        fx.duration = if (broken) 0.48f else 0.28f
    }

    private fun spawnRepair(x: Float, y: Float) {
        val fx = nextSlot(repairPool)
        fx.active = true
        fx.x = x
        fx.y = y
        fx.age = 0f
        fx.duration = 0.55f
    }

    private fun <T : PooledFx> nextSlot(pool: Array<T>): T {
        var oldest = pool[0]
        for (i in pool.indices) {
            val candidate = pool[i]
            if (!candidate.active) return candidate
            if (candidate.age > oldest.age) oldest = candidate
        }
        return oldest
    }

    private fun enableAlphaBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun rgb(hex: Int): Color = Color(
        ((hex shr 16) and 0xFF) / 255f,
        ((hex shr 8) and 0xFF) / 255f,
        (hex and 0xFF) / 255f,
        1f,
    )

    private sealed class PooledFx {
        var active: Boolean = false
        var x: Float = 0f
        var y: Float = 0f
        var age: Float = 0f
        var duration: Float = 0.4f
    }

    private class PuffFx : PooledFx() {
        var size: Float = 48f
    }

    private class FlakRingFx : PooledFx() {
        var maxRadius: Float = 44f
    }

    private class StripFx : PooledFx() {
        var size: Float = 56f
    }

    private class RivetParticle : PooledFx() {
        var vx: Float = 0f
        var vy: Float = 0f
        var angle: Float = 0f
        var spin: Float = 0f
        var size: Float = 3f
    }

    private class SmokeParticle : PooledFx() {
        var vx: Float = 0f
        var vy: Float = 0f
        var radius: Float = 10f
    }

    private class MuzzleFx : PooledFx() {
        var dir: Float = 1f
        var radius: Float = 16f
        var angledUp: Boolean = false
    }

    private class RippleFx : PooledFx() {
        var side: Side = Side.PLAYER
        var broken: Boolean = false
    }

    private class SparkFx : PooledFx()

    companion object {
        private const val MAX_FLAK_FX = 16
        private const val MAX_RIVET_FX = 24
        private const val MAX_RIVET_PARTICLES = 48
        private const val MAX_SMOKE_PARTICLES = 36
        private const val MAX_MUZZLE_FX = 16
        private const val MAX_RIPPLE_FX = 12
        private const val MAX_REPAIR_FX = 16
        private const val ARC_DOT_COUNT = 16
        private const val MAX_MORTAR_APEX_Y = 472f
        private const val WIND_STREAK_COUNT = 16
        private const val EMBER_COUNT = 18
    }
}
