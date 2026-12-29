package com.happypuppy.bastionsalvo.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Headless balance soak across all 18 handcrafted Campaign stages (`1-1` through `3-6`).
 *
 * Plays deterministic batches with fair, non-cheating baseline player AIs (no economy, reload,
 * or build-time cheats) to measure:
 * - clear times, stalls (must be zero past 5:00 / 300s), and Overdrive frequency
 * - win rates and 1/2/3-star distributions per stage
 * - smooth difficulty ramp across Chapter 1 -> Chapter 2 -> Chapter 3
 */
class CampaignBalanceSoakTest {

    @Test
    fun eighteenLevelCampaignBalanceSoakMeetsPacingDifficultyAndStarTargets() {
        val matchesPerLevel = 12
        val maxMatchSeconds = 300f // Hard 5:00 stalemate ceiling
        val maxTicks = (maxMatchSeconds / Tuning.FIXED_TIMESTEP).toInt()

        val allStats = ArrayList<LevelSoakStats>(CampaignCatalog.levels.size)
        var totalStalls = 0

        println("CAMPAIGN_SOAK_REPORT matchesPerLevel=$matchesPerLevel playerAi=Grand Marshal")
        println(
            "CODE | NAME                 | CMD           | W/N    | WIN%  | AVG_W  | MIN-MAX_W     | PAR  | STARS(0/1/2/3) | AVG_STARS | AVG_HP% | OD%",
        )

        for (level in CampaignCatalog.levels) {
            var wins = 0
            var stalls = 0
            var odCount = 0
            var winDurationSum = 0.0
            var minWinDur = Float.MAX_VALUE
            var maxWinDur = 0f
            var allDurationSum = 0.0
            var maxAnyDur = 0f
            var winHpSum = 0.0
            var starsSum = 0
            val starCounts = IntArray(4)

            for (i in 0 until matchesPerLevel) {
                val seed = 70_000L + level.levelIndex * 10_007L + i * 3571L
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

                if (engine.state.phase == GamePhase.PLAYING || engine.state.winner == null) {
                    stalls++
                    totalStalls++
                    continue
                }

                val dur = engine.state.elapsedSeconds
                allDurationSum += dur
                if (dur > maxAnyDur) maxAnyDur = dur
                if (engine.state.overdriveActive) odCount++

                val won = engine.state.winner == Side.PLAYER
                val stars = engine.state.earnedStars.coerceIn(0, 3)
                starCounts[stars]++
                starsSum += stars

                if (won) {
                    wins++
                    winDurationSum += dur
                    if (dur < minWinDur) minWinDur = dur
                    if (dur > maxWinDur) maxWinDur = dur
                    winHpSum += engine.state.playerFort.core.hpRatio.toDouble()
                }
            }

            val completed = (matchesPerLevel - stalls).coerceAtLeast(1)
            val stats = LevelSoakStats(
                level = level,
                matches = matchesPerLevel,
                wins = wins,
                stalls = stalls,
                winRate = wins.toFloat() / matchesPerLevel.toFloat(),
                avgWinSeconds = if (wins > 0) (winDurationSum / wins).toFloat() else 0f,
                minWinSeconds = if (wins > 0) minWinDur else 0f,
                maxWinSeconds = if (wins > 0) maxWinDur else 0f,
                avgAllSeconds = (allDurationSum / completed).toFloat(),
                maxAnySeconds = maxAnyDur,
                avgStarsOnWin = if (wins > 0) starsSum.toFloat() / wins.toFloat() else 0f,
                avgStarsAll = starsSum.toFloat() / matchesPerLevel.toFloat(),
                avgWinHpRatio = if (wins > 0) (winHpSum / wins).toFloat() else 0f,
                odRate = odCount.toFloat() / completed.toFloat(),
                starCounts = starCounts,
            )
            allStats.add(stats)

            println(
                "%-4s | %-20s | %-13s | %2d/%-2d  | %4.0f%% | %5.1fs | %5.1f-%5.1fs | %3ds | %2d/%2d/%2d/%2d    | %5.2f     | %5.1f%%  | %3.0f%%".format(
                    level.code,
                    level.name,
                    level.rivalCommander.displayName,
                    wins,
                    matchesPerLevel,
                    stats.winRate * 100f,
                    stats.avgWinSeconds,
                    stats.minWinSeconds,
                    stats.maxWinSeconds,
                    level.parTimeSeconds,
                    starCounts[0],
                    starCounts[1],
                    starCounts[2],
                    starCounts[3],
                    stats.avgStarsOnWin,
                    stats.avgWinHpRatio * 100f,
                    stats.odRate * 100f,
                ),
            )
        }

        // Chapter summaries
        val ch1 = allStats.filter { it.level.chapter == ChapterTheme.SUNLIT_MEADOW }
        val ch2 = allStats.filter { it.level.chapter == ChapterTheme.WINDY_RIDGE }
        val ch3 = allStats.filter { it.level.chapter == ChapterTheme.BRASS_FOUNDRY }
        val ch1AvgDur = ch1.map { it.avgAllSeconds }.average()
        val ch2AvgDur = ch2.map { it.avgAllSeconds }.average()
        val ch3AvgDur = ch3.map { it.avgAllSeconds }.average()
        val ch1AvgWin = ch1.map { it.winRate }.average()
        val ch2AvgWin = ch2.map { it.winRate }.average()
        val ch3AvgWin = ch3.map { it.winRate }.average()
        println(
            "CHAPTER_SUMMARY " +
                "Ch1(avgDur=%.1fs, win=%.0f%%) ".format(ch1AvgDur, ch1AvgWin * 100) +
                "Ch2(avgDur=%.1fs, win=%.0f%%) ".format(ch2AvgDur, ch2AvgWin * 100) +
                "Ch3(avgDur=%.1fs, win=%.0f%%)".format(ch3AvgDur, ch3AvgWin * 100),
        )

        // 1. Zero stalemates past 5:00 across all 18 levels
        assertEquals("Zero stalemates past 5:00 allowed across all 18 campaign levels", 0, totalStalls)

        // 2. Per-level pacing, winnability, and star mastery checks
        for (s in allStats) {
            val code = s.level.code
            assertTrue(
                "$code parTimeSeconds (${s.level.parTimeSeconds}s) must stay <= ${Tuning.TARGET_MATCH_MAX_SECONDS.toInt()}s",
                s.level.parTimeSeconds <= Tuning.TARGET_MATCH_MAX_SECONDS.toInt(),
            )
            assertTrue("$code max duration (${s.maxAnySeconds}s) must stay <= 300s", s.maxAnySeconds <= 300f)
            assertTrue("$code baseline AI must win at least 3/12 matches (got ${s.wins}/${s.matches})", s.wins >= 3)
            if (s.level.chapter == ChapterTheme.SUNLIT_MEADOW) {
                assertTrue(
                    "Ch 1 level $code baseline AI should earn >= 2.0 stars on wins (got ${s.avgStarsOnWin})",
                    s.avgStarsOnWin >= 2.0f,
                )
            } else {
                assertTrue(
                    "$code baseline AI should earn >= 1.4 stars on wins (got ${s.avgStarsOnWin})",
                    s.avgStarsOnWin >= 1.4f,
                )
            }
            when {
                s.level.levelIndex in 0..2 -> {
                    assertTrue(
                        "Early level $code avg duration (${s.avgAllSeconds}s) must be brisk (45-110s)",
                        s.avgAllSeconds in 45f..110f,
                    )
                }
                s.level.isBoss -> {
                    assertTrue(
                        "Boss level $code avg duration (${s.avgAllSeconds}s) must be 120-270s",
                        s.avgAllSeconds in 120f..Tuning.TARGET_MATCH_MAX_SECONDS,
                    )
                }
            }
        }

        val overallAvgStarsOnWin = allStats.map { it.avgStarsOnWin }.average()
        println("CAMPAIGN_AVG_STARS_ON_WIN=${"%.2f".format(overallAvgStarsOnWin)}")
        assertTrue(
            "Campaign average stars on win (${"%.2f".format(overallAvgStarsOnWin)}) should be >= 1.90",
            overallAvgStarsOnWin >= 1.90,
        )

        // 3. Smooth chapter progression: duration ramps Ch1 -> Ch2 -> Ch3, win rate eases Ch1 >= Ch2 >= Ch3
        assertTrue(
            "Chapter duration should ramp Ch1 (${"%.1f".format(ch1AvgDur)}s) < Ch2 (${"%.1f".format(ch2AvgDur)}s) < Ch3 (${"%.1f".format(ch3AvgDur)}s)",
            ch1AvgDur < ch2AvgDur && ch2AvgDur < ch3AvgDur,
        )
        assertTrue(
            "Chapter win rate should ramp Ch1 (${"%.0f".format(ch1AvgWin * 100)}%) >= Ch2 (${"%.0f".format(ch2AvgWin * 100)}%) >= Ch3 (${"%.0f".format(ch3AvgWin * 100)}%)",
            ch1AvgWin >= ch2AvgWin && ch2AvgWin >= ch3AvgWin,
        )
    }

    private data class LevelSoakStats(
        val level: CampaignLevel,
        val matches: Int,
        val wins: Int,
        val stalls: Int,
        val winRate: Float,
        val avgWinSeconds: Float,
        val minWinSeconds: Float,
        val maxWinSeconds: Float,
        val avgAllSeconds: Float,
        val maxAnySeconds: Float,
        val avgStarsOnWin: Float,
        val avgStarsAll: Float,
        val avgWinHpRatio: Float,
        val odRate: Float,
        val starCounts: IntArray,
    )
}
