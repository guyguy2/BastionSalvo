package com.happypuppy.bastionsalvo.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.happypuppy.bastionsalvo.sim.ModuleType
import com.happypuppy.bastionsalvo.sim.ProjectileKind
import com.happypuppy.bastionsalvo.sim.Side

/**
 * Centralized sprite, backdrop, and animation-strip holder for Bastion Salvo.
 *
 * Uses `TextureFilter.Linear` for downscaled 16-bit Toy-Box Brass & Timber sprites and guarantees
 * complete GPU disposal in [dispose]. Zero allocations on lookup methods called from `render()`.
 */
class BastionSprites {
    private val textures = ArrayList<Texture>(28)
    private var disposed = false

    val backdropValley: Texture = loadSprite("bg_valley_toybox")

    val fortFrameBlue: Texture = loadSprite("fort_frame_blue")
    val fortFrameRed: Texture = loadSprite("fort_frame_red")
    val coreReactorBlue: Texture = loadSprite("core_reactor_blue")
    val coreReactorRed: Texture = loadSprite("core_reactor_red")

    val modMortar: Texture = loadSprite("mod_mortar")
    val modCannon: Texture = loadSprite("mod_cannon")
    val modFlak: Texture = loadSprite("mod_flak")
    val modShield: Texture = loadSprite("mod_shield")
    val modRepair: Texture = loadSprite("mod_repair")
    val modDynamo: Texture = loadSprite("mod_dynamo")

    val scaffoldTimber: Texture = loadSprite("scaffold_timber")
    val scaffoldBrass: Texture = loadSprite("scaffold_brass")
    val tier2Crown: Texture = loadSprite("tier2_crown")
    val slotRubble: Texture = loadSprite("slot_rubble")

    val shellMortar: Texture = loadSprite("shell_mortar")
    val shellCannon: Texture = loadSprite("shell_cannon")
    val fxFlakPuff: Texture = loadSprite("fx_flak_puff")

    val flagBlue: Texture = loadSprite("flag_blue")
    val flagRed: Texture = loadSprite("flag_red")
    val crewBlue: Texture? = loadOptionalSprite("crew_blue")
    val crewRed: Texture? = loadOptionalSprite("crew_red")
    val happyPuppyLogo: Texture? = loadOptionalAsset("images/happy_puppy_logo.png")

    val fxRivetSparkStrip: Texture = loadSprite("fx_rivet_spark")
    val rivetSparkFrames: Array<TextureRegion> = run {
        val frameCount = RIVET_SPARK_FRAME_COUNT
        val fw = fxRivetSparkStrip.width / frameCount
        val fh = fxRivetSparkStrip.height
        Array(frameCount) { idx ->
            TextureRegion(fxRivetSparkStrip, idx * fw, 0, fw, fh)
        }
    }

    fun fortFrameFor(side: Side): Texture =
        if (side == Side.PLAYER) fortFrameBlue else fortFrameRed

    fun coreReactorFor(side: Side): Texture =
        if (side == Side.PLAYER) coreReactorBlue else coreReactorRed

    fun flagFor(side: Side): Texture =
        if (side == Side.PLAYER) flagBlue else flagRed

    fun crewFor(side: Side): Texture? =
        if (side == Side.PLAYER) crewBlue else crewRed

    fun moduleTexture(type: ModuleType): Texture = when (type) {
        ModuleType.LIGHT_MORTAR -> modMortar
        ModuleType.DIRECT_CANNON -> modCannon
        ModuleType.FLAK_TURRET -> modFlak
        ModuleType.SHIELD_DOME -> modShield
        ModuleType.REPAIR_BAY -> modRepair
        ModuleType.SUPPLY_DYNAMO -> modDynamo
    }

    fun shellTexture(kind: ProjectileKind): Texture =
        if (kind == ProjectileKind.MORTAR) shellMortar else shellCannon

    private fun loadSprite(key: String): Texture {
        val tex = Texture(Gdx.files.internal("sprites/$key.png")).apply {
            setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        }
        textures.add(tex)
        return tex
    }

    private fun loadOptionalSprite(key: String): Texture? =
        loadOptionalAsset("sprites/$key.png")

    private fun loadOptionalAsset(path: String): Texture? {
        val file = Gdx.files.internal(path)
        if (!file.exists()) return null
        val tex = Texture(file).apply {
            setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        }
        textures.add(tex)
        return tex
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        for (i in textures.indices) {
            textures[i].dispose()
        }
        textures.clear()
    }

    companion object {
        const val RIVET_SPARK_FRAME_COUNT = 4
    }
}
