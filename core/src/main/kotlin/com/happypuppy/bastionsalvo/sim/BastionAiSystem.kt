package com.happypuppy.bastionsalvo.sim

/**
 * Per-side AI scheduling state (think interval timer only; holds zero secret economic state).
 */
class AiBrainState {
    var thinkTimer: Float = 0.65f

    fun reset() {
        thinkTimer = 0.65f
    }
}

/**
 * Pure-Kotlin fair, non-cheating utility AI modeled on `banner-and-blade/sim/CommanderAiSystem.kt`.
 *
 * Architectural fairness guarantee:
 * - Never writes directly to `FortState.munitions`, `FortState.power`, build timers, reload timers,
 *   or cooldowns.
 * - Executes all actions strictly through the public player command methods on `BastionEngine`.
 * - Can drive either `Side.RIVAL` or `Side.PLAYER` identically for mirror matches and soak tests.
 */
object BastionAiSystem {

    fun stepAi(
        engine: BastionEngine,
        side: Side,
        commanderId: CommanderId,
        brain: AiBrainState,
        dt: Float,
        prng: SplitMix64,
    ) {
        brain.thinkTimer -= dt
        if (brain.thinkTimer > 0f) return

        val profile = CommanderCatalog.profileOf(commanderId)
        // Small deterministic jitter within the fair cadence window avoids lockstep mirror echoes
        val jitter = prng.nextFloat(-0.08f, 0.08f)
        brain.thinkTimer = (profile.thinkIntervalSeconds + jitter)
            .coerceIn(Tuning.AI_THINK_INTERVAL_MIN_SECONDS, Tuning.AI_THINK_INTERVAL_MAX_SECONDS)

        val fort = engine.state.fortOf(side)
        val enemy = engine.state.fortOf(side.opponent())

        // 1. Tactical survival: Emergency Patch & Repair Bay priority
        considerRepairAndPatch(engine, side, fort, profile)

        // 2. Tactical offense: Salvo Sync when 2+ weapons are operational and enemy defenses warrant burst
        considerSalvoSync(engine, side, fort, enemy, profile, prng)

        // 3. Counter-battery target locking
        updateWeaponTargets(engine, side, fort, enemy, profile, prng)

        // 4. Construction or Tier-2 Upgrade decision (max one spend action per think tick)
        if (!considerBuildOrUpgrade(engine, side, fort, enemy, profile, prng)) {
            // If all slots full and low on weapons in Overdrive, allow high-tier commanders to scrap excess eco
            considerOverdriveRefit(engine, side, fort, profile)
        }
    }

    private fun considerRepairAndPatch(
        engine: BastionEngine,
        side: Side,
        fort: FortState,
        profile: CommanderProfile,
    ) {
        // Set Repair Bay priority to Core Reactor whenever Core drops below threshold
        if (fort.core.hpRatio <= Tuning.AI_CORE_REPAIR_HP_THRESHOLD) {
            engine.setRepairPriority(side, TargetIndices.CORE_REACTOR)
        } else {
            val endangeredKeyBay = fort.slots
                .filter { it.isAliveStructure && it.hpRatio < 0.65f }
                .minByOrNull { it.hpRatio }
            engine.setRepairPriority(side, endangeredKeyBay?.index)
        }

        if (fort.emergencyPatchCooldown > 0f) return

        val coreNeedsPatch = fort.core.hpRatio <= profile.patchHpThreshold
        val criticalBayNeedsPatch = fort.slots.any {
            it.isReady && it.hpRatio <= 0.35f &&
                (it.moduleType?.isWeapon == true || it.moduleType == ModuleType.SHIELD_DOME || it.moduleType == ModuleType.SUPPLY_DYNAMO)
        }
        val totalMissingHp = (fort.core.maxHp - fort.core.hp) +
            fort.slots.filter { it.isAliveStructure }.sumOf { (it.maxHp - it.hp).toDouble() }.toFloat()

        if (coreNeedsPatch || (criticalBayNeedsPatch && totalMissingHp >= Tuning.EMERGENCY_PATCH_HEAL_HP * 0.7f)) {
            val preferred = if (coreNeedsPatch) TargetIndices.CORE_REACTOR else null
            engine.triggerEmergencyPatch(side, preferred)
        }
    }

