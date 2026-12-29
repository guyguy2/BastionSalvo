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

    const val SLOTS_PER_FORT = 6
    const val SLOT_WIDTH = 68f
    const val SLOT_HEIGHT = 58f
    const val SLOT_GAP = 8f
    const val MIN_TOUCH_TARGET = 48f
    const val MIN_CONTROL_GAP = 8f

    // --- Match pacing & Overdrive escalation ---
    const val TARGET_MATCH_MIN_SECONDS = 150f // 2:30
    const val TARGET_MATCH_MAX_SECONDS = 270f // 4:30
    const val OVERDRIVE_START_SECONDS = 150f // 2:30 escalation trigger
    const val OVERDRIVE_INCOME_MULTIPLIER = 1.65f
    const val OVERDRIVE_RELOAD_MULTIPLIER = 1.35f

    // --- Economy & starting fort ---
    const val STARTING_MUNITIONS = 25f
    const val STARTING_POWER = 20f
    const val BASE_MUNITIONS_PER_SEC = 5.0f
    const val BASE_POWER_PER_SEC = 4.0f
    const val DYNAMO_INCOME_BONUS = 0.45f // +45% Munitions & Power generation per Dynamo
    const val UPGRADE_COST_MULTIPLIER = 1.25f
    const val UPGRADE_OUTPUT_MULTIPLIER = 1.40f // +40% output on Tier-2 upgrade
    const val SCRAP_REFUND_RATIO = 0.50f

    // --- Core Reactor (fixed HQ bay) ---
    const val CORE_REACTOR_HP = 500f

    // --- Module build costs (Munitions) ---
    const val MORTAR_COST = 40
    const val CANNON_COST = 45
    const val FLAK_COST = 35
    const val SHIELD_COST = 50
    const val REPAIR_COST = 40
    const val DYNAMO_COST = 35

    // --- Module Power draw / upkeep (starting balance targets) ---
    const val MORTAR_POWER_COST = 5
    const val CANNON_POWER_COST = 10
    const val FLAK_POWER_COST = 8
    const val SHIELD_POWER_COST = 15
    const val REPAIR_POWER_COST = 10
    const val DYNAMO_POWER_COST = 0

    // --- Module HP (Tier-1 baseline) ---
    const val MORTAR_HP = 120f
    const val CANNON_HP = 135f
    const val FLAK_HP = 110f
    const val SHIELD_HP = 150f
    const val SHIELD_BARRIER_HP = 180f
    const val REPAIR_HP = 115f
    const val DYNAMO_HP = 100f

    // --- Build times (seconds) ---
    const val BUILD_TIME_STANDARD = 4.0f
    const val BUILD_TIME_HEAVY = 5.0f

    // --- Combat & interception tuning ---
    const val MORTAR_DAMAGE = 38f
    const val MORTAR_RELOAD_SECONDS = 3.4f
    const val MORTAR_FLIGHT_SECONDS = 2.4f

    const val CANNON_DAMAGE = 28f
    const val CANNON_RELOAD_SECONDS = 2.3f
    const val CANNON_FLIGHT_SECONDS = 0.75f

    const val FLAK_INTERCEPT_COOLDOWN_SECONDS = 3.2f
    const val FLAK_INTERCEPT_RADIUS = 38f
    const val SHIELD_REGEN_PER_SEC = 7.5f
    const val REPAIR_HEAL_PER_SEC = 10.0f

    // --- Tactical cooldown abilities ---
    const val SALVO_SYNC_HOLD_SECONDS = 0.6f
    const val SALVO_SYNC_COOLDOWN_SECONDS = 22f
    const val EMERGENCY_PATCH_HEAL_HP = 110f
    const val EMERGENCY_PATCH_COOLDOWN_SECONDS = 18f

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
