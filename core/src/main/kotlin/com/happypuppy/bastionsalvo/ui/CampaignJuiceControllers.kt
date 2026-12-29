package com.happypuppy.bastionsalvo.ui

import com.happypuppy.bastionsalvo.sim.CampaignCatalog
import com.happypuppy.bastionsalvo.sim.CampaignLevel
import com.happypuppy.bastionsalvo.sim.Tuning
import kotlin.math.cos
import kotlin.math.sin

/**
 * One-shot audio cues emitted by [VictoryCelebrationController] during sequential star pops
 * and the `"NEW UNLOCK!"` callout reveal.
 */
enum class CelebrationCue {
    STAR_1,
    STAR_2,
    STAR_3,
    UNLOCK_FANFARE,
}

/**
 * Pure-Kotlin controller for the brief, non-blocking Campaign Stage Intro banner (~2.2s).
 *
 * Displays stage code, name, and new-toy or chapter twist callout at the start of a Campaign
 * match, fading cleanly after [Tuning.STAGE_INTRO_DURATION_SECONDS] or on first tap without
 * stalling play. Honors `reducedMotion` by skipping slide interpolation.
 */
class StageIntroBannerController {
    var isActive: Boolean = false
        private set
    var stageCode: String = ""
        private set
    var stageName: String = ""
        private set
    var callout: String = ""
        private set
    var accentHex: Int = Tuning.BRASS_ACCENT_HEX
        private set
    var isBoss: Boolean = false
        private set
    var windForce: Float = 0f
        private set
    var hasEarlyOverdrive: Boolean = false
        private set
    var elapsed: Float = 0f
        private set
    var alpha: Float = 0f
        private set
    var slideOffsetY: Float = 0f
        private set

    fun show(level: CampaignLevel) {
        isActive = true
        stageCode = level.code
        stageName = level.name.uppercase()
        callout = CampaignCatalog.stageIntroCallout(level)
        accentHex = level.chapter.accentHex
        isBoss = level.isBoss
        windForce = level.windForce
        hasEarlyOverdrive = level.overdriveStartOverride != null
        elapsed = 0f
        alpha = 0f
        slideOffsetY = SLIDE_DISTANCE
    }

    fun dismiss(): Boolean {
        if (!isActive) return false
        isActive = false
        alpha = 0f
        slideOffsetY = 0f
        return true
    }

    fun step(dt: Float, reducedMotion: Boolean) {
        if (!isActive || !dt.isFinite() || dt <= 0f) return
        elapsed += dt
        val total = Tuning.STAGE_INTRO_DURATION_SECONDS
        if (elapsed >= total) {
            dismiss()
            return
        }

        if (reducedMotion) {
            alpha = 1f
            slideOffsetY = 0f
            return
        }

        val fadeIn = Tuning.STAGE_INTRO_FADE_IN_SECONDS
        val fadeOut = Tuning.STAGE_INTRO_FADE_OUT_SECONDS
        val fadeOutStart = total - fadeOut

        when {
            elapsed < fadeIn -> {
                val t = (elapsed / fadeIn).coerceIn(0f, 1f)
                val eased = easeOutCubic(t)
                alpha = eased
                slideOffsetY = (1f - eased) * SLIDE_DISTANCE
            }
            elapsed <= fadeOutStart -> {
                alpha = 1f
                slideOffsetY = 0f
            }
            else -> {
                val t = ((elapsed - fadeOutStart) / fadeOut).coerceIn(0f, 1f)
                alpha = 1f - t * t
                slideOffsetY = t * (SLIDE_DISTANCE * 0.5f)
            }
        }
    }

    companion object {
        private const val SLIDE_DISTANCE = 14f

        private fun easeOutCubic(t: Float): Float {
            val inv = 1f - t
            return 1f - inv * inv * inv
        }
    }
}

/**
 * Zero-allocation, pure-Kotlin controller for Angry Birds-style sequential 3-star victory pops
 * (`1 -> 2 -> 3` with elastic overshoot, golden sparkle bursts, rising-pitch chimes) and the
 * celebratory `"NEW UNLOCK!"` callout pop.
 *
 * Collapses cleanly to instant display when `reducedMotion` is enabled.
 */
