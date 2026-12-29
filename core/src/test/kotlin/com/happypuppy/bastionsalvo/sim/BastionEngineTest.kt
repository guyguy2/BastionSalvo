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
}