    private fun considerSalvoSync(
        engine: BastionEngine,
        side: Side,
        fort: FortState,
        enemy: FortState,
        profile: CommanderProfile,
        prng: SplitMix64,
    ) {
        if (fort.salvoSyncCooldown > 0f || fort.salvoSyncHoldTimer > 0f) return
        val readyWeapons = fort.readyWeaponCount()
        if (readyWeapons < 2) return

        val enemyHasFlak = enemy.countReady(ModuleType.FLAK_TURRET) > 0
        val enemyHasShield = enemy.hasActiveShieldBarrier()
        val readyMortars = fort.countReady(ModuleType.LIGHT_MORTAR)

        // Prioritize Salvo Sync to saturate enemy Flak, burst enemy Shield, or finish a low Core
        var triggerChance = profile.salvoDiscipline * 0.45f
        if (enemyHasFlak && readyMortars >= 2) triggerChance += 0.40f
        if (enemyHasShield && readyWeapons >= 2) triggerChance += 0.25f
        if (enemy.core.hpRatio < 0.45f || engine.state.overdriveActive) triggerChance += 0.30f

        if (prng.nextFloat() < triggerChance.coerceAtMost(0.95f)) {
            engine.triggerSalvoSync(side)
        }
    }

    private fun updateWeaponTargets(
        engine: BastionEngine,
        side: Side,
        fort: FortState,
        enemy: FortState,
        profile: CommanderProfile,
        prng: SplitMix64,
    ) {
        val overdrive = engine.state.overdriveActive
        for (slot in fort.slots) {
            if (!slot.isOperationalWeapon) continue
            val isMortar = slot.moduleType == ModuleType.LIGHT_MORTAR

            // Cadets keep existing live targets most ticks; smarter commanders retarget dynamically
            val keepChance = (1f - profile.counterReactivity) * 0.65f
            if (slot.targetIndex != TargetIndices.CORE_REACTOR &&
                enemy.slots[slot.targetIndex].isAliveStructure &&
                prng.nextFloat() < keepChance
            ) {
                continue
            }

            var bestTarget = TargetIndices.CORE_REACTOR
            var bestScore = scoreCoreTarget(enemy, isMortar, profile, overdrive) + prng.nextFloat(0f, 4f)

            for (enemySlot in enemy.slots) {
                if (!enemySlot.isAliveStructure) continue
                val score = scoreSlotTarget(enemySlot, enemy, isMortar, profile, overdrive) + prng.nextFloat(0f, 4f)
                if (score > bestScore) {
                    bestScore = score
                    bestTarget = enemySlot.index
                }
            }

            engine.lockTarget(side, slot.index, bestTarget)
        }
    }

    private fun scoreCoreTarget(
        enemy: FortState,
        isMortar: Boolean,
        profile: CommanderProfile,
        overdrive: Boolean,
    ): Float {
        var score = 26f + 22f * profile.targetCoreBias
        if (overdrive) score += 26f // Push for decisive finish during Overdrive
        if (enemy.core.hpRatio < 0.45f) score += 28f
        if (enemy.core.hpRatio < 0.25f) score += 30f

        // Direct Cannons avoid shooting Core if Shield Dome is up (unless Overdrive burst)
        if (!isMortar && enemy.hasActiveShieldBarrier()) {
            score -= if (overdrive) 8f else 18f
        }
        // Mortars bypass Shield Dome cleanly, so Core is an appealing target if enemy relies on Shields
        if (isMortar && enemy.hasActiveShieldBarrier() && enemy.countReady(ModuleType.FLAK_TURRET) == 0) {
            score += 14f
        }
        return score
    }

