package com.happypuppy.bastionsalvo.sim

import kotlin.math.roundToInt

/**
 * Deterministic 64-bit SplitMix64 PRNG for reproducible AI tie-breaking and headless soak runs.
 */
class SplitMix64(seed: Long) {
    private var state: Long = seed

    fun nextLong(): Long {
        state += -7046029254386353131L // 0x9E3779B97F4A7C15UL
        var z = state
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return ((nextLong() ushr 1) % bound.toLong()).toInt()
    }

    fun nextFloat(): Float {
        val bits = (nextLong() ushr 40).toInt()
        return bits / 16777216.0f
    }

    fun nextFloat(min: Float, max: Float): Float = min + (max - min) * nextFloat()

    fun nextBool(probability: Float = 0.5f): Boolean = nextFloat() < probability
}

enum class Side {
    PLAYER,
    RIVAL,
    ;

    fun opponent(): Side = if (this == PLAYER) RIVAL else PLAYER
}

enum class GamePhase {
    TITLE,
    STAGE_MAP,
    RIVAL_SELECT,
    PLAYING,
    PAUSED,
    VICTORY,
    DEFEAT,
}

enum class MatchMode {
    SKIRMISH,
    CAMPAIGN,
}

enum class ChapterTheme(
    val chapterNumber: Int,
    val id: String,
    val displayName: String,
    val subtitle: String,
    val skyTopHex: Int,
    val skyBottomHex: Int,
    val accentHex: Int,
) {
    SUNLIT_MEADOW(
        chapterNumber = 1,
        id = "ch1",
        displayName = "Sunlit Meadow",
        subtitle = "Master each fort module across sunlit valley duels.",
        skyTopHex = Tuning.SKY_TOP_HEX,
        skyBottomHex = Tuning.SKY_BOTTOM_HEX,
        accentHex = 0x4E8E5A,
    ),
    WINDY_RIDGE(
        chapterNumber = 2,
        id = "ch2",
        displayName = "Windy Ridge",
        subtitle = "Ridge winds bend high-arc Mortars while Cannons cut flat.",
        skyTopHex = 0xCFE2F3,
        skyBottomHex = 0x9FC2DC,
        accentHex = 0x3B82A6,
    ),
    BRASS_FOUNDRY(
        chapterNumber = 3,
        id = "ch3",
        displayName = "Brass Foundry",
        subtitle = "Fortified rival citadels and early Overdrive firestorms.",
        skyTopHex = 0xEFE1C8,
        skyBottomHex = 0xD9B589,
        accentHex = 0xC86B2B,
    ),
}

/**
 * Handcrafted pre-built fort bay used by Campaign stage definitions.
 */
data class PresetSlot(
    val slotIndex: Int,
    val moduleType: ModuleType,
    val tier: Int = 1,
    val initialReloadSeconds: Float? = null,
    val targetIndex: Int = TargetIndices.CORE_REACTOR,
) {
    init {
        require(slotIndex in TargetIndices.FIRST_SLOT..TargetIndices.LAST_SLOT) {
            "PresetSlot slotIndex ($slotIndex) must be in 0..${TargetIndices.LAST_SLOT}"
        }
        require(tier in 1..2) {
            "PresetSlot tier ($tier) must be 1 or 2"
        }
        require(TargetIndices.isValid(targetIndex)) {
            "PresetSlot targetIndex ($targetIndex) is invalid"
        }
    }
}

enum class SimSpeed(val multiplier: Float, val shortLabel: String) {
    PAUSED(0f, "||"),
    NORMAL_1X(1f, "1x"),
    FAST_2X(2f, "2x"),
}

enum class CommanderId(val tier: Int, val displayName: String) {
    CADET(1, "Cadet"),
    SHELL_RUSHER(2, "Shell Rusher"),
    IRON_TURTLE(3, "Iron Turtle"),
    FLAK_ACE(4, "Flak Ace"),
    ECO_BARON(5, "Eco Baron"),
    GRAND_MARSHAL(6, "Grand Marshal"),
}

