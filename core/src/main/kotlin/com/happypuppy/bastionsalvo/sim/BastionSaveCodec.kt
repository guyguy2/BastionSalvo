package com.happypuppy.bastionsalvo.sim

import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin atomic, corruption-safe save and settings serialization codec for Bastion Salvo.
 *
 * Includes an FNV-1a 32-bit integrity checksum (`crc=...`), field-level validation/clamping,
 * and atomic `.tmp` -> target rename with `.bak` fallback for file-backed storage.
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
object BastionSaveCodec {

    const val MAGIC_V1 = "BSALVO1"
    const val MAGIC_V2 = "BSALVO2"
    private val MAX_COMMANDER_INDEX = CommanderId.entries.size - 1
    private val MAX_CAMPAIGN_LEVEL_INDEX = Tuning.CAMPAIGN_TOTAL_LEVELS - 1

    fun encode(data: BastionSaveData): String {
        val body = buildString(384) {
            append("unlocked=").append(data.unlockedCommanderIndex.coerceIn(0, MAX_COMMANDER_INDEX)).append('\n')
            append("matches=").append(data.totalMatchesPlayed.coerceAtLeast(0)).append('\n')
            append("wins=").append(data.totalWins.coerceAtLeast(0)).append('\n')

            val starsStr = data.commanderStars.entries
                .sortedBy { it.key.ordinal }
                .joinToString(",") { "${it.key.name}:${it.value.coerceIn(1, 3)}" }
            append("stars=").append(starsStr).append('\n')

            val bestTimesStr = data.bestWinSeconds.entries
                .sortedBy { it.key.ordinal }
                .joinToString(",") { "${it.key.name}:${it.value.coerceIn(1, 3600)}" }
            append("bestTimes=").append(bestTimesStr).append('\n')

            append("campaignUnlocked=")
                .append(data.campaignUnlockedLevelIndex.coerceIn(0, MAX_CAMPAIGN_LEVEL_INDEX))
                .append('\n')

            val campaignStarsStr = data.campaignStars.entries
                .mapNotNull { (code, star) ->
                    if (star !in 1..3) null else CampaignCatalog.findByCode(code)?.let { it to star }
                }
                .sortedBy { it.first.levelIndex }
                .joinToString(",") { "${it.first.code}:${it.second}" }
            append("campaignStars=").append(campaignStarsStr).append('\n')

            val campaignBestTimesStr = data.campaignBestSeconds.entries
                .mapNotNull { (code, sec) ->
                    if (sec <= 0) null else CampaignCatalog.findByCode(code)?.let { it to sec.coerceAtMost(3600) }
                }
                .sortedBy { it.first.levelIndex }
                .joinToString(",") { "${it.first.code}:${it.second}" }
            append("campaignBestTimes=").append(campaignBestTimesStr).append('\n')

            val s = data.settings
            append("sfx=").append(s.sfxEnabled).append('\n')
            append("music=").append(s.musicEnabled).append('\n')
            append("haptics=").append(s.hapticsEnabled).append('\n')
            append("reducedMotion=").append(s.reducedMotion).append('\n')
            append("showTargetArcs=").append(s.showTargetArcs).append('\n')
            append("defaultSpeed=").append(s.defaultSimSpeed.name).append('\n')
        }

        val crc = fnv1a32Hex(body)
        return buildString(body.length + 32) {
            append(MAGIC_V2).append('\n')
            append(body)
            append("crc=").append(crc).append('\n')
        }
    }

    /**
     * Decodes a serialized `BSALVO2` or legacy `BSALVO1` save payload.
     *
     * Legacy `BSALVO1` payloads migrate seamlessly with `campaignUnlockedLevelIndex = 0` and
     * empty campaign maps while preserving all Skirmish progress and settings.
     *
     * When `requireValidChecksum` is `true`, a mismatched or missing `crc` returns `null` so
     * `readSafe(file)` can seamlessly fall back to `.bak`. When `false` (default `decode`),
     * malformed fields fall back cleanly to safe defaults.
     */
    fun decodeOrNull(raw: String?, requireValidChecksum: Boolean = true): BastionSaveData? {
        if (raw.isNullOrBlank()) return null
        val normalizedLines = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        val header = normalizedLines.firstOrNull()
        if (header != MAGIC_V1 && header != MAGIC_V2) return null

        val bodyLines = mutableListOf<String>()
        var declaredCrc: String? = null
        for (line in normalizedLines.drop(1)) {
            if (line.startsWith("crc=")) {
                declaredCrc = line.removePrefix("crc=").trim()
            } else {
                bodyLines.add(line)
            }
        }

        if (requireValidChecksum) {
            val recomputedBody = bodyLines.joinToString("\n", postfix = "\n")
            val expectedCrc = fnv1a32Hex(recomputedBody)
            if (declaredCrc == null || !declaredCrc.equals(expectedCrc, ignoreCase = true)) {
                return null
            }
        }

        var unlocked = 0
        var matches = 0
        var wins = 0
        val stars = mutableMapOf<CommanderId, Int>()
        val bestTimes = mutableMapOf<CommanderId, Int>()
        var campaignUnlocked = 0
        val campaignStars = mutableMapOf<String, Int>()
        val campaignBestTimes = mutableMapOf<String, Int>()
        var sfx = true
        var music = true
        var haptics = true
        var reducedMotion = false
        var showTargetArcs = true
        var defaultSpeed = SimSpeed.NORMAL_1X

        for (line in bodyLines) {
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val key = line.substring(0, eq).trim()
            val value = line.substring(eq + 1).trim()

            when (key) {
                "unlocked" -> unlocked = value.toIntOrNull()?.coerceIn(0, MAX_COMMANDER_INDEX) ?: 0
                "matches" -> matches = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
                "wins" -> wins = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
                "stars" -> parseCommanderIntMap(value, 1, 3, stars)
                "bestTimes" -> parseCommanderIntMap(value, 1, 3600, bestTimes)
                "campaignUnlocked" -> campaignUnlocked = value.toIntOrNull()?.coerceIn(0, MAX_CAMPAIGN_LEVEL_INDEX) ?: 0
                "campaignStars" -> parseCampaignIntMap(value, 1, 3, campaignStars)
                "campaignBestTimes" -> parseCampaignIntMap(value, 1, 3600, campaignBestTimes)
                "sfx" -> sfx = value.toBooleanStrictOrNull() ?: true
                "music" -> music = value.toBooleanStrictOrNull() ?: true
                "haptics" -> haptics = value.toBooleanStrictOrNull() ?: true
                "reducedMotion" -> reducedMotion = value.toBooleanStrictOrNull() ?: false
                "showTargetArcs" -> showTargetArcs = value.toBooleanStrictOrNull() ?: true
                "defaultSpeed" -> {
                    val parsed = SimSpeed.entries.firstOrNull { it.name == value }
                    defaultSpeed = if (parsed == SimSpeed.NORMAL_1X || parsed == SimSpeed.FAST_2X) {
                        parsed
                    } else {
                        SimSpeed.NORMAL_1X
                    }
                }
            }
        }

        if (wins > matches) {
            matches = wins
        }

        return BastionSaveData(
            unlockedCommanderIndex = unlocked,
            commanderStars = stars,
            bestWinSeconds = bestTimes,
            totalMatchesPlayed = matches,
            totalWins = wins,
            settings = BastionSettings(
                sfxEnabled = sfx,
                musicEnabled = music,
                hapticsEnabled = haptics,
                reducedMotion = reducedMotion,
                showTargetArcs = showTargetArcs,
                defaultSimSpeed = defaultSpeed,
            ),
            campaignUnlockedLevelIndex = campaignUnlocked,
            campaignStars = campaignStars,
            campaignBestSeconds = campaignBestTimes,
        )
    }

