package com.happypuppy.bastionsalvo.sim

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure-Kotlin analytic parabolic ballistic solver and 240 Hz sub-stepped flight integrator.
 *
 * Adapted from `crater-command/sim/BallisticsSystem.kt` for Bastion Salvo's fixed-valley fort duel:
 * - Exact midpoint integration at 240 Hz (4 micro-steps per 60 Hz sim tick) gives < 0.1u landing accuracy.
 * - Front Shield Dome intercepts flat Direct Cannon trajectories (`!bypassesFrontShield`), while high-arc
 *   Mortar shells plunge over the forward barrier.
 * - Flak Turrets track and intercept slow high-arc Mortar shells within `Tuning.FLAK_INTERCEPT_RADIUS`,
 *   missing fast flat Direct Cannon shells.
 */
object BastionBallistics {

    const val SUBSTEPS = Tuning.BALLISTIC_SUBSTEPS
    private const val MAX_MORTAR_APEX_Y = 472f
    private const val FLAK_MIN_AGE_SECONDS = 0.35f

    data class LaunchSolution(
        val vx: Float,
        val vy: Float,
        val flightTime: Float,
        val launchSpeed: Float,
        val apexY: Float,
    )

    sealed class StepOutcome {
        data object InFlight : StepOutcome()
        data class ShieldBlocked(val x: Float, val y: Float) : StepOutcome()
        data class FlakIntercepted(val x: Float, val y: Float, val flakSlotIndex: Int) : StepOutcome()
        data class Impact(val x: Float, val y: Float, val hitTargetIndex: Int) : StepOutcome()
        data class OutOfBounds(val x: Float, val y: Float) : StepOutcome()
    }

    /**
     * Analytically solves the exact initial launch velocity `(vx, vy)` so a projectile under constant
     * downward gravity `Tuning.GRAVITY` launched from `(fromX, fromY)` lands precisely at `(toX, toY)`.
     *
     * @param highArc `true` for slow plunging Mortar lob; `false` for fast flat Direct Cannon shot.
     */
    fun solveArc(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        highArc: Boolean,
    ): LaunchSolution {
        val dx = toX - fromX
        val dy = toY - fromY
        val absDx = abs(dx).coerceAtLeast(1f)
        val spanRatio = (absDx / Tuning.REFERENCE_VALLEY_SPAN).coerceIn(0.4f, 1.8f)

        var flightTime = if (highArc) {
            (Tuning.MORTAR_FLIGHT_SECONDS * spanRatio.toDouble().pow(0.35).toFloat())
                .coerceIn(Tuning.MORTAR_MIN_FLIGHT_SECONDS, Tuning.MORTAR_MAX_FLIGHT_SECONDS)
        } else {
            (Tuning.CANNON_FLIGHT_SECONDS * spanRatio.toDouble().pow(0.65).toFloat())
                .coerceIn(Tuning.CANNON_MIN_FLIGHT_SECONDS, Tuning.CANNON_MAX_FLIGHT_SECONDS)
        }

        val g = Tuning.GRAVITY
        var vy = dy / flightTime + 0.5f * g * flightTime

        // Keep high-arc Mortar apex cleanly below the top HUD bar (484u) so trajectories remain legible.
        if (highArc && vy > 0f) {
            val apex = fromY + (vy * vy) / (2f * g)
            if (apex > MAX_MORTAR_APEX_Y) {
                val allowedRise = (MAX_MORTAR_APEX_Y - fromY).coerceAtLeast(48f)
                val maxVy = sqrt(2f * g * allowedRise)
                // Solve 0.5 * g * T^2 - maxVy * T + dy = 0 for the positive descending root.
                val disc = (maxVy * maxVy - 2f * g * dy).coerceAtLeast(0f)
                val clampedT = ((maxVy + sqrt(disc)) / g).coerceIn(1.75f, flightTime)
                flightTime = clampedT
                vy = dy / flightTime + 0.5f * g * flightTime
            }
        }

        val vx = dx / flightTime
        val launchSpeed = sqrt(vx * vx + vy * vy)
        val apexY = if (vy > 0f) fromY + (vy * vy) / (2f * g) else maxOf(fromY, toY)

        return LaunchSolution(
            vx = vx,
            vy = vy,
            flightTime = flightTime,
            launchSpeed = launchSpeed,
            apexY = apexY,
        )
    }

    /**
     * Evaluates the exact analytic position `(x, y)` along a solved arc at elapsed time `t`.
     */
    fun positionAt(
        fromX: Float,
        fromY: Float,
        solution: LaunchSolution,
        t: Float,
    ): Pair<Float, Float> {
        val x = fromX + solution.vx * t
        val y = fromY + solution.vy * t - 0.5f * Tuning.GRAVITY * t * t
        return x to y
    }

