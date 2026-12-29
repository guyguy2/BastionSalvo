package com.happypuppy.bastionsalvo.ui

import com.happypuppy.bastionsalvo.sim.CampaignCatalog
import com.happypuppy.bastionsalvo.sim.ModuleType
import com.happypuppy.bastionsalvo.sim.Tuning
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification of Bastion Salvo's 3-tier icon-first control registry, touch floors
 * (>= 48u), neighbor gaps (>= 8u), modal clearances, WCAG 2.1 contrast ratios (>= 4.5:1),
 * splash timing, pure-Kotlin isolation, and zero raw ASCII icon placeholders.
 */
class UiIconControlsTest {

    @Test
    fun registryHasUniqueIdsDescriptionsValidFloorsAndTiers() {
        val ids = HashSet<String>()
        for (spec in BastionUiControls.ALL) {
            assertTrue("Duplicate control id '${spec.id}'", ids.add(spec.id))
            assertTrue("Blank contentDescription on '${spec.id}'", spec.contentDescription.isNotBlank())
            assertTrue(
                "Control '${spec.id}' minSize ${spec.minSize} must be >= ${BastionUiControls.MIN_TOUCH_TARGET}",
                spec.minSize >= BastionUiControls.MIN_TOUCH_TARGET,
            )
        }

        // Tier 1: icon-only universal controls
        for (spec in listOf(
            BastionUiControls.HUD_PAUSE,
            BastionUiControls.HUD_SPEED,
            BastionUiControls.HUD_MUTE,
            BastionUiControls.HUD_HELP,
            BastionUiControls.HUD_SETTINGS,
            BastionUiControls.TITLE_MUTE,
            BastionUiControls.TITLE_HELP,
            BastionUiControls.TITLE_SETTINGS,
            BastionUiControls.TITLE_ABOUT,
            BastionUiControls.RIVAL_SELECT_BACK,
            BastionUiControls.RIVAL_SELECT_CLOSE,
            BastionUiControls.STAGE_MAP_BACK,
            BastionUiControls.STAGE_MAP_CLOSE,
            BastionUiControls.SETTINGS_CLOSE,
            BastionUiControls.ABOUT_CLOSE,
            BastionUiControls.HELP_CLOSE,
            BastionUiControls.POPOVER_CLOSE,
        )) {
            assertEquals("${spec.id} must be Tier 1 ICON_ONLY", ControlPresentationTier.ICON_ONLY, spec.tier)
        }

        // Tier 2: icon + short label/cost/cooldown controls
        for (spec in BastionUiControls.MODULE_SPECS +
            BastionUiControls.RIVAL_SPECS +
            BastionUiControls.CHAPTER_TAB_SPECS +
            BastionUiControls.STAGE_TILE_SPECS +
            listOf(
            BastionUiControls.ABILITY_SALVO_SYNC,
            BastionUiControls.ABILITY_PATCH,
            BastionUiControls.SLOT_UPGRADE,
            BastionUiControls.SLOT_REPAIR_PRIORITY,
            BastionUiControls.SLOT_TARGET,
            BastionUiControls.SLOT_SCRAP,
        )) {
            assertEquals("${spec.id} must be Tier 2 ICON_AND_LABEL", ControlPresentationTier.ICON_AND_LABEL, spec.tier)
        }

        // Tier 3: primary text CTAs, confirm/cancel pairs, toggles, and links
        for (spec in listOf(
            BastionUiControls.TITLE_PLAY,
            BastionUiControls.TITLE_SKIRMISH,
            BastionUiControls.STAGE_MAP_PLAY,
            BastionUiControls.PAUSE_RESUME,
            BastionUiControls.PAUSE_RETRY,
            BastionUiControls.PAUSE_MAIN_MENU,
            BastionUiControls.MATCH_OVER_RETRY,
            BastionUiControls.MATCH_OVER_MAIN_MENU,
            BastionUiControls.CONFIRM_CANCEL,
            BastionUiControls.CONFIRM_ACCEPT,
            BastionUiControls.SETTINGS_SFX,
            BastionUiControls.SETTINGS_MUSIC,
            BastionUiControls.SETTINGS_HAPTICS,
            BastionUiControls.SETTINGS_REDUCED_MOTION,
            BastionUiControls.ABOUT_PRIVACY,
            BastionUiControls.ABOUT_RATE,
        )) {
            assertEquals("${spec.id} must be Tier 3 TEXT_CTA", ControlPresentationTier.TEXT_CTA, spec.tier)
        }
    }

