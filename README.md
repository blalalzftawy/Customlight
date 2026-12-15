# Customlight

**Customlight** is an unofficial, GPL-3.0 licensed Android fork of [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) (upstream base `v12.2` / `versionCode 315`) for low-latency PC game and desktop streaming from [Sunshine](https://github.com/LizardByte/Sunshine), [Apollo](https://github.com/ClassicOldSong/Apollo), or NVIDIA GameStream hosts.

> **Upstream Attribution Notice:** Customlight builds directly on top of Moonlight Android and `moonlight-common-c` by Cameron Gutman, Diego Waxemberg, Aaron Neyer, Andrew Hennessy, and contributors. Release builds apply the `.unofficial` `applicationIdSuffix` (`com.limelight.unofficial` for `nonRoot`; `com.limelight.root.unofficial` for `root`) as requested in upstream `app/build.gradle` so modified releases remain distinct from official Moonlight packages.

---

## Table of Contents

- [Overview & Problem Solved](#overview--problem-solved)
- [Features Added in Customlight](#features-added-in-customlight)
- [Core Moonlight Capabilities](#core-moonlight-capabilities)
- [Screenshots](#screenshots)
- [Technology Stack & Architecture](#technology-stack--architecture)
- [Requirements](#requirements)
- [Building from Source](#building-from-source)
- [Usage Guide](#usage-guide)
- [Configuration](#configuration)
- [External Dependencies & Services](#external-dependencies--services)
- [Known Limitations](#known-limitations)
- [Troubleshooting](#troubleshooting)
- [Credits & Third-Party Licenses](#credits--third-party-licenses)
- [License](#license)

---

## Overview & Problem Solved

While upstream Moonlight Android excels at standard gamepad and fixed-resolution game streaming, users streaming custom aspect-ratio mobile screens, virtual desktops, or keyboard/touch-heavy PC workflows often run into friction:

- Preset resolutions (720p, 1080p, 1440p, 4K) or a single "Native" option do not let users pick arbitrary validated resolutions (for example, `2400x1080` or custom aspect ratios).
- On-screen touch controls previously had only a single global layout without multi-profile switching, independent hide/Off toggling, or JSON backup/sharing.
- Tapping with three fingers during streaming opened Android's soft IME keyboard instead of quick stream tools or a full PC keyboard with modifiers (`Ctrl`, `Alt`, `Win`, `F1–F12`).
- Trackpad/mouse speed had no dedicated multiplier slider, and virtual desktop sessions (such as Apollo's **Virtual Display** / **Virtual Desktop**) lacked a toggleable native Windows multi-touch digitizer mode.

Customlight addresses those workflows while keeping Moonlight's native C/JNI streaming pipeline intact.

---

## Features Added in Customlight

- **Custom Stream Resolution**
  - Select **Custom** in **Settings → Basic Settings → Resolution** and enter exact width and height (`240px` to `8192px`, even dimensions, up to `7680x4320` total pixel budget).
  - Validates H.264 4K+ limits, display bounds / hardware `MediaCodec` video capabilities (AVC, HEVC, AV1) both when saving settings and before stream startup.
- **Material You & Material 3 DayNight Theming**
  - `CustomlightApplication` applies Material 3 Dynamic Colors (`DynamicColors`) on Android 12+ while falling back to a DayNight Material 3 palette on older Android versions (`values/colors.xml` & `values-night/colors.xml`).
  - Excludes the streaming surface `Game` activity from dynamic theming to avoid extra overdraw.
  - Custom adaptive launcher icon and monochrome themed icon (`ic_launcher`, `ic_launcher_round`, `ic_launcher_monochrome`).
- **Three-Finger Quick Menu (`ThreeFingerMenuOverlay`)**
  - Tapping the stream with three fingers opens a compact overlay menu instead of forcing Android's IME keyboard open.
  - Provides instant access to **Touch Control Profiles**, **Full Keyboard**, and (when streaming a **Virtual Display** or **Virtual Desktop** session) **Touchscreen Mode**.
- **Touch Control Profiles & Opacity Management**
  - Save multiple named touch control layouts independently (`TouchControlProfileManager` backed by `OSC_PROFILES` `SharedPreferences`).
  - **Off Mode:** Hide all on-screen touch controls without deleting saved layouts.
  - **Live Opacity Slider:** Adjust on-screen control opacity (`0%–100%`) directly from the profiles dialog.
  - **Export & Import JSON:** Export single or all profiles, and import from `Downloads/Customlight` (via zero-permission `MediaStore.Downloads` on Android 10+ or app-specific Downloads fallback), Clipboard / Paste JSON, or system Files app (Storage Access Framework in Settings), complete with schema validation and **Replace / Rename / Skip** conflict handling.
- **Full PC Keyboard Overlay (`FullKeyboardView` / `FullKeyboardController`)**
  - Bottom-docked QWERTY keyboard with `Esc`, `F1–F12`, navigation/arrow keys, `Ctrl`, `Alt`, `Shift`, and `Win/Meta` without triggering Android's system IME.
  - Supports multi-touch key holds, modifier tap-to-latch, Shift/Caps Lock visual labels, and automatic stuck-key release on dismissal.
- **Mouse Cursor Speed Multiplier (`MouseMotionScaler`)**
  - Configurable **Mouse Cursor Speed** slider in **Settings → Input Settings** (`0.5x` to `2.0x` in `0.1x` increments, default `1.0x`).
  - Applies scaling to relative mouse/trackpad deltas while preserving sub-pixel fractional remainders across consecutive events.
- **Native Windows Touchscreen Mode (`NativeTouchController`)**
  - Automatically detects Virtual Desktop sessions (matching both `Virtual Display` used by Apollo and `Virtual Desktop`, including session resume via disk `applist` cache and live host lookup fallback).
  - Lets users toggle real multi-touch digitizer events (`LI_TOUCH_EVENT_DOWN/MOVE/UP/CANCEL_ALL`) via the Quick Menu when supported by the host (`LI_FF_PEN_TOUCH_EVENTS`), while reserving 3-finger taps to reopen the Quick Menu.

---

## Core Moonlight Capabilities

Customlight retains upstream Moonlight Android functionality:

- Hardware-accelerated H.264, H.265 (HEVC), and AV1 video decoding (including HDR10 where supported by device and host).
- Stereo, 5.1, and 7.1 Opus audio streaming.
- Local and remote PC discovery via mDNS (`JmDNS` / Android `NsdManager`), STUN WAN address resolution, Wake-on-LAN, and certificate-pinned pairing.
- Physical USB/Bluetooth gamepads, motion sensors, rumble, keyboard, mouse capture, stylus, Picture-in-Picture, and Android TV Leanback support.

---

## Screenshots

> **Placeholder Notice:** Screenshot files are not committed to this repository yet. Add captured PNGs under `docs/screenshots/` and insert standard Markdown image links (`![Label](docs/screenshots/...)`) before publishing a release.

| Screen | Planned Asset Path |
| --- | --- |
| Home & PC Discovery | `docs/screenshots/pc-view.png` |
| Settings (Custom Resolution & Mouse Speed) | `docs/screenshots/settings.png` |
| 3-Finger Quick Menu & Touchscreen Mode | `docs/screenshots/quick-menu.png` |
| Touch Control Profiles & Full Keyboard | `docs/screenshots/full-keyboard.png` |

---

## Technology Stack & Architecture

- **Languages:** Java (Android app & UI, Java 17 target with core library desugaring), C (`moonlight-common-c`, JNI bridge, `evdev_reader`), XML (resources/preferences).
- **Build System:** Gradle (`9.7.1` wrapper), Android Gradle Plugin (`9.4.0`), `ndk-build` (`app/src/main/jni/Android.mk`).
- **SDK Targets:** `minSdk 21` (Android 5.0), `targetSdk 36`, `compileSdk 37`, `ndkVersion 29.0.14206865`.
- **Key Components (`app/src/main/`):**
  - `com.limelight.Game`: Main streaming surface, decoder lifecycle, connection callbacks, touch/mouse/controller routing, and Quick Menu / Full Keyboard overlay host.
  - `com.limelight.PcView` & `com.limelight.AppView`: Host discovery/management and app launcher views.
  - `com.limelight.nvstream.*`: HTTP/HTTPS pairing & app queries (`NvHTTP`, `PairingManager`), `NvConnection`, and `MoonBridge` JNI interface.
  - `com.limelight.preferences.*`: `PreferenceConfiguration`, `StreamSettings`, `SeekBarPreference`, and resolution/speed validators.
  - `com.limelight.binding.input.*`: `MouseMotionScaler`, `NativeTouchController`, `RelativeTouchContext`, `TouchControlProfileManager`, `TouchControlProfileStorage`, and `VirtualController`.
  - `com.limelight.ui.*`: `ThreeFingerMenuOverlay`, `TouchControlProfilesDialog`, `TouchControlProfileTransferHelper`, `FullKeyboardView`, `FullKeyboardController`.
  - `jni/moonlight-core/`: `simplejni.c`, `callbacks.c`, `minisdl.c`, and `moonlight-common-c` git submodule.

---

## Requirements

### Runtime Requirements (End Users)
- **Android Device:** Android 5.0 (API 21) or higher (`nonRoot` build recommended for Android 8.0+ native mouse capture; `root` flavor is capped at `maxSdk 25`).
- **Host PC:** A Windows/Linux/macOS host running [Sunshine](https://github.com/LizardByte/Sunshine), [Apollo](https://github.com/ClassicOldSong/Apollo), or NVIDIA GameStream on the same LAN or reachable over the internet/VPN.
  - **Native Touchscreen Mode** requires a host supporting native touch digitizer events (e.g., Apollo) and streaming a **Virtual Display** or **Virtual Desktop** session.

### Development Requirements (Building from Source)
- **JDK 17+** (CI workflow configures Temurin JDK; Gradle `compileOptions` targets Java 17).
- **Android Studio / Android SDK** (`compileSdk 37`, `targetSdk 36`).
- **Android NDK** (`29.0.14206865`).
- **Git** (to initialize `moonlight-common-c` and nested `enet` / `nanors` submodules).
- **Internet access during first build** (Gradle `:app:setupDeps` downloads `moonlight-android-deps.zip` `v1` into `libs/`, providing prebuilt `libopus` and `libcrypto`/OpenSSL static libraries linked by `Android.mk`).

---

## Building from Source

1. **Clone with submodules:**
   ```bash
   git clone --recursive https://github.com/blalalzftawy/Customlight.git
   cd Customlight
   ```
   *(If already cloned without `--recursive`, run `git submodule update --init --recursive`.)*

2. **Configure Android SDK / NDK paths (if not set via `ANDROID_HOME` / `ANDROID_SDK_ROOT`):**
   Create a local `local.properties` file (never commit this file):
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ndk.dir=/path/to/Android/Sdk/ndk/29.0.14206865
   ```

3. **Run unit tests (JVM / Robolectric):**
   ```bash
   ./gradlew :app:testNonRootDebugUnitTest
   ```
   Current unit test suites verify `FullKeyboardController`, `MouseCursorSpeed` (`MouseMotionScaler` & `PreferenceConfiguration`), `NativeTouchController` (multi-touch normalization, `Virtual Display`/`Virtual Desktop` detection, resume cache lookup, Quick Menu layout), and `TouchControlProfileManager` (save/apply/delete/Off/JSON export-import).

4. **Build APKs:**
   - Debug APK:
     ```bash
     ./gradlew :app:assembleNonRootDebug
     ```
   - Unsigned Release APK (`com.limelight.unofficial`):
     ```bash
     ./gradlew :app:assembleNonRootRelease
     ```
     Sign and zipalign the release APK with your own Android release keystore using `zipalign` and `apksigner` before installing or distributing.

---

## Usage Guide

1. **Pair Your PC:** Open Customlight, select your host discovered on LAN (or add IP manually), and enter the displayed PIN in Sunshine / Apollo.
2. **Custom Resolution:** Open **Settings → Basic Settings → Resolution**, select **Custom**, and enter width × height (even numbers between `240` and `8192`).
3. **Mouse Cursor Speed:** Open **Settings → Input Settings → Mouse Cursor Speed** and drag between `0.5x` and `2.0x` (default `1.0x`).
4. **In-Stream Quick Menu:** While streaming, tap anywhere with **three fingers** to open the Quick Menu:
   - **Touch Control Profiles:** Save your current touch layout, switch profiles, toggle **Off** mode, drag live **Touch Control Opacity**, or export/import JSON profiles.
   - **Full Keyboard:** Open the floating bottom PC keyboard with `F1–F12` and combinable modifiers.
   - **Touchscreen Mode** *(Virtual Display / Virtual Desktop only)*: Switch between standard Mouse/Touchpad mode and direct multi-touch Windows digitizer input. Use a quick 3-finger tap anytime to reopen the Quick Menu.

---

## Configuration

- **App Settings:** Stored locally in Android `DefaultSharedPreferences` (including `list_resolution`, `custom_res_width`, `custom_res_height`, `seekbar_mouse_cursor_speed`, `seekbar_osc_opacity`).
- **Touch Control Profiles:** Stored locally in `OSC_PROFILES` `SharedPreferences`, with optional user-initiated JSON export/import.
- **No Cloud Account or API Key Required:** All streaming, pairing, and profile storage happens directly between your Android device and your PC host.

---

## External Dependencies & Services

### Runtime Libraries
- `org.bouncycastle:bcprov-jdk18on` & `bcpkix-jdk18on` — TLS/RSA pairing certificate generation & crypto
- `com.squareup.okhttp3:okhttp` — HTTP/HTTPS communication with host PC (`NvHTTP`)
- `org.jmdns:jmdns` — mDNS host discovery on local networks
- `com.google.android.material:material` — Material 3 & Material You `DynamicColors` theming
- `org.jcodec:jcodec` — H.264/HEVC SPS/PPS bitstream parsing/modification
- `com.github.cgutman:ShieldControllerExtensions` — NVIDIA Shield controller extension bindings
- `com.android.tools:desugar_jdk_libs` — Java library desugaring for older Android API levels (paired with `desugar_jdk_libs_configuration`)
- Prebuilt native static libraries fetched by Gradle `:app:setupDeps` from `moonlight-stream/moonlight-mobile-deps` (`v1`): `Opus` `1.6.1` (`libopus`) and `OpenSSL` `4.0.2` (`libcrypto`) — note the upstream archive also unpacks `libexpat` `2.11.0`, though `app/src/main/jni/moonlight-core/Android.mk` does not link it
- Embedded native code: `moonlight-common-c`, `enet`, `nanors`, `evdev_reader` (`root` flavor), SDL joystick ID helpers (`minisdl.c`/`usb_ids.h`), and Valve controller list (`controller_list.h`/`controller_type.h`)

### Optional External Network Endpoints (Inherited from Upstream Moonlight)
- `android.conntest.moonlight-stream.org` — Used only when running manual **Test Network Connection** diagnostics.
- `stun.moonlight-stream.org:3478` — Used for optional STUN external WAN IP discovery.
- `moonlight-stream.org` / `github.com/moonlight-stream/moonlight-docs` — Opened only when the user selects Help / Setup Guide / Privacy Policy links.

*(No proprietary analytics, ads, cloud database, or AI API services are compiled into or called by the app.)*

---

## Known Limitations

- **Touchscreen Mode Scope:** The **Touchscreen Mode** button in the Quick Menu is intentionally enabled only during **Virtual Display** / **Virtual Desktop** sessions and requires a compatible host supporting `LI_FF_PEN_TOUCH_EVENTS` (such as Apollo). Standard game or physical desktop sessions keep traditional Mouse/Touchpad input.
- **SAF File Picker During Streaming:** Android's Storage Access Framework (`Files` app picker) is available in **Settings → On-screen controls → Touch Control Profiles**, whereas during an active stream import/export uses `Downloads/Customlight` or Clipboard/Paste JSON so the stream does not lose foreground focus.
- **No Automated Host Display Mode Switching:** Customlight does not send host display-topology switch requests (such as forcing Windows "Second screen only"); host virtual display behavior is managed on the host side (e.g., Apollo).
- **Upstream CI / Metadata Files:** `.github/workflows/ci.yml`, `.github/ISSUE_TEMPLATE/`, and `fastlane/` still reflect upstream Moonlight defaults and should be customized if you enable GitHub Actions, issue tracking, or F-Droid/Play metadata on your fork.

---

## Troubleshooting

- **Build fails with `Missing prebuilt dependencies in libs/`:** Ensure internet access is available and run `./gradlew :app:setupDeps` (or `./gradlew :app:assembleNonRootDebug` which triggers it automatically).
- **Build fails in `jni/moonlight-core`:** Verify `git submodule update --init --recursive` has populated `app/src/main/jni/moonlight-core/moonlight-common-c` and Android NDK `29.0.14206865` is installed.
- **Touchscreen Mode shows "Host does not support native touch input":** Verify you are connected to a host with native touch support enabled (such as Apollo's touch/pen input option) and streaming a Virtual Display / Virtual Desktop session.
- **Custom resolution fails validation:** Ensure width and height are even integers (`>= 240`, `<= 8192`, total pixels `<= 7680x4320`), and switch Video Codec from `Force H.264` if exceeding `4096px` on either dimension.

---

## Credits & Third-Party Licenses

- **Upstream Project:** [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) by Cameron Gutman, Diego Waxemberg, Aaron Neyer, Andrew Hennessy, and the Moonlight team.
- **Third-Party Notices:** See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for a full breakdown of embedded C libraries, prebuilt native binaries, and Gradle dependencies.

---

## License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [`LICENSE.txt`](LICENSE.txt) for the full license text.

Because Customlight is a derivative work of Moonlight Android and `moonlight-common-c` (both licensed under GPL-3.0), any distribution of modified sources or compiled builds (including non-commercial APKs) must comply with the GNU GPL v3.0, including preserving copyright notices, carrying Section 5(a) modification notices, and making the complete Corresponding Source (including `moonlight-common-c` and native dependency build scripts from `moonlight-stream/moonlight-mobile-deps`) available.