enum class ModuleType(
    val displayName: String,
    val shortLabel: String,
    val munitionsCost: Int,
    val powerCost: Int,
    val baseHp: Float,
    val buildTimeSeconds: Float,
    val isWeapon: Boolean,
    val isHighArc: Boolean,
) {
    LIGHT_MORTAR(
        displayName = "Light Mortar",
        shortLabel = "MORTAR",
        munitionsCost = Tuning.MORTAR_COST,
        powerCost = Tuning.MORTAR_POWER_COST,
        baseHp = Tuning.MORTAR_HP,
        buildTimeSeconds = Tuning.BUILD_TIME_STANDARD,
        isWeapon = true,
        isHighArc = true,
    ),
    DIRECT_CANNON(
        displayName = "Direct Cannon",
        shortLabel = "CANNON",
        munitionsCost = Tuning.CANNON_COST,
        powerCost = Tuning.CANNON_POWER_COST,
        baseHp = Tuning.CANNON_HP,
        buildTimeSeconds = Tuning.BUILD_TIME_STANDARD,
        isWeapon = true,
        isHighArc = false,
    ),
    FLAK_TURRET(
        displayName = "Flak Turret",
        shortLabel = "FLAK",
        munitionsCost = Tuning.FLAK_COST,
        powerCost = Tuning.FLAK_POWER_COST,
        baseHp = Tuning.FLAK_HP,
        buildTimeSeconds = Tuning.BUILD_TIME_STANDARD,
        isWeapon = false,
        isHighArc = false,
    ),
    SHIELD_DOME(
        displayName = "Shield Dome",
        shortLabel = "SHIELD",
        munitionsCost = Tuning.SHIELD_COST,
        powerCost = Tuning.SHIELD_POWER_COST,
        baseHp = Tuning.SHIELD_HP,
        buildTimeSeconds = Tuning.BUILD_TIME_HEAVY,
        isWeapon = false,
        isHighArc = false,
    ),
    REPAIR_BAY(
        displayName = "Repair Bay",
        shortLabel = "REPAIR",
        munitionsCost = Tuning.REPAIR_COST,
        powerCost = Tuning.REPAIR_POWER_COST,
        baseHp = Tuning.REPAIR_HP,
        buildTimeSeconds = Tuning.BUILD_TIME_STANDARD,
        isWeapon = false,
        isHighArc = false,
    ),
    SUPPLY_DYNAMO(
        displayName = "Supply Dynamo",
        shortLabel = "DYNAMO",
        munitionsCost = Tuning.DYNAMO_COST,
        powerCost = Tuning.DYNAMO_POWER_COST,
        baseHp = Tuning.DYNAMO_HP,
        buildTimeSeconds = Tuning.BUILD_TIME_STANDARD,
        isWeapon = false,
        isHighArc = false,
    ),
    ;

    fun upgradeMunitionsCost(): Int = (munitionsCost * Tuning.UPGRADE_COST_MULTIPLIER).roundToInt()

    fun upgradePowerCost(): Int = (powerCost * Tuning.UPGRADE_COST_MULTIPLIER).roundToInt()
}

enum class SlotState {
    EMPTY,
    BUILDING,
    READY,
    DESTROYED,
}

enum class ProjectileKind {
    MORTAR,
    CANNON,
}

/**
 * Target index constants: `-1` represents the fixed Core Reactor, `0..5` represent fort slots.
 */
object TargetIndices {
    const val CORE_REACTOR = -1
    const val FIRST_SLOT = 0
    const val LAST_SLOT = Tuning.SLOTS_PER_FORT - 1

    fun isValid(index: Int): Boolean = index == CORE_REACTOR || index in FIRST_SLOT..LAST_SLOT
}

/**
 * Static terraced fort geometry for a single slot on the 960x540 virtual battlefield.
 *
 * Terraced 3-2-1 silhouette:
 * - Deck 0 (bottom): Slot 0 (Rear-Low), Slot 1 (Mid-Low), Slot 2 (Front-Low)
 * - Deck 1 (middle): Slot 3 (Rear-Mid), Slot 4 (Front-Mid)
 * - Deck 2 (top):    Slot 5 (Top-Watch)
 */