    fun decode(raw: String?): BastionSaveData {
        return decodeOrNull(raw, requireValidChecksum = true)
            ?: decodeOrNull(raw, requireValidChecksum = false)
            ?: BastionSaveData()
    }

    /**
     * Atomically writes `data` to `targetFile` via a synced `.tmp` file and keeps the previous
     * verified copy in `<name>.bak` so power loss or partial writes never lose progress.
     */
    fun writeAtomic(targetFile: File, data: BastionSaveData) {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }

        val payload = encode(data).toByteArray(StandardCharsets.UTF_8)
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        val bakFile = File(targetFile.parentFile, "${targetFile.name}.bak")

        FileOutputStream(tmpFile).use { fos ->
            fos.write(payload)
            fos.flush()
            fos.fd.sync()
        }

        if (targetFile.exists()) {
            val existingValid = decodeOrNull(runCatching { targetFile.readText(StandardCharsets.UTF_8) }.getOrNull(), true) != null
            if (existingValid) {
                if (bakFile.exists()) bakFile.delete()
                targetFile.copyTo(bakFile, overwrite = true)
            }
        }

        if (!tmpFile.renameTo(targetFile)) {
            // Cross-device / Windows fallback: copy over and remove tmp
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }

    /**
     * Reads `targetFile` with strict checksum verification, automatically falling back to `.bak`
     * if the primary file is truncated or corrupted, or returning default `BastionSaveData()`.
     */
    fun readSafe(targetFile: File): BastionSaveData {
        val primaryRaw = runCatching {
            if (targetFile.exists()) targetFile.readText(StandardCharsets.UTF_8) else null
        }.getOrNull()
        decodeOrNull(primaryRaw, requireValidChecksum = true)?.let { return it }

        val bakFile = File(targetFile.parentFile, "${targetFile.name}.bak")
        val backupRaw = runCatching {
            if (bakFile.exists()) bakFile.readText(StandardCharsets.UTF_8) else null
        }.getOrNull()
        decodeOrNull(backupRaw, requireValidChecksum = true)?.let { return it }

        return BastionSaveData()
    }

    private fun parseCommanderIntMap(
        raw: String,
        minVal: Int,
        maxVal: Int,
        out: MutableMap<CommanderId, Int>,
    ) {
        if (raw.isBlank()) return
        for (entry in raw.split(',')) {
            val parts = entry.split(':')
            if (parts.size != 2) continue
            val commander = CommanderId.entries.firstOrNull { it.name == parts[0].trim() } ?: continue
            val num = parts[1].trim().toIntOrNull() ?: continue
            if (num in minVal..maxVal) {
                out[commander] = num
            }
        }
    }

    private fun parseCampaignIntMap(
        raw: String,
        minVal: Int,
        maxVal: Int,
        out: MutableMap<String, Int>,
    ) {
        if (raw.isBlank()) return
        for (entry in raw.split(',')) {
            val parts = entry.split(':')
            if (parts.size != 2) continue
            val code = parts[0].trim()
            if (CampaignCatalog.findByCode(code) == null) continue
            val num = parts[1].trim().toIntOrNull() ?: continue
            if (num in minVal..maxVal) {
                out[code] = num
            }
        }
    }

    internal fun fnv1a32Hex(text: String): String {
        var hash = 0x811C9DC5.toInt()
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        for (b in bytes) {
            hash = hash xor (b.toInt() and 0xFF)
            hash *= 0x01000193
        }
        return (hash.toLong() and 0xFFFFFFFFL).toString(16).padStart(8, '0')
    }
}
