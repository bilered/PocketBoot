# PocketBoot Development Progress

## Current Milestone: v4.12.0 (r9) — Post-r8 Deep Recheck Fixes (`versionCode = 43`)
- **Fixed in `v4.12.0-r9`:**
  - `WindowsCustomization`: fixed `.offset`-before-`.pointerInput` drag jitter by switching to `.pointerInput` -> `.graphicsLayer(translationX/Y)`, added `LaunchedEffect(presets)` hover cleanup, and added long-press info to all remaining switches.
  - `WindowsImageBuilder` & `OtgUsbFlasher`: wrapped `inspectingEditions`, `winLoadingEditions`, and `linuxProbingIso` in `try/finally` so Build/Flash CTAs can never deadlock.
  - `SystemTweaksScreen`: replaced `"Recommended"` pill on `Standard` chip with 6 dp green dot; `MainActivity`: dedicated `refreshingDrives` for `PullToRefreshBox`; `DownloadScreen`: duplicate repo feedback; `VentoyPersistenceHelper`: delegated `guessStyleForIso` to `LinuxImageBuilder.recommendedPersistenceStyle`; `SettingsScreen`: long-press info on thermal & wake-lock switches.

## Previous Milestone: v4.12.0 (r8) (`versionCode = 43`)
- **Implemented in `v4.12.0-r8`:**
  - Windows presets `FlowRow` above Preview XML (left) / Save Preset (right); uniform saved preset chips with long-press hover + drag-to-trash; 4-toggle Win 11 Bypasses preset; removed `Privacy + Local` and removed `HideFileExt` from QoL bundle; copyable `SelectionContainer` + Copy button in Preview XML sheet; disabled Build/Flash while inspecting Windows editions.
  - Permanently unified `UnifiedDriveNameField` (no Custom/Sync toggle); renamed Linux persistence styles with `Auto` badge & `recommendedPersistenceStyle()`; fixed clipped labels (`Extracted FAT32`, 2-line sheet titles); Option A 6 dp green dot on Latest Windows version pills.
  - Solid continuous `SolidDownloadProgressBar` + compact 4-column filling `CompactChunkGrid` + pinned Inspector action bar + `1.22x` sparkline headroom.
  - Upgraded Catalog Repositories `ModalBottomSheet` (Paste, Test & Add validation, Copyable JSON Example, Sync All), `FeatureInfoBottomSheet` long-press info across builders/Home/Settings, `PullToRefreshBox` on Drives & Catalog, and animated card states + haptics.

## Previous Milestone: v4.12.0 (r6–r7) (`versionCode = 43`)
- **Fixed in `v4.12.0-r6`:**
  - `FastIsoDownloader`: raised sidecar parser cap to `MAX_WORK_STEAL_CHUNKS` (24) with 20-chunk JUnit test, reset `activeChunkRanges` on start/completion, paused chunk status update, clean queue service handoff, and `autoMount = false` default.
  - `DownloadsScreen`: reset `showInspectorSheet` when download ends; `MainActivity`: include queue in `hasTransferActivity` and use `PocketSmartIcons` on `MountProtocolSheet` & `RootFileBrowserSheet`.
  - Builders & Prefs: eliminated Drive Name / Volume Label overwrite & 1-char lag; added `AnimatedContent` to `VentoyManagerSheet` tabs & `WindowsDownloadSheet` sources; uniform MS CDN architecture card; backup JSON round-trip for `preferredWindowsSource`/`preferredWindowsArch`.

## Previous Milestone: v4.12.0 (r5) (`versionCode = 43`)
- **Implemented in `v4.12.0-r5`:**
  - Restored dynamic multicolor semantic icons + centralized `PocketSmartIcons` across Drives, Catalog, Settings, Quick Dock, OTG Source Picker, and all headers/sheets.
  - Fixed Catalog tab re-opening Repositories dialog via one-shot nonce consumption; added `PocketAnimatedScreenContent` + Downloads overlay `AnimatedVisibility` + `animateFloatAsState` progress.
  - Enforced **Stock (0 tweaks)** default for Windows customization (plus 1-tap preset chips) and **Auto-mount OFF** default across all 6 flows; removed default `Download` folder from `scanDirs` and added visual `Browse…` picker in `FirstLaunchFolderDialog`.
  - Centered GPT/MBR & Linux builder option cards; unified Drive Name & USB Volume Label via `UnifiedDriveNameField`; unified `WindowsArchitectureSelector` (`x64` → `x86` → `ARM64`) across NTriver & MS CDN with persisted source/arch prefs.
  - Upgraded `FastIsoDownloader` + `DownloadsScreen` with tappable Download Inspector (Segmented Chunk Map, 24-sample Speed Sparkline, per-chunk telemetry, 1-tap Refresh URL, Copy URL), IDM-style tail-chunk work-stealing, and FIFO Download Queue.