    @Test
    fun topHudAndBottomTrayMeetTouchFloorsAndGapsAcrossStandardAndNotchedScreens() {
        val configs = listOf(
            floatArrayOf(960f, 540f, 0f, 0f, 0f, 0f),
            floatArrayOf(1120f, 540f, 16f, 18f, 48f, 48f),
        )
        for (cfg in configs) {
            val w = cfg[0]
            val h = cfg[1]
            val sTop = cfg[2]
            val sBot = cfg[3]
            val sLeft = cfg[4]
            val sRight = cfg[5]
            val top = BastionUiLayout.topHud(w, h, sTop, sLeft, sRight)
            val topButtons = listOf(top.speedBtn, top.pauseBtn, top.muteBtn, top.helpBtn, top.settingsBtn)
            for (btn in topButtons) {
                assertTouchFloor(btn, "topHud btn")
            }
            for (i in 0 until topButtons.size - 1) {
                val gap = topButtons[i + 1].x - (topButtons[i].x + topButtons[i].w)
                assertTrue("Top HUD button gap $gap < 8 on ${w}x${h}", gap >= BastionUiControls.MIN_CONTROL_GAP)
            }
            assertFalse("powerPill overlaps timerPill", top.powerPill.overlaps(top.timerPill))
            assertFalse("timerPill overlaps speedBtn", top.timerPill.overlaps(top.speedBtn))
            assertFalse("powerPill overlaps windPill", top.powerPill.overlaps(top.windPill))
            assertFalse("windPill overlaps timerPill", top.windPill.overlaps(top.timerPill))
            assertTrue("windPill fits comfortably", top.windPill.w >= 72f)
            assertTrue(
                "powerPill-windPill gap >= 8",
                top.windPill.x - (top.powerPill.x + top.powerPill.w) >= BastionUiControls.MIN_CONTROL_GAP,
            )
            assertTrue(
                "windPill-timerPill gap >= 8",
                top.timerPill.x - (top.windPill.x + top.windPill.w) >= BastionUiControls.MIN_CONTROL_GAP,
            )

            val tray = BastionUiLayout.bottomTray(w, sBot, sLeft, sRight)
            val allTrayItems = tray.moduleRects + listOf(tray.salvoBtn, tray.patchBtn)
            assertEquals(8, allTrayItems.size)
            for (item in allTrayItems) {
                assertTouchFloor(item, "tray item", minW = 68f, minH = 68f)
            }
            for (i in 0 until allTrayItems.size - 1) {
                val gap = allTrayItems[i + 1].x - (allTrayItems[i].x + allTrayItems[i].w)
                assertTrue("Tray item gap $gap < 8 on ${w}x${h}", gap >= BastionUiControls.MIN_CONTROL_GAP)
            }
        }
    }

