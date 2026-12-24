# Lipi Keyboard — Native Android IME (Kotlin + Jetpack Compose)

A local-first, offline Bangla & English Android keyboard built with Kotlin, Jetpack Compose, Jetpack DataStore, and Android's `InputMethodService`.

## Features Included (v1.0 — Review & Correction Pass)
- **Inline 4-Mode Switcher**: Switch directly between **Avro Phonetic (`অভ্র`)**, **Probhat (`প্রভাত`)**, **English QWERTY (`EN`)**, and **Emoji** right from the keyboard toolbar without opening Settings. Selected language and Bangla layout persist locally via Jetpack DataStore.
- **Avro-style Phonetic Bangla** (`AvroPhoneticEngine.kt`): Independently authored rule-based longest-match transliteration engine supporting independent vowels, dependent kars (কার), consonant aspirates, automatic hasanta conjuncts (যুক্তাক্ষর), y-phala, r-phala, reph, `rZ` ZWJ (`র‍্য`), chandrabindu, visarga, khanda-ta, Bangla numerals (`০–৯`), danda (`।`), and contextual disambiguation suggestions (`bhalobashi → ভালোবাসি`, `dhonnobad → ধন্যবাদ`, `onchol → অঞ্চল`, `bhasha → ভাষা`, `brishti → বৃষ্টি`, and more).
- **Probhat Bangla Layout** (`ProbhatLayout.kt`): Full normal & shifted Unicode layout verified against OpenBangla's `Probhat.json`, Bangla digit row, and dedicated kar & hasanta row.
- **English QWERTY & Symbols** (`EnglishQwertyLayout.kt`): Uppercase/lowercase, double-tap Caps Lock, two symbol pages including `৳`.
- **Emoji Panel** (`EmojiCatalog.kt`, `EmojiPanelView.kt`): Categorized emoji picker, searchable keywords, DataStore-persisted recently used emojis, and full theme parity across search bar, category buttons, and return key.
- **Four Selectable Design Styles** (`ThemeDefinitions.kt`, `KeycapSurface.kt`):
  - **Liquid Glass** — refractive translucent gradients, specular top highlight, crisp rim stroke, soft depth
  - **Glassmorphism** — frosted matte planes with uniform 1px perimeter borders
  - **Neumorphism** — soft extruded monochrome keycaps with paired light/dark directional shadows that invert on press
  - **Claymorphism** — sculpted matte pillow geometry with inner rim illumination and grounded underside shadow
- **Five Built-in Color Palettes**: Porcelain Mist, Midnight Slate, Padma Teal, Bengal Clay, Monsoon Ink.
- **Privacy & Security**: Zero `INTERNET` permission, only `VIBRATE` for optional haptic feedback. Password and sensitive fields automatically switch to direct English input with composing disabled.

## Audit Fixes Applied in This Revision
1. **Complete Gradle 8.11.1 Wrapper**: Added `gradlew`, `gradlew.bat`, and official `gradle/wrapper/gradle-wrapper.jar`.
2. **Probhat `z` / `Z` Swap Fixed**: Normal `z` now outputs **`য়`** and shifted `Z` outputs **`য`**, matching OpenBangla's `Probhat.json`.
3. **Avro `shch` / `shchh` / `ngch` & `rZ` ZWJ Fixed**: `shch` now produces **`শ্চ`** (with `shchh → শ্ছ` and `ngch → ঞ্চ`), and `rZ` checks `র` before the generic consonant rule so it produces **`র‍্য`** (`র + ZWJ + ্ + য`) instead of reph (`র্য`).
4. **Expanded Contextual Disambiguation**: Added 20 common ambiguous Banglish words to `CONTEXTUAL_DISAMBIGUATION`.
5. **IME Lifecycle & Mode Persistence Hardened**: `LipiInputMethodService` safely transitions `LifecycleRegistry.currentState` (`CREATED`, `RESUMED`, `DESTROYED`), guards `onUpdateSelection`, removes deprecated haptic flag, commits trailing space on suggestion pick, and persists active language + Bangla layout.
6. **Full 4-Theme Surface Parity**: Extracted `Modifier.lipiSurface(...)` in `KeycapSurface.kt` and applied it consistently to keys, function keys, toolbar mode chips, suggestion chips, emoji search box, category tabs, and `ABC` return key.

## How to Build the Debug APK

### Option A: Android Studio (Recommended)
1. Unzip this project and open the folder in **Android Studio Ladybug (2024.2+) or newer**.
2. Wait for Gradle Sync (JDK 17 and Android SDK 35 are required).
3. Connect an Android device (API 24+) or start an emulator.
4. Click **Run (`▶`)** or choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

### Option B: Command Line (Gradle Wrapper Included)
Ensure JDK 17 and `ANDROID_HOME` (with API 35 SDK & build-tools) are configured:

**macOS / Linux:**
```bash
# Run JUnit unit tests for Avro & Probhat engines
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

**Windows (PowerShell / CMD):**
```bat
gradlew.bat testDebugUnitTest
gradlew.bat assembleDebug
```

Output APK location:
`app/build/outputs/apk/debug/app-debug.apk`

Install onto a connected device:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Enabling Lipi Keyboard on Android
1. Open the **Lipi Keyboard** companion app.
2. Tap **Open Keyboard Settings** and enable **Lipi Keyboard (Bangla & English)**.
3. Tap **Switch Active Keyboard** and select **Lipi Keyboard**.

## Compatibility & Verification Note
- `AvroPhoneticEngine.kt` is an independently authored rule-based transliteration engine inspired by standard phonetic Bangla conventions. It is **not** a verbatim port of OmicronLab's Avro dictionary and does not claim 100% parity with every edge case in desktop Avro Keyboard.
- Core engine logic tests were mirrored and verified in TypeScript (`13/13` passing). Because the web build environment has no JDK 17, Android SDK, or emulator, Gradle compilation (`./gradlew assembleDebug`), Kotlin JUnit execution (`./gradlew testDebugUnitTest`), and real-device/emulator IME testing have **not** been executed here and must be run in Android Studio or a local Android SDK environment.
