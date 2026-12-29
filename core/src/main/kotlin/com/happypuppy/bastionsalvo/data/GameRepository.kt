package com.happypuppy.bastionsalvo.data

import com.happypuppy.bastionsalvo.PreferencesStore
import com.happypuppy.bastionsalvo.sim.BastionSaveCodec
import com.happypuppy.bastionsalvo.sim.BastionSaveData
import com.happypuppy.bastionsalvo.sim.BastionSettings
import com.happypuppy.bastionsalvo.sim.CampaignCatalog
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
     * Records a Campaign stage outcome: computes 1-3 mastery stars from Core HP ratio and
     * clear time vs `parTimeSeconds`, keeps best stars & fastest time per level, and unlocks
     * the next level (and next chapter when beating a chapter boss `1-6` or `2-6`).
     */
    fun recordCampaignResult(
        levelCode: String,
        won: Boolean,
        coreHpRatio: Float,
        durationSeconds: Float,
    ): BastionSaveData {
        val level = CampaignCatalog.levelByCode(levelCode)
        val current = load()
        val matches = current.totalMatchesPlayed + 1
        val wins = current.totalWins + if (won) 1 else 0

        val campaignStars = current.campaignStars.toMutableMap()
        val campaignBest = current.campaignBestSeconds.toMutableMap()
        var unlockedIndex = current.campaignUnlockedLevelIndex

        if (won) {
            val earnedStars = CampaignCatalog.evaluateStars(
                won = true,
                coreHpRatio = coreHpRatio,
                elapsedSeconds = durationSeconds,
                parTimeSeconds = level.parTimeSeconds,
            )
            val prevStars = campaignStars[level.code] ?: 0
            if (earnedStars > prevStars) {
                campaignStars[level.code] = earnedStars
            }

            if (durationSeconds.isFinite()) {
                val roundedSec = durationSeconds.coerceAtLeast(1f).roundToInt().coerceAtLeast(1)
                val prevBest = campaignBest[level.code]
                if (prevBest == null || roundedSec < prevBest) {
                    campaignBest[level.code] = roundedSec
                }
            }

            val nextIndex = (level.levelIndex + 1).coerceAtMost(Tuning.CAMPAIGN_TOTAL_LEVELS - 1)
            if (nextIndex > unlockedIndex) {
                unlockedIndex = nextIndex
            }
        }

        val updated = current.copy(
            campaignUnlockedLevelIndex = unlockedIndex,
            campaignStars = campaignStars,
            campaignBestSeconds = campaignBest,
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
