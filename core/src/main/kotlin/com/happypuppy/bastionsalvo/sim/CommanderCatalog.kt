package com.happypuppy.bastionsalvo.sim

/**
 * Data-driven catalog of all 6 rival AI commanders in Bastion Salvo.
 *
 * Every commander plays on the exact same Munitions, Power, build-time, reload, and ability
 * cooldown rules as the player; personality differences arise solely from build weights,
 * counter-reactivity, targeting priorities, upgrade timing, and think cadence.
 */
data class CommanderProfile(
    val id: CommanderId,
    val displayName: String,
    val title: String,
    val tagline: String,
    val tier: Int,
    val thinkIntervalSeconds: Float,
    // Base desire weights for each buildable module type
    val mortarWeight: Float,
    val cannonWeight: Float,
    val flakWeight: Float,
    val shieldWeight: Float,
    val repairWeight: Float,
    val dynamoWeight: Float,
    // Tactical decision weights (0f..1f)
    val counterReactivity: Float,
    val upgradeAffinity: Float,
    val salvoDiscipline: Float,
    val patchHpThreshold: Float,
    val targetCoreBias: Float,
    val targetEcoBias: Float,
    val maxDynamos: Int,
    val minWeaponsDesired: Int,
) {
    fun baseWeightFor(type: ModuleType): Float = when (type) {
        ModuleType.LIGHT_MORTAR -> mortarWeight
        ModuleType.DIRECT_CANNON -> cannonWeight
        ModuleType.FLAK_TURRET -> flakWeight
        ModuleType.SHIELD_DOME -> shieldWeight
        ModuleType.REPAIR_BAY -> repairWeight
        ModuleType.SUPPLY_DYNAMO -> dynamoWeight
    }
}

object CommanderCatalog {
    val profiles: List<CommanderProfile> = listOf(
        CommanderProfile(
            id = CommanderId.CADET,
            displayName = "Cadet",
            title = "Brass Academy Trainee",
            tagline = "Steady starter drills and straightforward counter-battery fire.",
            tier = 1,
            thinkIntervalSeconds = 1.48f,
            mortarWeight = 1.10f,
            cannonWeight = 0.90f,
            flakWeight = 0.45f,
            shieldWeight = 0.45f,
            repairWeight = 0.45f,
            dynamoWeight = 0.55f,
            counterReactivity = 0.15f,
            upgradeAffinity = 0.15f,
            salvoDiscipline = 0.20f,
            patchHpThreshold = 0.35f,
            targetCoreBias = 0.50f,
            targetEcoBias = 0.15f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
        CommanderProfile(
            id = CommanderId.SHELL_RUSHER,
            displayName = "Shell Rusher",
            title = "Frontline Barrage Captain",
            tagline = "Packs forward bays with fast Cannons and relentless Salvo Syncs.",
            tier = 2,
            thinkIntervalSeconds = 1.18f,
            mortarWeight = 1.24f,
            cannonWeight = 1.44f,
            flakWeight = 1.02f,
            shieldWeight = 0.96f,
            repairWeight = 0.70f,
            dynamoWeight = 0.74f,
            counterReactivity = 0.58f,
            upgradeAffinity = 0.64f,
            salvoDiscipline = 0.90f,
            patchHpThreshold = 0.54f,
            targetCoreBias = 0.58f,
            targetEcoBias = 0.58f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
        CommanderProfile(
            id = CommanderId.IRON_TURTLE,
            displayName = "Iron Turtle",
            title = "Fortress Bastion Warden",
            tagline = "Stacks Shield Domes and Repair Bays to outlast early volleys.",
            tier = 3,
            thinkIntervalSeconds = 1.15f,
            mortarWeight = 1.15f,
            cannonWeight = 1.08f,
            flakWeight = 1.08f,
            shieldWeight = 1.45f,
            repairWeight = 1.35f,
            dynamoWeight = 0.85f,
            counterReactivity = 0.66f,
            upgradeAffinity = 0.75f,
            salvoDiscipline = 0.64f,
            patchHpThreshold = 0.65f,
            targetCoreBias = 0.48f,
            targetEcoBias = 0.56f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
        CommanderProfile(
            id = CommanderId.FLAK_ACE,
            displayName = "Flak Ace",
            title = "Sky-Ring Interceptor",
            tagline = "Shuts down mortar arcs with layered Flak and punishes with Cannons.",
            tier = 4,
            thinkIntervalSeconds = 1.14f,
            mortarWeight = 0.98f,
            cannonWeight = 1.15f,
            flakWeight = 1.18f,
            shieldWeight = 0.78f,
            repairWeight = 0.70f,
            dynamoWeight = 0.76f,
            counterReactivity = 0.70f,
            upgradeAffinity = 0.60f,
            salvoDiscipline = 0.66f,
            patchHpThreshold = 0.48f,
            targetCoreBias = 0.50f,
            targetEcoBias = 0.58f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
        CommanderProfile(
            id = CommanderId.ECO_BARON,
            displayName = "Eco Baron",
            title = "Brass Foundry Magnate",
            tagline = "Upgrades Supply Dynamos early, then floods Tier-2 artillery salvos.",
            tier = 5,
            thinkIntervalSeconds = 1.00f,
            mortarWeight = 1.22f,
            cannonWeight = 1.36f,
            flakWeight = 1.28f,
            shieldWeight = 1.18f,
            repairWeight = 0.98f,
            dynamoWeight = 1.35f,
            counterReactivity = 0.84f,
            upgradeAffinity = 0.92f,
            salvoDiscipline = 0.86f,
            patchHpThreshold = 0.58f,
            targetCoreBias = 0.58f,
            targetEcoBias = 0.82f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
        CommanderProfile(
            id = CommanderId.GRAND_MARSHAL,
            displayName = "Grand Marshal",
            title = "Supreme Citadel Tactician",
            tagline = "Reads every counter-build, times Salvo Syncs, and targets weak links.",
            tier = 6,
            thinkIntervalSeconds = 0.90f,
            mortarWeight = 1.28f,
            cannonWeight = 1.44f,
            flakWeight = 1.42f,
            shieldWeight = 1.28f,
            repairWeight = 1.12f,
            dynamoWeight = 1.10f,
            counterReactivity = 1.00f,
            upgradeAffinity = 0.98f,
            salvoDiscipline = 0.98f,
            patchHpThreshold = 0.64f,
            targetCoreBias = 0.64f,
            targetEcoBias = 0.88f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
    )

    private val byId: Map<CommanderId, CommanderProfile> = profiles.associateBy { it.id }

    fun profileOf(id: CommanderId): CommanderProfile =
        byId[id] ?: error("Missing CommanderProfile for $id")

    fun byTier(tier: Int): CommanderProfile =
        profiles.firstOrNull { it.tier == tier } ?: profiles.first()
}