    private fun scoreSlotTarget(
        enemySlot: FortSlot,
        enemy: FortState,
        isMortar: Boolean,
        profile: CommanderProfile,
        overdrive: Boolean,
    ): Float {
        val type = enemySlot.moduleType ?: return -100f
        var score = when (type) {
            ModuleType.SUPPLY_DYNAMO -> 24f + 26f * profile.targetEcoBias
            ModuleType.FLAK_TURRET -> if (isMortar) 18f else 30f + 16f * profile.counterReactivity
            ModuleType.SHIELD_DOME -> if (isMortar) 32f + 18f * profile.counterReactivity else 24f
            ModuleType.REPAIR_BAY -> 26f + 14f * profile.counterReactivity
            ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON -> 28f + 10f * profile.counterReactivity
        }

        // Focus-fire wounded bays to secure knockouts
        if (enemySlot.hpRatio < 0.5f) score += 16f
        if (enemySlot.tier >= 2) score += 10f
        // During Overdrive, bias away from slow bay trades so matches finish briskly
        if (overdrive && enemy.core.hpRatio < 0.70f) score -= 14f
        return score
    }

    private fun considerBuildOrUpgrade(
        engine: BastionEngine,
        side: Side,
        fort: FortState,
        enemy: FortState,
        profile: CommanderProfile,
        prng: SplitMix64,
    ): Boolean {
        val openSlots = fort.slots.filter { it.state == SlotState.EMPTY || it.state == SlotState.DESTROYED }
        val upgradableSlots = fort.slots.filter { it.isReady && it.tier == 1 && !it.upgrading }

        // Evaluate best build candidate
        var bestBuildType: ModuleType? = null
        var bestBuildScore = Float.NEGATIVE_INFINITY
        if (openSlots.isNotEmpty()) {
            for (type in ModuleType.entries) {
                val score = scoreBuildModule(type, fort, enemy, profile, engine.state.overdriveActive) +
                    prng.nextFloat(0f, 6f)
                if (score > bestBuildScore) {
                    bestBuildScore = score
                    bestBuildType = type
                }
            }
        }

        // Evaluate best upgrade candidate
        var bestUpgradeSlot: FortSlot? = null
        var bestUpgradeScore = Float.NEGATIVE_INFINITY
        if (upgradableSlots.isNotEmpty()) {
            for (slot in upgradableSlots) {
                val score = scoreUpgradeSlot(slot, fort, enemy, profile, engine.state.overdriveActive) +
                    prng.nextFloat(0f, 5f)
                if (score > bestUpgradeScore) {
                    bestUpgradeScore = score
                    bestUpgradeSlot = slot
                }
            }
        }

        // Decide whether to upgrade or build (or save for the top-priority choice)
        val preferUpgrade = bestUpgradeSlot != null &&
            (openSlots.isEmpty() || bestUpgradeScore > bestBuildScore)

        if (preferUpgrade && bestUpgradeSlot != null) {
            if (engine.canAffordUpgrade(side, bestUpgradeSlot.index)) {
                return engine.upgradeModule(side, bestUpgradeSlot.index)
            }
            // Wait if close to affording desired upgrade
            val type = bestUpgradeSlot.moduleType
            if (type != null && fort.munitions >= type.upgradeMunitionsCost() * 0.65f) {
                return false
            }
        }

        if (bestBuildType != null && openSlots.isNotEmpty()) {
            if (engine.canAffordBuild(side, bestBuildType)) {
                val chosenSlot = chooseBestSlotFor(bestBuildType, openSlots)
                return engine.buildModule(side, chosenSlot.index, bestBuildType)
            }
            // Save resources if close to affording our top choice; otherwise check affordable weapon in emergencies
            if (fort.munitions >= bestBuildType.munitionsCost * 0.60f) {
                return false
            }
        }

        // Fallback: if holding plenty of Munitions (near cap), build or upgrade whatever we can afford
        if (fort.munitions >= 95f) {
            if (openSlots.isNotEmpty()) {
                val affordable = ModuleType.entries
                    .filter { engine.canAffordBuild(side, it) }
                    .maxByOrNull { scoreBuildModule(it, fort, enemy, profile, engine.state.overdriveActive) }
                if (affordable != null) {
                    return engine.buildModule(side, chooseBestSlotFor(affordable, openSlots).index, affordable)
                }
            }
            val affordableUpgrade = upgradableSlots
                .filter { engine.canAffordUpgrade(side, it.index) }
                .maxByOrNull { scoreUpgradeSlot(it, fort, enemy, profile, engine.state.overdriveActive) }
            if (affordableUpgrade != null) {
                return engine.upgradeModule(side, affordableUpgrade.index)
            }
        }

        return false
    }

