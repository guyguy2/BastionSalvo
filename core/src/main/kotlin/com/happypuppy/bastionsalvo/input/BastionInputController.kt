package com.happypuppy.bastionsalvo.input

import com.happypuppy.bastionsalvo.sim.BastionEngine
import com.happypuppy.bastionsalvo.sim.BastionSaveData
import com.happypuppy.bastionsalvo.sim.BastionSettings
import com.happypuppy.bastionsalvo.sim.CampaignCatalog
import com.happypuppy.bastionsalvo.sim.ChapterTheme
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.FortSlot
import com.happypuppy.bastionsalvo.sim.GamePhase
import com.happypuppy.bastionsalvo.sim.MatchMode
import com.happypuppy.bastionsalvo.sim.ModuleType
import com.happypuppy.bastionsalvo.sim.Side
import com.happypuppy.bastionsalvo.sim.SimSpeed
import com.happypuppy.bastionsalvo.sim.SlotState
import com.happypuppy.bastionsalvo.sim.TargetIndices
import com.happypuppy.bastionsalvo.ui.ActiveOverlay
import com.happypuppy.bastionsalvo.ui.BastionUiLayout
import com.happypuppy.bastionsalvo.ui.BastionUiState
import com.happypuppy.bastionsalvo.ui.HitRect
import com.happypuppy.bastionsalvo.ui.StartupSplashController
import kotlin.math.hypot

/**
 * Side-effect actions emitted by [BastionInputController] for the host game loop.
 */
sealed class BastionUiAction {
    data object PlayUiClick : BastionUiAction()
    data class StartMatch(val commander: CommanderId) : BastionUiAction()
    data class StartCampaignLevel(val levelCode: String) : BastionUiAction()
    data object OpenStageMap : BastionUiAction()
    data object OpenRivalSelect : BastionUiAction()
    data object RetryMatch : BastionUiAction()
    data object ReturnToTitle : BastionUiAction()
    data object ToggleMute : BastionUiAction()
    data class UpdateSettings(val transform: (BastionSettings) -> BastionSettings) : BastionUiAction()
    data object ResetProgress : BastionUiAction()
    data object OpenRateApp : BastionUiAction()
    data object OpenPrivacyPolicy : BastionUiAction()
    data object TargetLockedFeedback : BastionUiAction()
    data object BuildFeedback : BastionUiAction()
    data object ScrapFeedback : BastionUiAction()
    data object ExitApp : BastionUiAction()
}

/**
 * Live drag-to-target snapshot consumed by `BastionWorldRenderer`'s `BastionRenderHints`.
 */
class TargetDragState {
    var activePointerId: Int = NO_POINTER
    var sourceSlotIndex: Int = -1
    var startX: Float = 0f
    var startY: Float = 0f
    var currentX: Float = 0f
    var currentY: Float = 0f
    var isDraggingArc: Boolean = false
    var hoveredEnemyTarget: Int = NO_TARGET

    fun reset() {
        activePointerId = NO_POINTER
        sourceSlotIndex = -1
        startX = 0f
        startY = 0f
        currentX = 0f
        currentY = 0f
        isDraggingArc = false
        hoveredEnemyTarget = NO_TARGET
    }

    companion object {
        const val NO_POINTER = -1
        const val NO_TARGET = -99
    }
}

/**
 * Pure-Kotlin touch-first landscape input controller for Bastion Salvo.
 *
 * Guarantees:
 * - Multi-touch pointer isolation: an active drag pointer cannot hijack or be hijacked by
 *   another finger tapping HUD buttons or abilities.
 * - Strict overlay touch isolation: when the studio splash or any modal overlay is active,
 *   all pointer events are consumed with zero passthrough to battlefield slots or tray buttons.
 * - Empty friendly slot (`>= 68x58u`) <-> bottom module tray build workflow (either order).
 * - Occupied friendly slot popover (`UPGRADE`, `REPAIR`, `TARGET`, `SCRAP` with safe confirm).
 * - Tap-gun -> tap-enemy-bay OR direct drag from friendly gun to enemy bay/Core to lock target.
 * - Active Tactical Pause (`||`) remains fully interactive for planning builds and targets.
 * - Zero `android.*` or `com.badlogic.gdx.*` imports so JVM unit tests exercise every path.
 */