    @Test
    fun allModalsAndPopoverMeetTouchFloorsGapsAndNonOverlap() {
        val viewports = listOf(
            floatArrayOf(960f, 540f, 0f, 0f, 0f, 0f),
            floatArrayOf(1120f, 540f, 16f, 18f, 48f, 48f),
        )
        for (vp in viewports) {
            val w = vp[0]
            val h = vp[1]
            val sTop = vp[2]
            val sBot = vp[3]
            val sLeft = vp[4]
            val sRight = vp[5]

            val title = BastionUiLayout.title(w, h, sTop, sBot, sLeft, sRight)
            assertNonOverlappingWithGaps(
                listOf(title.topMute, title.topHelp, title.topSettings, title.topAbout),
                "title top icons ${w}x${h}",
            )
            assertNonOverlappingWithGaps(listOf(title.playBtn, title.skirmishBtn), "title CTAs ${w}x${h}")

            val rivals = BastionUiLayout.rivalSelect(w, h, sTop, sBot, sLeft, sRight)
            assertTouchFloor(rivals.backBtn, "rival back")
            assertTouchFloor(rivals.closeX, "rival close")
            assertTouchFloor(rivals.fightBtn, "rival fight")
            assertEquals(6, rivals.rivalCards.size)
            assertNonOverlappingWithGaps(rivals.rivalCards, "rival cards ${w}x${h}")
            assertTrue("rival back clears title", rivals.backBtn.x + rivals.backBtn.w < rivals.card.centerX - 100f)
            assertTrue("rival close clears title", rivals.card.centerX + 100f < rivals.closeX.x)

            val stageMap = BastionUiLayout.stageMap(w, h, sTop, sBot, sLeft, sRight)
            assertTouchFloor(stageMap.backBtn, "stageMap back")
            assertTouchFloor(stageMap.closeX, "stageMap close")
            assertTouchFloor(stageMap.playBtn, "stageMap play")
            assertEquals(3, stageMap.chapterTabs.size)
            assertEquals(6, stageMap.stageTiles.size)
            assertNonOverlappingWithGaps(stageMap.chapterTabs, "stageMap chapterTabs ${w}x${h}")
            assertNonOverlappingWithGaps(stageMap.stageTiles, "stageMap stageTiles ${w}x${h}")
            assertFalse("stageMap starBadge overlaps closeX", stageMap.starBadge.overlaps(stageMap.closeX))
            assertTrue(
                "stageMap starBadge clears closeX",
                stageMap.closeX.x - (stageMap.starBadge.x + stageMap.starBadge.w) >= BastionUiControls.MIN_CONTROL_GAP,
            )
            assertFalse("stageMap detailStrip overlaps playBtn", stageMap.detailStrip.overlaps(stageMap.playBtn))
            assertTrue("stageMap back clears tabs", stageMap.backBtn.y >= stageMap.chapterTabs.first().y + stageMap.chapterTabs.first().h + 8f)
            assertTrue("stageMap tabs clear tiles", stageMap.chapterTabs.first().y >= stageMap.stageTiles.first().y + stageMap.stageTiles.first().h + 8f)

            val pause = BastionUiLayout.pause(w, h, sTop, sBot, sLeft, sRight)
            assertNonOverlappingWithGaps(
                listOf(pause.resume, pause.retry, pause.settings, pause.help, pause.mainMenu),
                "pause buttons ${w}x${h}",
            )

            val matchOver = BastionUiLayout.matchOver(w, h, sTop, sBot, sLeft, sRight)
            assertNonOverlappingWithGaps(
                listOf(matchOver.mainMenu, matchOver.retry, matchOver.nextRival),
                "matchOver buttons ${w}x${h}",
            )

            val settings = BastionUiLayout.settings(w, h, sTop, sBot, sLeft, sRight)
            assertNonOverlappingWithGaps(
                listOf(
                    settings.closeX, settings.sfx, settings.music, settings.haptics,
                    settings.reducedMotion, settings.targetArcs, settings.defaultSpeed,
                    settings.resetProgress, settings.done,
                ),
                "settings controls ${w}x${h}",
            )
            assertTrue("settings closeX clears title", settings.card.centerX + 70f < settings.closeX.x)

            val about = BastionUiLayout.about(w, h, sTop, sBot, sLeft, sRight)
            assertNonOverlappingWithGaps(
                listOf(about.closeX, about.rate, about.privacy, about.done),
                "about controls ${w}x${h}",
            )
            val logoBox = HitRect(about.card.centerX - 64f, about.logoBottomY, 128f, about.logoH)
            assertFalse("about closeX must not overlap logo", about.closeX.overlaps(logoBox))
            assertTrue("about logo must stay inside card", about.logoBottomY + about.logoH <= about.card.y + about.card.h)

            val help = BastionUiLayout.help(w, h, sTop, sBot, sLeft, sRight)
            assertNonOverlappingWithGaps(listOf(help.closeX, help.done) + help.rows, "help controls ${w}x${h}")

            val confirm = BastionUiLayout.confirm(w, h, sTop, sBot, sLeft, sRight)
            assertNonOverlappingWithGaps(listOf(confirm.cancel, confirm.confirm), "confirm buttons ${w}x${h}")

            val weaponPop = BastionUiLayout.slotActionPopover(
                anchorSlotCenterX = 146f, anchorSlotTopY = 200f, isWeapon = true,
                worldW = w, worldH = h, safeTop = sTop, safeBottom = sBot, safeLeft = sLeft, safeRight = sRight,
            )
            assertNonOverlappingWithGaps(
                listOfNotNull(
                    weaponPop.closeX, weaponPop.upgradeBtn, weaponPop.repairPriorityBtn,
                    weaponPop.targetBtn, weaponPop.scrapBtn,
                ),
                "weapon popover ${w}x${h}",
            )

            val supportPop = BastionUiLayout.slotActionPopover(
                anchorSlotCenterX = 146f, anchorSlotTopY = 200f, isWeapon = false,
                worldW = w, worldH = h, safeTop = sTop, safeBottom = sBot, safeLeft = sLeft, safeRight = sRight,
            )
            assertNonOverlappingWithGaps(
                listOfNotNull(
                    supportPop.closeX, supportPop.upgradeBtn, supportPop.repairPriorityBtn, supportPop.scrapBtn,
                ),
                "support popover ${w}x${h}",
            )

            val gatedWeaponPop = BastionUiLayout.slotActionPopover(
                anchorSlotCenterX = 146f, anchorSlotTopY = 200f, isWeapon = true,
                worldW = w, worldH = h, safeTop = sTop, safeBottom = sBot, safeLeft = sLeft, safeRight = sRight,
                tier2Unlocked = false,
            )
            assertEquals("Tier-2 upgrade hidden on 1-1..1-5", null, gatedWeaponPop.upgradeBtn)
            assertNonOverlappingWithGaps(
                listOfNotNull(
                    gatedWeaponPop.closeX, gatedWeaponPop.repairPriorityBtn,
                    gatedWeaponPop.targetBtn, gatedWeaponPop.scrapBtn,
                ),
                "gated weapon popover ${w}x${h}",
            )

            val gatedSupportPop = BastionUiLayout.slotActionPopover(
                anchorSlotCenterX = 146f, anchorSlotTopY = 200f, isWeapon = false,
                worldW = w, worldH = h, safeTop = sTop, safeBottom = sBot, safeLeft = sLeft, safeRight = sRight,
                tier2Unlocked = false,
            )
            assertEquals("Tier-2 upgrade hidden on support 1-1..1-5", null, gatedSupportPop.upgradeBtn)
            assertNonOverlappingWithGaps(
                listOf(
                    gatedSupportPop.closeX, gatedSupportPop.repairPriorityBtn, gatedSupportPop.scrapBtn,
                ),
                "gated support popover ${w}x${h}",
            )
            assertTrue(
                "gated support popover keeps header room clear of closeX",
                gatedSupportPop.card.w - 48f >= 140f,
            )
        }
    }

