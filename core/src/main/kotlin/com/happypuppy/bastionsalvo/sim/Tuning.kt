package com.happypuppy.bastionsalvo.sim

/**
 * Pure-Kotlin gameplay tuning constants for Bastion Salvo.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports so JVM tests and balance audits can read
 * these constants directly. Values pinned by `docs/GAME_BRIEF.md` `Keep` lines must not be
 * changed without owner approval.
 */
object Tuning {
    // --- Virtual world & touch geometry (landscape ExtendViewport) ---
    const val VIRTUAL_WIDTH = 960f
    const val VIRTUAL_HEIGHT = 540f
    const val FIXED_TIMESTEP = 1f / 60f
    const val MAX_DT = 0.05f
    const val MAX_SUBSTEPS = 4
    const val BALLISTIC_SUBSTEPS = 4 // 240 Hz sub-stepped flight at 60 Hz sim tick

    const val SLOTS_PER_FORT = 6
    const val SLOT_WIDTH = 68f
    const val SLOT_HEIGHT = 58f
    const val SLOT_GAP = 8f
    const val MIN_TOUCH_TARGET = 48f
    const val MIN_CONTROL_GAP = 8f

    // --- Fort & valley layout (Y-up 960x540 virtual coordinates) ---
    const val GROUND_Y = 128f
    const val FORT_BASE_Y = 134f
    const val CORE_WIDTH = 68f
    const val CORE_HEIGHT = 80f
    const val PLAYER_CORE_X = 36f
    const val PLAYER_SLOTS_ORIGIN_X = 112f
    const val RIVAL_CORE_X = VIRTUAL_WIDTH - PLAYER_CORE_X - CORE_WIDTH // 856f
    const val RIVAL_SLOTS_FRONT_X = VIRTUAL_WIDTH - PLAYER_SLOTS_ORIGIN_X - (SLOT_WIDTH * 3f + SLOT_GAP * 2f) // 628f
    const val PLAYER_SHIELD_X = 342f
    const val RIVAL_SHIELD_X = VIRTUAL_WIDTH - PLAYER_SHIELD_X // 618f
    const val SHIELD_MIN_Y = 124f
    const val SHIELD_MAX_Y = 340f
    const val PLAYER_FLAK_ZONE_MAX_X = 435f
    const val RIVAL_FLAK_ZONE_MIN_X = VIRTUAL_WIDTH - PLAYER_FLAK_ZONE_MAX_X // 525f

    // --- Match pacing & Overdrive escalation ---
    const val TARGET_MATCH_MIN_SECONDS = 150f // 2:30
    const val TARGET_MATCH_MAX_SECONDS = 270f // 4:30
    const val OVERDRIVE_START_SECONDS = 150f // 2:30 escalation trigger
    const val OVERDRIVE_INCOME_MULTIPLIER = 1.50f // +50% regen
    const val OVERDRIVE_RELOAD_MULTIPLIER = 1.50f // +50% reload speed
    const val OVERDRIVE_DEFENSE_ATTRITION = 0.50f // Shield regen & repair effectiveness in Overdrive
    const val OVERDRIVE_FLAK_COOLDOWN_MULTIPLIER = 1.40f // Flak barrel overheat in Overdrive breaks Flak turtles
    const val LATE_OVERDRIVE_START_SECONDS = 205f // 3:25 escalation ramp to prevent stalemates
    const val LATE_OVERDRIVE_DAMAGE_RATE_PER_SEC = 0.025f // +2.5% weapon dmg per sec past 3:25

    // --- Economy & starting fort ---
    const val STARTING_MUNITIONS = 25f
    const val STARTING_POWER = 20f
    const val MAX_MUNITIONS = 250f
    const val MAX_POWER = 150f
    const val BASE_MUNITIONS_PER_SEC = 3.0f
    const val BASE_POWER_PER_SEC = 2.6f
    const val DYNAMO_INCOME_BONUS = 0.45f // +45% Munitions & Power generation per Dynamo
    const val UPGRADE_COST_MULTIPLIER = 1.25f
    const val UPGRADE_OUTPUT_MULTIPLIER = 1.40f // +40% output on Tier-2 upgrade
    const val UPGRADE_HP_MULTIPLIER = 1.25f
    const val SCRAP_REFUND_RATIO = 0.50f

    // --- Starter fort slots ---
    const val STARTER_DYNAMO_SLOT = 0
    const val STARTER_MORTAR_SLOT = 2
    const val STARTER_MORTAR_INITIAL_RELOAD = 1.0f // First shell launches at t=1.0s, impacts < 4s

    // --- Core Reactor (fixed HQ bay) ---
    const val CORE_REACTOR_HP = 500f

    // --- Module build costs (Munitions) ---
    const val MORTAR_COST = 40
    const val CANNON_COST = 45
    const val FLAK_COST = 35
    const val SHIELD_COST = 50
    const val REPAIR_COST = 40
    const val DYNAMO_COST = 35

