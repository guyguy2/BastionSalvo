package com.happypuppy.bastionsalvo.sim

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BastionSaveCodecTest {

    @Test
    fun encodeAndDecodeRoundTripsAllProgressionAndSettings() {
        val original = BastionSaveData(
            unlockedCommanderIndex = 4,
            commanderStars = mapOf(
                CommanderId.CADET to 3,
                CommanderId.SHELL_RUSHER to 2,
                CommanderId.IRON_TURTLE to 3,
                CommanderId.FLAK_ACE to 1,
            ),
            bestWinSeconds = mapOf(
                CommanderId.CADET to 162,
                CommanderId.SHELL_RUSHER to 188,
            ),
            totalMatchesPlayed = 14,
            totalWins = 10,
            settings = BastionSettings(
                sfxEnabled = false,
                musicEnabled = true,
                hapticsEnabled = false,
                reducedMotion = true,
                showTargetArcs = false,
                defaultSimSpeed = SimSpeed.FAST_2X,
            ),
        )

        val encoded = BastionSaveCodec.encode(original)
        assertTrue("Encoded save must include BSALVO1 magic header", encoded.startsWith("BSALVO1\n"))
        assertTrue("Encoded save must include FNV-1a crc line", encoded.contains("\ncrc="))

        val strictDecoded = BastionSaveCodec.decodeOrNull(encoded, requireValidChecksum = true)
        assertEquals(original, strictDecoded)
        assertEquals(original, BastionSaveCodec.decode(encoded))
    }

    @Test
    fun decodeHandlesNullCorruptedAndOutOfRangePayloadsSafely() {
        assertEquals(BastionSaveData(), BastionSaveCodec.decode(null))
        assertEquals(BastionSaveData(), BastionSaveCodec.decode(""))
        assertEquals(BastionSaveData(), BastionSaveCodec.decode("GARBAGE_HEADER\nunlocked=3"))

        val tampered = BastionSaveCodec.encode(BastionSaveData(unlockedCommanderIndex = 2))
            .replace("unlocked=2", "unlocked=999")
        assertNull("Strict checksum decode must reject tampered payload", BastionSaveCodec.decodeOrNull(tampered, true))

        // Lenient decode clamps out-of-range values safely
        val lenient = BastionSaveCodec.decode(tampered)
        assertEquals(CommanderId.entries.size - 1, lenient.unlockedCommanderIndex)

        val malformed = """
            BSALVO1
            unlocked=not_a_number
            matches=-5
            wins=12
            stars=CADET:99,UNKNOWN_CMD:3,SHELL_RUSHER:2
            sfx=maybe
            defaultSpeed=PAUSED
            crc=deadbeef
        """.trimIndent()
        val recovered = BastionSaveCodec.decode(malformed)
        assertEquals(0, recovered.unlockedCommanderIndex)
        assertEquals(12, recovered.totalWins)
        assertEquals(12, recovered.totalMatchesPlayed)
        assertEquals(mapOf(CommanderId.SHELL_RUSHER to 2), recovered.commanderStars)
        assertEquals(true, recovered.settings.sfxEnabled)
        assertEquals(SimSpeed.NORMAL_1X, recovered.settings.defaultSimSpeed)
    }

    @Test
    fun atomicWriteMaintainsBackupAndRecoversFromPrimaryCorruption() {
        val tempDir = Files.createTempDirectory("bastion-save-test").toFile()
        try {
            val saveFile = File(tempDir, "save.dat")

            val first = BastionSaveData(
                unlockedCommanderIndex = 2,
                commanderStars = mapOf(CommanderId.CADET to 3, CommanderId.SHELL_RUSHER to 2),
                totalMatchesPlayed = 5,
                totalWins = 4,
            )
            BastionSaveCodec.writeAtomic(saveFile, first)
            assertEquals(first, BastionSaveCodec.readSafe(saveFile))

            val second = first.copy(
                unlockedCommanderIndex = 3,
                totalMatchesPlayed = 7,
                totalWins = 6,
            )
            BastionSaveCodec.writeAtomic(saveFile, second)
            assertEquals(second, BastionSaveCodec.readSafe(saveFile))

            // Simulate power-loss truncation / corruption of primary save.dat -> must recover verified .bak (first)
            saveFile.writeText("BSALVO1\nunlocked=3\ntruncated...")
            assertEquals(first, BastionSaveCodec.readSafe(saveFile))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
