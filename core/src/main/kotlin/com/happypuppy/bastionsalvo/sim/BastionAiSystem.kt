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
        val slots = fort.slots
        // Set Repair Bay priority to Core Reactor whenever Core drops below threshold
        if (fort.core.hpRatio <= Tuning.AI_CORE_REPAIR_HP_THRESHOLD) {
            engine.setRepairPriority(side, TargetIndices.CORE_REACTOR)
        } else {
            var endangeredIdx = -1
            var lowestRatio = 0.65f
            for (i in 0 until slots.size) {
                val s = slots[i]
                if (s.isAliveStructure && s.hpRatio < lowestRatio) {
                    lowestRatio = s.hpRatio
                    endangeredIdx = s.index
                }
            }
            engine.setRepairPriority(side, if (endangeredIdx >= 0) endangeredIdx else null)
        }

        if (!engine.isEmergencyPatchUnlocked(side) || fort.emergencyPatchCooldown > 0f) return

        val coreNeedsPatch = fort.core.hpRatio <= profile.patchHpThreshold
        var criticalBayNeedsPatch = false
        var totalMissingHp = fort.core.maxHp - fort.core.hp
        for (i in 0 until slots.size) {
            val s = slots[i]
            if (s.isAliveStructure) {
                totalMissingHp += (s.maxHp - s.hp)
                if (!criticalBayNeedsPatch && s.isReady && s.hpRatio <= 0.35f) {
                    val t = s.moduleType
                    if (t?.isWeapon == true || t == ModuleType.SHIELD_DOME || t == ModuleType.SUPPLY_DYNAMO) {
                        criticalBayNeedsPatch = true
                    }
                }
            }
        }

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
        if (!engine.isSalvoSyncUnlocked(side) || fort.salvoSyncCooldown > 0f || fort.salvoSyncHoldTimer > 0f) return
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
        val ownSlots = fort.slots
        val enemySlots = enemy.slots
        for (i in 0 until ownSlots.size) {
            val slot = ownSlots[i]
            if (!slot.isOperationalWeapon) continue
            val isMortar = slot.moduleType == ModuleType.LIGHT_MORTAR

            // Cadets keep existing live targets most ticks; smarter commanders retarget dynamically
            val keepChance = (1f - profile.counterReactivity) * 0.65f
            if (slot.targetIndex != TargetIndices.CORE_REACTOR &&
                enemySlots[slot.targetIndex].isAliveStructure &&
                prng.nextFloat() < keepChance
            ) {
                continue
            }

            var bestTarget = TargetIndices.CORE_REACTOR
            var bestScore = scoreCoreTarget(enemy, isMortar, profile, overdrive) + prng.nextFloat(0f, 4f)

            for (j in 0 until enemySlots.size) {
                val enemySlot = enemySlots[j]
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
        val slots = fort.slots
        val enemySlots = enemy.slots
        val overdrive = engine.state.overdriveActive

        // Single-pass zero-alloc tally of own and enemy module counts
        var openCount = 0
        var filledSlots = 0
        var ownMortars = 0
        var ownCannons = 0
        var ownFlak = 0
        var ownShield = 0
        var ownRepair = 0
        var ownDynamo = 0
        var hasUpgradable = false
        for (i in 0 until slots.size) {
            val s = slots[i]
            if (s.state == SlotState.EMPTY || s.state == SlotState.DESTROYED) {
                openCount++
            } else {
                filledSlots++
                if (s.isReady && s.tier == 1 && !s.upgrading) hasUpgradable = true
                when (s.moduleType) {
                    ModuleType.LIGHT_MORTAR -> ownMortars++
                    ModuleType.DIRECT_CANNON -> ownCannons++
                    ModuleType.FLAK_TURRET -> ownFlak++
                    ModuleType.SHIELD_DOME -> ownShield++
                    ModuleType.REPAIR_BAY -> ownRepair++
                    ModuleType.SUPPLY_DYNAMO -> ownDynamo++
                    null -> Unit
                }
            }
        }
        val ownWeapons = ownMortars + ownCannons

        var enemyMortars = 0
        var enemyCannons = 0
        var enemyFlak = 0
        var enemyShield = 0
        var enemyReadyMortars = 0
        var enemyReadyCannons = 0
        for (i in 0 until enemySlots.size) {
            val s = enemySlots[i]
            if (s.state == SlotState.READY || s.state == SlotState.BUILDING) {
                when (s.moduleType) {
                    ModuleType.LIGHT_MORTAR -> {
                        enemyMortars++
                        if (s.isReady) enemyReadyMortars++
                    }
                    ModuleType.DIRECT_CANNON -> {
                        enemyCannons++
                        if (s.isReady) enemyReadyCannons++
                    }
                    ModuleType.FLAK_TURRET -> enemyFlak++
                    ModuleType.SHIELD_DOME -> enemyShield++
                    else -> Unit
                }
            }
        }

        // Evaluate best build candidate (respecting stage module unlocks)
        val windForce = engine.state.windForce
        var bestBuildType: ModuleType? = null
        var bestBuildScore = Float.NEGATIVE_INFINITY
        if (openCount > 0) {
            val entries = ModuleType.entries
            for (i in 0 until entries.size) {
                val type = entries[i]
                if (!engine.isModuleUnlocked(side, type)) continue
                val score = scoreBuildModule(
                    type, side, fort, profile, overdrive, windForce,
                    ownMortars, ownCannons, ownWeapons, ownFlak, ownShield, ownRepair, ownDynamo,
                    enemyMortars, enemyCannons, enemyFlak, enemyShield,
                ) + prng.nextFloat(0f, 6f)
                if (score > bestBuildScore) {
                    bestBuildScore = score
                    bestBuildType = type
                }
            }
        }

        // Evaluate best upgrade candidate (respecting Tier-2 unlock gating)
        val upgradesAllowed = engine.isTier2UpgradeUnlocked(side)
        var bestUpgradeSlot: FortSlot? = null
        var bestUpgradeScore = Float.NEGATIVE_INFINITY
        if (hasUpgradable && upgradesAllowed) {
            for (i in 0 until slots.size) {
                val slot = slots[i]
                if (!slot.isReady || slot.tier != 1 || slot.upgrading) continue
                val score = scoreUpgradeSlot(
                    slot, fort, profile, overdrive, filledSlots, ownWeapons, enemyReadyMortars, enemyReadyCannons,
                ) + prng.nextFloat(0f, 5f)
                if (score > bestUpgradeScore) {
                    bestUpgradeScore = score
                    bestUpgradeSlot = slot
                }
            }
        }

        // Decide whether to upgrade or build (or save for the top-priority choice)
        val preferUpgrade = bestUpgradeSlot != null &&
            (openCount == 0 || bestUpgradeScore > bestBuildScore)

        if (preferUpgrade && bestUpgradeSlot != null) {
            if (engine.canAffordUpgrade(side, bestUpgradeSlot.index)) {
                return engine.upgradeModule(side, bestUpgradeSlot.index)
            }
            val type = bestUpgradeSlot.moduleType
            if (type != null && fort.munitions >= type.upgradeMunitionsCost() * 0.65f) {
                return false
            }
        }

        if (bestBuildType != null && openCount > 0) {
            if (engine.canAffordBuild(side, bestBuildType)) {
                val chosenIdx = chooseBestOpenSlotIndex(bestBuildType, slots)
                if (chosenIdx >= 0) return engine.buildModule(side, chosenIdx, bestBuildType)
            }
            if (fort.munitions >= bestBuildType.munitionsCost * 0.60f) {
                return false
            }
        }

        // Fallback: if holding plenty of Munitions (near cap), build or upgrade whatever we can afford
        if (fort.munitions >= 95f) {
            if (openCount > 0) {
                var fallbackType: ModuleType? = null
                var fallbackScore = Float.NEGATIVE_INFINITY
                val entries = ModuleType.entries
                for (i in 0 until entries.size) {
                    val type = entries[i]
                    if (!engine.canAffordBuild(side, type)) continue
                    val score = scoreBuildModule(
                        type, side, fort, profile, overdrive, windForce,
                        ownMortars, ownCannons, ownWeapons, ownFlak, ownShield, ownRepair, ownDynamo,
                        enemyMortars, enemyCannons, enemyFlak, enemyShield,
                    )
                    if (score > fallbackScore) {
                        fallbackScore = score
                        fallbackType = type
                    }
                }
                if (fallbackType != null) {
                    val chosenIdx = chooseBestOpenSlotIndex(fallbackType, slots)
                    if (chosenIdx >= 0) return engine.buildModule(side, chosenIdx, fallbackType)
                }
            }
            if (hasUpgradable && upgradesAllowed) {
                var fallbackSlot: FortSlot? = null
                var fallbackScore = Float.NEGATIVE_INFINITY
                for (i in 0 until slots.size) {
                    val slot = slots[i]
                    if (!slot.isReady || slot.tier != 1 || slot.upgrading) continue
                    if (!engine.canAffordUpgrade(side, slot.index)) continue
                    val score = scoreUpgradeSlot(
                        slot, fort, profile, overdrive, filledSlots, ownWeapons, enemyReadyMortars, enemyReadyCannons,
                    )
                    if (score > fallbackScore) {
                        fallbackScore = score
                        fallbackSlot = slot
                    }
                }
                if (fallbackSlot != null) {
                    return engine.upgradeModule(side, fallbackSlot.index)
                }
            }
        }

        return false
    }

    private fun scoreBuildModule(
        type: ModuleType,
        side: Side,
        fort: FortState,
        profile: CommanderProfile,
        overdrive: Boolean,
        windForce: Float,
        ownMortars: Int,
        ownCannons: Int,
        ownWeapons: Int,
        ownFlak: Int,
        ownShield: Int,
        ownRepair: Int,
        ownDynamo: Int,
        enemyMortars: Int,
        enemyCannons: Int,
        enemyFlak: Int,
        enemyShield: Int,
    ): Float {
        var score = 35f * profile.baseWeightFor(type)
        val tailwind = if (windForce != 0f) {
            windForce * if (side == Side.PLAYER) 1f else -1f
        } else {
            0f
        }

        when (type) {
            ModuleType.LIGHT_MORTAR -> {
                if (ownWeapons < profile.minWeaponsDesired) score += 24f
                if (enemyShield > 0) score += 24f * profile.counterReactivity
                if (enemyFlak >= 2) score -= 18f * profile.counterReactivity
                if (tailwind < -0.25f) score -= 6f * profile.counterReactivity
                else if (tailwind > 0.25f) score += 6f * profile.counterReactivity
                if (overdrive) score += 16f
                if (ownMortars >= 3) score -= 20f
            }
            ModuleType.DIRECT_CANNON -> {
                if (ownWeapons < profile.minWeaponsDesired) score += 26f
                if (enemyFlak > 0) score += 26f * profile.counterReactivity
                if (enemyShield > 0 && ownMortars == 0) score -= 14f * profile.counterReactivity
                if (tailwind < -0.25f) score += 8f * profile.counterReactivity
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
                else if (ownDynamo < profile.maxDynamos && ownWeapons >= 2 && !overdrive) score += 18f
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
        profile: CommanderProfile,
        overdrive: Boolean,
        filledSlots: Int,
        ownWeapons: Int,
        enemyReadyMortars: Int,
        enemyReadyCannons: Int,
    ): Float {
        val type = slot.moduleType ?: return -100f
        var score = 20f + 28f * profile.upgradeAffinity

        // Prefer filling at least 4 slots (and 2+ weapons) before investing heavily in Tier-2 upgrades
        if (filledSlots < 4 || ownWeapons < 2) {
            score -= 28f
        }

        when (type) {
            ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON -> {
                score += 24f
                if (overdrive) score += 26f
            }
            ModuleType.SUPPLY_DYNAMO -> {
                score += if (!overdrive && ownWeapons >= 2) 10f * profile.dynamoWeight else -30f
            }
            ModuleType.FLAK_TURRET -> {
                score += if (enemyReadyMortars >= 2) 16f else -5f
            }
            ModuleType.SHIELD_DOME -> {
                score += if (enemyReadyCannons >= 2 && !overdrive) 16f else -8f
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
        val canBuildCannon = engine.isModuleUnlocked(side, ModuleType.DIRECT_CANNON)
        if (weapons < 3 || (canBuildCannon && cannons == 0 && enemy.countReady(ModuleType.FLAK_TURRET) >= 2)) {
            val slots = fort.slots
            var dynamoCount = 0
            var lastDynamoIdx = -1
            var flakCount = 0
            var lastFlakIdx = -1
            var repairIdx = -1
            for (i in 0 until slots.size) {
                val s = slots[i]
                if (!s.isReady) continue
                when (s.moduleType) {
                    ModuleType.SUPPLY_DYNAMO -> {
                        dynamoCount++
                        lastDynamoIdx = s.index
                    }
                    ModuleType.FLAK_TURRET -> {
                        flakCount++
                        lastFlakIdx = s.index
                    }
                    ModuleType.REPAIR_BAY -> if (repairIdx < 0) repairIdx = s.index
                    else -> Unit
                }
            }
            if (dynamoCount >= 2 && lastDynamoIdx >= 0) {
                engine.scrapModule(side, lastDynamoIdx)
                return
            }
            if (flakCount >= 2 && lastFlakIdx >= 0 && enemy.countReady(ModuleType.LIGHT_MORTAR) <= 1) {
                engine.scrapModule(side, lastFlakIdx)
                return
            }
            if (profile.counterReactivity >= 0.6f && weapons < 2 && repairIdx >= 0) {
                engine.scrapModule(side, repairIdx)
            }
        }
    }

    private fun chooseBestOpenSlotIndex(type: ModuleType, slots: List<FortSlot>): Int {
        var bestIdx = -1
        var bestKey = Int.MIN_VALUE
        for (i in 0 until slots.size) {
            val s = slots[i]
            if (s.state != SlotState.EMPTY && s.state != SlotState.DESTROYED) continue
            val key = when (type) {
                ModuleType.SHIELD_DOME, ModuleType.DIRECT_CANNON ->
                    s.placement.depthCol * 10 - s.placement.deckRow
                ModuleType.FLAK_TURRET ->
                    s.placement.deckRow * 10 + s.placement.depthCol
                ModuleType.SUPPLY_DYNAMO, ModuleType.REPAIR_BAY ->
                    -(s.placement.depthCol * 10 + s.placement.deckRow)
                ModuleType.LIGHT_MORTAR ->
                    s.placement.deckRow * 6 + s.placement.depthCol * 4
            }
            if (key > bestKey) {
                bestKey = key
                bestIdx = s.index
            }
        }
        return bestIdx
    }
}
