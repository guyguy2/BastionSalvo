package com.happypuppy.bastionsalvo

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.Preferences
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.bastionsalvo.audio.BastionAudioController
import com.happypuppy.bastionsalvo.data.GameRepository
import com.happypuppy.bastionsalvo.input.BastionInputController
import com.happypuppy.bastionsalvo.input.BastionUiAction
import com.happypuppy.bastionsalvo.render.BastionRenderHints
import com.happypuppy.bastionsalvo.render.BastionSprites
import com.happypuppy.bastionsalvo.render.BastionWorldRenderer
import com.happypuppy.bastionsalvo.sim.BastionEngine
import com.happypuppy.bastionsalvo.sim.BastionMatchState
import com.happypuppy.bastionsalvo.sim.BastionSaveData
import com.happypuppy.bastionsalvo.sim.CampaignCatalog
import com.happypuppy.bastionsalvo.sim.ChapterTheme
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.GamePhase
import com.happypuppy.bastionsalvo.sim.MatchMode
import com.happypuppy.bastionsalvo.sim.Side
import com.happypuppy.bastionsalvo.sim.SimAudioEvent
import com.happypuppy.bastionsalvo.sim.SimSpeed
import com.happypuppy.bastionsalvo.sim.Tuning
import com.happypuppy.bastionsalvo.sim.VfxEvent
import com.happypuppy.bastionsalvo.ui.ActiveOverlay
import com.happypuppy.bastionsalvo.ui.BastionHudAndModals
import com.happypuppy.bastionsalvo.ui.BastionTypography
import com.happypuppy.bastionsalvo.ui.CelebrationCue
import com.happypuppy.bastionsalvo.ui.StartupSplashController

/**
 * libGDX `Preferences`-backed [PreferencesStore] implementation.
 */
class GdxPreferencesStore(
    prefsName: String = PREFS_NAME,
) : PreferencesStore {
    private val prefs: Preferences = Gdx.app.getPreferences(prefsName)

    override fun getString(key: String, default: String): String =
        prefs.getString(key, default) ?: default

    override fun putString(key: String, value: String) {
        prefs.putString(key, value)
    }

    override fun flush() {
        prefs.flush()
    }

    companion object {
        const val PREFS_NAME = "bastion_salvo_prefs"
    }
}

/**
 * libGDX 1.14.2 entry point for Bastion Salvo.
 *
 * Wires the pure-Kotlin simulation (`BastionEngine`), 16-bit Toy-Box sprite holder
 * (`BastionSprites`), zero-allocation diorama renderer (`BastionWorldRenderer`),
 * cooldown-throttled audio controller (`BastionAudioController`), 3-tier icon HUD & modals
 * (`BastionHudAndModals`), multi-touch input controller (`BastionInputController`),
 * ~1.1s tap-to-skip studio splash (`StartupSplashController`), and local persistence
 * (`GameRepository`).
 */
