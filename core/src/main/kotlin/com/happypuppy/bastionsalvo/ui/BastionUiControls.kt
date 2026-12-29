package com.happypuppy.bastionsalvo.ui

import com.happypuppy.bastionsalvo.sim.BastionMatchState
import com.happypuppy.bastionsalvo.sim.ChapterTheme
import com.happypuppy.bastionsalvo.sim.CommanderId
import com.happypuppy.bastionsalvo.sim.ModuleType
import com.happypuppy.bastionsalvo.sim.Tuning
import kotlin.math.pow

/**
 * Pure-Kotlin 3-tier UI control registry, WCAG 2.1 contrast helper, typography tokens, and layout
 * calculators for Bastion Salvo (`common_ui/STANDARDS.md` Section 2.4).
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports so JVM unit tests verify unique IDs, accessible
 * descriptions, 3-tier classification, touch targets (>= 48u), gaps (>= 8u), non-overlap, and
 * WCAG contrast directly on `:core:test`.
 */
enum class ControlPresentationTier {
    /** Tier 1: universal icon-only utility, navigation, or modal-close buttons. */
    ICON_ONLY,

    /** Tier 2: domain-specific icon + short label/cost/cooldown buttons or crest tabs. */
    ICON_AND_LABEL,

    /** Tier 3: primary flow CTAs, confirm/cancel pairs, settings toggles, and legal/store links. */
    TEXT_CTA,
}

data class IconControlSpec(
    val id: String,
    val contentDescription: String,
    val tier: ControlPresentationTier,
    val minSize: Float = Tuning.MIN_TOUCH_TARGET,
)

