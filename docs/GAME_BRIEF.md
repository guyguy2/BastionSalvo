# Game Brief: Bastion Salvo

<!--
ONE-PAGE GAME BRIEF for HappyPuppyApps Android/iOS 2D games.
Mark provenance: user/locked decisions = unmarked | ticket #344 defaults = *(provisional)* | inferred = *(guessed)*.
-->

## In your words
- Ticket #344 & #346 approved concept: Streamlined Side-View Modular Fort Duel (Pure Commander RTS with Active Tactical Pause; zero manual angle/power sliders). Landscape (`960x540` `ExtendViewport`, locked `sensorLandscape`). Stylized 16-Bit Tabletop Toy-Box Brass & Timber Diorama (HappyPuppyApps daytime/cozy light palette exception `[decided 2026-12-20]`, Cobalt Blue vs Coral Red factions, high-contrast slate-navy HUD pills `>= 4.5:1`, cartoon family-safe puffball smoke & popping rivets). 2.5-4.5 minute skirmishes, 100% offline, zero ads, zero `INTERNET` permission. Core roster: 6 buildable fort modules (`Light Mortar`, `Direct Cannon`, `Flak Turret`, `Shield Dome`, `Repair Bay`, `Supply Dynamo`) + fixed `Core Reactor` + 2 tactical cooldown abilities (`Salvo Sync`, `Emergency Patch`).
- Ticket #352 locked progression update (`[decided 2026-12-29]`): Add an Angry Birds-style **18-level Campaign** (`3 chapters x 6 levels`: `1-1..1-6`, `2-1..2-6`, `3-1..3-6`, max `54` stars) with 1 light chapter twist per chapter and zero extra HUD buttons, while keeping the existing **6-commander Skirmish** mode open anytime.
- Reference mockup: `01_archetype1_fort_duel_toybox.png`.

---

**Pitch:** Race a rival commander across a sunlit tabletop valley to build, repair, shield, and coordinate modular brass artillery bays in real time with Active Tactical Pause, shattering the enemy Core Reactor in 2.5-4.5 minutes.

**Genre:** Real-Time Strategy (Streamlined Side-View Modular Fort Duel)

**Stack & Orientation:** libGDX 1.14.2 Kotlin (`:core` + `:app` + `:ios` stub) | Landscape `960x540` `ExtendViewport`, locked `sensorLandscape`

**Controls:** Fixed camera (zero pan/zoom, zero angle/power sliders). Tap empty fort slot (`68x58u`) -> tap bottom Tier-2 module pill to build. Tap friendly gun -> tap enemy slot (or drag gun-to-enemy) to lock target. Tap `Salvo Sync` / `Patch` for tactical cooldowns; tap `||` / `1x` / `2x` for Active Tactical Pause.

**Hooks:** (1) Pure artillery rock-paper-scissors (`Mortar` arcs over `Shield` but loses to `Flak`; `Cannon` dodges `Flak` but hits `Shield`; `Salvo Sync` overwhelms `Flak` cooldown). (2) Zero-clutter 6-slot fort duel with Active Tactical Pause so every decision lands cleanly on touch glass.

## Look and references
- **Palette & mood:** Daytime cozy light exception (`[decided 2026-12-20]`). Sky `#DCEAF5` -> `#B8D4E3` with fluffy clouds and muted sage meadow hills; Player **Cobalt Blue** (`#2B6CB0`) vs Rival **Coral Red** (`#D64545`) with warm brass (`#D99B26`) and timber (`#9C6B30`); dark-ink outlines `#1B2436`; slate-navy HUD pills `#141D33` with `#F8FAFC` tabular numerals (`>= 11:1` text contrast). *(Studio fallback: `#0B1020` Dusk Steel Citadel maps identically if ever needed.)*
- **Camera & shapes:** Fixed side-view diorama (`960x540`), terraced multi-deck bunker bays with waving faction pennants, cute helmeted crew sprites, distinct silhouette per module (high-angle stub mortar, long horizontal cannon, twin-barrel flak turret, glowing hex shield dome, crossed-wrench repair bay, coiled lightning dynamo, glowing core reactor). No emoji art.
- **Signature detail:** Luminous amber dotted target arcs ending in cartoon cotton-white puffball flak rings, flying rivets, and animated build scaffolding (`Timber -> Riveted Brass -> Ready`).
- **References:** *REDCON*, *Battlecruisers*, *Forts*, and *CastleStorm* inspire side-view counter-battery rhythm and modular fort drama, without copying any names, characters, silhouettes, art, or HUD chrome.

