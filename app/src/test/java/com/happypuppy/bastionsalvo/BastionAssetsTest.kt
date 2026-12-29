package com.happypuppy.bastionsalvo

import com.happypuppy.bastionsalvo.audio.BastionAudioController
import com.happypuppy.bastionsalvo.render.BastionSprites
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated asset pipeline QA guard for Bastion Salvo sprites, backdrop, animation strips,
 * and normalized 16-bit mono PCM WAV audio (`ASSET_PIPELINE.md`).
 */
class BastionAssetsTest {
    private val repoRoot: File by lazy {
        var dir: File = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        dir
    }

    private val assetsDir: File get() = File(repoRoot, "app/src/main/assets")

    @Test
    fun valleyBackdropIs1024x576() {
        val bg = ImageIO.read(File(assetsDir, "sprites/bg_valley_toybox.png"))
        assertEquals("bg_valley_toybox width", 1024, bg.width)
        assertEquals("bg_valley_toybox height", 576, bg.height)
    }

    @Test
    fun allExpectedSpritesExistWithZeroMagentaHalos() {
        val requiredSprites = listOf(
            "fort_frame_blue", "fort_frame_red",
            "core_reactor_blue", "core_reactor_red",
            "mod_mortar", "mod_cannon", "mod_flak", "mod_shield", "mod_repair", "mod_dynamo",
            "scaffold_timber", "scaffold_brass", "tier2_crown", "slot_rubble",
            "shell_mortar", "shell_cannon", "fx_flak_puff",
            "flag_blue", "flag_red", "crew_blue", "crew_red",
            "fx_rivet_spark",
        )
        for (name in requiredSprites) {
            val file = File(assetsDir, "sprites/$name.png")
            assertTrue("Missing sprite asset: ${file.path}", file.exists())
            val img = ImageIO.read(file)
            assertTrue("$name width > 0", img.width > 0)
            assertTrue("$name height > 0", img.height > 0)

            var residualMagenta = 0
            for (y in 0 until img.height) {
                for (x in 0 until img.width) {
                    val argb = img.getRGB(x, y)
                    val a = (argb ushr 24) and 0xFF
                    if (a <= 120) continue
                    val r = (argb ushr 16) and 0xFF
                    val g = (argb ushr 8) and 0xFF
                    val b = argb and 0xFF
                    if (r > 165 && b > 165 && g < minOf(r, b) * 0.60 && kotlin.math.abs(r - b) < 85) {
                        residualMagenta++
                    }
                }
            }
            assertEquals("$name must have zero residual magenta pixels", 0, residualMagenta)
        }

        // Verify 4-frame horizontal rivet/spark strip proportions
        val strip = ImageIO.read(File(assetsDir, "sprites/fx_rivet_spark.png"))
        assertEquals("fx_rivet_spark must be 4:1 strip", strip.height * BastionSprites.RIVET_SPARK_FRAME_COUNT, strip.width)
    }

    @Test
    fun allAudioFilesAre16BitMono22050HzPcmWav() {
        for (key in BastionAudioController.SfxKey.entries) {
            val file = File(assetsDir, key.path)
            assertTrue("Missing SFX asset: ${file.path}", file.exists())
            val stats = assertValidPcmWav(file, expectedChannels = 1, expectedRate = 22050, expectedBits = 16)
            assertTrue("${file.name} peak (${stats.peakAbs}) must stay below clipping (< 32700)", stats.peakAbs < 32700)
            assertTrue("${file.name} peak (${stats.peakAbs}) must be normalized (>= 20000)", stats.peakAbs >= 20000)
        }

        val music = File(assetsDir, BastionAudioController.SKIRMISH_MUSIC_PATH)
        assertTrue("Missing music loop asset: ${music.path}", music.exists())
        val musicStats = assertValidPcmWav(music, expectedChannels = 1, expectedRate = 22050, expectedBits = 16)
        assertTrue("skirmish_loop.wav must contain multi-second audio", music.length() > 200_000L)
        assertTrue("skirmish_loop.wav peak (${musicStats.peakAbs}) must leave mix headroom (<= 24000)", musicStats.peakAbs <= 24000)
        assertTrue("skirmish_loop.wav start sample must cross near zero for clickless looping", kotlin.math.abs(musicStats.firstSample) <= 32)
        assertTrue("skirmish_loop.wav end sample must cross near zero for clickless looping", kotlin.math.abs(musicStats.lastSample) <= 32)
    }

