# Bastion Salvo

A streamlined side-view modular fort duel artillery RTS for Android (and RoboVM iOS ready), built with **libGDX 1.14.2** and **Kotlin**.

*Status: In development (initial brief and repository scaffold).*

## Features (Planned v1.0.0)

- **Streamlined Modular Fort Duel:** Pure commander RTS with zero manual angle/power sliders and zero camera panning across a fixed `960x540` landscape valley.
- **6 Buildable Modules + Core Reactor:** `Light Mortar`, `Direct Cannon`, `Flak Turret`, `Shield Dome`, `Repair Bay`, and `Supply Dynamo` arranged across a 6-slot terraced bunker per side.
- **Active Tactical Pause & 2 Tactical Abilities:** Pause mid-barrage to build, repair, or redirect target locks, then unleash `Salvo Sync` or `Emergency Patch`.
- **Snappy 2.5-4.5 Minute Skirmishes:** Fair, non-cheating utility AI using identical Munitions/Power budgets across 6 rival commanders, with `2:30` Overdrive Escalation.
- **16-Bit Tabletop Toy-Box Diorama:** Daylight brass-and-timber forts (Cobalt Blue vs Coral Red) with cartoon puffball smoke, popping rivets, and high-contrast slate-navy HUD pills.

## Privacy

100% offline-first: zero `INTERNET` permission, zero ads, zero analytics trackers, and zero accounts.

## Requirements

- JDK 17+ (for example, Android Studio's bundled JBR)
- Android SDK 36 (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`)
- Optional for iOS builds: macOS with Xcode and MobiVM/RoboVM `3.0.2`

## Tech Stack

- **Engine:** libGDX `1.14.2` (Kotlin)
- **Modules:** `:core` (JVM 11), `:app` (JVM 17, Android R8 + 16 KB ELF alignment), `:ios` (JVM 11, RoboVM stub)
- **Design Doc:** [docs/GAME_BRIEF.md](docs/GAME_BRIEF.md)

## Building & Testing

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :core:test :app:testDebugUnitTest :app:assembleRelease
```

Target the `Pixel_10` emulator explicitly with `-s emulator-5564` (never run bare `adb` or `./gradlew connectedDebugAndroidTest`).

## Architecture

```text
bastion-salvo/
|-- core/        # JVM 11 libGDX core + pure-Kotlin sim/ (Tuning.kt; zero android.* or gdx.*)
|-- app/         # Android launcher (JVM 17, minSdk 26, compileSdk/targetSdk 36, 16 KB ELF, R8)
|-- ios/         # MobiVM / RoboVM 3.0.2 Universal iPhone + iPad launcher stub (JVM 11)
`-- docs/        # Canonical one-page GAME_BRIEF.md and store asset specs
```

## License

MIT License - see [MIT](LICENSE) for details.