## First minute
1. **0-5s (Immediate action):** Both forts start with `Core Reactor`, `Supply Dynamo`, and `Light Mortar` already trading high-arc shells across the valley; the first brass shell lands visibly on an enemy bay.
2. **5-15s (Build & target):** Munitions hit `40`; player taps an empty Front Slot (`68x58u`), selects `Direct Cannon` or `Flak Turret` from the bottom rail, and taps the rival `Supply Dynamo` (dotted target arc snaps immediately).
3. **15-25s (Read & counter):** Enemy finishes a mortar lobbing at your Dynamo; your `Flak Turret` pops a mid-air cotton puffball ring to intercept it (or you trigger `Emergency Patch` / `Shield Dome`).
4. **25-30s (Hook payoff):** Player triggers `Salvo Sync`, holding ready guns for `0.6s` before firing a synchronized volley that overwhelms rival Flak cooldowns, cracks the Shield Dome, and exposes the Core Reactor.

## Challenge
- First real pressure lands around **0:25-0:45** once both commanders complete a second weapon bay and begin counter-targeting Dynamos *(provisional)*.
- At **2:30 (`150s`) Overdrive Escalation** (or earlier in Chapter 3 Brass Foundry stages, `90s-120s`), munitions/power income surges and reload/shield attrition intensifies to break turtles and force a decisive finish before **4:30 (`270s`)**.
- **Campaign Chapters (3 chapters x 6 levels = 18 handcrafted stages, zero extra HUD buttons):**
  - **Chapter 1 - Sunlit Meadow (`1-1..1-6`):** Classic onboarding with progressive tool unlocks (`1-1` Mortar + target-lock; `1-2` + Direct Cannon; `1-3` + Flak Turret; `1-4` + Shield Dome; `1-5` + Repair Bay + Emergency Patch; `1-6` + Supply Dynamo + Salvo Sync + Tier-2 upgrades Boss).
  - **Chapter 2 - Windy Ridge (`2-1..2-6`):** All modules unlocked. Gentle visible wind scalar (`windForce`) curves high-arc Mortar trajectories and flight timing while Direct Cannon stays flat and wind-immune, deepening counter-play.
  - **Chapter 3 - Brass Foundry (`3-1..3-6`):** Earlier Overdrive escalation and fortified/pre-upgraded rival fortress puzzles culminating in a Grand Boss fort (`3-6`).
- **3-Star Mastery (per campaign level, max 54 stars):** 1 star = win; 2 stars = win with `>= 60%` Core HP OR clear time `<= parTimeSeconds`; 3 stars = win with `>= 85%` Core HP AND clear time `<= parTimeSeconds`.
- Loss costs only the 2.5-4.5 min battle; single-tap `RETRY` resets cleanly with zero timers or energy penalties.

## Core loop
- Generate Munitions & Power -> build/upgrade 6 fort modules -> redirect live counter-battery target locks -> time `Flak`/`Shield`/`Patch` defense and `Salvo Sync` volleys -> crack rival defenses -> destroy `Core Reactor` -> earn 1-3 stars and unlock the next Campaign stage (or battle any unlocked Skirmish rival).

## Goal & fail state
- **Goal (Campaign):** Clear all 18 handcrafted stages across 3 chapters (`Sunlit Meadow`, `Windy Ridge`, `Brass Foundry`) and master up to `54` stars. Beating any level unlocks the next level in its chapter; beating a chapter boss (`1-6`, `2-6`) unlocks the next chapter.
- **Goal (Skirmish):** Open anytime. Destroy the rival fort's fixed `Core Reactor` (`500 HP`) across 6 fair, non-cheating AI commander tiers (*Cadet*, *Shell Rusher*, *Iron Turtle*, *Flak Ace*, *Eco Baron*, *Grand Marshal*) under identical economy rules.
- **Fail state:** Your `Core Reactor` reaches `0 HP`; Victory/Defeat modal offers immediate `RETRY`, `NEXT` (when won), and `MAIN MENU`.

## Features (v1 Slice)
- [x] Pure-Kotlin deterministic fort simulation, analytic arc solver, Flak/Shield interception, and `PAUSED / 1x / 2x` fixed-step engine (`:core` `sim/`)
- [x] 6 buildable modules (`Light Mortar`, `Direct Cannon`, `Flak Turret`, `Shield Dome`, `Repair Bay`, `Supply Dynamo`) + fixed `Core Reactor` + single-tap Tier-2 upgrade (`+40%` output)
- [x] 2 tactical cooldown abilities (`Salvo Sync`, `Emergency Patch`) + gun-to-enemy tap/drag target locking
- [x] Fair, non-cheating utility AI with identical Munitions/Power budgets across 6 rival commanders (verified by 100-match headless soak test)
- [x] 18-level Campaign catalog (`3 chapters x 6 levels`), Ch 1 progressive unlock gating, Ch 2 wind-curved Mortar arcs (wind-immune Direct Cannons), Ch 3 early Overdrive & fortified puzzle forts, 3-star mastery evaluation, and `BSALVO2` backward-compatible save migration
- [x] Toy-Box Brass & Timber diorama sprites, puffball smoke/rivet FX, daylight valley backdrop, and peak-normalized 16-bit mono PCM `.wav` audio
- [x] 3-tier icon-first HUD (`>= 48u` targets, `>= 8u` gaps, `UiIconControlsTest`), Active Tactical Pause, Option A Settings, About, and local save persistence