    @Test
    fun chapterOneProgressiveBottomTrayGatesControlsAndKeepsTouchFloors() {
        val expectedCounts = listOf(1, 2, 3, 4, 5, 6)
        for (stageIdx in 0 until 6) {
            val level = CampaignCatalog.levelByIndex(stageIdx)
            val tray = BastionUiLayout.progressiveBottomTray(
                worldW = 960f,
                unlockedModules = level.unlockedModules,
                salvoUnlocked = level.salvoSyncUnlocked,
                patchUnlocked = level.emergencyPatchUnlocked,
            )
            assertEquals("${level.code} visible module count", expectedCounts[stageIdx], tray.visibleModules.size)
            assertEquals("${level.code} module rect count", expectedCounts[stageIdx], tray.moduleRects.size)

            when (level.code) {
                "1-1" -> {
                    assertEquals(listOf(ModuleType.LIGHT_MORTAR), tray.visibleModules)
                    assertEquals(null, tray.salvoBtn)
                    assertEquals(null, tray.patchBtn)
                    assertEquals(null, tray.dividerX)
                }
                "1-5" -> {
                    assertEquals(null, tray.salvoBtn)
                    assertTrue("1-5 unlocks Emergency Patch", tray.patchBtn != null)
                    assertTrue("1-5 shows divider before Patch", tray.dividerX != null)
                }
                "1-6" -> {
                    assertTrue("1-6 unlocks Salvo Sync", tray.salvoBtn != null)
                    assertTrue("1-6 unlocks Emergency Patch", tray.patchBtn != null)
                    assertTrue("1-6 shows divider", tray.dividerX != null)
                }
            }

            val allItems = tray.moduleRects + listOfNotNull(tray.salvoBtn, tray.patchBtn)
            for (item in allItems) {
                assertTouchFloor(item, "${level.code} tray item", minW = 68f, minH = 68f)
            }
            for (i in 0 until allItems.size - 1) {
                val gap = allItems[i + 1].x - (allItems[i].x + allItems[i].w)
                assertTrue("${level.code} tray gap $gap < 8", gap >= BastionUiControls.MIN_CONTROL_GAP)
            }
        }
    }

