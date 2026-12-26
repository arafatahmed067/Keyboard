# Lipi Keyboard — Native Android IME (Kotlin + Jetpack Compose)

A local-first, offline Bangla & English Android keyboard built with Kotlin, Jetpack Compose, Jetpack DataStore, and Android's `InputMethodService`.

## Features (v1.1 — Typewriter Edition + Smart Suggestions)
- **5 Selectable Design Styles** (`ThemeDefinitions.kt`, `KeycapSurface.kt`, `TypewriterVisuals.kt`):
  - **Typewriter** *(v1.1)* — modeled closely on [`The-habib/Typewriter`](https://github.com/The-habib/Typewriter) (MIT License): rounded machined studio aluminum-alabaster (or dark obsidian) deck, **17 CNC-milled vertical slots**, **17 gunmetal steel J-elbow levers** with striker fork yokes that kick on press, side struts, **twin helical Spacebar coil springs** + torsion crossbar + 4 slotted stabilizer feet, lathe-turned liquid chrome bezels, recessed porcelain-dish caps, deep carmine ruby **Backspace** with dark-maroon vector icon, Arvo slab-serif legends (with Noto Sans Bengali fallback), and crisp 44ms strike / 118ms spring return.
  - **Liquid Glass** — refractive translucent gradients, specular top highlight, crisp rim stroke, soft depth
  - **Glassmorphism** — frosted matte planes with uniform 1px perimeter borders
  - **Neumorphism** — soft extruded monochrome keycaps with paired light/dark directional shadows that invert on press
  - **Claymorphism** — sculpted matte pillow geometry with inner rim illumination and grounded underside shadow
- **Real Sampled Mechanical Typewriter Audio** (`TypewriterSoundEngine.kt`):
  - Bundles the 7 real sampled mechanical WAVs in `app/src/main/res/raw/` (`key_strike_1..4.wav`, `key_backspace.wav`, `key_space_return.wav`, `key_mode.wav` — MIT License, see `app/src/main/assets/TYPEWRITER_LICENSE.md`).
  - Plays via `SoundPool` on a dedicated `THREAD_PRIORITY_URGENT_AUDIO` `HandlerThread` on **finger DOWN** with overlapping streams; stays silent when phone is on silent or vibrate.
  - Selecting **Typewriter** the first time turns sound ON automatically; user's later choice is respected. Includes volume slider.
- **Offline Word Suggestions & Smart Typing** (`WordSuggestionEngine.kt`, `TypingHelpers.kt`):
  - Bundled MIT-licensed frequency word lists from **`hermitdave/FrequencyWords`** (OpenSubtitles 2018):
    - `app/src/main/assets/en_words.txt` (~5,980 cleaned English words + common contractions)
    - `app/src/main/assets/bn_words.txt` (4,000 Unicode Bangla words)
    - License details in `app/src/main/assets/WORDLIST_LICENSE.md`
  - **English**: live prefix suggestions + auto-correct on Space (**one Backspace** restores what you typed) + auto-capitalise sentence starts + double-space for `. `.
  - **Bangla (Probhat & Avro)**: suggest-only — **never** replaces your typed word automatically.
  - Separate on/off switches in Settings; automatically disabled in **password, email, and URL** fields.
- **All-Style Usability Fixes**:
  - Multi-touch independent pointer tracking (`awaitEachGesture`) for fast two-thumb overlapping typing with zero dropped letters.
  - Long-press types the hint character (including Probhat hints!).
  - Holding Backspace repeats and accelerates (`420ms` initial, `85ms → 36ms`).
  - Fixed Probhat **`।`** key to actually commit **`।`** (instead of `.`).
  - `rememberUpdatedState` keeps gesture callbacks fresh across mode/layout switches.
- **Interactive Companion App** (`CompanionScreens.kt`, `MainActivity.kt`):
  - Two-step Android setup, live tappable & audible style preview keyboard, sound volume slider, all smart-typing toggles, palette selector, height slider, and privacy/license info.
- **Privacy & Security**: Zero `INTERNET` permission, only `VIBRATE` for optional haptics, `allowBackup="false"`.

## Build the Debug APK via GitHub Actions
The repo root directly contains `settings.gradle.kts`, `gradlew`, `gradle/`, `app/`, and `.github/workflows/build-apk.yml`.
1. Push all files from this folder to your GitHub repository (`https://github.com/arafatahmed067/Keyboard`).
2. Open the **Actions** tab → **Build Lipi Keyboard APK** runs `testDebugUnitTest` and `assembleDebug` on JDK 17.
3. Click the green run → scroll to **Artifacts** → download **`lipi-keyboard-debug-apk`** and unzip to get **`app-debug.apk`**.

## Local Build (Android Studio / Command Line)
```bash
# macOS / Linux
./gradlew testDebugUnitTest assembleDebug

# Windows
gradlew.bat testDebugUnitTest assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## Compatibility & Verification Note
- `AvroPhoneticEngine.kt` is independently authored and does not claim 100% parity with OmicronLab's full desktop Avro dictionary.
- TypeScript mirrored tests and full file-by-file Kotlin import/type audit are run before packaging. Check the GitHub Actions run for the definitive JDK 17 / Android SDK 35 Gradle compilation, JUnit execution, and APK output.
