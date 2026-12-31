# AGENTS.md

## Personal Order fork rules (apply before upstream guidance)

- FGA-PO uses the existing screen/template recognition and user-enabled Accessibility path.
  Do not add game-process or memory access, intercept or modify game traffic, VPN/CA
  mechanisms, account data collection, telemetry, INTERNET permission, auto-updates,
  or root/Shizuku capabilities. Existing optional paths are not extended by fork features.
- Keep the upstream history and MIT acknowledgements. Leave `master` as the upstream
  reference; use `main` only through reviewed PRs from `feature/*`, `fix/*`, or
  `upstream-sync/*`. No direct push, force push, unapproved merge or draft promotion.
- Keep upstream changes local to reviewable differences. Do not change another repository,
  overwrite existing work, or publish local configuration, data, credentials or internal documents.
- Preserve `io.github.typekmt.fga.po` and the upstream Kotlin namespace. For this fork,
  all release outputs must be unsigned; never load the inherited keys or create a
  distribution key in CI. The maintainer separately approves signing and device installation.
- GitHub-hosted free CI only; no changes to Actions activation, permissions, paid resources,
  or distribution configuration without maintainer approval. Legacy upstream publishing,
  translation and issue/comment workflows must remain retired. See [maintenance](docs/MAINTENANCE.md).
- Required checks include scripts/app/prefs unit testing, compileDebugKotlin, spotlessCheck,
  lint, unsigned Release build/manifest inspection and sync safety tests. Report results
  and missing environments separately, never imply successful device verification.

Path-specific guidance lives in [`docs/agents/`](docs/agents) so it is loaded only when relevant: read a guide when its trigger below matches. Copilot and Claude Code pick the same guides up automatically via stubs in `.github/instructions/` and `.claude/rules/` — see [`docs/agents/README.md`](docs/agents/README.md).

## What this is

Fate/Grand Automata (FGA) — an Android app that automates farming in the game *Fate/Grand Order*. It does **not** touch the game process: it reads the screen via MediaProjection, matches templates with OpenCV (plus Tesseract OCR), and taps/swipes through an AccessibilityService. Android 7+ (minSdk 24), no root required (root screenshots are an optional path).

## Topic guides — read before touching these paths

- **Any on-screen coordinate, any file in `scripts/.../locations/`, any template image added to `app/src/main/assets/`** — [`docs/agents/coordinates.md`](docs/agents/coordinates.md). Matching runs at 720p, coordinates are 1440p, and the X origin depends on aspect ratio.
- **`gradle/libs.versions.toml`, the Gradle wrapper, any `build.gradle.kts`** — [`docs/agents/dependencies.md`](docs/agents/dependencies.md). The AGP/Gradle/Kotlin/androidx bumps only succeed in one order; it also holds the JDK, bytecode-target and `compileSdk` pins.
- **Automation logic in `scripts/`, or the Hilt wiring in `app/di/` and `app/runner/`** — [`docs/agents/automation-scripts.md`](docs/agents/automation-scripts.md). Every run gets its own Hilt component, and `script()` never returns normally.
- **Any file in `app/src/main/assets/`** — [`docs/agents/servers-and-assets.md`](docs/agents/servers-and-assets.md). Template images are per-server with an `En` fallback; server choice and app language are independent.
- **Atlases, UI strings or fonts extracted from the game's APKs, or the skills that use them** — [`docs/agents/game-data.md`](docs/agents/game-data.md). They live in the private sibling repo `../FGO-game-data`, which documents its own refresh process.
- **Strings under `app/src/main/res/`** — [`docs/agents/translations.md`](docs/agents/translations.md). English strings live in `values/localized.xml`; translated `values-*` copies are maintained locally in this fork. Upstream POEditor upload is retired in Personal Order.
- **Any file in `.github/workflows/`** — [`docs/agents/github-workflows.md`](docs/agents/github-workflows.md). Changing a workflow's `uses:` lines, or adding, removing or renaming a workflow, must regenerate `actions.lock` with `gh actions-lock`.

## Build & test

```bash
./gradlew :app:compileDebugKotlin # Compiles the kotlin code for the android app.
./gradlew :scripts:test          # pure JVM script tests (JUnit + assertk + mockk)
./gradlew :scripts:test --tests '*SupportSelectionTest'          # single test class
./gradlew :scripts:test --tests '*SupportSelectionTest.someName' # single test method
./gradlew lint                   # abortOnError = false, so lint never fails the build
./gradlew dependencyUpdates      # ben-manes versions plugin
./gradlew spotlessApply          # format Kotlin with ktlint; PR builds fail on spotlessCheck
```

Everything builds on **JDK 21** via a Gradle toolchain pin; emitted bytecode stays at **Java 11**.

## Module layout and dependency direction

```
app  ──▶ scripts ──▶ libautomata
 └──▶ prefs ──▶ scripts
```

- **`libautomata/`** — pure JVM Kotlin (no Android deps). Game-agnostic automation primitives: `Region`, `Location`, `Size`, `Pattern`, `AutomataApi`/`StandardAutomataApi`, `ScreenshotManager`, `ImageMatcher`, `Clicker`, `Swiper`, `Waiter`, `Scale`, `GameAreaManager`, `EntryPoint`, `ExitManager`. Everything platform-specific is an interface (`ScreenshotService`, `GestureService`, `OcrService`, `PlatformImpl`, `PlatformPrefs`) implemented in `app`.
- **`scripts/`** — pure JVM Kotlin. All FGO knowledge: entry points, per-screen modules, coordinates, image names, prefs *interfaces*. This is where automation logic belongs, and it is host-testable precisely because it has no Android dependency — keep it that way.
- **`prefs/`** — Android library implementing the `I*Preferences` interfaces from `scripts` on top of `flow-preferences`. `PrefsCore` holds the raw `Pref<T>` delegates; `PreferencesImpl` adapts them to the script-facing interfaces.
- **`app/`** — Compose UI, Hilt wiring, the two services, and the Android implementations of the `libautomata` interfaces (`imaging/`, `accessibility/`, `root/`, `util/`).

## Repo conventions

- Kotlin is formatted by ktlint through Spotless, with its rules in `.editorconfig`: run `./gradlew spotlessApply` after changing Kotlin code. Claude Code does this in a Stop hook (`.claude/settings.json`).
- `kotlin.time.Duration` is used everywhere for waits.
- Hilt + KSP for DI; Compose (BOM-managed) with several `ExperimentalX` opt-ins already enabled in `app/build.gradle.kts`.
- Dependencies live in `gradle/libs.versions.toml` — always add/bump there, never inline coordinates.
- `wiki/` holds inherited upstream help. Publish changes only as repository documentation; automatic wiki publication is retired in Personal Order.
- Agent guidance: keep this file to what's true repo-wide and put path-specific rules in [`docs/agents/`](docs/agents), following [`docs/agents/README.md`](docs/agents/README.md).