    @Test
    fun wcagContrastPairsMeetMinimumFloors() {
        // Primary HUD pill contrast (slate-navy #141D33 vs #F8FAFC)
        val hudPrimary = WcagContrast.contrastRatio(BastionPaletteHex.HUD_BG, BastionPaletteHex.TEXT_PRIMARY)
        assertTrue("HUD primary contrast $hudPrimary must be >= 11.0", hudPrimary >= 11.0)

        // HUD pill over daylight sky
        val hudOnSky = WcagContrast.contrastRatio(BastionPaletteHex.HUD_BG, BastionPaletteHex.SKY_TOP)
        assertTrue("HUD pill over sky contrast $hudOnSky must be >= 10.0", hudOnSky >= 10.0)

        // Secondary and muted labels on HUD/modal surface
        val secOnCard = WcagContrast.contrastRatio(BastionPaletteHex.CARD_BG, BastionPaletteHex.TEXT_SECONDARY)
        val mutedOnCard = WcagContrast.contrastRatio(BastionPaletteHex.CARD_BG, BastionPaletteHex.TEXT_MUTED)
        assertTrue("Secondary text contrast $secOnCard >= 4.5", secOnCard >= 4.5)
        assertTrue("Muted text contrast $mutedOnCard >= 4.5", mutedOnCard >= 4.5)

        // Cream module tray pills vs dark slate ink
        val inkOnCream = WcagContrast.contrastRatio(BastionPaletteHex.PILL_CREAM, BastionPaletteHex.TEXT_ON_LIGHT)
        assertTrue("Cream pill ink contrast $inkOnCream >= 11.0", inkOnCream >= 11.0)

        // Action CTA buttons
        val brassCta = WcagContrast.contrastRatio(BastionPaletteHex.ACTION_PRIMARY_BG, BastionPaletteHex.TEXT_ON_BRASS)
        val secondaryCta = WcagContrast.contrastRatio(BastionPaletteHex.ACTION_SECONDARY_BG, BastionPaletteHex.TEXT_PRIMARY)
        val dangerCta = WcagContrast.contrastRatio(BastionPaletteHex.ACTION_DANGER_BG, BastionPaletteHex.TEXT_PRIMARY)
        val successCta = WcagContrast.contrastRatio(BastionPaletteHex.ACTION_SUCCESS_BG, BastionPaletteHex.TEXT_PRIMARY)
        assertTrue("Brass CTA contrast $brassCta >= 4.5", brassCta >= 4.5)
        assertTrue("Secondary CTA contrast $secondaryCta >= 4.5", secondaryCta >= 4.5)
        assertTrue("Danger CTA contrast $dangerCta >= 4.5", dangerCta >= 4.5)
        assertTrue("Success CTA contrast $successCta >= 4.5", successCta >= 4.5)

        // Keep pins stay synced with Tuning
        assertEquals(Tuning.HUD_BG_HEX, BastionPaletteHex.HUD_BG)
        assertEquals(Tuning.HUD_TEXT_HEX, BastionPaletteHex.TEXT_PRIMARY)
    }

