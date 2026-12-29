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
            campaignUnlockedLevelIndex = 12,
            campaignStars = mapOf(
                "1-1" to 3,
                "1-6" to 2,
                "2-6" to 3,
            ),
            campaignBestSeconds = mapOf(
                "1-1" to 92,
                "1-6" to 171,
                "2-6" to 198,
            ),
        )

        val encoded = BastionSaveCodec.encode(original)
        assertTrue("Encoded save must include BSALVO2 magic header", encoded.startsWith("BSALVO2\n"))
        assertTrue("Encoded save must include FNV-1a crc line", encoded.contains("\ncrc="))

        val strictDecoded = BastionSaveCodec.decodeOrNull(encoded, requireValidChecksum = true)
        assertEquals(original, strictDecoded)
        assertEquals(original, BastionSaveCodec.decode(encoded))
    }

    @Test
    fun legacyBsalvo1SaveMigratesCleanlyToBsalvo2WithStrictChecksumAndBackupSafety() {
        val v1Body = """
            unlocked=3
            matches=9
            wins=6
            stars=CADET:3,SHELL_RUSHER:2,IRON_TURTLE:3
            bestTimes=CADET:155,SHELL_RUSHER:184
            sfx=false
            music=true
            haptics=false
            reducedMotion=true
            showTargetArcs=false
            defaultSpeed=FAST_2X
        """.trimIndent() + "\n"
        val v1Crc = BastionSaveCodec.fnv1a32Hex(v1Body)
        val v1Payload = "BSALVO1\n${v1Body}crc=$v1Crc\n"

        val migrated = BastionSaveCodec.decodeOrNull(v1Payload, requireValidChecksum = true)
        assertTrue("Valid BSALVO1 payload must pass strict CRC verification", migrated != null)
        migrated!!
        assertEquals(3, migrated.unlockedCommanderIndex)
        assertEquals(9, migrated.totalMatchesPlayed)
        assertEquals(6, migrated.totalWins)
        assertEquals(
            mapOf(CommanderId.CADET to 3, CommanderId.SHELL_RUSHER to 2, CommanderId.IRON_TURTLE to 3),
            migrated.commanderStars,
        )
        assertEquals(mapOf(CommanderId.CADET to 155, CommanderId.SHELL_RUSHER to 184), migrated.bestWinSeconds)
        assertEquals(false, migrated.settings.sfxEnabled)
        assertEquals(true, migrated.settings.reducedMotion)
        assertEquals(SimSpeed.FAST_2X, migrated.settings.defaultSimSpeed)
        assertEquals(0, migrated.campaignUnlockedLevelIndex)
        assertTrue(migrated.campaignStars.isEmpty())
        assertTrue(migrated.campaignBestSeconds.isEmpty())

        // Re-encoding upgrades to BSALVO2 and preserves all migrated data
        val upgradedEncoded = BastionSaveCodec.encode(migrated)
        assertTrue(upgradedEncoded.startsWith("BSALVO2\n"))
        assertEquals(migrated, BastionSaveCodec.decodeOrNull(upgradedEncoded, requireValidChecksum = true))

        // On-disk migration: BSALVO1 primary -> atomic write BSALVO2 -> corrupt primary -> recovers BSALVO1 .bak!
        val tempDir = Files.createTempDirectory("bastion-save-migration-test").toFile()
        try {
            val saveFile = File(tempDir, "save.dat")
            saveFile.writeText(v1Payload)
            assertEquals(migrated, BastionSaveCodec.readSafe(saveFile))

            val withCampaign = migrated.copy(
                campaignUnlockedLevelIndex = 6,
                campaignStars = mapOf("1-1" to 3, "1-6" to 3),
                campaignBestSeconds = mapOf("1-1" to 95, "1-6" to 165),
            )
            BastionSaveCodec.writeAtomic(saveFile, withCampaign)
            assertTrue(saveFile.readText().startsWith("BSALVO2\n"))
            assertEquals(withCampaign, BastionSaveCodec.readSafe(saveFile))

            // Corrupt primary BSALVO2 file -> falls back cleanly to verified BSALVO1 .bak
            saveFile.writeText("BSALVO2\ncampaignUnlocked=6\ntruncated...")
            assertEquals(migrated, BastionSaveCodec.readSafe(saveFile))
        } finally {
            tempDir.deleteRecursively()
        }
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
            BSALVO2
            unlocked=not_a_number
            matches=-5
            wins=12
            stars=CADET:99,UNKNOWN_CMD:3,SHELL_RUSHER:2
            campaignUnlocked=999
            campaignStars=1-1:3,9-9:3,1-2:99,2-1:2
            campaignBestTimes=1-1:88,BAD:40,2-1:-5
            sfx=maybe
            defaultSpeed=PAUSED
            crc=deadbeef
        """.trimIndent()
        val recovered = BastionSaveCodec.decode(malformed)
        assertEquals(0, recovered.unlockedCommanderIndex)
        assertEquals(12, recovered.totalWins)
        assertEquals(12, recovered.totalMatchesPlayed)
        assertEquals(mapOf(CommanderId.SHELL_RUSHER to 2), recovered.commanderStars)
        assertEquals(Tuning.CAMPAIGN_TOTAL_LEVELS - 1, recovered.campaignUnlockedLevelIndex)
        assertEquals(mapOf("1-1" to 3, "2-1" to 2), recovered.campaignStars)
        assertEquals(mapOf("1-1" to 88), recovered.campaignBestSeconds)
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