    private fun scoreBuildModule(
        type: ModuleType,
        fort: FortState,
        enemy: FortState,
        profile: CommanderProfile,
        overdrive: Boolean,
    ): Float {
        val ownMortars = fort.countPlannedOrReady(ModuleType.LIGHT_MORTAR)
        val ownCannons = fort.countPlannedOrReady(ModuleType.DIRECT_CANNON)
        val ownWeapons = ownMortars + ownCannons
        val ownFlak = fort.countPlannedOrReady(ModuleType.FLAK_TURRET)
        val ownShield = fort.countPlannedOrReady(ModuleType.SHIELD_DOME)
        val ownRepair = fort.countPlannedOrReady(ModuleType.REPAIR_BAY)
        val ownDynamo = fort.countPlannedOrReady(ModuleType.SUPPLY_DYNAMO)

        val enemyMortars = enemy.countPlannedOrReady(ModuleType.LIGHT_MORTAR)
        val enemyCannons = enemy.countPlannedOrReady(ModuleType.DIRECT_CANNON)
        val enemyFlak = enemy.countPlannedOrReady(ModuleType.FLAK_TURRET)
        val enemyShield = enemy.countPlannedOrReady(ModuleType.SHIELD_DOME)

        var score = 35f * profile.baseWeightFor(type)

        when (type) {
            ModuleType.LIGHT_MORTAR -> {
                if (ownWeapons < profile.minWeaponsDesired) score += 24f
                if (enemyShield > 0) score += 24f * profile.counterReactivity
                if (enemyFlak >= 2) score -= 18f * profile.counterReactivity
                if (overdrive) score += 16f
                if (ownMortars >= 3) score -= 20f
            }
            ModuleType.DIRECT_CANNON -> {
                if (ownWeapons < profile.minWeaponsDesired) score += 26f
                if (enemyFlak > 0) score += 26f * profile.counterReactivity
                if (enemyShield > 0 && ownMortars == 0) score -= 14f * profile.counterReactivity
                if (overdrive) score += 22f
                if (ownCannons >= 3) score -= 20f
            }
            ModuleType.FLAK_TURRET -> {
                if (enemyMortars > ownFlak) score += 28f * profile.counterReactivity
                if (ownFlak >= 2) score -= 45f
                if (enemyMortars == 0) score -= 22f
                if (overdrive) score -= 14f
            }
            ModuleType.SHIELD_DOME -> {
                if (ownShield == 0 && enemyCannons > 0) score += 30f * profile.counterReactivity
                if (ownShield == 0 && ownWeapons >= 2) score += 12f
                if (ownShield >= 1) score -= 48f // Avoid redundant double Shield Domes
                if (overdrive) score -= 18f
            }
            ModuleType.REPAIR_BAY -> {
                if (ownRepair == 0 && (fort.core.hpRatio < 0.85f || ownWeapons >= 2)) score += 18f
                if (ownRepair >= 1) score -= 50f // Single Repair Bay is plenty
                if (overdrive) score -= 20f
            }
            ModuleType.SUPPLY_DYNAMO -> {
                if (ownDynamo == 0) score += 42f // Always replace a destroyed starter Dynamo
                else if (ownDynamo < profile.maxDynamos && !overdrive) score += 14f
                else score -= 60f
            }
        }

        // Prevent building pure defense with 0 weapons
        if (ownWeapons == 0 && !type.isWeapon) {
            score -= 200f
        }
        return score
    }

