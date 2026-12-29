package com.happypuppy.bastionsalvo.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BastionAiAndSoakTest {

    @Test
    fun allSixCommandersHaveValidDistinctProfiles() {
        assertEquals(6, CommanderId.entries.size)
        assertEquals(6, CommanderCatalog.profiles.size)

        val names = CommanderCatalog.profiles.map { it.displayName }.toSet()
        assertEquals(
            setOf("Cadet", "Shell Rusher", "Iron Turtle", "Flak Ace", "Eco Baron", "Grand Marshal"),
            names,
        )

        for (profile in CommanderCatalog.profiles) {
            assertTrue(
                "${profile.displayName} think interval must stay within fair bounds",
                profile.thinkIntervalSeconds in Tuning.AI_THINK_INTERVAL_MIN_SECONDS..Tuning.AI_THINK_INTERVAL_MAX_SECONDS,
            )
        }
    }

    @Test
    fun playerAndAiObeyIdenticalEconomyBuildAndCooldownRules() {
        val engine = BastionEngine(seed = 404L)
        engine.startMatch(
            rivalCommander = CommanderId.GRAND_MARSHAL,
            seed = 404L,
            playerAiCommander = CommanderId.GRAND_MARSHAL,
        )

        // Step 60 seconds and audit invariants every 1 second
        for (sec in 1..60) {
            repeat(60) { engine.stepFixed(Tuning.FIXED_TIMESTEP) }
            if (engine.state.phase != GamePhase.PLAYING) break

            for (fort in listOf(engine.state.playerFort, engine.state.rivalFort)) {
                assertTrue("Munitions must never go negative (${fort.side})", fort.munitions >= -0.01f)
                assertTrue("Power must never go negative (${fort.side})", fort.power >= -0.01f)
                assertTrue("Munitions must respect cap (${fort.side})", fort.munitions <= Tuning.MAX_MUNITIONS + 0.01f)
                assertTrue("Power must respect cap (${fort.side})", fort.power <= Tuning.MAX_POWER + 0.01f)
                assertTrue(
                    "Spent munitions (${fort.totalMunitionsSpent}) cannot exceed earned (${fort.totalMunitionsEarned}) + scrap tolerance",
                    fort.totalMunitionsSpent <= fort.totalMunitionsEarned + 120f,
                )
                assertTrue(
                    "Spent power (${fort.totalPowerSpent}) cannot exceed earned (${fort.totalPowerEarned}) + scrap tolerance",
                    fort.totalPowerSpent <= fort.totalPowerEarned + 80f,
                )
                assertTrue(
                    "Salvo cooldown must never exceed Tuning constant",
                    fort.salvoSyncCooldown <= Tuning.SALVO_SYNC_COOLDOWN_SECONDS + 0.01f,
                )
                assertTrue(
                    "Emergency Patch cooldown must never exceed Tuning constant",
                    fort.emergencyPatchCooldown <= Tuning.EMERGENCY_PATCH_COOLDOWN_SECONDS + 0.01f,
                )
                for (slot in fort.slots) {
                    if (slot.state == SlotState.BUILDING) {
                        val expected = slot.moduleType!!.buildTimeSeconds
                        assertEquals("Build duration must match ModuleType for both sides", expected, slot.buildDuration, 0.001f)
                    }
                }
            }
        }

        // Verify exact identical economy rates when both forts have identical Dynamo counts
        val passiveEngine = BastionEngine(seed = 505L)
        passiveEngine.startMatch(rivalCommander = CommanderId.CADET, seed = 505L)
        assertEquals(
            passiveEngine.state.playerFort.munitionsPerSec(false),
            passiveEngine.state.rivalFort.munitionsPerSec(false),
            0.0001f,
        )
        assertEquals(
            passiveEngine.state.playerFort.powerPerSec(false),
            passiveEngine.state.rivalFort.powerPerSec(false),
            0.0001f,
        )
        assertEquals(
            passiveEngine.state.playerFort.munitionsPerSec(true),
            passiveEngine.state.rivalFort.munitionsPerSec(true),
            0.0001f,
        )
    }

    @Test
    fun hundredMatchHeadlessAiVsAiSoakMeetsTargetDurationWithZeroStalls() {
        val commanders = CommanderId.entries
        val totalMatches = 100
        val maxMatchSeconds = 420f // 7:00 hard stall guard
        val maxTicks = (maxMatchSeconds / Tuning.FIXED_TIMESTEP).toInt()

        var stalls = 0
        var totalDurationSeconds = 0.0
        var minDuration = Float.MAX_VALUE
        var maxDuration = 0f
        var overdriveCount = 0
        var totalFlakIntercepts = 0
        var totalShieldBlocks = 0
        var totalSalvoSyncs = 0
        val winsByCommander = mutableMapOf<CommanderId, Int>()
        val gamesByCommander = mutableMapOf<CommanderId, Int>()

        // Balanced ordered round-robin across all 30 distinct (player, rival) commander pairs
        val allPairs = buildList {
            for (p in commanders) {
                for (r in commanders) {
                    if (p != r) add(p to r)
                }
            }
        }

        for (matchIdx in 0 until totalMatches) {
            val (playerCmd, rivalCmd) = allPairs[matchIdx % allPairs.size]
            val seed = 10_000L + matchIdx * 7919L

            val engine = BastionEngine(seed)
            engine.startMatch(
                rivalCommander = rivalCmd,
                seed = seed,
                playerAiCommander = playerCmd,
            )

            var ticks = 0
            while (engine.state.phase == GamePhase.PLAYING && ticks < maxTicks) {
                engine.stepFixed(Tuning.FIXED_TIMESTEP)
                // Drain event buffers periodically so soak test mimics live game loop memory profile
                if (ticks % 60 == 0) {
                    engine.state.audioEvents.clear()
                    engine.state.vfxEvents.clear()
                }
                ticks++
            }

            if (engine.state.phase == GamePhase.PLAYING || engine.state.winner == null) {
                stalls++
            } else {
                val dur = engine.state.elapsedSeconds
                totalDurationSeconds += dur
                if (dur < minDuration) minDuration = dur
                if (dur > maxDuration) maxDuration = dur
                if (engine.state.overdriveActive) overdriveCount++

                totalFlakIntercepts += engine.state.playerFort.shellsInterceptedByUs +
                    engine.state.rivalFort.shellsInterceptedByUs
                totalShieldBlocks += engine.state.playerFort.cannonHitsBlockedByShield +
                    engine.state.rivalFort.cannonHitsBlockedByShield
                totalSalvoSyncs += engine.state.playerFort.salvoSyncUses +
                    engine.state.rivalFort.salvoSyncUses

                gamesByCommander[playerCmd] = (gamesByCommander[playerCmd] ?: 0) + 1
                gamesByCommander[rivalCmd] = (gamesByCommander[rivalCmd] ?: 0) + 1
                val winningCmd = if (engine.state.winner == Side.PLAYER) playerCmd else rivalCmd
                winsByCommander[winningCmd] = (winsByCommander[winningCmd] ?: 0) + 1
            }
        }

        val avgDuration = (totalDurationSeconds / (totalMatches - stalls).coerceAtLeast(1)).toFloat()
        println(
            "SOAK_REPORT matches=$totalMatches stalls=$stalls avg=${"%.1f".format(avgDuration)}s " +
                "min=${"%.1f".format(minDuration)}s max=${"%.1f".format(maxDuration)}s " +
                "overdrive=$overdriveCount/$totalMatches flak=$totalFlakIntercepts " +
                "shieldBlocks=$totalShieldBlocks salvoSyncs=$totalSalvoSyncs",
        )
        for (cmd in commanders) {
            val g = gamesByCommander[cmd] ?: 0
            val w = winsByCommander[cmd] ?: 0
            val pct = if (g > 0) (100.0 * w / g) else 0.0
            println("  ${cmd.displayName}: $w/$g (${"%.1f".format(pct)}%)")
        }

        assertEquals("Zero stalls allowed across 100 headless matches", 0, stalls)
        assertTrue(
            "Average match duration (${"%.1f".format(avgDuration)}s) must be >= 150s (2.5 min)",
            avgDuration >= Tuning.TARGET_MATCH_MIN_SECONDS,
        )
        assertTrue(
            "Average match duration (${"%.1f".format(avgDuration)}s) must be <= 270s (4.5 min)",
            avgDuration <= Tuning.TARGET_MATCH_MAX_SECONDS,
        )
        assertTrue("Max match duration (${"%.1f".format(maxDuration)}s) must stay well below 6:00", maxDuration <= 360f)
        assertTrue("Flak interceptions must actively occur in soak matches", totalFlakIntercepts > 0)
        assertTrue("Shield Dome blocks must actively occur in soak matches", totalShieldBlocks > 0)
        assertTrue("Salvo Sync must be actively used by AI commanders", totalSalvoSyncs > 0)

        // Verify smooth non-decreasing progression across all 6 rival commanders (zero tier-4 spike)
        val rates = commanders.map { cmd ->
            val g = (gamesByCommander[cmd] ?: 1).coerceAtLeast(1)
            (winsByCommander[cmd] ?: 0).toDouble() / g.toDouble()
        }
        for (i in 0 until rates.size - 1) {
            assertTrue(
                "Tier ${i + 2} (${commanders[i + 1].displayName}=${"%.1f".format(rates[i + 1] * 100)}%) " +
                    "must not drop below Tier ${i + 1} (${commanders[i].displayName}=${"%.1f".format(rates[i] * 100)}%)",
                rates[i + 1] >= rates[i] - 0.03,
            )
        }
        assertTrue("Grand Marshal should stay below unbeatable 95% ceiling", rates.last() <= 0.95)

        // Verify higher-tier Grand Marshal outperforms beginner Cadet over a 20-match head-to-head
        var marshalWins = 0
        for (i in 0 until 20) {
            val seed = 50_000L + i * 3571L
            val engine = BastionEngine(seed)
            val marshalIsPlayer = i % 2 == 0
            engine.startMatch(
                rivalCommander = if (marshalIsPlayer) CommanderId.CADET else CommanderId.GRAND_MARSHAL,
                seed = seed,
                playerAiCommander = if (marshalIsPlayer) CommanderId.GRAND_MARSHAL else CommanderId.CADET,
            )
            var t = 0
            while (engine.state.phase == GamePhase.PLAYING && t < maxTicks) {
                engine.stepFixed(Tuning.FIXED_TIMESTEP)
                if (t % 60 == 0) {
                    engine.state.audioEvents.clear()
                    engine.state.vfxEvents.clear()
                }
                t++
            }
            assertNotNull("Head-to-head match must finish cleanly", engine.state.winner)
            val winnerIsMarshal = (marshalIsPlayer && engine.state.winner == Side.PLAYER) ||
                (!marshalIsPlayer && engine.state.winner == Side.RIVAL)
            if (winnerIsMarshal) marshalWins++
        }
        println("HEAD_TO_HEAD Grand Marshal vs Cadet: $marshalWins/20")
        assertTrue("Grand Marshal should beat Cadet in at least 13/20 fair matches (got $marshalWins)", marshalWins >= 13)
    }
}