## Previous Milestone: v4.12.0 (r1–r4) (`versionCode = 43`)
- **Implemented across Waves 1–3 (`v4.12.0`):**
  - Fixed `PB-BUG-U01` (`NtriverCatalog` 40+ locale mappings, non-table heading + SHA-256 sweep, `(Version, Edition)` grouping).
  - Introduced unified `Theme.kt` + `BuilderComponents.kt` primitives (`PocketScreenTopBar`, `PocketStickyBottomBar`, `PocketSegmentedControl`, `PocketToggleRow`, `PocketGroupedCard`, `PocketSourcePickerRow`, shared Partition/FS/Linux/Customization composables).
  - Eliminated all 18 double-clickable `PocketSwitch` TalkBack traps, promoted `Create Multi-Boot` and `Root File Browser` to full-screen non-sliding screens, pinned sticky footers across all builders/flashers, fixed all 4 OTG UX/logic bugs, unified main 3 tabs + Settings monochrome groups, and added Paste-to-Compare SHA-256 & `DiagnosticsSheet` Stay Awake quick-fix.

## Previous Milestone: v4.11.0 (r9) — Wave 7 Final Polish (Accessible Switch, Reduced Motion, Home LazyColumn, All Scrollable Dialogs & Pinned CI Actions)
- **Wave 7 r8–r9 Implemented (`v4.11.0`, `versionCode = 42`):**
  - Fixed `NtriverCatalog` build/date regex word-boundary extraction on underscore filenames, layered shared `SnackbarHost` over `DownloadsScreen` with active-download clobber guard and `Dispatchers.IO` offloading.
  - Upgraded `PocketSwitch` (`48.dp` + `Role.Switch`), added `LocalReducedMotion`, migrated `HomeScreen` to keyed `LazyColumn` with empty-state CTAs, made all `13` remaining `AlertDialog`s scrollable, unified `36.dp` builder top bars, removed unused `@OptIn` annotations, added `Clear Activity Log` confirmation & busy-dismiss guards, and pinned all 4 GitHub Actions to verified commit SHAs.

## Previous Milestone: v4.11.0 (r7) — Wave 7 Complete (Dedicated Downloads Screen, Non-Sliding Pickers/Builders, Build+Date & Full WCAG AA)
- **Wave 7 r7 Implemented (`v4.11.0`, `versionCode = 42`):**
  - Added dedicated full-screen `DownloadsScreen.kt` with adaptive TopAppBar Active Downloads pill (all 3 tabs when active/resumable/done; Catalog icon when idle), decluttered `DownloadScreen.kt` Catalog, and added Snackbar `View` action.
  - Promoted `WindowsDownloadSheet`, `OtgFlasherSheet`, `WindowsBuilderSheet`, `LinuxBuilderSheet`, and `VentoyManagerSheet` to full-screen non-sliding screens with sticky bottom bar / searchable language picker on `WindowsDownloadSheet`.
  - Replaced `"Available ISOs"` with `NtriverCatalog.formatBuildWithDate()` (`26300.9974 · Nov 2026`) and `BUILD & DATE` 2-line display, added WCAG 2.1 AA accent solver across all 6 swatches × 3 modes, scrollable `Confirm Destructive Flash` dialog, and confirmations for **Reset Normal USB** and **Multi-Boot ISO Remove**.

## Previous Milestone: v4.11.0 (r2) — Wave 7 Complete (Security, USB Safety, UI/UX WCAG AA, Performance & CI Hardening)
- **Wave 7 r2 Audit Remediation Implemented (CI & Hardware Verification Pending) (`v4.11.0`, `versionCode = 42`):**
  - Fixed P0 `UsbBuildService.onTimeout()` symbol (`cancelActiveBuild(this)`), sequenced native cancel before job cancel, fixed `UsbKeepAliveService` `START_STICKY` null-intent recovery, upgraded `FastIsoDownloader` to `AtomicLongArray` + atomic `.pbmeta` writes, checked OTG flush exit codes, and added `major:minor` + `512 B` details to `FLASH` confirmation.
  - Recalibrated Light/Dark/AMOLED palettes to pass **WCAG 2.1 AA (`>= 4.5:1`)** across all semantic pairs, upgraded `bounceClick` (`LocalIndication` + `Role.Button`), removed all 9 gradients & 2 raw emojis, lifted all `IconButton`s to `44.dp` and micro-labels to `>= 11.sp`, migrated `DownloadScreen` & `SystemTweaksScreen` to keyed `LazyColumn`s, added `rememberSaveable` + `BackHandler`, pinned Ventoy `v1.1.18` in CI, and added WCAG contrast + atomic sidecar JVM unit tests.