    @Test
    fun pureKotlinFilesHaveZeroFrameworkImportsAndNoAsciiIconPlaceholders() {
        val coreRoot = findCoreSrcMain()
        val pureFiles = listOf(
            "ui/BastionUiControls.kt",
            "ui/StartupSplashController.kt",
            "data/GameRepository.kt",
            "input/BastionInputController.kt",
        )
        for (rel in pureFiles) {
            val file = File(coreRoot, rel)
            assertTrue("Missing file ${file.path}", file.exists())
            val text = file.readText()
            assertFalse("$rel must not import com.badlogic.gdx", text.contains("import com.badlogic.gdx"))
            assertFalse("$rel must not import android.", text.contains("import android."))
        }

        val hudSource = File(coreRoot, "ui/BastionHudAndModals.kt").readText()
        for (forbidden in listOf("\"II\"", "\"?\"", "\"X\"", "\"<-\"")) {
            assertFalse("BastionHudAndModals.kt must not use raw ASCII icon $forbidden", hudSource.contains(forbidden))
        }
    }

    @Test
    fun startupSplashTimingSkipAndReducedMotionWork() {
        val splash = StartupSplashController()
        assertTrue("Splash starts active", splash.isActive)
        assertTrue("Total duration ~1.1s", splash.totalDuration in 1.0f..1.25f)

        splash.step(0.05f, reducedMotion = false)
        assertTrue("Content fading in", splash.contentAlpha > 0f && splash.contentAlpha < 1f)
        assertTrue("Content scaling in", splash.contentScale < 1f)

        repeat(30) { splash.step(0.05f, reducedMotion = false) }
        assertFalse("Splash finishes cleanly", splash.isActive)

        val skipSplash = StartupSplashController()
        assertTrue("First skip consumes tap", skipSplash.skip())
        assertFalse("Splash inactive after skip", skipSplash.isActive)
        assertFalse("Second skip returns false", skipSplash.skip())

        val rmSplash = StartupSplashController()
        rmSplash.step(0.05f, reducedMotion = true)
        assertEquals(1f, rmSplash.contentAlpha, 0.001f)
        assertEquals(1f, rmSplash.contentScale, 0.001f)
    }

    private fun assertTouchFloor(
        rect: HitRect,
        label: String,
        minW: Float = BastionUiControls.MIN_TOUCH_TARGET,
        minH: Float = BastionUiControls.MIN_TOUCH_TARGET,
    ) {
        assertTrue("$label width ${rect.w} < $minW", rect.w >= minW)
        assertTrue("$label height ${rect.h} < $minH", rect.h >= minH)
    }

    private fun assertNonOverlappingWithGaps(rects: List<HitRect>, groupName: String) {
        val minGap = BastionUiControls.MIN_CONTROL_GAP - 0.05f
        for (i in rects.indices) {
            assertTouchFloor(rects[i], "$groupName[$i]")
            for (j in i + 1 until rects.size) {
                val a = rects[i]
                val b = rects[j]
                assertFalse("$groupName[$i] overlaps $groupName[$j]", a.overlaps(b))
                val dx = maxOf(0f, maxOf(a.x - (b.x + b.w), b.x - (a.x + a.w)))
                val dy = maxOf(0f, maxOf(a.y - (b.y + b.h), b.y - (a.y + a.h)))
                val separation = maxOf(dx, dy)
                assertTrue(
                    "$groupName[$i] and [$j] gap ($separation) < ${BastionUiControls.MIN_CONTROL_GAP}",
                    separation >= minGap,
                )
            }
        }
    }

    private fun findCoreSrcMain(): File {
        var dir = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        repeat(4) {
            val candidate = File(dir, "src/main/kotlin/com/happypuppy/bastionsalvo")
            if (candidate.exists()) return candidate
            val nested = File(dir, "core/src/main/kotlin/com/happypuppy/bastionsalvo")
            if (nested.exists()) return nested
            dir = dir.parentFile ?: return candidate
        }
        error("Could not locate core/src/main/kotlin/com/happypuppy/bastionsalvo")
    }
}