class BastionSalvoGdxGame(
    private val bridge: PlatformBridge = PlatformBridge(),
    private val storeFactory: () -> PreferencesStore = { GdxPreferencesStore() },
) : ApplicationAdapter() {

    private lateinit var viewport: ExtendViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private var fontScaleFactor: Float = BastionTypography.ARCADE_FONT_SCALE_FACTOR

    private lateinit var sprites: BastionSprites
    private lateinit var worldRenderer: BastionWorldRenderer
    private lateinit var audioController: BastionAudioController
    private lateinit var hud: BastionHudAndModals
    private lateinit var repository: GameRepository
    private lateinit var save: BastionSaveData

    private val engine = BastionEngine(seed = 2026L)
    private val showcaseEngine = BastionEngine(seed = 4048L)
    private val inputController = BastionInputController()
    private val splash = StartupSplashController()
    private val renderHints = BastionRenderHints()
    private val touchPoint = Vector2()
    private val audioEventsBuffer = ArrayList<SimAudioEvent>(32)
    private val audioSidesBuffer = ArrayList<Side>(32)
    private val audioXsBuffer = FloatArray(BastionMatchState.AUDIO_EVENT_CAPACITY)
    private val vfxEventsBuffer = ArrayList<VfxEvent>(32)
    private val celebrationCuesBuffer = ArrayList<CelebrationCue>(4)
    private val safeInsetsPxBuffer = FloatArray(4)

    // Pre-allocated primitive safe insets in virtual world units (zero per-frame allocations).
    private var safeTopWorld = 0f
    private var safeBottomWorld = 0f
    private var safeLeftWorld = 0f
    private var safeRightWorld = 0f

    private var notifiedFirstFrame = false
    private var lifecyclePaused = false
    private var matchEndRecorded = false
    private var matchSeedCounter = 1001L
    private var systemReducedMotion = false
    private var visualHitstopTimer = 0f
    private var preMuteSfxEnabled = true
    private var preMuteMusicEnabled = true

    /**
     * Thread-safe snapshot consulted by `AndroidLauncher`'s API 33+ `OnBackInvokedCallback`.
     */
    @Volatile
    var shouldInterceptSystemBack: Boolean = true
        private set

    override fun create() {
        viewport = ExtendViewport(Tuning.VIRTUAL_WIDTH, Tuning.VIRTUAL_HEIGHT)
        batch = SpriteBatch()
        shapes = ShapeRenderer()

        val fontFile = Gdx.files.internal("fonts/arcade_ui.fnt")
        if (fontFile.exists()) {
            font = BitmapFont(fontFile).apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setUseIntegerPositions(false)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = BastionTypography.ARCADE_FONT_SCALE_FACTOR
        } else {
            font = BitmapFont().apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = BastionTypography.FALLBACK_FONT_SCALE_FACTOR
        }

        repository = GameRepository(storeFactory())
        save = repository.load()
        systemReducedMotion = bridge.systemReducedMotionProvider()

        sprites = BastionSprites()
        worldRenderer = BastionWorldRenderer(sprites)
        audioController = BastionAudioController(bridge.hapticDriver).apply {
            applySettings(save.settings)
        }
        hud = BastionHudAndModals(sprites, fontScaleFactor, bridge)

        syncRenderHintsFromSettings()
        startShowcaseDuel()
        engine.setPhase(GamePhase.TITLE)

        val defaultUnlocked = CommanderId.entries[save.unlockedCommanderIndex.coerceIn(0, CommanderId.entries.size - 1)]
        inputController.uiState.selectedCommander = defaultUnlocked
        inputController.uiState.syncCampaignSelection(save)
        updateBackInterceptionFlag()

        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = createInputProcessor()
    }

    /**
     * Invoked on the GL thread from `AndroidLauncher` (API 33+ predictive back or hardware Back).
     */
    fun handleSystemBack() {
        val actions = inputController.onBackPressed(engine, splash)
        handleActions(actions)
        updateBackInterceptionFlag()
    }

    private fun updateBackInterceptionFlag() {
        shouldInterceptSystemBack = splash.isActive ||
            inputController.uiState.overlay != ActiveOverlay.NONE ||
            engine.state.phase != GamePhase.TITLE
    }

    private fun createInputProcessor(): InputAdapter = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            viewport.unproject(touchPoint.set(screenX.toFloat(), screenY.toFloat()))
            refreshSafeInsetsWorld()
            val actions = inputController.onTouchDown(
                pointerId = pointer,
                worldX = touchPoint.x,
                worldY = touchPoint.y,
                worldW = viewport.worldWidth,
                worldH = viewport.worldHeight,
                safeTop = safeTopWorld,
                safeBottom = safeBottomWorld,
                safeLeft = safeLeftWorld,
                safeRight = safeRightWorld,
                engine = engine,
                save = save,
                splash = splash,
            )
            handleActions(actions)
            updateBackInterceptionFlag()
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            viewport.unproject(touchPoint.set(screenX.toFloat(), screenY.toFloat()))
            return inputController.onTouchDragged(pointer, touchPoint.x, touchPoint.y, engine, splash)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            viewport.unproject(touchPoint.set(screenX.toFloat(), screenY.toFloat()))
            val actions = inputController.onTouchUp(pointer, touchPoint.x, touchPoint.y, engine, splash)
            handleActions(actions)
            updateBackInterceptionFlag()
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                val actions = inputController.onBackPressed(engine, splash)
                handleActions(actions)
                updateBackInterceptionFlag()
                return true
            }
            if (splash.isActive && (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE)) {
                splash.skip()
                audioController.playUiClick()
                updateBackInterceptionFlag()
                return true
            }
            return false
        }
    }

    private fun handleActions(actions: List<BastionUiAction>) {
        for (i in actions.indices) {
            when (val action = actions[i]) {
                BastionUiAction.PlayUiClick -> audioController.playUiClick()
                BastionUiAction.TargetLockedFeedback -> audioController.playUiClick()
                // Engine commands emit domain SFX (`MODULE_BUILD_START`, `MODULE_SCRAPPED`) directly.
                BastionUiAction.BuildFeedback,
                BastionUiAction.ScrapFeedback,
                -> Unit

                is BastionUiAction.StartMatch -> startPlayerMatch(action.commander)

                is BastionUiAction.StartCampaignLevel -> startCampaignMatch(action.levelCode)

                BastionUiAction.OpenStageMap -> {
                    inputController.uiState.clearSelection()
                    inputController.uiState.clearMatchJuice()
                    inputController.uiState.syncCampaignSelection(save)
                    inputController.resetTransientInput()
                    engine.setPhase(GamePhase.STAGE_MAP)
                }

                BastionUiAction.OpenRivalSelect -> {
                    inputController.uiState.clearSelection()
                    inputController.uiState.clearMatchJuice()
                    inputController.resetTransientInput()
                    engine.setPhase(GamePhase.RIVAL_SELECT)
                }

                BastionUiAction.RetryMatch -> {
                    val code = engine.state.campaignLevelCode
                    if (engine.state.matchMode == MatchMode.CAMPAIGN && code != null) {
                        startCampaignMatch(code)
                    } else {
                        startPlayerMatch(engine.state.rivalCommander)
                    }
                }

                BastionUiAction.ReturnToTitle -> {
                    inputController.uiState.clearSelection()
                    inputController.uiState.clearMatchJuice()
                    inputController.resetTransientInput()
                    inputController.uiState.overlay = ActiveOverlay.NONE
                    engine.setPhase(GamePhase.TITLE)
                }

                BastionUiAction.ToggleMute -> {
                    val currentlyMuted = !save.settings.sfxEnabled && !save.settings.musicEnabled
                    save = repository.updateSettings { s ->
                        if (currentlyMuted) {
                            val restoreSfx = preMuteSfxEnabled || !preMuteMusicEnabled
                            val restoreMusic = preMuteMusicEnabled || !preMuteSfxEnabled
                            s.copy(sfxEnabled = restoreSfx, musicEnabled = restoreMusic)
                        } else {
                            preMuteSfxEnabled = s.sfxEnabled
                            preMuteMusicEnabled = s.musicEnabled
                            s.copy(sfxEnabled = false, musicEnabled = false)
                        }
                    }
                    audioController.applySettings(save.settings)
                }

                is BastionUiAction.UpdateSettings -> {
                    save = repository.updateSettings(action.transform)
                    audioController.applySettings(save.settings)
                    syncRenderHintsFromSettings()
                }

                BastionUiAction.ResetProgress -> {
                    save = repository.resetProgress()
                    inputController.uiState.selectedCommander = CommanderId.CADET
                    inputController.uiState.syncCampaignSelection(save)
                }

                BastionUiAction.OpenRateApp -> bridge.onRateApp()
                BastionUiAction.OpenPrivacyPolicy -> bridge.onOpenPrivacyPolicy()
                BastionUiAction.ExitApp -> bridge.onExitApp()
            }
        }
    }

    private fun startPlayerMatch(commander: CommanderId) {
        matchSeedCounter++
        matchEndRecorded = false
        visualHitstopTimer = 0f
        inputController.uiState.clearSelection()
        inputController.uiState.clearMatchJuice()
        inputController.uiState.overlay = ActiveOverlay.NONE
        inputController.resetTransientInput()
        worldRenderer.resetEffects()
        engine.startMatch(
            rivalCommander = commander,
            seed = matchSeedCounter * 7919L,
            playerAiCommander = null,
            initialSpeed = save.settings.defaultSimSpeed,
        )
        updateBackInterceptionFlag()
    }

    private fun startCampaignMatch(levelCode: String) {
        matchSeedCounter++
        matchEndRecorded = false
        visualHitstopTimer = 0f
        inputController.uiState.clearSelection()
        inputController.uiState.clearMatchJuice()
        inputController.uiState.overlay = ActiveOverlay.NONE
        inputController.resetTransientInput()
        worldRenderer.resetEffects()
        val level = CampaignCatalog.levelByCode(levelCode)
        engine.startCampaignLevel(
            level = level,
            seed = matchSeedCounter * 7919L,
            playerAiCommander = null,
            initialSpeed = save.settings.defaultSimSpeed,
        )
        inputController.uiState.stageIntro.show(level)
        updateBackInterceptionFlag()
    }

    private fun startShowcaseDuel() {
        worldRenderer.resetEffects()
        showcaseEngine.startMatch(
            rivalCommander = CommanderId.SHELL_RUSHER,
            seed = 4048L + showcaseEngine.state.tickCount,
            playerAiCommander = CommanderId.FLAK_ACE,
            initialSpeed = SimSpeed.NORMAL_1X,
        )
    }

    private fun syncRenderHintsFromSettings() {
        renderHints.reducedMotion = save.settings.reducedMotion || systemReducedMotion
        renderHints.showTargetArcs = save.settings.showTargetArcs
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
    }

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime.coerceIn(0f, Tuning.MAX_DT)
        val reducedMotion = save.settings.reducedMotion || systemReducedMotion
        renderHints.reducedMotion = reducedMotion

        if (!lifecyclePaused) {
            splash.step(rawDt, reducedMotion)
            inputController.uiState.tick(rawDt)
            renderHints.animTime += rawDt
            updateBackInterceptionFlag()

            val isMenuShowcase = engine.state.phase == GamePhase.TITLE ||
                engine.state.phase == GamePhase.STAGE_MAP ||
                engine.state.phase == GamePhase.RIVAL_SELECT
            val modalBlocking = inputController.uiState.overlay != ActiveOverlay.NONE || splash.isActive

            if (isMenuShowcase) {
                if (engine.state.phase == GamePhase.STAGE_MAP) {
                    val previewChapter = inputController.uiState.selectedChapter
                    showcaseEngine.state.chapterTheme = previewChapter
                    showcaseEngine.state.windForce = if (previewChapter == ChapterTheme.WINDY_RIDGE) 0.55f else 0f
                } else {
                    showcaseEngine.state.chapterTheme = ChapterTheme.SUNLIT_MEADOW
                    showcaseEngine.state.windForce = 0f
                }
                showcaseEngine.update(rawDt)
                if (showcaseEngine.state.phase == GamePhase.VICTORY || showcaseEngine.state.phase == GamePhase.DEFEAT) {
                    startShowcaseDuel()
                }
                showcaseEngine.drainVfxEvents(vfxEventsBuffer)
                if (vfxEventsBuffer.size > 0) {
                    worldRenderer.ingestVfxEvents(vfxEventsBuffer, reducedMotion)
                    vfxEventsBuffer.clear()
                }
                // Drain showcase audio events silently so menus stay calm until match begins.
                showcaseEngine.state.clearAudioEvents()
                worldRenderer.update(rawDt, reducedMotion)
            } else {
                // Crisp 45ms tactile hitstop freeze on module/Core destruction (strictly gated on !reducedMotion).
                if (reducedMotion) {
                    visualHitstopTimer = 0f
                }
                if (visualHitstopTimer > 0f) {
                    visualHitstopTimer = (visualHitstopTimer - rawDt).coerceAtLeast(0f)
                } else {
                    if (!modalBlocking) {
                        engine.update(rawDt)
                        if (engine.state.phase == GamePhase.PLAYING) {
                            inputController.uiState.stageIntro.step(rawDt, reducedMotion)
                        }
                    }

                    if (!reducedMotion && engine.state.hitstopTimer > 0f) {
                        visualHitstopTimer = engine.state.hitstopTimer
                        engine.state.hitstopTimer = 0f
                    }

                    // Record match outcome once on transition to VICTORY or DEFEAT.
                    val phase = engine.state.phase
                    if (!matchEndRecorded && (phase == GamePhase.VICTORY || phase == GamePhase.DEFEAT)) {
                        matchEndRecorded = true
                        inputController.uiState.stageIntro.dismiss()
                        inputController.resetTransientInput()
                        val won = phase == GamePhase.VICTORY
                        val campaignCode = engine.state.campaignLevelCode
                        val prevUnlockedIdx = save.campaignUnlockedLevelIndex
                        val prevCleared = campaignCode != null && (save.campaignStars[campaignCode] ?: 0) > 0
                        val unlockCallout = if (won && engine.state.matchMode == MatchMode.CAMPAIGN && campaignCode != null) {
                            CampaignCatalog.unlockCalloutForWin(campaignCode, prevUnlockedIdx, prevCleared)
                        } else {
                            null
                        }
                        inputController.uiState.unlockCallout = unlockCallout

                        val earnedStars = if (won) {
                            if (engine.state.matchMode == MatchMode.CAMPAIGN && campaignCode != null) {
                                CampaignCatalog.evaluateStars(
                                    won = true,
                                    coreHpRatio = engine.state.playerFort.core.hpRatio,
                                    elapsedSeconds = engine.state.elapsedSeconds,
                                    parTimeSeconds = engine.state.parTimeSeconds,
                                )
                            } else {
                                GameRepository.computeStars(engine.state.elapsedSeconds)
                            }
                        } else {
                            0
                        }
                        inputController.uiState.celebration.begin(
                            stars = earnedStars,
                            hasUnlockBanner = unlockCallout != null,
                            reducedMotion = reducedMotion,
                        )

                        save = if (engine.state.matchMode == MatchMode.CAMPAIGN && campaignCode != null) {
                            repository.recordCampaignResult(
                                levelCode = campaignCode,
                                won = won,
                                coreHpRatio = engine.state.playerFort.core.hpRatio,
                                durationSeconds = engine.state.elapsedSeconds,
                            )
                        } else {
                            repository.recordMatchResult(
                                commander = engine.state.rivalCommander,
                                won = won,
                                durationSeconds = engine.state.elapsedSeconds,
                            )
                        }
                    }

                    if (phase == GamePhase.VICTORY || phase == GamePhase.DEFEAT) {
                        inputController.uiState.celebration.step(rawDt, reducedMotion)
                        val cueCount = inputController.uiState.celebration.drainCues(celebrationCuesBuffer)
                        if (cueCount > 0) {
                            for (i in 0 until cueCount) {
                                audioController.playCelebrationCue(celebrationCuesBuffer[i])
                            }
                            celebrationCuesBuffer.clear()
                        }
                    }

                    val cueCount = engine.drainAudioCues(audioEventsBuffer, audioSidesBuffer, audioXsBuffer)
                    if (cueCount > 0) {
                        audioController.onCues(audioEventsBuffer, audioSidesBuffer, audioXsBuffer, cueCount)
                        audioEventsBuffer.clear()
                        audioSidesBuffer.clear()
                    }

                    engine.drainVfxEvents(vfxEventsBuffer)
                    if (vfxEventsBuffer.size > 0) {
                        worldRenderer.ingestVfxEvents(vfxEventsBuffer, reducedMotion)
                        vfxEventsBuffer.clear()
                    }

                    worldRenderer.update(rawDt, reducedMotion)
                }
            }

            audioController.updateMusic(if (splash.isActive) GamePhase.TITLE else engine.state.phase, rawDt)
        }

        // Sync live selection / drag hints into renderer.
        val isPlaying = engine.state.phase == GamePhase.PLAYING && !splash.isActive && inputController.uiState.overlay == ActiveOverlay.NONE
        renderHints.selectedPlayerSlot = if (isPlaying) inputController.uiState.selectedPlayerSlot else -1
        renderHints.highlightedEnemyTarget = if (isPlaying && inputController.dragState.isDraggingArc) {
            inputController.dragState.hoveredEnemyTarget
        } else {
            BastionRenderHints.NO_HIGHLIGHT
        }
        renderHints.isDraggingTarget = isPlaying && inputController.dragState.isDraggingArc
        renderHints.dragFromX = inputController.dragState.startX
        renderHints.dragFromY = inputController.dragState.startY
        renderHints.dragToX = inputController.dragState.currentX
        renderHints.dragToY = inputController.dragState.currentY

        val worldState = if (engine.state.phase == GamePhase.TITLE ||
            engine.state.phase == GamePhase.STAGE_MAP ||
            engine.state.phase == GamePhase.RIVAL_SELECT
        ) {
            showcaseEngine.state
        } else {
            engine.state
        }
        val clearHex = worldState.chapterTheme.skyTopHex
        Gdx.gl.glClearColor(
            ((clearHex shr 16) and 0xFF) / 255f,
            ((clearHex shr 8) and 0xFF) / 255f,
            (clearHex and 0xFF) / 255f,
            1f,
        )
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        viewport.apply()
        if (!splash.isActive || splash.isRevealingUnderlying) {
            worldRenderer.render(viewport, batch, shapes, worldState, renderHints)
        }

        val worldW = viewport.worldWidth
        val worldH = viewport.worldHeight
        val leftX = viewport.camera.position.x - worldW * 0.5f
        val bottomY = viewport.camera.position.y - worldH * 0.5f
        refreshSafeInsetsWorld()

        batch.projectionMatrix = viewport.camera.combined
        shapes.projectionMatrix = viewport.camera.combined
        hud.render(
            leftX = leftX,
            bottomY = bottomY,
            worldW = worldW,
            worldH = worldH,
            safeTop = safeTopWorld,
            safeBottom = safeBottomWorld,
            safeLeft = safeLeftWorld,
            safeRight = safeRightWorld,
            batch = batch,
            shapes = shapes,
            font = font,
            state = engine.state,
            save = save,
            uiState = inputController.uiState,
            splash = splash,
        )

        if (!notifiedFirstFrame) {
            notifiedFirstFrame = true
            bridge.onFirstFrameRendered()
        }
    }

    override fun pause() {
        lifecyclePaused = true
        visualHitstopTimer = 0f
        inputController.resetTransientInput()
        if (engine.state.phase == GamePhase.PLAYING) {
            engine.pause()
        }
        updateBackInterceptionFlag()
        if (::audioController.isInitialized) {
            audioController.onPause()
        }
    }

    override fun resume() {
        lifecyclePaused = false
        systemReducedMotion = bridge.systemReducedMotionProvider()
        if (::save.isInitialized) {
            syncRenderHintsFromSettings()
        }
        if (::audioController.isInitialized) {
            audioController.onResume()
        }
    }

    override fun dispose() {
        Gdx.input?.inputProcessor = null
        if (::audioController.isInitialized) audioController.dispose()
        if (::sprites.isInitialized) sprites.dispose()
        if (::font.isInitialized) font.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
    }

    private fun refreshSafeInsetsWorld() {
        val screenW = Gdx.graphics.width.toFloat().coerceAtLeast(1f)
        val screenH = Gdx.graphics.height.toFloat().coerceAtLeast(1f)
        val scaleX = viewport.worldWidth / screenW
        val scaleY = viewport.worldHeight / screenH
        val reader = bridge.safeInsetsPxReader
        if (reader != null) {
            reader(safeInsetsPxBuffer)
            safeTopWorld = (safeInsetsPxBuffer[0] * scaleY).coerceIn(0f, 72f)
            safeBottomWorld = (safeInsetsPxBuffer[1] * scaleY).coerceIn(0f, 72f)
            safeLeftWorld = (safeInsetsPxBuffer[2] * scaleX).coerceIn(0f, 84f)
            safeRightWorld = (safeInsetsPxBuffer[3] * scaleX).coerceIn(0f, 84f)
        } else {
            val (topPx, bottomPx) = bridge.safeInsetsPxProvider()
            val (leftPx, rightPx) = bridge.safeHorizontalInsetsPxProvider()
            safeTopWorld = (topPx * scaleY).coerceIn(0f, 72f)
            safeBottomWorld = (bottomPx * scaleY).coerceIn(0f, 72f)
            safeLeftWorld = (leftPx * scaleX).coerceIn(0f, 84f)
            safeRightWorld = (rightPx * scaleX).coerceIn(0f, 84f)
        }
    }
}