class BastionInputController(
    val uiState: BastionUiState = BastionUiState(),
    val dragState: TargetDragState = TargetDragState(),
) {
    private val slotRect = HitRect()
    private val coreRect = HitRect()

    // Secondary UI pointers tracked separately so they never interfere with dragState.activePointerId.
    private val modalPointers = HashSet<Int>(4)

    /**
     * Clears transient pointer/drag/popover states on lifecycle pause or match end so no ghost
     * target-lock arc survives a pause/resume round-trip.
     */
    fun resetTransientInput() {
        dragState.reset()
        modalPointers.clear()
        uiState.showSlotPopover = false
        uiState.targetingFromSlot = -1
    }

    fun onTouchDown(
        pointerId: Int,
        worldX: Float,
        worldY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        engine: BastionEngine,
        save: BastionSaveData,
        splash: StartupSplashController,
    ): List<BastionUiAction> {
        val actions = ArrayList<BastionUiAction>(3)

        // 1. Studio intro splash blocks EVERYTHING beneath until finished or skipped.
        if (splash.isActive) {
            if (splash.skip()) {
                actions.add(BastionUiAction.PlayUiClick)
            }
            modalPointers.add(pointerId)
            return actions
        }

        // 2. Top-level modals (Settings / About / Help / Confirm) strictly isolate all input.
        if (uiState.overlay != ActiveOverlay.NONE) {
            modalPointers.add(pointerId)
            handleOverlayTouch(worldX, worldY, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, engine, save, actions)
            return actions
        }

        // 3. Non-PLAYING phase screens (TITLE, RIVAL_SELECT, PAUSED, VICTORY, DEFEAT) isolate battlefield.
        val state = engine.state
        when (state.phase) {
            GamePhase.TITLE -> {
                modalPointers.add(pointerId)
                handleTitleTouch(worldX, worldY, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, save, actions)
                return actions
            }
            GamePhase.STAGE_MAP -> {
                modalPointers.add(pointerId)
                handleStageMapTouch(worldX, worldY, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, save, actions)
                return actions
            }
            GamePhase.RIVAL_SELECT -> {
                modalPointers.add(pointerId)
                handleRivalSelectTouch(worldX, worldY, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, save, actions)
                return actions
            }
            GamePhase.PAUSED -> {
                modalPointers.add(pointerId)
                handlePauseTouch(worldX, worldY, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, engine, actions)
                return actions
            }
            GamePhase.VICTORY, GamePhase.DEFEAT -> {
                modalPointers.add(pointerId)
                handleMatchOverTouch(worldX, worldY, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight, engine, actions)
                return actions
            }
            GamePhase.PLAYING -> Unit
        }

        // 4. PLAYING phase: Dismiss non-blocking Stage Intro banner on first tap without stalling play.
        if (uiState.stageIntro.isActive) {
            uiState.stageIntro.dismiss()
        }

        // Top HUD bar buttons (Tier 1) always respond cleanly even during another finger's drag.
        val top = BastionUiLayout.topHud(worldW, worldH, safeTop, safeLeft, safeRight)
        if (worldY >= top.barY) {
            handleTopHudTouch(worldX, worldY, top, engine, actions)
            return actions
        }

        // 5. Bottom build tray (progressive Ch 1 gating hides unavailable pills & abilities).
        val tray = BastionUiLayout.progressiveBottomTray(
            worldW = worldW,
            safeBottom = safeBottom,
            safeLeft = safeLeft,
            safeRight = safeRight,
            unlockedModules = state.playerUnlockedModules,
            salvoUnlocked = state.salvoSyncUnlocked,
            patchUnlocked = state.emergencyPatchUnlocked,
        )
        if (worldY <= tray.trayY + tray.trayH) {
            handleBottomTrayTouch(worldX, worldY, tray, engine, actions)
            return actions
        }

        // 6. Floating contextual slot popover (strictly consumes taps inside its card).
        if (uiState.showSlotPopover && uiState.selectedPlayerSlot in state.playerFort.slots.indices) {
            val selectedSlot = state.playerFort.slots[uiState.selectedPlayerSlot]
            if (selectedSlot.state == SlotState.READY || selectedSlot.state == SlotState.BUILDING) {
                val pop = BastionUiLayout.slotActionPopover(
                    anchorSlotCenterX = selectedSlot.placement.centerX,
                    anchorSlotTopY = selectedSlot.placement.y + selectedSlot.placement.height,
                    isWeapon = selectedSlot.moduleType?.isWeapon == true,
                    worldW = worldW,
                    worldH = worldH,
                    safeTop = safeTop,
                    safeBottom = safeBottom,
                    safeLeft = safeLeft,
                    safeRight = safeRight,
                    tier2Unlocked = state.tier2UpgradesUnlocked,
                )
                if (pop.card.contains(worldX, worldY)) {
                    handlePopoverTouchAt(worldX, worldY, selectedSlot, pop, engine, actions)
                    return actions
                }
            }
        }

        // 7. Battlefield slots & Core Reactor.
        // If we are in tap-gun -> tap-enemy targeting mode, tapping an enemy bay or Core locks immediately.
        val enemyHit = hitTestEnemyTarget(worldX, worldY, engine)
        if (uiState.targetingFromSlot >= 0 && enemyHit != TargetDragState.NO_TARGET) {
            if (engine.lockTarget(Side.PLAYER, uiState.targetingFromSlot, enemyHit)) {
                uiState.showToast("Target locked", 1.2f)
                actions.add(BastionUiAction.TargetLockedFeedback)
            } else {
                uiState.showToast("Select active enemy bay", 1.4f)
            }
            uiState.targetingFromSlot = -1
            return actions
        }

        val playerSlotHit = hitTestPlayerSlot(worldX, worldY, engine)
        if (playerSlotHit >= 0) {
            val slot = state.playerFort.slots[playerSlotHit]
            if (slot.state == SlotState.EMPTY || slot.state == SlotState.DESTROYED) {
                uiState.showSlotPopover = false
                uiState.targetingFromSlot = -1
                val pending = uiState.pendingBuildModule
                if (pending != null) {
                    if (engine.buildModule(Side.PLAYER, playerSlotHit, pending)) {
                        uiState.pendingBuildModule = null
                        uiState.selectedPlayerSlot = playerSlotHit
                        uiState.showToast("Building ${pending.shortLabel}", 1.3f)
                        actions.add(BastionUiAction.BuildFeedback)
                    } else {
                        uiState.selectedPlayerSlot = playerSlotHit
                        uiState.showToast("Need ${pending.munitionsCost}M / ${pending.powerCost}P", 1.5f)
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                } else {
                    uiState.selectedPlayerSlot = playerSlotHit
                    uiState.showToast("Choose a module below", 1.5f)
                    actions.add(BastionUiAction.PlayUiClick)
                }
            } else {
                // Occupied friendly bay: open popover & arm isolated drag-to-target for operational weapons.
                uiState.pendingBuildModule = null
                uiState.targetingFromSlot = -1
                uiState.selectedPlayerSlot = playerSlotHit
                uiState.showSlotPopover = true
                actions.add(BastionUiAction.PlayUiClick)

                if (slot.isOperationalWeapon && dragState.activePointerId == TargetDragState.NO_POINTER) {
                    dragState.activePointerId = pointerId
                    dragState.sourceSlotIndex = playerSlotHit
                    dragState.startX = worldX
                    dragState.startY = worldY
                    dragState.currentX = worldX
                    dragState.currentY = worldY
                    dragState.isDraggingArc = false
                    dragState.hoveredEnemyTarget = TargetDragState.NO_TARGET
                }
            }
            return actions
        }

        // Tapping empty sky/valley clears popover & targeting modes.
        if (uiState.showSlotPopover || uiState.targetingFromSlot >= 0 || uiState.selectedPlayerSlot >= 0) {
            uiState.clearSelection()
        }
        return actions
    }

    fun onTouchDragged(
        pointerId: Int,
        worldX: Float,
        worldY: Float,
        engine: BastionEngine,
        splash: StartupSplashController,
    ): Boolean {
        if (splash.isActive || uiState.overlay != ActiveOverlay.NONE || engine.state.phase != GamePhase.PLAYING) {
            return true
        }
        // Multi-touch pointer isolation: only the owning drag pointer may move the target arc.
        if (pointerId != dragState.activePointerId || dragState.sourceSlotIndex < 0) {
            return false
        }

        dragState.currentX = worldX
        dragState.currentY = worldY
        val dist = hypot(worldX - dragState.startX, worldY - dragState.startY)
        if (!dragState.isDraggingArc && dist >= DRAG_THRESHOLD_UNITS) {
            dragState.isDraggingArc = true
            uiState.showSlotPopover = false
        }
        if (dragState.isDraggingArc) {
            dragState.hoveredEnemyTarget = hitTestEnemyTarget(worldX, worldY, engine)
        }
        return true
    }

    fun onTouchUp(
        pointerId: Int,
        worldX: Float,
        worldY: Float,
        engine: BastionEngine,
        splash: StartupSplashController,
    ): List<BastionUiAction> {
        if (modalPointers.remove(pointerId)) {
            return emptyList()
        }
        if (splash.isActive || uiState.overlay != ActiveOverlay.NONE || engine.state.phase != GamePhase.PLAYING) {
            if (pointerId == dragState.activePointerId) dragState.reset()
            return emptyList()
        }
        if (pointerId != dragState.activePointerId) {
            return emptyList()
        }

        val sourceIdx = dragState.sourceSlotIndex
        val wasDragging = dragState.isDraggingArc
        dragState.reset()

        if (!wasDragging || sourceIdx < 0) {
            return emptyList()
        }

        val enemyHit = hitTestEnemyTarget(worldX, worldY, engine)
        if (enemyHit != TargetDragState.NO_TARGET && engine.lockTarget(Side.PLAYER, sourceIdx, enemyHit)) {
            uiState.targetingFromSlot = -1
            uiState.showToast("Target locked", 1.2f)
            return listOf(BastionUiAction.TargetLockedFeedback)
        }
        return emptyList()
    }

    /**
     * Handles Android hardware Back button / gesture cleanly without silently exiting mid-run.
     */
    fun onBackPressed(engine: BastionEngine, splash: StartupSplashController): List<BastionUiAction> {
        if (splash.isActive) {
            splash.skip()
            return listOf(BastionUiAction.PlayUiClick)
        }
        if (uiState.overlay != ActiveOverlay.NONE) {
            uiState.overlay = if (uiState.overlay == ActiveOverlay.CONFIRM_RESET) {
                ActiveOverlay.SETTINGS
            } else {
                ActiveOverlay.NONE
            }
            return listOf(BastionUiAction.PlayUiClick)
        }
        return when (engine.state.phase) {
            GamePhase.PLAYING -> {
                if (uiState.showSlotPopover || uiState.targetingFromSlot >= 0) {
                    uiState.clearSelection()
                } else {
                    dragState.reset()
                    engine.pause()
                }
                listOf(BastionUiAction.PlayUiClick)
            }
            GamePhase.PAUSED -> {
                engine.resume()
                listOf(BastionUiAction.PlayUiClick)
            }
            GamePhase.STAGE_MAP, GamePhase.RIVAL_SELECT -> {
                engine.setPhase(GamePhase.TITLE)
                listOf(BastionUiAction.PlayUiClick)
            }
            GamePhase.VICTORY, GamePhase.DEFEAT -> {
                if (engine.state.matchMode == MatchMode.CAMPAIGN) {
                    engine.setPhase(GamePhase.STAGE_MAP)
                    listOf(BastionUiAction.OpenStageMap)
                } else {
                    engine.setPhase(GamePhase.TITLE)
                    listOf(BastionUiAction.ReturnToTitle)
                }
            }
            GamePhase.TITLE -> listOf(BastionUiAction.ExitApp)
        }
    }

    private fun handleTopHudTouch(
        x: Float,
        y: Float,
        top: BastionUiLayout.TopHudGeometry,
        engine: BastionEngine,
        actions: MutableList<BastionUiAction>,
    ) {
        when {
            top.speedBtn.contains(x, y) -> {
                val next = when (engine.state.simSpeed) {
                    SimSpeed.NORMAL_1X -> SimSpeed.FAST_2X
                    SimSpeed.FAST_2X -> SimSpeed.PAUSED
                    SimSpeed.PAUSED -> SimSpeed.NORMAL_1X
                }
                engine.setSimSpeed(next)
                actions.add(BastionUiAction.PlayUiClick)
            }
            top.pauseBtn.contains(x, y) -> {
                dragState.reset()
                uiState.showSlotPopover = false
                engine.pause()
                actions.add(BastionUiAction.PlayUiClick)
            }
            top.muteBtn.contains(x, y) -> {
                actions.add(BastionUiAction.ToggleMute)
                actions.add(BastionUiAction.PlayUiClick)
            }
            top.helpBtn.contains(x, y) -> {
                dragState.reset()
                uiState.overlay = ActiveOverlay.HELP
                actions.add(BastionUiAction.PlayUiClick)
            }
            top.settingsBtn.contains(x, y) -> {
                dragState.reset()
                uiState.overlay = ActiveOverlay.SETTINGS
                actions.add(BastionUiAction.PlayUiClick)
            }
        }
    }

    private fun handleBottomTrayTouch(
        x: Float,
        y: Float,
        tray: BastionUiLayout.ProgressiveBottomTrayGeometry,
        engine: BastionEngine,
        actions: MutableList<BastionUiAction>,
    ) {
        // Unlocked buildable module pills (Ch 1 progressive gating hides unavailable pills)
        for (i in tray.visibleModules.indices) {
            if (tray.moduleRects[i].contains(x, y)) {
                val type = tray.visibleModules[i]
                val sel = uiState.selectedPlayerSlot
                val fort = engine.state.playerFort
                if (sel in fort.slots.indices &&
                    (fort.slots[sel].state == SlotState.EMPTY || fort.slots[sel].state == SlotState.DESTROYED)
                ) {
                    if (engine.buildModule(Side.PLAYER, sel, type)) {
                        uiState.pendingBuildModule = null
                        uiState.showToast("Building ${type.shortLabel}", 1.3f)
                        actions.add(BastionUiAction.BuildFeedback)
                    } else {
                        uiState.showToast("Need ${type.munitionsCost}M / ${type.powerCost}P", 1.5f)
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                } else {
                    // Toggle pending module selection so next tapped empty slot builds it immediately.
                    uiState.showSlotPopover = false
                    uiState.targetingFromSlot = -1
                    uiState.pendingBuildModule = if (uiState.pendingBuildModule == type) null else type
                    if (uiState.pendingBuildModule != null) {
                        uiState.showToast("Tap empty bay for ${type.shortLabel}", 1.6f)
                    }
                    actions.add(BastionUiAction.PlayUiClick)
                }
                return
            }
        }

        // Salvo Sync tactical ability (unlocked on 1-6+ / Skirmish)
        val salvoBtn = tray.salvoBtn
        if (salvoBtn != null && salvoBtn.contains(x, y)) {
            if (engine.triggerSalvoSync(Side.PLAYER)) {
                uiState.showToast("SALVO SYNC CHARGING!", 1.4f)
            } else {
                val cd = engine.state.playerFort.salvoSyncCooldown
                uiState.showToast(if (cd > 0f) "Salvo cooling down" else "No ready weapons", 1.2f)
                actions.add(BastionUiAction.PlayUiClick)
            }
            return
        }

        // Emergency Patch tactical ability (unlocked on 1-5+ / Skirmish)
        val patchBtn = tray.patchBtn
        if (patchBtn != null && patchBtn.contains(x, y)) {
            if (engine.triggerEmergencyPatch(Side.PLAYER)) {
                uiState.showToast("Emergency Patch +80 HP", 1.4f)
            } else {
                val cd = engine.state.playerFort.emergencyPatchCooldown
                uiState.showToast(if (cd > 0f) "Patch cooling down" else "All bays at full HP", 1.2f)
                actions.add(BastionUiAction.PlayUiClick)
            }
        }
    }

    private fun handlePopoverTouchAt(
        wx: Float,
        wy: Float,
        slot: FortSlot,
        pop: BastionUiLayout.SlotPopoverGeometry,
        engine: BastionEngine,
        actions: MutableList<BastionUiAction>,
    ) {
        when {
            pop.closeX.contains(wx, wy) -> {
                uiState.showSlotPopover = false
                actions.add(BastionUiAction.PlayUiClick)
            }
            pop.upgradeBtn != null && pop.upgradeBtn.contains(wx, wy) -> {
                if (engine.upgradeModule(Side.PLAYER, slot.index)) {
                    uiState.showSlotPopover = false
                    uiState.showToast("Upgrading to Tier 2!", 1.4f)
                    actions.add(BastionUiAction.BuildFeedback)
                } else {
                    val msg = when {
                        slot.tier >= 2 -> "Already Tier 2"
                        slot.upgrading -> "Upgrade in progress"
                        slot.state != SlotState.READY -> "Wait for build to finish"
                        else -> "Need more resources"
                    }
                    uiState.showToast(msg, 1.3f)
                    actions.add(BastionUiAction.PlayUiClick)
                }
            }
            pop.repairPriorityBtn.contains(wx, wy) -> {
                val current = engine.state.playerFort.repairPrioritySlot
                val next = if (current == slot.index) null else slot.index
                engine.setRepairPriority(Side.PLAYER, next)
                uiState.showToast(if (next != null) "Repair priority set" else "Priority cleared", 1.3f)
                actions.add(BastionUiAction.PlayUiClick)
            }
            pop.targetBtn != null && pop.targetBtn.contains(wx, wy) -> {
                uiState.showSlotPopover = false
                uiState.targetingFromSlot = slot.index
                uiState.showToast("Tap enemy bay to lock target", 2.0f)
                actions.add(BastionUiAction.PlayUiClick)
            }
            pop.scrapBtn.contains(wx, wy) -> {
                uiState.showSlotPopover = false
                uiState.scrapConfirmSlot = slot.index
                uiState.overlay = ActiveOverlay.CONFIRM_SCRAP
                actions.add(BastionUiAction.PlayUiClick)
            }
        }
    }

    private fun handleTitleTouch(
        x: Float,
        y: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        save: BastionSaveData,
        actions: MutableList<BastionUiAction>,
    ) {
        val g = BastionUiLayout.title(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        when {
            g.topMute.contains(x, y) -> {
                actions.add(BastionUiAction.ToggleMute)
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.topHelp.contains(x, y) -> {
                uiState.overlay = ActiveOverlay.HELP
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.topSettings.contains(x, y) -> {
                uiState.overlay = ActiveOverlay.SETTINGS
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.topAbout.contains(x, y) -> {
                uiState.overlay = ActiveOverlay.ABOUT
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.playBtn.contains(x, y) -> {
                uiState.syncCampaignSelection(save)
                actions.add(BastionUiAction.PlayUiClick)
                actions.add(BastionUiAction.OpenStageMap)
            }
            g.skirmishBtn.contains(x, y) -> {
                val cur = CommanderId.entries[save.unlockedCommanderIndex.coerceIn(0, CommanderId.entries.size - 1)]
                uiState.selectedCommander = cur
                actions.add(BastionUiAction.PlayUiClick)
                actions.add(BastionUiAction.OpenRivalSelect)
            }
        }
    }

    private fun handleStageMapTouch(
        x: Float,
        y: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        save: BastionSaveData,
        actions: MutableList<BastionUiAction>,
    ) {
        val g = BastionUiLayout.stageMap(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val chapterLevels = CampaignCatalog.levelsInChapter(uiState.selectedChapter)

        when {
            g.backBtn.contains(x, y) || g.closeX.contains(x, y) -> {
                actions.add(BastionUiAction.ReturnToTitle)
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.playBtn.contains(x, y) -> {
                val selected = CampaignCatalog.findByCode(uiState.selectedLevelCode) ?: chapterLevels.first()
                if (save.isCampaignLevelUnlocked(selected.levelIndex)) {
                    actions.add(BastionUiAction.PlayUiClick)
                    actions.add(BastionUiAction.StartCampaignLevel(selected.code))
                } else {
                    actions.add(BastionUiAction.PlayUiClick)
                }
            }
            else -> {
                // Chapter tabs
                for (i in g.chapterTabs.indices) {
                    if (g.chapterTabs[i].contains(x, y)) {
                        val nextChapter = ChapterTheme.entries[i]
                        uiState.selectedChapter = nextChapter
                        val levels = CampaignCatalog.levelsInChapter(nextChapter)
                        val highestUnlockedInChapter = levels.lastOrNull { save.isCampaignLevelUnlocked(it.levelIndex) }
                        uiState.selectedLevelCode = (highestUnlockedInChapter ?: levels.first()).code
                        actions.add(BastionUiAction.PlayUiClick)
                        return
                    }
                }
                // 2x3 stage tiles
                for (i in g.stageTiles.indices) {
                    if (i < chapterLevels.size && g.stageTiles[i].contains(x, y)) {
                        uiState.selectedLevelCode = chapterLevels[i].code
                        actions.add(BastionUiAction.PlayUiClick)
                        return
                    }
                }
            }
        }
    }

    private fun handleRivalSelectTouch(
        x: Float,
        y: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        save: BastionSaveData,
        actions: MutableList<BastionUiAction>,
    ) {
        val g = BastionUiLayout.rivalSelect(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        when {
            g.backBtn.contains(x, y) || g.closeX.contains(x, y) -> {
                actions.add(BastionUiAction.ReturnToTitle)
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.fightBtn.contains(x, y) -> {
                if (uiState.selectedCommander.ordinal <= save.unlockedCommanderIndex) {
                    actions.add(BastionUiAction.PlayUiClick)
                    actions.add(BastionUiAction.StartMatch(uiState.selectedCommander))
                } else {
                    actions.add(BastionUiAction.PlayUiClick)
                }
            }
            else -> {
                for (i in g.rivalCards.indices) {
                    if (g.rivalCards[i].contains(x, y)) {
                        uiState.selectedCommander = CommanderId.entries[i]
                        actions.add(BastionUiAction.PlayUiClick)
                        return
                    }
                }
            }
        }
    }

    private fun handlePauseTouch(
        x: Float,
        y: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        engine: BastionEngine,
        actions: MutableList<BastionUiAction>,
    ) {
        val g = BastionUiLayout.pause(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        when {
            g.resume.contains(x, y) -> {
                engine.resume()
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.retry.contains(x, y) -> {
                actions.add(BastionUiAction.PlayUiClick)
                actions.add(BastionUiAction.RetryMatch)
            }
            g.settings.contains(x, y) -> {
                uiState.overlay = ActiveOverlay.SETTINGS
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.help.contains(x, y) -> {
                uiState.overlay = ActiveOverlay.HELP
                actions.add(BastionUiAction.PlayUiClick)
            }
            g.mainMenu.contains(x, y) -> {
                uiState.overlay = ActiveOverlay.CONFIRM_MAIN_MENU
                actions.add(BastionUiAction.PlayUiClick)
            }
        }
    }

    private fun handleMatchOverTouch(
        x: Float,
        y: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        engine: BastionEngine,
        actions: MutableList<BastionUiAction>,
    ) {
        val victory = engine.state.winner == Side.PLAYER
        val isCampaign = engine.state.matchMode == MatchMode.CAMPAIGN && engine.state.campaignLevelCode != null
        val nextCampaignLevel = if (isCampaign) {
            engine.state.campaignLevelCode?.let { CampaignCatalog.nextLevelAfter(it) }
        } else {
            null
        }
        val hasNext = if (isCampaign) {
            victory && nextCampaignLevel != null
        } else {
            victory && engine.state.rivalCommander.ordinal < CommanderId.entries.size - 1
        }
        val isCampaignVictoryFinale = isCampaign && victory && nextCampaignLevel == null
        val hasUnlockBanner = victory && isCampaign && uiState.unlockCallout != null
        val g = BastionUiLayout.matchOver(
            worldW, worldH, safeTop, safeBottom, safeLeft, safeRight,
            hasNext = hasNext,
            hasUnlockBanner = hasUnlockBanner,
            isCampaignVictoryFinale = isCampaignVictoryFinale,
        )
        when {
            g.mainMenu.contains(x, y) -> {
                actions.add(BastionUiAction.PlayUiClick)
                if (isCampaign) {
                    actions.add(BastionUiAction.OpenStageMap)
                } else {
                    actions.add(BastionUiAction.ReturnToTitle)
                }
            }
            g.retry.contains(x, y) -> {
                actions.add(BastionUiAction.PlayUiClick)
                actions.add(BastionUiAction.RetryMatch)
            }
            hasNext && g.nextRival.contains(x, y) -> {
                actions.add(BastionUiAction.PlayUiClick)
                if (isCampaign && nextCampaignLevel != null) {
                    uiState.selectedChapter = nextCampaignLevel.chapter
                    uiState.selectedLevelCode = nextCampaignLevel.code
                    actions.add(BastionUiAction.StartCampaignLevel(nextCampaignLevel.code))
                } else if (!isCampaign) {
                    val next = CommanderId.entries[engine.state.rivalCommander.ordinal + 1]
                    uiState.selectedCommander = next
                    actions.add(BastionUiAction.StartMatch(next))
                }
            }
        }
    }

    private fun handleOverlayTouch(
        x: Float,
        y: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
        engine: BastionEngine,
        save: BastionSaveData,
        actions: MutableList<BastionUiAction>,
    ) {
        when (uiState.overlay) {
            ActiveOverlay.NONE -> Unit
            ActiveOverlay.SETTINGS -> {
                val g = BastionUiLayout.settings(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
                when {
                    g.closeX.contains(x, y) || g.done.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.NONE
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.sfx.contains(x, y) -> {
                        actions.add(BastionUiAction.UpdateSettings { it.copy(sfxEnabled = !it.sfxEnabled) })
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.music.contains(x, y) -> {
                        actions.add(BastionUiAction.UpdateSettings { it.copy(musicEnabled = !it.musicEnabled) })
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.haptics.contains(x, y) -> {
                        actions.add(BastionUiAction.UpdateSettings { it.copy(hapticsEnabled = !it.hapticsEnabled) })
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.reducedMotion.contains(x, y) -> {
                        actions.add(BastionUiAction.UpdateSettings { it.copy(reducedMotion = !it.reducedMotion) })
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.targetArcs.contains(x, y) -> {
                        actions.add(BastionUiAction.UpdateSettings { it.copy(showTargetArcs = !it.showTargetArcs) })
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.defaultSpeed.contains(x, y) -> {
                        actions.add(
                            BastionUiAction.UpdateSettings { s ->
                                val next = if (s.defaultSimSpeed == SimSpeed.FAST_2X) SimSpeed.NORMAL_1X else SimSpeed.FAST_2X
                                s.copy(defaultSimSpeed = next)
                            },
                        )
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.resetProgress.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.CONFIRM_RESET
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                }
            }
            ActiveOverlay.ABOUT -> {
                val g = BastionUiLayout.about(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
                when {
                    g.closeX.contains(x, y) || g.done.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.NONE
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.rate.contains(x, y) -> {
                        actions.add(BastionUiAction.OpenRateApp)
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.privacy.contains(x, y) -> {
                        actions.add(BastionUiAction.OpenPrivacyPolicy)
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                }
            }
            ActiveOverlay.HELP -> {
                val g = BastionUiLayout.help(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
                if (g.closeX.contains(x, y) || g.done.contains(x, y)) {
                    uiState.overlay = ActiveOverlay.NONE
                    actions.add(BastionUiAction.PlayUiClick)
                }
            }
            ActiveOverlay.CONFIRM_RESET -> {
                val g = BastionUiLayout.confirm(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
                when {
                    g.cancel.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.SETTINGS
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.confirm.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.SETTINGS
                        uiState.showToast("Progress reset", 1.5f)
                        actions.add(BastionUiAction.ResetProgress)
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                }
            }
            ActiveOverlay.CONFIRM_MAIN_MENU -> {
                val g = BastionUiLayout.confirm(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
                when {
                    g.cancel.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.NONE
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.confirm.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.NONE
                        uiState.clearSelection()
                        dragState.reset()
                        actions.add(BastionUiAction.ReturnToTitle)
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                }
            }
            ActiveOverlay.CONFIRM_SCRAP -> {
                val g = BastionUiLayout.confirm(worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
                when {
                    g.cancel.contains(x, y) -> {
                        uiState.overlay = ActiveOverlay.NONE
                        uiState.scrapConfirmSlot = -1
                        actions.add(BastionUiAction.PlayUiClick)
                    }
                    g.confirm.contains(x, y) -> {
                        val idx = uiState.scrapConfirmSlot
                        uiState.overlay = ActiveOverlay.NONE
                        uiState.scrapConfirmSlot = -1
                        if (idx >= 0 && engine.scrapModule(Side.PLAYER, idx)) {
                            uiState.selectedPlayerSlot = -1
                            uiState.showToast("Bay scrapped (+50% refund)", 1.4f)
                            actions.add(BastionUiAction.ScrapFeedback)
                        }
                    }
                }
            }
        }
    }

    internal fun hitTestPlayerSlot(worldX: Float, worldY: Float, engine: BastionEngine): Int {
        val slots = engine.state.playerFort.slots
        for (i in slots.indices) {
            val p = slots[i].placement
            slotRect.set(p.x - SLOT_HIT_PAD, p.y - SLOT_HIT_PAD, p.width + SLOT_HIT_PAD * 2f, p.height + SLOT_HIT_PAD * 2f)
            if (slotRect.contains(worldX, worldY)) return i
        }
        return -1
    }

    internal fun hitTestEnemyTarget(worldX: Float, worldY: Float, engine: BastionEngine): Int {
        val enemy = engine.state.rivalFort
        // Test live enemy module bays first.
        for (i in enemy.slots.indices) {
            val slot = enemy.slots[i]
            if (!slot.isAliveStructure) continue
            val p = slot.placement
            slotRect.set(p.x - SLOT_HIT_PAD, p.y - SLOT_HIT_PAD, p.width + SLOT_HIT_PAD * 2f, p.height + SLOT_HIT_PAD * 2f)
            if (slotRect.contains(worldX, worldY)) return i
        }
        // Test Core Reactor.
        val c = enemy.core
        coreRect.set(c.x - SLOT_HIT_PAD, c.y - SLOT_HIT_PAD, c.width + SLOT_HIT_PAD * 2f, c.height + SLOT_HIT_PAD * 2f)
        if (coreRect.contains(worldX, worldY)) return TargetIndices.CORE_REACTOR
        return TargetDragState.NO_TARGET
    }

    companion object {
        const val DRAG_THRESHOLD_UNITS = 12f
        const val SLOT_HIT_PAD = 4f
    }
}