class VictoryCelebrationController {
    var earnedStars: Int = 0
        private set
    var hasUnlock: Boolean = false
        private set
    var elapsed: Float = 0f
        private set
    var active: Boolean = false
        private set

    private val starTriggered = BooleanArray(3)
    private var unlockTriggered = false
    private val pendingCues = ArrayList<CelebrationCue>(4)

    // Pre-allocated sparkle particle pool (local offsets relative to the star row center).
    val sparkleActive = BooleanArray(MAX_SPARKLES)
    val sparkleX = FloatArray(MAX_SPARKLES)
    val sparkleY = FloatArray(MAX_SPARKLES)
    val sparkleVx = FloatArray(MAX_SPARKLES)
    val sparkleVy = FloatArray(MAX_SPARKLES)
    val sparkleAge = FloatArray(MAX_SPARKLES)
    val sparkleLife = FloatArray(MAX_SPARKLES)
    val sparkleSize = FloatArray(MAX_SPARKLES)
    val sparkleGold = BooleanArray(MAX_SPARKLES)
    private var nextSparkleSlot = 0

    // Precomputed radial unit vectors for deterministic sparkle bursts.
    private val unitCos = FloatArray(SPARKLES_PER_BURST) { i ->
        cos((i * (360.0 / SPARKLES_PER_BURST) + 15.0) * Math.PI / 180.0).toFloat()
    }
    private val unitSin = FloatArray(SPARKLES_PER_BURST) { i ->
        sin((i * (360.0 / SPARKLES_PER_BURST) + 15.0) * Math.PI / 180.0).toFloat()
    }

    fun reset() {
        active = false
        earnedStars = 0
        hasUnlock = false
        elapsed = 0f
        unlockTriggered = false
        pendingCues.clear()
        for (i in 0 until 3) starTriggered[i] = false
        for (i in 0 until MAX_SPARKLES) sparkleActive[i] = false
        nextSparkleSlot = 0
    }

    fun begin(stars: Int, hasUnlockBanner: Boolean, reducedMotion: Boolean) {
        reset()
        active = true
        earnedStars = stars.coerceIn(0, 3)
        hasUnlock = hasUnlockBanner

        if (reducedMotion) {
            for (i in 0 until earnedStars) starTriggered[i] = true
            unlockTriggered = hasUnlock
            elapsed = TOTAL_SETTLE_TIME
            // Play one tasteful audio cue instead of a rapid burst when animations collapse.
            when {
                hasUnlock -> pendingCues.add(CelebrationCue.UNLOCK_FANFARE)
                earnedStars == 3 -> pendingCues.add(CelebrationCue.STAR_3)
                earnedStars == 2 -> pendingCues.add(CelebrationCue.STAR_2)
                earnedStars == 1 -> pendingCues.add(CelebrationCue.STAR_1)
            }
        }
    }

    fun step(dt: Float, reducedMotion: Boolean) {
        if (!active || !dt.isFinite() || dt <= 0f) return

        if (reducedMotion) {
            for (i in 0 until earnedStars) starTriggered[i] = true
            unlockTriggered = hasUnlock
            elapsed = TOTAL_SETTLE_TIME
            for (i in 0 until MAX_SPARKLES) sparkleActive[i] = false
            return
        }

        elapsed += dt

        for (i in 0 until earnedStars) {
            if (!starTriggered[i] && elapsed >= starStartTime(i)) {
                starTriggered[i] = true
                pendingCues.add(cueForStarIndex(i))
                spawnBurst(
                    centerX = (i - 1) * STAR_SPACING_X,
                    centerY = if (i == 1) CENTER_STAR_LIFT_Y else 0f,
                    goldBias = true,
                )
            }
        }

        if (hasUnlock && !unlockTriggered && elapsed >= unlockStartTime()) {
            unlockTriggered = true
            pendingCues.add(CelebrationCue.UNLOCK_FANFARE)
            spawnBurst(centerX = 0f, centerY = UNLOCK_BURST_OFFSET_Y, goldBias = false)
        }

        // Advance active sparkles without allocating.
        for (i in 0 until MAX_SPARKLES) {
            if (!sparkleActive[i]) continue
            sparkleAge[i] += dt
            if (sparkleAge[i] >= sparkleLife[i]) {
                sparkleActive[i] = false
                continue
            }
            sparkleX[i] += sparkleVx[i] * dt
            sparkleY[i] += sparkleVy[i] * dt
            val drag = 1f - 2.6f * dt
            val safeDrag = if (drag > 0.2f) drag else 0.2f
            sparkleVx[i] *= safeDrag
            sparkleVy[i] = sparkleVy[i] * safeDrag - 68f * dt
        }
    }