    private fun scoreUpgradeSlot(
        slot: FortSlot,
        fort: FortState,
        enemy: FortState,
        profile: CommanderProfile,
        overdrive: Boolean,
    ): Float {
        val type = slot.moduleType ?: return -100f
        val filledSlots = fort.slots.count { it.state == SlotState.READY || it.state == SlotState.BUILDING }
        var score = 20f + 28f * profile.upgradeAffinity

        // Prefer filling at least 4 slots (and 2+ weapons) before spending heavily on Tier-2 upgrades
        val ownWeapons = fort.countPlannedOrReady(ModuleType.LIGHT_MORTAR) +
            fort.countPlannedOrReady(ModuleType.DIRECT_CANNON)
        if (filledSlots < 4 || ownWeapons < 2) {
            score -= 28f
        }

        when (type) {
            ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON -> {
                score += 22f
                if (overdrive) score += 26f
            }
            ModuleType.SUPPLY_DYNAMO -> {
                score += if (!overdrive && ownWeapons >= 2) 12f * profile.dynamoWeight else -30f
            }
            ModuleType.FLAK_TURRET -> {
                score += if (enemy.countReady(ModuleType.LIGHT_MORTAR) >= 2) 16f else -5f
            }
            ModuleType.SHIELD_DOME -> {
                score += if (enemy.countReady(ModuleType.DIRECT_CANNON) >= 2 && !overdrive) 16f else -8f
            }
            ModuleType.REPAIR_BAY -> {
                score += if (fort.core.hpRatio < 0.70f && !overdrive) 12f else -10f
            }
        }
        return score
    }

    private fun considerOverdriveRefit(
        engine: BastionEngine,
        side: Side,
        fort: FortState,
        profile: CommanderProfile,
    ) {
        if (!engine.state.overdriveActive) return
        val enemy = engine.state.fortOf(side.opponent())
        val mortars = fort.countPlannedOrReady(ModuleType.LIGHT_MORTAR)
        val cannons = fort.countPlannedOrReady(ModuleType.DIRECT_CANNON)
        val weapons = mortars + cannons

        // Break double-Flak deadlocks: if we only have Mortars into 2+ enemy Flaks, swap a redundant Flak/Dynamo for Cannon space
        if (weapons < 3 || (cannons == 0 && enemy.countReady(ModuleType.FLAK_TURRET) >= 2)) {
            val extraDynamos = fort.slots.filter { it.isReady && it.moduleType == ModuleType.SUPPLY_DYNAMO }
            if (extraDynamos.size >= 2) {
                engine.scrapModule(side, extraDynamos.last().index)
                return
            }
            val extraFlaks = fort.slots.filter { it.isReady && it.moduleType == ModuleType.FLAK_TURRET }
            if (extraFlaks.size >= 2 && enemy.countReady(ModuleType.LIGHT_MORTAR) <= 1) {
                engine.scrapModule(side, extraFlaks.last().index)
                return
            }
            if (profile.counterReactivity >= 0.6f && weapons < 2) {
                val repair = fort.slots.firstOrNull { it.isReady && it.moduleType == ModuleType.REPAIR_BAY }
                if (repair != null) {
                    engine.scrapModule(side, repair.index)
                }
            }
        }
    }

    private fun chooseBestSlotFor(type: ModuleType, openSlots: List<FortSlot>): FortSlot {
        return when (type) {
            // Place Shield Dome & Cannons on forward bays; Flak on high terrace; Dynamo/Repair in protected rear
            ModuleType.SHIELD_DOME, ModuleType.DIRECT_CANNON ->
                openSlots.maxBy { it.placement.depthCol * 10 - it.placement.deckRow }
            ModuleType.FLAK_TURRET ->
                openSlots.maxBy { it.placement.deckRow * 10 + it.placement.depthCol }
            ModuleType.SUPPLY_DYNAMO, ModuleType.REPAIR_BAY ->
                openSlots.minBy { it.placement.depthCol * 10 + it.placement.deckRow }
            ModuleType.LIGHT_MORTAR ->
                openSlots.maxBy { it.placement.deckRow * 6 + it.placement.depthCol * 4 }
        }
    }
}