data class SlotPlacement(
    val slotIndex: Int,
    val deckRow: Int,
    val depthCol: Int, // 0 = rear (closest to Core), 1 = mid, 2 = front (valley-facing)
    val x: Float,
    val y: Float,
    val width: Float = Tuning.SLOT_WIDTH,
    val height: Float = Tuning.SLOT_HEIGHT,
    val facingRight: Boolean,
) {
    val centerX: Float get() = x + width * 0.5f
    val centerY: Float get() = y + height * 0.5f
    val muzzleX: Float get() = if (facingRight) x + width - 6f else x + 6f
    val muzzleY: Float get() = y + height * 0.68f
}

object FortLayout {
    private val slotSpecs = arrayOf(
        // (deckRow, depthCol)
        0 to 0, // Slot 0: Rear-Low (starter Supply Dynamo)
        0 to 1, // Slot 1: Mid-Low
        0 to 2, // Slot 2: Front-Low (starter Light Mortar)
        1 to 0, // Slot 3: Rear-Mid
        1 to 1, // Slot 4: Front-Mid
        2 to 0, // Slot 5: Top-Watch
    )

    fun placementsFor(side: Side): List<SlotPlacement> {
        val facingRight = side == Side.PLAYER
        val stepX = Tuning.SLOT_WIDTH + Tuning.SLOT_GAP
        val stepY = Tuning.SLOT_HEIGHT + Tuning.SLOT_GAP

        return List(Tuning.SLOTS_PER_FORT) { index ->
            val (row, col) = slotSpecs[index]
            val x = if (facingRight) {
                Tuning.PLAYER_SLOTS_ORIGIN_X + col * stepX
            } else {
                // Mirror across virtual width: col 2 is valley-facing front, col 0 is rear near Core
                Tuning.RIVAL_SLOTS_FRONT_X + (2 - col) * stepX
            }
            val y = Tuning.FORT_BASE_Y + row * stepY
            SlotPlacement(
                slotIndex = index,
                deckRow = row,
                depthCol = col,
                x = x,
                y = y,
                facingRight = facingRight,
            )
        }
    }

    fun corePlacementFor(side: Side, coreHp: Float = Tuning.CORE_REACTOR_HP): CoreReactorState {
        val x = if (side == Side.PLAYER) Tuning.PLAYER_CORE_X else Tuning.RIVAL_CORE_X
        return CoreReactorState(
            x = x,
            y = Tuning.FORT_BASE_Y,
            width = Tuning.CORE_WIDTH,
            height = Tuning.CORE_HEIGHT,
            hp = coreHp,
            maxHp = coreHp,
        )
    }

    fun shieldXFor(side: Side): Float =
        if (side == Side.PLAYER) Tuning.PLAYER_SHIELD_X else Tuning.RIVAL_SHIELD_X
}

data class CoreReactorState(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    var hp: Float,
    val maxHp: Float,
    var flashTimer: Float = 0f,
) {
    val centerX: Float get() = x + width * 0.5f
    val centerY: Float get() = y + height * 0.5f
    val hpRatio: Float get() = (hp / maxHp).coerceIn(0f, 1f)
    val isDestroyed: Boolean get() = hp <= 0f
}

data class FortSlot(
    val index: Int,
    val placement: SlotPlacement,
    var state: SlotState = SlotState.EMPTY,
    var moduleType: ModuleType? = null,
    var tier: Int = 1,
    var hp: Float = 0f,
    var maxHp: Float = 0f,
    var buildRemaining: Float = 0f,
    var buildDuration: Float = 0f,
    var upgrading: Boolean = false,
    var upgradeRemaining: Float = 0f,
    var reloadTimer: Float = 0f,
    var targetIndex: Int = TargetIndices.CORE_REACTOR,
    var holdingForSalvo: Boolean = false,
    var flakCooldown: Float = 0f,
    var recoilTimer: Float = 0f,
    var flashTimer: Float = 0f,
) {
    val isReady: Boolean get() = state == SlotState.READY && moduleType != null
    val isOperationalWeapon: Boolean get() = isReady && moduleType?.isWeapon == true
    val isAliveStructure: Boolean get() = (state == SlotState.READY || state == SlotState.BUILDING) && hp > 0f
    val hpRatio: Float get() = if (maxHp > 0f) (hp / maxHp).coerceIn(0f, 1f) else 0f
    val buildProgress: Float
        get() = when (state) {
            SlotState.READY -> 1f
            SlotState.BUILDING -> if (buildDuration > 0f) (1f - buildRemaining / buildDuration).coerceIn(0f, 1f) else 1f
            else -> 0f
        }
    val upgradeProgress: Float
        get() = if (upgrading && Tuning.BUILD_TIME_UPGRADE > 0f) {
            (1f - upgradeRemaining / Tuning.BUILD_TIME_UPGRADE).coerceIn(0f, 1f)
        } else if (tier >= 2) {
            1f
        } else {
            0f
        }
    val tierOutputMultiplier: Float
        get() = if (tier >= 2) Tuning.UPGRADE_OUTPUT_MULTIPLIER else 1f
}