    @Test
    fun splashBrandingAndDaytimePolarityAreWired() {
        val colorsXml = File(repoRoot, "app/src/main/res/values/colors.xml").readText()
        assertTrue("Daytime splash sky color #DCEAF5 must be present", colorsXml.contains("#DCEAF5", ignoreCase = true))

        val stylesV31 = File(repoRoot, "app/src/main/res/values-v31/styles.xml").readText()
        assertTrue(
            "Android 12+ splash must reference @drawable/splash_branding_happy_puppy",
            stylesV31.contains("@drawable/splash_branding_happy_puppy"),
        )
        assertTrue(
            "Splash branding drawable must exist",
            File(repoRoot, "app/src/main/res/drawable-xxxhdpi/splash_branding_happy_puppy.webp").exists(),
        )
    }

    private data class WavSampleStats(val peakAbs: Int, val firstSample: Int, val lastSample: Int)

    private fun assertValidPcmWav(file: File, expectedChannels: Int, expectedRate: Int, expectedBits: Int): WavSampleStats {
        val bytes = file.readBytes()
        assertTrue("${file.name} too small for WAV header", bytes.size > 44)
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val riff = ByteArray(4)
            input.readFully(riff)
            assertEquals("${file.name} RIFF magic", "RIFF", String(riff, Charsets.US_ASCII))
            input.readInt() // chunk size
            val wave = ByteArray(4)
            input.readFully(wave)
            assertEquals("${file.name} WAVE magic", "WAVE", String(wave, Charsets.US_ASCII))

            // Read fmt subchunk (little-endian fields)
            val fmt = ByteArray(4)
            input.readFully(fmt)
            assertEquals("${file.name} fmt chunk", "fmt ", String(fmt, Charsets.US_ASCII))
            val fmtSize = readIntLE(input)
            assertTrue("${file.name} fmt size >= 16", fmtSize >= 16)
            val audioFormat = readShortLE(input)
            val channels = readShortLE(input)
            val sampleRate = readIntLE(input)
            readIntLE(input) // byteRate
            readShortLE(input) // blockAlign
            val bitsPerSample = readShortLE(input)

            assertEquals("${file.name} must be PCM format=1", 1, audioFormat)
            assertEquals("${file.name} channels", expectedChannels, channels)
            assertEquals("${file.name} sampleRate", expectedRate, sampleRate)
            assertEquals("${file.name} bitsPerSample", expectedBits, bitsPerSample)

            // Skip any extra fmt bytes and locate the PCM data subchunk
            val extraFmt = fmtSize - 16
            if (extraFmt > 0) input.skipBytes(extraFmt)
            val chunkId = ByteArray(4)
            var dataSize = 0
            while (input.available() >= 8) {
                input.readFully(chunkId)
                val size = readIntLE(input)
                if (String(chunkId, Charsets.US_ASCII) == "data") {
                    dataSize = size
                    break
                }
                if (size > 0) input.skipBytes(size)
            }
            assertTrue("${file.name} must contain non-empty PCM data chunk", dataSize >= 4)
            val sampleCount = minOf(dataSize, input.available()) / 2
            var peak = 0
            var first = 0
            var last = 0
            for (i in 0 until sampleCount) {
                val lo = input.readUnsignedByte()
                val hi = input.readUnsignedByte()
                val sample = ((hi shl 8) or lo).toShort().toInt()
                if (i == 0) first = sample
                last = sample
                val absVal = kotlin.math.abs(sample)
                if (absVal > peak) peak = absVal
            }
            return WavSampleStats(peak, first, last)
        }
    }

    private fun readShortLE(input: DataInputStream): Int {
        val b0 = input.readUnsignedByte()
        val b1 = input.readUnsignedByte()
        return b0 or (b1 shl 8)
    }

    private fun readIntLE(input: DataInputStream): Int {
        val b0 = input.readUnsignedByte()
        val b1 = input.readUnsignedByte()
        val b2 = input.readUnsignedByte()
        val b3 = input.readUnsignedByte()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
}