    // --- Module Power costs ---
    const val MORTAR_POWER_COST = 5
    const val CANNON_POWER_COST = 10
    const val FLAK_POWER_COST = 8
    const val SHIELD_POWER_COST = 15
    const val REPAIR_POWER_COST = 10
    const val DYNAMO_POWER_COST = 0

    // --- Module HP (Tier-1 baseline) ---
    const val MORTAR_HP = 95f
    const val CANNON_HP = 105f
    const val FLAK_HP = 90f
    const val SHIELD_HP = 115f
    const val SHIELD_BARRIER_HP = 125f
    const val REPAIR_HP = 90f
    const val DYNAMO_HP = 80f

    // --- Build & upgrade times (seconds) ---
    const val BUILD_TIME_STANDARD = 4.5f
    const val BUILD_TIME_HEAVY = 5.5f
    const val BUILD_TIME_UPGRADE = 3.0f

    // --- Ballistics, combat & interception tuning ---
    const val GRAVITY = 280f
    const val REFERENCE_VALLEY_SPAN = 520f
    const val SHELL_HIT_RADIUS = 18f

    const val MORTAR_DAMAGE = 15f
    const val MORTAR_SPLASH_DAMAGE = 4f
    const val MORTAR_SPLASH_RADIUS = 85f
    const val MORTAR_RELOAD_SECONDS = 3.9f
    const val MORTAR_FLIGHT_SECONDS = 2.4f
    const val MORTAR_MIN_FLIGHT_SECONDS = 1.95f
    const val MORTAR_MAX_FLIGHT_SECONDS = 2.75f

    const val CANNON_DAMAGE = 12f
    const val CANNON_RELOAD_SECONDS = 2.7f
    const val CANNON_FLIGHT_SECONDS = 0.75f
    const val CANNON_MIN_FLIGHT_SECONDS = 0.55f
    const val CANNON_MAX_FLIGHT_SECONDS = 0.95f

    const val FLAK_INTERCEPT_COOLDOWN_SECONDS = 3.6f
    const val FLAK_INTERCEPT_RADIUS = 38f
    const val FLAK_MAX_TRACKABLE_SPEED = 480f // Intercepts slow Mortars; misses fast flat Cannons
    const val SHIELD_REGEN_PER_SEC = 4.6f
    const val REPAIR_HEAL_PER_SEC = 6.0f

    // --- Tactical cooldown abilities ---
    const val SALVO_SYNC_HOLD_SECONDS = 0.6f
    const val SALVO_SYNC_COOLDOWN_SECONDS = 22f
    const val EMERGENCY_PATCH_HEAL_HP = 80f
    const val EMERGENCY_PATCH_COOLDOWN_SECONDS = 18f

    // --- Campaign progression, 3-star mastery & Chapter 2 wind ---
    const val CAMPAIGN_CHAPTER_COUNT = 3
    const val CAMPAIGN_LEVELS_PER_CHAPTER = 6
    const val CAMPAIGN_TOTAL_LEVELS = CAMPAIGN_CHAPTER_COUNT * CAMPAIGN_LEVELS_PER_CHAPTER // 18
    const val CAMPAIGN_MAX_STARS = CAMPAIGN_TOTAL_LEVELS * 3 // 54
    const val STAR_TWO_CORE_HP_RATIO = 0.60f
    const val STAR_THREE_CORE_HP_RATIO = 0.85f
    const val WIND_MORTAR_ACCEL_SCALE = 85f // Horizontal wind acceleration (u/s^2) on high-arc Mortars at |windForce|=1
    const val WIND_MORTAR_FLIGHT_TIME_SCALE = 0.14f // Headwind slows / tailwind hastens Mortar flight time
    const val MAX_WIND_FORCE = 1.0f
    const val STAGE_INTRO_DURATION_SECONDS = 2.2f
    const val STAGE_INTRO_FADE_IN_SECONDS = 0.22f
    const val STAGE_INTRO_FADE_OUT_SECONDS = 0.35f

    // --- Fair AI cadence (never cheats resources, power, build time, or reload) ---
    const val AI_THINK_INTERVAL_MIN_SECONDS = 0.9f
    const val AI_THINK_INTERVAL_MAX_SECONDS = 1.5f
    const val AI_CORE_REPAIR_HP_THRESHOLD = 0.50f

    // --- Feel, hitstop & palette anchors (Toy-Box Brass & Timber daytime exception) ---
    const val HITSTOP_SECONDS = 0.045f
    const val SCREEN_SHAKE_DECAY = 8.0f
    const val SKY_TOP_HEX = 0xDCEAF5
    const val SKY_BOTTOM_HEX = 0xB8D4E3
    const val PLAYER_FACTION_HEX = 0x2B6CB0
    const val RIVAL_FACTION_HEX = 0xD64545
    const val BRASS_ACCENT_HEX = 0xD99B26
    const val TIMBER_BEAM_HEX = 0x9C6B30
    const val INK_OUTLINE_HEX = 0x1B2436
    const val HUD_BG_HEX = 0x141D33
    const val HUD_TEXT_HEX = 0xF8FAFC
}
