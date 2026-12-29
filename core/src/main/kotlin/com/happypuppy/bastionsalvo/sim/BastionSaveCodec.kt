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

    private const val MAGIC = "BSALVO1"
    private val MAX_COMMANDER_INDEX = CommanderId.entries.size - 1

    fun encode(data: BastionSaveData): String {
        val body = buildString(256) {
            append("unlocked=").append(data.unlockedCommanderIndex.coerceIn(0, MAX_COMMANDER_INDEX)).append('\n')
            append("matches=").append(data.totalMatchesPlayed.coerceAtLeast(0)).append('\n')
            append("wins=").append(data.totalWins.coerceAtLeast(0)).append('\n')

            val starsStr = data.commanderStars.entries
                .sortedBy { it.key.ordinal }
                .joinToString(",") { "${it.key.name}:${it.value.coerceIn(1, 3)}" }
            append("stars=").append(starsStr).append('\n')

            val bestTimesStr = data.bestWinSeconds.entries
                .sortedBy { it.key.ordinal }
                .joinToString(",") { "${it.key.name}:${it.value.coerceAtLeast(1)}" }
            append("bestTimes=").append(bestTimesStr).append('\n')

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
            append(MAGIC).append('\n')
            append(body)
            append("crc=").append(crc).append('\n')
        }
    }

    /**
     * Decodes a serialized save payload.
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
        if (normalizedLines.firstOrNull() != MAGIC) return null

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
