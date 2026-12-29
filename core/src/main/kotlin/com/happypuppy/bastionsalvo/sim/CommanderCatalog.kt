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
            thinkIntervalSeconds = 1.12f,
            mortarWeight = 1.25f,
            cannonWeight = 1.45f,
            flakWeight = 1.00f,
            shieldWeight = 0.95f,
            repairWeight = 0.70f,
            dynamoWeight = 0.75f,
            counterReactivity = 0.62f,
            upgradeAffinity = 0.68f,
            salvoDiscipline = 0.92f,
            patchHpThreshold = 0.55f,
            targetCoreBias = 0.58f,
            targetEcoBias = 0.60f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
        CommanderProfile(
            id = CommanderId.IRON_TURTLE,
            displayName = "Iron Turtle",
            title = "Fortress Bastion Warden",
            tagline = "Stacks Shield Domes and Repair Bays to outlast early volleys.",
            tier = 3,
            thinkIntervalSeconds = 1.20f,
            mortarWeight = 1.15f,
            cannonWeight = 1.05f,
            flakWeight = 1.05f,
            shieldWeight = 1.45f,
            repairWeight = 1.35f,
            dynamoWeight = 0.85f,
            counterReactivity = 0.65f,
            upgradeAffinity = 0.75f,
            salvoDiscipline = 0.60f,
            patchHpThreshold = 0.65f,
            targetCoreBias = 0.48f,
            targetEcoBias = 0.55f,
            maxDynamos = 1,
            minWeaponsDesired = 2,
        ),
        CommanderProfile(
            id = CommanderId.FLAK_ACE,
            displayName = "Flak Ace",
            title = "Sky-Ring Interceptor",
            tagline = "Shuts down mortar arcs with layered Flak and punishes with Cannons.",
            tier = 4,
            thinkIntervalSeconds = 1.08f,
            mortarWeight = 1.05f,
            cannonWeight = 1.35f,
            flakWeight = 1.35f,
            shieldWeight = 0.90f,
            repairWeight = 0.85f,
            dynamoWeight = 0.80f,
            counterReactivity = 0.80f,
            upgradeAffinity = 0.72f,
            salvoDiscipline = 0.75f,
            patchHpThreshold = 0.55f,
            targetCoreBias = 0.50f,
            targetEcoBias = 0.60f,
            maxDynamos = 1,
            minWeaponsDesired = 3,
        ),
        CommanderProfile(
            id = CommanderId.ECO_BARON,
            displayName = "Eco Baron",
            title = "Brass Foundry Magnate",
            tagline = "Upgrades Supply Dynamos early, then floods Tier-2 artillery salvos.",
            tier = 5,
            thinkIntervalSeconds = 1.00f,
            mortarWeight = 1.25f,
            cannonWeight = 1.30f,
            flakWeight = 1.15f,
            shieldWeight = 1.15f,
            repairWeight = 0.95f,
            dynamoWeight = 1.35f,
            counterReactivity = 0.85f,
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
            mortarWeight = 1.30f,
            cannonWeight = 1.40f,
            flakWeight = 1.25f,
            shieldWeight = 1.22f,
            repairWeight = 1.08f,
            dynamoWeight = 1.10f,
            counterReactivity = 1.00f,
            upgradeAffinity = 0.96f,
            salvoDiscipline = 0.98f,
            patchHpThreshold = 0.62f,
            targetCoreBias = 0.62f,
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