## Keep
- Streamlined pure commander RTS with zero manual angle/power sliders (locked #344/#346) | pins: `Tuning.VIRTUAL_WIDTH=960f`, `Tuning.VIRTUAL_HEIGHT=540f`, `Tuning.SLOT_WIDTH=68f`, `Tuning.SLOT_HEIGHT=58f`
- Snappy 2.5-4.5 minute skirmish pacing driven by `2:30` Overdrive Escalation (locked #344/#346) | pins: `Tuning.OVERDRIVE_START_SECONDS=150f`, `Tuning.TARGET_MATCH_MIN_SECONDS=150f`, `Tuning.TARGET_MATCH_MAX_SECONDS=270f`, `Tuning.CORE_REACTOR_HP=500f`
- Clear 6-module rock-paper-scissors economy costs and starter loadout (locked #344/#346) | pins: `Tuning.MORTAR_COST=40`, `Tuning.CANNON_COST=45`, `Tuning.FLAK_COST=35`, `Tuning.SHIELD_COST=50`, `Tuning.REPAIR_COST=40`, `Tuning.DYNAMO_COST=35`, `Tuning.DYNAMO_INCOME_BONUS=0.45f`
- Simultaneous `Salvo Sync` volley punch-through and instant `Emergency Patch` burst heal (locked #344/#346) | pins: `Tuning.SALVO_SYNC_HOLD_SECONDS=0.6f`, `Tuning.SALVO_SYNC_COOLDOWN_SECONDS=22f`, `Tuning.EMERGENCY_PATCH_COOLDOWN_SECONDS=18f`
- 18-level Campaign (`3 chapters x 6 levels`, max 54 stars) with 3-star Core HP + par-time mastery and gentle Ch 2 wind scalar while Skirmish stays open anytime (locked #352) | pins: `Tuning.CAMPAIGN_CHAPTER_COUNT=3`, `Tuning.CAMPAIGN_LEVELS_PER_CHAPTER=6`, `Tuning.CAMPAIGN_TOTAL_LEVELS=18`, `Tuning.CAMPAIGN_MAX_STARS=54`, `Tuning.STAR_TWO_CORE_HP_RATIO=0.60f`, `Tuning.STAR_THREE_CORE_HP_RATIO=0.85f`, `Tuning.WIND_MORTAR_ACCEL_SCALE=85f`
- High-contrast slate-navy HUD pills over sunlit Toy-Box diorama (locked #344/#346) | pins: `Tuning.HUD_BG_HEX=0x141D33`, `Tuning.HUD_TEXT_HEX=0xF8FAFC`

## Avoid
- Offline-only, zero ads, zero tracking, zero `INTERNET` permission (`docs/PRODUCT.md`)
- Zero manual angle/power aiming sliders, zero camera pan/zoom, zero tiny box-selection units
- Zero AI resource/reload/build-time cheating (AI obeys identical economy rules; Skirmish remains strictly symmetrical and fair)
- Zero extra HUD buttons for chapter twists (wind & Overdrive stay visually readable in the diorama and existing pills)
- Zero grimdark gore, blood, or realistic war grime (family-safe cartoon puffball smoke & popping rivets only)
- Zero energy timers, loot boxes, P2W currencies, or login walls
- Never copy names, logos, silhouettes, art, or HUD chrome from *REDCON*, *Battlecruisers*, *Forts*, or *CastleStorm*

## Out of scope
- Online multiplayer, matchmaking, and ranked ladders
- Fog of war, scouting, mobile infantry squads, or pathfinding
- Destructible pixel-grid terrain cratering (covered by sibling `crater-command`)
- Multiple asymmetric factions with sprawling tech trees
- Narrative dialogue cutscenes and custom fort map editor

## Build order
1. Pure-Kotlin `:core` simulation, `Tuning.kt`, analytic arc ballistics, Flak/Shield interception, `Salvo Sync` / `Emergency Patch`, fair utility AI, and 100-match soak tests
2. Toy-Box Brass & Timber sprites (`ASSET_PIPELINE.md`), daylight backdrop, synthesized `.wav` SFX/music, and zero-alloc `BastionWorldRenderer`
3. Touch input controller, 3-tier icon HUD (`UiIconControlsTest`), modals (Title, Rival Select, Pause, Victory/Defeat, Settings, About), and save codec
4. Balance soak polish (`/android-game-polish`), hitstop/recoil/reduced-motion pass, `local-ci.sh`, R8/16 KB gates, `Pixel_10` smoke & store screenshots

---

**Kill condition:** If headless soak tests or first playtests show stalemates past 5:00 even after Overdrive tuning, or players ignore target-locking because one module dominates every matchup, rebalance or cut weak roles before adding campaign/audio polish.

**Target player & session:** Mobile strategy players who want smart, readable artillery duels in 2.5-4.5 minute landscape bursts, 100% offline.
