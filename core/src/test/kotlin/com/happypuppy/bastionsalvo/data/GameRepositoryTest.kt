package com.happypuppy.bastionsalvo.data

import com.happypuppy.bastionsalvo.InMemoryPreferencesStore
import com.happypuppy.bastionsalvo.sim.ChapterTheme
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.SimSpeed
import com.happypuppy.bastionsalvo.sim.Tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRepositoryTest {

    @Test
    fun loadReturnsSafeDefaultsWhenEmptyOrCorrupt() {
        val store = InMemoryPreferencesStore()
        val repo = GameRepository(store)

        val initial = repo.load()
        assertEquals(0, initial.unlockedCommanderIndex)
        assertEquals(0, initial.totalMatchesPlayed)
        assertEquals(0, initial.totalWins)
        assertTrue(initial.settings.sfxEnabled)
        assertTrue(initial.settings.musicEnabled)
        assertTrue(initial.settings.hapticsEnabled)
        assertFalse(initial.settings.reducedMotion)
        assertTrue(initial.settings.showTargetArcs)
        assertEquals(SimSpeed.NORMAL_1X, initial.settings.defaultSimSpeed)

        store.putString(GameRepository.SAVE_KEY, "corrupt@@payload\n12345")
        val fallback = repo.load()
        assertEquals(0, fallback.unlockedCommanderIndex)
        assertTrue(fallback.settings.sfxEnabled)
    }

    @Test
    fun settingsPersistAcrossReloads() {
        val store = InMemoryPreferencesStore()
        val repo = GameRepository(store)

        repo.updateSettings {
            it.copy(
                sfxEnabled = false,
                musicEnabled = false,
                hapticsEnabled = false,
                reducedMotion = true,
                showTargetArcs = false,
                defaultSimSpeed = SimSpeed.FAST_2X,
            )
        }

        val reloaded = GameRepository(store).load().settings
        assertFalse(reloaded.sfxEnabled)
        assertFalse(reloaded.musicEnabled)
        assertFalse(reloaded.hapticsEnabled)
        assertTrue(reloaded.reducedMotion)
        assertFalse(reloaded.showTargetArcs)
        assertEquals(SimSpeed.FAST_2X, reloaded.defaultSimSpeed)
    }

    @Test
    fun matchResultsUnlockCommandersTrackBestTimeAndPreserveBetterStars() {
        val repo = GameRepository(InMemoryPreferencesStore())

        // Loss increments matches without unlocking
        val afterLoss = repo.recordMatchResult(CommanderId.CADET, won = false, durationSeconds = 180f)
        assertEquals(1, afterLoss.totalMatchesPlayed)
        assertEquals(0, afterLoss.totalWins)
        assertEquals(0, afterLoss.unlockedCommanderIndex)
        assertNull(afterLoss.bestWinSeconds[CommanderId.CADET])

        // Fast win unlocks Tier 2 and grants 3 stars
        val afterFastWin = repo.recordMatchResult(CommanderId.CADET, won = true, durationSeconds = 142f)
        assertEquals(2, afterFastWin.totalMatchesPlayed)
        assertEquals(1, afterFastWin.totalWins)
        assertEquals(1, afterFastWin.unlockedCommanderIndex)
        assertEquals(3, afterFastWin.commanderStars[CommanderId.CADET])
        assertEquals(142, afterFastWin.bestWinSeconds[CommanderId.CADET])

        // Slower win does NOT downgrade stars or overwrite best time
        val afterSlowWin = repo.recordMatchResult(CommanderId.CADET, won = true, durationSeconds = 290f)
        assertEquals(3, afterSlowWin.commanderStars[CommanderId.CADET])
        assertEquals(142, afterSlowWin.bestWinSeconds[CommanderId.CADET])
    }

    @Test
    fun resetProgressClearsStatsAndUnlocksWhileKeepingSettings() {
        val repo = GameRepository(InMemoryPreferencesStore())
        repo.updateSettings { it.copy(reducedMotion = true, musicEnabled = false) }
        repo.recordMatchResult(CommanderId.CADET, won = true, durationSeconds = 150f)

        val reset = repo.resetProgress()
        assertEquals(0, reset.unlockedCommanderIndex)
        assertEquals(0, reset.totalMatchesPlayed)
        assertEquals(0, reset.totalWins)
        assertTrue(reset.commanderStars.isEmpty())
        assertTrue(reset.settings.reducedMotion)
        assertFalse(reset.settings.musicEnabled)
    }

    @Test
    fun nonFiniteDurationIsSafeAndGrandMarshalWinCapsUnlockIndex() {
        val repo = GameRepository(InMemoryPreferencesStore())

        // Non-finite duration must never throw IllegalArgumentException
        val nanWin = repo.recordMatchResult(CommanderId.CADET, won = true, durationSeconds = Float.NaN)
        assertEquals(1, nanWin.bestWinSeconds[CommanderId.CADET])
        assertEquals(1, nanWin.commanderStars[CommanderId.CADET])
        assertEquals(1, GameRepository.computeStars(Float.POSITIVE_INFINITY))

        // Winning against Grand Marshal caps unlockedCommanderIndex at last commander
        val marshalWin = repo.recordMatchResult(CommanderId.GRAND_MARSHAL, won = true, durationSeconds = 180f)
        assertEquals(CommanderId.entries.size - 1, marshalWin.unlockedCommanderIndex)
        assertEquals(3, marshalWin.commanderStars[CommanderId.GRAND_MARSHAL])

        // Replaying lower tier never regresses unlockedCommanderIndex
        val replayWin = repo.recordMatchResult(CommanderId.CADET, won = true, durationSeconds = 200f)
        assertEquals(CommanderId.entries.size - 1, replayWin.unlockedCommanderIndex)
    }

    @Test
    fun campaignUnlocksNextLevelAndChapterBossUnlocksNextChapterWhileSkirmishStaysOpen() {
        val repo = GameRepository(InMemoryPreferencesStore())
        val initial = repo.load()

        assertTrue(initial.isCampaignLevelUnlocked("1-1"))
        assertFalse(initial.isCampaignLevelUnlocked("1-2"))
        assertTrue(initial.isChapterUnlocked(1))
        assertFalse(initial.isChapterUnlocked(2))
        assertFalse(initial.isChapterUnlocked(3))

        // Skirmish works anytime independently of Campaign progression
        val afterSkirmish = repo.recordMatchResult(CommanderId.CADET, won = true, durationSeconds = 160f)
        assertEquals(1, afterSkirmish.unlockedCommanderIndex)
        assertEquals(0, afterSkirmish.campaignUnlockedLevelIndex)

        // Losing 1-1 does not unlock 1-2
        val afterLoss = repo.recordCampaignResult("1-1", won = false, coreHpRatio = 0f, durationSeconds = 95f)
        assertEquals(0, afterLoss.campaignUnlockedLevelIndex)
        assertNull(afterLoss.campaignStars["1-1"])

        // Winning 1-1 with >= 85% HP and <= parTime (120s) grants 3 stars and unlocks 1-2
        val after1_1 = repo.recordCampaignResult("1-1", won = true, coreHpRatio = 0.90f, durationSeconds = 102f)
        assertEquals(1, after1_1.campaignUnlockedLevelIndex)
        assertTrue(after1_1.isCampaignLevelUnlocked("1-2"))
        assertEquals(3, after1_1.campaignStars["1-1"])
        assertEquals(102, after1_1.campaignBestSeconds["1-1"])

        // Slower / lower-HP replay never downgrades stars or best time
        val afterReplay = repo.recordCampaignResult("1-1", won = true, coreHpRatio = 0.50f, durationSeconds = 190f)
        assertEquals(3, afterReplay.campaignStars["1-1"])
        assertEquals(102, afterReplay.campaignBestSeconds["1-1"])

        // Beating Chapter 1 Boss (1-6) unlocks 2-1 and Chapter 2
        val afterBoss1 = repo.recordCampaignResult("1-6", won = true, coreHpRatio = 0.70f, durationSeconds = 195f)
        assertEquals(6, afterBoss1.campaignUnlockedLevelIndex)
        assertTrue(afterBoss1.isChapterUnlocked(2))
        assertTrue(afterBoss1.isCampaignLevelUnlocked("2-1"))
        assertFalse(afterBoss1.isChapterUnlocked(3))
        assertEquals(2, afterBoss1.campaignStars["1-6"]) // >= 60% HP -> 2 stars
        assertEquals(5, afterBoss1.chapterStars(ChapterTheme.SUNLIT_MEADOW))

        // Beating Chapter 2 Boss (2-6) unlocks 3-1 and Chapter 3
        val afterBoss2 = repo.recordCampaignResult("2-6", won = true, coreHpRatio = 0.88f, durationSeconds = 190f)
        assertEquals(12, afterBoss2.campaignUnlockedLevelIndex)
        assertTrue(afterBoss2.isChapterUnlocked(3))
        assertTrue(afterBoss2.isCampaignLevelUnlocked("3-1"))
        assertEquals(3, afterBoss2.campaignStars["2-6"])
        assertEquals(8, afterBoss2.totalCampaignStars)

        // Beating Grand Boss (3-6) caps unlock index at 17 (last level)
        val afterGrandBoss = repo.recordCampaignResult("3-6", won = true, coreHpRatio = 0.50f, durationSeconds = 260f)
        assertEquals(Tuning.CAMPAIGN_TOTAL_LEVELS - 1, afterGrandBoss.campaignUnlockedLevelIndex)
        assertEquals(1, afterGrandBoss.campaignStars["3-6"])

        // Non-finite duration on Campaign win must not poison best time with 1s
        val nonFiniteCampaign = repo.recordCampaignResult("1-2", won = true, coreHpRatio = 0.75f, durationSeconds = Float.NaN)
        assertEquals(2, nonFiniteCampaign.campaignStars["1-2"])
        assertNull(nonFiniteCampaign.campaignBestSeconds["1-2"])

        // Reset progress clears Campaign and Skirmish progress while preserving settings
        repo.updateSettings { it.copy(reducedMotion = true) }
        val reset = repo.resetProgress()
        assertEquals(0, reset.campaignUnlockedLevelIndex)
        assertTrue(reset.campaignStars.isEmpty())
        assertTrue(reset.campaignBestSeconds.isEmpty())
        assertEquals(0, reset.unlockedCommanderIndex)
        assertTrue(reset.settings.reducedMotion)
    }
}
