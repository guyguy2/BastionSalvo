package com.happypuppy.bastionsalvo.sim

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BastionBallisticsTest {

    @Test
    fun solveArcLandsAccuratelyAcrossAllSlotPairsAt240Hz() {
        val playerSlots = FortLayout.placementsFor(Side.PLAYER)
        val rivalSlots = FortLayout.placementsFor(Side.RIVAL)
        val rivalCore = FortLayout.corePlacementFor(Side.RIVAL)
        val emptyRivalFort = FortState(
            side = Side.RIVAL,
            core = rivalCore,
            slots = rivalSlots.map { FortSlot(it.slotIndex, it) },
        )

        val targets = rivalSlots.map { Triple(it.slotIndex, it.centerX, it.centerY) } +
            Triple(TargetIndices.CORE_REACTOR, rivalCore.centerX, rivalCore.centerY)

        for (from in playerSlots) {
            for ((targetIdx, tx, ty) in targets) {
                for (highArc in listOf(true, false)) {
                    val sol = BastionBallistics.solveArc(from.muzzleX, from.muzzleY, tx, ty, highArc)
                    assertTrue("Flight time must be positive", sol.flightTime > 0f)
                    if (highArc) {
                        assertTrue("Mortar apex (${sol.apexY}) must stay below top HUD bar", sol.apexY <= 475f)
                        assertTrue("Mortar apex (${sol.apexY}) should arc high above ground", sol.apexY >= 290f)
                    } else {
                        assertTrue(
                            "Cannon speed (${sol.launchSpeed}) must exceed Flak trackable speed",
                            sol.launchSpeed > Tuning.FLAK_MAX_TRACKABLE_SPEED,
                        )
                    }

                    // Verify analytic position at T matches target within 0.05u
                    val (analyticX, analyticY) = BastionBallistics.positionAt(from.muzzleX, from.muzzleY, sol, sol.flightTime)
                    assertEquals(tx, analyticX, 0.05f)
                    assertEquals(ty, analyticY, 0.05f)

                    // Verify 240 Hz sub-stepped flight hits exact target cleanly
                    val proj = ProjectileState(
                        id = 1,
                        owner = Side.PLAYER,
                        sourceSlotIndex = from.slotIndex,
                        targetIndex = targetIdx,
                        kind = if (highArc) ProjectileKind.MORTAR else ProjectileKind.CANNON,
                        x = from.muzzleX,
                        y = from.muzzleY,
                        vx = sol.vx,
                        vy = sol.vy,
                        damage = 30f,
                        splashDamage = 0f,
                        highArc = highArc,
                        bypassesFrontShield = highArc,
                        targetX = tx,
                        targetY = ty,
                        expectedFlightTime = sol.flightTime,
                    )

                    var outcome: BastionBallistics.StepOutcome = BastionBallistics.StepOutcome.InFlight
                    var steps = 0
                    while (outcome is BastionBallistics.StepOutcome.InFlight && steps < 400) {
                        outcome = BastionBallistics.stepProjectile(proj, Tuning.FIXED_TIMESTEP, emptyRivalFort)
                        steps++
                    }

                    assertTrue(
                        "Expected Impact for slot ${from.slotIndex} -> $targetIdx (highArc=$highArc), got $outcome",
                        outcome is BastionBallistics.StepOutcome.Impact,
                    )
                    val impact = outcome as BastionBallistics.StepOutcome.Impact
                    val err = hypot(impact.x - tx, impact.y - ty)
                    assertTrue("Impact error $err must be < 1.0u", err < 1.0f)
                }
            }
        }
    }

    @Test
    fun highArcMortarBypassesFrontShieldWhileShieldAbsorbsSplash() {
        val engine = BastionEngine(seed = 42L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 42L)

        val playerFort = engine.state.playerFort
        val rivalFort = engine.state.rivalFort

        // Place active Shield Dome on Rival slot 4 (Front-Mid) and ensure adjacent Rival slot 1 has a module
        installReadyModule(rivalFort, 4, ModuleType.SHIELD_DOME)
        rivalFort.shieldBarrierMaxHp = Tuning.SHIELD_BARRIER_HP
        rivalFort.shieldBarrierHp = Tuning.SHIELD_BARRIER_HP
        installReadyModule(rivalFort, 1, ModuleType.SUPPLY_DYNAMO)

        // Lock player starter Mortar (slot 2) onto Rival slot 2 (Front-Low), right next to slot 1
        assertTrue(engine.lockTarget(Side.PLAYER, Tuning.STARTER_MORTAR_SLOT, 2))
        val targetSlotBefore = rivalFort.slots[2].hp
        val adjacentSlotBefore = rivalFort.slots[1].hp
        val shieldBefore = rivalFort.shieldBarrierHp

        // Disable Rival's starter mortar firing by setting long reload so test isolates player shot
        rivalFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 99f

        // Advance 4.0 seconds (Mortar launches at 1.0s and impacts ~3.1s)
        stepSeconds(engine, 4.0f)

        assertTrue(
            "High-arc Mortar must bypass Front Shield and deal direct damage to target bay",
            rivalFort.slots[2].hp < targetSlotBefore,
        )
        assertEquals(
            "Direct Mortar damage should equal Tuning.MORTAR_DAMAGE",
            targetSlotBefore - Tuning.MORTAR_DAMAGE,
            rivalFort.slots[2].hp,
            0.5f,
        )
        assertTrue(
            "Active Front Shield should absorb Mortar splash damage onto adjacent bay",
            rivalFort.splashDamageBlockedByShield > 0f,
        )
        assertEquals(
            "Adjacent bay should be protected from splash by active Shield Dome",
            adjacentSlotBefore,
            rivalFort.slots[1].hp,
            0.01f,
        )
        assertTrue(
            "Shield barrier should absorb splash energy (net may regen slightly afterward)",
            rivalFort.splashDamageBlockedByShield >= Tuning.MORTAR_SPLASH_DAMAGE - 0.1f,
        )
        assertEquals("Shield must not count Mortar as blocked Cannon hit", 0, rivalFort.cannonHitsBlockedByShield)
        assertTrue(shieldBefore > 0f)
    }

    @Test
    fun flatDirectCannonIsBlockedByFrontShieldDome() {
        val engine = BastionEngine(seed = 77L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 77L)

        val playerFort = engine.state.playerFort
        val rivalFort = engine.state.rivalFort

        // Replace player starter Mortar with a ready Direct Cannon targeting Rival Core Reactor
        installReadyModule(playerFort, 2, ModuleType.DIRECT_CANNON)
        playerFort.slots[2].reloadTimer = 0.2f
        assertTrue(engine.lockTarget(Side.PLAYER, 2, TargetIndices.CORE_REACTOR))

        // Give Rival an active Shield Dome and suppress Rival weapons
        installReadyModule(rivalFort, 4, ModuleType.SHIELD_DOME)
        rivalFort.shieldBarrierMaxHp = Tuning.SHIELD_BARRIER_HP
        rivalFort.shieldBarrierHp = Tuning.SHIELD_BARRIER_HP
        rivalFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 99f

        val coreHpBefore = rivalFort.core.hp
        val shieldBefore = rivalFort.shieldBarrierHp

        stepSeconds(engine, 1.5f)

        assertEquals("Direct Cannon must be blocked before hitting Core Reactor", coreHpBefore, rivalFort.core.hp, 0.01f)
        assertTrue("Rival shield should register blocked cannon hit", rivalFort.cannonHitsBlockedByShield >= 1)
        assertTrue("Shield barrier HP should drop after absorbing Cannon hit", rivalFort.shieldBarrierHp < shieldBefore)
        assertTrue("Audio event queue should include SHIELD_BLOCK", engine.state.audioEvents.contains(SimAudioEvent.SHIELD_BLOCK))
    }

    @Test
    fun flakInterceptsSlowMortarAndMissesFastCannon() {
        val engine = BastionEngine(seed = 101L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 101L)

        val playerFort = engine.state.playerFort
        val rivalFort = engine.state.rivalFort

        // Give Rival a ready Flak Turret and disable Rival weapons
        installReadyModule(rivalFort, 5, ModuleType.FLAK_TURRET)
        rivalFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 99f

        // Part A: Player fires a single Light Mortar at Rival Core -> intercepted mid-air by Flak!
        playerFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 0.1f
        assertTrue(engine.lockTarget(Side.PLAYER, Tuning.STARTER_MORTAR_SLOT, TargetIndices.CORE_REACTOR))

        val coreBeforeMortar = rivalFort.core.hp
        stepSeconds(engine, 3.0f)

        assertEquals("Single Mortar must be intercepted by ready Flak Turret", coreBeforeMortar, rivalFort.core.hp, 0.01f)
        assertEquals("Rival Flak should log 1 interception", 1, rivalFort.shellsInterceptedByUs)
        assertTrue("Flak should enter cooldown after intercepting", rivalFort.slots[5].flakCooldown > 0f)
        assertTrue("Audio queue should contain FLAK_INTERCEPT", engine.state.audioEvents.contains(SimAudioEvent.FLAK_INTERCEPT))

        // Part B: Reset Flak cooldown so Flak is 100% READY, then fire a fast Direct Cannon -> Flak misses!
        rivalFort.slots[5].flakCooldown = 0f
        installReadyModule(playerFort, 2, ModuleType.DIRECT_CANNON)
        playerFort.slots[2].reloadTimer = 0.1f
        assertTrue(engine.lockTarget(Side.PLAYER, 2, TargetIndices.CORE_REACTOR))

        val interceptsBeforeCannon = rivalFort.shellsInterceptedByUs
        stepSeconds(engine, 1.5f)

        assertEquals("Flak must NOT intercept fast flat Direct Cannon", interceptsBeforeCannon, rivalFort.shellsInterceptedByUs)
        assertTrue("Direct Cannon must punch past Flak and damage Core Reactor", rivalFort.core.hp < coreBeforeMortar)
    }

    @Test
    fun salvoSyncSaturatesSingleFlakAndLandsSimultaneousVolley() {
        val engine = BastionEngine(seed = 202L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 202L)

        val playerFort = engine.state.playerFort
        val rivalFort = engine.state.rivalFort

        // Setup: Player has 2 ready Light Mortars aimed at Rival Core; Rival has 1 ready Flak Turret
        installReadyModule(playerFort, 2, ModuleType.LIGHT_MORTAR)
        installReadyModule(playerFort, 4, ModuleType.LIGHT_MORTAR)
        playerFort.slots[2].reloadTimer = 0.2f
        playerFort.slots[4].reloadTimer = 0.2f
        assertTrue(engine.lockTarget(Side.PLAYER, 2, TargetIndices.CORE_REACTOR))
        assertTrue(engine.lockTarget(Side.PLAYER, 4, TargetIndices.CORE_REACTOR))

        installReadyModule(rivalFort, 5, ModuleType.FLAK_TURRET)
        rivalFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 99f

        val coreHpBefore = rivalFort.core.hp

        // Trigger Salvo Sync: weapons hold for 0.6s, then fire simultaneously
        assertTrue(engine.triggerSalvoSync(Side.PLAYER))
        assertEquals(Tuning.SALVO_SYNC_HOLD_SECONDS, playerFort.salvoSyncHoldTimer, 0.001f)
        assertEquals(Tuning.SALVO_SYNC_COOLDOWN_SECONDS, playerFort.salvoSyncCooldown, 0.001f)

        // Step 0.4s: still inside 0.6s hold -> zero shots fired yet
        stepSeconds(engine, 0.4f)
        assertEquals("Weapons must hold fire during 0.6s Salvo Sync charge", 0, playerFort.shotsFired)

        // Step another 0.3s (total 0.7s): both Mortars fire together on the release tick
        stepSeconds(engine, 0.3f)
        assertEquals("Both Mortars must release together on Salvo Sync", 2, playerFort.shotsFired)
        assertTrue(engine.state.audioEvents.contains(SimAudioEvent.SALVO_SYNC_FIRE))

        // Step 3.0s for shells to cross valley: 1 Flak intercepts 1 shell, 2nd Mortar saturates and hits Core!
        stepSeconds(engine, 3.0f)
        assertEquals("Single Flak can only intercept 1 Mortar from synchronized salvo", 1, rivalFort.shellsInterceptedByUs)
        assertEquals(
            "Second Mortar must bypass Flak cooldown and hit Core Reactor for full damage",
            coreHpBefore - Tuning.MORTAR_DAMAGE,
            rivalFort.core.hp,
            0.5f,
        )
        assertFalse(rivalFort.core.isDestroyed)
    }

    @Test
    fun rivalProjectilesAgainstPlayerShieldAndPlayerFlakMirrorSymmetry() {
        val engine = BastionEngine(seed = 250L)
        engine.startMatch(rivalCommander = CommanderId.CADET, seed = 250L)

        val playerFort = engine.state.playerFort
        val rivalFort = engine.state.rivalFort

        // Suppress player weapon fire; equip player with Shield Dome + Flak Turret
        playerFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 99f
        installReadyModule(playerFort, 4, ModuleType.SHIELD_DOME)
        playerFort.shieldBarrierMaxHp = Tuning.SHIELD_BARRIER_HP
        playerFort.shieldBarrierHp = Tuning.SHIELD_BARRIER_HP
        installReadyModule(playerFort, 5, ModuleType.FLAK_TURRET)

        // 1. Rival fires a Mortar at Player Core -> intercepted mid-air by Player Flak
        rivalFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 0.1f
        assertTrue(engine.lockTarget(Side.RIVAL, Tuning.STARTER_MORTAR_SLOT, TargetIndices.CORE_REACTOR))
        val playerCoreBefore = playerFort.core.hp
        stepSeconds(engine, 3.0f)

        assertEquals("Player Flak must intercept incoming Rival Mortar", 1, playerFort.shellsInterceptedByUs)
        assertEquals(playerCoreBefore, playerFort.core.hp, 0.01f)

        // 2. Rival fires a Direct Cannon at Player Core -> blocked by Player Front Shield Dome
        installReadyModule(rivalFort, 2, ModuleType.DIRECT_CANNON)
        rivalFort.slots[2].reloadTimer = 0.1f
        assertTrue(engine.lockTarget(Side.RIVAL, 2, TargetIndices.CORE_REACTOR))
        stepSeconds(engine, 1.5f)

        assertTrue("Player Shield Dome must block incoming Rival Direct Cannon", playerFort.cannonHitsBlockedByShield >= 1)
        assertEquals(playerCoreBefore, playerFort.core.hp, 0.01f)
    }

    @Test
    fun solveArcHandlesZeroDistanceAndExtremeCornersSafely() {
        for (highArc in listOf(true, false)) {
            val zeroDist = BastionBallistics.solveArc(200f, 200f, 200f, 200f, highArc)
            assertTrue("Zero-distance flightTime must be finite > 0", zeroDist.flightTime.isFinite() && zeroDist.flightTime > 0f)
            assertTrue("Zero-distance vx must be finite", zeroDist.vx.isFinite())
            assertTrue("Zero-distance vy must be finite", zeroDist.vy.isFinite())

            val extreme = BastionBallistics.solveArc(40f, 134f, 920f, 380f, highArc)
            assertTrue("Extreme flightTime finite > 0", extreme.flightTime.isFinite() && extreme.flightTime > 0f)
            val (ex, ey) = BastionBallistics.positionAt(40f, 134f, extreme, extreme.flightTime)
            assertEquals(920f, ex, 0.1f)
            assertEquals(380f, ey, 0.1f)
        }
    }

    private fun installReadyModule(fort: FortState, slotIndex: Int, type: ModuleType) {
        val slot = fort.slots[slotIndex]
        slot.state = SlotState.READY
        slot.moduleType = type
        slot.tier = 1
        slot.maxHp = type.baseHp
        slot.hp = type.baseHp
        slot.buildRemaining = 0f
        slot.upgrading = false
        slot.upgradeRemaining = 0f
        slot.flakCooldown = 0f
    }

    private fun stepSeconds(engine: BastionEngine, seconds: Float) {
        val ticks = (seconds / Tuning.FIXED_TIMESTEP).toInt()
        repeat(ticks) {
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
        }
    }
}