data class FortState(
    val side: Side,
    val core: CoreReactorState,
    val slots: List<FortSlot>,
    var munitions: Float = Tuning.STARTING_MUNITIONS,
    var power: Float = Tuning.STARTING_POWER,
    var shieldBarrierHp: Float = 0f,
    var shieldBarrierMaxHp: Float = 0f,
    var salvoSyncHoldTimer: Float = 0f,
    var salvoSyncCooldown: Float = 0f,
    var emergencyPatchCooldown: Float = 0f,
    var repairPrioritySlot: Int? = null,
    // Fair telemetry counters (verified by unit tests)
    var totalMunitionsEarned: Float = Tuning.STARTING_MUNITIONS,
    var totalPowerEarned: Float = Tuning.STARTING_POWER,
    var totalMunitionsSpent: Float = 0f,
    var totalPowerSpent: Float = 0f,
    var shotsFired: Int = 0,
    var shellsInterceptedByUs: Int = 0,
    var cannonHitsBlockedByShield: Int = 0,
    var splashDamageBlockedByShield: Float = 0f,
    var damageDealtToEnemy: Float = 0f,
    var salvoSyncUses: Int = 0,
    var emergencyPatchUses: Int = 0,
) {
    val shieldX: Float get() = FortLayout.shieldXFor(side)

    fun countReady(type: ModuleType): Int {
        var count = 0
        for (i in 0 until slots.size) {
            val s = slots[i]
            if (s.isReady && s.moduleType == type) count++
        }
        return count
    }

    fun countPlannedOrReady(type: ModuleType): Int {
        var count = 0
        for (i in 0 until slots.size) {
            val s = slots[i]
            if ((s.state == SlotState.READY || s.state == SlotState.BUILDING) && s.moduleType == type) count++
        }
        return count
    }

    fun readyWeaponCount(): Int {
        var count = 0
        for (i in 0 until slots.size) {
            if (slots[i].isOperationalWeapon) count++
        }
        return count
    }

    fun hasActiveShieldBarrier(): Boolean = shieldBarrierHp > 0f && countReady(ModuleType.SHIELD_DOME) > 0

    fun dynamoBonusMultiplier(): Float {
        var bonus = 0f
        for (i in 0 until slots.size) {
            val slot = slots[i]
            if (slot.isReady && slot.moduleType == ModuleType.SUPPLY_DYNAMO) {
                bonus += Tuning.DYNAMO_INCOME_BONUS * slot.tierOutputMultiplier
            }
        }
        return 1f + bonus
    }

    fun munitionsPerSec(overdriveActive: Boolean): Float {
        val overdrive = if (overdriveActive) Tuning.OVERDRIVE_INCOME_MULTIPLIER else 1f
        return Tuning.BASE_MUNITIONS_PER_SEC * dynamoBonusMultiplier() * overdrive
    }

    fun powerPerSec(overdriveActive: Boolean): Float {
        val overdrive = if (overdriveActive) Tuning.OVERDRIVE_INCOME_MULTIPLIER else 1f
        return Tuning.BASE_POWER_PER_SEC * dynamoBonusMultiplier() * overdrive
    }

    fun targetX(targetIndex: Int): Float {
        if (targetIndex == TargetIndices.CORE_REACTOR || targetIndex !in slots.indices) {
            return core.centerX
        }
        return slots[targetIndex].placement.centerX
    }

    fun targetY(targetIndex: Int): Float {
        if (targetIndex == TargetIndices.CORE_REACTOR || targetIndex !in slots.indices) {
            return core.centerY
        }
        return slots[targetIndex].placement.centerY
    }

    fun targetPoint(targetIndex: Int): Pair<Float, Float> = targetX(targetIndex) to targetY(targetIndex)
}