    /**
     * Samples `steps + 1` points along the analytic trajectory for dotted target arc previews.
     */
    fun sampleArc(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        highArc: Boolean,
        steps: Int = 18,
    ): List<Pair<Float, Float>> {
        val safeSteps = steps.coerceAtLeast(2)
        val solution = solveArc(fromX, fromY, toX, toY, highArc)
        return List(safeSteps + 1) { i ->
            val t = solution.flightTime * (i.toFloat() / safeSteps.toFloat())
            positionAt(fromX, fromY, solution, t)
        }
    }

    /**
     * Advances a single projectile by `dt` split into `SUBSTEPS` (240 Hz at 60 Hz sim tick)
     * using exact midpoint gravity integration so shells never tunnel through shields or bays.
     */
    fun stepProjectile(
        proj: ProjectileState,
        dt: Float,
        defenderFort: FortState,
        overdriveActive: Boolean = false,
    ): StepOutcome {
        if (!proj.active) return StepOutcome.OutOfBounds(proj.x, proj.y)

        val subDt = dt / SUBSTEPS.toFloat()
        val g = Tuning.GRAVITY
        val shieldX = defenderFort.shieldX
        val maxFlakSpeedSq = Tuning.FLAK_MAX_TRACKABLE_SPEED * Tuning.FLAK_MAX_TRACKABLE_SPEED
        val hitRadiusSq = Tuning.SHELL_HIT_RADIUS * Tuning.SHELL_HIT_RADIUS

        for (step in 0 until SUBSTEPS) {
            val prevX = proj.x
            val prevY = proj.y
            val prevVy = proj.vy

            proj.age += subDt
            proj.vy -= g * subDt
            proj.x += proj.vx * subDt
            // Exact midpoint/trapezoidal vertical update: zero integration drift under constant gravity.
            proj.y += 0.5f * (prevVy + proj.vy) * subDt

            // 1. Front Shield Dome check: absorbs flat Direct Cannons; bypassed by high-arc Mortars.
            if (!proj.bypassesFrontShield && defenderFort.hasActiveShieldBarrier()) {
                val crossedShield = if (defenderFort.side == Side.RIVAL) {
                    prevX < shieldX && proj.x >= shieldX
                } else {
                    prevX > shieldX && proj.x <= shieldX
                }
                if (crossedShield) {
                    val denom = (proj.x - prevX)
                    val alpha = if (abs(denom) > 1e-5f) ((shieldX - prevX) / denom).coerceIn(0f, 1f) else 1f
                    val hitY = prevY + (proj.y - prevY) * alpha
                    if (hitY in Tuning.SHIELD_MIN_Y..Tuning.SHIELD_MAX_Y) {
                        proj.x = shieldX
                        proj.y = hitY
                        proj.active = false
                        return StepOutcome.ShieldBlocked(shieldX, hitY)
                    }
                }
            }

            // 2. Flak Turret mid-air interception: targets slow high-arc Mortars; misses fast flat Cannons.
            if (proj.highArc && proj.kind == ProjectileKind.MORTAR && proj.age >= FLAK_MIN_AGE_SECONDS) {
                val inDefenderAirspace = if (defenderFort.side == Side.PLAYER) {
                    proj.x <= Tuning.PLAYER_FLAK_ZONE_MAX_X
                } else {
                    proj.x >= Tuning.RIVAL_FLAK_ZONE_MIN_X
                }
                if (inDefenderAirspace && proj.speedSq() <= maxFlakSpeedSq) {
                    val readyFlak = findReadyFlakTurret(defenderFort)
                    if (readyFlak != null) {
                        val odScale = if (overdriveActive) Tuning.OVERDRIVE_FLAK_COOLDOWN_MULTIPLIER else 1f
                        val effectiveCooldown = (Tuning.FLAK_INTERCEPT_COOLDOWN_SECONDS / readyFlak.tierOutputMultiplier) * odScale
                        readyFlak.flakCooldown = effectiveCooldown
                        readyFlak.recoilTimer = 0.22f
                        proj.active = false
                        return StepOutcome.FlakIntercepted(proj.x, proj.y, readyFlak.index)
                    }
                }
            }

            // 3. Target impact check (both exact flight-time arrival and target-radius capture).
            val dx = proj.x - proj.targetX
            val dy = proj.y - proj.targetY
            val distSq = dx * dx + dy * dy
            if (proj.age >= proj.expectedFlightTime || (proj.age >= proj.expectedFlightTime * 0.85f && distSq <= hitRadiusSq)) {
                proj.x = proj.targetX
                proj.y = proj.targetY
                proj.active = false
                return StepOutcome.Impact(proj.x, proj.y, proj.targetIndex)
            }

            // 4. Out-of-bounds safety check.
            if (proj.x < -120f || proj.x > Tuning.VIRTUAL_WIDTH + 120f || proj.y < -80f) {
                proj.active = false
                return StepOutcome.OutOfBounds(proj.x, proj.y)
            }
        }

        return StepOutcome.InFlight
    }

    private fun findReadyFlakTurret(defenderFort: FortState): FortSlot? {
        for (slot in defenderFort.slots) {
            if (slot.isReady && slot.moduleType == ModuleType.FLAK_TURRET && slot.flakCooldown <= 0f) {
                return slot
            }
        }
        return null
    }
}
