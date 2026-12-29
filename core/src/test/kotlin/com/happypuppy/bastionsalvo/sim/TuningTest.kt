package com.happypuppy.bastionsalvo.sim

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TuningTest {
    private fun resolveSimDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val fromCore = File(cwd, "src/main/kotlin/com/happypuppy/bastionsalvo/sim")
        return if (fromCore.exists()) fromCore else File(cwd, "core/src/main/kotlin/com/happypuppy/bastionsalvo/sim")
    }

    @Test
    fun simPackageHasZeroPlatformOrGdxImports() {
        val simFiles = resolveSimDir().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected at least Tuning.kt in sim/", simFiles.isNotEmpty())
        for (file in simFiles) {
            val content = file.readText()
            assertFalse("${file.name} must not import android.*", content.contains("import android."))
            assertFalse("${file.name} must not import androidx.*", content.contains("import androidx."))
            assertFalse("${file.name} must not import com.badlogic.gdx.*", content.contains("import com.badlogic.gdx."))
        }
    }

    @Test
    fun gameBriefKeepPinsMatchTuningConstants() {
        assertEquals(960f, Tuning.VIRTUAL_WIDTH, 0f)
        assertEquals(540f, Tuning.VIRTUAL_HEIGHT, 0f)
        assertEquals(6, Tuning.SLOTS_PER_FORT)
        assertTrue("Slot width must meet 48u touch floor", Tuning.SLOT_WIDTH >= Tuning.MIN_TOUCH_TARGET)
        assertTrue("Slot height must meet 48u touch floor", Tuning.SLOT_HEIGHT >= Tuning.MIN_TOUCH_TARGET)
        assertTrue("Slot gap must meet 8u separation floor", Tuning.SLOT_GAP >= Tuning.MIN_CONTROL_GAP)

        assertEquals(150f, Tuning.OVERDRIVE_START_SECONDS, 0f)
        assertEquals(150f, Tuning.TARGET_MATCH_MIN_SECONDS, 0f)
        assertEquals(270f, Tuning.TARGET_MATCH_MAX_SECONDS, 0f)
        assertEquals(500f, Tuning.CORE_REACTOR_HP, 0f)

        assertEquals(40, Tuning.MORTAR_COST)
        assertEquals(45, Tuning.CANNON_COST)
        assertEquals(35, Tuning.FLAK_COST)
        assertEquals(50, Tuning.SHIELD_COST)
        assertEquals(40, Tuning.REPAIR_COST)
        assertEquals(35, Tuning.DYNAMO_COST)
        assertEquals(0.45f, Tuning.DYNAMO_INCOME_BONUS, 0.0001f)

        assertEquals(0.6f, Tuning.SALVO_SYNC_HOLD_SECONDS, 0.0001f)
        assertEquals(22f, Tuning.SALVO_SYNC_COOLDOWN_SECONDS, 0f)
        assertEquals(18f, Tuning.EMERGENCY_PATCH_COOLDOWN_SECONDS, 0f)

        assertEquals(3, Tuning.CAMPAIGN_CHAPTER_COUNT)
        assertEquals(6, Tuning.CAMPAIGN_LEVELS_PER_CHAPTER)
        assertEquals(18, Tuning.CAMPAIGN_TOTAL_LEVELS)
        assertEquals(54, Tuning.CAMPAIGN_MAX_STARS)
        assertEquals(0.60f, Tuning.STAR_TWO_CORE_HP_RATIO, 0.0001f)
        assertEquals(0.85f, Tuning.STAR_THREE_CORE_HP_RATIO, 0.0001f)
        assertEquals(85f, Tuning.WIND_MORTAR_ACCEL_SCALE, 0.0001f)
    }

    @Test
    fun hudPaletteMeetsWcagContrastRatio() {
        val ratio = contrastRatio(Tuning.HUD_BG_HEX, Tuning.HUD_TEXT_HEX)
        assertTrue("HUD text contrast ($ratio) must be >= 4.5:1", ratio >= 4.5)
        assertTrue("HUD text contrast ($ratio) should meet dark-pill target >= 11:1", ratio >= 11.0)
    }

    private fun contrastRatio(hexA: Int, hexB: Int): Double {
        val l1 = relativeLuminance(hexA)
        val l2 = relativeLuminance(hexB)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun relativeLuminance(hex: Int): Double {
        fun channel(shift: Int): Double {
            val s = ((hex shr shift) and 0xFF) / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
