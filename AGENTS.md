# Bastion Salvo - AGENTS.md

Repo-specific contract for **Bastion Salvo** (`com.happypuppy.bastionsalvo`). Workspace rules in [../AGENTS.md](../AGENTS.md) and [../../AGENTS.md](../../AGENTS.md) also apply.

## Project
- **Package ID:** `com.happypuppy.bastionsalvo` (intended `cicd/apps.json` alias: `bastionsalvo`)
- **Stack:** libGDX `1.14.2` (Kotlin), multi-module `:core` (JVM 11) + `:app` (JVM 17, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`) + `:ios` (MobiVM/RoboVM `3.0.2`, JVM 11)
- **Viewport & Orientation:** `sensorLandscape`, `ExtendViewport(960f, 540f)` Y-up, zero `INTERNET` permission
- **Art Direction:** Stylized 16-bit tabletop Toy-Box Brass & Timber diorama (HappyPuppyApps daytime/cozy light palette exception `[decided 2026-12-20]`)
- **Design Contract:** Read [docs/GAME_BRIEF.md](docs/GAME_BRIEF.md) before modifying gameplay, balance, art, or UI; respect `Keep` pins (tied to `sim/Tuning.kt`) and `Avoid` guardrails.

## Commands
Run Gradle with Android Studio's bundled JBR (or local Adoptium JDK 21 at `/Users/guy/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home` if Android Studio is not installed):
```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :core:test :app:testDebugUnitTest :app:assembleRelease
```
- Lint check: `./gradlew :app:lintDebug`
- Emulator verification: target `Pixel_10` explicitly with `-s emulator-5564` (or auto-picked free even port via `/Users/guy/dev/android/cicd/scripts/local-emulator-test.sh`; use `-read-only` for parallel instances). Never run bare `adb`, bare `./gradlew connectedDebugAndroidTest`, or install test builds on physical devices.

## Agent Workflow & Tooling
- Load workspace skills from `.agents/skills/` as needed (`android-game-brief`, `android-game-polish`, `android-emulator-verify`, `android-play-preflight`).
- Prefer local CI/CD via `/Users/guy/dev/android/cicd/scripts/local-ci.sh` (no GitHub Actions CI/CD workflows).

## Android & UX Best Practices
- Follow [../common_ui/STANDARDS.md](../common_ui/STANDARDS.md) for 3-tier icon-first buttons (`>= 48` virtual units touch targets, `>= 8` gap), tabular numerals, reduced motion, auto-pause on background, and overlay input isolation.
- Maintain daytime polarity on the Android 12+ system splash (`#DCEAF5` sky background) and dark slate-navy HUD pills (`#141D33` surface, `#F8FAFC` text, `>= 4.5:1` WCAG contrast).
- Keep minimal JNI-only `app/proguard-rules.pro` (no blanket `com.badlogic.gdx.**` `-keep` wildcards or `-dontwarn`) and API 35+ edge-to-edge theming in `app/src/main/res/values-v35/styles.xml`.
- Keep Android resource strings in `app/src/main/res/values/strings.xml` (`app_name`, `rate_app_subtitle`, `privacy_policy_url`).

## Architecture
- `:core` MUST have zero `android.*`, `androidx.*`, and `BuildConfig` imports.
- `core/src/main/kotlin/com/happypuppy/bastionsalvo/sim/` MUST have zero `com.badlogic.gdx.*` imports so `:core:test` runs deterministically on the JVM.
- Centralize all gameplay tuning constants in `core/src/main/kotlin/com/happypuppy/bastionsalvo/sim/Tuning.kt`.
- Keep `render()` allocation-free, re-enable `GL_BLEND` after `SpriteBatch.end()` before blended `ShapeRenderer` draws, and dispose all GPU/audio assets in `dispose()`.
- Never implement manual angle/power drag sliders or camera pan/zoom; fixed-screen `68x58` fort slots + Active Tactical Pause define the control contract.

## Testing
- `:app:testDebugUnitTest` depends on `:core:test` so local CI runs all pure-JVM simulation and tuning guard tests.
- `:app:testDebugUnitTest` runs `R8AndEdgeToEdgeGuardTest` and `LauncherIconAssetTest`.
- Future slices add `UiIconControlsTest`, ballistics/AI unit tests, and 100-match balance soak tests under `:core/src/test/`.

## Build, Versioning and Release
- Release builds stay unsigned when no keystore is configured (never fall back to debug signing).
- Override versions via `-PversionCode` / `-PversionName` (or `VERSION_CODE` / `VERSION_NAME` env vars); keep clean semver `versionName` (`1.0.0`).
- `copyAndroidNatives` extracts 16 KB aligned `arm64-v8a` and `x86_64` `.so` libraries into `app/src/main/jniLibs/` (`useLegacyPackaging = false`).
- `ndk.debugSymbolLevel = "SYMBOL_TABLE"` and `androidComponents` enforces `targetSdk >= 36` on release variants.

## Release and CI/CD (Linked Repos)
- Local CI/CD hub: `/Users/guy/dev/android/cicd` (`app-state.md`, `apps.json`, `scripts/local-*.sh`, `rex/pipeline.lua`).
- Sibling reference game: `../crater-command/` (same `:core` + `:app` + `:ios` libGDX 1.14.2 layout).

## Known Gaps
- Early scaffold only: core simulation engine, sprites/audio, HUD/modals, and `cicd/apps.json` registration are upcoming follow-up tickets.
- Starter launcher icons are clean procedural geometric brass-mortar/shield emblems pending final 16-bit art pass (`docs/store-assets/icon_512.png`, `ios/data/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png`, and `mipmap-*/ic_launcher_foreground.webp`).
- `docs/privacy.html` and Play Store screenshots are pending pre-release tickets.
