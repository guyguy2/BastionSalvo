package com.happypuppy.bastionsalvo.sim

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Metadata for one of the 3 Campaign chapters (`Sunlit Meadow`, `Windy Ridge`, `Brass Foundry`).
 */
data class CampaignChapter(
    val number: Int,
    val theme: ChapterTheme,
    val title: String,
    val twistSummary: String,
    val bossLevelCode: String,
)

/**
 * Kind of celebratory unlock banner displayed on the Campaign Victory modal.
 */
enum class UnlockCalloutKind {
    NEW_MODULE,
    NEW_CHAPTER,
    CAMPAIGN_COMPLETE,
}

/**
 * Pure-Kotlin descriptor for the `"NEW UNLOCK!"` callout shown when clearing a Campaign stage
 * unlocks a new Ch 1 module/ability/upgrade, opens the next chapter, or finishes `3-6`.
 */
data class UnlockCallout(
    val kind: UnlockCalloutKind,
    val badge: String,
    val headline: String,
    val detail: String,
    val nextLevelCode: String?,
)

/**
 * Exact visual breakdown of the 3-star mastery criteria for a finished Campaign stage.
 */
data class StarBreakdown(
    val won: Boolean,
    val stars: Int,
    val coreHpPercent: Int,
    val metTwoStarHp: Boolean,
    val metThreeStarHp: Boolean,
    val elapsedSeconds: Int,
    val parTimeSeconds: Int,
    val metParTime: Boolean,
)

/**
 * Complete pure-Kotlin blueprint for one handcrafted Campaign level (`1-1` through `3-6`).
 *
 * All levels obey the fair economy and timing rules of `BastionEngine`; puzzle identity comes
 * from pre-built fort layouts, Chapter 1 progressive unlocks, Chapter 2 ridge wind (`windForce`),
 * and Chapter 3 early Overdrive escalation (`overdriveStartOverride`).
 */
data class CampaignLevel(
    val levelIndex: Int,
    val code: String,
    val chapter: ChapterTheme,
    val stageInChapter: Int,
    val name: String,
    val briefing: String,
    val rivalCommander: CommanderId,
    val parTimeSeconds: Int,
    val windForce: Float = 0f,
    val overdriveStartOverride: Float? = null,
    val isBoss: Boolean = false,
    val unlockedModules: Set<ModuleType> = BastionMatchState.ALL_MODULES,
    val rivalAllowedModules: Set<ModuleType> = unlockedModules,
    val salvoSyncUnlocked: Boolean = true,
    val emergencyPatchUnlocked: Boolean = true,
    val tier2UpgradesUnlocked: Boolean = true,
    val playerStartingSlots: List<PresetSlot> = defaultStarterSlots(),
    val rivalStartingSlots: List<PresetSlot>,
    val playerStartingMunitions: Float = Tuning.STARTING_MUNITIONS,
    val playerStartingPower: Float = Tuning.STARTING_POWER,
    val rivalStartingMunitions: Float = Tuning.STARTING_MUNITIONS,
    val rivalStartingPower: Float = Tuning.STARTING_POWER,
    val playerCoreHpOverride: Float? = null,
    val rivalCoreHpOverride: Float? = null,
) {
    val effectiveOverdriveStartSeconds: Float
        get() = overdriveStartOverride ?: Tuning.OVERDRIVE_START_SECONDS

    val effectivePlayerCoreHp: Float
        get() = playerCoreHpOverride ?: Tuning.CORE_REACTOR_HP

    val effectiveRivalCoreHp: Float
        get() = rivalCoreHpOverride ?: Tuning.CORE_REACTOR_HP

    init {
        require(levelIndex in 0 until Tuning.CAMPAIGN_TOTAL_LEVELS) {
            "levelIndex ($levelIndex) must be in 0..${Tuning.CAMPAIGN_TOTAL_LEVELS - 1}"
        }
        require(stageInChapter in 1..Tuning.CAMPAIGN_LEVELS_PER_CHAPTER) {
            "stageInChapter ($stageInChapter) must be in 1..${Tuning.CAMPAIGN_LEVELS_PER_CHAPTER}"
        }
        require(code == "${chapter.chapterNumber}-$stageInChapter") {
            "code ($code) must match ${chapter.chapterNumber}-$stageInChapter"
        }
        require(parTimeSeconds > 0) { "parTimeSeconds must be positive" }
        require(windForce in -Tuning.MAX_WIND_FORCE..Tuning.MAX_WIND_FORCE) {
            "windForce ($windForce) must stay in -1f..1f"
        }
        require(overdriveStartOverride == null || overdriveStartOverride > 0f) {
            "overdriveStartOverride must be positive when set"
        }
        require(unlockedModules.isNotEmpty()) { "unlockedModules must not be empty" }
        require(playerStartingSlots.map { it.slotIndex }.toSet().size == playerStartingSlots.size) {
            "Duplicate slot index in playerStartingSlots for $code"
        }
        require(rivalStartingSlots.map { it.slotIndex }.toSet().size == rivalStartingSlots.size) {
            "Duplicate slot index in rivalStartingSlots for $code"
        }
    }

    companion object {
        fun defaultStarterSlots(): List<PresetSlot> = listOf(
            PresetSlot(
                slotIndex = Tuning.STARTER_DYNAMO_SLOT,
                moduleType = ModuleType.SUPPLY_DYNAMO,
                tier = 1,
            ),
            PresetSlot(
                slotIndex = Tuning.STARTER_MORTAR_SLOT,
                moduleType = ModuleType.LIGHT_MORTAR,
                tier = 1,
                initialReloadSeconds = Tuning.STARTER_MORTAR_INITIAL_RELOAD,
                targetIndex = Tuning.STARTER_MORTAR_SLOT,
            ),
        )
    }
}

