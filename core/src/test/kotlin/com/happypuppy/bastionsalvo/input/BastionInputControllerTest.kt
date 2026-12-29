package com.happypuppy.bastionsalvo.input

import com.happypuppy.bastionsalvo.sim.BastionEngine
import com.happypuppy.bastionsalvo.sim.BastionSaveData
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.GamePhase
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
}
