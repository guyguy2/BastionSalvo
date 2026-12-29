package com.happypuppy.bastionsalvo.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.bastionsalvo.PlatformBridge
import com.happypuppy.bastionsalvo.render.BastionSprites
import com.happypuppy.bastionsalvo.sim.BastionMatchState
import com.happypuppy.bastionsalvo.sim.BastionSaveData
import com.happypuppy.bastionsalvo.sim.CampaignCatalog
import com.happypuppy.bastionsalvo.sim.ChapterTheme
import com.happypuppy.bastionsalvo.sim.CommanderCatalog
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.FortSlot
import com.happypuppy.bastionsalvo.sim.GamePhase
import com.happypuppy.bastionsalvo.sim.MatchMode
import com.happypuppy.bastionsalvo.sim.ModuleType
import com.happypuppy.bastionsalvo.sim.Side
import com.happypuppy.bastionsalvo.sim.SimSpeed
import com.happypuppy.bastionsalvo.sim.SlotState
import com.happypuppy.bastionsalvo.sim.Tuning
import com.happypuppy.bastionsalvo.sim.UnlockCallout
import com.happypuppy.bastionsalvo.sim.UnlockCalloutKind
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

enum class ActiveOverlay {
    NONE,
    SETTINGS,
    ABOUT,
    HELP,
    CONFIRM_RESET,
    CONFIRM_MAIN_MENU,
    CONFIRM_SCRAP,
}

/**
 * Reusable UI state passed into [BastionHudAndModals] and updated by `BastionInputController`.
 */
class BastionUiState {
    var overlay: ActiveOverlay = ActiveOverlay.NONE
    var selectedCommander: CommanderId = CommanderId.CADET
    var selectedChapter: ChapterTheme = ChapterTheme.SUNLIT_MEADOW
    var selectedLevelCode: String = "1-1"
    var selectedPlayerSlot: Int = -1
    var pendingBuildModule: ModuleType? = null
    var targetingFromSlot: Int = -1
    var showSlotPopover: Boolean = false
    var scrapConfirmSlot: Int = -1
    var toastMessage: String = ""
    var toastTimer: Float = 0f
    var unlockCallout: UnlockCallout? = null
    val stageIntro: StageIntroBannerController = StageIntroBannerController()
    val celebration: VictoryCelebrationController = VictoryCelebrationController()

    fun syncCampaignSelection(save: BastionSaveData) {
        val nextIdx = save.campaignUnlockedLevelIndex.coerceIn(0, Tuning.CAMPAIGN_TOTAL_LEVELS - 1)
        val nextLevel = CampaignCatalog.levelByIndex(nextIdx)
        selectedChapter = nextLevel.chapter
        selectedLevelCode = nextLevel.code
    }

    fun showToast(message: String, durationSeconds: Float = 1.9f) {
        toastMessage = message
        toastTimer = durationSeconds
    }

    fun clearSelection() {
        selectedPlayerSlot = -1
        pendingBuildModule = null
        targetingFromSlot = -1
        showSlotPopover = false
    }

    fun clearMatchJuice() {
        stageIntro.dismiss()
        celebration.reset()
        unlockCallout = null
    }

    fun tick(dt: Float) {
        if (!dt.isFinite() || dt <= 0f) return
        if (toastTimer > 0f) {
            toastTimer = (toastTimer - dt).coerceAtLeast(0f)
            if (toastTimer == 0f) toastMessage = ""
        }
    }
}

/**
 * Zero-allocation Toy-Box Brass & Timber HUD, tray, popover, studio splash, and Option A modals
 * for Bastion Salvo.
 */
