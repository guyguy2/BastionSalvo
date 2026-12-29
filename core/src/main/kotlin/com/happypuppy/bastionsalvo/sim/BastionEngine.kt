package com.happypuppy.bastionsalvo.sim

import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Pure-Kotlin deterministic 60 Hz simulation engine for Bastion Salvo.
 *
 * Rules enforced identically for both `Side.PLAYER` and `Side.RIVAL`:
 * - Fixed `1/60s` timestep accumulator (max 4 substeps per frame) with `PAUSED / 1x / 2x` speed.
 * - Starter `Light Mortar` + `Supply Dynamo` active at `t = 0` so shells fly within 4 seconds.
 * - Counter-battery target locking (`lockTarget`), Repair Bay auto-repair with priority override,
 *   `Salvo Sync` (`0.6s` hold + simultaneous volley), `Emergency Patch`, and `2:30` Overdrive Escalation.
 * - Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class BastionEngine(
    seed: Long = 1337L,
) {
    private var prng = SplitMix64(seed)
    private var accumulator = 0f
    private var nextProjectileId = 1

    private val playerAiBrain = AiBrainState()
    private val rivalAiBrain = AiBrainState()

    var state: BastionMatchState = createInitialMatchState(CommanderId.CADET, null)
        private set

    fun startMatch(
        rivalCommander: CommanderId = CommanderId.CADET,
        seed: Long = 1337L,
        playerAiCommander: CommanderId? = null,
        initialSpeed: SimSpeed = SimSpeed.NORMAL_1X,
    ) {
        prng = SplitMix64(seed)
        accumulator = 0f
        nextProjectileId = 1
        playerAiBrain.reset()
        rivalAiBrain.reset()

        state = createInitialMatchState(rivalCommander, playerAiCommander)
        state.phase = GamePhase.PLAYING
        state.simSpeed = initialSpeed
    }

    fun setPhase(phase: GamePhase) {
        state.phase = phase
    }

    fun setSimSpeed(speed: SimSpeed) {
        state.simSpeed = speed
    }

    fun togglePause() {
        when (state.phase) {
            GamePhase.PLAYING -> state.phase = GamePhase.PAUSED
            GamePhase.PAUSED -> state.phase = GamePhase.PLAYING
            else -> Unit
        }
    }

    fun pause() {
        if (state.phase == GamePhase.PLAYING) {
            state.phase = GamePhase.PAUSED
        }
    }

    fun resume() {
        if (state.phase == GamePhase.PAUSED) {
            state.phase = GamePhase.PLAYING
        }
    }

    /**
     * Frame-rate-independent update entry point using fixed `1/60s` substeps (capped at `MAX_SUBSTEPS`).
     */
    fun update(rawDt: Float) {
        if (state.phase != GamePhase.PLAYING) return

        val clampedDt = rawDt.coerceIn(0f, Tuning.MAX_DT)
        if (state.simSpeed == SimSpeed.PAUSED || clampedDt <= 0f) return

        accumulator += clampedDt * state.simSpeed.multiplier
        var steps = 0
        while (accumulator >= Tuning.FIXED_TIMESTEP && steps < Tuning.MAX_SUBSTEPS) {
            stepFixed(Tuning.FIXED_TIMESTEP)
            accumulator -= Tuning.FIXED_TIMESTEP
            steps++
            if (state.phase != GamePhase.PLAYING) {
                accumulator = 0f
                break
            }
        }
        // Prevent spiral of death if clamped frames accumulate excess remainder
        if (accumulator > Tuning.FIXED_TIMESTEP * Tuning.MAX_SUBSTEPS) {
            accumulator = 0f
        }
    }

    /**
     * Advances the simulation by a single deterministic fixed timestep (default `1/60s`).
     */
    fun stepFixed(dt: Float = Tuning.FIXED_TIMESTEP) {
        if (state.phase != GamePhase.PLAYING) return

        // Decay screen shake & hitstop visual feedback timers
        if (state.screenShake > 0f) {
            state.screenShake = (state.screenShake - Tuning.SCREEN_SHAKE_DECAY * dt).coerceAtLeast(0f)
        }
        if (state.hitstopTimer > 0f) {
            state.hitstopTimer = (state.hitstopTimer - dt).coerceAtLeast(0f)
        }

        state.elapsedSeconds += dt
        state.tickCount++

        // 2:30 Overdrive Escalation trigger
        if (!state.overdriveActive && state.elapsedSeconds >= Tuning.OVERDRIVE_START_SECONDS) {
            state.overdriveActive = true
            state.audioEvents.add(SimAudioEvent.OVERDRIVE_START)
            state.vfxEvents.add(VfxEvent.OverdrivePulse(state.elapsedSeconds))
            state.screenShake = maxOf(state.screenShake, 5f)
        }

        // Update both forts under identical rules
        stepFortEconomyAndTimers(state.playerFort, dt)
        stepFortEconomyAndTimers(state.rivalFort, dt)

        // Step fair AI controllers (using only public player command methods)
        state.playerAiCommander?.let { commander ->
            BastionAiSystem.stepAi(this, Side.PLAYER, commander, playerAiBrain, dt, prng)
        }
        BastionAiSystem.stepAi(this, Side.RIVAL, state.rivalCommander, rivalAiBrain, dt, prng)

        // Step weapon reloads, Salvo Sync releases, Shield regen, and Repair Bay auto-repairs
        stepFortModules(state.playerFort, state.rivalFort, dt)
        stepFortModules(state.rivalFort, state.playerFort, dt)

        // Step all projectiles at 240 Hz sub-stepping
        stepProjectiles(dt)

        // Evaluate victory / defeat conditions
        checkMatchEnd()
    }

    // --- Shared Public Commands (Used identically by Player UI and Fair AI) ---

    fun canAffordBuild(side: Side, type: ModuleType): Boolean {
        val fort = state.fortOf(side)
        return fort.munitions >= type.munitionsCost.toFloat() && fort.power >= type.powerCost.toFloat()
    }

    fun buildModule(side: Side, slotIndex: Int, type: ModuleType): Boolean {
        if (state.phase != GamePhase.PLAYING) return false
        val fort = state.fortOf(side)
        if (slotIndex !in fort.slots.indices) return false
        val slot = fort.slots[slotIndex]
        if (slot.state != SlotState.EMPTY && slot.state != SlotState.DESTROYED) return false

        val munCost = type.munitionsCost.toFloat()
        val powCost = type.powerCost.toFloat()
        if (fort.munitions < munCost || fort.power < powCost) return false

        fort.munitions -= munCost
        fort.power -= powCost
        fort.totalMunitionsSpent += munCost
        fort.totalPowerSpent += powCost

        slot.state = SlotState.BUILDING
        slot.moduleType = type
        slot.tier = 1
        slot.maxHp = type.baseHp
        slot.hp = type.baseHp * 0.35f // Starts under scaffolding at 35% HP and rises to 100% upon completion
        slot.buildDuration = type.buildTimeSeconds
        slot.buildRemaining = type.buildTimeSeconds
        slot.upgrading = false
        slot.upgradeRemaining = 0f
        slot.reloadTimer = if (type.isWeapon) baseReloadSeconds(type) * 0.5f else 0f
        slot.holdingForSalvo = false
        slot.flakCooldown = 0f
        slot.targetIndex = defaultTargetFor(side.opponent(), type)

        state.audioEvents.add(SimAudioEvent.MODULE_BUILD_START)
        return true
    }

    fun canAffordUpgrade(side: Side, slotIndex: Int): Boolean {
        val fort = state.fortOf(side)
        if (slotIndex !in fort.slots.indices) return false
        val slot = fort.slots[slotIndex]
        val type = slot.moduleType ?: return false
        if (!slot.isReady || slot.tier >= 2 || slot.upgrading) return false
        return fort.munitions >= type.upgradeMunitionsCost().toFloat() &&
            fort.power >= type.upgradePowerCost().toFloat()
    }

    fun upgradeModule(side: Side, slotIndex: Int): Boolean {
        if (state.phase != GamePhase.PLAYING) return false
        val fort = state.fortOf(side)
        if (slotIndex !in fort.slots.indices) return false
        val slot = fort.slots[slotIndex]
        val type = slot.moduleType ?: return false
        if (!slot.isReady || slot.tier >= 2 || slot.upgrading) return false

        val munCost = type.upgradeMunitionsCost().toFloat()
        val powCost = type.upgradePowerCost().toFloat()
        if (fort.munitions < munCost || fort.power < powCost) return false

        fort.munitions -= munCost
        fort.power -= powCost
        fort.totalMunitionsSpent += munCost
        fort.totalPowerSpent += powCost

        slot.upgrading = true
        slot.upgradeRemaining = Tuning.BUILD_TIME_UPGRADE
        state.audioEvents.add(SimAudioEvent.MODULE_BUILD_START)
        return true
    }

    fun scrapModule(side: Side, slotIndex: Int): Boolean {
        if (state.phase != GamePhase.PLAYING) return false
        val fort = state.fortOf(side)
        if (slotIndex !in fort.slots.indices) return false
        val slot = fort.slots[slotIndex]
        if (slot.state == SlotState.EMPTY) return false

        val type = slot.moduleType
        if (type != null && (slot.state == SlotState.READY || slot.state == SlotState.BUILDING)) {
            val investedMun = type.munitionsCost + if (slot.tier >= 2 || slot.upgrading) type.upgradeMunitionsCost() else 0
            val investedPow = type.powerCost + if (slot.tier >= 2 || slot.upgrading) type.upgradePowerCost() else 0
            val refundMun = investedMun * Tuning.SCRAP_REFUND_RATIO
            val refundPow = investedPow * Tuning.SCRAP_REFUND_RATIO
            fort.munitions = (fort.munitions + refundMun).coerceAtMost(Tuning.MAX_MUNITIONS)
            fort.power = (fort.power + refundPow).coerceAtMost(Tuning.MAX_POWER)
        }

        clearSlotToEmpty(slot)
        recalculateShieldCap(fort)
        state.audioEvents.add(SimAudioEvent.MODULE_SCRAPPED)
        return true
    }

    fun lockTarget(side: Side, weaponSlotIndex: Int, enemyTargetIndex: Int): Boolean {
        if (state.phase != GamePhase.PLAYING && state.phase != GamePhase.PAUSED) return false
        if (!TargetIndices.isValid(enemyTargetIndex)) return false
        val fort = state.fortOf(side)
        if (weaponSlotIndex !in fort.slots.indices) return false
        val slot = fort.slots[weaponSlotIndex]
        if (slot.moduleType?.isWeapon != true || (slot.state != SlotState.READY && slot.state != SlotState.BUILDING)) {
            return false
        }

        // Allow targeting enemy Core Reactor or any non-empty/non-destroyed enemy bay
        val enemyFort = state.fortOf(side.opponent())
        if (enemyTargetIndex != TargetIndices.CORE_REACTOR) {
            val enemySlot = enemyFort.slots[enemyTargetIndex]
            if (!enemySlot.isAliveStructure) return false
        }

        slot.targetIndex = enemyTargetIndex
        return true
    }

    fun setRepairPriority(side: Side, targetIndex: Int?): Boolean {
        if (targetIndex != null && !TargetIndices.isValid(targetIndex)) return false
        state.fortOf(side).repairPrioritySlot = targetIndex
        return true
    }

    fun triggerSalvoSync(side: Side): Boolean {
        if (state.phase != GamePhase.PLAYING) return false
        val fort = state.fortOf(side)
        if (fort.salvoSyncCooldown > 0f || fort.salvoSyncHoldTimer > 0f) return false
        if (fort.readyWeaponCount() <= 0) return false

        fort.salvoSyncHoldTimer = Tuning.SALVO_SYNC_HOLD_SECONDS
        fort.salvoSyncCooldown = Tuning.SALVO_SYNC_COOLDOWN_SECONDS
        fort.salvoSyncUses++

        for (slot in fort.slots) {
            if (slot.isOperationalWeapon) {
                slot.holdingForSalvo = true
            }
        }

        state.audioEvents.add(SimAudioEvent.SALVO_SYNC_CHARGE)
        state.vfxEvents.add(VfxEvent.SalvoCharge(side))
        return true
    }

    fun triggerEmergencyPatch(side: Side, preferredTargetIndex: Int? = null): Boolean {
        if (state.phase != GamePhase.PLAYING) return false
        val fort = state.fortOf(side)
        if (fort.emergencyPatchCooldown > 0f) return false

        var healBudget = Tuning.EMERGENCY_PATCH_HEAL_HP
        var totalHealed = 0f

        // 1. Heal explicit target or priority override first if damaged
        val firstTarget = preferredTargetIndex ?: fort.repairPrioritySlot
        if (firstTarget != null) {
            val used = applyHealToTarget(fort, firstTarget, healBudget)
            healBudget -= used
            totalHealed += used
        }

        // 2. Spill remaining Emergency Patch burst across lowest-HP% damaged structures (including Core)
        while (healBudget > 0.5f) {
            val nextIdx = findMostDamagedTarget(fort) ?: break
            val used = applyHealToTarget(fort, nextIdx, healBudget)
            if (used <= 0.01f) break
            healBudget -= used
            totalHealed += used
        }

        if (totalHealed <= 0.01f) return false

        fort.emergencyPatchCooldown = Tuning.EMERGENCY_PATCH_COOLDOWN_SECONDS
        fort.emergencyPatchUses++
        state.audioEvents.add(SimAudioEvent.EMERGENCY_PATCH)
        return true
    }

    fun drainAudioEvents(out: MutableList<SimAudioEvent>) {
        out.addAll(state.audioEvents)
        state.audioEvents.clear()
    }

    fun drainVfxEvents(out: MutableList<VfxEvent>) {
        out.addAll(state.vfxEvents)
        state.vfxEvents.clear()
    }

    // --- Internal Simulation Steps ---

    private fun createInitialMatchState(
        rivalCommander: CommanderId,
        playerAiCommander: CommanderId?,
    ): BastionMatchState {
        val playerFort = createStarterFort(Side.PLAYER)
        val rivalFort = createStarterFort(Side.RIVAL)
        return BastionMatchState(
            phase = GamePhase.TITLE,
            simSpeed = SimSpeed.NORMAL_1X,
            rivalCommander = rivalCommander,
            playerAiCommander = playerAiCommander,
            playerFort = playerFort,
            rivalFort = rivalFort,
        )
    }

    private fun createStarterFort(side: Side): FortState {
        val placements = FortLayout.placementsFor(side)
        val slots = placements.map { FortSlot(index = it.slotIndex, placement = it) }
        val fort = FortState(
            side = side,
            core = FortLayout.corePlacementFor(side),
            slots = slots,
        )

        // Starter Supply Dynamo (Rear-Low) active at t = 0
        val dynamoSlot = fort.slots[Tuning.STARTER_DYNAMO_SLOT]
        dynamoSlot.state = SlotState.READY
        dynamoSlot.moduleType = ModuleType.SUPPLY_DYNAMO
        dynamoSlot.tier = 1
        dynamoSlot.maxHp = ModuleType.SUPPLY_DYNAMO.baseHp
        dynamoSlot.hp = ModuleType.SUPPLY_DYNAMO.baseHp

        // Starter Light Mortar (Front-Low) active at t = 0 so shells fly within 4 seconds
        val mortarSlot = fort.slots[Tuning.STARTER_MORTAR_SLOT]
        mortarSlot.state = SlotState.READY
        mortarSlot.moduleType = ModuleType.LIGHT_MORTAR
        mortarSlot.tier = 1
        mortarSlot.maxHp = ModuleType.LIGHT_MORTAR.baseHp
        mortarSlot.hp = ModuleType.LIGHT_MORTAR.baseHp
        mortarSlot.reloadTimer = Tuning.STARTER_MORTAR_INITIAL_RELOAD
        mortarSlot.targetIndex = Tuning.STARTER_MORTAR_SLOT

        return fort
    }

    private fun stepFortEconomyAndTimers(fort: FortState, dt: Float) {
        val munGain = fort.munitionsPerSec(state.overdriveActive) * dt
        val powGain = fort.powerPerSec(state.overdriveActive) * dt

        fort.munitions = (fort.munitions + munGain).coerceAtMost(Tuning.MAX_MUNITIONS)
        fort.power = (fort.power + powGain).coerceAtMost(Tuning.MAX_POWER)
        fort.totalMunitionsEarned += munGain
        fort.totalPowerEarned += powGain

        if (fort.salvoSyncCooldown > 0f) {
            fort.salvoSyncCooldown = (fort.salvoSyncCooldown - dt).coerceAtLeast(0f)
        }
        if (fort.emergencyPatchCooldown > 0f) {
            fort.emergencyPatchCooldown = (fort.emergencyPatchCooldown - dt).coerceAtLeast(0f)
        }
        if (fort.core.flashTimer > 0f) {
            fort.core.flashTimer = (fort.core.flashTimer - dt).coerceAtLeast(0f)
        }

        for (slot in fort.slots) {
            if (slot.recoilTimer > 0f) slot.recoilTimer = (slot.recoilTimer - dt).coerceAtLeast(0f)
            if (slot.flashTimer > 0f) slot.flashTimer = (slot.flashTimer - dt).coerceAtLeast(0f)
            if (slot.flakCooldown > 0f) slot.flakCooldown = (slot.flakCooldown - dt).coerceAtLeast(0f)

            // Construction progress
            if (slot.state == SlotState.BUILDING && slot.moduleType != null) {
                val prevFrac = slot.buildProgress
                slot.buildRemaining = (slot.buildRemaining - dt).coerceAtLeast(0f)
                val nextFrac = slot.buildProgress
                // Smoothly raise HP from 35% to 100% over build duration (minus any damage taken)
                val hpGain = (nextFrac - prevFrac) * slot.maxHp * 0.65f
                slot.hp = (slot.hp + hpGain).coerceAtMost(slot.maxHp)

                if (slot.buildRemaining <= 0f) {
                    slot.state = SlotState.READY
                    slot.buildRemaining = 0f
                    if (slot.moduleType == ModuleType.SHIELD_DOME) {
                        recalculateShieldCap(fort, addFreshShield = true, tierMult = slot.tierOutputMultiplier)
                    }
                    state.audioEvents.add(SimAudioEvent.MODULE_READY)
                    state.vfxEvents.add(
                        VfxEvent.BuildComplete(
                            side = fort.side,
                            x = slot.placement.centerX,
                            y = slot.placement.centerY,
                            upgraded = false,
                        ),
                    )
                }
            }

            // Tier-2 Upgrade progress
            if (slot.isReady && slot.upgrading) {
                slot.upgradeRemaining = (slot.upgradeRemaining - dt).coerceAtLeast(0f)
                if (slot.upgradeRemaining <= 0f) {
                    slot.upgrading = false
                    slot.tier = 2
                    val type = slot.moduleType!!
                    val oldMax = slot.maxHp
                    val newMax = (type.baseHp * Tuning.UPGRADE_HP_MULTIPLIER).roundToInt().toFloat()
                    slot.maxHp = newMax
                    slot.hp = (slot.hp + (newMax - oldMax)).coerceAtMost(newMax)
                    if (type == ModuleType.SHIELD_DOME) {
                        recalculateShieldCap(fort, addFreshShield = true, tierMult = Tuning.UPGRADE_OUTPUT_MULTIPLIER - 1f)
                    }
                    state.audioEvents.add(SimAudioEvent.MODULE_UPGRADE_READY)
                    state.vfxEvents.add(
                        VfxEvent.BuildComplete(
                            side = fort.side,
                            x = slot.placement.centerX,
                            y = slot.placement.centerY,
                            upgraded = true,
                        ),
                    )
                }
            }
        }
    }

    private fun stepFortModules(fort: FortState, enemyFort: FortState, dt: Float) {
        val reloadRate = if (state.overdriveActive) Tuning.OVERDRIVE_RELOAD_MULTIPLIER else 1f
        val defenseEfficiency = if (state.overdriveActive) Tuning.OVERDRIVE_DEFENSE_ATTRITION else 1f

        // 1. Handle Salvo Sync 0.6s hold & simultaneous volley release
        if (fort.salvoSyncHoldTimer > 0f) {
            fort.salvoSyncHoldTimer = (fort.salvoSyncHoldTimer - dt).coerceAtLeast(0f)
            if (fort.salvoSyncHoldTimer <= 0f) {
                var firedCount = 0
                for (slot in fort.slots) {
                    if (slot.isOperationalWeapon) {
                        slot.holdingForSalvo = false
                        fireWeaponSlot(fort, slot, enemyFort)
                        firedCount++
                    }
                }
                if (firedCount > 0) {
                    state.audioEvents.add(SimAudioEvent.SALVO_SYNC_FIRE)
                    state.vfxEvents.add(VfxEvent.SalvoVolley(fort.side, firedCount))
                    state.screenShake = maxOf(state.screenShake, 3.5f)
                }
            }
        }

        // 2. Step each READY module
        var totalShieldRegen = 0f
        var totalRepairHeal = 0f

        for (slot in fort.slots) {
            if (!slot.isReady) continue
            val type = slot.moduleType ?: continue

            when (type) {
                ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON -> {
                    if (fort.salvoSyncHoldTimer > 0f) {
                        slot.holdingForSalvo = true
                        slot.reloadTimer = (slot.reloadTimer - dt * reloadRate).coerceAtLeast(0f)
                    } else {
                        slot.holdingForSalvo = false
                        slot.reloadTimer -= dt * reloadRate
                        if (slot.reloadTimer <= 0f) {
                            fireWeaponSlot(fort, slot, enemyFort)
                        }
                    }
                }
                ModuleType.SHIELD_DOME -> {
                    totalShieldRegen += Tuning.SHIELD_REGEN_PER_SEC * slot.tierOutputMultiplier * defenseEfficiency
                }
                ModuleType.REPAIR_BAY -> {
                    totalRepairHeal += Tuning.REPAIR_HEAL_PER_SEC * slot.tierOutputMultiplier * defenseEfficiency
                }
                ModuleType.FLAK_TURRET, ModuleType.SUPPLY_DYNAMO -> Unit
            }
        }

        // 3. Apply Shield Barrier regeneration
        recalculateShieldCap(fort)
        if (fort.shieldBarrierMaxHp > 0f && totalShieldRegen > 0f) {
            fort.shieldBarrierHp = (fort.shieldBarrierHp + totalShieldRegen * dt).coerceAtMost(fort.shieldBarrierMaxHp)
        }

        // 4. Apply Repair Bay auto-repair with player priority override
        if (totalRepairHeal > 0f) {
            val repairAmount = totalRepairHeal * dt
            val priority = fort.repairPrioritySlot
            val healedPriority = if (priority != null) {
                applyHealToTarget(fort, priority, repairAmount, emitVfx = false)
            } else {
                0f
            }
            val leftover = repairAmount - healedPriority
            if (leftover > 0.001f) {
                val fallbackIdx = findMostDamagedTarget(fort)
                if (fallbackIdx != null) {
                    applyHealToTarget(fort, fallbackIdx, leftover, emitVfx = false)
                }
            }
        }
    }

    private fun fireWeaponSlot(fort: FortState, slot: FortSlot, enemyFort: FortState) {
        val type = slot.moduleType ?: return
        if (!type.isWeapon) return

        // Auto-reacquire a live target if the locked slot was destroyed or cleared
        val resolvedTarget = resolveValidTarget(slot.targetIndex, enemyFort)
        slot.targetIndex = resolvedTarget

        val (targetX, targetY) = enemyFort.targetPoint(resolvedTarget)
        val fromX = slot.placement.muzzleX
        val fromY = slot.placement.muzzleY
        val isMortar = type == ModuleType.LIGHT_MORTAR

        val solution = BastionBallistics.solveArc(
            fromX = fromX,
            fromY = fromY,
            toX = targetX,
            toY = targetY,
            highArc = isMortar,
        )

        val lateEscalationMult = if (state.elapsedSeconds > Tuning.LATE_OVERDRIVE_START_SECONDS) {
            1f + (state.elapsedSeconds - Tuning.LATE_OVERDRIVE_START_SECONDS) * Tuning.LATE_OVERDRIVE_DAMAGE_RATE_PER_SEC
        } else {
            1f
        }
        val baseDamage = if (isMortar) Tuning.MORTAR_DAMAGE else Tuning.CANNON_DAMAGE
        val damage = baseDamage * slot.tierOutputMultiplier * lateEscalationMult
        val splashDamage = if (isMortar) Tuning.MORTAR_SPLASH_DAMAGE * slot.tierOutputMultiplier * lateEscalationMult else 0f
        val kind = if (isMortar) ProjectileKind.MORTAR else ProjectileKind.CANNON

        state.projectiles.add(
            ProjectileState(
                id = nextProjectileId++,
                owner = fort.side,
                sourceSlotIndex = slot.index,
                targetIndex = resolvedTarget,
                kind = kind,
                x = fromX,
                y = fromY,
                vx = solution.vx,
                vy = solution.vy,
                damage = damage,
                splashDamage = splashDamage,
                highArc = isMortar,
                bypassesFrontShield = isMortar,
                targetX = targetX,
                targetY = targetY,
                expectedFlightTime = solution.flightTime,
            ),
        )

        slot.reloadTimer = baseReloadSeconds(type)
        slot.recoilTimer = 0.25f
        fort.shotsFired++

        state.audioEvents.add(if (isMortar) SimAudioEvent.MORTAR_FIRE else SimAudioEvent.CANNON_FIRE)
        state.vfxEvents.add(VfxEvent.MuzzleFlash(fort.side, fromX, fromY, kind))
    }

    private fun stepProjectiles(dt: Float) {
        val iterator = state.projectiles.iterator()
        while (iterator.hasNext()) {
            val proj = iterator.next()
            val attackerFort = state.fortOf(proj.owner)
            val defenderFort = state.fortOf(proj.owner.opponent())

            when (val outcome = BastionBallistics.stepProjectile(proj, dt, defenderFort, state.overdriveActive)) {
                is BastionBallistics.StepOutcome.InFlight -> Unit

                is BastionBallistics.StepOutcome.ShieldBlocked -> {
                    defenderFort.cannonHitsBlockedByShield++
                    val before = defenderFort.shieldBarrierHp
                    defenderFort.shieldBarrierHp = (before - proj.damage).coerceAtLeast(0f)
                    val broken = before > 0f && defenderFort.shieldBarrierHp <= 0f
                    state.audioEvents.add(if (broken) SimAudioEvent.SHIELD_BREAK else SimAudioEvent.SHIELD_BLOCK)
                    state.vfxEvents.add(VfxEvent.ShieldRipple(defenderFort.side, outcome.x, outcome.y, broken))
                    if (broken) state.screenShake = maxOf(state.screenShake, 4.0f)
                    iterator.remove()
                }

                is BastionBallistics.StepOutcome.FlakIntercepted -> {
                    defenderFort.shellsInterceptedByUs++
                    state.audioEvents.add(SimAudioEvent.FLAK_INTERCEPT)
                    state.vfxEvents.add(
                        VfxEvent.FlakPuffball(
                            side = defenderFort.side,
                            x = outcome.x,
                            y = outcome.y,
                            radius = Tuning.FLAK_INTERCEPT_RADIUS,
                        ),
                    )
                    iterator.remove()
                }

                is BastionBallistics.StepOutcome.Impact -> {
                    applyImpactDamage(attackerFort, defenderFort, proj, outcome.hitTargetIndex, outcome.x, outcome.y)
                    iterator.remove()
                }

                is BastionBallistics.StepOutcome.OutOfBounds -> {
                    iterator.remove()
                }
            }
        }
    }

    private fun applyImpactDamage(
        attackerFort: FortState,
        defenderFort: FortState,
        proj: ProjectileState,
        targetIndex: Int,
        impactX: Float,
        impactY: Float,
    ) {
        val directDealt = dealDamageToTarget(defenderFort, targetIndex, proj.damage)
        attackerFort.damageDealtToEnemy += directDealt

        // Mortar splash damages adjacent live bays unless absorbed by an active Front Shield Dome
        if (proj.splashDamage > 0f) {
            for (slot in defenderFort.slots) {
                if (slot.index == targetIndex || !slot.isAliveStructure) continue
                val dist = hypot(slot.placement.centerX - impactX, slot.placement.centerY - impactY)
                if (dist <= Tuning.MORTAR_SPLASH_RADIUS) {
                    if (defenderFort.hasActiveShieldBarrier()) {
                        val absorbed = minOf(defenderFort.shieldBarrierHp, proj.splashDamage)
                        defenderFort.shieldBarrierHp -= absorbed
                        defenderFort.splashDamageBlockedByShield += absorbed
                        val overflow = proj.splashDamage - absorbed
                        if (overflow > 0f) {
                            attackerFort.damageDealtToEnemy += dealDamageToTarget(defenderFort, slot.index, overflow)
                        }
                    } else {
                        attackerFort.damageDealtToEnemy += dealDamageToTarget(defenderFort, slot.index, proj.splashDamage)
                    }
                }
            }
        }

        state.audioEvents.add(SimAudioEvent.SHELL_IMPACT)
        state.vfxEvents.add(
            VfxEvent.ShellImpact(
                x = impactX,
                y = impactY,
                radius = if (proj.kind == ProjectileKind.MORTAR) 28f else 20f,
                kind = proj.kind,
            ),
        )
        state.screenShake = maxOf(state.screenShake, if (targetIndex == TargetIndices.CORE_REACTOR) 4.5f else 2.5f)
    }

    private fun dealDamageToTarget(defenderFort: FortState, targetIndex: Int, rawDamage: Float): Float {
        if (rawDamage <= 0f) return 0f

        if (targetIndex == TargetIndices.CORE_REACTOR || targetIndex !in defenderFort.slots.indices) {
            val prev = defenderFort.core.hp
            defenderFort.core.hp = (prev - rawDamage).coerceAtLeast(0f)
            defenderFort.core.flashTimer = 0.16f
            if (prev > 0f && defenderFort.core.hp <= 0f) {
                state.hitstopTimer = Tuning.HITSTOP_SECONDS
                state.vfxEvents.add(
                    VfxEvent.RivetBurst(
                        side = defenderFort.side,
                        x = defenderFort.core.centerX,
                        y = defenderFort.core.centerY,
                        isCore = true,
                    ),
                )
            }
            return prev - defenderFort.core.hp
        }

        val slot = defenderFort.slots[targetIndex]
        if (!slot.isAliveStructure) {
            // If target slot was just destroyed mid-flight, redirect impact to Core Reactor only if none alive
            return 0f
        }

        val prev = slot.hp
        slot.hp = (prev - rawDamage).coerceAtLeast(0f)
        slot.flashTimer = 0.16f

        if (prev > 0f && slot.hp <= 0f) {
            val wasShield = slot.moduleType == ModuleType.SHIELD_DOME
            slot.state = SlotState.DESTROYED
            slot.upgrading = false
            slot.upgradeRemaining = 0f
            slot.holdingForSalvo = false
            slot.hp = 0f
            if (wasShield) {
                recalculateShieldCap(defenderFort)
            }
            state.hitstopTimer = Tuning.HITSTOP_SECONDS
            state.audioEvents.add(SimAudioEvent.MODULE_DESTROYED)
            state.vfxEvents.add(
                VfxEvent.RivetBurst(
                    side = defenderFort.side,
                    x = slot.placement.centerX,
                    y = slot.placement.centerY,
                    isCore = false,
                ),
            )
            state.screenShake = maxOf(state.screenShake, 5.0f)
        }
        return prev - slot.hp
    }

    private fun checkMatchEnd() {
        val playerDead = state.playerFort.core.isDestroyed
        val rivalDead = state.rivalFort.core.isDestroyed
        if (!playerDead && !rivalDead) return

        if (rivalDead && !playerDead) {
            state.winner = Side.PLAYER
            state.phase = GamePhase.VICTORY
            state.audioEvents.add(SimAudioEvent.VICTORY)
        } else if (playerDead && !rivalDead) {
            state.winner = Side.RIVAL
            state.phase = GamePhase.DEFEAT
            state.audioEvents.add(SimAudioEvent.DEFEAT)
        } else {
            // Simultaneous exact-tick Core destruction: tie-break by damage dealt, then player advantage
            val winner = if (state.playerFort.damageDealtToEnemy >= state.rivalFort.damageDealtToEnemy) {
                Side.PLAYER
            } else {
                Side.RIVAL
            }
            state.winner = winner
            state.phase = if (winner == Side.PLAYER) GamePhase.VICTORY else GamePhase.DEFEAT
            state.audioEvents.add(if (winner == Side.PLAYER) SimAudioEvent.VICTORY else SimAudioEvent.DEFEAT)
        }
    }

    private fun applyHealToTarget(
        fort: FortState,
        targetIndex: Int,
        amount: Float,
        emitVfx: Boolean = true,
    ): Float {
        if (amount <= 0f) return 0f

        if (targetIndex == TargetIndices.CORE_REACTOR) {
            val missing = fort.core.maxHp - fort.core.hp
            if (missing <= 0f || fort.core.isDestroyed) return 0f
            val healed = minOf(missing, amount)
            fort.core.hp += healed
            if (emitVfx) {
                state.vfxEvents.add(VfxEvent.RepairSpark(fort.side, fort.core.centerX, fort.core.centerY, healed))
            }
            return healed
        }

        if (targetIndex !in fort.slots.indices) return 0f
        val slot = fort.slots[targetIndex]
        if (!slot.isAliveStructure) return 0f
        val missing = slot.maxHp - slot.hp
        if (missing <= 0f) return 0f
        val healed = minOf(missing, amount)
        slot.hp += healed
        if (emitVfx) {
            state.vfxEvents.add(VfxEvent.RepairSpark(fort.side, slot.placement.centerX, slot.placement.centerY, healed))
        }
        return healed
    }

    private fun findMostDamagedTarget(fort: FortState): Int? {
        var bestIdx: Int? = null
        var lowestRatio = 0.9999f

        if (!fort.core.isDestroyed && fort.core.hpRatio < lowestRatio) {
            lowestRatio = fort.core.hpRatio
            bestIdx = TargetIndices.CORE_REACTOR
        }
        for (slot in fort.slots) {
            if (slot.isAliveStructure && slot.hpRatio < lowestRatio) {
                lowestRatio = slot.hpRatio
                bestIdx = slot.index
            }
        }
        return bestIdx
    }

    private fun recalculateShieldCap(
        fort: FortState,
        addFreshShield: Boolean = false,
        tierMult: Float = 1f,
    ) {
        var cap = 0f
        for (slot in fort.slots) {
            if (slot.isReady && slot.moduleType == ModuleType.SHIELD_DOME) {
                cap += Tuning.SHIELD_BARRIER_HP * slot.tierOutputMultiplier
            }
        }
        fort.shieldBarrierMaxHp = cap
        if (cap <= 0f) {
            fort.shieldBarrierHp = 0f
        } else {
            if (addFreshShield) {
                fort.shieldBarrierHp += Tuning.SHIELD_BARRIER_HP * tierMult
            }
            fort.shieldBarrierHp = fort.shieldBarrierHp.coerceIn(0f, cap)
        }
    }

    private fun resolveValidTarget(currentTarget: Int, enemyFort: FortState): Int {
        if (currentTarget == TargetIndices.CORE_REACTOR) return TargetIndices.CORE_REACTOR
        if (currentTarget in enemyFort.slots.indices && enemyFort.slots[currentTarget].isAliveStructure) {
            return currentTarget
        }
        // Fallback to any live enemy module (prefer weapons/dynamos), otherwise enemy Core Reactor
        val livePriority = enemyFort.slots.firstOrNull {
            it.isAliveStructure && (it.moduleType?.isWeapon == true || it.moduleType == ModuleType.SUPPLY_DYNAMO)
        } ?: enemyFort.slots.firstOrNull { it.isAliveStructure }
        return livePriority?.index ?: TargetIndices.CORE_REACTOR
    }

    private fun defaultTargetFor(enemySide: Side, weaponType: ModuleType): Int {
        val enemyFort = state.fortOf(enemySide)
        if (weaponType == ModuleType.LIGHT_MORTAR) {
            val shieldOrDynamo = enemyFort.slots.firstOrNull {
                it.isAliveStructure && (it.moduleType == ModuleType.SHIELD_DOME || it.moduleType == ModuleType.SUPPLY_DYNAMO)
            }
            if (shieldOrDynamo != null) return shieldOrDynamo.index
        } else {
            val flakOrWeapon = enemyFort.slots.firstOrNull {
                it.isAliveStructure && (it.moduleType == ModuleType.FLAK_TURRET || it.moduleType?.isWeapon == true)
            }
            if (flakOrWeapon != null) return flakOrWeapon.index
        }
        return enemyFort.slots.firstOrNull { it.isAliveStructure }?.index ?: TargetIndices.CORE_REACTOR
    }

    private fun clearSlotToEmpty(slot: FortSlot) {
        slot.state = SlotState.EMPTY
        slot.moduleType = null
        slot.tier = 1
        slot.hp = 0f
        slot.maxHp = 0f
        slot.buildRemaining = 0f
        slot.buildDuration = 0f
        slot.upgrading = false
        slot.upgradeRemaining = 0f
        slot.reloadTimer = 0f
        slot.holdingForSalvo = false
        slot.flakCooldown = 0f
        slot.recoilTimer = 0f
        slot.flashTimer = 0f
    }

    private fun baseReloadSeconds(type: ModuleType): Float = when (type) {
        ModuleType.LIGHT_MORTAR -> Tuning.MORTAR_RELOAD_SECONDS
        ModuleType.DIRECT_CANNON -> Tuning.CANNON_RELOAD_SECONDS
        else -> 0f
    }
}