    fun drainCues(out: MutableList<CelebrationCue>): Int {
        val count = pendingCues.size
        if (count == 0) return 0
        for (i in 0 until count) {
            out.add(pendingCues[i])
        }
        pendingCues.clear()
        return count
    }

    fun isStarVisible(starIndex: Int): Boolean {
        if (starIndex !in 0 until earnedStars) return false
        return starTriggered[starIndex]
    }

    fun starScale(starIndex: Int): Float {
        if (!isStarVisible(starIndex)) return 0f
        val localElapsed = elapsed - starStartTime(starIndex)
        if (localElapsed >= STAR_POP_DURATION) return 1f
        if (localElapsed <= 0f) return 0.15f
        val t = (localElapsed / STAR_POP_DURATION).coerceIn(0f, 1f)
        return easeOutBack(t)
    }

    val isUnlockVisible: Boolean
        get() = hasUnlock && unlockTriggered

    val unlockScale: Float
        get() {
            if (!isUnlockVisible) return 0f
            val localElapsed = elapsed - unlockStartTime()
            if (localElapsed >= UNLOCK_POP_DURATION) return 1f
            if (localElapsed <= 0f) return 0.6f
            val t = (localElapsed / UNLOCK_POP_DURATION).coerceIn(0f, 1f)
            return easeOutBackSoft(t)
        }

    fun unlockStartTime(): Float {
        val starCount = earnedStars.coerceAtLeast(1)
        val lastStarStart = starStartTime(starCount - 1)
        return lastStarStart + STAR_POP_DURATION + 0.08f
    }

    private fun spawnBurst(centerX: Float, centerY: Float, goldBias: Boolean) {
        for (i in 0 until SPARKLES_PER_BURST) {
            val slot = nextSparkleSlot
            nextSparkleSlot = (nextSparkleSlot + 1) % MAX_SPARKLES
            val speed = if (i % 2 == 0) 92f else 60f
            sparkleActive[slot] = true
            sparkleX[slot] = centerX + unitCos[i] * 8f
            sparkleY[slot] = centerY + unitSin[i] * 8f
            sparkleVx[slot] = unitCos[i] * speed
            sparkleVy[slot] = unitSin[i] * speed + 18f
            sparkleAge[slot] = 0f
            sparkleLife[slot] = if (i % 2 == 0) 0.58f else 0.44f
            sparkleSize[slot] = if (i % 2 == 0) 6.5f else 4.6f
            sparkleGold[slot] = goldBias || (i % 2 == 0)
        }
    }

    companion object {
        const val FIRST_STAR_DELAY = 0.18f
        const val STAR_STEP_INTERVAL = 0.36f
        const val STAR_POP_DURATION = 0.34f
        const val UNLOCK_POP_DURATION = 0.30f
        const val STAR_SPACING_X = 54f
        const val CENTER_STAR_LIFT_Y = 6f
        const val MAX_SPARKLES = 48
        private const val SPARKLES_PER_BURST = 12
        private const val UNLOCK_BURST_OFFSET_Y = -244f
        private const val TOTAL_SETTLE_TIME = 3.0f

        fun starStartTime(starIndex: Int): Float =
            FIRST_STAR_DELAY + starIndex.coerceIn(0, 2) * STAR_STEP_INTERVAL

        private fun cueForStarIndex(starIndex: Int): CelebrationCue = when (starIndex) {
            0 -> CelebrationCue.STAR_1
            1 -> CelebrationCue.STAR_2
            else -> CelebrationCue.STAR_3
        }

        private fun easeOutBack(t: Float): Float {
            val c1 = 2.2f
            val c3 = c1 + 1f
            val m = t - 1f
            return (1f + c3 * m * m * m + c1 * m * m).coerceAtLeast(0f)
        }

        private fun easeOutBackSoft(t: Float): Float {
            val c1 = 1.4f
            val c3 = c1 + 1f
            val m = t - 1f
            return (1f + c3 * m * m * m + c1 * m * m).coerceAtLeast(0f)
        }
    }
}
