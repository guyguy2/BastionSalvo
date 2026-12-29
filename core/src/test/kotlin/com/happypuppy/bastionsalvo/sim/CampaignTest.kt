package com.happypuppy.bastionsalvo.sim

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampaignTest {

    @Test
    fun catalogDefinesThreeChaptersAndEighteenUniqueHandcraftedLevels() {
        assertEquals(Tuning.CAMPAIGN_CHAPTER_COUNT, CampaignCatalog.chapters.size)
        assertEquals(Tuning.CAMPAIGN_TOTAL_LEVELS, CampaignCatalog.levels.size)
        assertEquals(54, Tuning.CAMPAIGN_MAX_STARS)

        assertEquals(
            listOf("Sunlit Meadow", "Windy Ridge", "Brass Foundry"),
            CampaignCatalog.chapters.map { it.title },
        )

        val expectedCodes = listOf(
            "1-1", "1-2", "1-3", "1-4", "1-5", "1-6",
            "2-1", "2-2", "2-3", "2-4", "2-5", "2-6",
            "3-1", "3-2", "3-3", "3-4", "3-5", "3-6",
        )
        assertEquals(expectedCodes, CampaignCatalog.levels.map { it.code })
        assertEquals((0 until 18).toList(), CampaignCatalog.levels.map { it.levelIndex })

        // Verify boss flags exist exclusively on 1-6, 2-6, and 3-6
        val bosses = CampaignCatalog.levels.filter { it.isBoss }.map { it.code }
        assertEquals(listOf("1-6", "2-6", "3-6"), bosses)

        // Verify every level has a unique handcrafted rival fort layout signature
        val rivalSignatures = CampaignCatalog.levels.map { level ->
            level.rivalStartingSlots
                .sortedBy { it.slotIndex }
                .joinToString("|") { "${it.slotIndex}:${it.moduleType.name}:T${it.tier}" }
        }
        assertEquals(
            "All 18 campaign levels must have distinct rival fort layouts",
            18,
            rivalSignatures.toSet().size,
        )

        // Verify chapter-specific twists
        val ch1 = CampaignCatalog.levelsInChapter(ChapterTheme.SUNLIT_MEADOW)
        val ch2 = CampaignCatalog.levelsInChapter(ChapterTheme.WINDY_RIDGE)
        val ch3 = CampaignCatalog.levelsInChapter(ChapterTheme.BRASS_FOUNDRY)
        assertEquals(6, ch1.size)
        assertEquals(6, ch2.size)
        assertEquals(6, ch3.size)

        for (lvl in ch1) {
            assertEquals("Ch 1 ${lvl.code} should have zero wind", 0f, lvl.windForce, 0.0001f)
            assertNull("Ch 1 ${lvl.code} should use standard Overdrive timer", lvl.overdriveStartOverride)
        }

        var hasTailwind = false
        var hasHeadwind = false
        for (lvl in ch2) {
            assertEquals("Ch 2 ${lvl.code} unlocks all 6 modules", BastionMatchState.ALL_MODULES, lvl.unlockedModules)
            assertTrue("Ch 2 ${lvl.code} unlocks Salvo Sync", lvl.salvoSyncUnlocked)
            assertTrue("Ch 2 ${lvl.code} unlocks Emergency Patch", lvl.emergencyPatchUnlocked)
            assertTrue("Ch 2 ${lvl.code} unlocks Tier-2 upgrades", lvl.tier2UpgradesUnlocked)
            assertTrue("Ch 2 ${lvl.code} must have visible non-zero windForce", abs(lvl.windForce) >= 0.35f)
            if (lvl.windForce > 0f) hasTailwind = true
            if (lvl.windForce < 0f) hasHeadwind = true
        }
        assertTrue("Ch 2 must include tailwind stages", hasTailwind)
        assertTrue("Ch 2 must include headwind stages", hasHeadwind)

        for (lvl in ch3) {
            assertEquals("Ch 3 ${lvl.code} unlocks all 6 modules", BastionMatchState.ALL_MODULES, lvl.unlockedModules)
            assertTrue("Ch 3 ${lvl.code} unlocks Salvo Sync", lvl.salvoSyncUnlocked)
            assertTrue("Ch 3 ${lvl.code} unlocks Emergency Patch", lvl.emergencyPatchUnlocked)
            assertTrue("Ch 3 ${lvl.code} unlocks Tier-2 upgrades", lvl.tier2UpgradesUnlocked)
            assertEquals("Ch 3 ${lvl.code} should have zero wind", 0f, lvl.windForce, 0.0001f)
            assertNotNull("Ch 3 ${lvl.code} must override Overdrive earlier", lvl.overdriveStartOverride)
            assertTrue(
                "Ch 3 ${lvl.code} Overdrive (${lvl.overdriveStartOverride}) must trigger earlier than 150s",
                lvl.overdriveStartOverride!! < Tuning.OVERDRIVE_START_SECONDS,
            )
            assertTrue(
                "Ch 3 ${lvl.code} must feature fortified pre-upgraded Tier-2 rival bays",
                lvl.rivalStartingSlots.any { it.tier == 2 },
            )
        }
        val grandBoss = CampaignCatalog.levelByCode("3-6")
        assertEquals(6, grandBoss.rivalStartingSlots.size)
        assertTrue("3-6 Grand Boss must have all 6 bays at Tier 2", grandBoss.rivalStartingSlots.all { it.tier == 2 })
        assertEquals(90f, grandBoss.effectiveOverdriveStartSeconds, 0.001f)

        // Verify nextLevelAfter chain
        assertEquals("1-2", CampaignCatalog.nextLevelAfter("1-1")?.code)
        assertEquals("2-1", CampaignCatalog.nextLevelAfter("1-6")?.code)
        assertEquals("3-1", CampaignCatalog.nextLevelAfter("2-6")?.code)
        assertNull(CampaignCatalog.nextLevelAfter("3-6"))
    }

    @Test
    fun chapterOneEnforcesProgressiveModuleAbilityAndUpgradeUnlocks() {
        val expectedModulesByStage = mapOf(
            "1-1" to setOf(ModuleType.LIGHT_MORTAR),
            "1-2" to setOf(ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON),
            "1-3" to setOf(ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON, ModuleType.FLAK_TURRET),
            "1-4" to setOf(ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON, ModuleType.FLAK_TURRET, ModuleType.SHIELD_DOME),
            "1-5" to setOf(
                ModuleType.LIGHT_MORTAR,
                ModuleType.DIRECT_CANNON,
                ModuleType.FLAK_TURRET,
                ModuleType.SHIELD_DOME,
                ModuleType.REPAIR_BAY,
            ),
            "1-6" to ModuleType.entries.toSet(),
        )

        for ((code, expectedAllowed) in expectedModulesByStage) {
            val engine = BastionEngine(seed = 500L)
            engine.startCampaignLevel(code, seed = 500L)
            val fort = engine.state.playerFort
            fort.munitions = 250f
            fort.power = 150f

            // Verify every locked module is rejected without spending resources, and every unlocked module succeeds
            for (type in ModuleType.entries) {
                val expected = type in expectedAllowed
                assertEquals("$code isModuleUnlocked($type)", expected, engine.isModuleUnlocked(Side.PLAYER, type))
                assertEquals("$code canAffordBuild($type)", expected, engine.canAffordBuild(Side.PLAYER, type))

                val openIdx = fort.slots.indexOfFirst { it.state == SlotState.EMPTY }
                assertTrue("Test fort needs open slot on $code", openIdx >= 0)
                val munBefore = fort.munitions
                val built = engine.buildModule(Side.PLAYER, openIdx, type)
                assertEquals("$code buildModule($type)", expected, built)
                if (!expected) {
                    assertEquals("Locked module must not spend munitions on $code", munBefore, fort.munitions, 0.001f)
                } else {
                    // Scrap immediately so open slots remain available for remaining checks
                    engine.scrapModule(Side.PLAYER, openIdx)
                    fort.munitions = 250f
                    fort.power = 150f
                }
            }

            // Target-lock works from 1-1 onward
            assertTrue("$code must allow target locking", engine.lockTarget(Side.PLAYER, Tuning.STARTER_MORTAR_SLOT, TargetIndices.CORE_REACTOR))

            // Emergency Patch unlocks on 1-5 and 1-6
            val expectPatch = code == "1-5" || code == "1-6"
            assertEquals("$code emergencyPatchUnlocked", expectPatch, engine.isEmergencyPatchUnlocked(Side.PLAYER))
            fort.core.hp = fort.core.maxHp - 50f
            assertEquals("$code triggerEmergencyPatch", expectPatch, engine.triggerEmergencyPatch(Side.PLAYER))

            // Salvo Sync unlocks on 1-6 only
            val expectSalvo = code == "1-6"
            assertEquals("$code salvoSyncUnlocked", expectSalvo, engine.isSalvoSyncUnlocked(Side.PLAYER))
            assertEquals("$code triggerSalvoSync", expectSalvo, engine.triggerSalvoSync(Side.PLAYER))

            // Tier-2 upgrades unlock on 1-6 only
            val expectTier2 = code == "1-6"
            assertEquals("$code tier2UpgradesUnlocked", expectTier2, engine.isTier2UpgradeUnlocked(Side.PLAYER))
            assertEquals("$code canAffordUpgrade", expectTier2, engine.canAffordUpgrade(Side.PLAYER, Tuning.STARTER_DYNAMO_SLOT))
            assertEquals("$code upgradeModule", expectTier2, engine.upgradeModule(Side.PLAYER, Tuning.STARTER_DYNAMO_SLOT))
        }
    }

    @Test
    fun chapterOneAiRespectsStageUnlockGatingDuringLiveMatch() {
        val engine = BastionEngine(seed = 777L)
        engine.startCampaignLevel("1-1", seed = 777L, playerAiCommander = CommanderId.GRAND_MARSHAL)

        // Run 45 seconds of AI vs AI on 1-1 (only LIGHT_MORTAR buildable; no abilities or Tier-2)
        repeat(60 * 45) {
            if (engine.state.phase == GamePhase.PLAYING) {
                engine.stepFixed(Tuning.FIXED_TIMESTEP)
            }
        }

        for (fort in listOf(engine.state.playerFort, engine.state.rivalFort)) {
            assertEquals("1-1 AI must never use Salvo Sync", 0, fort.salvoSyncUses)
            assertEquals("1-1 AI must never use Emergency Patch", 0, fort.emergencyPatchUses)
            for (slot in fort.slots) {
                if (slot.state == SlotState.READY || slot.state == SlotState.BUILDING) {
                    assertEquals("1-1 must never upgrade to Tier 2", 1, slot.tier)
                    assertFalse("1-1 must never start upgrading", slot.upgrading)
                    // Starter Dynamo in slot 0 is pre-built; all other slots may only contain LIGHT_MORTAR
                    if (slot.index != Tuning.STARTER_DYNAMO_SLOT) {
                        assertEquals("1-1 AI may only build Light Mortars", ModuleType.LIGHT_MORTAR, slot.moduleType)
                    }
                }
            }
        }
    }

    @Test
    fun chapterTwoWindCurvesMortarsReliablyWhileKeepingDirectCannonsWindImmune() {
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
        val windSamples = listOf(-1.0f, -0.8f, -0.55f, 0f, 0.45f, 0.8f, 1.0f)

        // 1. Direct Cannon is 100% wind-immune across all winds
        val pFront = playerSlots[2]
        val calmCannon = BastionBallistics.solveArc(pFront.muzzleX, pFront.muzzleY, rivalCore.centerX, rivalCore.centerY, highArc = false, windForce = 0f)
        for (wind in windSamples) {
            val windCannon = BastionBallistics.solveArc(pFront.muzzleX, pFront.muzzleY, rivalCore.centerX, rivalCore.centerY, highArc = false, windForce = wind)
            assertEquals("Direct Cannon windAccelX must stay 0", 0f, windCannon.windAccelX, 0f)
            assertEquals("Direct Cannon vx must be wind-immune", calmCannon.vx, windCannon.vx, 0.0001f)
            assertEquals("Direct Cannon vy must be wind-immune", calmCannon.vy, windCannon.vy, 0.0001f)
            assertEquals("Direct Cannon flightTime must be wind-immune", calmCannon.flightTime, windCannon.flightTime, 0.0001f)
        }

        // 2. Mortar flight timing responds to headwind (slower) vs tailwind (faster), and path visibly curves
        val calmMortar = BastionBallistics.solveArc(pFront.muzzleX, pFront.muzzleY, rivalCore.centerX, rivalCore.centerY, highArc = true, windForce = 0f)
        val headwindMortar = BastionBallistics.solveArc(pFront.muzzleX, pFront.muzzleY, rivalCore.centerX, rivalCore.centerY, highArc = true, windForce = -0.8f)
        val tailwindMortar = BastionBallistics.solveArc(pFront.muzzleX, pFront.muzzleY, rivalCore.centerX, rivalCore.centerY, highArc = true, windForce = 0.8f)

        assertTrue(
            "Headwind (${headwindMortar.flightTime}s) must slow Mortar vs calm (${calmMortar.flightTime}s)",
            headwindMortar.flightTime > calmMortar.flightTime + 0.10f,
        )
        assertTrue(
            "Tailwind (${tailwindMortar.flightTime}s) must hasten Mortar vs calm (${calmMortar.flightTime}s)",
            tailwindMortar.flightTime < calmMortar.flightTime - 0.10f,
        )
        // Mid-flight X position diverges visibly under wind acceleration
        val (midCalmX, _) = BastionBallistics.positionAt(pFront.muzzleX, pFront.muzzleY, calmMortar, calmMortar.flightTime * 0.5f)
        val (midHeadX, _) = BastionBallistics.positionAt(pFront.muzzleX, pFront.muzzleY, headwindMortar, headwindMortar.flightTime * 0.5f)
        val (midTailX, _) = BastionBallistics.positionAt(pFront.muzzleX, pFront.muzzleY, tailwindMortar, tailwindMortar.flightTime * 0.5f)
        assertTrue("Headwind midpoint X ($midHeadX) should arc visibly ahead of calm ($midCalmX)", midHeadX > midCalmX + 20f)
        assertTrue("Tailwind midpoint X ($midTailX) should trail calm ($midCalmX) before whipping forward", midTailX < midCalmX - 20f)

        // 3. Every slot-to-target pair (both PLAYER -> RIVAL and RIVAL -> PLAYER) lands reliably (< 1.0u) at 240 Hz
        val playerCore = FortLayout.corePlacementFor(Side.PLAYER)
        val emptyPlayerFort = FortState(
            side = Side.PLAYER,
            core = playerCore,
            slots = playerSlots.map { FortSlot(it.slotIndex, it) },
        )
        val playerTargets = playerSlots.map { Triple(it.slotIndex, it.centerX, it.centerY) } +
            Triple(TargetIndices.CORE_REACTOR, playerCore.centerX, playerCore.centerY)

        for (wind in windSamples) {
            for (i in playerSlots.indices) {
                val pFrom = playerSlots[i]
                val rFrom = rivalSlots[i]
                for (j in targets.indices) {
                    val (rTargetIdx, rtx, rty) = targets[j]
                    val (pTargetIdx, ptx, pty) = playerTargets[j]

                    val pSol = BastionBallistics.solveArc(pFrom.muzzleX, pFrom.muzzleY, rtx, rty, highArc = true, windForce = wind)
                    val rSolMirrored = BastionBallistics.solveArc(rFrom.muzzleX, rFrom.muzzleY, ptx, pty, highArc = true, windForce = -wind)
                    assertEquals(
                        "Mirror symmetry: player flightTime(+$wind) must match rival flightTime(${-wind})",
                        pSol.flightTime,
                        rSolMirrored.flightTime,
                        0.001f,
                    )

                    for ((owner, from, targetIdx, tx, ty, defenderFort) in listOf(
                        Tuple6(Side.PLAYER, pFrom, rTargetIdx, rtx, rty, emptyRivalFort),
                        Tuple6(Side.RIVAL, rFrom, pTargetIdx, ptx, pty, emptyPlayerFort),
                    )) {
                        val sol = BastionBallistics.solveArc(from.muzzleX, from.muzzleY, tx, ty, highArc = true, windForce = wind)
                        assertTrue("Windy Mortar apex (${sol.apexY}) must stay below HUD bar", sol.apexY <= 475f)
                        val (ax, ay) = BastionBallistics.positionAt(from.muzzleX, from.muzzleY, sol, sol.flightTime)
                        assertEquals("Analytic X landing ($owner, wind=$wind)", tx, ax, 0.05f)
                        assertEquals("Analytic Y landing ($owner, wind=$wind)", ty, ay, 0.05f)

                        val proj = ProjectileState(
                            id = 1,
                            owner = owner,
                            sourceSlotIndex = from.slotIndex,
                            targetIndex = targetIdx,
                            kind = ProjectileKind.MORTAR,
                            x = from.muzzleX,
                            y = from.muzzleY,
                            vx = sol.vx,
                            vy = sol.vy,
                            damage = Tuning.MORTAR_DAMAGE,
                            splashDamage = 0f,
                            highArc = true,
                            bypassesFrontShield = true,
                            targetX = tx,
                            targetY = ty,
                            expectedFlightTime = sol.flightTime,
                        )
                        var outcome: BastionBallistics.StepOutcome = BastionBallistics.StepOutcome.InFlight
                        var steps = 0
                        while (outcome is BastionBallistics.StepOutcome.InFlight && steps < 400) {
                            outcome = BastionBallistics.stepProjectile(proj, Tuning.FIXED_TIMESTEP, defenderFort, windForce = wind)
                            steps++
                        }
                        assertTrue(
                            "Expected Impact ($owner, wind=$wind) for ${from.slotIndex}->$targetIdx, got $outcome",
                            outcome is BastionBallistics.StepOutcome.Impact,
                        )
                        val impact = outcome as BastionBallistics.StepOutcome.Impact
                        assertTrue("Impact error < 1.0u ($owner, wind=$wind)", hypot(impact.x - tx, impact.y - ty) < 1.0f)
                    }
                }
            }
        }
    }

    @Test
    fun chapterTwoWindStageStillAllowsFlakInterceptionAndReliableLandingInEngine() {
        val engine = BastionEngine(seed = 808L)
        engine.startCampaignLevel("2-2", seed = 808L) // Headwind -0.55f, Rival starts with Flak on slot 5
        assertEquals(-0.55f, engine.state.windForce, 0.001f)
        assertEquals(ChapterTheme.WINDY_RIDGE, engine.state.chapterTheme)

        // Suppress rival weapons to isolate player Mortar -> rival Flak interaction in wind
        for (slot in engine.state.rivalFort.slots) {
            if (slot.isOperationalWeapon) slot.reloadTimer = 99f
        }
        engine.state.playerFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 0.1f
        assertTrue(engine.lockTarget(Side.PLAYER, Tuning.STARTER_MORTAR_SLOT, TargetIndices.CORE_REACTOR))

        repeat(240) { engine.stepFixed(Tuning.FIXED_TIMESTEP) }
        assertTrue("Rival Flak must still intercept wind-curved Mortar", engine.state.rivalFort.shellsInterceptedByUs >= 1)

        // Now test 2-1 (tailwind +0.45f, no Rival Flak): player Mortar lands reliably on Rival Core
        val engine2 = BastionEngine(seed = 809L)
        engine2.startCampaignLevel("2-1", seed = 809L)
        for (slot in engine2.state.rivalFort.slots) {
            if (slot.isOperationalWeapon) slot.reloadTimer = 99f
        }
        engine2.state.playerFort.slots[Tuning.STARTER_MORTAR_SLOT].reloadTimer = 0.1f
        assertTrue(engine2.lockTarget(Side.PLAYER, Tuning.STARTER_MORTAR_SLOT, TargetIndices.CORE_REACTOR))
        val coreBefore = engine2.state.rivalFort.core.hp

        repeat(240) { engine2.stepFixed(Tuning.FIXED_TIMESTEP) }
        assertTrue("Wind-curved Mortar must reliably deal damage in 2-1", engine2.state.rivalFort.core.hp < coreBefore)
    }

    @Test
    fun chapterThreeTriggersEarlyOverdriveAndSpawnsFortifiedTierTwoBays() {
        val engine = BastionEngine(seed = 909L)
        engine.startCampaignLevel("3-6", seed = 909L) // Grand Boss: 90s Overdrive, 650 HP Core, all 6 bays Tier 2

        assertEquals(MatchMode.CAMPAIGN, engine.state.matchMode)
        assertEquals(ChapterTheme.BRASS_FOUNDRY, engine.state.chapterTheme)
        assertTrue(engine.state.isBossStage)
        assertEquals(90f, engine.state.overdriveStartSeconds, 0.001f)
        assertEquals(650f, engine.state.rivalFort.core.maxHp, 0.01f)

        // Verify all 6 rival bays start READY at Tier 2 with scaled HP and full Tier-2 Shield Barrier
        for (slot in engine.state.rivalFort.slots) {
            assertEquals(SlotState.READY, slot.state)
            assertEquals(2, slot.tier)
            assertTrue("Tier-2 bay maxHp must exceed baseHp", slot.maxHp > slot.moduleType!!.baseHp)
        }
        val expectedShieldCap = Tuning.SHIELD_BARRIER_HP * Tuning.UPGRADE_OUTPUT_MULTIPLIER
        assertEquals(expectedShieldCap, engine.state.rivalFort.shieldBarrierMaxHp, 0.01f)
        assertEquals(expectedShieldCap, engine.state.rivalFort.shieldBarrierHp, 0.01f)
        assertTrue(engine.state.rivalFort.hasActiveShieldBarrier())

        // Suppress combat to verify exact 90.0s Overdrive trigger (60s earlier than standard 150s!)
        fun suppressCombat() {
            engine.state.playerFort.salvoSyncCooldown = 99f
            engine.state.rivalFort.salvoSyncCooldown = 99f
            engine.state.playerFort.slots.forEach { if (it.isOperationalWeapon) it.reloadTimer = 10f }
            engine.state.rivalFort.slots.forEach { if (it.isOperationalWeapon) it.reloadTimer = 10f }
        }
        repeat((89.5f / Tuning.FIXED_TIMESTEP).toInt()) {
            suppressCombat()
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertFalse("3-6 Overdrive must not trigger before 90s", engine.state.overdriveActive)

        repeat(60) {
            suppressCombat()
            engine.stepFixed(Tuning.FIXED_TIMESTEP)
        }
        assertTrue("3-6 Overdrive must trigger at 90s", engine.state.overdriveActive)
        assertTrue(engine.state.audioEvents.contains(SimAudioEvent.OVERDRIVE_START))
    }

    @Test
    fun threeStarMasteryEvaluationFollowsExactCoreHpAndParTimeCriteria() {
        val par = 150

        // Defeat always yields 0 stars
        assertEquals(0, CampaignCatalog.evaluateStars(won = false, coreHpRatio = 1.0f, elapsedSeconds = 50f, parTimeSeconds = par))

        // 1 star: win, < 60% Core HP AND > parTimeSeconds
        assertEquals(1, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 0.59f, elapsedSeconds = 151f, parTimeSeconds = par))
        assertEquals(1, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 0.10f, elapsedSeconds = 240f, parTimeSeconds = par))

        // 2 stars: win with >= 60% Core HP (even if slow) OR <= parTimeSeconds (even if < 60% HP)
        assertEquals(2, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 0.60f, elapsedSeconds = 220f, parTimeSeconds = par))
        assertEquals(2, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 0.95f, elapsedSeconds = 151f, parTimeSeconds = par))
        assertEquals(2, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 0.40f, elapsedSeconds = 150f, parTimeSeconds = par))
        assertEquals(2, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 0.849f, elapsedSeconds = 120f, parTimeSeconds = par))

        // 3 stars: win with >= 85% Core HP AND <= parTimeSeconds
        assertEquals(3, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 0.85f, elapsedSeconds = 150f, parTimeSeconds = par))
        assertEquals(3, CampaignCatalog.evaluateStars(won = true, coreHpRatio = 1.00f, elapsedSeconds = 90f, parTimeSeconds = par))

        // Non-finite inputs are handled safely
        assertEquals(1, CampaignCatalog.evaluateStars(won = true, coreHpRatio = Float.NaN, elapsedSeconds = Float.POSITIVE_INFINITY, parTimeSeconds = par))
    }

    @Test
    fun starBreakdownMatchesCoreHpAndParTimeThresholdsExactly() {
        val par = 140

        val defeat = CampaignCatalog.evaluateStarBreakdown(won = false, coreHpRatio = 0.95f, elapsedSeconds = 90f, parTimeSeconds = par)
        assertFalse(defeat.won)
        assertEquals(0, defeat.stars)
        assertEquals(95, defeat.coreHpPercent)

        val oneStar = CampaignCatalog.evaluateStarBreakdown(won = true, coreHpRatio = 0.599f, elapsedSeconds = 141f, parTimeSeconds = par)
        assertEquals(1, oneStar.stars)
        assertEquals(59, oneStar.coreHpPercent)
        assertFalse(oneStar.metTwoStarHp)
        assertFalse(oneStar.metThreeStarHp)
        assertFalse(oneStar.metParTime)

        val twoStarHpOnly = CampaignCatalog.evaluateStarBreakdown(won = true, coreHpRatio = 0.60f, elapsedSeconds = 180f, parTimeSeconds = par)
        assertEquals(2, twoStarHpOnly.stars)
        assertEquals(60, twoStarHpOnly.coreHpPercent)
        assertTrue(twoStarHpOnly.metTwoStarHp)
        assertFalse(twoStarHpOnly.metThreeStarHp)
        assertFalse(twoStarHpOnly.metParTime)

        val twoStarTimeOnly = CampaignCatalog.evaluateStarBreakdown(won = true, coreHpRatio = 0.849f, elapsedSeconds = 140f, parTimeSeconds = par)
        assertEquals(2, twoStarTimeOnly.stars)
        assertEquals(84, twoStarTimeOnly.coreHpPercent)
        assertTrue(twoStarTimeOnly.metTwoStarHp)
        assertFalse(twoStarTimeOnly.metThreeStarHp)
        assertTrue(twoStarTimeOnly.metParTime)

        val threeStar = CampaignCatalog.evaluateStarBreakdown(won = true, coreHpRatio = 0.85f, elapsedSeconds = 140f, parTimeSeconds = par)
        assertEquals(3, threeStar.stars)
        assertEquals(85, threeStar.coreHpPercent)
        assertTrue(threeStar.metTwoStarHp)
        assertTrue(threeStar.metThreeStarHp)
        assertTrue(threeStar.metParTime)
    }

    @Test
    fun unlockCalloutDetectsCh1ModulesChapterBossesFinaleAndSuppressesReplays() {
        // Chapter 1 progressive module/ability/upgrade unlocks
        val u11 = CampaignCatalog.unlockCalloutForWin("1-1", previousUnlockedIndex = 0)
        assertNotNull(u11)
        assertEquals(UnlockCalloutKind.NEW_MODULE, u11!!.kind)
        assertEquals("NEW UNLOCK!", u11.badge)
        assertTrue(u11.headline.contains("CANNON"))
        assertEquals("1-2", u11.nextLevelCode)

        val u12 = CampaignCatalog.unlockCalloutForWin("1-2", previousUnlockedIndex = 1)
        assertNotNull(u12)
        assertTrue(u12!!.headline.contains("FLAK"))

        val u13 = CampaignCatalog.unlockCalloutForWin("1-3", previousUnlockedIndex = 2)
        assertNotNull(u13)
        assertTrue(u13!!.headline.contains("SHIELD"))

        val u14 = CampaignCatalog.unlockCalloutForWin("1-4", previousUnlockedIndex = 3)
        assertNotNull(u14)
        assertTrue(u14!!.headline.contains("REPAIR"))
        assertTrue(u14.headline.contains("PATCH"))

        val u15 = CampaignCatalog.unlockCalloutForWin("1-5", previousUnlockedIndex = 4)
        assertNotNull(u15)
        assertTrue(u15!!.headline.contains("DYNAMO"))
        assertTrue(u15.headline.contains("SALVO"))
        assertTrue(u15.headline.contains("T2"))

        // Chapter bosses unlock new chapters
        val u16 = CampaignCatalog.unlockCalloutForWin("1-6", previousUnlockedIndex = 5)
        assertNotNull(u16)
        assertEquals(UnlockCalloutKind.NEW_CHAPTER, u16!!.kind)
        assertTrue(u16.headline.contains("CH 2"))
        assertEquals("2-1", u16.nextLevelCode)

        val u26 = CampaignCatalog.unlockCalloutForWin("2-6", previousUnlockedIndex = 11)
        assertNotNull(u26)
        assertEquals(UnlockCalloutKind.NEW_CHAPTER, u26!!.kind)
        assertTrue(u26.headline.contains("CH 3"))
        assertEquals("3-1", u26.nextLevelCode)

        // Ch 2 and Ch 3 non-boss stages do not unlock new mechanics
        assertNull(CampaignCatalog.unlockCalloutForWin("2-1", previousUnlockedIndex = 6))
        assertNull(CampaignCatalog.unlockCalloutForWin("3-3", previousUnlockedIndex = 14))

        // Replays suppress duplicate NEW UNLOCK! banners
        assertNull(CampaignCatalog.unlockCalloutForWin("1-1", previousUnlockedIndex = 1))
        assertNull(CampaignCatalog.unlockCalloutForWin("1-6", previousUnlockedIndex = 6))
        assertNull(CampaignCatalog.unlockCalloutForWin("2-6", previousUnlockedIndex = 12))

        // 3-6 Grand Boss shows CAMPAIGN COMPLETE! on first clear, null on replay
        val finale = CampaignCatalog.unlockCalloutForWin("3-6", previousUnlockedIndex = 17, previouslyCleared = false)
        assertNotNull(finale)
        assertEquals(UnlockCalloutKind.CAMPAIGN_COMPLETE, finale!!.kind)
        assertNull(finale.nextLevelCode)
        assertNull(CampaignCatalog.unlockCalloutForWin("3-6", previousUnlockedIndex = 17, previouslyCleared = true))
    }

    @Test
    fun stageIntroCalloutSummarizesNewToyWindOrOverdrive() {
        assertEquals("MORTAR + TARGET LOCK", CampaignCatalog.stageIntroCallout(CampaignCatalog.levelByCode("1-1")))
        assertEquals("NEW: FLAK TURRET", CampaignCatalog.stageIntroCallout(CampaignCatalog.levelByCode("1-3")))
        assertEquals("BOSS: SALVO + TIER 2", CampaignCatalog.stageIntroCallout(CampaignCatalog.levelByCode("1-6")))
        assertEquals("TAILWIND 45%", CampaignCatalog.stageIntroCallout(CampaignCatalog.levelByCode("2-1")))
        assertEquals("BOSS  |  HEADWIND 80%", CampaignCatalog.stageIntroCallout(CampaignCatalog.levelByCode("2-6")))
        assertEquals("OVERDRIVE 02:00", CampaignCatalog.stageIntroCallout(CampaignCatalog.levelByCode("3-1")))
        assertEquals("GRAND BOSS  |  OD 01:30", CampaignCatalog.stageIntroCallout(CampaignCatalog.levelByCode("3-6")))
    }

    @Test
    fun engineComputesCampaignEarnedStarsOnVictoryAndDefeat() {
        // 3-star victory: 90% Core HP and elapsed <= par
        val engine3 = BastionEngine(seed = 31L)
        engine3.startCampaignLevel("1-1", seed = 31L)
        engine3.state.playerFort.core.hp = engine3.state.playerFort.core.maxHp * 0.90f
        engine3.state.rivalFort.core.hp = 0f
        engine3.stepFixed(Tuning.FIXED_TIMESTEP)
        assertEquals(GamePhase.VICTORY, engine3.state.phase)
        assertEquals(3, engine3.state.earnedStars)

        // 1-star victory: 50% Core HP and elapsed > par
        val engine1 = BastionEngine(seed = 32L)
        engine1.startCampaignLevel("1-1", seed = 32L)
        engine1.state.elapsedSeconds = engine1.state.parTimeSeconds + 15f
        engine1.state.playerFort.core.hp = engine1.state.playerFort.core.maxHp * 0.50f
        engine1.state.rivalFort.core.hp = 0f
        engine1.stepFixed(Tuning.FIXED_TIMESTEP)
        assertEquals(GamePhase.VICTORY, engine1.state.phase)
        assertEquals(1, engine1.state.earnedStars)

        // Defeat: 0 stars
        val engineDefeat = BastionEngine(seed = 33L)
        engineDefeat.startCampaignLevel("1-1", seed = 33L)
        engineDefeat.state.playerFort.core.hp = 0f
        engineDefeat.stepFixed(Tuning.FIXED_TIMESTEP)
        assertEquals(GamePhase.DEFEAT, engineDefeat.state.phase)
        assertEquals(0, engineDefeat.state.earnedStars)
    }

    @Test
    fun allEighteenCampaignLevelsRunCleanlyToCompletionWithoutStalls() {
        val maxTicks = (420f / Tuning.FIXED_TIMESTEP).toInt()
        for (level in CampaignCatalog.levels) {
            val seed = 20_000L + level.levelIndex * 1009L
            val engine = BastionEngine(seed)
            engine.startCampaignLevel(
                level = level,
                seed = seed,
                playerAiCommander = CommanderId.GRAND_MARSHAL,
            )

            var ticks = 0
            while (engine.state.phase == GamePhase.PLAYING && ticks < maxTicks) {
                engine.stepFixed(Tuning.FIXED_TIMESTEP)
                if (ticks % 60 == 0) {
                    engine.state.clearAudioEvents()
                    engine.state.vfxEvents.clear()
                }
                ticks++
            }

            assertTrue(
                "Campaign level ${level.code} (${level.name}) must finish cleanly without stalling",
                engine.state.phase == GamePhase.VICTORY || engine.state.phase == GamePhase.DEFEAT,
            )
            assertNotNull("Campaign level ${level.code} must have a winner", engine.state.winner)
            if (engine.state.winner == Side.PLAYER) {
                assertTrue("Campaign victory on ${level.code} must award 1..3 stars", engine.state.earnedStars in 1..3)
            } else {
                assertEquals("Campaign defeat on ${level.code} must award 0 stars", 0, engine.state.earnedStars)
            }
        }
    }

    @Test
    fun startingSkirmishAfterCampaignStageResetsAllCampaignOverridesCleanly() {
        val engine = BastionEngine(seed = 42L)
        engine.startCampaignLevel("1-1", seed = 42L)
        assertEquals(MatchMode.CAMPAIGN, engine.state.matchMode)
        assertFalse(engine.isSalvoSyncUnlocked(Side.PLAYER))

        engine.startCampaignLevel("2-6", seed = 43L)
        assertEquals(-0.80f, engine.state.windForce, 0.001f)

        engine.startCampaignLevel("3-6", seed = 44L)
        assertEquals(90f, engine.state.overdriveStartSeconds, 0.001f)
        assertEquals(650f, engine.state.rivalFort.core.maxHp, 0.01f)

        // Switching back to Skirmish restores symmetric 500 HP forts, zero wind, 150s Overdrive, and full unlocks
        engine.startMatch(rivalCommander = CommanderId.ECO_BARON, seed = 45L)
        assertEquals(MatchMode.SKIRMISH, engine.state.matchMode)
        assertNull(engine.state.campaignLevelCode)
        assertEquals(-1, engine.state.campaignLevelIndex)
        assertEquals(0f, engine.state.windForce, 0f)
        assertEquals(Tuning.OVERDRIVE_START_SECONDS, engine.state.overdriveStartSeconds, 0f)
        assertEquals(Tuning.CORE_REACTOR_HP, engine.state.rivalFort.core.maxHp, 0f)
        assertTrue(engine.isSalvoSyncUnlocked(Side.PLAYER))
        assertTrue(engine.isEmergencyPatchUnlocked(Side.PLAYER))
        assertTrue(engine.isTier2UpgradeUnlocked(Side.PLAYER))
        for (type in ModuleType.entries) {
            assertTrue("Skirmish must unlock $type", engine.isModuleUnlocked(Side.PLAYER, type))
        }
    }

    private data class Tuple6<A, B, C, D, E, F>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E,
        val sixth: F,
    )
}
