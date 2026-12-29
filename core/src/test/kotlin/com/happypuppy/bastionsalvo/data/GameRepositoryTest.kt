package com.happypuppy.bastionsalvo.data

import com.happypuppy.bastionsalvo.InMemoryPreferencesStore
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.SimSpeed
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
}
