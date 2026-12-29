package com.happypuppy.bastionsalvo.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BastionEngineTest {

    @Test
    fun starterFortHasMortarAndDynamoAndShellsFlyWithinFourSeconds() {
        val engine = BastionEngine(seed = 10L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 10L)

        val pFort = engine.state.playerFort
        val rFort = engine.state.rivalFort

        assertEquals(ModuleType.SUPPLY_DYNAMO, pFort.slots[Tuning.STARTER_DYNAMO_SLOT].moduleType)
        assertEquals(SlotState.READY, pFort.slots[Tuning.STARTER_DYNAMO_SLOT].state)
        assertEquals(ModuleType.LIGHT_MORTAR, pFort.slots[Tuning.STARTER_MORTAR_SLOT].moduleType)
        assertEquals(SlotState.READY, pFort.slots[Tuning.STARTER_MORTAR_SLOT].state)

        assertEquals(ModuleType.SUPPLY_DYNAMO, rFort.slots[Tuning.STARTER_DYNAMO_SLOT].moduleType)
        assertEquals(ModuleType.LIGHT_MORTAR, rFort.slots[Tuning.STARTER_MORTAR_SLOT].moduleType)

        // Step 1.5s -> both opening Mortars have launched shells into the sky
        repeat(90) { engine.stepFixed(Tuning.FIXED_TIMESTEP) }
        assertTrue("Player starter Mortar must launch within 1.5s", pFort.shotsFired >= 1)
        assertTrue("Rival starter Mortar must launch within 1.5s", rFort.shotsFired >= 1)
        assertTrue("Opening shells must be actively flying across the valley", engine.state.projectiles.isNotEmpty())

        // Step to 4.0s total -> opening shells impact cleanly within 4 seconds
        repeat(150) { engine.stepFixed(Tuning.FIXED_TIMESTEP) }
        assertTrue("Player opening shell should deal damage within 4s", pFort.damageDealtToEnemy > 0f)
        assertTrue("Rival opening shell should deal damage within 4s", rFort.damageDealtToEnemy > 0f)
    }

    @Test
    fun simSpeedControlsPaused1xAnd2xDeterministically() {
        val engine1x = BastionEngine(seed = 55L)
        engine1x.startMatch(rivalCommander = CommanderId.CADET, seed = 55L, initialSpeed = SimSpeed.NORMAL_1X)

        val engine2x = BastionEngine(seed = 55L)
        engine2x.startMatch(rivalCommander = CommanderId.CADET, seed = 55L, initialSpeed = SimSpeed.FAST_2X)

        val enginePaused = BastionEngine(seed = 55L)
        enginePaused.startMatch(rivalCommander = CommanderId.CADET, seed = 55L, initialSpeed = SimSpeed.PAUSED)

        // Feed 60 frames of 1/60s rawDt
        repeat(60) {
            engine1x.update(Tuning.FIXED_TIMESTEP)
            engine2x.update(Tuning.FIXED_TIMESTEP)
            enginePaused.update(Tuning.FIXED_TIMESTEP)
        }

        assertEquals(0L, enginePaused.state.tickCount)
        assertEquals(60L, engine1x.state.tickCount)
        assertEquals(120L, engine2x.state.tickCount)
        assertEquals(1.0f, engine1x.state.elapsedSeconds, 0.02f)
        assertEquals(2.0f, engine2x.state.elapsedSeconds, 0.02f)
    }

    @Test
    fun repairBayAutoRepairsAndRespectsPlayerPriorityOverride() {
        val engine = BastionEngine(seed = 88L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 88L)

        val fort = engine.state.playerFort
        // Freeze weapons on both forts to isolate Repair Bay behavior
        fort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 999f
        engine.state.rivalFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 999f

        // Install a ready Repair Bay in slot 3
        val repairSlot = fort.slots[3]
        repairSlot.state = SlotState.READY
        repairSlot.moduleType = ModuleType.REPAIR_BAY
        repairSlot.maxHp = ModuleType.REPAIR_BAY.baseHp
        repairSlot.hp = repairSlot.maxHp

        // Damage both Dynamo (slot 0, 50% HP) and Core Reactor (80% HP)
        fort.slots[0].hp = fort.slots[0].maxHp * 0.5f // 50/100 (50%)
        fort.core.hp = fort.core.maxHp * 0.8f // 400/500 (80%)

        // 1. No override: Repair Bay auto-heals lowest HP% (slot 0 at 50%)
        val coreBeforeAuto = fort.core.hp
        val slot0BeforeAuto = fort.slots[0].hp
        repeat(60) { engine.stepFixed(Tuning.FIXED_TIMESTEP) } // 1.0s = +REPAIR_HEAL_PER_SEC
        assertEquals(
            "Auto-repair should heal lowest HP% bay (slot 0)",
            slot0BeforeAuto + Tuning.REPAIR_HEAL_PER_SEC,
            fort.slots[0].hp,
            0.5f,
        )
        assertEquals("Core should remain untouched while slot 0 has lower HP%", coreBeforeAuto, fort.core.hp, 0.01f)

        // 2. Player sets Repair Priority override to Core Reactor!
        assertTrue(engine.setRepairPriority(Side.PLAYER, TargetIndices.CORE_REACTOR))
        val slot0BeforeOverride = fort.slots[0].hp
        repeat(60) { engine.stepFixed(Tuning.FIXED_TIMESTEP) } // 1.0s = +REPAIR_HEAL_PER_SEC to Core
        assertEquals(
            "Priority override must redirect Repair Bay to Core Reactor",
            coreBeforeAuto + Tuning.REPAIR_HEAL_PER_SEC,
            fort.core.hp,
            0.5f,
        )
        assertEquals("Slot 0 pauses healing while Core priority override is active", slot0BeforeOverride, fort.slots[0].hp, 0.01f)
    }

    @Test
    fun emergencyPatchSpillsExcessHealAndRespectsCooldown() {
        val engine = BastionEngine(seed = 99L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 99L)

        val fort = engine.state.playerFort
        // Nothing damaged -> Emergency Patch refuses to waste cooldown
        assertFalse(engine.triggerEmergencyPatch(Side.PLAYER))
        assertEquals(0f, fort.emergencyPatchCooldown, 0.001f)

        // Damage slot 0 by 40 HP and Core by 100 HP -> Emergency Patch heals slot 0 (+40) and spills remainder to Core!
        fort.slots[0].hp = fort.slots[0].maxHp - 40f
        fort.core.hp = fort.core.maxHp - 100f

        assertTrue(engine.triggerEmergencyPatch(Side.PLAYER, preferredTargetIndex = 0))
        assertEquals(fort.slots[0].maxHp, fort.slots[0].hp, 0.01f)
        val expectedSpill = Tuning.EMERGENCY_PATCH_HEAL_HP - 40f
        assertEquals(fort.core.maxHp - (100f - expectedSpill), fort.core.hp, 0.01f)
        assertEquals(Tuning.EMERGENCY_PATCH_COOLDOWN_SECONDS, fort.emergencyPatchCooldown, 0.001f)

        // Cannot re-trigger while on cooldown
        assertFalse(engine.triggerEmergencyPatch(Side.PLAYER))
    }

    @Test
    fun tier2UpgradeAndScrapRefundFollowExactEconomyRules() {
        val engine = BastionEngine(seed = 123L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 123L)

        val fort = engine.state.playerFort
        fort.munitions = 200f
        fort.power = 100f

        // Upgrade starter Dynamo (slot 0)
        val expectedMunCost = ModuleType.SUPPLY_DYNAMO.upgradeMunitionsCost()
        val expectedPowCost = ModuleType.SUPPLY_DYNAMO.upgradePowerCost()
        val munBefore = fort.munitions
        val powBefore = fort.power

        assertTrue(engine.upgradeModule(Side.PLAYER, Tuning.STARTER_DYNAMO_SLOT))
        assertEquals(munBefore - expectedMunCost, fort.munitions, 0.01f)
        assertEquals(powBefore - expectedPowCost, fort.power, 0.01f)
        assertTrue(fort.slots[Tuning.STARTER_DYNAMO_SLOT].upgrading)

        // Step past upgrade duration
        repeat(((Tuning.BUILD_TIME_UPGRADE + 0.2f) / Tuning.FIXED_TIMESTEP).toInt()) {
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
        }
        val dynamo = fort.slots[Tuning.STARTER_DYNAMO_SLOT]
        assertFalse(dynamo.upgrading)
        assertEquals(2, dynamo.tier)
        assertEquals(Tuning.UPGRADE_OUTPUT_MULTIPLIER, dynamo.tierOutputMultiplier, 0.001f)
        assertEquals(
            1f + Tuning.DYNAMO_INCOME_BONUS * Tuning.UPGRADE_OUTPUT_MULTIPLIER,
            fort.dynamoBonusMultiplier(),
            0.001f,
        )

        // Scrap a newly built module and verify 50% refund
        fort.munitions = 100f
        fort.power = 50f
        assertTrue(engine.buildModule(Side.PLAYER, 1, ModuleType.DIRECT_CANNON))
        assertEquals(100f - Tuning.CANNON_COST, fort.munitions, 0.01f)
        assertEquals(50f - Tuning.CANNON_POWER_COST, fort.power, 0.01f)

        assertTrue(engine.scrapModule(Side.PLAYER, 1))
        assertEquals(SlotState.EMPTY, fort.slots[1].state)
        assertEquals(100f - Tuning.CANNON_COST * 0.5f, fort.munitions, 0.01f)
        assertEquals(50f - Tuning.CANNON_POWER_COST * 0.5f, fort.power, 0.01f)
    }

    @Test
    fun overdriveEscalationTriggersAt150SecondsWithPlus50PercentRegenAndReload() {
        val engine = BastionEngine(seed = 303L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 303L)

        // Freeze combat by setting huge Core HP? Better: keep weapons suppressed until 149s so match stays alive cleanly
        val baseMunRate = engine.state.playerFort.munitionsPerSec(overdriveActive = false)
        val basePowRate = engine.state.playerFort.powerPerSec(overdriveActive = false)

        // Suppress firing & Salvo Sync during ramp-up to verify exact 150s trigger
        fun suppressCombat() {
            engine.state.playerFort.salvoSyncCooldown = 99f
            engine.state.rivalFort.salvoSyncCooldown = 99f
            engine.state.playerFort.slots.forEach { if (it.isOperationalWeapon) it.reloadTimer = 10f }
            engine.state.rivalFort.slots.forEach { if (it.isOperationalWeapon) it.reloadTimer = 10f }
        }
        repeat((149.5f / Tuning.FIXED_TIMESTEP).toInt()) {
            suppressCombat()
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertFalse("Overdrive must not trigger before 150s", engine.state.overdriveActive)

        // Cross 150.0s boundary
        repeat(60) {
            suppressCombat()
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertTrue("Overdrive must trigger at 150s (2:30)", engine.state.overdriveActive)
        assertTrue("OVERDRIVE_START audio event must fire", engine.state.audioEvents.contains(SimAudioEvent.OVERDRIVE_START))

        val odMunRate = engine.state.playerFort.munitionsPerSec(overdriveActive = true)
        val odPowRate = engine.state.playerFort.powerPerSec(overdriveActive = true)
        assertEquals(baseMunRate * Tuning.OVERDRIVE_INCOME_MULTIPLIER, odMunRate, 0.01f)
        assertEquals(basePowRate * Tuning.OVERDRIVE_INCOME_MULTIPLIER, odPowRate, 0.01f)
        assertEquals(1.50f, Tuning.OVERDRIVE_INCOME_MULTIPLIER, 0.001f)
        assertEquals(1.50f, Tuning.OVERDRIVE_RELOAD_MULTIPLIER, 0.001f)

        // Verify reload advances 1.5x faster during Overdrive
        val mortar = engine.state.playerFort.slots[Tuning.STARTER_MORTAR_SLOT]
        mortar.reloadTimer = 3.0f
        repeat(60) { engine.stepFixed(Tuning.FIXED_TIMESTEP) } // 1.0s elapsed -> should consume 1.5s of reload!
        assertEquals(1.5f, mortar.reloadTimer, 0.05f)
    }

    @Test
    fun simulationIsBitDeterministicForSameSeed() {
        fun runMatch(seed: Long): BastionMatchState {
            val engine = BastionEngine(seed)
            engine.startMatch(
                rivalCommander = CommanderId.GRAND_MARSHAL,
                seed = seed,
                playerAiCommander = CommanderId.ECO_BARON,
            )
            var ticks = 0
            while (engine.state.phase == GamePhase.PLAYING && ticks < 60 * 400) {
                engine.stepFixed(Tuning.FIXED_TIMESTEP)
                ticks++
            }
            return engine.state
        }

        val runA = runMatch(987654321L)
        val runB = runMatch(987654321L)

        assertEquals(runA.winner, runB.winner)
        assertEquals(runA.tickCount, runB.tickCount)
        assertEquals(runA.playerFort.core.hp, runB.playerFort.core.hp, 0f)
        assertEquals(runA.rivalFort.core.hp, runB.rivalFort.core.hp, 0f)
        assertEquals(runA.playerFort.shotsFired, runB.playerFort.shotsFired)
        assertEquals(runA.rivalFort.shotsFired, runB.rivalFort.shotsFired)
    }

    @Test
    fun simultaneousCoreDestructionTieBreaksByDamageDealtAndSetsDefeatOnPlayerLoss() {
        // Case 1: Simultaneous 0-HP tie where player dealt more damage -> VICTORY
        val tiePlayerWin = BastionEngine(seed = 11L).apply {
            startMatch(CommanderId.CADET, seed = 11L)
            state.playerFort.core.hp = 0f
            state.rivalFort.core.hp = 0f
            state.playerFort.damageDealtToEnemy = 520f
            state.rivalFort.damageDealtToEnemy = 490f
            stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertEquals(Side.PLAYER, tiePlayerWin.state.winner)
        assertEquals(GamePhase.VICTORY, tiePlayerWin.state.phase)

        // Case 2: Simultaneous 0-HP tie where rival dealt more damage -> DEFEAT
        val tieRivalWin = BastionEngine(seed = 12L).apply {
            startMatch(CommanderId.CADET, seed = 12L)
            state.playerFort.core.hp = 0f
            state.rivalFort.core.hp = 0f
            state.playerFort.damageDealtToEnemy = 410f
            state.rivalFort.damageDealtToEnemy = 530f
            stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertEquals(Side.RIVAL, tieRivalWin.state.winner)
        assertEquals(GamePhase.DEFEAT, tieRivalWin.state.phase)

        // Case 3: Pure player defeat
        val defeat = BastionEngine(seed = 13L).apply {
            startMatch(CommanderId.CADET, seed = 13L)
            state.playerFort.core.hp = 0f
            stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertEquals(Side.RIVAL, defeat.state.winner)
        assertEquals(GamePhase.DEFEAT, defeat.state.phase)
        assertTrue(defeat.state.audioEvents.contains(SimAudioEvent.DEFEAT))
    }

    @Test
    fun updateClampsHugeDtNegativeDtAndIgnoresNaNWithoutPoisoningAccumulator() {
        val engine = BastionEngine(seed = 14L)
        engine.startMatch(CommanderId.CADET, seed = 14L)

        // Non-finite and negative dt must be ignored safely without poisoning accumulator
        engine.update(Float.NaN)
        engine.update(Float.POSITIVE_INFINITY)
        engine.update(Float.NEGATIVE_INFINITY)
        engine.update(-1.0f)
        engine.update(0f)
        assertEquals(0L, engine.state.tickCount)

        // Huge dt spike must be clamped to MAX_DT (<= MAX_SUBSTEPS)
        engine.update(5.0f)
        assertTrue("Huge dt must cap substeps <= MAX_SUBSTEPS", engine.state.tickCount in 1..Tuning.MAX_SUBSTEPS.toLong())

        // Normal update after NaN still advances cleanly
        val ticksBefore = engine.state.tickCount
        engine.update(Tuning.FIXED_TIMESTEP)
        assertTrue("Simulation must continue advancing after NaN/spike inputs", engine.state.tickCount > ticksBefore)
    }

    @Test
    fun scrapAndDestroyClearStaleRepairPriorityAndRecalculateShieldCap() {
        val engine = BastionEngine(seed = 15L)
        engine.startMatch(CommanderId.CADET, seed = 15L)
        val fort = engine.state.playerFort
        fort.munitions = 200f
        fort.power = 120f

        assertTrue(engine.buildModule(Side.PLAYER, 1, ModuleType.SHIELD_DOME))
        repeat(((Tuning.BUILD_TIME_HEAVY + 0.2f) / Tuning.FIXED_TIMESTEP).toInt()) {
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertEquals(Tuning.SHIELD_BARRIER_HP, fort.shieldBarrierMaxHp, 0.01f)
        assertTrue(fort.hasActiveShieldBarrier())

        // Set repair priority on slot 1 then scrap it -> priority clears and shield barrier drops to 0
        assertTrue(engine.setRepairPriority(Side.PLAYER, 1))
        assertEquals(1, fort.repairPrioritySlot)
        assertTrue(engine.scrapModule(Side.PLAYER, 1))
        assertEquals(null, fort.repairPrioritySlot)
        assertEquals(0f, fort.shieldBarrierMaxHp, 0.01f)
        assertEquals(0f, fort.shieldBarrierHp, 0.01f)
        assertFalse(fort.hasActiveShieldBarrier())
    }

    @Test
    fun salvoSyncSurvivesWeaponLossDuringHoldAndRejectsZeroWeaponFort() {
        val engine = BastionEngine(seed = 16L)
        engine.startMatch(CommanderId.CADET, seed = 16L)
        val fort = engine.state.playerFort

        // Trigger Salvo Sync, then scrap the only weapon during the 0.6s hold -> must complete cleanly without crash
        assertTrue(engine.triggerSalvoSync(Side.PLAYER))
        assertTrue(engine.scrapModule(Side.PLAYER, Tuning.STARTER_MORTAR_SLOT))
        repeat(60) { engine.stepFixed(Tuning.FIXED_TIMESTEP) }
        assertEquals(0f, fort.salvoSyncHoldTimer, 0.001f)

        // With 0 ready weapons and cooldown cleared, Salvo Sync must reject cleanly
        fort.salvoSyncCooldown = 0f
        assertFalse(engine.triggerSalvoSync(Side.PLAYER))
    }

    @Test
    fun mortarSplashBreakingShieldEmitsShieldBreakAndSpatialAudioCuesPreserveSideAndX() {
        val engine = BastionEngine(seed = 17L)
        engine.startMatch(CommanderId.CADET, seed = 17L)

        val playerFort = engine.state.playerFort
        val rivalFort = engine.state.rivalFort
        // Suppress rival weapons
        rivalFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 99f

        // Give rival a nearly-broken Shield Dome (2 HP left) + adjacent bay next to target slot 2
        val shieldSlot = rivalFort.slots[4]
        shieldSlot.state = SlotState.READY
        shieldSlot.moduleType = ModuleType.SHIELD_DOME
        shieldSlot.maxHp = Tuning.SHIELD_HP
        shieldSlot.hp = Tuning.SHIELD_HP
        rivalFort.shieldBarrierMaxHp = Tuning.SHIELD_BARRIER_HP
        rivalFort.shieldBarrierHp = 2.0f

        val adjSlot = rivalFort.slots[1]
        adjSlot.state = SlotState.READY
        adjSlot.moduleType = ModuleType.SUPPLY_DYNAMO
        adjSlot.maxHp = Tuning.DYNAMO_HP
        adjSlot.hp = Tuning.DYNAMO_HP

        assertTrue(engine.lockTarget(Side.PLAYER, Tuning.STARTER_MORTAR_SLOT, 2))
        engine.state.clearAudioEvents()

        val events = ArrayList<SimAudioEvent>(32)
        val sides = ArrayList<Side>(32)
        val xs = FloatArray(BastionMatchState.AUDIO_EVENT_CAPACITY)
        var sawMortarOnLeft = false
        var sawShieldBreakOnRight = false

        repeat(240) {
            // Keep rival shield barrier fragile (<= 2 HP) so Mortar splash (4 HP) cleanly shatters it on impact.
            if (rivalFort.shieldBarrierHp > 2.0f) rivalFort.shieldBarrierHp = 2.0f
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
            val count = engine.drainAudioCues(events, sides, xs)
            for (i in 0 until count) {
                if (events[i] == SimAudioEvent.MORTAR_FIRE && sides[i] == Side.PLAYER && xs[i] < Tuning.VIRTUAL_WIDTH * 0.5f) {
                    sawMortarOnLeft = true
                }
                if (events[i] == SimAudioEvent.SHIELD_BREAK && sides[i] == Side.RIVAL && xs[i] > Tuning.VIRTUAL_WIDTH * 0.5f) {
                    sawShieldBreakOnRight = true
                }
            }
            events.clear()
            sides.clear()
        }

        assertTrue("Player mortar fire cue should pan on left half of valley", sawMortarOnLeft)
        assertTrue("Mortar splash breaking rival shield must emit SHIELD_BREAK on right half", sawShieldBreakOnRight)
    }
}