class ProjectileState(
    var id: Int,
    var owner: Side,
    var sourceSlotIndex: Int,
    var targetIndex: Int,
    var kind: ProjectileKind,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var damage: Float,
    var splashDamage: Float,
    var highArc: Boolean,
    var bypassesFrontShield: Boolean,
    var targetX: Float,
    var targetY: Float,
    var expectedFlightTime: Float,
    var age: Float = 0f,
    var active: Boolean = true,
) {
    fun reset(
        id: Int,
        owner: Side,
        sourceSlotIndex: Int,
        targetIndex: Int,
        kind: ProjectileKind,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        damage: Float,
        splashDamage: Float,
        highArc: Boolean,
        bypassesFrontShield: Boolean,
        targetX: Float,
        targetY: Float,
        expectedFlightTime: Float,
    ) {
        this.id = id
        this.owner = owner
        this.sourceSlotIndex = sourceSlotIndex
        this.targetIndex = targetIndex
        this.kind = kind
        this.x = x
        this.y = y
        this.vx = vx
        this.vy = vy
        this.damage = damage
        this.splashDamage = splashDamage
        this.highArc = highArc
        this.bypassesFrontShield = bypassesFrontShield
        this.targetX = targetX
        this.targetY = targetY
        this.expectedFlightTime = expectedFlightTime
        this.age = 0f
        this.active = true
    }

    fun speedSq(): Float = vx * vx + vy * vy
}

/**
 * Decoupled audio events emitted by the pure-Kotlin simulation and consumed by the libGDX audio layer.
 */
enum class SimAudioEvent {
    MORTAR_FIRE,
    CANNON_FIRE,
    SHELL_IMPACT,
    SHIELD_BLOCK,
    SHIELD_BREAK,
    FLAK_INTERCEPT,
    MODULE_BUILD_START,
    MODULE_READY,
    MODULE_UPGRADE_READY,
    MODULE_DESTROYED,
    MODULE_SCRAPPED,
    SALVO_SYNC_CHARGE,
    SALVO_SYNC_FIRE,
    EMERGENCY_PATCH,
    OVERDRIVE_START,
    VICTORY,
    DEFEAT,
}

/**
 * Decoupled visual effect events emitted by the pure-Kotlin simulation for the zero-alloc renderer.
 */
sealed class VfxEvent {
    data class MuzzleFlash(val side: Side, val x: Float, val y: Float, val kind: ProjectileKind) : VfxEvent()
    data class ShellImpact(val x: Float, val y: Float, val radius: Float, val kind: ProjectileKind) : VfxEvent()
    data class FlakPuffball(val side: Side, val x: Float, val y: Float, val radius: Float) : VfxEvent()
    data class ShieldRipple(val side: Side, val x: Float, val y: Float, val broken: Boolean) : VfxEvent()
    data class RivetBurst(val side: Side, val x: Float, val y: Float, val isCore: Boolean) : VfxEvent()
    data class RepairSpark(val side: Side, val x: Float, val y: Float, val amount: Float) : VfxEvent()
    data class SalvoCharge(val side: Side) : VfxEvent()
    data class SalvoVolley(val side: Side, val count: Int) : VfxEvent()
    data class BuildComplete(val side: Side, val x: Float, val y: Float, val upgraded: Boolean) : VfxEvent()
    data class OverdrivePulse(val elapsedSeconds: Float) : VfxEvent()
}

