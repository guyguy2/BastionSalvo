package com.happypuppy.bastionsalvo.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.math.MathUtils
import com.happypuppy.bastionsalvo.HapticDriver
import com.happypuppy.bastionsalvo.HapticKind
import com.happypuppy.bastionsalvo.NoOpHapticDriver
import com.happypuppy.bastionsalvo.sim.BastionSettings
import com.happypuppy.bastionsalvo.sim.GamePhase
import com.happypuppy.bastionsalvo.sim.SimAudioEvent
import com.happypuppy.bastionsalvo.sim.Tuning

/**
 * Cooldown-throttled cartoon-brass audio controller for Bastion Salvo.
 *
 * Uses peak-normalized 16-bit mono PCM `.wav` assets (`22050 Hz`), zero-allocation array lookups
 * on the hot frame path, subtle organic pitch variation, stereo world-X panning, dynamic music
 * ducking on heavy impacts, clean loop/music stop on pause/background, and guaranteed `dispose()`.
 */
class BastionAudioController(
    private val hapticDriver: HapticDriver = NoOpHapticDriver,
) {
    enum class SfxKey(val path: String, val defaultCooldownNs: Long = DEFAULT_SFX_COOLDOWN_NS) {
        MORTAR_THUMP("sfx/mortar_thump.wav", 65_000_000L),
        CANNON_SNAP("sfx/cannon_snap.wav", 55_000_000L),
        SHELL_IMPACT("sfx/shell_impact.wav", 60_000_000L),
        FLAK_POP("sfx/flak_pop.wav", 60_000_000L),
        SHIELD_PING("sfx/shield_ping.wav", 70_000_000L),
        SHIELD_BREAK("sfx/shield_break.wav", 120_000_000L),
        BUILD_HAMMER("sfx/build_hammer.wav", 70_000_000L),
        MODULE_READY("sfx/module_ready.wav", 80_000_000L),
        UPGRADE_READY("sfx/upgrade_ready.wav", 120_000_000L),
        REPAIR_RATCHET("sfx/repair_ratchet.wav", 140_000_000L),
        SALVO_HORN("sfx/salvo_horn.wav", 250_000_000L),
        SALVO_VOLLEY("sfx/salvo_volley.wav", 200_000_000L),
        CORE_BREACH("sfx/core_breach.wav", 160_000_000L),
        MODULE_SCRAP("sfx/module_scrap.wav", 70_000_000L),
        OVERDRIVE_HORN("sfx/overdrive_horn.wav", 500_000_000L),
        VICTORY_FANFARE("sfx/victory_fanfare.wav", 500_000_000L),
        DEFEAT_THUD("sfx/defeat_thud.wav", 500_000_000L),
        UI_CLICK("sfx/ui_click.wav", 45_000_000L),
    }

    var sfxEnabled: Boolean = true
        private set
    var musicEnabled: Boolean = true
        private set
    var hapticsEnabled: Boolean = true
        private set

    private val sounds = arrayOfNulls<Sound>(SfxKey.entries.size)
    private val lastPlayTimeNs = LongArray(SfxKey.entries.size)
    private var skirmishMusic: Music? = null
    private var musicDuckFactor: Float = 1.0f
    private var musicPausedForLifecycle: Boolean = false
    private var disposed: Boolean = false

    init {
        for (key in SfxKey.entries) {
            val file = Gdx.files.internal(key.path)
            if (file.exists()) {
                sounds[key.ordinal] = Gdx.audio.newSound(file)
            }
        }
        val musicFile = Gdx.files.internal(SKIRMISH_MUSIC_PATH)
        if (musicFile.exists()) {
            skirmishMusic = Gdx.audio.newMusic(musicFile).apply {
                isLooping = true
                volume = BASE_MUSIC_VOLUME
            }
        }
    }

    fun applySettings(settings: BastionSettings) {
        sfxEnabled = settings.sfxEnabled
        musicEnabled = settings.musicEnabled
        hapticsEnabled = settings.hapticsEnabled
        if (!musicEnabled) {
            stopMusic()
        }
    }

    fun playUiClick() {
        playSfx(SfxKey.UI_CLICK, volume = 0.72f, pan = 0f, pitchJitter = 0.03f)
        triggerHaptic(HapticKind.UI_TAP)
    }

    fun playRepairRatchet(worldX: Float = Tuning.VIRTUAL_WIDTH * 0.5f) {
        playSfx(SfxKey.REPAIR_RATCHET, volume = 0.65f, pan = worldXToPan(worldX), pitchJitter = 0.05f)
    }

    /**
     * Advances music playback and ducking recovery without allocating.
     */
    fun updateMusic(phase: GamePhase, dt: Float) {
        if (disposed) return
        if (!musicEnabled || musicPausedForLifecycle) {
            pauseMusicIfPlaying()
            return
        }

        if (musicDuckFactor < 1.0f) {
            musicDuckFactor = (musicDuckFactor + dt * DUCK_RECOVERY_PER_SEC).coerceAtMost(1.0f)
        }

        val music = skirmishMusic ?: return
        when (phase) {
            GamePhase.PLAYING -> {
                music.volume = BASE_MUSIC_VOLUME * musicDuckFactor
                if (!music.isPlaying) {
                    music.play()
                }
            }
            GamePhase.TITLE, GamePhase.RIVAL_SELECT -> {
                music.volume = MENU_MUSIC_VOLUME * musicDuckFactor
                if (!music.isPlaying) {
                    music.play()
                }
            }
            GamePhase.PAUSED -> {
                if (music.isPlaying) {
                    music.pause()
                }
            }
            GamePhase.VICTORY, GamePhase.DEFEAT -> {
                if (music.isPlaying) {
                    music.stop()
                }
            }
        }
    }

    /**
     * Consumes a batch of simulation audio events with zero allocations.
     */
    fun onEvents(events: List<SimAudioEvent>, lastEventWorldX: Float = Tuning.VIRTUAL_WIDTH * 0.5f) {
        if (disposed) return
        val count = events.size
        for (i in 0 until count) {
            handleEvent(events[i], lastEventWorldX)
        }
    }

    fun handleEvent(event: SimAudioEvent, worldX: Float = Tuning.VIRTUAL_WIDTH * 0.5f) {
        if (disposed) return
        val pan = worldXToPan(worldX)
        when (event) {
            SimAudioEvent.MORTAR_FIRE -> {
                playSfx(SfxKey.MORTAR_THUMP, volume = 0.90f, pan = pan, pitchJitter = 0.06f)
                triggerHaptic(HapticKind.CANNON_FIRE)
            }
            SimAudioEvent.CANNON_FIRE -> {
                playSfx(SfxKey.CANNON_SNAP, volume = 0.88f, pan = pan, pitchJitter = 0.05f)
                triggerHaptic(HapticKind.CANNON_FIRE)
            }
            SimAudioEvent.SHELL_IMPACT -> {
                playSfx(SfxKey.SHELL_IMPACT, volume = 0.92f, pan = pan, pitchJitter = 0.07f)
            }
            SimAudioEvent.SHIELD_BLOCK -> {
                playSfx(SfxKey.SHIELD_PING, volume = 0.84f, pan = pan, pitchJitter = 0.06f)
            }
            SimAudioEvent.SHIELD_BREAK -> {
                playSfx(SfxKey.SHIELD_BREAK, volume = 0.95f, pan = pan, pitchJitter = 0.04f)
                duckMusic(0.55f)
            }
            SimAudioEvent.FLAK_INTERCEPT -> {
                playSfx(SfxKey.FLAK_POP, volume = 0.86f, pan = pan, pitchJitter = 0.08f)
                triggerHaptic(HapticKind.FLAK_INTERCEPT)
            }
            SimAudioEvent.MODULE_BUILD_START -> {
                playSfx(SfxKey.BUILD_HAMMER, volume = 0.84f, pan = pan, pitchJitter = 0.05f)
            }
            SimAudioEvent.MODULE_READY -> {
                playSfx(SfxKey.MODULE_READY, volume = 0.82f, pan = pan, pitchJitter = 0.03f)
                triggerHaptic(HapticKind.BUILD_COMPLETE)
            }
            SimAudioEvent.MODULE_UPGRADE_READY -> {
                playSfx(SfxKey.UPGRADE_READY, volume = 0.90f, pan = pan, pitchJitter = 0.02f)
                triggerHaptic(HapticKind.BUILD_COMPLETE)
            }
            SimAudioEvent.MODULE_DESTROYED -> {
                playSfx(SfxKey.CORE_BREACH, volume = 0.96f, pan = pan, pitchJitter = 0.05f)
                duckMusic(0.45f)
            }
            SimAudioEvent.MODULE_SCRAPPED -> {
                playSfx(SfxKey.MODULE_SCRAP, volume = 0.78f, pan = pan, pitchJitter = 0.04f)
            }
            SimAudioEvent.SALVO_SYNC_CHARGE -> {
                playSfx(SfxKey.SALVO_HORN, volume = 0.90f, pan = 0f, pitchJitter = 0.02f)
                duckMusic(0.55f)
                triggerHaptic(HapticKind.SALVO_SYNC)
            }
            SimAudioEvent.SALVO_SYNC_FIRE -> {
                playSfx(SfxKey.SALVO_VOLLEY, volume = 0.96f, pan = 0f, pitchJitter = 0.04f)
                duckMusic(0.45f)
            }
            SimAudioEvent.EMERGENCY_PATCH -> {
                playSfx(SfxKey.REPAIR_RATCHET, volume = 0.88f, pan = pan, pitchJitter = 0.04f)
            }
            SimAudioEvent.OVERDRIVE_START -> {
                playSfx(SfxKey.OVERDRIVE_HORN, volume = 0.92f, pan = 0f, pitchJitter = 0f)
                duckMusic(0.48f)
            }
            SimAudioEvent.VICTORY -> {
                stopMusic()
                playSfx(SfxKey.VICTORY_FANFARE, volume = 0.92f, pan = 0f, pitchJitter = 0f)
                triggerHaptic(HapticKind.MATCH_OVER)
            }
            SimAudioEvent.DEFEAT -> {
                stopMusic()
                playSfx(SfxKey.DEFEAT_THUD, volume = 0.88f, pan = 0f, pitchJitter = 0f)
                triggerHaptic(HapticKind.MATCH_OVER)
            }
        }
    }

    /**
     * Call from `ApplicationAdapter.pause()` when app goes to background or loses focus.
     */
    fun onPause() {
        musicPausedForLifecycle = true
        stopAllSounds()
        pauseMusicIfPlaying()
    }

    /**
     * Call from `ApplicationAdapter.resume()` when app returns to foreground.
     */
    fun onResume() {
        musicPausedForLifecycle = false
    }

    fun stopAllSounds() {
        for (i in sounds.indices) {
            sounds[i]?.stop()
        }
    }

    fun stopMusic() {
        skirmishMusic?.let { m ->
            if (m.isPlaying) {
                m.stop()
            }
        }
    }

    private fun pauseMusicIfPlaying() {
        skirmishMusic?.let { m ->
            if (m.isPlaying) {
                m.pause()
            }
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        stopAllSounds()
        stopMusic()
        for (i in sounds.indices) {
            sounds[i]?.dispose()
            sounds[i] = null
        }
        skirmishMusic?.dispose()
        skirmishMusic = null
    }

    private fun playSfx(key: SfxKey, volume: Float, pan: Float, pitchJitter: Float) {
        if (!sfxEnabled || disposed) return
        val idx = key.ordinal
        val sound = sounds[idx] ?: return
        val now = System.nanoTime()
        if (now - lastPlayTimeNs[idx] < key.defaultCooldownNs) return
        lastPlayTimeNs[idx] = now
        val pitch = if (pitchJitter > 0f) MathUtils.random(1f - pitchJitter, 1f + pitchJitter) else 1f
        sound.play(volume, pitch, pan)
    }

    private fun duckMusic(factor: Float) {
        if (factor < musicDuckFactor) {
            musicDuckFactor = factor
            skirmishMusic?.let { m ->
                if (m.isPlaying) {
                    m.volume = BASE_MUSIC_VOLUME * musicDuckFactor
                }
            }
        }
    }

    private fun worldXToPan(worldX: Float): Float =
        ((worldX / Tuning.VIRTUAL_WIDTH) * 2f - 1f).coerceIn(-0.65f, 0.65f)

    private fun triggerHaptic(kind: HapticKind) {
        if (hapticsEnabled) {
            hapticDriver.trigger(kind)
        }
    }

    companion object {
        const val SKIRMISH_MUSIC_PATH = "music/skirmish_loop.wav"
        private const val BASE_MUSIC_VOLUME = 0.38f
        private const val MENU_MUSIC_VOLUME = 0.24f
        private const val DUCK_RECOVERY_PER_SEC = 0.85f
        private const val DEFAULT_SFX_COOLDOWN_NS = 55_000_000L
    }
}