/**
 * Pure-Kotlin catalog of all 3 chapters and 18 handcrafted Campaign stages (`1-1`..`3-6`),
 * plus canonical 3-star mastery evaluation (max 54 stars).
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
object CampaignCatalog {

    private val CH1_STAGE_1_MODULES = setOf(ModuleType.LIGHT_MORTAR)
    private val CH1_STAGE_2_MODULES = setOf(ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON)
    private val CH1_STAGE_3_MODULES = setOf(ModuleType.LIGHT_MORTAR, ModuleType.DIRECT_CANNON, ModuleType.FLAK_TURRET)
    private val CH1_STAGE_4_MODULES = setOf(
        ModuleType.LIGHT_MORTAR,
        ModuleType.DIRECT_CANNON,
        ModuleType.FLAK_TURRET,
        ModuleType.SHIELD_DOME,
    )
    private val CH1_STAGE_5_MODULES = setOf(
        ModuleType.LIGHT_MORTAR,
        ModuleType.DIRECT_CANNON,
        ModuleType.FLAK_TURRET,
        ModuleType.SHIELD_DOME,
        ModuleType.REPAIR_BAY,
    )
    private val ALL_MODULES = BastionMatchState.ALL_MODULES

    val chapters: List<CampaignChapter> = listOf(
        CampaignChapter(
            number = 1,
            theme = ChapterTheme.SUNLIT_MEADOW,
            title = "Sunlit Meadow",
            twistSummary = "Progressive tool unlocks from Mortar drills to full Tier-2 Salvo Sync.",
            bossLevelCode = "1-6",
        ),
        CampaignChapter(
            number = 2,
            theme = ChapterTheme.WINDY_RIDGE,
            title = "Windy Ridge",
            twistSummary = "Crosswinds curve high-arc Mortar trajectories while Direct Cannons fly flat.",
            bossLevelCode = "2-6",
        ),
        CampaignChapter(
            number = 3,
            theme = ChapterTheme.BRASS_FOUNDRY,
            title = "Brass Foundry",
            twistSummary = "Earlier Overdrive escalation against fortified pre-upgraded rival bastions.",
            bossLevelCode = "3-6",
        ),
    )

    val levels: List<CampaignLevel> = listOf(
        // =====================================================================
        // CHAPTER 1 - SUNLIT MEADOW (1-1..1-6): Classic onboarding & progressive unlocks
        // =====================================================================
        CampaignLevel(
            levelIndex = 0,
            code = "1-1",
            chapter = ChapterTheme.SUNLIT_MEADOW,
            stageInChapter = 1,
            name = "First Volley",
            briefing = "Build Light Mortars and tap a gun then an enemy bay to focus fire.",
            rivalCommander = CommanderId.CADET,
            parTimeSeconds = 120,
            windForce = 0f,
            overdriveStartOverride = null,
            isBoss = false,
            unlockedModules = CH1_STAGE_1_MODULES,
            salvoSyncUnlocked = false,
            emergencyPatchUnlocked = false,
            tier2UpgradesUnlocked = false,
            playerStartingSlots = CampaignLevel.defaultStarterSlots(),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 2.9f, targetIndex = 2),
            ),
            playerStartingMunitions = 55f,
            rivalCoreHpOverride = 300f,
        ),
        CampaignLevel(
            levelIndex = 1,
            code = "1-2",
            chapter = ChapterTheme.SUNLIT_MEADOW,
            stageInChapter = 2,
            name = "Flat Trajectory",
            briefing = "Direct Cannons fly flat and fast, slipping past enemy Flak Turrets.",
            rivalCommander = CommanderId.CADET,
            parTimeSeconds = 120,
            windForce = 0f,
            overdriveStartOverride = null,
            isBoss = false,
            unlockedModules = CH1_STAGE_2_MODULES,
            salvoSyncUnlocked = false,
            emergencyPatchUnlocked = false,
            tier2UpgradesUnlocked = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 5),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 2.4f, targetIndex = 2),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 65f,
            playerStartingPower = 25f,
            rivalCoreHpOverride = 320f,
        ),
        CampaignLevel(
            levelIndex = 2,
            code = "1-3",
            chapter = ChapterTheme.SUNLIT_MEADOW,
            stageInChapter = 3,
            name = "Sky Screen",
            briefing = "Deploy Flak Turrets to swat slow high-arc enemy Mortar shells mid-air.",
            rivalCommander = CommanderId.CADET,
            parTimeSeconds = 125,
            windForce = 0f,
            overdriveStartOverride = null,
            isBoss = false,
            unlockedModules = CH1_STAGE_3_MODULES,
            salvoSyncUnlocked = false,
            emergencyPatchUnlocked = false,
            tier2UpgradesUnlocked = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 2),
                PresetSlot(4, ModuleType.FLAK_TURRET),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 2.1f, targetIndex = 2),
                PresetSlot(4, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 3.1f, targetIndex = TargetIndices.CORE_REACTOR),
            ),
            playerStartingMunitions = 55f,
            playerStartingPower = 25f,
            rivalCoreHpOverride = 340f,
        ),
        CampaignLevel(
            levelIndex = 3,
            code = "1-4",
            chapter = ChapterTheme.SUNLIT_MEADOW,
            stageInChapter = 4,
            name = "Iron Curtain",
            briefing = "Shield Domes block flat Direct Cannon fire while Mortars arc overhead.",
            rivalCommander = CommanderId.SHELL_RUSHER,
            parTimeSeconds = 145,
            windForce = 0f,
            overdriveStartOverride = null,
            isBoss = false,
            unlockedModules = CH1_STAGE_4_MODULES,
            salvoSyncUnlocked = false,
            emergencyPatchUnlocked = false,
            tier2UpgradesUnlocked = false,
            playerStartingSlots = CampaignLevel.defaultStarterSlots(),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.2f, targetIndex = 2),
                PresetSlot(2, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.9f, targetIndex = TargetIndices.CORE_REACTOR),
            ),
            playerStartingMunitions = 50f,
            playerStartingPower = 25f,
            rivalCoreHpOverride = 460f,
        ),
        CampaignLevel(
            levelIndex = 4,
            code = "1-5",
            chapter = ChapterTheme.SUNLIT_MEADOW,
            stageInChapter = 5,
            name = "Field Triage",
            briefing = "Pair Repair Bays with Emergency Patch to sustain wounded bays and your Core.",
            rivalCommander = CommanderId.SHELL_RUSHER,
            parTimeSeconds = 245,
            windForce = 0f,
            overdriveStartOverride = null,
            isBoss = false,
            unlockedModules = CH1_STAGE_5_MODULES,
            salvoSyncUnlocked = false,
            emergencyPatchUnlocked = true,
            tier2UpgradesUnlocked = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.REPAIR_BAY),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 4),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.4f, targetIndex = 2),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.6f, targetIndex = 2),
                PresetSlot(3, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 2.1f, targetIndex = 0),
                PresetSlot(4, ModuleType.SHIELD_DOME),
            ),
            playerStartingMunitions = 55f,
            playerStartingPower = 25f,
            rivalCoreHpOverride = 300f,
        ),
        CampaignLevel(
            levelIndex = 5,
            code = "1-6",
            chapter = ChapterTheme.SUNLIT_MEADOW,
            stageInChapter = 6,
            name = "Meadow Bastion",
            briefing = "Chapter Boss: scale Supply Dynamos, upgrade to Tier 2, and breach with Salvo Sync.",
            rivalCommander = CommanderId.SHELL_RUSHER,
            parTimeSeconds = 240,
            windForce = 0f,
            overdriveStartOverride = null,
            isBoss = true,
            unlockedModules = ALL_MODULES,
            salvoSyncUnlocked = true,
            emergencyPatchUnlocked = true,
            tier2UpgradesUnlocked = true,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 2),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.3f, targetIndex = 5),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.SHIELD_DOME),
                PresetSlot(3, ModuleType.REPAIR_BAY),
                PresetSlot(4, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.5f, targetIndex = 2),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 65f,
            playerStartingPower = 30f,
            rivalCoreHpOverride = 460f,
        ),

        // =====================================================================
        // CHAPTER 2 - WINDY RIDGE (2-1..2-6): All tools unlocked + ridge wind
        // =====================================================================
        CampaignLevel(
            levelIndex = 6,
            code = "2-1",
            chapter = ChapterTheme.WINDY_RIDGE,
            stageInChapter = 1,
            name = "Tailwind Volley",
            briefing = "A brisk tailwind whips your Mortars faster over the enemy Shield Dome.",
            rivalCommander = CommanderId.SHELL_RUSHER,
            parTimeSeconds = 160,
            windForce = 0.45f,
            overdriveStartOverride = null,
            isBoss = false,
            playerStartingSlots = CampaignLevel.defaultStarterSlots(),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.SHIELD_DOME),
                PresetSlot(2, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.4f, targetIndex = 2),
                PresetSlot(3, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.8f, targetIndex = 0),
            ),
        ),
        CampaignLevel(
            levelIndex = 7,
            code = "2-2",
            chapter = ChapterTheme.WINDY_RIDGE,
            stageInChapter = 2,
            name = "Headwind Crossing",
            briefing = "Headwind slows Mortar lobs toward rival Flak; cut flat with Direct Cannons.",
            rivalCommander = CommanderId.FLAK_ACE,
            parTimeSeconds = 180,
            windForce = -0.55f,
            overdriveStartOverride = null,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.2f, targetIndex = 5),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 2),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.5f, targetIndex = 2),
                PresetSlot(3, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 2.4f, targetIndex = 0),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 45f,
            playerStartingPower = 25f,
        ),
        CampaignLevel(
            levelIndex = 8,
            code = "2-3",
            chapter = ChapterTheme.WINDY_RIDGE,
            stageInChapter = 3,
            name = "Ridge Crossfire",
            briefing = "Ride the ridge tailwind to lob Mortars over the shield onto twin Dynamos.",
            rivalCommander = CommanderId.ECO_BARON,
            parTimeSeconds = 195,
            windForce = 0.65f,
            overdriveStartOverride = null,
            isBoss = false,
            playerStartingSlots = CampaignLevel.defaultStarterSlots(),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.SHIELD_DOME),
                PresetSlot(3, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.6f, targetIndex = 2),
            ),
            playerStartingMunitions = 40f,
            playerStartingPower = 25f,
        ),
        CampaignLevel(
            levelIndex = 9,
            code = "2-4",
            chapter = ChapterTheme.WINDY_RIDGE,
            stageInChapter = 4,
            name = "Gale Bastion",
            briefing = "Against heavy headwinds, pair Direct Cannons and Salvo Sync to crack the line.",
            rivalCommander = CommanderId.IRON_TURTLE,
            parTimeSeconds = 270,
            windForce = -0.70f,
            overdriveStartOverride = null,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.2f, targetIndex = 5),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 4),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.REPAIR_BAY),
                PresetSlot(2, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.5f, targetIndex = 2),
                PresetSlot(4, ModuleType.SHIELD_DOME),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 70f,
            playerStartingPower = 35f,
            rivalCoreHpOverride = 250f,
        ),
        CampaignLevel(
            levelIndex = 10,
            code = "2-5",
            chapter = ChapterTheme.WINDY_RIDGE,
            stageInChapter = 5,
            name = "Cyclone Battery",
            briefing = "Twin rival Flak towers guard the ridge; mix Direct Cannons with Salvo Sync.",
            rivalCommander = CommanderId.FLAK_ACE,
            parTimeSeconds = 240,
            windForce = 0.80f,
            overdriveStartOverride = null,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 2),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.2f, targetIndex = 3),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.4f, targetIndex = 4),
                PresetSlot(3, ModuleType.FLAK_TURRET),
                PresetSlot(4, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.7f, targetIndex = 2),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 65f,
            playerStartingPower = 35f,
            rivalCoreHpOverride = 220f,
        ),
        CampaignLevel(
            levelIndex = 11,
            code = "2-6",
            chapter = ChapterTheme.WINDY_RIDGE,
            stageInChapter = 6,
            name = "Tempest Spire",
            briefing = "Ridge Boss: fierce headwinds slow Mortars into Tier-2 Flak; crack the Shield with Cannons.",
            rivalCommander = CommanderId.FLAK_ACE,
            parTimeSeconds = 245,
            windForce = -0.80f,
            overdriveStartOverride = null,
            isBoss = true,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO, tier = 2),
                PresetSlot(1, ModuleType.DIRECT_CANNON, tier = 2, initialReloadSeconds = 1.2f, targetIndex = 2),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 3),
                PresetSlot(3, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.8f, targetIndex = 2),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO, tier = 2),
                PresetSlot(2, ModuleType.SHIELD_DOME),
                PresetSlot(3, ModuleType.REPAIR_BAY),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.4f, targetIndex = 1),
                PresetSlot(5, ModuleType.FLAK_TURRET, tier = 2),
            ),
            playerStartingMunitions = 65f,
            playerStartingPower = 35f,
            rivalCoreHpOverride = 280f,
        ),

        // =====================================================================
        // CHAPTER 3 - BRASS FOUNDRY (3-1..3-6): Early Overdrive & fortified forts
        // =====================================================================
        CampaignLevel(
            levelIndex = 12,
            code = "3-1",
            chapter = ChapterTheme.BRASS_FOUNDRY,
            stageInChapter = 1,
            name = "Furnace Gate",
            briefing = "Foundry heat triggers Overdrive at 2:00. Silence the Tier-2 Cannon early.",
            rivalCommander = CommanderId.ECO_BARON,
            parTimeSeconds = 260,
            windForce = 0f,
            overdriveStartOverride = 120f,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 2),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.3f, targetIndex = 5),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.DIRECT_CANNON, tier = 2, initialReloadSeconds = 1.5f, targetIndex = 2),
                PresetSlot(2, ModuleType.SHIELD_DOME),
                PresetSlot(4, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.8f, targetIndex = 0),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 55f,
            playerStartingPower = 30f,
        ),
        CampaignLevel(
            levelIndex = 13,
            code = "3-2",
            chapter = ChapterTheme.BRASS_FOUNDRY,
            stageInChapter = 2,
            name = "Smelter Line",
            briefing = "Twin Tier-2 Dynamos fuel a Foundry juggernaut; snipe their rear economy.",
            rivalCommander = CommanderId.ECO_BARON,
            parTimeSeconds = 265,
            windForce = 0f,
            overdriveStartOverride = 115f,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO, tier = 2),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 3),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.4f, targetIndex = 5),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO, tier = 2),
                PresetSlot(2, ModuleType.SHIELD_DOME),
                PresetSlot(3, ModuleType.SUPPLY_DYNAMO, tier = 2),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.5f, targetIndex = 2),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 55f,
            playerStartingPower = 30f,
            rivalCoreHpOverride = 460f,
        ),
        CampaignLevel(
            levelIndex = 14,
            code = "3-3",
            chapter = ChapterTheme.BRASS_FOUNDRY,
            stageInChapter = 3,
            name = "Anvil Keep",
            briefing = "A Tier-2 Shield and Repair Bay fortify Anvil Keep. Knock out support bays first.",
            rivalCommander = CommanderId.IRON_TURTLE,
            parTimeSeconds = 265,
            windForce = 0f,
            overdriveStartOverride = 110f,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.3f, targetIndex = 2),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 1),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.REPAIR_BAY, tier = 2),
                PresetSlot(2, ModuleType.SHIELD_DOME, tier = 2),
                PresetSlot(3, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.6f, targetIndex = 2),
                PresetSlot(4, ModuleType.LIGHT_MORTAR, tier = 2, initialReloadSeconds = 1.5f, targetIndex = 1),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 40f,
            playerStartingPower = 25f,
        ),
        CampaignLevel(
            levelIndex = 15,
            code = "3-4",
            chapter = ChapterTheme.BRASS_FOUNDRY,
            stageInChapter = 4,
            name = "Slag Barrage",
            briefing = "Heavy Tier-2 frontline firepower with 1:35 Overdrive. Shield up and counter-battery.",
            rivalCommander = CommanderId.FLAK_ACE,
            parTimeSeconds = 265,
            windForce = 0f,
            overdriveStartOverride = 95f,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 1),
                PresetSlot(3, ModuleType.REPAIR_BAY),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(1, ModuleType.LIGHT_MORTAR, tier = 2, initialReloadSeconds = 1.3f, targetIndex = 3),
                PresetSlot(2, ModuleType.DIRECT_CANNON, tier = 2, initialReloadSeconds = 1.2f, targetIndex = 2),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.9f, targetIndex = 0),
                PresetSlot(5, ModuleType.FLAK_TURRET),
            ),
            playerStartingMunitions = 25f,
            playerStartingPower = 20f,
            rivalCoreHpOverride = 550f,
        ),
        CampaignLevel(
            levelIndex = 16,
            code = "3-5",
            chapter = ChapterTheme.BRASS_FOUNDRY,
            stageInChapter = 5,
            name = "Crucible Watch",
            briefing = "All 6 rival bays launch fortified. Out-sync the Grand Marshal before Overdrive peaks.",
            rivalCommander = CommanderId.GRAND_MARSHAL,
            parTimeSeconds = 255,
            windForce = 0f,
            overdriveStartOverride = 100f,
            isBoss = false,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 1),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.3f, targetIndex = 5),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO, tier = 2),
                PresetSlot(1, ModuleType.REPAIR_BAY),
                PresetSlot(2, ModuleType.SHIELD_DOME, tier = 2),
                PresetSlot(3, ModuleType.LIGHT_MORTAR, tier = 2, initialReloadSeconds = 1.4f, targetIndex = 4),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.8f, targetIndex = 2),
                PresetSlot(5, ModuleType.FLAK_TURRET, tier = 2),
            ),
            playerStartingMunitions = 25f,
            playerStartingPower = 20f,
            rivalCoreHpOverride = 600f,
        ),
        CampaignLevel(
            levelIndex = 17,
            code = "3-6",
            chapter = ChapterTheme.BRASS_FOUNDRY,
            stageInChapter = 6,
            name = "The Brass Citadel",
            briefing = "Grand Boss: every rival bay starts at Tier 2 and Overdrive hits at 1:30.",
            rivalCommander = CommanderId.GRAND_MARSHAL,
            parTimeSeconds = 245,
            windForce = 0f,
            overdriveStartOverride = 90f,
            isBoss = true,
            playerStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO),
                PresetSlot(2, ModuleType.LIGHT_MORTAR, initialReloadSeconds = 1.0f, targetIndex = 1),
                PresetSlot(4, ModuleType.DIRECT_CANNON, initialReloadSeconds = 1.3f, targetIndex = 5),
            ),
            rivalStartingSlots = listOf(
                PresetSlot(0, ModuleType.SUPPLY_DYNAMO, tier = 2),
                PresetSlot(1, ModuleType.REPAIR_BAY, tier = 2),
                PresetSlot(2, ModuleType.SHIELD_DOME, tier = 2),
                PresetSlot(3, ModuleType.LIGHT_MORTAR, tier = 2, initialReloadSeconds = 1.3f, targetIndex = 4),
                PresetSlot(4, ModuleType.DIRECT_CANNON, tier = 2, initialReloadSeconds = 1.5f, targetIndex = 2),
                PresetSlot(5, ModuleType.FLAK_TURRET, tier = 2),
            ),
            playerStartingMunitions = 25f,
            playerStartingPower = 20f,
            rivalCoreHpOverride = 650f,
        ),
    )

    private val byCode: Map<String, CampaignLevel> = levels.associateBy { it.code }
    private val byChapter: Map<ChapterTheme, List<CampaignLevel>> = levels.groupBy { it.chapter }

    fun findByCode(code: String): CampaignLevel? = byCode[code]

    fun levelByCode(code: String): CampaignLevel =
        byCode[code] ?: error("Unknown CampaignLevel code: $code")

    fun levelByIndex(index: Int): CampaignLevel =
        levels[index.coerceIn(0, levels.lastIndex)]

    fun levelsInChapter(chapter: ChapterTheme): List<CampaignLevel> =
        byChapter[chapter] ?: emptyList()

    fun chapterByNumber(number: Int): CampaignChapter =
        chapters.firstOrNull { it.number == number } ?: chapters.first()

    fun nextLevelAfter(code: String): CampaignLevel? {
        val current = byCode[code] ?: return null
        val nextIdx = current.levelIndex + 1
        return if (nextIdx in levels.indices) levels[nextIdx] else null
    }

    /**
     * Evaluates Campaign 1-3 star mastery for a completed stage:
     * - 0 stars: defeat
     * - 1 star: win
     * - 2 stars: win with `>= 60%` Core HP OR clear time `<= parTimeSeconds`
     * - 3 stars: win with `>= 85%` Core HP AND clear time `<= parTimeSeconds`
     */
    fun evaluateStars(
        won: Boolean,
        coreHpRatio: Float,
        elapsedSeconds: Float,
        parTimeSeconds: Int,
    ): Int = evaluateStarBreakdown(won, coreHpRatio, elapsedSeconds, parTimeSeconds).stars

    /**
     * Evaluates full visual star breakdown so the Victory/Defeat modal displays exact Core HP %
     * against `60%` / `85%` thresholds and Clear Time against `parTimeSeconds`.
     */
    fun evaluateStarBreakdown(
        won: Boolean,
        coreHpRatio: Float,
        elapsedSeconds: Float,
        parTimeSeconds: Int,
    ): StarBreakdown {
        val safeRatio = if (coreHpRatio.isFinite()) coreHpRatio.coerceIn(0f, 1f) else 0f
        val safeTime = if (elapsedSeconds.isFinite()) elapsedSeconds.coerceAtLeast(0f) else Float.POSITIVE_INFINITY
        val par = parTimeSeconds.coerceAtLeast(1)
        val metTwoStarHp = safeRatio >= Tuning.STAR_TWO_CORE_HP_RATIO
        val metThreeStarHp = safeRatio >= Tuning.STAR_THREE_CORE_HP_RATIO
        val metParTime = safeTime <= par.toFloat()
        val stars = if (!won) {
            0
        } else {
            when {
                metThreeStarHp && metParTime -> 3
                metTwoStarHp || metParTime -> 2
                else -> 1
            }
        }
        val hpPercent = (safeRatio * 100f).toInt().coerceIn(0, 100)
        val elapsedSecInt = if (safeTime.isFinite()) safeTime.toInt().coerceAtLeast(0) else 0
        return StarBreakdown(
            won = won,
            stars = stars,
            coreHpPercent = hpPercent,
            metTwoStarHp = metTwoStarHp,
            metThreeStarHp = metThreeStarHp,
            elapsedSeconds = elapsedSecInt,
            parTimeSeconds = par,
            metParTime = metParTime,
        )
    }

    /**
     * Returns a celebratory unlock callout banner when winning [levelCode] unlocks a new
     * Chapter 1 module/ability/upgrade for the next level, unlocks a new chapter after a boss
     * (`1-6`, `2-6`), or finishes `3-6` for the first time. Returns `null` on replays or Ch 2/3
     * non-boss clears where no new mechanic unlocks.
     */
    fun unlockCalloutForWin(
        levelCode: String,
        previousUnlockedIndex: Int,
        previouslyCleared: Boolean = false,
    ): UnlockCallout? {
        val current = byCode[levelCode] ?: return null
        val next = nextLevelAfter(levelCode)

        if (next == null) {
            if (previouslyCleared) return null
            return UnlockCallout(
                kind = UnlockCalloutKind.CAMPAIGN_COMPLETE,
                badge = "CAMPAIGN COMPLETE!",
                headline = "ALL 18 STAGES CLEARED",
                detail = "Replay any stage to chase 54/54 stars.",
                nextLevelCode = null,
            )
        }

        // Only celebrate first-time unlocks.
        if (previousUnlockedIndex >= next.levelIndex) return null

        // Chapter boss unlocks the next chapter!
        if (next.chapter != current.chapter) {
            val detail = when (next.chapter) {
                ChapterTheme.WINDY_RIDGE -> "Wind bends high-arc Mortars. Cannons fly flat."
                ChapterTheme.BRASS_FOUNDRY -> "Early Overdrive vs fortified Tier-2 forts."
                ChapterTheme.SUNLIT_MEADOW -> next.chapter.subtitle
            }
            return UnlockCallout(
                kind = UnlockCalloutKind.NEW_CHAPTER,
                badge = "NEW UNLOCK!",
                headline = "CH ${next.chapter.chapterNumber}: ${next.chapter.displayName.uppercase()}",
                detail = detail,
                nextLevelCode = next.code,
            )
        }

        // Progressive Chapter 1 unlocks derived directly from the diff between current & next level.
        val newModules = next.unlockedModules - current.unlockedModules
        val newPatch = next.emergencyPatchUnlocked && !current.emergencyPatchUnlocked
        val newSalvo = next.salvoSyncUnlocked && !current.salvoSyncUnlocked
        val newTier2 = next.tier2UpgradesUnlocked && !current.tier2UpgradesUnlocked
        if (newModules.isEmpty() && !newPatch && !newSalvo && !newTier2) {
            return null
        }

        val parts = ArrayList<String>(4)
        for (mod in newModules) {
            parts.add(mod.shortLabel)
        }
        if (newPatch) parts.add("PATCH")
        if (newSalvo) parts.add("SALVO")
        if (newTier2) parts.add("T2")

        val detail = when {
            newSalvo && newTier2 -> "Boost income, fire Salvo Sync & upgrade to T2."
            newPatch -> "Heal damaged bays & trigger Emergency Patch."
            ModuleType.DIRECT_CANNON in newModules -> "Flat fast shots slip past enemy Flak."
            ModuleType.FLAK_TURRET in newModules -> "Swats slow enemy Mortar shells mid-air."
            ModuleType.SHIELD_DOME in newModules -> "Blocks flat Direct Cannon fire."
            else -> "Ready in your bottom tray for Stage ${next.code}."
        }

        return UnlockCallout(
            kind = UnlockCalloutKind.NEW_MODULE,
            badge = "NEW UNLOCK!",
            headline = parts.joinToString(" + "),
            detail = detail,
            nextLevelCode = next.code,
        )
    }

    /**
     * Concise twist/new-toy callout shown on the non-blocking Stage Intro banner.
     */
    fun stageIntroCallout(level: CampaignLevel): String = when {
        level.code == "1-1" -> "MORTAR + TARGET LOCK"
        level.code == "1-2" -> "NEW: DIRECT CANNON"
        level.code == "1-3" -> "NEW: FLAK TURRET"
        level.code == "1-4" -> "NEW: SHIELD DOME"
        level.code == "1-5" -> "NEW: REPAIR + PATCH"
        level.code == "1-6" -> "BOSS: SALVO + TIER 2"
        abs(level.windForce) >= 0.05f -> {
            val dir = if (level.windForce > 0f) "TAILWIND" else "HEADWIND"
            val pct = (abs(level.windForce) * 100f).roundToInt()
            if (level.isBoss) "BOSS  |  $dir $pct%" else "$dir $pct%"
        }
        level.overdriveStartOverride != null -> {
            val od = formatMmSs(level.overdriveStartOverride.toInt())
            if (level.isBoss) "GRAND BOSS  |  OD $od" else "OVERDRIVE $od"
        }
        level.isBoss -> "CHAPTER BOSS"
        else -> level.chapter.displayName.uppercase()
    }

    private fun formatMmSs(totalSeconds: Int): String {
        val s = totalSeconds.coerceAtLeast(0)
        val m = s / 60
        val rem = s % 60
        val mStr = if (m < 10) "0$m" else "$m"
        val sStr = if (rem < 10) "0$rem" else "$rem"
        return "$mStr:$sStr"
    }
}