data class BastionMatchState(
    var phase: GamePhase = GamePhase.TITLE,
    var simSpeed: SimSpeed = SimSpeed.NORMAL_1X,
    var matchMode: MatchMode = MatchMode.SKIRMISH,
    var campaignLevelCode: String? = null,
    var campaignLevelIndex: Int = -1,
    var chapterTheme: ChapterTheme = ChapterTheme.SUNLIT_MEADOW,
    var windForce: Float = 0f,
    var overdriveStartSeconds: Float = Tuning.OVERDRIVE_START_SECONDS,
    var parTimeSeconds: Int = (Tuning.OVERDRIVE_START_SECONDS + 30f).toInt(),
    var isBossStage: Boolean = false,
    var earnedStars: Int = 0,
    var playerUnlockedModules: Set<ModuleType> = ALL_MODULES,
    var rivalUnlockedModules: Set<ModuleType> = ALL_MODULES,
    var salvoSyncUnlocked: Boolean = true,
    var emergencyPatchUnlocked: Boolean = true,
    var tier2UpgradesUnlocked: Boolean = true,
    var rivalCommander: CommanderId = CommanderId.CADET,
    var playerAiCommander: CommanderId? = null,
    var elapsedSeconds: Float = 0f,
    var tickCount: Long = 0L,
    var overdriveActive: Boolean = false,
    var winner: Side? = null,
    var hitstopTimer: Float = 0f,
    var screenShake: Float = 0f,
    val playerFort: FortState,
    val rivalFort: FortState,
    val projectiles: MutableList<ProjectileState> = ArrayList(32),
    val audioEvents: MutableList<SimAudioEvent> = ArrayList(32),
    val audioEventSides: MutableList<Side> = ArrayList(32),
    val audioEventXs: FloatArray = FloatArray(AUDIO_EVENT_CAPACITY),
    var audioEventXCount: Int = 0,
    val vfxEvents: MutableList<VfxEvent> = ArrayList(32),
) {
    fun fortOf(side: Side): FortState = if (side == Side.PLAYER) playerFort else rivalFort

    fun unlockedModulesFor(side: Side): Set<ModuleType> =
        if (side == Side.PLAYER) playerUnlockedModules else rivalUnlockedModules

    fun emitAudio(event: SimAudioEvent, side: Side, worldX: Float) {
        audioEvents.add(event)
        audioEventSides.add(side)
        if (audioEventXCount < audioEventXs.size) {
            audioEventXs[audioEventXCount] = worldX
        }
        audioEventXCount++
    }

    fun clearAudioEvents() {
        audioEvents.clear()
        audioEventSides.clear()
        audioEventXCount = 0
    }

    companion object {
        const val AUDIO_EVENT_CAPACITY = 128
        val ALL_MODULES: Set<ModuleType> = ModuleType.entries.toSet()
    }
}

data class BastionSettings(
    val sfxEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val showTargetArcs: Boolean = true,
    val defaultSimSpeed: SimSpeed = SimSpeed.NORMAL_1X,
)

data class BastionSaveData(
    val unlockedCommanderIndex: Int = 0,
    val commanderStars: Map<CommanderId, Int> = emptyMap(),
    val bestWinSeconds: Map<CommanderId, Int> = emptyMap(),
    val totalMatchesPlayed: Int = 0,
    val totalWins: Int = 0,
    val settings: BastionSettings = BastionSettings(),
    val campaignUnlockedLevelIndex: Int = 0,
    val campaignStars: Map<String, Int> = emptyMap(),
    val campaignBestSeconds: Map<String, Int> = emptyMap(),
) {
    val totalCampaignStars: Int
        get() = campaignStars.values.sum()

    fun isCampaignLevelUnlocked(levelIndex: Int): Boolean =
        levelIndex in 0 until Tuning.CAMPAIGN_TOTAL_LEVELS && levelIndex <= campaignUnlockedLevelIndex

    fun isCampaignLevelUnlocked(levelCode: String): Boolean {
        val level = CampaignCatalog.findByCode(levelCode) ?: return false
        return isCampaignLevelUnlocked(level.levelIndex)
    }

    fun isChapterUnlocked(chapterNumber: Int): Boolean {
        if (chapterNumber !in 1..Tuning.CAMPAIGN_CHAPTER_COUNT) return false
        val firstLevelIndex = (chapterNumber - 1) * Tuning.CAMPAIGN_LEVELS_PER_CHAPTER
        return campaignUnlockedLevelIndex >= firstLevelIndex
    }

    fun chapterStars(chapter: ChapterTheme): Int =
        CampaignCatalog.levelsInChapter(chapter).sumOf { campaignStars[it.code] ?: 0 }
}