data class HitRect(
    var x: Float = 0f,
    var y: Float = 0f,
    var w: Float = 0f,
    var h: Float = 0f,
) {
    val centerX: Float get() = x + w * 0.5f
    val centerY: Float get() = y + h * 0.5f

    fun contains(px: Float, py: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h

    fun overlaps(other: HitRect, epsilon: Float = 0.01f): Boolean =
        x < other.x + other.w - epsilon && x + w > other.x + epsilon &&
            y < other.y + other.h - epsilon && y + h > other.y + epsilon

    fun set(nx: Float, ny: Float, nw: Float, nh: Float): HitRect {
        x = nx
        y = ny
        w = nw
        h = nh
        return this
    }
}

/**
 * Shared Toy-Box Brass & Timber high-contrast slate-navy UI palette hex values.
 * Both libGDX `Color` instances and JVM WCAG tests derive from this single source of truth.
 */
object BastionPaletteHex {
    const val SKY_TOP = Tuning.SKY_TOP_HEX // 0xDCEAF5
    const val HUD_BG = Tuning.HUD_BG_HEX // 0x141D33
    const val HUD_ELEVATED = 0x1F2C4C
    const val HUD_PRESSED = 0x2A3B63
    const val CARD_BG = 0x141D33
    const val CARD_ROW = 0x1C2845
    const val BORDER_BRASS = 0xD99B26
    const val BORDER_SUBTLE = 0x33456E
    const val TEXT_PRIMARY = Tuning.HUD_TEXT_HEX // 0xF8FAFC
    const val TEXT_SECONDARY = 0xCBD5E1
    const val TEXT_MUTED = 0x94A3B8
    const val TEXT_ON_BRASS = 0x141D33
    const val TEXT_ON_LIGHT = 0x141D33
    const val PILL_CREAM = 0xF6F1E5
    const val PILL_CREAM_BORDER = 0x9C6B30
    const val ACCENT_PRIMARY = 0x38BDF8
    const val ACCENT_AMBER = 0xF59E0B
    const val ACCENT_SUCCESS = 0x34D399
    const val ACCENT_DANGER = 0xFB7185
    const val ACTION_PRIMARY_BG = 0xD99B26
    const val ACTION_SECONDARY_BG = 0x254E85
    const val ACTION_DANGER_BG = 0x9F2A38
    const val ACTION_SUCCESS_BG = 0x1D6F52
}

object WcagContrast {
    fun relativeLuminance(rgbHex: Int): Double {
        val r = srgbChannelToLinear(((rgbHex shr 16) and 0xFF) / 255.0)
        val g = srgbChannelToLinear(((rgbHex shr 8) and 0xFF) / 255.0)
        val b = srgbChannelToLinear((rgbHex and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(hexA: Int, hexB: Int): Double {
        val lumA = relativeLuminance(hexA)
        val lumB = relativeLuminance(hexB)
        val lighter = maxOf(lumA, lumB)
        val darker = minOf(lumA, lumB)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun srgbChannelToLinear(c: Double): Double =
        if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

object BastionUiControls {
    const val MIN_TOUCH_TARGET: Float = Tuning.MIN_TOUCH_TARGET
    const val MIN_CONTROL_GAP: Float = Tuning.MIN_CONTROL_GAP

    // --- Tier 1: Icon-only universal utility, navigation & modal close controls ---
    val HUD_PAUSE = IconControlSpec("hud_pause", "Pause match and open menu", ControlPresentationTier.ICON_ONLY)
    val HUD_SPEED = IconControlSpec("hud_speed", "Cycle tactical pause, 1x, and 2x simulation speed", ControlPresentationTier.ICON_ONLY)
    val HUD_MUTE = IconControlSpec("hud_mute", "Toggle sound mute", ControlPresentationTier.ICON_ONLY)
    val HUD_HELP = IconControlSpec("hud_help", "Open tactical guide", ControlPresentationTier.ICON_ONLY)
    val HUD_SETTINGS = IconControlSpec("hud_settings", "Open settings", ControlPresentationTier.ICON_ONLY)

    val TITLE_MUTE = IconControlSpec("title_mute", "Toggle sound mute", ControlPresentationTier.ICON_ONLY)
    val TITLE_HELP = IconControlSpec("title_help", "Open tactical guide", ControlPresentationTier.ICON_ONLY)
    val TITLE_SETTINGS = IconControlSpec("title_settings", "Open settings", ControlPresentationTier.ICON_ONLY)
    val TITLE_ABOUT = IconControlSpec("title_about", "About Bastion Salvo", ControlPresentationTier.ICON_ONLY)

    val RIVAL_SELECT_BACK = IconControlSpec("rival_select_back", "Back to title screen", ControlPresentationTier.ICON_ONLY)
    val RIVAL_SELECT_CLOSE = IconControlSpec("rival_select_close", "Close rival select", ControlPresentationTier.ICON_ONLY)
    val STAGE_MAP_BACK = IconControlSpec("stage_map_back", "Back to title screen", ControlPresentationTier.ICON_ONLY)
    val STAGE_MAP_CLOSE = IconControlSpec("stage_map_close", "Close campaign stage map", ControlPresentationTier.ICON_ONLY)
    val SETTINGS_CLOSE = IconControlSpec("settings_close", "Close settings", ControlPresentationTier.ICON_ONLY)
    val ABOUT_CLOSE = IconControlSpec("about_close", "Close about", ControlPresentationTier.ICON_ONLY)
    val HELP_CLOSE = IconControlSpec("help_close", "Close tactical guide", ControlPresentationTier.ICON_ONLY)
    val POPOVER_CLOSE = IconControlSpec("popover_close", "Close bay inspector", ControlPresentationTier.ICON_ONLY)

    // --- Tier 2: Icon + short label/cost/cooldown domain commands & rival crests ---
    val MOD_MORTAR = IconControlSpec("mod_mortar", "Build Light Mortar for 40 munitions", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)
    val MOD_CANNON = IconControlSpec("mod_cannon", "Build Direct Cannon for 45 munitions", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)
    val MOD_FLAK = IconControlSpec("mod_flak", "Build Flak Turret for 35 munitions", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)
    val MOD_SHIELD = IconControlSpec("mod_shield", "Build Shield Dome for 50 munitions", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)
    val MOD_REPAIR = IconControlSpec("mod_repair", "Build Repair Bay for 40 munitions", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)
    val MOD_DYNAMO = IconControlSpec("mod_dynamo", "Build Supply Dynamo for 35 munitions", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)

    val ABILITY_SALVO_SYNC = IconControlSpec("ability_salvo_sync", "Trigger Salvo Sync synchronized volley", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)
    val ABILITY_PATCH = IconControlSpec("ability_patch", "Trigger Emergency Patch instant repair", ControlPresentationTier.ICON_AND_LABEL, minSize = 68f)

    val SLOT_UPGRADE = IconControlSpec("slot_upgrade", "Upgrade selected bay to Tier 2", ControlPresentationTier.ICON_AND_LABEL)
    val SLOT_REPAIR_PRIORITY = IconControlSpec("slot_repair_priority", "Prioritize Repair Bay on selected bay", ControlPresentationTier.ICON_AND_LABEL)
    val SLOT_TARGET = IconControlSpec("slot_target", "Redirect selected weapon target", ControlPresentationTier.ICON_AND_LABEL)
    val SLOT_SCRAP = IconControlSpec("slot_scrap", "Scrap selected bay for 50 percent refund", ControlPresentationTier.ICON_AND_LABEL)

    val RIVAL_CADET = IconControlSpec("rival_cadet", "Select rival commander Cadet", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val RIVAL_SHELL_RUSHER = IconControlSpec("rival_shell_rusher", "Select rival commander Shell Rusher", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val RIVAL_IRON_TURTLE = IconControlSpec("rival_iron_turtle", "Select rival commander Iron Turtle", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val RIVAL_FLAK_ACE = IconControlSpec("rival_flak_ace", "Select rival commander Flak Ace", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val RIVAL_ECO_BARON = IconControlSpec("rival_eco_baron", "Select rival commander Eco Baron", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val RIVAL_GRAND_MARSHAL = IconControlSpec("rival_grand_marshal", "Select rival commander Grand Marshal", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)

    val CHAPTER_TAB_1 = IconControlSpec("chapter_tab_1", "Select Chapter 1 Sunlit Meadow", ControlPresentationTier.ICON_AND_LABEL, minSize = 48f)
    val CHAPTER_TAB_2 = IconControlSpec("chapter_tab_2", "Select Chapter 2 Windy Ridge", ControlPresentationTier.ICON_AND_LABEL, minSize = 48f)
    val CHAPTER_TAB_3 = IconControlSpec("chapter_tab_3", "Select Chapter 3 Brass Foundry", ControlPresentationTier.ICON_AND_LABEL, minSize = 48f)

    val STAGE_TILE_1 = IconControlSpec("stage_tile_1", "Select campaign stage 1 of chapter", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val STAGE_TILE_2 = IconControlSpec("stage_tile_2", "Select campaign stage 2 of chapter", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val STAGE_TILE_3 = IconControlSpec("stage_tile_3", "Select campaign stage 3 of chapter", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val STAGE_TILE_4 = IconControlSpec("stage_tile_4", "Select campaign stage 4 of chapter", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val STAGE_TILE_5 = IconControlSpec("stage_tile_5", "Select campaign stage 5 of chapter", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)
    val STAGE_TILE_6 = IconControlSpec("stage_tile_6", "Select campaign boss stage 6 of chapter", ControlPresentationTier.ICON_AND_LABEL, minSize = 64f)

    // --- Tier 3: Text CTAs, confirm/cancel pairs, settings toggles & links ---
    val TITLE_PLAY = IconControlSpec("title_play", "Open campaign stage map", ControlPresentationTier.TEXT_CTA, minSize = 52f)
    val TITLE_SKIRMISH = IconControlSpec("title_skirmish", "Choose any rival commander for skirmish", ControlPresentationTier.TEXT_CTA, minSize = 52f)

    val STAGE_MAP_PLAY = IconControlSpec("stage_map_play", "Launch selected campaign stage", ControlPresentationTier.TEXT_CTA, minSize = 52f)
    val RIVAL_SELECT_FIGHT = IconControlSpec("rival_select_fight", "Start match against selected rival commander", ControlPresentationTier.TEXT_CTA, minSize = 52f)

    val PAUSE_RESUME = IconControlSpec("pause_resume", "Resume match", ControlPresentationTier.TEXT_CTA, minSize = 52f)
    val PAUSE_RETRY = IconControlSpec("pause_retry", "Restart match", ControlPresentationTier.TEXT_CTA, minSize = 52f)
    val PAUSE_SETTINGS = IconControlSpec("pause_settings", "Open settings from pause menu", ControlPresentationTier.TEXT_CTA, minSize = 48f)
    val PAUSE_HELP = IconControlSpec("pause_help", "Open tactical guide from pause menu", ControlPresentationTier.TEXT_CTA, minSize = 48f)
    val PAUSE_MAIN_MENU = IconControlSpec("pause_main_menu", "Return to main menu", ControlPresentationTier.TEXT_CTA, minSize = 48f)

    val MATCH_OVER_RETRY = IconControlSpec("match_over_retry", "Retry current duel", ControlPresentationTier.ICON_AND_LABEL, minSize = 56f)
    val MATCH_OVER_NEXT_RIVAL = IconControlSpec("match_over_next_rival", "Advance to next level or rival", ControlPresentationTier.TEXT_CTA, minSize = 56f)
    val MATCH_OVER_MAIN_MENU = IconControlSpec("match_over_main_menu", "Open stage map or return to main menu", ControlPresentationTier.ICON_AND_LABEL, minSize = 56f)

    val SETTINGS_SFX = IconControlSpec("settings_sfx", "Toggle sound effects", ControlPresentationTier.TEXT_CTA)
    val SETTINGS_MUSIC = IconControlSpec("settings_music", "Toggle music", ControlPresentationTier.TEXT_CTA)
    val SETTINGS_HAPTICS = IconControlSpec("settings_haptics", "Toggle haptics", ControlPresentationTier.TEXT_CTA)
    val SETTINGS_REDUCED_MOTION = IconControlSpec("settings_reduced_motion", "Toggle reduced motion", ControlPresentationTier.TEXT_CTA)
    val SETTINGS_TARGET_ARCS = IconControlSpec("settings_target_arcs", "Toggle dotted target arcs", ControlPresentationTier.TEXT_CTA)
    val SETTINGS_DEFAULT_SPEED = IconControlSpec("settings_default_speed", "Toggle default starting speed between 1x and 2x", ControlPresentationTier.TEXT_CTA)
    val SETTINGS_RESET = IconControlSpec("settings_reset", "Reset saved campaign progress", ControlPresentationTier.TEXT_CTA)
    val SETTINGS_DONE = IconControlSpec("settings_done", "Save and close settings", ControlPresentationTier.TEXT_CTA, minSize = 52f)

    val ABOUT_PRIVACY = IconControlSpec("about_privacy", "Open privacy policy", ControlPresentationTier.TEXT_CTA)
    val ABOUT_RATE = IconControlSpec("about_rate", "Rate Bastion Salvo on store", ControlPresentationTier.TEXT_CTA)
    val ABOUT_DONE = IconControlSpec("about_done", "Close about dialog", ControlPresentationTier.TEXT_CTA, minSize = 52f)

    val HELP_DONE = IconControlSpec("help_done", "Close tactical guide dialog", ControlPresentationTier.TEXT_CTA, minSize = 52f)

    val CONFIRM_CANCEL = IconControlSpec("confirm_cancel", "Cancel action safely", ControlPresentationTier.TEXT_CTA, minSize = 52f)
    val CONFIRM_ACCEPT = IconControlSpec("confirm_accept", "Confirm action", ControlPresentationTier.TEXT_CTA, minSize = 52f)

    val MODULE_SPECS: List<IconControlSpec> = listOf(
        MOD_MORTAR, MOD_CANNON, MOD_FLAK, MOD_SHIELD, MOD_REPAIR, MOD_DYNAMO,
    )

    val RIVAL_SPECS: List<IconControlSpec> = listOf(
        RIVAL_CADET, RIVAL_SHELL_RUSHER, RIVAL_IRON_TURTLE, RIVAL_FLAK_ACE, RIVAL_ECO_BARON, RIVAL_GRAND_MARSHAL,
    )

    fun specForModule(type: ModuleType): IconControlSpec = when (type) {
        ModuleType.LIGHT_MORTAR -> MOD_MORTAR
        ModuleType.DIRECT_CANNON -> MOD_CANNON
        ModuleType.FLAK_TURRET -> MOD_FLAK
        ModuleType.SHIELD_DOME -> MOD_SHIELD
        ModuleType.REPAIR_BAY -> MOD_REPAIR
        ModuleType.SUPPLY_DYNAMO -> MOD_DYNAMO
    }

    fun specForCommander(id: CommanderId): IconControlSpec = when (id) {
        CommanderId.CADET -> RIVAL_CADET
        CommanderId.SHELL_RUSHER -> RIVAL_SHELL_RUSHER
        CommanderId.IRON_TURTLE -> RIVAL_IRON_TURTLE
        CommanderId.FLAK_ACE -> RIVAL_FLAK_ACE
        CommanderId.ECO_BARON -> RIVAL_ECO_BARON
        CommanderId.GRAND_MARSHAL -> RIVAL_GRAND_MARSHAL
    }

    val CHAPTER_TAB_SPECS: List<IconControlSpec> = listOf(
        CHAPTER_TAB_1, CHAPTER_TAB_2, CHAPTER_TAB_3,
    )

    val STAGE_TILE_SPECS: List<IconControlSpec> = listOf(
        STAGE_TILE_1, STAGE_TILE_2, STAGE_TILE_3, STAGE_TILE_4, STAGE_TILE_5, STAGE_TILE_6,
    )

    val ALL: List<IconControlSpec> = listOf(
        // Tier 1
        HUD_PAUSE, HUD_SPEED, HUD_MUTE, HUD_HELP, HUD_SETTINGS,
        TITLE_MUTE, TITLE_HELP, TITLE_SETTINGS, TITLE_ABOUT,
        RIVAL_SELECT_BACK, RIVAL_SELECT_CLOSE,
        STAGE_MAP_BACK, STAGE_MAP_CLOSE,
        SETTINGS_CLOSE, ABOUT_CLOSE, HELP_CLOSE, POPOVER_CLOSE,
        // Tier 2
        MOD_MORTAR, MOD_CANNON, MOD_FLAK, MOD_SHIELD, MOD_REPAIR, MOD_DYNAMO,
        ABILITY_SALVO_SYNC, ABILITY_PATCH,
        SLOT_UPGRADE, SLOT_REPAIR_PRIORITY, SLOT_TARGET, SLOT_SCRAP,
        RIVAL_CADET, RIVAL_SHELL_RUSHER, RIVAL_IRON_TURTLE, RIVAL_FLAK_ACE, RIVAL_ECO_BARON, RIVAL_GRAND_MARSHAL,
        CHAPTER_TAB_1, CHAPTER_TAB_2, CHAPTER_TAB_3,
        STAGE_TILE_1, STAGE_TILE_2, STAGE_TILE_3, STAGE_TILE_4, STAGE_TILE_5, STAGE_TILE_6,
        // Tier 3
        TITLE_PLAY, TITLE_SKIRMISH,
        STAGE_MAP_PLAY,
        RIVAL_SELECT_FIGHT,
        PAUSE_RESUME, PAUSE_RETRY, PAUSE_SETTINGS, PAUSE_HELP, PAUSE_MAIN_MENU,
        MATCH_OVER_RETRY, MATCH_OVER_NEXT_RIVAL, MATCH_OVER_MAIN_MENU,
        SETTINGS_SFX, SETTINGS_MUSIC, SETTINGS_HAPTICS, SETTINGS_REDUCED_MOTION, SETTINGS_TARGET_ARCS, SETTINGS_DEFAULT_SPEED, SETTINGS_RESET, SETTINGS_DONE,
        ABOUT_PRIVACY, ABOUT_RATE, ABOUT_DONE,
        HELP_DONE,
        CONFIRM_CANCEL, CONFIRM_ACCEPT,
    )
}

/**
 * Typography tokens calibrated for `arcade_ui.fnt` (36px BMFont inside 48px tall cells).
 * All scales stay <= 1.0f for crisp linear downsampling.
 */
object BastionTypography {
    const val ARCADE_FONT_SCALE_FACTOR: Float = 1.0f
    const val FALLBACK_FONT_SCALE_FACTOR: Float = 1.4f
    const val CAP_OPTICAL_OFFSET: Float = 10f

    const val HERO_TITLE: Float = 0.96f
    const val HERO_SPLASH: Float = 0.92f
    const val MODAL_TITLE: Float = 0.74f
    const val CTA_PRIMARY: Float = 0.60f
    const val CTA_SECONDARY: Float = 0.52f
    const val HUD_TIMER: Float = 0.62f
    const val HUD_RESOURCE: Float = 0.56f
    const val ROW_LABEL: Float = 0.48f
    const val CARD_TITLE: Float = 0.44f
    const val CARD_COST: Float = 0.40f
    const val BODY: Float = 0.42f
    const val BADGE: Float = 0.38f

    fun opticalYOffset(scale: Float): Float = CAP_OPTICAL_OFFSET * scale
}

/**
 * Pure-Kotlin geometry calculators for every screen, tray, popover, and modal.
 * Shared identically between rendering, input hit-testing, and JVM unit tests.
 */
object BastionUiLayout {
    const val TOP_BAR_HEIGHT = 56f
    const val BOTTOM_TRAY_HEIGHT = 88f

    val MODULE_ORDER: List<ModuleType> = listOf(
        ModuleType.LIGHT_MORTAR,
        ModuleType.DIRECT_CANNON,
        ModuleType.FLAK_TURRET,
        ModuleType.SHIELD_DOME,
        ModuleType.REPAIR_BAY,
        ModuleType.SUPPLY_DYNAMO,
    )

    private fun safeCenterCard(
        desiredW: Float,
        desiredH: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        safeLeft: Float,
        safeRight: Float,
    ): HitRect {
        val availW = (worldW - safeLeft - safeRight - 24f).coerceAtLeast(320f)
        val availH = (worldH - safeTop - safeBottom - 16f).coerceAtLeast(240f)
        val w = desiredW.coerceAtMost(availW)
        val h = desiredH.coerceAtMost(availH)
        val x = safeLeft + 12f + (availW - w) * 0.5f
        val y = safeBottom + 8f + (availH - h) * 0.5f
        return HitRect(x, y, w, h)
    }

    data class TopHudGeometry(
        val barY: Float,
        val barH: Float,
        val munitionsPill: HitRect,
        val powerPill: HitRect,
        val windPill: HitRect,
        val timerPill: HitRect,
        val speedBtn: HitRect,
        val pauseBtn: HitRect,
        val muteBtn: HitRect,
        val helpBtn: HitRect,
        val settingsBtn: HitRect,
    )

    fun topHud(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): TopHudGeometry {
        val barH = TOP_BAR_HEIGHT
        val barY = worldH - safeTop - barH
        val btnSize = 48f
        val btnY = barY + (barH - btnSize) * 0.5f
        val gap = 8f
        val margin = 14f

        val settingsBtn = HitRect(worldW - safeRight - margin - btnSize, btnY, btnSize, btnSize)
        val helpBtn = HitRect(settingsBtn.x - gap - btnSize, btnY, btnSize, btnSize)
        val muteBtn = HitRect(helpBtn.x - gap - btnSize, btnY, btnSize, btnSize)
        val pauseBtn = HitRect(muteBtn.x - gap - btnSize, btnY, btnSize, btnSize)
        val speedBtn = HitRect(pauseBtn.x - gap - 56f, btnY, 56f, btnSize)

        val pillH = 42f
        val pillY = barY + (barH - pillH) * 0.5f
        val pillW = 112f
        val munitionsPill = HitRect(safeLeft + margin, pillY, pillW, pillH)
        val powerPill = HitRect(munitionsPill.x + munitionsPill.w + gap, pillY, pillW, pillH)

        val timerW = 128f
        val timerH = 44f
        val leftEnd = powerPill.x + powerPill.w + gap
        val rightStart = speedBtn.x - gap
        val desiredTimerX = worldW * 0.5f - timerW * 0.5f
        val timerX = desiredTimerX.coerceIn(leftEnd, (rightStart - timerW).coerceAtLeast(leftEnd))
        val timerPill = HitRect(timerX, barY + (barH - timerH) * 0.5f, timerW, timerH)

        // Compact non-interactive wind indicator pill nestled cleanly between powerPill and timerPill.
        val windAvail = timerPill.x - gap - leftEnd
        val windW = 112f.coerceAtMost(windAvail.coerceAtLeast(0f))
        val windH = 38f
        val windX = leftEnd + (windAvail - windW) * 0.5f
        val windPill = HitRect(windX, barY + (barH - windH) * 0.5f, windW, windH)

        return TopHudGeometry(
            barY = barY,
            barH = barH,
            munitionsPill = munitionsPill,
            powerPill = powerPill,
            windPill = windPill,
            timerPill = timerPill,
            speedBtn = speedBtn,
            pauseBtn = pauseBtn,
            muteBtn = muteBtn,
            helpBtn = helpBtn,
            settingsBtn = settingsBtn,
        )
    }

    data class BottomTrayGeometry(
        val trayY: Float,
        val trayH: Float,
        val moduleRects: List<HitRect>,
        val dividerX: Float,
        val salvoBtn: HitRect,
        val patchBtn: HitRect,
    )

    data class ProgressiveBottomTrayGeometry(
        val trayY: Float,
        val trayH: Float,
        val visibleModules: List<ModuleType>,
        val moduleRects: List<HitRect>,
        val dividerX: Float?,
        val salvoBtn: HitRect?,
        val patchBtn: HitRect?,
    )

    fun progressiveBottomTray(
        worldW: Float,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        unlockedModules: Set<ModuleType> = BastionMatchState.ALL_MODULES,
        salvoUnlocked: Boolean = true,
        patchUnlocked: Boolean = true,
    ): ProgressiveBottomTrayGeometry {
        val trayH = BOTTOM_TRAY_HEIGHT
        val trayY = safeBottom
        val cardH = 74f
        val cardY = trayY + (trayH - cardH) * 0.5f
        val margin = 16f
        val modGap = 8f
        val dividerGap = 18f
        val abilityGap = 10f

        val visibleMods = ArrayList<ModuleType>(6)
        for (i in MODULE_ORDER.indices) {
            val type = MODULE_ORDER[i]
            if (type in unlockedModules) visibleMods.add(type)
        }
        val modCount = visibleMods.size
        val abilityCount = (if (salvoUnlocked) 1 else 0) + (if (patchUnlocked) 1 else 0)
        val hasDivider = modCount > 0 && abilityCount > 0

        val availW = (worldW - safeLeft - safeRight - margin * 2f).coerceAtLeast(320f)
        val modGaps = if (modCount > 1) modGap * (modCount - 1) else 0f
        val abGaps = if (abilityCount > 1) abilityGap * (abilityCount - 1) else 0f
        val divSpace = if (hasDivider) dividerGap else 0f
        val fixedGaps = modGaps + abGaps + divSpace

        val flexW = (availW - fixedGaps).coerceAtLeast(48f * (modCount + abilityCount).coerceAtLeast(1))
        val totalWeight = modCount * 1.0f + abilityCount * 1.12f
        val rawModW = if (totalWeight > 0f) kotlin.math.floor(flexW / totalWeight) else 88f
        val modW = rawModW.coerceIn(68f, 108f)
        val abilityW = kotlin.math.floor(modW * 1.12f).coerceIn(76f, 120f)

        val totalUsed = modW * modCount + modGaps + divSpace + abilityW * abilityCount + abGaps
        val startX = kotlin.math.floor(safeLeft + margin + (availW - totalUsed) * 0.5f)

        val moduleRects = ArrayList<HitRect>(modCount)
        var curX = startX
        for (i in 0 until modCount) {
            moduleRects.add(HitRect(curX, cardY, modW, cardH))
            curX += modW + if (i < modCount - 1) modGap else 0f
        }

        val dividerX: Float?
        if (hasDivider) {
            dividerX = curX + dividerGap * 0.5f
            curX += dividerGap
        } else {
            dividerX = null
        }

        val salvoBtn = if (salvoUnlocked) {
            val rect = HitRect(curX, cardY, abilityW, cardH)
            curX += abilityW + if (patchUnlocked) abilityGap else 0f
            rect
        } else {
            null
        }
        val patchBtn = if (patchUnlocked) {
            HitRect(curX, cardY, abilityW, cardH)
        } else {
            null
        }

        return ProgressiveBottomTrayGeometry(
            trayY = trayY,
            trayH = trayH,
            visibleModules = visibleMods,
            moduleRects = moduleRects,
            dividerX = dividerX,
            salvoBtn = salvoBtn,
            patchBtn = patchBtn,
        )
    }

    fun bottomTray(
        worldW: Float,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): BottomTrayGeometry {
        val full = progressiveBottomTray(
            worldW = worldW,
            safeBottom = safeBottom,
            safeLeft = safeLeft,
            safeRight = safeRight,
            unlockedModules = BastionMatchState.ALL_MODULES,
            salvoUnlocked = true,
            patchUnlocked = true,
        )
        return BottomTrayGeometry(
            trayY = full.trayY,
            trayH = full.trayH,
            moduleRects = full.moduleRects,
            dividerX = full.dividerX ?: (worldW * 0.5f),
            salvoBtn = full.salvoBtn ?: HitRect(),
            patchBtn = full.patchBtn ?: HitRect(),
        )
    }

    data class SlotPopoverGeometry(
        val card: HitRect,
        val headerY: Float,
        val closeX: HitRect,
        val upgradeBtn: HitRect?,
        val repairPriorityBtn: HitRect,
        val targetBtn: HitRect?,
        val scrapBtn: HitRect,
    )

    fun slotActionPopover(
        anchorSlotCenterX: Float,
        anchorSlotTopY: Float,
        isWeapon: Boolean,
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        tier2Unlocked: Boolean = true,
    ): SlotPopoverGeometry {
        val btnW = 76f
        val btnH = 54f
        val gap = 8f
        val pad = 10f
        val count = (if (tier2Unlocked) 1 else 0) + 1 + (if (isWeapon) 1 else 0) + 1
        val rawCardW = count * btnW + (count - 1) * gap + pad * 2f
        val cardW = rawCardW.coerceAtLeast(216f) // Keeps header title clear of 48u close X
        val headerH = 50f // Fits 48u close X cleanly with clearance
        val cardH = headerH + btnH + pad + 8f

        val minX = safeLeft + 8f
        val maxX = worldW - safeRight - 8f - cardW
        val cardX = (anchorSlotCenterX - cardW * 0.5f).coerceIn(minX, maxX.coerceAtLeast(minX))
        val minY = safeBottom + BOTTOM_TRAY_HEIGHT + 8f
        val maxY = worldH - safeTop - TOP_BAR_HEIGHT - 8f - cardH
        val cardY = (anchorSlotTopY + 14f).coerceIn(minY, maxY.coerceAtLeast(minY))

        val card = HitRect(cardX, cardY, cardW, cardH)
        val closeSize = 48f
        val closeX = HitRect(card.x + card.w - closeSize - 2f, card.y + card.h - closeSize - 2f, closeSize, closeSize)
        val rowY = card.y + pad
        val rowUsedW = count * btnW + (count - 1) * gap

        var bx = card.x + (cardW - rowUsedW) * 0.5f
        val upgradeBtn = if (tier2Unlocked) {
            val rect = HitRect(bx, rowY, btnW, btnH)
            bx += btnW + gap
            rect
        } else {
            null
        }
        val repairBtn = HitRect(bx, rowY, btnW, btnH)
        bx += btnW + gap
        val targetBtn = if (isWeapon) {
            val rect = HitRect(bx, rowY, btnW, btnH)
            bx += btnW + gap
            rect
        } else {
            null
        }
        val scrapBtn = HitRect(bx, rowY, btnW, btnH)

        return SlotPopoverGeometry(
            card = card,
            headerY = closeX.centerY,
            closeX = closeX,
            upgradeBtn = upgradeBtn,
            repairPriorityBtn = repairBtn,
            targetBtn = targetBtn,
            scrapBtn = scrapBtn,
        )
    }

    data class TitleGeometry(
        val topMute: HitRect,
        val topHelp: HitRect,
        val topSettings: HitRect,
        val topAbout: HitRect,
        val bannerCard: HitRect,
        val titleY: Float,
        val subtitleY: Float,
        val statsY: Float,
        val playBtn: HitRect,
        val skirmishBtn: HitRect,
        val footerY: Float,
    )

    fun title(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): TitleGeometry {
        val iconSize = 48f
        val iconGap = 8f
        val topY = worldH - safeTop - 12f - iconSize
        val topAbout = HitRect(worldW - safeRight - 16f - iconSize, topY, iconSize, iconSize)
        val topSettings = HitRect(topAbout.x - iconGap - iconSize, topY, iconSize, iconSize)
        val topHelp = HitRect(topSettings.x - iconGap - iconSize, topY, iconSize, iconSize)
        val topMute = HitRect(topHelp.x - iconGap - iconSize, topY, iconSize, iconSize)

        val bannerW = 480f.coerceAtMost(worldW - safeLeft - safeRight - 32f)
        val bannerH = 264f
        val bannerX = safeLeft + (worldW - safeLeft - safeRight - bannerW) * 0.5f
        val availTop = topY - 12f
        val availBottom = safeBottom + 24f
        val bannerY = (availBottom + (availTop - availBottom - bannerH) * 0.54f)
            .coerceIn(availBottom, (availTop - bannerH).coerceAtLeast(availBottom))
        val bannerCard = HitRect(bannerX, bannerY, bannerW, bannerH)
        val cx = bannerCard.centerX
        val btnW = (bannerW - 60f - 12f) * 0.5f
        val btnY = bannerCard.y + 44f

        return TitleGeometry(
            topMute = topMute,
            topHelp = topHelp,
            topSettings = topSettings,
            topAbout = topAbout,
            bannerCard = bannerCard,
            titleY = bannerCard.y + 216f,
            subtitleY = bannerCard.y + 170f,
            statsY = bannerCard.y + 132f,
            playBtn = HitRect(bannerCard.x + 30f, btnY, btnW, 60f),
            skirmishBtn = HitRect(bannerCard.x + 30f + btnW + 12f, btnY, btnW, 60f),
            footerY = bannerCard.y + 22f,
        )
    }

    data class StageMapGeometry(
        val card: HitRect,
        val backBtn: HitRect,
        val closeX: HitRect,
        val starBadge: HitRect,
        val titleY: Float,
        val chapterTabs: List<HitRect>,
        val stageTiles: List<HitRect>,
        val detailStrip: HitRect,
        val playBtn: HitRect,
    )

    fun stageMap(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): StageMapGeometry {
        val card = safeCenterCard(848f, 478f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val backBtn = HitRect(card.x + 12f, card.y + card.h - 60f, 48f, 48f)
        val closeX = HitRect(card.x + card.w - 60f, card.y + card.h - 60f, 48f, 48f)
        val starBadge = HitRect(closeX.x - 10f - 118f, closeX.y + 4f, 118f, 40f)

        val padX = 20f
        val innerW = card.w - padX * 2f

        // Chapter selector tab row (`CH 1 MEADOW`, `CH 2 RIDGE`, `CH 3 FOUNDRY`)
        val tabGap = 10f
        val tabH = 50f
        val tabY = closeX.y - 10f - tabH
        val tabW = (innerW - tabGap * 2f) / 3f
        val chapterTabs = List(ChapterTheme.entries.size) { i ->
            HitRect(card.x + padX + i * (tabW + tabGap), tabY, tabW, tabH)
        }

        // Pre-launch detail strip + PLAY button
        val playBtnW = 192f
        val playBtnH = 56f
        val playBtn = HitRect(card.x + card.w - padX - playBtnW, card.y + 16f, playBtnW, playBtnH)
        val detailStrip = HitRect(card.x + padX, card.y + 16f, innerW - playBtnW - 12f, playBtnH)

        // 2x3 grid of 6 numbered stage tiles (`1-1`..`1-6`, etc.)
        val cols = 3
        val rows = 2
        val tileGap = 10f
        val tileW = (innerW - tileGap * (cols - 1)) / cols
        val gridTop = tabY - 12f
        val gridBottom = playBtn.y + playBtn.h + 12f
        val tileH = (((gridTop - gridBottom) - tileGap) / rows).coerceIn(82f, 132f)
        val totalGridH = tileH * rows + tileGap
        val startTopY = gridBottom + (gridTop - gridBottom + totalGridH) * 0.5f - tileH

        val stageTiles = ArrayList<HitRect>(6)
        for (i in 0 until 6) {
            val r = i / cols
            val c = i % cols
            stageTiles.add(HitRect(card.x + padX + c * (tileW + tileGap), startTopY - r * (tileH + tileGap), tileW, tileH))
        }

        return StageMapGeometry(
            card = card,
            backBtn = backBtn,
            closeX = closeX,
            starBadge = starBadge,
            titleY = closeX.centerY,
            chapterTabs = chapterTabs,
            stageTiles = stageTiles,
            detailStrip = detailStrip,
            playBtn = playBtn,
        )
    }

    data class RivalSelectGeometry(
        val card: HitRect,
        val backBtn: HitRect,
        val closeX: HitRect,
        val titleY: Float,
        val rivalCards: List<HitRect>,
        val detailStrip: HitRect,
        val fightBtn: HitRect,
    )

    fun rivalSelect(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): RivalSelectGeometry {
        val card = safeCenterCard(840f, 476f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val backBtn = HitRect(card.x + 12f, card.y + card.h - 60f, 48f, 48f)
        val closeX = HitRect(card.x + card.w - 60f, card.y + card.h - 60f, 48f, 48f)

        val padX = 20f
        val gap = 12f
        val cols = 3
        val rows = 2
        val gridW = card.w - padX * 2f
        val tileW = (gridW - gap * (cols - 1)) / cols
        val gridTop = closeX.y - 14f
        val fightBtn = HitRect(card.x + card.w - padX - 188f, card.y + 16f, 188f, 54f)
        val detailStrip = HitRect(card.x + padX, card.y + 16f, gridW - 188f - 12f, 54f)
        val gridBottom = fightBtn.y + fightBtn.h + 14f
        val tileH = (((gridTop - gridBottom) - gap) / rows).coerceIn(90f, 146f)
        val totalGridH = tileH * rows + gap
        val startTopY = gridBottom + (gridTop - gridBottom + totalGridH) * 0.5f - tileH

        val tiles = ArrayList<HitRect>(6)
        for (i in 0 until 6) {
            val r = i / cols
            val c = i % cols
            tiles.add(HitRect(card.x + padX + c * (tileW + gap), startTopY - r * (tileH + gap), tileW, tileH))
        }

        return RivalSelectGeometry(
            card = card,
            backBtn = backBtn,
            closeX = closeX,
            titleY = closeX.centerY,
            rivalCards = tiles,
            detailStrip = detailStrip,
            fightBtn = fightBtn,
        )
    }

    data class PauseGeometry(
        val card: HitRect,
        val titleY: Float,
        val subtitleY: Float,
        val resume: HitRect,
        val retry: HitRect,
        val settings: HitRect,
        val help: HitRect,
        val mainMenu: HitRect,
    )

    fun pause(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): PauseGeometry {
        val card = safeCenterCard(430f, 396f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val padX = 28f
        val fullW = card.w - padX * 2f
        val halfW = (fullW - 10f) * 0.5f
        val lx = card.x + padX

        val mainMenu = HitRect(lx, card.y + 24f, fullW, 54f)
        val settings = HitRect(lx, mainMenu.y + 54f + 10f, halfW, 52f)
        val help = HitRect(lx + halfW + 10f, settings.y, halfW, 52f)
        val retry = HitRect(lx, settings.y + 52f + 10f, fullW, 54f)
        val resume = HitRect(lx, retry.y + 54f + 10f, fullW, 58f)

        return PauseGeometry(
            card = card,
            titleY = card.y + card.h - 38f,
            subtitleY = card.y + card.h - 74f,
            resume = resume,
            retry = retry,
            settings = settings,
            help = help,
            mainMenu = mainMenu,
        )
    }

    data class MatchOverGeometry(
        val card: HitRect,
        val titleY: Float,
        val subtitleY: Float,
        val starsCenterY: Float,
        val statsBox: HitRect,
        val unlockBanner: HitRect?,
        val retry: HitRect,
        val nextRival: HitRect,
        val mainMenu: HitRect,
        val hasNext: Boolean,
    )

    /**
     * Pure-Kotlin geometry for the non-blocking Campaign Stage Intro banner positioned below the
     * top HUD bar so battlefield bays stay visible and tappable.
     */
    fun stageIntroBanner(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
    ): HitRect {
        val w = 392f.coerceAtMost(worldW - 40f)
        val h = 62f
        val x = (worldW - w) * 0.5f
        val y = worldH - safeTop - TOP_BAR_HEIGHT - h - 10f
        return HitRect(x, y, w, h)
    }

    fun matchOver(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        hasNext: Boolean = true,
        hasUnlockBanner: Boolean = false,
        isCampaignVictoryFinale: Boolean = false,
    ): MatchOverGeometry {
        val desiredH = if (hasUnlockBanner) 476f else 422f
        val card = safeCenterCard(584f, desiredH, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val padX = 24f
        val innerW = card.w - padX * 2f
        val btnGap = 10f
        val btnH = 56f
        val btnY = card.y + 18f

        val mainMenu: HitRect
        val retry: HitRect
        val nextRival: HitRect
        if (hasNext) {
            // Prominent primary NEXT LEVEL / NEXT RIVAL CTA paired with crisp icon buttons.
            val iconBtnW = 86f
            mainMenu = HitRect(card.x + padX, btnY, iconBtnW, btnH)
            retry = HitRect(mainMenu.x + iconBtnW + btnGap, btnY, iconBtnW, btnH)
            val nextW = innerW - iconBtnW * 2f - btnGap * 2f
            nextRival = HitRect(retry.x + iconBtnW + btnGap, btnY, nextW, btnH)
        } else if (isCampaignVictoryFinale) {
            // 3-6 Campaign Finale: STAGE MAP takes primary spotlight alongside icon RETRY.
            val iconBtnW = 92f
            retry = HitRect(card.x + padX, btnY, iconBtnW, btnH)
            val mapW = innerW - iconBtnW - btnGap
            mainMenu = HitRect(retry.x + iconBtnW + btnGap, btnY, mapW, btnH)
            nextRival = HitRect(0f, 0f, 0f, 0f)
        } else {
            // Defeat / Skirmish finale: clean STAGE MAP/MENU + prominent RETRY.
            val secondaryW = 144f
            mainMenu = HitRect(card.x + padX, btnY, secondaryW, btnH)
            val retryW = innerW - secondaryW - btnGap
            retry = HitRect(mainMenu.x + secondaryW + btnGap, btnY, retryW, btnH)
            nextRival = HitRect(0f, 0f, 0f, 0f)
        }

        val unlockBanner = if (hasUnlockBanner) {
            HitRect(card.x + padX, btnY + btnH + 12f, innerW, 56f)
        } else {
            null
        }
        val statsBottom = if (unlockBanner != null) unlockBanner.y + unlockBanner.h + 10f else btnY + btnH + 14f
        val starsCenterY = card.y + card.h - 116f
        val statsTop = starsCenterY - 40f
        val statsH = (statsTop - statsBottom).coerceIn(112f, 156f)
        val statsBox = HitRect(card.x + padX, statsBottom, innerW, statsH)

        return MatchOverGeometry(
            card = card,
            titleY = card.y + card.h - 36f,
            subtitleY = card.y + card.h - 68f,
            starsCenterY = starsCenterY,
            statsBox = statsBox,
            unlockBanner = unlockBanner,
            retry = retry,
            nextRival = nextRival,
            mainMenu = mainMenu,
            hasNext = hasNext,
        )
    }

    data class SettingsGeometry(
        val card: HitRect,
        val titleY: Float,
        val closeX: HitRect,
        val sfx: HitRect,
        val music: HitRect,
        val haptics: HitRect,
        val reducedMotion: HitRect,
        val targetArcs: HitRect,
        val defaultSpeed: HitRect,
        val resetProgress: HitRect,
        val done: HitRect,
    )

    fun settings(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): SettingsGeometry {
        val card = safeCenterCard(760f, 444f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val closeX = HitRect(card.x + card.w - 60f, card.y + card.h - 60f, 48f, 48f)
        val padX = 24f
        val colGap = 16f
        val colW = (card.w - padX * 2f - colGap) * 0.5f
        val lx = card.x + padX
        val rx = lx + colW + colGap

        val footerY = card.y + 20f
        val resetProgress = HitRect(lx, footerY, 224f, 54f)
        val done = HitRect(card.x + card.w - padX - 224f, footerY, 224f, 54f)

        val rowsTop = closeX.y - 38f
        val rowsBottom = footerY + 54f + 16f
        val rowGap = 10f
        val rowH = (((rowsTop - rowsBottom) - rowGap * 2f) / 3f).coerceIn(50f, 62f)
        val y2 = rowsBottom
        val y1 = y2 + rowH + rowGap
        val y0 = y1 + rowH + rowGap

        return SettingsGeometry(
            card = card,
            titleY = closeX.centerY,
            closeX = closeX,
            sfx = HitRect(lx, y0, colW, rowH),
            music = HitRect(lx, y1, colW, rowH),
            haptics = HitRect(lx, y2, colW, rowH),
            reducedMotion = HitRect(rx, y0, colW, rowH),
            targetArcs = HitRect(rx, y1, colW, rowH),
            defaultSpeed = HitRect(rx, y2, colW, rowH),
            resetProgress = resetProgress,
            done = done,
        )
    }

    data class AboutGeometry(
        val card: HitRect,
        val closeX: HitRect,
        val logoBottomY: Float,
        val logoH: Float,
        val appNameY: Float,
        val versionY: Float,
        val taglineY: Float,
        val trustPill: HitRect,
        val rate: HitRect,
        val privacy: HitRect,
        val footerY: Float,
        val done: HitRect,
    )

    fun about(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): AboutGeometry {
        val card = safeCenterCard(560f, 456f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val closeX = HitRect(card.x + card.w - 60f, card.y + card.h - 60f, 48f, 48f)
        val cx = card.centerX
        val trustW = (card.w - 72f).coerceAtLeast(320f)
        val done = HitRect(cx - 112f, card.y + 20f, 224f, 54f)
        val footerY = done.y + done.h + 26f
        val linkW = (trustW - 12f) * 0.5f
        val rate = HitRect(cx - trustW * 0.5f, footerY + 22f, linkW, 54f)
        val privacy = HitRect(rate.x + linkW + 12f, rate.y, linkW, 54f)
        val trustPill = HitRect(rate.x, rate.y + rate.h + 16f, trustW, 34f)
        val topAnchor = card.y + card.h - 22f
        val logoH = (topAnchor - (trustPill.y + trustPill.h + 92f)).coerceIn(48f, 74f)
        val logoBottomY = topAnchor - logoH

        return AboutGeometry(
            card = card,
            closeX = closeX,
            logoBottomY = logoBottomY,
            logoH = logoH,
            appNameY = logoBottomY - 22f,
            versionY = logoBottomY - 52f,
            taglineY = logoBottomY - 78f,
            trustPill = trustPill,
            rate = rate,
            privacy = privacy,
            footerY = footerY,
            done = done,
        )
    }

    data class HelpGeometry(
        val card: HitRect,
        val titleY: Float,
        val closeX: HitRect,
        val rows: List<HitRect>,
        val done: HitRect,
    )

    fun help(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): HelpGeometry {
        val card = safeCenterCard(680f, 444f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val closeX = HitRect(card.x + card.w - 60f, card.y + card.h - 60f, 48f, 48f)
        val done = HitRect(card.centerX - 112f, card.y + 20f, 224f, 54f)
        val padX = 24f
        val rowW = card.w - padX * 2f
        val rowsTop = closeX.y - 14f
        val rowsBottom = done.y + done.h + 14f
        val gap = 8f
        val count = 4
        val rowH = (((rowsTop - rowsBottom) - gap * (count - 1)) / count).coerceIn(50f, 66f)
        val topRowY = rowsBottom + ((rowsTop - rowsBottom) - (rowH * count + gap * (count - 1))) * 0.5f + (count - 1) * (rowH + gap)
        val rows = List(count) { i -> HitRect(card.x + padX, topRowY - i * (rowH + gap), rowW, rowH) }

        return HelpGeometry(
            card = card,
            titleY = closeX.centerY,
            closeX = closeX,
            rows = rows,
            done = done,
        )
    }

    data class ConfirmGeometry(
        val card: HitRect,
        val titleY: Float,
        val bodyY: Float,
        val cancel: HitRect,
        val confirm: HitRect,
    )

    fun confirm(
        worldW: Float,
        worldH: Float,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
    ): ConfirmGeometry {
        val card = safeCenterCard(468f, 250f, worldW, worldH, safeTop, safeBottom, safeLeft, safeRight)
        val padX = 28f
        val gap = 12f
        val btnW = (card.w - padX * 2f - gap) * 0.5f
        val btnY = card.y + 24f
        return ConfirmGeometry(
            card = card,
            titleY = card.y + card.h - 46f,
            bodyY = card.y + card.h - 106f,
            cancel = HitRect(card.x + padX, btnY, btnW, 56f),
            confirm = HitRect(card.x + padX + btnW + gap, btnY, btnW, 56f),
        )
    }
}
