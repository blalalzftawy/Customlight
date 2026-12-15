# Changelog — Customlight

This document summarizes the modifications made in **Customlight** relative to upstream **Moonlight Android (`v12.2` / `versionCode 315`)**.

## Unreleased (Customlight Fork Enhancements)

### Branding, Theming & Build Identity
- Renamed application label to **Customlight** (`app_label` / `app_label_root`) and updated release `applicationIdSuffix` to `.unofficial` (`com.limelight.unofficial`).
- Added `CustomlightApplication` enabling Material You `DynamicColors` on Android 12+ (excluding the `Game` streaming surface activity) alongside Material 3 DayNight fallback palettes (`colors.xml` / `values-night/colors.xml`).
- Added custom adaptive and monochrome launcher icon assets (`customlight_icon_artwork.png`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`).

### Streaming & Input Features
- **Custom Stream Resolution:** Added `Custom` resolution preset with custom width/height input dialog, validation (`240px–8192px`, even values, 8K pixel cap, `MediaCodec` capability checks), and persisted preferences (`custom_res_width`, `custom_res_height`).
- **Three-Finger Quick Menu (`ThreeFingerMenuOverlay`):** Replaced immediate IME toggling on 3-finger tap with an interactive Quick Menu overlay inside `Game`.
- **Touch Control Profiles (`TouchControlProfileManager`, `TouchControlProfileStorage`, `TouchControlProfilesDialog`, `TouchControlProfileTransferHelper`):**
  - Added multi-profile saving, switching, and deletion.
  - Added independent **Off** mode (hide on-screen controls without erasing profiles) and live opacity slider (`0%–100%`).
  - Added validated JSON export/import via `Downloads/Customlight` (MediaStore / app-specific fallback), Clipboard/Paste JSON, and Storage Access Framework (from Settings), with Replace/Rename/Skip conflict handling.
  - Fixed vertical `ScrollView` touch scrolling inside `TouchControlProfilesDialog`.
- **Full PC Keyboard Overlay (`FullKeyboardView`, `FullKeyboardController`):** Added bottom-docked multi-touch PC keyboard with `F1–F12`, navigation keys, modifier hold & tap-latching, and automatic stuck-key release.
- **Mouse Cursor Speed (`MouseMotionScaler`):** Added a `0.5x–2.0x` (`0.1x` step, default `1.0x`) cursor speed slider in Input Settings applied with sub-pixel remainder tracking to relative mouse and trackpad deltas.
- **Native Windows Touchscreen Mode (`NativeTouchController`):** Added Virtual Desktop / Virtual Display session detection (including Resume lookup via disk `applist` cache and background host query fallback) and Quick Menu toggle to forward native multi-touch digitizer events (`LI_TOUCH_EVENT_*`) when supported by the host (`LI_FF_PEN_TOUCH_EVENTS`).

### Tests
- Added JVM / Robolectric test suites: `FullKeyboardControllerTest`, `MouseCursorSpeedTest`, `NativeTouchControllerTest`, and `TouchControlProfileManagerTest`.

> **GPL-3.0 Notice:** This changelog summarizes fork changes for documentation; prominent GPL-3.0 Section 5(a) modification notices (with date) are also included in the modified source files.