class BastionHudAndModals(
    private val sprites: BastionSprites,
    private val fontScaleFactor: Float,
    private val bridge: PlatformBridge,
) {
    private val layout = GlyphLayout()
    private val colTemp = Color(1f, 1f, 1f, 1f)
    private val colTemp2 = Color(1f, 1f, 1f, 1f)
    private val colSalvoBg = Color(0.24f, 0.16f, 0.44f, 1f)
    private val colPatchBg = Color(0.11f, 0.42f, 0.32f, 1f)
    private val colCooldownMask = Color(0.05f, 0.08f, 0.15f, 0.72f)
    private val colDisabledBg = Color(0.10f, 0.13f, 0.20f, 1f)
    private val colBandage = Color(0.95f, 0.86f, 0.65f, 1f)
    private val colHealGreen = Color(0.24f, 0.88f, 0.48f, 1f)
    private val colOverdriveBorder = Color(0.98f, 0.62f, 0.14f, 1f)
    private val colTacticalPauseBg = Color(0.12f, 0.22f, 0.38f, 0.94f)
    private val colToastBg = Color(0.08f, 0.11f, 0.20f, 0.94f)
    private val colStarGold = Color(0.98f, 0.78f, 0.20f, 1f)
    private val colStarHollow = Color(0.32f, 0.40f, 0.56f, 1f)
    private val colSplashScrim = Color(0xDC / 255f, 0xEA / 255f, 0xF5 / 255f, 1f)
    private val colCrestCadet = Color(0.24f, 0.50f, 0.36f, 1f)
    private val colCrestRusher = Color(0.76f, 0.25f, 0.25f, 1f)
    private val colCrestTurtle = Color(0.27f, 0.38f, 0.54f, 1f)
    private val colCrestFlak = Color(0.18f, 0.47f, 0.62f, 1f)
    private val colCrestEco = Color(0.56f, 0.38f, 0.16f, 1f)
    private val colCrestMarshal = Color(0.46f, 0.18f, 0.34f, 1f)
    private val colChapterMeadow = Color(0.31f, 0.56f, 0.35f, 1f)
    private val colChapterRidge = Color(0.23f, 0.51f, 0.65f, 1f)
    private val colChapterFoundry = Color(0.78f, 0.42f, 0.17f, 1f)
    private val colWindPillBg = Color(0.10f, 0.22f, 0.34f, 0.96f)
    private val colUnlockBg = Color(0.18f, 0.23f, 0.11f, 0.96f)
    private val colUnlockChapterBg = Color(0.12f, 0.22f, 0.34f, 0.96f)
    private val colStarSparkleGold = Color(1.0f, 0.90f, 0.40f, 1f)
    private val colStarSparkleWhite = Color(1.0f, 0.98f, 0.90f, 1f)
    private val colBarTrack = Color(0.08f, 0.11f, 0.20f, 1f)

    // Cached formatted numeric & modal strings to avoid per-frame allocations in steady states.
    private var lastMunitionsInt = -1
    private var munitionsText = "0"
    private var lastPowerInt = -1
    private var powerText = "0"
    private var lastTimerSec = -1
    private var timerText = "00:00"
    private var lastWindPercent = -999
    private var windPercentText = ""
    private var lastSalvoCdInt = -1
    private var salvoCdText = ""
    private var lastPatchCdInt = -1
    private var patchCdText = ""

    private var lastTitleUnlockedIdx = -1
    private var lastTitleStars = -1
    private var titleStatsText = ""

    private var lastStageMapStars = -1
    private var stageMapStarsText = "0 / 54"
    private val lastChapterStars = IntArray(ChapterTheme.entries.size) { -1 }
    private val chapterStarsTexts = Array(ChapterTheme.entries.size) { "0/18" }
    private val lastStageBestSec = IntArray(Tuning.CAMPAIGN_TOTAL_LEVELS) { -2 }
    private val stageSubTexts = Array(Tuning.CAMPAIGN_TOTAL_LEVELS) { "" }

    private var lastPauseCommander: CommanderId? = null
    private var lastPauseLevelCode: String? = null
    private var lastPauseTimerSec = -1
    private var pauseSubtitleText = ""

    private var lastMatchOverCommander: CommanderId? = null
    private var lastMatchOverLevelCode: String? = null
    private var lastMatchOverVictory = false
    private var lastMatchOverBest = -2
    private var lastMatchOverElapsed = -1
    private var matchOverSubtitleText = ""
    private var matchOverTimeText = "00:00"
    private var lastMatchOverDmg = -1
    private var matchOverDmgText = "0"
    private var lastMatchOverIntercepts = -1
    private var matchOverInterceptsText = "0"
    private var lastMatchOverBlocks = -1
    private var matchOverBlocksText = "0"
    private var lastMatchOverHpPct = -1
    private var matchOverHpPctText = "0%"
    private var lastMatchOverTimeVsParElapsed = -1
    private var lastMatchOverParSec = -1
    private var matchOverTimeVsParText = "00:00 / PAR 00:00"
    private var matchOverCompactStatsText = "DMG 0  |  FLAK 0  |  BLK 0"
    private var lastMatchOverCompactDmg = -1
    private var lastMatchOverCompactInt = -1
    private var lastMatchOverCompactBlk = -1
    private var lastIntroCode = ""
    private var lastIntroName = ""
    private var introHeaderText = ""

    private var lastRivalInfoCommander: CommanderId? = null
    private var lastRivalInfoUnlocked = false
    private var rivalInfoText = ""
    private val lastRivalBestSec = IntArray(CommanderId.entries.size) { -2 }
    private val lastRivalUnlocked = BooleanArray(CommanderId.entries.size)
    private val rivalCardSubTexts = Array(CommanderId.entries.size) { "READY" }

    // Cached layout geometry instances recomputed only when viewport or safe insets change.
    private var layoutW = -1f
    private var layoutH = -1f
    private var layoutSTop = -1f
    private var layoutSBot = -1f
    private var layoutSLeft = -1f
    private var layoutSRight = -1f
    private var cachedTopHud: BastionUiLayout.TopHudGeometry? = null
    private var cachedTitle: BastionUiLayout.TitleGeometry? = null
    private var cachedStageMap: BastionUiLayout.StageMapGeometry? = null
    private var cachedRivalSelect: BastionUiLayout.RivalSelectGeometry? = null
    private var cachedPause: BastionUiLayout.PauseGeometry? = null
    private var cachedMatchOver: BastionUiLayout.MatchOverGeometry? = null
    private var matchOverHasNextCache = true
    private var matchOverHasUnlockCache = false
    private var matchOverFinaleCache = false
    private var cachedSettings: BastionUiLayout.SettingsGeometry? = null
    private var cachedAbout: BastionUiLayout.AboutGeometry? = null
    private var cachedHelp: BastionUiLayout.HelpGeometry? = null
    private var cachedConfirm: BastionUiLayout.ConfirmGeometry? = null

    private var cachedTray: BastionUiLayout.ProgressiveBottomTrayGeometry? = null
    private var trayModMask: Int = -1
    private var traySalvoFlag: Boolean = false
    private var trayPatchFlag: Boolean = false

    private var cachedPopover: BastionUiLayout.SlotPopoverGeometry? = null
    private var popAnchorX = Float.NaN
    private var popAnchorY = Float.NaN
    private var popIsWeapon = false
    private var popTier2Unlocked = true

    private val versionLabel = "v${bridge.appVersionName} (${bridge.appVersionCode})"

    private fun ensureLayoutCache(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
    ) {
        if (worldW == layoutW && worldH == layoutH &&
            safeTop == layoutSTop && safeBottom == layoutSBot &&
            safeLeft == layoutSLeft && safeRight == layoutSRight
        ) {
            return
        }
        layoutW = worldW
        layoutH = worldH
        layoutSTop = safeTop
        layoutSBot = safeBottom
        layoutSLeft = safeLeft
        layoutSRight = safeRight
        cachedTopHud = null
        cachedTray = null
        cachedTitle = null
        cachedStageMap = null
        cachedRivalSelect = null
        cachedPause = null
        cachedMatchOver = null
        cachedSettings = null
        cachedAbout = null
        cachedHelp = null
        cachedConfirm = null
        cachedPopover = null
    }

    private fun topHudGeometry(w: Float, h: Float, sTop: Float, sLeft: Float, sRight: Float): BastionUiLayout.TopHudGeometry =
        cachedTopHud ?: BastionUiLayout.topHud(w, h, sTop, sLeft, sRight).also { cachedTopHud = it }

    private fun progressiveTrayGeometry(
        w: Float,
        sBot: Float,
        sLeft: Float,
        sRight: Float,
        state: BastionMatchState,
    ): BastionUiLayout.ProgressiveBottomTrayGeometry {
        var mask = 0
        for (i in BastionUiLayout.MODULE_ORDER.indices) {
            if (BastionUiLayout.MODULE_ORDER[i] in state.playerUnlockedModules) {
                mask = mask or (1 shl i)
            }
        }
        val salvo = state.salvoSyncUnlocked
        val patch = state.emergencyPatchUnlocked
        val cur = cachedTray
        if (cur != null && mask == trayModMask && salvo == traySalvoFlag && patch == trayPatchFlag) {
            return cur
        }
        trayModMask = mask
        traySalvoFlag = salvo
        trayPatchFlag = patch
        return BastionUiLayout.progressiveBottomTray(
            worldW = w,
            safeBottom = sBot,
            safeLeft = sLeft,
            safeRight = sRight,
            unlockedModules = state.playerUnlockedModules,
            salvoUnlocked = salvo,
            patchUnlocked = patch,
        ).also { cachedTray = it }
    }

    private fun titleGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.TitleGeometry =
        cachedTitle ?: BastionUiLayout.title(w, h, sTop, sBot, sLeft, sRight).also { cachedTitle = it }

    private fun stageMapGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.StageMapGeometry =
        cachedStageMap ?: BastionUiLayout.stageMap(w, h, sTop, sBot, sLeft, sRight).also { cachedStageMap = it }

    private fun rivalSelectGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.RivalSelectGeometry =
        cachedRivalSelect ?: BastionUiLayout.rivalSelect(w, h, sTop, sBot, sLeft, sRight).also { cachedRivalSelect = it }

    private fun pauseGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.PauseGeometry =
        cachedPause ?: BastionUiLayout.pause(w, h, sTop, sBot, sLeft, sRight).also { cachedPause = it }

    private fun matchOverGeometry(
        w: Float,
        h: Float,
        sTop: Float,
        sBot: Float,
        sLeft: Float,
        sRight: Float,
        hasNext: Boolean,
        hasUnlockBanner: Boolean,
        isCampaignVictoryFinale: Boolean,
    ): BastionUiLayout.MatchOverGeometry {
        val cur = cachedMatchOver
        if (cur != null &&
            hasNext == matchOverHasNextCache &&
            hasUnlockBanner == matchOverHasUnlockCache &&
            isCampaignVictoryFinale == matchOverFinaleCache
        ) {
            return cur
        }
        matchOverHasNextCache = hasNext
        matchOverHasUnlockCache = hasUnlockBanner
        matchOverFinaleCache = isCampaignVictoryFinale
        return BastionUiLayout.matchOver(
            w, h, sTop, sBot, sLeft, sRight,
            hasNext = hasNext,
            hasUnlockBanner = hasUnlockBanner,
            isCampaignVictoryFinale = isCampaignVictoryFinale,
        ).also { cachedMatchOver = it }
    }

    private fun settingsGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.SettingsGeometry =
        cachedSettings ?: BastionUiLayout.settings(w, h, sTop, sBot, sLeft, sRight).also { cachedSettings = it }

    private fun aboutGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.AboutGeometry =
        cachedAbout ?: BastionUiLayout.about(w, h, sTop, sBot, sLeft, sRight).also { cachedAbout = it }

    private fun helpGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.HelpGeometry =
        cachedHelp ?: BastionUiLayout.help(w, h, sTop, sBot, sLeft, sRight).also { cachedHelp = it }

    private fun confirmGeometry(w: Float, h: Float, sTop: Float, sBot: Float, sLeft: Float, sRight: Float): BastionUiLayout.ConfirmGeometry =
        cachedConfirm ?: BastionUiLayout.confirm(w, h, sTop, sBot, sLeft, sRight).also { cachedConfirm = it }

    private fun popoverGeometry(
        anchorX: Float,
        anchorY: Float,
        isWeapon: Boolean,
        tier2Unlocked: Boolean,
        w: Float,
        h: Float,
        sTop: Float,
        sBot: Float,
        sLeft: Float,
        sRight: Float,
    ): BastionUiLayout.SlotPopoverGeometry {
        val cur = cachedPopover
        if (cur != null && anchorX == popAnchorX && anchorY == popAnchorY &&
            isWeapon == popIsWeapon && tier2Unlocked == popTier2Unlocked
        ) {
            return cur
        }
        popAnchorX = anchorX
        popAnchorY = anchorY
        popIsWeapon = isWeapon
        popTier2Unlocked = tier2Unlocked
        return BastionUiLayout.slotActionPopover(
            anchorX, anchorY, isWeapon, w, h, sTop, sBot, sLeft, sRight, tier2Unlocked = tier2Unlocked,
        ).also {
            cachedPopover = it
        }
    }

    fun isBlockingModalOpen(phase: GamePhase, uiState: BastionUiState): Boolean =
        uiState.overlay != ActiveOverlay.NONE || phase != GamePhase.PLAYING

    fun render(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        state: BastionMatchState,
        save: BastionSaveData,
        uiState: BastionUiState,
        splash: StartupSplashController,
    ) {
        val fullW = worldW
        val fullH = worldH
        ensureLayoutCache(fullW, fullH, safeTop, safeBottom, safeLeft, safeRight)

        // Skip drawing underlying HUD/title while the opaque studio splash covers 100% of the screen.
        if (splash.isActive && !splash.isRevealingUnderlying) {
            renderStudioSplash(leftX, bottomY, fullW, fullH, batch, shapes, font, splash)
            return
        }

        when (state.phase) {
            GamePhase.PLAYING, GamePhase.PAUSED, GamePhase.VICTORY, GamePhase.DEFEAT -> {
                renderGameplayHud(
                    leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                    batch, shapes, font, state, save, uiState,
                )
            }
            GamePhase.TITLE, GamePhase.STAGE_MAP, GamePhase.RIVAL_SELECT -> Unit
        }

        // Phase overlays
        when (state.phase) {
            GamePhase.TITLE -> {
                if (uiState.overlay == ActiveOverlay.NONE) {
                    renderTitleOverlay(
                        fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                        batch, shapes, font, save,
                    )
                }
            }
            GamePhase.STAGE_MAP -> {
                if (uiState.overlay == ActiveOverlay.NONE) {
                    renderStageMapModal(
                        leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                        batch, shapes, font, save, uiState,
                    )
                }
            }
            GamePhase.RIVAL_SELECT -> {
                if (uiState.overlay == ActiveOverlay.NONE) {
                    renderRivalSelectModal(
                        leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                        batch, shapes, font, save, uiState,
                    )
                }
            }
            GamePhase.PAUSED -> {
                if (uiState.overlay == ActiveOverlay.NONE) {
                    renderPauseModal(
                        leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                        batch, shapes, font, state,
                    )
                }
            }
            GamePhase.VICTORY, GamePhase.DEFEAT -> {
                if (uiState.overlay == ActiveOverlay.NONE) {
                    renderMatchOverModal(
                        leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                        batch, shapes, font, state, save, uiState,
                    )
                }
            }
            GamePhase.PLAYING -> Unit
        }

        // Top-level modals (Settings / About / Help / Confirm)
        when (uiState.overlay) {
            ActiveOverlay.NONE -> Unit
            ActiveOverlay.SETTINGS -> renderSettingsModal(
                leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                batch, shapes, font, save,
            )
            ActiveOverlay.ABOUT -> renderAboutModal(
                leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                batch, shapes, font,
            )
            ActiveOverlay.HELP -> renderHelpModal(
                leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                batch, shapes, font,
            )
            ActiveOverlay.CONFIRM_RESET -> renderConfirmModal(
                leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                batch, shapes, font,
                title = "RESET PROGRESS?",
                body = "Clears stars, best times, and unlocks. Settings stay saved.",
                confirmLabel = "RESET",
                confirmDanger = true,
            )
            ActiveOverlay.CONFIRM_MAIN_MENU -> renderConfirmModal(
                leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                batch, shapes, font,
                title = "LEAVE SKIRMISH?",
                body = "Current match progress will be lost.",
                confirmLabel = "LEAVE",
                confirmDanger = true,
            )
            ActiveOverlay.CONFIRM_SCRAP -> renderConfirmModal(
                leftX, bottomY, fullW, fullH, safeTop, safeBottom, safeLeft, safeRight,
                batch, shapes, font,
                title = "SCRAP BAY?",
                body = "Refunds 50% Munitions and Power and clears this slot.",
                confirmLabel = "SCRAP",
                confirmDanger = true,
            )
        }

        // Studio intro splash overlay (blocks everything beneath until finished or tapped)
        if (splash.isActive) {
            renderStudioSplash(leftX, bottomY, fullW, fullH, batch, shapes, font, splash)
        }
    }

    private fun renderGameplayHud(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        state: BastionMatchState,
        save: BastionSaveData,
        uiState: BastionUiState,
    ) {
        val top = topHudGeometry(worldW, worldH, safeTop, safeLeft, safeRight)
        val tray = progressiveTrayGeometry(worldW, safeBottom, safeLeft, safeRight, state)
        val fort = state.playerFort
        val isMuted = !save.settings.sfxEnabled && !save.settings.musicEnabled
        val showWindPill = abs(state.windForce) >= 0.05f && top.windPill.w >= 72f

        updateCachedHudStrings(state)

        // --- 1. Slate-navy Top Bar & Bottom Tray Shapes ---
        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Top bar background + brass bottom trim
        shapes.color = BastionUiPalette.HUD_BG
        shapes.rect(leftX, top.barY, worldW, top.barH + safeTop + 2f)
        shapes.color = BastionUiPalette.INK
        shapes.rect(leftX, top.barY - 2f, worldW, 2f)
        shapes.color = BastionUiPalette.BORDER_BRASS
        shapes.rect(leftX, top.barY, worldW, 2.5f)

        // Resource pills (Munitions, Power)
        BastionUiPrimitives.drawBorderedRect(
            shapes, top.munitionsPill.x, top.munitionsPill.y, top.munitionsPill.w, top.munitionsPill.h,
            10f, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 1.5f,
        )
        BastionIcons.drawMunitionsShell(
            shapes, top.munitionsPill.x + 22f, top.munitionsPill.centerY,
            BastionUiPalette.BORDER_BRASS, BastionUiPalette.ACCENT_AMBER, 0.95f,
        )

        BastionUiPrimitives.drawBorderedRect(
            shapes, top.powerPill.x, top.powerPill.y, top.powerPill.w, top.powerPill.h,
            10f, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 1.5f,
        )
        BastionIcons.drawPowerBolt(
            shapes, top.powerPill.x + 22f, top.powerPill.centerY,
            BastionUiPalette.ACCENT_AMBER, 0.95f,
        )

        // Center Timer Pill (amber brass highlight in Overdrive)
        val timerBorder = if (state.overdriveActive) colOverdriveBorder else BastionUiPalette.BORDER_BRASS
        BastionUiPrimitives.drawBorderedRect(
            shapes, top.timerPill.x, top.timerPill.y, top.timerPill.w, top.timerPill.h,
            12f, BastionUiPalette.HUD_BG_SOLID, timerBorder, 2.4f,
        )

        // Compact non-interactive Wind direction & strength pill (Chapter 2 Windy Ridge)
        if (showWindPill) {
            BastionUiPrimitives.drawBorderedRect(
                shapes, top.windPill.x, top.windPill.y, top.windPill.w, top.windPill.h,
                11f, colWindPillBg, BastionUiPalette.ACCENT_PRIMARY, 1.8f,
            )
            BastionIcons.drawWindChevrons(
                shapes, top.windPill.x + 28f, top.windPill.centerY,
                state.windForce, BastionUiPalette.ACCENT_PRIMARY, 0.90f,
            )
        }

        // Right Tier-1 Icon Buttons: Speed, Pause, Mute, Help, Settings
        val speedFill = when (state.simSpeed) {
            SimSpeed.PAUSED -> BastionUiPalette.ACTION_PRIMARY_BG
            SimSpeed.NORMAL_1X -> BastionUiPalette.HUD_ELEVATED
            SimSpeed.FAST_2X -> BastionUiPalette.ACTION_SECONDARY_BG
        }
        val speedBorder = if (state.simSpeed == SimSpeed.PAUSED) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.BORDER_SUBTLE
        val speedIconColor = if (state.simSpeed == SimSpeed.PAUSED) BastionUiPalette.TEXT_ON_BRASS else BastionUiPalette.TEXT_PRIMARY
        BastionUiPrimitives.drawButton(shapes, top.speedBtn, speedFill, speedBorder, 10f, 1.8f)
        BastionIcons.drawSpeedState(shapes, top.speedBtn.centerX, top.speedBtn.centerY, state.simSpeed, speedIconColor, 0.92f)

        BastionUiPrimitives.drawButton(shapes, top.pauseBtn, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 10f, 1.8f)
        BastionIcons.drawPauseBars(shapes, top.pauseBtn.centerX, top.pauseBtn.centerY, BastionUiPalette.TEXT_PRIMARY, 0.88f)

        BastionUiPrimitives.drawButton(
            shapes, top.muteBtn,
            if (isMuted) BastionUiPalette.ACTION_DANGER_BG else BastionUiPalette.HUD_ELEVATED,
            BastionUiPalette.BORDER_SUBTLE, 10f, 1.8f,
        )
        BastionIcons.drawSpeaker(shapes, top.muteBtn.centerX, top.muteBtn.centerY, BastionUiPalette.TEXT_PRIMARY, isMuted, 0.92f)

        BastionUiPrimitives.drawButton(shapes, top.helpBtn, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 10f, 1.8f)
        BastionIcons.drawHelpBadge(shapes, top.helpBtn.centerX, top.helpBtn.centerY, BastionUiPalette.TEXT_PRIMARY, BastionUiPalette.HUD_ELEVATED, 0.88f)

        BastionUiPrimitives.drawButton(shapes, top.settingsBtn, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 10f, 1.8f)
        BastionIcons.drawSettingsGear(shapes, top.settingsBtn.centerX, top.settingsBtn.centerY, BastionUiPalette.TEXT_PRIMARY, BastionUiPalette.HUD_ELEVATED, 0.88f)

        // Active Tactical Pause banner below timer pill
        if (state.phase == GamePhase.PLAYING && state.simSpeed == SimSpeed.PAUSED) {
            val bw = 196f
            val bh = 28f
            val bx = worldW * 0.5f - bw * 0.5f
            val by = top.barY - bh - 6f
            BastionUiPrimitives.drawBorderedRect(shapes, bx, by, bw, bh, 14f, colTacticalPauseBg, BastionUiPalette.BORDER_BRASS, 2f)
            BastionIcons.drawPauseBars(shapes, bx + 20f, by + bh * 0.5f, BastionUiPalette.ACCENT_AMBER, 0.52f)
        }

        // Brief toast / target hint chip (only when active)
        if (uiState.toastMessage.isNotEmpty() || uiState.targetingFromSlot >= 0) {
            val bannerY = top.barY - (if (state.simSpeed == SimSpeed.PAUSED) 66f else 34f)
            val tw = 310f
            val th = 28f
            val tx = worldW * 0.5f - tw * 0.5f
            BastionUiPrimitives.drawBorderedRect(shapes, tx, bannerY, tw, th, 14f, colToastBg, BastionUiPalette.ACCENT_PRIMARY, 1.5f)
        }

        // --- Bottom Brass & Timber Build Tray ---
        shapes.color = BastionUiPalette.HUD_BG
        shapes.rect(leftX, bottomY - 2f, worldW, tray.trayY - bottomY + tray.trayH + 2f)
        shapes.color = BastionUiPalette.TIMBER
        shapes.rect(leftX, tray.trayY + tray.trayH - 4f, worldW, 5f)
        shapes.color = BastionUiPalette.INK
        shapes.rect(leftX, tray.trayY + tray.trayH + 1f, worldW, 2f)

        // Vertical brass divider separating modules from tactical abilities (only when both visible)
        tray.dividerX?.let { divX ->
            shapes.color = BastionUiPalette.BORDER_BRASS
            shapes.rect(divX - 1f, tray.trayY + 12f, 2f, tray.trayH - 24f)
        }

        // Unlocked Module Pill backgrounds (Ch 1 progressive gating hides unavailable pills)
        for (i in tray.visibleModules.indices) {
            val type = tray.visibleModules[i]
            val rect = tray.moduleRects[i]
            val affordable = fort.munitions >= type.munitionsCost && fort.power >= type.powerCost
            val isPending = uiState.pendingBuildModule == type
            val fill = if (affordable) BastionUiPalette.PILL_CREAM else BastionUiPalette.PILL_CREAM_DIM
            val border = when {
                isPending -> BastionUiPalette.ACCENT_PRIMARY
                affordable -> BastionUiPalette.BORDER_BRASS
                else -> BastionUiPalette.BORDER_SUBTLE
            }
            BastionUiPrimitives.drawBorderedRect(shapes, rect.x, rect.y, rect.w, rect.h, 11f, fill, border, if (isPending) 3.0f else 2.2f)
            val hasPower = type.powerCost > 0
            val munIconX = if (hasPower) rect.centerX - 31f else rect.centerX - 16f
            BastionIcons.drawMunitionsShell(
                shapes,
                munIconX,
                rect.y + 12.5f,
                if (affordable) BastionUiPalette.BORDER_BRASS else BastionUiPalette.TEXT_MUTED,
                if (affordable) BastionUiPalette.TIMBER else BastionUiPalette.TEXT_MUTED,
                0.50f,
            )
            if (hasPower) {
                val hasEnoughPower = fort.power >= type.powerCost
                BastionIcons.drawPowerBolt(
                    shapes,
                    rect.centerX + 8f,
                    rect.y + 12.5f,
                    if (hasEnoughPower) BastionUiPalette.ACCENT_AMBER else BastionUiPalette.ACCENT_DANGER,
                    0.48f,
                )
            }
        }

        // Salvo Sync circular-emblem command button (unlocked on 1-6+ / Skirmish)
        val salvoReady = fort.salvoSyncCooldown <= 0f && fort.readyWeaponCount() > 0
        var salvoDiscX = 0f
        var salvoDiscY = 0f
        tray.salvoBtn?.let { sBtn ->
            val salvoBorder = if (salvoReady) BastionUiPalette.BORDER_BRASS else BastionUiPalette.BORDER_SUBTLE
            BastionUiPrimitives.drawBorderedRect(
                shapes, sBtn.x, sBtn.y, sBtn.w, sBtn.h,
                14f, BastionUiPalette.PILL_CREAM, salvoBorder, if (salvoReady) 2.5f else 1.8f,
            )
            salvoDiscX = sBtn.centerX
            salvoDiscY = sBtn.y + 46f
            shapes.color = BastionUiPalette.INK
            shapes.circle(salvoDiscX, salvoDiscY, 22f, 20)
            shapes.color = if (salvoReady) colSalvoBg else colDisabledBg
            shapes.circle(salvoDiscX, salvoDiscY, 19.5f, 20)
            BastionIcons.drawSalvoBurst(
                shapes, salvoDiscX, salvoDiscY,
                if (salvoReady) BastionUiPalette.BORDER_BRASS else BastionUiPalette.TEXT_MUTED,
                if (salvoReady) BastionUiPalette.ACCENT_AMBER else BastionUiPalette.TEXT_MUTED,
                0.88f,
            )
            if (fort.salvoSyncCooldown > 0f) {
                shapes.color = colCooldownMask
                shapes.circle(salvoDiscX, salvoDiscY, 19.5f, 20)
            }
        }

        // Emergency Patch circular-emblem command button (unlocked on 1-5+ / Skirmish)
        val patchReady = fort.emergencyPatchCooldown <= 0f
        var patchDiscX = 0f
        var patchDiscY = 0f
        tray.patchBtn?.let { pBtn ->
            val patchBorder = if (patchReady) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.BORDER_SUBTLE
            BastionUiPrimitives.drawBorderedRect(
                shapes, pBtn.x, pBtn.y, pBtn.w, pBtn.h,
                14f, BastionUiPalette.PILL_CREAM, patchBorder, if (patchReady) 2.5f else 1.8f,
            )
            patchDiscX = pBtn.centerX
            patchDiscY = pBtn.y + 46f
            shapes.color = BastionUiPalette.INK
            shapes.circle(patchDiscX, patchDiscY, 22f, 20)
            shapes.color = if (patchReady) colPatchBg else colDisabledBg
            shapes.circle(patchDiscX, patchDiscY, 19.5f, 20)
            BastionIcons.drawBandagePatch(
                shapes, patchDiscX, patchDiscY,
                if (patchReady) colBandage else BastionUiPalette.TEXT_MUTED,
                if (patchReady) colHealGreen else BastionUiPalette.BORDER_SUBTLE,
                BastionUiPalette.INK,
                0.88f,
            )
            if (fort.emergencyPatchCooldown > 0f) {
                shapes.color = colCooldownMask
                shapes.circle(patchDiscX, patchDiscY, 19.5f, 20)
            }
        }

        shapes.end()

        // --- 2. Sprite Pass for Bottom Tray Module Icons ---
        batch.begin()
        for (i in tray.visibleModules.indices) {
            val type = tray.visibleModules[i]
            val rect = tray.moduleRects[i]
            val tex = sprites.moduleTexture(type)
            val affordable = fort.munitions >= type.munitionsCost && fort.power >= type.powerCost
            if (!affordable) {
                colTemp.set(0.65f, 0.65f, 0.65f, 0.85f)
                batch.color = colTemp
            } else {
                batch.color = Color.WHITE
            }
            val boxW = rect.w - 22f
            val boxH = 34f
            val scale = minOf(boxW / tex.width.toFloat(), boxH / tex.height.toFloat())
            val dw = tex.width * scale
            val dh = tex.height * scale
            batch.draw(tex, rect.centerX - dw * 0.5f, rect.y + 36f + (boxH - dh) * 0.5f, dw, dh)
        }
        batch.color = Color.WHITE

        // --- 3. Text Pass (Tabular Numerals + High-Contrast Labels) ---
        val resScale = BastionTypography.HUD_RESOURCE * fontScaleFactor
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, munitionsText,
            top.munitionsPill.x + 42f, top.munitionsPill.centerY, resScale, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, powerText,
            top.powerPill.x + 42f, top.powerPill.centerY, resScale, BastionUiPalette.TEXT_PRIMARY,
        )
        if (showWindPill) {
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, windPercentText,
                top.windPill.x + 52f, top.windPill.centerY,
                BastionTypography.ROW_LABEL * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
            )
        }
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, timerText,
            top.timerPill.centerX, top.timerPill.centerY,
            BastionTypography.HUD_TIMER * fontScaleFactor,
            if (state.overdriveActive) BastionUiPalette.ACCENT_AMBER else BastionUiPalette.TEXT_PRIMARY,
        )

        if (state.phase == GamePhase.PLAYING && state.simSpeed == SimSpeed.PAUSED) {
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "TACTICAL PAUSE",
                worldW * 0.5f + 10f, top.barY - 20f,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
            )
        }

        if (uiState.toastMessage.isNotEmpty() || uiState.targetingFromSlot >= 0) {
            val bannerY = top.barY - (if (state.simSpeed == SimSpeed.PAUSED) 52f else 20f)
            val msg = if (uiState.targetingFromSlot >= 0) "TAP ENEMY BAY TO LOCK TARGET" else uiState.toastMessage
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, msg,
                worldW * 0.5f, bannerY,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
            )
        }

        // Bottom tray labels & costs (dark slate-navy ink over cream pill >= 11:1 contrast; zero-alloc tables)
        val titleScale = BastionTypography.CARD_TITLE * fontScaleFactor
        val costScale = BastionTypography.CARD_COST * fontScaleFactor
        val compactCostScale = BastionTypography.BADGE * fontScaleFactor
        for (i in tray.visibleModules.indices) {
            val type = tray.visibleModules[i]
            val rect = tray.moduleRects[i]
            val shortName = compactTrayLabel(type)
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, shortName,
                rect.centerX, rect.y + 27f, titleScale, BastionUiPalette.TEXT_ON_LIGHT,
            )
            val ord = type.ordinal
            if (type.powerCost > 0) {
                BastionUiPrimitives.drawLeftText(
                    batch, font, layout, MODULE_COST_LABELS[ord],
                    rect.centerX - 24f, rect.y + 12f, compactCostScale, BastionUiPalette.TEXT_ON_LIGHT,
                )
                BastionUiPrimitives.drawLeftText(
                    batch, font, layout, MODULE_POWER_LABELS[ord],
                    rect.centerX + 14f, rect.y + 12f, compactCostScale, BastionUiPalette.TEXT_ON_LIGHT,
                )
            } else {
                BastionUiPrimitives.drawLeftText(
                    batch, font, layout, MODULE_COST_LABELS[ord],
                    rect.centerX - 6f, rect.y + 12f, costScale, BastionUiPalette.TEXT_ON_LIGHT,
                )
            }
        }

        tray.salvoBtn?.let { sBtn ->
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "Salvo Sync",
                sBtn.centerX, sBtn.y + 13f,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_ON_LIGHT,
            )
            if (fort.salvoSyncCooldown > 0f) {
                BastionUiPrimitives.drawCenteredText(
                    batch, font, layout, salvoCdText,
                    salvoDiscX, salvoDiscY,
                    BastionTypography.HUD_RESOURCE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
                )
            }
        }

        tray.patchBtn?.let { pBtn ->
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "Patch",
                pBtn.centerX, pBtn.y + 13f,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_ON_LIGHT,
            )
            if (fort.emergencyPatchCooldown > 0f) {
                BastionUiPrimitives.drawCenteredText(
                    batch, font, layout, patchCdText,
                    patchDiscX, patchDiscY,
                    BastionTypography.HUD_RESOURCE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
                )
            }
        }

        batch.end()

        // Contextual floating popover for selected occupied friendly slot
        if (state.phase == GamePhase.PLAYING &&
            uiState.overlay == ActiveOverlay.NONE &&
            uiState.showSlotPopover &&
            uiState.selectedPlayerSlot in fort.slots.indices
        ) {
            val slot = fort.slots[uiState.selectedPlayerSlot]
            if (slot.state == SlotState.READY || slot.state == SlotState.BUILDING) {
                renderSlotPopover(
                    slot, state, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight,
                    batch, shapes, font,
                )
            }
        }

        // Brief, non-blocking Campaign Stage Intro banner (~2.2s or dismissed on first tap)
        if (state.phase == GamePhase.PLAYING &&
            uiState.overlay == ActiveOverlay.NONE &&
            uiState.stageIntro.isActive
        ) {
            renderStageIntroBanner(worldW, worldH, safeTop, batch, shapes, font, state, uiState.stageIntro)
        }
    }

    private fun renderStageIntroBanner(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        state: BastionMatchState,
        intro: StageIntroBannerController,
    ) {
        val alpha = intro.alpha.coerceIn(0f, 1f)
        if (alpha <= 0.01f) return

        val rect = BastionUiLayout.stageIntroBanner(worldW, worldH, safeTop)
        val by = rect.y + intro.slideOffsetY
        val accentBase = chapterAccentColor(state.chapterTheme)

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Subtle dark ink drop shadow + chapter-accent rim + slate-navy pill body
        colTemp.set(BastionUiPalette.INK.r, BastionUiPalette.INK.g, BastionUiPalette.INK.b, 0.72f * alpha)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, rect.x - 3f, by - 4f, rect.w + 6f, rect.h + 7f, 16f, colTemp)

        colTemp.set(accentBase.r, accentBase.g, accentBase.b, alpha)
        if (intro.isBoss) {
            colTemp.set(BastionUiPalette.BORDER_BRASS.r, BastionUiPalette.BORDER_BRASS.g, BastionUiPalette.BORDER_BRASS.b, alpha)
        }
        BastionUiPrimitives.drawRoundedRectFilled(shapes, rect.x - 2f, by - 2f, rect.w + 4f, rect.h + 4f, 15f, colTemp)

        colTemp.set(BastionUiPalette.HUD_BG_SOLID.r, BastionUiPalette.HUD_BG_SOLID.g, BastionUiPalette.HUD_BG_SOLID.b, 0.94f * alpha)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, rect.x, by, rect.w, rect.h, 13f, colTemp)

        // Left circular emblem disc
        val discX = rect.x + 31f
        val discY = by + rect.h * 0.5f
        colTemp.set(accentBase.r, accentBase.g, accentBase.b, 0.28f * alpha)
        shapes.color = colTemp
        shapes.circle(discX, discY, 19f, 18)

        colTemp.set(BastionUiPalette.ACCENT_AMBER.r, BastionUiPalette.ACCENT_AMBER.g, BastionUiPalette.ACCENT_AMBER.b, alpha)
        when {
            intro.isBoss -> BastionIcons.drawCrown(shapes, discX, discY, colTemp, 0.90f)
            abs(intro.windForce) >= 0.05f -> {
                colTemp.set(BastionUiPalette.ACCENT_PRIMARY.r, BastionUiPalette.ACCENT_PRIMARY.g, BastionUiPalette.ACCENT_PRIMARY.b, alpha)
                BastionIcons.drawWindChevrons(shapes, discX, discY, intro.windForce, colTemp, 0.78f)
            }
            intro.hasEarlyOverdrive -> {
                colTemp2.set(colChapterFoundry.r, colChapterFoundry.g, colChapterFoundry.b, alpha)
                BastionIcons.drawFlameEmber(shapes, discX, discY, colTemp2, colTemp, 0.85f)
            }
            else -> {
                colTemp.set(colChapterMeadow.r, colChapterMeadow.g, colChapterMeadow.b, alpha)
                BastionIcons.drawMeadowLeaf(shapes, discX, discY, colTemp, 0.92f)
            }
        }
        shapes.end()

        if (intro.stageCode != lastIntroCode || intro.stageName != lastIntroName) {
            lastIntroCode = intro.stageCode
            lastIntroName = intro.stageName
            introHeaderText = "${intro.stageCode}  ${intro.stageName}"
        }

        batch.begin()
        colTemp.set(BastionUiPalette.TEXT_PRIMARY.r, BastionUiPalette.TEXT_PRIMARY.g, BastionUiPalette.TEXT_PRIMARY.b, alpha)
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, introHeaderText,
            rect.x + 60f, by + rect.h * 0.66f,
            BastionTypography.ROW_LABEL * fontScaleFactor, colTemp,
        )
        colTemp.set(BastionUiPalette.ACCENT_AMBER.r, BastionUiPalette.ACCENT_AMBER.g, BastionUiPalette.ACCENT_AMBER.b, alpha)
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, intro.callout,
            rect.x + 60f, by + rect.h * 0.30f,
            BastionTypography.BADGE * fontScaleFactor, colTemp,
        )
        batch.end()
    }

    private fun renderSlotPopover(
        slot: FortSlot,
        state: BastionMatchState,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
    ) {
        val type = slot.moduleType ?: return
        val pop = popoverGeometry(
            anchorX = slot.placement.centerX,
            anchorY = slot.placement.y + slot.placement.height,
            isWeapon = type.isWeapon,
            tier2Unlocked = state.tier2UpgradesUnlocked,
            w = worldW,
            h = worldH,
            sTop = safeTop,
            sBot = safeBottom,
            sLeft = safeLeft,
            sRight = safeRight,
        )
        val fort = state.playerFort
        val canUpgrade = state.tier2UpgradesUnlocked && slot.isReady && slot.tier < 2 && !slot.upgrading &&
            fort.munitions >= type.upgradeMunitionsCost() && fort.power >= type.upgradePowerCost()
        val isRepairPriority = fort.repairPrioritySlot == slot.index

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawBorderedRect(
            shapes, pop.card.x, pop.card.y, pop.card.w, pop.card.h,
            12f, BastionUiPalette.CARD_BG, BastionUiPalette.BORDER_BRASS, 2.2f,
        )
        // Close X
        BastionUiPrimitives.drawButton(shapes, pop.closeX, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.5f)
        BastionIcons.drawCloseX(shapes, pop.closeX.centerX, pop.closeX.centerY, BastionUiPalette.TEXT_PRIMARY, 0.78f)

        // Upgrade button (hidden on Ch 1 stages 1-1..1-5)
        pop.upgradeBtn?.let { uRect ->
            val upgFill = when {
                slot.tier >= 2 -> colDisabledBg
                canUpgrade -> BastionUiPalette.ACTION_PRIMARY_BG
                else -> BastionUiPalette.HUD_ELEVATED
            }
            BastionUiPrimitives.drawButton(shapes, uRect, upgFill, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
            BastionIcons.drawCrown(
                shapes, uRect.centerX, uRect.y + 34f,
                if (canUpgrade) BastionUiPalette.TEXT_ON_BRASS else BastionUiPalette.TEXT_SECONDARY, 0.85f,
            )
        }

        // Repair Priority button
        val repFill = if (isRepairPriority) BastionUiPalette.ACTION_SUCCESS_BG else BastionUiPalette.HUD_ELEVATED
        BastionUiPrimitives.drawButton(shapes, pop.repairPriorityBtn, repFill, if (isRepairPriority) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawWrench(shapes, pop.repairPriorityBtn.centerX, pop.repairPriorityBtn.y + 34f, BastionUiPalette.TEXT_PRIMARY, repFill, 0.85f)

        // Target button (weapons only)
        pop.targetBtn?.let { tRect ->
            BastionUiPrimitives.drawButton(shapes, tRect, BastionUiPalette.ACTION_SECONDARY_BG, BastionUiPalette.ACCENT_PRIMARY, 8f, 1.6f)
            BastionIcons.drawCrosshair(shapes, tRect.centerX, tRect.y + 34f, BastionUiPalette.TEXT_PRIMARY, BastionUiPalette.ACTION_SECONDARY_BG, 0.86f)
        }

        // Scrap button
        BastionUiPrimitives.drawButton(shapes, pop.scrapBtn, BastionUiPalette.ACTION_DANGER_BG, BastionUiPalette.ACCENT_DANGER, 8f, 1.6f)
        BastionIcons.drawScrapIcon(shapes, pop.scrapBtn.centerX, pop.scrapBtn.y + 34f, BastionUiPalette.TEXT_PRIMARY, BastionUiPalette.ACTION_DANGER_BG, 0.85f)
        shapes.end()

        batch.begin()
        val ord = type.ordinal
        val header = if (slot.tier >= 2) MODULE_TIER2_HEADERS[ord] else MODULE_TIER1_HEADERS[ord]
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, header,
            pop.card.x + 12f, pop.headerY,
            BastionTypography.ROW_LABEL * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        val labelScale = BastionTypography.BADGE * fontScaleFactor
        pop.upgradeBtn?.let { uRect ->
            val upgLabel = when {
                slot.tier >= 2 -> "MAX"
                slot.upgrading -> "UPG.."
                else -> MODULE_UPGRADE_COST_LABELS[ord]
            }
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, upgLabel,
                uRect.centerX, uRect.y + 13f, labelScale,
                if (canUpgrade) BastionUiPalette.TEXT_ON_BRASS else BastionUiPalette.TEXT_SECONDARY,
            )
        }
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, if (isRepairPriority) "PRIO ON" else "REPAIR",
            pop.repairPriorityBtn.centerX, pop.repairPriorityBtn.y + 13f, labelScale, BastionUiPalette.TEXT_PRIMARY,
        )
        pop.targetBtn?.let { tRect ->
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "TARGET",
                tRect.centerX, tRect.y + 13f, labelScale, BastionUiPalette.TEXT_PRIMARY,
            )
        }
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "SCRAP",
            pop.scrapBtn.centerX, pop.scrapBtn.y + 13f, labelScale, BastionUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderTitleOverlay(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        save: BastionSaveData,
    ) {
        val g = titleGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val isMuted = !save.settings.sfxEnabled && !save.settings.musicEnabled

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Top-right Tier-1 icon cluster (Mute, Help, Settings, About)
        BastionUiPrimitives.drawButton(shapes, g.topMute, if (isMuted) BastionUiPalette.ACTION_DANGER_BG else BastionUiPalette.HUD_BG, BastionUiPalette.BORDER_BRASS, 10f, 1.8f)
        BastionIcons.drawSpeaker(shapes, g.topMute.centerX, g.topMute.centerY, BastionUiPalette.TEXT_PRIMARY, isMuted, 0.92f)

        BastionUiPrimitives.drawButton(shapes, g.topHelp, BastionUiPalette.HUD_BG, BastionUiPalette.BORDER_BRASS, 10f, 1.8f)
        BastionIcons.drawHelpBadge(shapes, g.topHelp.centerX, g.topHelp.centerY, BastionUiPalette.TEXT_PRIMARY, BastionUiPalette.HUD_BG_SOLID, 0.88f)

        BastionUiPrimitives.drawButton(shapes, g.topSettings, BastionUiPalette.HUD_BG, BastionUiPalette.BORDER_BRASS, 10f, 1.8f)
        BastionIcons.drawSettingsGear(shapes, g.topSettings.centerX, g.topSettings.centerY, BastionUiPalette.TEXT_PRIMARY, BastionUiPalette.HUD_BG_SOLID, 0.88f)

        BastionUiPrimitives.drawButton(shapes, g.topAbout, BastionUiPalette.HUD_BG, BastionUiPalette.BORDER_BRASS, 10f, 1.8f)
        BastionIcons.drawInfoBadge(shapes, g.topAbout.centerX, g.topAbout.centerY, BastionUiPalette.TEXT_PRIMARY, BastionUiPalette.HUD_BG_SOLID, 0.88f)

        // Translucent centered slate-navy brass-trimmed title card over live valley showcase
        BastionUiPrimitives.drawRoundedRectFilled(shapes, g.bannerCard.x - 3f, g.bannerCard.y - 3f, g.bannerCard.w + 6f, g.bannerCard.h + 6f, 20f, BastionUiPalette.INK)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, g.bannerCard.x - 1.5f, g.bannerCard.y - 1.5f, g.bannerCard.w + 3f, g.bannerCard.h + 3f, 18f, BastionUiPalette.BORDER_BRASS)
        colTemp.set(BastionUiPalette.HUD_BG_SOLID.r, BastionUiPalette.HUD_BG_SOLID.g, BastionUiPalette.HUD_BG_SOLID.b, 0.90f)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, g.bannerCard.x, g.bannerCard.y, g.bannerCard.w, g.bannerCard.h, 16f, colTemp)

        // Tier-3 CTAs: PLAY and SKIRMISH
        BastionUiPrimitives.drawButton(shapes, g.playBtn, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.2f)
        BastionUiPrimitives.drawButton(shapes, g.skirmishBtn, BastionUiPalette.ACTION_SECONDARY_BG, BastionUiPalette.ACCENT_PRIMARY, 12f, 2.2f)
        shapes.end()

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "BASTION SALVO",
            g.bannerCard.centerX, g.titleY,
            BastionTypography.HERO_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "TOY-BOX FORT DUEL",
            g.bannerCard.centerX, g.subtitleY,
            BastionTypography.ROW_LABEL * fontScaleFactor, BastionUiPalette.ACCENT_AMBER,
        )
        val nextCampaignIdx = save.campaignUnlockedLevelIndex.coerceIn(0, Tuning.CAMPAIGN_TOTAL_LEVELS - 1)
        val totalCampaignStars = save.totalCampaignStars
        if (nextCampaignIdx != lastTitleUnlockedIdx || totalCampaignStars != lastTitleStars) {
            lastTitleUnlockedIdx = nextCampaignIdx
            lastTitleStars = totalCampaignStars
            val nextCode = CampaignCatalog.levelByIndex(nextCampaignIdx).code
            titleStatsText = "NEXT: $nextCode  |  STARS $totalCampaignStars/${Tuning.CAMPAIGN_MAX_STARS}"
        }
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, titleStatsText,
            g.bannerCard.centerX, g.statsY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "PLAY",
            g.playBtn.centerX, g.playBtn.centerY,
            BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "SKIRMISH",
            g.skirmishBtn.centerX, g.skirmishBtn.centerY,
            BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "OFFLINE  -  AD-FREE  -  NO DATA COLLECTED",
            g.bannerCard.centerX, g.footerY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_MUTED,
        )
        batch.end()
    }

    private fun renderStageMapModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        save: BastionSaveData,
        uiState: BastionUiState,
    ) {
        val g = stageMapGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val chapter = uiState.selectedChapter
        val chapterLevels = CampaignCatalog.levelsInChapter(chapter)
        val selectedLevel = CampaignCatalog.findByCode(uiState.selectedLevelCode) ?: chapterLevels.first()
        val selectedUnlocked = save.isCampaignLevelUnlocked(selectedLevel.levelIndex)
        val totalStars = save.totalCampaignStars
        if (totalStars != lastStageMapStars) {
            lastStageMapStars = totalStars
            stageMapStarsText = "$totalStars / ${Tuning.CAMPAIGN_MAX_STARS}"
        }

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(shapes, leftX, bottomY, worldW, worldH, g.card)

        // Back arrow, total star badge, close X
        BastionUiPrimitives.drawButton(shapes, g.backBtn, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawBackArrow(shapes, g.backBtn.centerX, g.backBtn.centerY, BastionUiPalette.TEXT_PRIMARY, 0.88f)

        BastionUiPrimitives.drawBorderedRect(
            shapes, g.starBadge.x, g.starBadge.y, g.starBadge.w, g.starBadge.h,
            12f, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_BRASS, 1.6f,
        )
        BastionIcons.drawStar(shapes, g.starBadge.x + 22f, g.starBadge.centerY, colStarGold, null, 0.78f)

        BastionUiPrimitives.drawButton(shapes, g.closeX, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawCloseX(shapes, g.closeX.centerX, g.closeX.centerY, BastionUiPalette.TEXT_PRIMARY, 0.86f)

        // 3 Chapter selector tabs
        for (i in ChapterTheme.entries.indices) {
            val ch = ChapterTheme.entries[i]
            val rect = g.chapterTabs[i]
            val chUnlocked = save.isChapterUnlocked(ch.chapterNumber)
            val isSelected = ch == chapter
            val accent = chapterAccentColor(ch)
            val fill = when {
                isSelected -> BastionUiPalette.HUD_PRESSED
                chUnlocked -> BastionUiPalette.CARD_ROW
                else -> colDisabledBg
            }
            val border = when {
                isSelected -> accent
                chUnlocked -> BastionUiPalette.BORDER_SUBTLE
                else -> BastionUiPalette.BORDER_SUBTLE
            }
            BastionUiPrimitives.drawButton(shapes, rect, fill, border, 11f, if (isSelected) 2.8f else 1.6f)

            val iconX = rect.x + 24f
            val iconY = rect.centerY
            if (!chUnlocked) {
                BastionIcons.drawPadlock(shapes, iconX, iconY, BastionUiPalette.TEXT_MUTED, fill, 0.78f)
            } else {
                when (ch) {
                    ChapterTheme.SUNLIT_MEADOW -> BastionIcons.drawMeadowLeaf(shapes, iconX, iconY, accent, 0.92f)
                    ChapterTheme.WINDY_RIDGE -> BastionIcons.drawWindChevrons(shapes, iconX, iconY, 0.75f, BastionUiPalette.ACCENT_PRIMARY, 0.80f)
                    ChapterTheme.BRASS_FOUNDRY -> BastionIcons.drawFlameEmber(shapes, iconX, iconY, accent, BastionUiPalette.ACCENT_AMBER, 0.82f)
                }
            }
        }

        // 2x3 grid of 6 numbered stage tiles
        for (i in chapterLevels.indices) {
            val level = chapterLevels[i]
            val rect = g.stageTiles[i]
            val unlocked = save.isCampaignLevelUnlocked(level.levelIndex)
            val isSelected = level.code == selectedLevel.code
            val fill = when {
                isSelected -> BastionUiPalette.HUD_PRESSED
                unlocked -> BastionUiPalette.CARD_ROW
                else -> colDisabledBg
            }
            val border = when {
                isSelected -> BastionUiPalette.ACCENT_PRIMARY
                level.isBoss && unlocked -> BastionUiPalette.BORDER_BRASS
                unlocked -> BastionUiPalette.BORDER_BRASS
                else -> BastionUiPalette.BORDER_SUBTLE
            }
            BastionUiPrimitives.drawButton(shapes, rect, fill, border, 12f, if (isSelected) 3.0f else 1.8f)

            // Boss crown on -6 stage
            if (level.isBoss) {
                BastionIcons.drawCrown(
                    shapes, rect.x + rect.w - 24f, rect.y + rect.h - 22f,
                    if (unlocked) colStarGold else BastionUiPalette.TEXT_MUTED, 0.82f,
                )
            } else if (abs(level.windForce) >= 0.05f && unlocked) {
                BastionIcons.drawWindChevrons(
                    shapes, rect.x + rect.w - 28f, rect.y + rect.h - 22f,
                    level.windForce, BastionUiPalette.ACCENT_PRIMARY, 0.70f,
                )
            } else if (level.overdriveStartOverride != null && unlocked) {
                BastionIcons.drawFlameEmber(
                    shapes, rect.x + rect.w - 22f, rect.y + rect.h - 22f,
                    colChapterFoundry, BastionUiPalette.ACCENT_AMBER, 0.65f,
                )
            }

            // 3 stars OR padlock
            val stars = save.campaignStars[level.code] ?: 0
            if (unlocked) {
                for (s in 0 until 3) {
                    val sx = rect.x + rect.w - 60f + s * 20f
                    val sy = rect.y + 22f
                    BastionIcons.drawStar(
                        shapes, sx, sy,
                        if (s < stars) colStarGold else colStarHollow,
                        if (s < stars) null else fill,
                        0.70f,
                    )
                }
            } else {
                BastionIcons.drawPadlock(
                    shapes, rect.x + rect.w - 26f, rect.y + 24f,
                    BastionUiPalette.TEXT_MUTED, fill, 0.88f,
                )
            }
        }

        // Pre-launch detail strip & PLAY CTA
        BastionUiPrimitives.drawBorderedRect(
            shapes, g.detailStrip.x, g.detailStrip.y, g.detailStrip.w, g.detailStrip.h,
            10f, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 1.5f,
        )
        BastionUiPrimitives.drawButton(
            shapes, g.playBtn,
            if (selectedUnlocked) BastionUiPalette.ACTION_PRIMARY_BG else colDisabledBg,
            if (selectedUnlocked) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.BORDER_SUBTLE,
            12f, 2.2f,
        )
        shapes.end()

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "CAMPAIGN",
            g.card.centerX - 36f, g.titleY,
            BastionTypography.MODAL_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, stageMapStarsText,
            g.starBadge.x + 40f, g.starBadge.centerY,
            BastionTypography.ROW_LABEL * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )

        // Chapter tab text & chapter stars
        for (i in ChapterTheme.entries.indices) {
            val ch = ChapterTheme.entries[i]
            val rect = g.chapterTabs[i]
            val chUnlocked = save.isChapterUnlocked(ch.chapterNumber)
            val chStars = save.chapterStars(ch)
            if (chStars != lastChapterStars[i]) {
                lastChapterStars[i] = chStars
                chapterStarsTexts[i] = "$chStars/18"
            }
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, CHAPTER_TAB_LABELS[i],
                rect.x + 44f, rect.centerY + 1f,
                BastionTypography.ROW_LABEL * fontScaleFactor,
                if (chUnlocked) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.TEXT_MUTED,
            )
            BastionUiPrimitives.drawRightText(
                batch, font, layout, chapterStarsTexts[i],
                rect.x + rect.w - 14f, rect.centerY + 1f,
                BastionTypography.BADGE * fontScaleFactor,
                if (chUnlocked) BastionUiPalette.ACCENT_AMBER else BastionUiPalette.TEXT_MUTED,
            )
        }

        // Stage tile labels
        for (i in chapterLevels.indices) {
            val level = chapterLevels[i]
            val rect = g.stageTiles[i]
            val unlocked = save.isCampaignLevelUnlocked(level.levelIndex)
            val textCol = if (unlocked) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.TEXT_MUTED
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, level.code,
                rect.x + 14f, rect.y + rect.h - 22f,
                BastionTypography.ROW_LABEL * fontScaleFactor,
                if (unlocked) BastionUiPalette.ACCENT_AMBER else BastionUiPalette.TEXT_MUTED,
            )
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, LEVEL_UPPER_NAMES[level.levelIndex],
                rect.x + 14f, rect.centerY + 1f,
                BastionTypography.BADGE * fontScaleFactor, textCol,
            )
            val bestSec = save.campaignBestSeconds[level.code] ?: -1
            if (bestSec != lastStageBestSec[level.levelIndex]) {
                lastStageBestSec[level.levelIndex] = bestSec
                stageSubTexts[level.levelIndex] = if (bestSec >= 0) {
                    "BEST ${formatTimer(bestSec)}"
                } else {
                    LEVEL_PAR_LABELS[level.levelIndex]
                }
            }
            val subText = if (unlocked) stageSubTexts[level.levelIndex] else "LOCKED"
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, subText,
                rect.x + 14f, rect.y + 22f,
                BastionTypography.BADGE * fontScaleFactor,
                if (unlocked && bestSec >= 0) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.TEXT_SECONDARY,
            )
        }

        // Pre-launch info strip (2 clean lines)
        if (selectedUnlocked) {
            val idx = selectedLevel.levelIndex
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, LEVEL_HEADER_LINES[idx],
                g.detailStrip.x + 14f, g.detailStrip.y + g.detailStrip.h - 17f,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.ACCENT_AMBER,
            )
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, selectedLevel.briefing,
                g.detailStrip.x + 14f, g.detailStrip.y + 18f,
                0.32f * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
            )
        } else {
            val prevCode = if (selectedLevel.levelIndex > 0) {
                CampaignCatalog.levelByIndex(selectedLevel.levelIndex - 1).code
            } else {
                "1-1"
            }
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, "STAGE ${selectedLevel.code} LOCKED",
                g.detailStrip.x + 14f, g.detailStrip.y + g.detailStrip.h - 17f,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_MUTED,
            )
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, "Clear stage $prevCode to unlock this battle.",
                g.detailStrip.x + 14f, g.detailStrip.y + 18f,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
            )
        }

        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, if (selectedUnlocked) "PLAY" else "LOCKED",
            g.playBtn.centerX, g.playBtn.centerY,
            BastionTypography.CTA_PRIMARY * fontScaleFactor,
            if (selectedUnlocked) BastionUiPalette.TEXT_ON_BRASS else BastionUiPalette.TEXT_MUTED,
        )
        batch.end()
    }

    private fun renderRivalSelectModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        save: BastionSaveData,
        uiState: BastionUiState,
    ) {
        val g = rivalSelectGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val selectedProfile = CommanderCatalog.profileOf(uiState.selectedCommander)
        val selectedUnlocked = uiState.selectedCommander.ordinal <= save.unlockedCommanderIndex

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(shapes, leftX, bottomY, worldW, worldH, g.card)

        // Back arrow and close X
        BastionUiPrimitives.drawButton(shapes, g.backBtn, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawBackArrow(shapes, g.backBtn.centerX, g.backBtn.centerY, BastionUiPalette.TEXT_PRIMARY, 0.88f)
        BastionUiPrimitives.drawButton(shapes, g.closeX, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawCloseX(shapes, g.closeX.centerX, g.closeX.centerY, BastionUiPalette.TEXT_PRIMARY, 0.86f)

        // 6 Rival Commander cards
        for (i in CommanderId.entries.indices) {
            val id = CommanderId.entries[i]
            val rect = g.rivalCards[i]
            val unlocked = i <= save.unlockedCommanderIndex
            val selected = id == uiState.selectedCommander
            val fill = when {
                selected -> BastionUiPalette.HUD_PRESSED
                unlocked -> BastionUiPalette.CARD_ROW
                else -> colDisabledBg
            }
            val border = when {
                selected -> BastionUiPalette.ACCENT_PRIMARY
                unlocked -> BastionUiPalette.BORDER_BRASS
                else -> BastionUiPalette.BORDER_SUBTLE
            }
            BastionUiPrimitives.drawButton(shapes, rect, fill, border, 12f, if (selected) 3f else 1.8f)

            val crestCx = rect.x + 36f
            val crestCy = rect.centerY + 10f
            BastionIcons.drawCommanderCrest(
                shapes, id, crestCx, crestCy,
                if (unlocked) commanderCrestColor(id) else BastionUiPalette.BORDER_SUBTLE,
                if (unlocked) BastionUiPalette.BORDER_BRASS else BastionUiPalette.TEXT_MUTED,
                1.0f,
            )

            // 3 stars OR padlock
            val stars = save.commanderStars[id] ?: 0
            if (unlocked) {
                for (s in 0 until 3) {
                    val sx = rect.x + rect.w - 60f + s * 20f
                    val sy = rect.y + 22f
                    BastionIcons.drawStar(
                        shapes, sx, sy,
                        if (s < stars) colStarGold else colStarHollow,
                        if (s < stars) null else fill,
                        0.68f,
                    )
                }
            } else {
                BastionIcons.drawPadlock(
                    shapes, rect.x + rect.w - 28f, rect.y + 24f,
                    BastionUiPalette.TEXT_MUTED, fill, 0.85f,
                )
            }
        }

        // Bottom detail strip + FIGHT CTA
        BastionUiPrimitives.drawBorderedRect(
            shapes, g.detailStrip.x, g.detailStrip.y, g.detailStrip.w, g.detailStrip.h,
            10f, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 1.5f,
        )
        BastionUiPrimitives.drawButton(
            shapes, g.fightBtn,
            if (selectedUnlocked) BastionUiPalette.ACTION_PRIMARY_BG else colDisabledBg,
            if (selectedUnlocked) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.BORDER_SUBTLE,
            12f, 2.2f,
        )
        shapes.end()

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "SELECT RIVAL COMMANDER",
            g.card.centerX, g.titleY,
            BastionTypography.MODAL_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )

        for (i in CommanderId.entries.indices) {
            val id = CommanderId.entries[i]
            val rect = g.rivalCards[i]
            val unlocked = i <= save.unlockedCommanderIndex
            val textCol = if (unlocked) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.TEXT_MUTED
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, TIER_LABELS[i],
                rect.x + 68f, rect.y + rect.h - 24f,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.ACCENT_AMBER,
            )
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, COMMANDER_UPPER_NAMES[i],
                rect.x + 68f, rect.centerY + 4f,
                BastionTypography.ROW_LABEL * fontScaleFactor, textCol,
            )
            val bestSec = save.bestWinSeconds[id] ?: -1
            if (bestSec != lastRivalBestSec[i] || unlocked != lastRivalUnlocked[i]) {
                lastRivalBestSec[i] = bestSec
                lastRivalUnlocked[i] = unlocked
                rivalCardSubTexts[i] = when {
                    !unlocked -> RIVAL_LOCK_LABELS[i]
                    bestSec >= 0 -> "BEST ${formatTimer(bestSec)}"
                    else -> "READY"
                }
            }
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, rivalCardSubTexts[i],
                rect.x + 14f, rect.y + 22f,
                BastionTypography.BADGE * fontScaleFactor,
                if (bestSec >= 0) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.TEXT_SECONDARY,
            )
        }

        if (uiState.selectedCommander != lastRivalInfoCommander || selectedUnlocked != lastRivalInfoUnlocked) {
            lastRivalInfoCommander = uiState.selectedCommander
            lastRivalInfoUnlocked = selectedUnlocked
            rivalInfoText = if (selectedUnlocked) {
                "${COMMANDER_UPPER_NAMES[selectedProfile.id.ordinal]}: ${selectedProfile.tagline}"
            } else {
                "Defeat ${CommanderId.entries[selectedProfile.id.ordinal - 1].displayName} to unlock Tier ${selectedProfile.tier}."
            }
        }
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, rivalInfoText,
            g.detailStrip.x + 14f, g.detailStrip.centerY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, if (selectedUnlocked) "FIGHT" else "LOCKED",
            g.fightBtn.centerX, g.fightBtn.centerY,
            BastionTypography.CTA_PRIMARY * fontScaleFactor,
            if (selectedUnlocked) BastionUiPalette.TEXT_ON_BRASS else BastionUiPalette.TEXT_MUTED,
        )
        batch.end()
    }

    private fun renderPauseModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        state: BastionMatchState,
    ) {
        val g = pauseGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(shapes, leftX, bottomY, worldW, worldH, g.card)
        BastionUiPrimitives.drawButton(shapes, g.resume, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.2f)
        BastionUiPrimitives.drawButton(shapes, g.retry, BastionUiPalette.ACTION_SECONDARY_BG, BastionUiPalette.ACCENT_PRIMARY, 12f, 1.8f)
        BastionUiPrimitives.drawButton(shapes, g.settings, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 10f, 1.8f)
        BastionUiPrimitives.drawButton(shapes, g.help, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 10f, 1.8f)
        BastionUiPrimitives.drawButton(shapes, g.mainMenu, BastionUiPalette.ACTION_DANGER_BG, BastionUiPalette.ACCENT_DANGER, 12f, 1.8f)
        shapes.end()

        val isCampaign = state.matchMode == MatchMode.CAMPAIGN && state.campaignLevelCode != null
        if (state.rivalCommander != lastPauseCommander ||
            state.campaignLevelCode != lastPauseLevelCode ||
            lastTimerSec != lastPauseTimerSec
        ) {
            lastPauseCommander = state.rivalCommander
            lastPauseLevelCode = state.campaignLevelCode
            lastPauseTimerSec = lastTimerSec
            pauseSubtitleText = if (isCampaign) {
                "STAGE ${state.campaignLevelCode}  |  $timerText"
            } else {
                "VS ${COMMANDER_UPPER_NAMES[state.rivalCommander.ordinal]}  |  $timerText"
            }
        }

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "PAUSED",
            g.card.centerX, g.titleY,
            BastionTypography.MODAL_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, pauseSubtitleText,
            g.card.centerX, g.subtitleY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
        )
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "RESUME", g.resume.centerX, g.resume.centerY, BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS)
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "RETRY", g.retry.centerX, g.retry.centerY, BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY)
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "SETTINGS", g.settings.centerX, g.settings.centerY, BastionTypography.CTA_SECONDARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY)
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "HELP", g.help.centerX, g.help.centerY, BastionTypography.CTA_SECONDARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY)
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", g.mainMenu.centerX, g.mainMenu.centerY, BastionTypography.CTA_SECONDARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderMatchOverModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        state: BastionMatchState,
        save: BastionSaveData,
        uiState: BastionUiState,
    ) {
        val victory = state.winner == Side.PLAYER
        val isCampaign = state.matchMode == MatchMode.CAMPAIGN && state.campaignLevelCode != null
        val breakdown = if (isCampaign) {
            CampaignCatalog.evaluateStarBreakdown(
                won = victory,
                coreHpRatio = state.playerFort.core.hpRatio,
                elapsedSeconds = state.elapsedSeconds,
                parTimeSeconds = state.parTimeSeconds,
            )
        } else {
            null
        }
        val earnedStars = if (victory) {
            breakdown?.stars ?: com.happypuppy.bastionsalvo.data.GameRepository.computeStars(state.elapsedSeconds)
        } else {
            0
        }
        val nextCampaignLevel = if (isCampaign) {
            state.campaignLevelCode?.let { CampaignCatalog.nextLevelAfter(it) }
        } else {
            null
        }
        val hasNext = if (isCampaign) {
            victory && nextCampaignLevel != null
        } else {
            victory && state.rivalCommander.ordinal < CommanderId.entries.size - 1
        }
        val isCampaignVictoryFinale = isCampaign && victory && nextCampaignLevel == null
        val unlock = if (victory && isCampaign) uiState.unlockCallout else null
        val hasUnlockBanner = unlock != null

        val g = matchOverGeometry(
            worldW, worldH, safeTop, safeBottom, safeLeft, safeRight,
            hasNext = hasNext,
            hasUnlockBanner = hasUnlockBanner,
            isCampaignVictoryFinale = isCampaignVictoryFinale,
        )
        val accent = if (victory) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.ACCENT_DANGER
        val cel = uiState.celebration

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(shapes, leftX, bottomY, worldW, worldH, g.card, accent)

        // Sequential animated 3-star row with Angry Birds-style center crown lift
        for (i in 0 until 3) {
            val sx = g.card.centerX + (i - 1) * VictoryCelebrationController.STAR_SPACING_X
            val sy = g.starsCenterY + if (i == 1) VictoryCelebrationController.CENTER_STAR_LIFT_Y else 0f
            val baseScale = if (i == 1) 1.66f else 1.44f

            // Hollow star socket always visible underneath so players see 3-star mastery slots
            BastionIcons.drawStar(shapes, sx, sy, colStarHollow, BastionUiPalette.CARD_BG, baseScale)

            val popScale = if (cel.active) cel.starScale(i) else if (i < earnedStars) 1f else 0f
            if (i < earnedStars && popScale > 0.01f) {
                val drawScale = baseScale * popScale
                // Dark ink halo behind popped star for crisp diorama separation
                BastionIcons.drawStar(shapes, sx, sy, BastionUiPalette.INK, null, drawScale * 1.12f)
                BastionIcons.drawStar(shapes, sx, sy, colStarGold, null, drawScale)
            }
        }

        // Golden sparkle burst particles around newly popped stars & unlock banner
        if (cel.active) {
            for (i in 0 until VictoryCelebrationController.MAX_SPARKLES) {
                if (!cel.sparkleActive[i]) continue
                val life = cel.sparkleLife[i]
                if (life <= 0f) continue
                val t = (cel.sparkleAge[i] / life).coerceIn(0f, 1f)
                val alpha = 1f - t * t
                val base = if (cel.sparkleGold[i]) colStarSparkleGold else colStarSparkleWhite
                colTemp.set(base.r, base.g, base.b, alpha)
                val radius = cel.sparkleSize[i] * (1f - t * 0.45f)
                BastionIcons.drawSparkle(
                    shapes,
                    g.card.centerX + cel.sparkleX[i],
                    g.starsCenterY + cel.sparkleY[i],
                    colTemp,
                    radius,
                )
            }
        }

        // Stats / 3-Star Breakdown box
        BastionUiPrimitives.drawBorderedRect(
            shapes, g.statsBox.x, g.statsBox.y, g.statsBox.w, g.statsBox.h,
            12f, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 1.6f,
        )

        if (isCampaign && breakdown != null) {
            val row0Y = g.statsBox.y + g.statsBox.h * 0.78f
            val row1Y = g.statsBox.y + g.statsBox.h * 0.54f
            val row2Y = g.statsBox.y + g.statsBox.h * 0.30f
            val iconX = g.statsBox.x + 26f

            BastionIcons.drawStar(
                shapes, iconX, row0Y,
                if (breakdown.won) colStarGold else colStarHollow,
                if (breakdown.won) null else BastionUiPalette.CARD_ROW, 0.72f,
            )
            val hpStarLit = breakdown.won && breakdown.metTwoStarHp
            BastionIcons.drawStar(
                shapes, iconX, row1Y,
                if (hpStarLit) colStarGold else colStarHollow,
                if (hpStarLit) null else BastionUiPalette.CARD_ROW, 0.72f,
            )
            val timeStarLit = breakdown.won && breakdown.metParTime
            BastionIcons.drawStar(
                shapes, iconX, row2Y,
                if (timeStarLit) colStarGold else colStarHollow,
                if (timeStarLit) null else BastionUiPalette.CARD_ROW, 0.72f,
            )

            // Compact Core HP threshold bar with 60% and 85% ticks
            val barX = g.statsBox.x + 156f
            val barW = (g.statsBox.w - 234f).coerceAtLeast(120f)
            val barH = 12f
            val barY = row1Y - barH * 0.5f
            BastionUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW, barH, 6f, colBarTrack)
            val fillRatio = (breakdown.coreHpPercent / 100f).coerceIn(0f, 1f)
            val fillCol = when {
                breakdown.metThreeStarHp -> BastionUiPalette.ACCENT_SUCCESS
                breakdown.metTwoStarHp -> BastionUiPalette.ACCENT_AMBER
                else -> BastionUiPalette.ACCENT_DANGER
            }
            if (fillRatio > 0.01f) {
                BastionUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, (barW * fillRatio).coerceAtLeast(10f), barH, 6f, fillCol)
            }
            // Threshold marker ticks (60% and 85%)
            val tick60X = barX + barW * Tuning.STAR_TWO_CORE_HP_RATIO
            val tick85X = barX + barW * Tuning.STAR_THREE_CORE_HP_RATIO
            shapes.color = BastionUiPalette.TEXT_PRIMARY
            shapes.rect(tick60X - 1f, barY - 3f, 2f, barH + 6f)
            shapes.color = colStarGold
            shapes.rect(tick85X - 1f, barY - 3f, 2f, barH + 6f)

            // Clear time status checkmark on right when par met
            if (breakdown.won) {
                BastionIcons.drawCheckmark(shapes, g.statsBox.x + g.statsBox.w - 24f, row0Y, BastionUiPalette.ACCENT_SUCCESS, 0.72f)
            }
            if (breakdown.metParTime && breakdown.won) {
                BastionIcons.drawCheckmark(shapes, g.statsBox.x + g.statsBox.w - 24f, row2Y, BastionUiPalette.ACCENT_SUCCESS, 0.72f)
            }
        }

        // Celebratory "NEW UNLOCK!" callout card/badge (scales in after final star pop)
        val unlockPop = if (cel.active) cel.unlockScale else if (unlock != null) 1f else 0f
        val uRect = g.unlockBanner
        if (unlock != null && uRect != null && unlockPop > 0.01f) {
            val uw = uRect.w * unlockPop
            val uh = uRect.h * unlockPop
            val ux = uRect.centerX - uw * 0.5f
            val uy = uRect.centerY - uh * 0.5f
            val isChapterOrFinale = unlock.kind != UnlockCalloutKind.NEW_MODULE
            val uFill = if (isChapterOrFinale) colUnlockChapterBg else colUnlockBg
            val uBorder = if (isChapterOrFinale) BastionUiPalette.ACCENT_PRIMARY else BastionUiPalette.BORDER_BRASS
            BastionUiPrimitives.drawBorderedRect(shapes, ux, uy, uw, uh, 12f, uFill, uBorder, 2.4f)

            val emblemX = ux + 30f * unlockPop
            val emblemY = uRect.centerY
            shapes.color = BastionUiPalette.INK
            shapes.circle(emblemX, emblemY, 19f * unlockPop, 18)
            shapes.color = uBorder
            shapes.circle(emblemX, emblemY, 16.5f * unlockPop, 18)
            if (isChapterOrFinale) {
                BastionIcons.drawCrown(shapes, emblemX, emblemY, BastionUiPalette.TEXT_ON_BRASS, 0.88f * unlockPop)
            } else {
                BastionIcons.drawStar(shapes, emblemX, emblemY, BastionUiPalette.TEXT_ON_BRASS, null, 0.88f * unlockPop)
            }
        }

        // Bottom Action Buttons:
        // - hasNext = true: clean icon buttons [STAGE MAP] [RETRY] + prominent brass [NEXT LEVEL]
        // - isCampaignVictoryFinale (3-6): icon [RETRY] + prominent brass [STAGE MAP]
        // - Defeat / Skirmish finale: secondary [STAGE MAP/MENU] + prominent brass [RETRY]
        if (hasNext) {
            BastionUiPrimitives.drawButton(shapes, g.mainMenu, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 12f, 1.8f)
            BastionIcons.drawStageMapGrid(shapes, g.mainMenu.centerX, g.mainMenu.y + 35f, BastionUiPalette.TEXT_PRIMARY, 0.88f)

            BastionUiPrimitives.drawButton(shapes, g.retry, BastionUiPalette.ACTION_SECONDARY_BG, BastionUiPalette.ACCENT_PRIMARY, 12f, 1.8f)
            BastionIcons.drawRetryArrow(shapes, g.retry.centerX, g.retry.y + 35f, BastionUiPalette.TEXT_PRIMARY, 0.88f)

            BastionUiPrimitives.drawButton(shapes, g.nextRival, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.4f)
            BastionIcons.drawNextChevron(shapes, g.nextRival.centerX + 86f, g.nextRival.centerY, BastionUiPalette.TEXT_ON_BRASS, 0.92f)
        } else if (isCampaignVictoryFinale) {
            BastionUiPrimitives.drawButton(shapes, g.retry, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 12f, 1.8f)
            BastionIcons.drawRetryArrow(shapes, g.retry.centerX, g.retry.y + 35f, BastionUiPalette.TEXT_PRIMARY, 0.88f)

            BastionUiPrimitives.drawButton(shapes, g.mainMenu, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.4f)
            BastionIcons.drawStageMapGrid(shapes, g.mainMenu.centerX - 88f, g.mainMenu.centerY, BastionUiPalette.TEXT_ON_BRASS, 0.82f)
        } else {
            BastionUiPrimitives.drawButton(shapes, g.mainMenu, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 12f, 1.8f)
            BastionUiPrimitives.drawButton(shapes, g.retry, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.4f)
            BastionIcons.drawRetryArrow(shapes, g.retry.centerX - 58f, g.retry.centerY, BastionUiPalette.TEXT_ON_BRASS, 0.82f)
        }
        shapes.end()

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, if (victory) "VICTORY" else "DEFEAT",
            g.card.centerX, g.titleY,
            BastionTypography.HERO_TITLE * 0.84f * fontScaleFactor, accent,
        )
        val bestSec = if (isCampaign) {
            save.campaignBestSeconds[state.campaignLevelCode] ?: -1
        } else {
            save.bestWinSeconds[state.rivalCommander] ?: -1
        }
        val elapsedSec = state.elapsedSeconds.toInt().coerceAtLeast(0)
        if (state.rivalCommander != lastMatchOverCommander ||
            state.campaignLevelCode != lastMatchOverLevelCode ||
            victory != lastMatchOverVictory ||
            bestSec != lastMatchOverBest ||
            elapsedSec != lastMatchOverElapsed
        ) {
            lastMatchOverCommander = state.rivalCommander
            lastMatchOverLevelCode = state.campaignLevelCode
            lastMatchOverVictory = victory
            lastMatchOverBest = bestSec
            lastMatchOverElapsed = elapsedSec
            matchOverTimeText = formatTimer(elapsedSec)
            matchOverSubtitleText = if (isCampaign) {
                val code = state.campaignLevelCode ?: "1-1"
                if (victory && bestSec >= 0) {
                    "STAGE $code  |  BEST ${formatTimer(bestSec)}"
                } else {
                    "STAGE $code  |  PAR ${formatTimer(state.parTimeSeconds)}"
                }
            } else if (victory && bestSec >= 0) {
                "VS ${COMMANDER_UPPER_NAMES[state.rivalCommander.ordinal]}  |  BEST ${formatTimer(bestSec)}"
            } else {
                "VS ${COMMANDER_UPPER_NAMES[state.rivalCommander.ordinal]}  |  TIME $matchOverTimeText"
            }
        }
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, matchOverSubtitleText,
            g.card.centerX, g.subtitleY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
        )

        val pf = state.playerFort
        val dmgInt = pf.damageDealtToEnemy.toInt()
        if (dmgInt != lastMatchOverDmg) {
            lastMatchOverDmg = dmgInt
            matchOverDmgText = dmgInt.toString()
        }
        if (pf.shellsInterceptedByUs != lastMatchOverIntercepts) {
            lastMatchOverIntercepts = pf.shellsInterceptedByUs
            matchOverInterceptsText = pf.shellsInterceptedByUs.toString()
        }
        if (pf.cannonHitsBlockedByShield != lastMatchOverBlocks) {
            lastMatchOverBlocks = pf.cannonHitsBlockedByShield
            matchOverBlocksText = pf.cannonHitsBlockedByShield.toString()
        }

        if (isCampaign && breakdown != null) {
            if (breakdown.coreHpPercent != lastMatchOverHpPct) {
                lastMatchOverHpPct = breakdown.coreHpPercent
                matchOverHpPctText = "${breakdown.coreHpPercent}%"
            }
            if (breakdown.elapsedSeconds != lastMatchOverTimeVsParElapsed || breakdown.parTimeSeconds != lastMatchOverParSec) {
                lastMatchOverTimeVsParElapsed = breakdown.elapsedSeconds
                lastMatchOverParSec = breakdown.parTimeSeconds
                matchOverTimeVsParText = "${formatTimer(breakdown.elapsedSeconds)} / PAR ${formatTimer(breakdown.parTimeSeconds)}"
            }
            if (dmgInt != lastMatchOverCompactDmg ||
                pf.shellsInterceptedByUs != lastMatchOverCompactInt ||
                pf.cannonHitsBlockedByShield != lastMatchOverCompactBlk
            ) {
                lastMatchOverCompactDmg = dmgInt
                lastMatchOverCompactInt = pf.shellsInterceptedByUs
                lastMatchOverCompactBlk = pf.cannonHitsBlockedByShield
                matchOverCompactStatsText = "DMG $dmgInt  |  FLAK ${pf.shellsInterceptedByUs}  |  BLK ${pf.cannonHitsBlockedByShield}"
            }

            val row0Y = g.statsBox.y + g.statsBox.h * 0.78f
            val row1Y = g.statsBox.y + g.statsBox.h * 0.54f
            val row2Y = g.statsBox.y + g.statsBox.h * 0.30f
            val row3Y = g.statsBox.y + g.statsBox.h * 0.11f
            val labelX = g.statsBox.x + 44f
            val rightEdge = g.statsBox.x + g.statsBox.w - 18f
            val rowScale = BastionTypography.BADGE * fontScaleFactor

            BastionUiPrimitives.drawLeftText(batch, font, layout, "WIN STAGE", labelX, row0Y, rowScale, BastionUiPalette.TEXT_PRIMARY)
            BastionUiPrimitives.drawRightText(
                batch, font, layout,
                if (breakdown.won) "CLEARED" else "RETRY",
                if (breakdown.won) rightEdge - 20f else rightEdge,
                row0Y, rowScale,
                if (breakdown.won) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.ACCENT_DANGER,
            )

            BastionUiPrimitives.drawLeftText(batch, font, layout, "CORE HP", labelX, row1Y, rowScale, BastionUiPalette.TEXT_PRIMARY)
            val barX = g.statsBox.x + 156f
            val barW = (g.statsBox.w - 234f).coerceAtLeast(120f)
            val tickLabelScale = 0.28f * fontScaleFactor
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "60%",
                barX + barW * Tuning.STAR_TWO_CORE_HP_RATIO, row1Y - 14f,
                tickLabelScale, BastionUiPalette.TEXT_SECONDARY,
            )
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "85%",
                barX + barW * Tuning.STAR_THREE_CORE_HP_RATIO, row1Y - 14f,
                tickLabelScale, colStarGold,
            )
            BastionUiPrimitives.drawRightText(
                batch, font, layout, matchOverHpPctText,
                rightEdge, row1Y, rowScale,
                when {
                    breakdown.metThreeStarHp -> BastionUiPalette.ACCENT_SUCCESS
                    breakdown.metTwoStarHp -> BastionUiPalette.ACCENT_AMBER
                    else -> BastionUiPalette.ACCENT_DANGER
                },
            )

            BastionUiPrimitives.drawLeftText(batch, font, layout, "CLEAR TIME", labelX, row2Y, rowScale, BastionUiPalette.TEXT_PRIMARY)
            BastionUiPrimitives.drawRightText(
                batch, font, layout, matchOverTimeVsParText,
                if (breakdown.metParTime && breakdown.won) rightEdge - 20f else rightEdge,
                row2Y, rowScale,
                if (breakdown.metParTime && breakdown.won) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.TEXT_SECONDARY,
            )

            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, matchOverCompactStatsText,
                g.statsBox.centerX, row3Y,
                0.31f * fontScaleFactor, BastionUiPalette.TEXT_MUTED,
            )
        } else {
            val rowScale = BastionTypography.ROW_LABEL * fontScaleFactor
            val lx = g.statsBox.x + 22f
            val rx = g.statsBox.x + g.statsBox.w - 22f
            val r0 = g.statsBox.y + g.statsBox.h - 28f
            val step = 30f
            BastionUiPrimitives.drawLeftText(batch, font, layout, "MATCH TIME", lx, r0, rowScale, BastionUiPalette.TEXT_SECONDARY)
            BastionUiPrimitives.drawRightText(batch, font, layout, matchOverTimeText, rx, r0, rowScale, BastionUiPalette.TEXT_PRIMARY)

            BastionUiPrimitives.drawLeftText(batch, font, layout, "DAMAGE DEALT", lx, r0 - step, rowScale, BastionUiPalette.TEXT_SECONDARY)
            BastionUiPrimitives.drawRightText(batch, font, layout, matchOverDmgText, rx, r0 - step, rowScale, BastionUiPalette.TEXT_PRIMARY)

            BastionUiPrimitives.drawLeftText(batch, font, layout, "SHELLS INTERCEPTED", lx, r0 - step * 2f, rowScale, BastionUiPalette.TEXT_SECONDARY)
            BastionUiPrimitives.drawRightText(batch, font, layout, matchOverInterceptsText, rx, r0 - step * 2f, rowScale, BastionUiPalette.TEXT_PRIMARY)

            BastionUiPrimitives.drawLeftText(batch, font, layout, "SHIELD BLOCKS", lx, r0 - step * 3f, rowScale, BastionUiPalette.TEXT_SECONDARY)
            BastionUiPrimitives.drawRightText(batch, font, layout, matchOverBlocksText, rx, r0 - step * 3f, rowScale, BastionUiPalette.TEXT_PRIMARY)
        }

        // Celebratory "NEW UNLOCK!" callout text
        if (unlock != null && uRect != null && unlockPop > 0.35f) {
            val textLeft = uRect.x + 58f
            val isChapterOrFinale = unlock.kind != UnlockCalloutKind.NEW_MODULE
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, unlock.badge,
                textLeft, uRect.y + uRect.h * 0.68f,
                BastionTypography.BADGE * fontScaleFactor * unlockPop.coerceAtMost(1.06f),
                if (isChapterOrFinale) BastionUiPalette.ACCENT_PRIMARY else colStarGold,
            )
            BastionUiPrimitives.drawRightText(
                batch, font, layout, unlock.headline,
                uRect.x + uRect.w - 16f, uRect.y + uRect.h * 0.68f,
                BastionTypography.BADGE * fontScaleFactor * unlockPop.coerceAtMost(1.06f),
                BastionUiPalette.TEXT_PRIMARY,
            )
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, unlock.detail,
                textLeft, uRect.y + uRect.h * 0.28f,
                0.32f * fontScaleFactor,
                BastionUiPalette.TEXT_SECONDARY,
            )
        }

        // Button text labels
        if (hasNext) {
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, if (isCampaign) "MAP" else "MENU",
                g.mainMenu.centerX, g.mainMenu.y + 13f,
                0.31f * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
            )
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "RETRY",
                g.retry.centerX, g.retry.y + 13f,
                0.31f * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
            )
            val nextLabel = if (isCampaign) "NEXT LEVEL" else "NEXT RIVAL"
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, nextLabel,
                g.nextRival.centerX - 10f, g.nextRival.centerY,
                BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS,
            )
        } else if (isCampaignVictoryFinale) {
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "RETRY",
                g.retry.centerX, g.retry.y + 13f,
                0.31f * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
            )
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "STAGE MAP",
                g.mainMenu.centerX + 12f, g.mainMenu.centerY,
                BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS,
            )
        } else {
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, if (isCampaign) "STAGE MAP" else "MAIN MENU",
                g.mainMenu.centerX, g.mainMenu.centerY,
                BastionTypography.CTA_SECONDARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
            )
            BastionUiPrimitives.drawCenteredText(
                batch, font, layout, "RETRY",
                g.retry.centerX + 12f, g.retry.centerY,
                BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS,
            )
        }
        batch.end()
    }

    private fun renderSettingsModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        save: BastionSaveData,
    ) {
        val g = settingsGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val s = save.settings

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(shapes, leftX, bottomY, worldW, worldH, g.card)
        BastionUiPrimitives.drawButton(shapes, g.closeX, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawCloseX(shapes, g.closeX.centerX, g.closeX.centerY, BastionUiPalette.TEXT_PRIMARY, 0.86f)

        drawToggleRowShape(shapes, g.sfx, s.sfxEnabled)
        drawToggleRowShape(shapes, g.music, s.musicEnabled)
        drawToggleRowShape(shapes, g.haptics, s.hapticsEnabled)
        drawToggleRowShape(shapes, g.reducedMotion, s.reducedMotion)
        drawToggleRowShape(shapes, g.targetArcs, s.showTargetArcs)
        drawToggleRowShape(shapes, g.defaultSpeed, s.defaultSimSpeed == SimSpeed.FAST_2X)

        BastionUiPrimitives.drawButton(shapes, g.resetProgress, BastionUiPalette.ACTION_DANGER_BG, BastionUiPalette.ACCENT_DANGER, 12f, 1.8f)
        BastionUiPrimitives.drawButton(shapes, g.done, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.0f)
        shapes.end()

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "SETTINGS",
            g.card.centerX, g.titleY,
            BastionTypography.MODAL_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        // Group headers
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, "AUDIO & FEEDBACK",
            g.sfx.x, g.sfx.y + g.sfx.h + 15f,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.ACCENT_AMBER,
        )
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, "ACCESSIBILITY & GAMEPLAY",
            g.reducedMotion.x, g.reducedMotion.y + g.reducedMotion.h + 15f,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.ACCENT_AMBER,
        )

        drawToggleRowText(batch, font, g.sfx, "SOUND EFFECTS", if (s.sfxEnabled) "ON" else "OFF", s.sfxEnabled)
        drawToggleRowText(batch, font, g.music, "MUSIC", if (s.musicEnabled) "ON" else "OFF", s.musicEnabled)
        drawToggleRowText(batch, font, g.haptics, "HAPTICS", if (s.hapticsEnabled) "ON" else "OFF", s.hapticsEnabled)
        drawToggleRowText(batch, font, g.reducedMotion, "REDUCED MOTION", if (s.reducedMotion) "ON" else "OFF", s.reducedMotion)
        drawToggleRowText(batch, font, g.targetArcs, "TARGET ARCS", if (s.showTargetArcs) "ON" else "OFF", s.showTargetArcs)
        drawToggleRowText(
            batch, font, g.defaultSpeed, "DEFAULT SPEED",
            if (s.defaultSimSpeed == SimSpeed.FAST_2X) "2x" else "1x",
            s.defaultSimSpeed == SimSpeed.FAST_2X,
        )

        BastionUiPrimitives.drawCenteredText(batch, font, layout, "RESET PROGRESS", g.resetProgress.centerX, g.resetProgress.centerY, BastionTypography.CTA_SECONDARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY)
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "DONE", g.done.centerX, g.done.centerY, BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS)
        batch.end()
    }

    private fun drawToggleRowShape(shapes: ShapeRenderer, rect: HitRect, active: Boolean) {
        BastionUiPrimitives.drawButton(
            shapes, rect, BastionUiPalette.CARD_ROW,
            if (active) BastionUiPalette.ACCENT_SUCCESS else BastionUiPalette.BORDER_SUBTLE, 10f, 1.6f,
        )
        val badgeW = 60f
        val badgeH = 30f
        val bx = rect.x + rect.w - badgeW - 12f
        val by = rect.centerY - badgeH * 0.5f
        BastionUiPrimitives.drawRoundedRectFilled(
            shapes, bx, by, badgeW, badgeH, 15f,
            if (active) BastionUiPalette.ACTION_SUCCESS_BG else colDisabledBg,
        )
    }

    private fun drawToggleRowText(
        batch: SpriteBatch,
        font: BitmapFont,
        rect: HitRect,
        label: String,
        valueText: String,
        active: Boolean,
    ) {
        BastionUiPrimitives.drawLeftText(
            batch, font, layout, label,
            rect.x + 14f, rect.centerY,
            BastionTypography.ROW_LABEL * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, valueText,
            rect.x + rect.w - 42f, rect.centerY,
            BastionTypography.BADGE * fontScaleFactor,
            if (active) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.TEXT_SECONDARY,
        )
    }

    private fun renderAboutModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
    ) {
        val g = aboutGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(shapes, leftX, bottomY, worldW, worldH, g.card)
        BastionUiPrimitives.drawButton(shapes, g.closeX, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawCloseX(shapes, g.closeX.centerX, g.closeX.centerY, BastionUiPalette.TEXT_PRIMARY, 0.86f)

        BastionUiPrimitives.drawBorderedRect(
            shapes, g.trustPill.x, g.trustPill.y, g.trustPill.w, g.trustPill.h,
            17f, BastionUiPalette.ACTION_SUCCESS_BG, BastionUiPalette.ACCENT_SUCCESS, 1.6f,
        )
        BastionUiPrimitives.drawButton(shapes, g.rate, BastionUiPalette.ACTION_SECONDARY_BG, BastionUiPalette.ACCENT_PRIMARY, 12f, 1.8f)
        BastionUiPrimitives.drawButton(shapes, g.privacy, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 12f, 1.8f)
        BastionUiPrimitives.drawButton(shapes, g.done, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.0f)
        shapes.end()

        batch.begin()
        sprites.happyPuppyLogo?.let { logo ->
            val scale = minOf(128f / logo.width.toFloat(), g.logoH / logo.height.toFloat())
            val lw = logo.width * scale
            val lh = logo.height * scale
            batch.draw(logo, g.card.centerX - lw * 0.5f, g.logoBottomY, lw, lh)
        }
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "BASTION SALVO",
            g.card.centerX, g.appNameY,
            BastionTypography.MODAL_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, versionLabel,
            g.card.centerX, g.versionY,
            BastionTypography.ROW_LABEL * fontScaleFactor, BastionUiPalette.ACCENT_AMBER,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "Streamlined Toy-Box modular fort artillery duel.",
            g.card.centerX, g.taglineY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "Offline - Ad-free - No data collected",
            g.trustPill.centerX, g.trustPill.centerY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "RATE APP", g.rate.centerX, g.rate.centerY, BastionTypography.CTA_SECONDARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY)
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "PRIVACY POLICY", g.privacy.centerX, g.privacy.centerY, BastionTypography.CTA_SECONDARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY)
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "Happy Puppy Apps",
            g.card.centerX, g.footerY,
            BastionTypography.ROW_LABEL * fontScaleFactor, BastionUiPalette.TEXT_MUTED,
        )
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "CLOSE", g.done.centerX, g.done.centerY, BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS)
        batch.end()
    }

    private fun renderHelpModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
    ) {
        val g = helpGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(shapes, leftX, bottomY, worldW, worldH, g.card)
        BastionUiPrimitives.drawButton(shapes, g.closeX, BastionUiPalette.HUD_ELEVATED, BastionUiPalette.BORDER_SUBTLE, 8f, 1.6f)
        BastionIcons.drawCloseX(shapes, g.closeX.centerX, g.closeX.centerY, BastionUiPalette.TEXT_PRIMARY, 0.86f)

        for (i in g.rows.indices) {
            val row = g.rows[i]
            BastionUiPrimitives.drawBorderedRect(shapes, row.x, row.y, row.w, row.h, 10f, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 1.5f)
            val ix = row.x + 30f
            val iy = row.centerY
            when (i) {
                0 -> BastionIcons.drawMunitionsShell(shapes, ix, iy, BastionUiPalette.BORDER_BRASS, BastionUiPalette.ACCENT_AMBER, 0.95f)
                1 -> BastionIcons.drawCrosshair(shapes, ix, iy, BastionUiPalette.ACCENT_PRIMARY, BastionUiPalette.CARD_ROW, 0.95f)
                2 -> BastionIcons.drawSalvoBurst(shapes, ix, iy, BastionUiPalette.BORDER_BRASS, BastionUiPalette.ACCENT_AMBER, 0.85f)
                else -> BastionIcons.drawPauseBars(shapes, ix, iy, BastionUiPalette.ACCENT_AMBER, 0.85f)
            }
        }
        BastionUiPrimitives.drawButton(shapes, g.done, BastionUiPalette.ACTION_PRIMARY_BG, BastionUiPalette.TEXT_PRIMARY, 12f, 2.0f)
        shapes.end()

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "TACTICAL GUIDE",
            g.card.centerX, g.titleY,
            BastionTypography.MODAL_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        for (i in g.rows.indices) {
            BastionUiPrimitives.drawLeftText(
                batch, font, layout, HELP_LINES[i],
                g.rows[i].x + 56f, g.rows[i].centerY,
                BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
            )
        }
        BastionUiPrimitives.drawCenteredText(batch, font, layout, "GOT IT", g.done.centerX, g.done.centerY, BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_ON_BRASS)
        batch.end()
    }

    private fun renderConfirmModal(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        title: String,
        body: String,
        confirmLabel: String,
        confirmDanger: Boolean,
    ) {
        val g = confirmGeometry(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        BastionUiPrimitives.drawModalCard(
            shapes, leftX, bottomY, worldW, worldH, g.card,
            if (confirmDanger) BastionUiPalette.ACCENT_DANGER else BastionUiPalette.BORDER_BRASS,
        )
        BastionUiPrimitives.drawButton(shapes, g.cancel, BastionUiPalette.CARD_ROW, BastionUiPalette.BORDER_SUBTLE, 12f, 2.0f)
        BastionUiPrimitives.drawButton(
            shapes, g.confirm,
            if (confirmDanger) BastionUiPalette.ACTION_DANGER_BG else BastionUiPalette.ACTION_PRIMARY_BG,
            if (confirmDanger) BastionUiPalette.ACCENT_DANGER else BastionUiPalette.TEXT_PRIMARY,
            12f, 2.0f,
        )
        shapes.end()

        batch.begin()
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, title,
            g.card.centerX, g.titleY,
            BastionTypography.MODAL_TITLE * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, body,
            g.card.centerX, g.bodyY,
            BastionTypography.BADGE * fontScaleFactor, BastionUiPalette.TEXT_SECONDARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "CANCEL",
            g.cancel.centerX, g.cancel.centerY,
            BastionTypography.CTA_PRIMARY * fontScaleFactor, BastionUiPalette.TEXT_PRIMARY,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, confirmLabel,
            g.confirm.centerX, g.confirm.centerY,
            BastionTypography.CTA_PRIMARY * fontScaleFactor,
            if (confirmDanger) BastionUiPalette.TEXT_PRIMARY else BastionUiPalette.TEXT_ON_BRASS,
        )
        batch.end()
    }

    private fun renderStudioSplash(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        splash: StartupSplashController,
    ) {
        val bgAlpha = splash.backdropAlpha
        val fgAlpha = splash.contentAlpha
        val scale = splash.contentScale
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f

        BastionUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        colTemp.set(colSplashScrim.r, colSplashScrim.g, colSplashScrim.b, bgAlpha)
        shapes.color = colTemp
        shapes.rect(leftX, bottomY, worldW, worldH)

        // Subtle brass progress bar
        val barW = 220f
        val barH = 6f
        val barX = cx - barW * 0.5f
        val barY = cy - 118f
        colTemp.set(BastionUiPalette.HUD_BG_SOLID.r, BastionUiPalette.HUD_BG_SOLID.g, BastionUiPalette.HUD_BG_SOLID.b, 0.22f * fgAlpha)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW, barH, 3f, colTemp)
        colTemp.set(BastionUiPalette.BORDER_BRASS.r, BastionUiPalette.BORDER_BRASS.g, BastionUiPalette.BORDER_BRASS.b, fgAlpha)
        BastionUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW * splash.progress, barH, 3f, colTemp)
        shapes.end()

        if (fgAlpha <= 0.01f) return

        batch.begin()
        sprites.happyPuppyLogo?.let { logo ->
            val maxH = 128f * scale
            val maxW = 196f * scale
            val s = minOf(maxW / logo.width.toFloat(), maxH / logo.height.toFloat())
            val lw = logo.width * s
            val lh = logo.height * s
            colTemp.set(1f, 1f, 1f, fgAlpha)
            batch.color = colTemp
            batch.draw(logo, cx - lw * 0.5f, cy - 2f, lw, lh)
            batch.color = Color.WHITE
        }

        colTemp.set(BastionUiPalette.TEXT_ON_LIGHT.r, BastionUiPalette.TEXT_ON_LIGHT.g, BastionUiPalette.TEXT_ON_LIGHT.b, fgAlpha)
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "HAPPY PUPPY APPS PRESENTS",
            cx, cy - 24f, BastionTypography.BADGE * fontScaleFactor, colTemp,
        )
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "BASTION SALVO",
            cx, cy - 68f, BastionTypography.HERO_SPLASH * scale * fontScaleFactor, colTemp,
        )
        colTemp.set(BastionUiPalette.TEXT_ON_LIGHT.r, BastionUiPalette.TEXT_ON_LIGHT.g, BastionUiPalette.TEXT_ON_LIGHT.b, 0.65f * fgAlpha)
        BastionUiPrimitives.drawCenteredText(
            batch, font, layout, "TAP TO SKIP",
            cx, cy - 144f, BastionTypography.BADGE * fontScaleFactor, colTemp,
        )
        batch.end()
    }

    private fun updateCachedHudStrings(state: BastionMatchState) {
        val mun = floor(state.playerFort.munitions).toInt()
        if (mun != lastMunitionsInt) {
            lastMunitionsInt = mun
            munitionsText = mun.toString()
        }
        val pow = floor(state.playerFort.power).toInt()
        if (pow != lastPowerInt) {
            lastPowerInt = pow
            powerText = pow.toString()
        }
        val sec = floor(state.elapsedSeconds).toInt().coerceAtLeast(0)
        if (sec != lastTimerSec) {
            lastTimerSec = sec
            timerText = formatTimer(sec)
        }
        val windPct = (abs(state.windForce) * 100f).roundToInt()
        if (windPct != lastWindPercent) {
            lastWindPercent = windPct
            windPercentText = "$windPct%"
        }
        val salvoSec = ceil(state.playerFort.salvoSyncCooldown).toInt().coerceAtLeast(0)
        if (salvoSec != lastSalvoCdInt) {
            lastSalvoCdInt = salvoSec
            salvoCdText = if (salvoSec > 0) "${salvoSec}s" else ""
        }
        val patchSec = ceil(state.playerFort.emergencyPatchCooldown).toInt().coerceAtLeast(0)
        if (patchSec != lastPatchCdInt) {
            lastPatchCdInt = patchSec
            patchCdText = if (patchSec > 0) "${patchSec}s" else ""
        }
    }

    private fun commanderCrestColor(id: CommanderId): Color = when (id) {
        CommanderId.CADET -> colCrestCadet
        CommanderId.SHELL_RUSHER -> colCrestRusher
        CommanderId.IRON_TURTLE -> colCrestTurtle
        CommanderId.FLAK_ACE -> colCrestFlak
        CommanderId.ECO_BARON -> colCrestEco
        CommanderId.GRAND_MARSHAL -> colCrestMarshal
    }

    private fun chapterAccentColor(theme: ChapterTheme): Color = when (theme) {
        ChapterTheme.SUNLIT_MEADOW -> colChapterMeadow
        ChapterTheme.WINDY_RIDGE -> colChapterRidge
        ChapterTheme.BRASS_FOUNDRY -> colChapterFoundry
    }

    companion object {
        private val CHAPTER_TAB_LABELS: Array<String> = arrayOf(
            "CH 1 MEADOW",
            "CH 2 RIDGE",
            "CH 3 FOUNDRY",
        )

        private val LEVEL_UPPER_NAMES: Array<String> =
            Array(CampaignCatalog.levels.size) { CampaignCatalog.levels[it].name.uppercase() }

        private val LEVEL_PAR_LABELS: Array<String> =
            Array(CampaignCatalog.levels.size) { "PAR ${formatTimer(CampaignCatalog.levels[it].parTimeSeconds)}" }

        private val LEVEL_HEADER_LINES: Array<String> =
            Array(CampaignCatalog.levels.size) { i ->
                val lvl = CampaignCatalog.levels[i]
                val rival = lvl.rivalCommander.displayName.uppercase()
                val par = formatTimer(lvl.parTimeSeconds)
                val twist = when {
                    lvl.isBoss && lvl.overdriveStartOverride != null -> "  |  BOSS  |  OD ${formatTimer(lvl.overdriveStartOverride.toInt())}"
                    lvl.isBoss && abs(lvl.windForce) >= 0.05f -> "  |  BOSS  |  WIND ${(abs(lvl.windForce) * 100f).roundToInt()}%"
                    lvl.isBoss -> "  |  BOSS"
                    abs(lvl.windForce) >= 0.05f -> {
                        val dir = if (lvl.windForce > 0f) "TAILWIND" else "HEADWIND"
                        "  |  $dir ${(abs(lvl.windForce) * 100f).roundToInt()}%"
                    }
                    lvl.overdriveStartOverride != null -> "  |  OD ${formatTimer(lvl.overdriveStartOverride.toInt())}"
                    else -> ""
                }
                "${lvl.code} ${lvl.name.uppercase()}  |  VS $rival  |  PAR $par$twist"
            }

        private val MODULE_COST_LABELS: Array<String> =
            Array(ModuleType.entries.size) { ModuleType.entries[it].munitionsCost.toString() }

        private val MODULE_POWER_LABELS: Array<String> =
            Array(ModuleType.entries.size) { ModuleType.entries[it].powerCost.toString() }

        private val MODULE_UPGRADE_COST_LABELS: Array<String> =
            Array(ModuleType.entries.size) {
                val t = ModuleType.entries[it]
                val p = t.upgradePowerCost()
                if (p > 0) "${t.upgradeMunitionsCost()}M/${p}P" else "${t.upgradeMunitionsCost()}M"
            }

        private val MODULE_TIER1_HEADERS: Array<String> =
            Array(ModuleType.entries.size) { "${ModuleType.entries[it].shortLabel} T1" }

        private val MODULE_TIER2_HEADERS: Array<String> =
            Array(ModuleType.entries.size) { "${ModuleType.entries[it].shortLabel} T2" }

        private val TIER_LABELS: Array<String> =
            Array(CommanderId.entries.size) { "TIER ${CommanderId.entries[it].tier}" }

        private val COMMANDER_UPPER_NAMES: Array<String> =
            Array(CommanderId.entries.size) { CommanderId.entries[it].displayName.uppercase() }

        private val RIVAL_LOCK_LABELS: Array<String> =
            Array(CommanderId.entries.size) { "BEAT TIER ${(CommanderId.entries[it].tier - 1).coerceAtLeast(1)}" }

        private val HELP_LINES: Array<String> = arrayOf(
            "BUILD: Tap an empty bay, then tap a module pill below.",
            "TARGET: Tap gun -> enemy bay (or drag) to lock fire.",
            "COUNTERS: Mortar arcs Shield. Flak stops Mortar. Cannon beats Flak.",
            "TACTICS: Use Salvo Sync, Patch, and Tactical Pause (1x / 2x / pause).",
        )

        fun compactTrayLabel(type: ModuleType): String = when (type) {
            ModuleType.LIGHT_MORTAR -> "Mortar"
            ModuleType.DIRECT_CANNON -> "Cannon"
            ModuleType.FLAK_TURRET -> "Flak"
            ModuleType.SHIELD_DOME -> "Shield"
            ModuleType.REPAIR_BAY -> "Repair"
            ModuleType.SUPPLY_DYNAMO -> "Dynamo"
        }

        fun formatTimer(totalSeconds: Int): String {
            val s = totalSeconds.coerceAtLeast(0)
            val m = s / 60
            val rem = s % 60
            val mStr = if (m < 10) "0$m" else "$m"
            val sStr = if (rem < 10) "0$rem" else "$rem"
            return "$mStr:$sStr"
        }
    }
}