- **Wave 7 Implemented (CI & Hardware Verification Pending) (`v4.11.0`, `versionCode = 42`):**
  - **Security & USB Safety (`ShellSafety.kt`, `OtgUsbFlasher.kt`, `DriverPackManager.kt`, `UsbGadgetEngine.kt`, `VentoyImageBuilder.kt`, `AppPrefs.kt`, `AppUpdateChecker.kt`, `FastIsoDownloader.kt`):** Centralized `shellQuote()` across 12 modules, added 10-layer OTG physical identity lock (`devMajorMinor` + size/vendor/model), hardened archive extraction/deletion against symlinks & traversal, enforced HTTPS downgrade protection, and sanitized backup imports & updater links.
  - **Android 14/15 Lifecycle & Design System (`UsbBuildService.kt`, `UsbKeepAliveService.kt`, `FastIsoDownloader.kt`, `Theme.kt`, `MainActivity.kt`, `SettingsScreen.kt`):** Bounded WakeLock timeouts, Android 15 `onTimeout()` handlers, post-move `.iso.zip` verification before source deletion, and `PocketColors.onBrightSurface` token cleanup.
  - **CI & Test Hardening (`.github/workflows/build-apk.yml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `Wave7ProductionReadinessTest.kt`):** Least-privilege CI permissions, all-10 native binary verification gate, `lintDebug`, APK SHA-256 output, ProGuard rules, and 10th JUnit suite.

## Previous Milestone: v4.10.0 — Wave 6 (NTriver Direct Windows Archive & Downloader Hardening)
- **Wave 6 Complete (`v4.10.0`, `versionCode = 41`):**
  - **NTriver Direct Windows Archive (`NtriverCatalog.kt`, `WindowsDownloadSheet.kt`, `DownloadScreen.kt`):** Added NTriver Archive as default tab (with Microsoft CDN preserved as Tab 2 on Win 11/10/8.1) and expanded Windows cards to 6 families (**Windows 11**, **Windows 10**, **Windows 10 / 11 LTSC**, **Windows 8.1**, **Windows 7 SP1**, **Windows Server 2025/2022/2019**) with official SHA-256 auto-verification, MS Static Link priority, dynamic GitHub Markdown fallback, and partial-language previous-month shortcut.
  - **Turbo Downloader & Security Hardening (`FastIsoDownloader.kt`, `network_security_config.xml`):** Host-scoped redirect cookies, `Mutex` single-flight expired-URL refresh on resume & `401/403/404/410`, verified `206` range probe, strict HTTPS on `ntriver.org`, and RTM `windows_7`/`_x32`/`serverdc` detection.
  - **Wave 6 JVM Unit Tests (`Wave6NtriverTest.kt`):** 9th JUnit suite verifying parsers, clutter filtering, JSON validation, cookie isolation, and fail-closed guards.

## Previous Milestone: v4.9.0 — Wave 5 (Direct-Mode USB-C OTG Upgrade — 4 Modes)
- **Wave 5 Complete (`v4.9.0`, `versionCode = 40`):**
  - **Direct 4-Mode USB-C OTG Flasher (`OtgUsbFlasher.kt`, `DiskPartitioner.kt`, `WindowsImageBuilder.kt`, `LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`):** Direct-to-pen-drive **Direct Windows USB** (full tweaks, `boot.wim` bypass, Driver Packs), **Direct Linux + Persistence** (Extracted FAT32 / Hybrid DD + dynamic ext4 persistence), **Direct Multi-Boot USB** (full-capacity physical Multi-Boot + tweaks/drivers), and **Raw / Streaming DD**, with **0 GB phone `.img` overhead**.
  - **9-Layer Anti-Brick Protection:** Adds `512 B` sector guard, multi-namespace `sm unmount`, `4 MiB` head + `2 MiB` tail wipe, silent `losetup` + `rereadpt` fallback, `2 TiB` MBR lock, live disconnect watchdog, and safe-to-unplug write-cache flush.
  - **Wave 5 JVM Unit Tests (`Wave5OtgRufusTest.kt`):** 8th JUnit suite covering fixed-disk GPT/MBR layouts, 2 TiB/4Kn guards, and `sm` volume isolation.

## Previous Milestone: v4.8.0 — Wave 4 (Compressed Image Engine & Physical USB-C OTG Pen Drive Flasher)
- **Wave 4 Complete (`v4.8.0`, `versionCode = 39`):**
  - **Compressed Image Engine (`CompressedImageEngine.kt`, `build-apk.yml`):** Bundled static ARM64 `libzstd.so` + `lib7zzs.so` background extraction for `.img`/`.iso` `.xz`/`.gz`/`.zst` archives with gzip wrap guard, live 256 MB storage floor monitor, atomic temp-file swap, and mount/combo isolation.
  - **Physical USB-C OTG Pen Drive Flasher (`OtgUsbFlasher.kt`, `UsbBuildService.kt`, `MainActivity.kt`):** 7-layer anti-brick sysfs + `/proc/mounts` lock, clean `vold` unmount gate, raw + streaming compressed flash, `/sys/block/<dev>/stat` progress, Head+Tail / Full SHA-256 read-back verification, and typed `FLASH` confirmation.
  - **Wave 4 JVM Unit Tests (`Wave4FeaturesTest.kt`):** Unit tests for compressed format/size parsing and 10-case OTG anti-brick matrix.
  - *(USB HID BIOS Hotkey Helper omitted per project owner decision.)*

## Previous Milestone: v4.7.2 — Wave 3 (Driver Pack Library & Dual-LUN Quick-Mount Combos)
- **Wave 3 Complete (`v4.7.2`, `versionCode = 38`):**
  - **Storage & Wi-Fi Driver Pack Manager (`DriverPackManager.kt`, `WindowsImageBuilder.kt`, `VentoyImageBuilder.kt`, `SettingsScreen.kt`):** Reusable folder/`.zip`/`.7z` driver library with `.inf` validation, auto-categorization, multi-pack selection in Windows USB & Multi-Boot builders, and Settings library sheet.
  - **Dual-LUN Quick-Mount Combos (`AppPrefs.kt`, `UsbGadgetEngine.kt`, `MainActivity.kt`):** Atomic single-rebind `mountDualLunCombo()`, backup JSON persistence, and Home quick-mount bar + combo creator sheet.
  - **Wave 3 JVM Unit Tests (`Wave3FeaturesTest.kt`):** Unit tests covering Driver Pack sanitization/categorization, Dual-LUN backup round-trip, and Dual-LUN path validation.
  - *(Opt-In Wi-Fi Auto-Connect excluded per project owner request.)*

## Previous Milestone: v4.7.1 — Wave 2 (Multi-Boot Power Features & On-Phone `.img` Explorer)
- **Wave 2 Complete (`v4.7.1`, `versionCode = 37`):**
  - **Linux Persistence Inside Multi-Boot Drives (`VentoyPersistenceHelper.kt`, `VentoyImageBuilder.kt`):** Per-ISO 1–16 GB ext4 `.dat` persistence (`casper-rw` / `persistence.conf`) wired into `ventoy.json` with fail-closed space checks and clean removal.
  - **Boot Menu Aliases, Timeout & Built-In GRUB Themes (`VentoyThemeCatalog.kt`, `VentoyImageBuilder.kt`):** Per-ISO `menu_alias`, `VTOY_MENU_TIMEOUT`, and Stock / PocketBoot Dark / High-Contrast GRUB2 themes preserving all sibling JSON sections.
  - **Per-ISO Multi-Template Windows Tweak Profiles (`VentoyImageBuilder.kt`):** Assign 0 (Stock), 1, or multiple built-in/custom presets per Windows 10/11 ISO selectable at PC boot time.
  - **Direct `.img` File Explorer (`ImageLoopExplorer.kt`, `MainActivity.kt`):** On-phone GPT/MBR/Raw Partition 1 file manager (browse, import, export, mkdir, delete) with mounted-to-PC guard & guaranteed cleanup.
  - **Wave 2 JVM Unit Tests (`VentoyWave2Test.kt`):** 5 new test cases covering Wave 2 engines.

## Previous Milestone: v4.7.0 — Wave 1 (Background Build Service, Live Telemetry, In-App Updater & JVM CI Tests)
- **Wave 1 Complete (`v4.7.0`, `versionCode = 36`):**
  - **Foreground USB Build Service (`UsbBuildService.kt`, `NotificationHelper.kt`, `MainActivity.kt`):** App-scoped `UsbBuildManager` + `UsbBuildService` (`specialUse` FGS + `PARTIAL_WAKE_LOCK`) with live notification, notification Cancel button (`UsbBuildActionReceiver`), completion notification, and compact Home progress banner.
  - **Upgraded Live USB Transfer Telemetry (`MainActivity.kt`):** Tracks session transferred bytes and peak MB/s on top of existing `readUsbActivitySample()` polling.
  - **In-App Release Update Checker (`AppUpdateChecker.kt`, `SettingsScreen.kt`, `DownloadScreen.kt`):** Fixed repo URLs to `https://github.com/bilered/PocketBoot` (`DISTROS_MANIFEST_URL`, GitHub button, and GitHub Releases API updater with SemVer check + release notes dialog).
  - **Automated JVM Unit Tests & CI Gate (`app/src/test`, `app/build.gradle.kts`, `build-apk.yml`):** 4 JUnit test classes (`DiskPartitionerTest`, `WindowsCustomizationTest`, `AppPrefsBackupTest`, `FilenameAndVersionTest`) running via `gradle testDebugUnitTest` before `assembleDebug`.
- **Upcoming Planned Waves:**
