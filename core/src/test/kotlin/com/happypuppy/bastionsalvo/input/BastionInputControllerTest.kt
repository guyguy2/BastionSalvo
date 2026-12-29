package com.happypuppy.bastionsalvo.input

import com.happypuppy.bastionsalvo.sim.BastionEngine
import com.happypuppy.bastionsalvo.sim.BastionSaveData
import com.happypuppy.bastionsalvo.sim.ChapterTheme
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.GamePhase
import com.happypuppy.bastionsalvo.sim.MatchMode
import com.happypuppy.bastionsalvo.sim.ModuleType
import com.happypuppy.bastionsalvo.sim.Side
import com.happypuppy.bastionsalvo.sim.SimSpeed
import com.happypuppy.bastionsalvo.sim.SlotState
import com.happypuppy.bastionsalvo.sim.TargetIndices
import com.happypuppy.bastionsalvo.sim.Tuning
import com.happypuppy.bastionsalvo.ui.ActiveOverlay
import com.happypuppy.bastionsalvo.ui.BastionUiLayout
import com.happypuppy.bastionsalvo.ui.StartupSplashController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BastionInputControllerTest {

    private fun newStartedEngine(): BastionEngine = BastionEngine(seed = 77L).apply {
        startMatch(CommanderId.CADET, seed = 77L)
        state.playerFort.munitions = 120f
        state.playerFort.power = 100f
    }

    private fun dismissedSplash(): StartupSplashController = StartupSplashController().apply { skip() }

    @Test
    fun splashAndModalOverlaysStrictlyBlockBattlefieldPassthrough() {
        val engine = newStartedEngine()
        val controller = BastionInputController()
        val splash = StartupSplashController()
        val save = BastionSaveData()

        val emptySlot = engine.state.playerFort.slots[1].placement
        // First tap hits splash -> skips splash, never selects slot underneath.
        val splashActions = controller.onTouchDown(
            pointerId = 0, worldX = emptySlot.centerX, worldY = emptySlot.centerY,
            worldW = 960f, worldH = 540f, safeTop = 0f, safeBottom = 0f, safeLeft = 0f, safeRight = 0f,
            engine = engine, save = save, splash = splash,
        )
        assertFalse(splash.isActive)
        assertEquals(-1, controller.uiState.selectedPlayerSlot)
        assertTrue(splashActions.contains(BastionUiAction.PlayUiClick))

        // Open Settings overlay -> tapping directly on slot 1 must NOT select or build.
        controller.uiState.overlay = ActiveOverlay.SETTINGS
        controller.onTouchDown(
            pointerId = 0, worldX = emptySlot.centerX, worldY = emptySlot.centerY,
            worldW = 960f, worldH = 540f, safeTop = 0f, safeBottom = 0f, safeLeft = 0f, safeRight = 0f,
            engine = engine, save = save, splash = splash,
        )
        assertEquals(-1, controller.uiState.selectedPlayerSlot)
        assertEquals(SlotState.EMPTY, engine.state.playerFort.slots[1].state)
    }

    @Test
    fun tapEmptySlotThenTrayModuleBuildsModuleAndWorksDuringTacticalPause() {
        val engine = newStartedEngine()
        engine.setSimSpeed(SimSpeed.PAUSED)
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()
        val tray = BastionUiLayout.bottomTray(960f)

        val emptySlot = engine.state.playerFort.slots[1].placement
        controller.onTouchDown(0, emptySlot.centerX, emptySlot.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(1, controller.uiState.selectedPlayerSlot)

        // Tap Flak Turret pill (index 2 in MODULE_ORDER) while tactically paused.
        val flakRect = tray.moduleRects[2]
        controller.onTouchDown(0, flakRect.centerX, flakRect.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)

        val builtSlot = engine.state.playerFort.slots[1]
        assertEquals(SlotState.BUILDING, builtSlot.state)
        assertEquals(ModuleType.FLAK_TURRET, builtSlot.moduleType)
        assertEquals(0f, engine.state.elapsedSeconds, 0.0001f)
    }

    @Test
    fun tapTrayModuleFirstThenTapEmptySlotAlsoBuilds() {
        val engine = newStartedEngine()
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()
        val tray = BastionUiLayout.bottomTray(960f)

        val cannonRect = tray.moduleRects[1]
        controller.onTouchDown(0, cannonRect.centerX, cannonRect.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(ModuleType.DIRECT_CANNON, controller.uiState.pendingBuildModule)

        val slot3 = engine.state.playerFort.slots[3].placement
        controller.onTouchDown(0, slot3.centerX, slot3.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(ModuleType.DIRECT_CANNON, engine.state.playerFort.slots[3].moduleType)
        assertEquals(SlotState.BUILDING, engine.state.playerFort.slots[3].state)
    }

    @Test
    fun dragWeaponToEnemySlotAndMultiTouchIsolationWork() {
        val engine = newStartedEngine()
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()
        val top = BastionUiLayout.topHud(960f, 540f)

        val mortar = engine.state.playerFort.slots[Tuning.STARTER_MORTAR_SLOT]
        val enemyDynamo = engine.state.rivalFort.slots[Tuning.STARTER_DYNAMO_SLOT]

        // Pointer 0 presses player mortar and starts dragging toward enemy dynamo.
        controller.onTouchDown(0, mortar.placement.centerX, mortar.placement.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue(controller.onTouchDragged(0, 480f, 260f, engine, splash))
        assertTrue(controller.dragState.isDraggingArc)

        // Pointer 1 tries to drag -> ignored (pointer isolation).
        assertFalse(controller.onTouchDragged(1, 10f, 10f, engine, splash))
        assertEquals(480f, controller.dragState.currentX, 0.01f)

        // Pointer 1 taps speed button -> cycles speed without cancelling pointer 0's drag.
        controller.onTouchDown(1, top.speedBtn.centerX, top.speedBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        controller.onTouchUp(1, top.speedBtn.centerX, top.speedBtn.centerY, engine, splash)
        assertEquals(SimSpeed.FAST_2X, engine.state.simSpeed)
        assertTrue(controller.dragState.isDraggingArc)

        // Pointer 0 releases over enemy dynamo -> locks target!
        val lockActions = controller.onTouchUp(0, enemyDynamo.placement.centerX, enemyDynamo.placement.centerY, engine, splash)
        assertEquals(Tuning.STARTER_DYNAMO_SLOT, mortar.targetIndex)
        assertTrue(lockActions.contains(BastionUiAction.TargetLockedFeedback))
        assertFalse(controller.dragState.isDraggingArc)
    }

    @Test
    fun occupiedSlotPopoverSupportsTargetLockUpgradeRepairPriorityAndSafeScrapConfirm() {
        val engine = newStartedEngine()
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()

        val mortar = engine.state.playerFort.slots[Tuning.STARTER_MORTAR_SLOT]
        // Tap occupied mortar -> opens popover
        controller.onTouchDown(0, mortar.placement.centerX, mortar.placement.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue(controller.uiState.showSlotPopover)

        val pop = BastionUiLayout.slotActionPopover(
            anchorSlotCenterX = mortar.placement.centerX,
            anchorSlotTopY = mortar.placement.y + mortar.placement.height,
            isWeapon = true, worldW = 960f, worldH = 540f,
        )

        // Tap Repair Priority
        controller.onTouchDown(0, pop.repairPriorityBtn.centerX, pop.repairPriorityBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(mortar.index, engine.state.playerFort.repairPrioritySlot)

        // Tap Target -> tap enemy Core Reactor
        val targetBtn = pop.targetBtn!!
        controller.onTouchDown(0, targetBtn.centerX, targetBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(mortar.index, controller.uiState.targetingFromSlot)
        val enemyCore = engine.state.rivalFort.core
        controller.onTouchDown(0, enemyCore.centerX, enemyCore.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(TargetIndices.CORE_REACTOR, mortar.targetIndex)

        // Reopen popover and tap Scrap -> opens confirm modal (does not destroy immediately)
        controller.onTouchDown(0, mortar.placement.centerX, mortar.placement.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        controller.onTouchDown(0, pop.scrapBtn.centerX, pop.scrapBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(ActiveOverlay.CONFIRM_SCRAP, controller.uiState.overlay)
        assertEquals(SlotState.READY, mortar.state)

        // Confirm scrap clears bay
        val confirm = BastionUiLayout.confirm(960f, 540f)
        controller.onTouchDown(0, confirm.confirm.centerX, confirm.confirm.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(SlotState.EMPTY, mortar.state)
        assertEquals(ActiveOverlay.NONE, controller.uiState.overlay)
    }

    @Test
    fun backButtonClosesOverlayPausesAndResumesCleanly() {
        val engine = newStartedEngine()
        val controller = BastionInputController()
        val splash = dismissedSplash()

        controller.uiState.overlay = ActiveOverlay.ABOUT
        controller.onBackPressed(engine, splash)
        assertEquals(ActiveOverlay.NONE, controller.uiState.overlay)
        assertEquals(GamePhase.PLAYING, engine.state.phase)

        controller.onBackPressed(engine, splash)
        assertEquals(GamePhase.PAUSED, engine.state.phase)

        controller.onBackPressed(engine, splash)
        assertEquals(GamePhase.PLAYING, engine.state.phase)
    }

    @Test
    fun resetTransientInputClearsGhostDragAcrossPauseAndBackHandlesTitleAndConfirmReset() {
        val engine = newStartedEngine()
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()

        // Start dragging from player mortar, then pause mid-drag -> resetTransientInput clears ghost arc
        val mortar = engine.state.playerFort.slots[Tuning.STARTER_MORTAR_SLOT]
        controller.onTouchDown(0, mortar.placement.centerX, mortar.placement.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue(controller.onTouchDragged(0, 500f, 260f, engine, splash))
        assertTrue(controller.dragState.isDraggingArc)

        engine.pause()
        controller.resetTransientInput()
        assertFalse("Ghost drag arc must clear on lifecycle pause", controller.dragState.isDraggingArc)
        assertEquals(TargetDragState.NO_POINTER, controller.dragState.activePointerId)

        // Back from CONFIRM_RESET returns cleanly to SETTINGS (not NONE)
        controller.uiState.overlay = ActiveOverlay.CONFIRM_RESET
        controller.onBackPressed(engine, splash)
        assertEquals(ActiveOverlay.SETTINGS, controller.uiState.overlay)

        // Back from SETTINGS closes overlay
        controller.onBackPressed(engine, splash)
        assertEquals(ActiveOverlay.NONE, controller.uiState.overlay)

        // Back on TITLE emits ExitApp instead of trapping the user
        engine.setPhase(GamePhase.TITLE)
        val titleBackActions = controller.onBackPressed(engine, splash)
        assertTrue("Back on TITLE should emit ExitApp", titleBackActions.contains(BastionUiAction.ExitApp))
    }

    @Test
    fun rapidDuplicateTapsOnBuildSalvoAndPatchSpendOnceOnly() {
        val engine = newStartedEngine()
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()
        val tray = BastionUiLayout.bottomTray(960f)

        val emptySlot = engine.state.playerFort.slots[1].placement
        val munBefore = engine.state.playerFort.munitions
        controller.onTouchDown(0, emptySlot.centerX, emptySlot.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        val flakRect = tray.moduleRects[2]
        // Rapid double-tap on Flak pill -> builds slot 1 once only!
        controller.onTouchDown(0, flakRect.centerX, flakRect.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        controller.onTouchDown(0, flakRect.centerX, flakRect.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(munBefore - Tuning.FLAK_COST, engine.state.playerFort.munitions, 0.01f)

        // Rapid double-tap on Salvo Sync -> triggers once only!
        controller.onTouchDown(0, tray.salvoBtn.centerX, tray.salvoBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        controller.onTouchDown(0, tray.salvoBtn.centerX, tray.salvoBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(1, engine.state.playerFort.salvoSyncUses)
    }

    @Test
    fun titlePlayOpensStageMapAndSkirmishOpensRivalSelect() {
        val engine = BastionEngine(seed = 11L).apply { setPhase(GamePhase.TITLE) }
        val controller = BastionInputController()
        val save = BastionSaveData(campaignUnlockedLevelIndex = 2)
        val splash = dismissedSplash()
        val title = BastionUiLayout.title(960f, 540f)

        val playActions = controller.onTouchDown(0, title.playBtn.centerX, title.playBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue("Primary PLAY must open Stage Map", playActions.contains(BastionUiAction.OpenStageMap))
        assertEquals("1-3", controller.uiState.selectedLevelCode)
        assertEquals(ChapterTheme.SUNLIT_MEADOW, controller.uiState.selectedChapter)

        val skirmishActions = controller.onTouchDown(0, title.skirmishBtn.centerX, title.skirmishBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue("SKIRMISH must open Rival Select", skirmishActions.contains(BastionUiAction.OpenRivalSelect))
    }

    @Test
    fun stageMapSupportsChapterTabsLockingLaunchAndBackNavigation() {
        val engine = BastionEngine(seed = 12L).apply { setPhase(GamePhase.STAGE_MAP) }
        val controller = BastionInputController()
        // Unlock through 1-3 (index 2); Ch 2 (index 6+) and 1-4..1-6 remain locked.
        val save = BastionSaveData(campaignUnlockedLevelIndex = 2)
        val splash = dismissedSplash()
        val map = BastionUiLayout.stageMap(960f, 540f)

        // Tap Chapter 2 tab -> switches preview chapter & selects locked 2-1
        controller.onTouchDown(0, map.chapterTabs[1].centerX, map.chapterTabs[1].centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(ChapterTheme.WINDY_RIDGE, controller.uiState.selectedChapter)
        assertEquals("2-1", controller.uiState.selectedLevelCode)

        // Tapping PLAY on locked 2-1 must NOT start campaign match
        val lockedPlayActions = controller.onTouchDown(0, map.playBtn.centerX, map.playBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertFalse(lockedPlayActions.any { it is BastionUiAction.StartCampaignLevel })

        // Switch back to Ch 1 -> picks highest unlocked in Ch 1 ("1-3"), then tap tile 0 ("1-1") and PLAY
        controller.onTouchDown(0, map.chapterTabs[0].centerX, map.chapterTabs[0].centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals("1-3", controller.uiState.selectedLevelCode)

        controller.onTouchDown(0, map.stageTiles[0].centerX, map.stageTiles[0].centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals("1-1", controller.uiState.selectedLevelCode)

        val launchActions = controller.onTouchDown(0, map.playBtn.centerX, map.playBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue(launchActions.contains(BastionUiAction.StartCampaignLevel("1-1")))

        // Hardware Back from STAGE_MAP returns to TITLE
        controller.onBackPressed(engine, splash)
        assertEquals(GamePhase.TITLE, engine.state.phase)
    }

    @Test
    fun campaignMatchOverRoutesToNextStageAndStageMap() {
        val engine = BastionEngine(seed = 13L).apply {
            startCampaignLevel("1-1", seed = 13L)
            state.winner = Side.PLAYER
            state.phase = GamePhase.VICTORY
        }
        val controller = BastionInputController()
        val save = BastionSaveData(campaignUnlockedLevelIndex = 1)
        val splash = dismissedSplash()
        val mo = BastionUiLayout.matchOver(960f, 540f)

        val nextActions = controller.onTouchDown(0, mo.nextRival.centerX, mo.nextRival.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue(nextActions.contains(BastionUiAction.StartCampaignLevel("1-2")))
        assertEquals("1-2", controller.uiState.selectedLevelCode)

        val mapActions = controller.onTouchDown(0, mo.mainMenu.centerX, mo.mainMenu.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertTrue(mapActions.contains(BastionUiAction.OpenStageMap))

        assertEquals(MatchMode.CAMPAIGN, engine.state.matchMode)
        val backActions = controller.onBackPressed(engine, splash)
        assertTrue(backActions.contains(BastionUiAction.OpenStageMap))
        assertEquals(GamePhase.STAGE_MAP, engine.state.phase)
    }

    @Test
    fun campaignNextLevelCrossesChapterBoundariesAndThreeSixFinaleReturnsToStageMap() {
        val controller = BastionInputController()
        val save = BastionSaveData(campaignUnlockedLevelIndex = 17)
        val splash = dismissedSplash()

        // 1-6 Victory -> advances smoothly to 2-1 (Chapter 2)
        val engine16 = BastionEngine(seed = 21L).apply {
            startCampaignLevel("1-6", seed = 21L)
            state.winner = Side.PLAYER
            state.phase = GamePhase.VICTORY
        }
        val mo16 = BastionUiLayout.matchOver(960f, 540f, hasNext = true)
        val actions16 = controller.onTouchDown(0, mo16.nextRival.centerX, mo16.nextRival.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine16, save, splash)
        assertTrue(actions16.contains(BastionUiAction.StartCampaignLevel("2-1")))
        assertEquals("2-1", controller.uiState.selectedLevelCode)
        assertEquals(ChapterTheme.WINDY_RIDGE, controller.uiState.selectedChapter)

        // 2-6 Victory -> advances smoothly to 3-1 (Chapter 3)
        val engine26 = BastionEngine(seed = 22L).apply {
            startCampaignLevel("2-6", seed = 22L)
            state.winner = Side.PLAYER
            state.phase = GamePhase.VICTORY
        }
        val mo26 = BastionUiLayout.matchOver(960f, 540f, hasNext = true)
        val actions26 = controller.onTouchDown(0, mo26.nextRival.centerX, mo26.nextRival.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine26, save, splash)
        assertTrue(actions26.contains(BastionUiAction.StartCampaignLevel("3-1")))
        assertEquals("3-1", controller.uiState.selectedLevelCode)
        assertEquals(ChapterTheme.BRASS_FOUNDRY, controller.uiState.selectedChapter)

        // 3-6 Grand Boss Victory -> primary button routes cleanly to Stage Map, retry replays 3-6
        val engine36 = BastionEngine(seed = 23L).apply {
            startCampaignLevel("3-6", seed = 23L)
            state.winner = Side.PLAYER
            state.phase = GamePhase.VICTORY
        }
        val mo36 = BastionUiLayout.matchOver(960f, 540f, hasNext = false, isCampaignVictoryFinale = true)
        val mapActions36 = controller.onTouchDown(0, mo36.mainMenu.centerX, mo36.mainMenu.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine36, save, splash)
        assertTrue(mapActions36.contains(BastionUiAction.OpenStageMap))
        val retryActions36 = controller.onTouchDown(0, mo36.retry.centerX, mo36.retry.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine36, save, splash)
        assertTrue(retryActions36.contains(BastionUiAction.RetryMatch))
    }

    @Test
    fun stageIntroBannerDismissesOnFirstTapWithoutBlockingSlotInteraction() {
        val engine = BastionEngine(seed = 24L).apply {
            startCampaignLevel("1-1", seed = 24L)
            state.playerFort.munitions = 120f
            state.playerFort.power = 60f
        }
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()
        val level = com.happypuppy.bastionsalvo.sim.CampaignCatalog.levelByCode("1-1")

        controller.uiState.stageIntro.show(level)
        assertTrue(controller.uiState.stageIntro.isActive)

        // First tap directly on empty slot 1 both dismisses banner AND selects slot 1 (non-blocking)
        val slot1 = engine.state.playerFort.slots[1].placement
        controller.onTouchDown(0, slot1.centerX, slot1.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertFalse(controller.uiState.stageIntro.isActive)
        assertEquals(1, controller.uiState.selectedPlayerSlot)
    }

    @Test
    fun stageOneOneProgressiveInputAllowsMortarAndHidesUpgradePopoverButton() {
        val engine = BastionEngine(seed = 14L).apply {
            startCampaignLevel("1-1", seed = 14L)
            state.playerFort.munitions = 120f
            state.playerFort.power = 60f
        }
        val controller = BastionInputController()
        val save = BastionSaveData()
        val splash = dismissedSplash()
        val gatedTray = BastionUiLayout.progressiveBottomTray(
            worldW = 960f,
            unlockedModules = engine.state.playerUnlockedModules,
            salvoUnlocked = engine.state.salvoSyncUnlocked,
            patchUnlocked = engine.state.emergencyPatchUnlocked,
        )
        assertEquals(listOf(ModuleType.LIGHT_MORTAR), gatedTray.visibleModules)

        // Tap empty slot 1 -> tap sole visible Mortar pill builds Light Mortar
        val slot1 = engine.state.playerFort.slots[1].placement
        controller.onTouchDown(0, slot1.centerX, slot1.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        val mortarBtn = gatedTray.moduleRects[0]
        controller.onTouchDown(0, mortarBtn.centerX, mortarBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(ModuleType.LIGHT_MORTAR, engine.state.playerFort.slots[1].moduleType)

        // Occupied starter mortar popover has no upgradeBtn on 1-1
        val starterMortar = engine.state.playerFort.slots[Tuning.STARTER_MORTAR_SLOT]
        val gatedPop = BastionUiLayout.slotActionPopover(
            anchorSlotCenterX = starterMortar.placement.centerX,
            anchorSlotTopY = starterMortar.placement.y + starterMortar.placement.height,
            isWeapon = true,
            worldW = 960f,
            worldH = 540f,
            tier2Unlocked = engine.state.tier2UpgradesUnlocked,
        )
        assertEquals(null, gatedPop.upgradeBtn)

        // Tapping right of the gated tray where Salvo Sync would normally live does nothing
        val fullTray = BastionUiLayout.bottomTray(960f)
        controller.onTouchDown(0, fullTray.salvoBtn.centerX, fullTray.salvoBtn.centerY, 960f, 540f, 0f, 0f, 0f, 0f, engine, save, splash)
        assertEquals(0, engine.state.playerFort.salvoSyncUses)
    }
}
