package com.happypuppy.bastionsalvo.data

import com.happypuppy.bastionsalvo.PreferencesStore
import com.happypuppy.bastionsalvo.sim.BastionSaveCodec
import com.happypuppy.bastionsalvo.sim.BastionSaveData
import com.happypuppy.bastionsalvo.sim.BastionSettings
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.Tuning
import kotlin.math.roundToInt

/**
 * Pure-Kotlin local persistence repository backed by [PreferencesStore] and [BastionSaveCodec].
 *
 * Guarantees safe defaults on missing/corrupt data and atomic-style serialized writes with zero
 * `android.*` or `com.badlogic.gdx.*` imports so JVM unit tests run directly against
 * `InMemoryPreferencesStore`.
 */
class GameRepository(
    private val store: PreferencesStore,
    private val saveKey: String = SAVE_KEY,
) {
    fun load(): BastionSaveData {
        val raw = runCatching { store.getString(saveKey, "") }.getOrDefault("")
        return if (raw.isBlank()) {
            BastionSaveData()
        } else {
            runCatching { BastionSaveCodec.decode(raw) }.getOrDefault(BastionSaveData())
        }
    }

    fun save(data: BastionSaveData) {
        val encoded = BastionSaveCodec.encode(data)
        store.putString(saveKey, encoded)
        store.flush()
    }

    fun updateSettings(transform: (BastionSettings) -> BastionSettings): BastionSaveData {
        val current = load()
        val updated = current.copy(settings = transform(current.settings))
        save(updated)
        return updated
    }

    fun recordMatchResult(
        commander: CommanderId,
        won: Boolean,
        durationSeconds: Float,
    ): BastionSaveData {
        val current = load()
        val matches = current.totalMatchesPlayed + 1
        val wins = current.totalWins + if (won) 1 else 0

        val stars = current.commanderStars.toMutableMap()
        val bestTimes = current.bestWinSeconds.toMutableMap()
        var unlocked = current.unlockedCommanderIndex

        if (won) {
            val earnedStars = computeStars(durationSeconds)
            val safeDuration = if (durationSeconds.isFinite()) durationSeconds.coerceAtLeast(1f) else 1f
            val prevStars = stars[commander] ?: 0
            if (earnedStars > prevStars) {
                stars[commander] = earnedStars
            }

            val roundedSec = safeDuration.roundToInt().coerceAtLeast(1)
            val prevBest = bestTimes[commander]
            if (prevBest == null || roundedSec < prevBest) {
                bestTimes[commander] = roundedSec
            }

            val nextIndex = (commander.ordinal + 1).coerceAtMost(CommanderId.entries.size - 1)
            if (nextIndex > unlocked) {
                unlocked = nextIndex
            }
        }

        val updated = current.copy(
            unlockedCommanderIndex = unlocked,
            commanderStars = stars,
            bestWinSeconds = bestTimes,
            totalMatchesPlayed = matches,
            totalWins = wins,
        )
        save(updated)
        return updated
    }

    /**
     * Resets campaign progress, stars, best times, and match counts while preserving user
     * accessibility and audio settings.
     */
    fun resetProgress(): BastionSaveData {
        val current = load()
        val updated = BastionSaveData(settings = current.settings)
        save(updated)
        return updated
    }

    companion object {
        const val SAVE_KEY = "bastion_salvo_save_v1"

        fun computeStars(durationSeconds: Float): Int {
            if (!durationSeconds.isFinite()) return 1
            return when {
                durationSeconds <= Tuning.OVERDRIVE_START_SECONDS + 30f -> 3
                durationSeconds <= Tuning.TARGET_MATCH_MAX_SECONDS -> 2
                else -> 1
            }
        }
    }
}
