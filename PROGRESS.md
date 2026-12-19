# PocketBoot Development Progress

## Current Milestone: v4.13.0 (Graphite Design System + Full Audit/UI/UX Hardening, `versionCode = 44`)
- **Expanded Catalog to 32 Verified Distros & Tools + Full Auto-Bumpers on `dev`:**
  - Upgraded `scripts/update_pages.py` with auto-bump parsers + retry logic for **Linux Mint, Fedora Workstation & KDE Plasma, Manjaro Linux, EndeavourOS, Zorin OS, MX Linux, Gentoo LiveGUI, Proxmox VE, Rocky Linux, Parrot Security OS, GParted Live, Clonezilla Live, SystemRescue, Memtest86+, Super Grub2 Disk, and Ventoy LiveCD** alongside Ubuntu, Debian, Arch, Alpine, Kali, Rescuezilla, and ShredOS.
  - Added 11 popular distros & rescue tools (`Fedora KDE Plasma`, `Zorin OS`, `Manjaro Linux`, `EndeavourOS`, `MX Linux`, `Bazzite`, `Gentoo LiveGUI`, `Rocky Linux`, `Parrot Security OS`, `Super Grub2 Disk`, `Ventoy LiveCD`), bumped stale entries (`Mint 27`, `Proxmox 9.3-1`, `Alpine 3.25.1`, `Clonezilla 3.3.5-7`, `SystemRescue 13.04`/`13.03`, `Memtest86+ v9.20`), and verified all 32 entries live with zero unreachable warnings (`18` with official SHA-256 checksums, `distros.json` v465).
  - Mapped `supergrub` icon cleanly in `Theme.kt`.
- **GitHub Pages Auto-Updating Feed (Distros + Verified Multi-Boot Engine) on `dev`:**
  - Added `scripts/update_pages.py` and `.github/workflows/update-pages.yml` (daily at 05:00 UTC + `workflow_dispatch` + `main` push on manifest/script changes) to probe official distro APIs/`SHA256SUMS`/GitHub Releases (Ubuntu, Debian, Arch, Alpine, Kali, Rescuezilla, ShredOS + HEAD checks for others), fetch the latest official Ventoy release + SHA-256 checksum into `engine.json`, and deploy `site/{distros.json, engine.json, index.html}` to GitHub Pages (committing updated `distros.json` back with `[skip ci]`).
  - Switched `DISTROS_MANIFEST_URL` in `DownloadScreen.kt` to `https://bilered.github.io/PocketBoot/distros.json` (with transparent fallback to `raw.githubusercontent.com/bilered/PocketBoot/main/distros.json`) and preserved the remote manifest `version` in `AppPrefs.kt` (`remoteDistrosVersion`).
  - Upgraded `VentoyImageBuilder.kt` to read `https://bilered.github.io/PocketBoot/engine.json` first (falling back to official GitHub Releases API on manual update), stream-verify SHA-256 before atomic swap, and added quiet 24h auto-check + Wi-Fi-only auto-update toggle (`autoUpdateVentoyOnWifi`, default `true`) with `"vX.Y.Z"` update badges in `SettingsScreen.kt` and `VentoyBuilderUi.kt`.
  - Added `PagesFeedTest.kt` and updated `AppPrefsBackupTest.kt`.
- **Notch-Safe Sheets, Home 2×2 Grid, Transfers Redesign & Live Mini Bar on `dev`:**
  - Added `PocketModalBottomSheet` in `Theme.kt` (`WindowInsets.statusBars.union(WindowInsets.displayCutout)`, `20.dp` rounded top, styled drag handle) and migrated all 29 sheet call sites across 16 files so drag handles never slide under the camera notch/status bar.
  - Restored crisp `0.75.dp` borders & subtle pill hierarchy across `PocketGroupedCard`, `PocketSegmentedControl`, `PocketSourcePickerRow`, `HomeScreen` hero/drive cards, `66.64 GB free` pill, sparkline card, chunk tiles, and capability chips.
  - Upgraded `HomeScreen` quick actions to a **2×2 horizontal tile grid** with preserved signature colors + soft accent borders + short subtitles + haptic ticks, added a quiet `• Ready` / `• PC Linked` pill inside the standby hero card, and added a 4dp mini storage breakdown bar (`ISOs` / `Drives` / `Free`) when fewer than 4 drives exist.
  - Redesigned `DownloadsScreen`: moved destination folder / Multi-Boot picker to a top-right icon button + dropdown, added `Icons.Rounded.Tune` to the bordered `8x` settings pill, tucked `Auto-mount when complete` into the `Direct link` card, replaced the modal history sheet with an inline collapsible `History` dropdown card (count pill, rotating chevron, haptic tick, smooth expand/fade), added colored `PocketOsIcon` marks in active transfer & inspector headers, added micro-icons to idle capability chips, and equalized the `DownloadInspectorBottomSheet` bottom bar to **Option A** (`Pause` | `Refresh` | `Cancel`, `weight(1f)`, `46.dp`, `maxLines = 1`).
  - Added a live **mini transfer bar** above the bottom `NavigationBar` in `MainActivity.kt` while a download runs in the background (colored OS mark, title, speed/%, quick Pause/Resume, thin 3dp progress bar, tap to open Transfers).
- **Transfers, Progress Sheet & Default Folder Overhaul on `dev`:**
  - Redesigned `FirstLaunchFolderDialog` into spacious selectable tonal cards with icons, monospace paths, `isCleanAbsolutePath` validation, and full-width `Continue` button (`MountAndInfoSheets.kt`).
  - Overhauled `DownloadsScreen`: separated `Direct link` and `Destination` (`FolderOpen` icon, free space, `Auto-mount when complete`), removed duplicate header folder/space text, added modern idle card with tonal `Open Catalog` button + capability chips, promoted live speed in `DownloadInspectorBottomSheet` to a bold `20 sp` hero figure above a taller sparkline, switched `Refresh link` to tonal button, and moved `Copy URL` onto a dedicated `Source URL` row.
  - Normalized all remaining ALL-CAPS micro-headers (`Boot readiness`, `Build & date`, `Source`, `Edition ID`, `Release`, `What it does`, `When to use it`, `Notes`, and `InspectorMetricCell` labels) to calm sentence-case `labelSmall`.
- **Colored Official OS Brand Icons + Standout `Mount` CTA on `dev`:**
  - Upgraded 21 `res/drawable/ic_os_*.xml` drawables to official colored brand marks (`simple-icons`: Windows, Ubuntu, Pop!_OS, Mint, Debian, Fedora, Arch, openSUSE, NixOS, Proxmox, Alpine, Kali, Tails, Linux, Manjaro, Zorin, EndeavourOS, Gentoo, Rocky, Parrot + colored Ventoy stack) rendered with `tint = Color.Unspecified` in `PocketOsIcon`, plus color-coded rescue/utility icons (`Memtest86+`, `GParted`, `Clonezilla`, `Rescuezilla`, `SystemRescue`, `ShredOS`, `netboot.xyz`).
  - Made the `Mount` button on drive cards a bold solid Signal Amber pill (`PocketColors.accent` + `onAccent` text) and gave `Extract` a distinct bordered `infoBlue` pill (`HomeScreen.kt`).
- **Completed 5-Screen Distinction Polish Pass on `dev`:**
  - Simplified `Drives` top bar (removed duplicate USB box & `Ready` pill), kept the 4 colorful bordered Quick Action tiles intact, flattened `free` storage to calm muted mono text, and mapped `memtest` → `Memory` and `.img` → `SdStorage` (`Theme.kt`, `MainActivity.kt`, `HomeScreen.kt`).
  - Grouped `FileInfoBottomSheet` tool actions inside one subtly bordered card without decorative green badges, flattened `Verify SHA-256` / `Rename` / `Hide` to tonal buttons (`MountAndInfoSheets.kt`).
  - Removed leftover amber bolt icon box & `"Turbo · "` strings (`DownloadsScreen.kt`, `FastIsoDownloader.kt`, `SettingsScreen.kt`, `WindowsDownloadSheet.kt`), de-bordered resting chunk tiles, switched `Cancel` to tonal `dangerBg`.
  - Removed duplicate floating label on `UnifiedDriveNameField` (`BuilderComponents.kt`), removed colored icon boxes from `LinuxBuilderSheet` & `WindowsDownloadSheet` top bars, and calmed secondary chip/metadata strokes so the primary amber CTA leads.
- **Fixed NTriver Drive Link Generation (`NtriverCatalog.kt`):**
  - Switched `/api/drive/generate-link` from `GET` to `PUT` (matching upstream `DriveLinkGenerator/index.jsx`) with `Content-Length: 0` and `X-Original-Referrer`, updated the WebView fallback `fetch` to `PUT`, handled `HTTP 404` & `success: false` payloads, and stopped misreporting Docusaurus SPA fallback HTML as a browser verification challenge.
- **Completed Graphite Hardware Design System Overhaul on `dev`:**
  - **Bundled Typography & Tabular Numerals:** Added static `Inter` (Regular/Medium/SemiBold/Bold) and `JetBrains Mono` (Regular/Medium) TTFs in `app/src/main/res/font/` with `fontFeatureSettings = "tnum"` on `PocketColors.monoStyle`, plus refined `PocketTypography` scale.
  - **Warm Neutral Graphite Palette + Signal Amber Default:** Migrated `DARK` (`#111113`/`#1A1A1E`/`#222227`), `AMOLED` (`#000000`/`#0E0E11`), and `LIGHT` (`#F4F4F5`/`#FFFFFF`) away from blue-tinted slate; set Signal Amber (`#F59E0B`) as `DEFAULT_ACCENT_HEX` (with one-time `accent_migrated_v441_amber` migration from legacy untouched defaults) while keeping all user-selectable themes and WCAG 2.1 AA contrast (`≥ 5.1:1`). Synced launch window themes (`values/themes.xml` & `values-night/themes.xml`).
  - **Monochrome OS Vector Marks:** Added `ic_os_windows`, `ic_os_ubuntu`, `ic_os_arch`, `ic_os_ventoy`, `ic_os_fedora`, and `ic_os_debian` drawables + `PocketOsIcon` composable; removed rainbow pastel icon squares on `HomeScreen` and `DownloadScreen` cards (color reserved strictly for state).
  - **Borderless Tonal Hierarchy & Calm Chrome:** Removed resting `BorderStroke`s across `PocketGroupedCard`, `PocketScreenTopBar`, `PocketStickyBottomBar`, `PocketSegmentedControl`, `PocketSourcePickerRow`, `HomeScreen` hero/drive cards, `DownloadsScreen`, and `DownloadScreen`; tightened `PocketTokens` corner radii; switched `PocketSectionHeader` to calm sentence-case; softened `bounceClick` scale (`0.988f`); replaced hype copy (`Turbo Settings` → `Transfer Settings`, `Wi-Fi Only Guard` → `Download on Wi-Fi only`, `History & SHA-256 Ledger` → `History`); added clean emerald left-edge mounted hero indicator and compact amber 8-segment chunk strip.
- **Completed Priority 1 + 2 + 3 UI/UX, Accessibility & Compose Performance Pass on `dev`:**
  - **Destructive Safety & Validation (P1):** Added `PocketConfirmDialog` guards for Cancel Build, Card Eject, Reconnect, live `RO ↔ RW` remount (`HomeScreen`), Clear Drivers, Replace ISO, Remove/Replace Persistence, and Keep-Existing-Drivers notice (`VentoyManagerUi`), Delete Dual-LUN Combo (`MountAndInfoSheets`), and OTG backup overwrite + `..`/control-char filename check + manual `driversDir` capacity check (`OtgFlasherUi`). Masked `localPassword` by default in `WindowsCustomization` XML preview with Show/Hide toggle; added custom preset overwrite warning, external-XML `.cmd` preview warning, and `createRestorePoint`/`removeEdge` copy fixes (`SystemTweaksScreen`). Disabled `FileInfoBottomSheet` actions/OS-tool cards while hashing/busy, normalized `DualLunCombosSheet` paths + modes + busy-dismiss guard, fixed `VentoyManagerUi` Win 11 quick toggles (no longer wipes unsaved edits), XGA `1024x768`, `0–120 s` timeout, and FAT32/size validation for persistence.
  - **Usability & State Correctness (P2):** Fixed `HomeScreen` `BackHandler` multi-select + Select All/Clear + `rememberSaveable` selection + counter-reset rebasing + relaxed `pcReadingActive` + non-truncated `Multi-LUN` line + auto-dismissing `pendingUnsafeEjectLun`. Updated `DownloadsScreen` to allow queuing direct URLs while active (preserving `customUrl` with Clear icon), `isCleanAbsolutePath` + `ensureDirectoryExists` checks, `LazyColumn` History sheet with per-entry delete & `confirmValueChange`, notification settings fallback when permanently denied, and `44 dp` queue/delete targets. Updated `DownloadScreen` with `"Saved"` Re-dl button, case-insensitive category dedup + orphaned reset, `Sync All` guard, dynamic API link copy note, `initialList`-keyed `distroList`, single-version cached repos, stable `LazyColumn` keys, and `remember`ed grouping. Updated `VentoyBuilderUi` (removed duplicate capacity card, multi-dot & 512 MB–128 GB range validation), `SettingsScreen` (`SelectionContainer` log + 80-event cap note, `isCleanAbsolutePath` folder validation, low-sat accent preservation, release-notes GitHub link, `dirCounts` pruning, post-op `tempStats` refresh), `StorageHygieneSheet` (per-drive errors, `confirmValueChange`, `scanDirs` key), and `BrowseAndBrowserSheets` (`/sdcard`/`/storage/` start path, SHA-256 dismiss guard/errors, picker empty state).
  - **Accessibility & Compose Perf (P3):** Added `Role.RadioButton` + `selected` and `Role.Button` + `stateDescription` semantics in `BuilderComponents`; keyed `animateFloatAsState` with `key(ch.index)` in `CompactChunkGrid` and hoisted `Path()` outside `Canvas` in `SpeedSparklineChart`; upgraded widget button to `48 dp` minHeight with ripple drawable and `android:description`.
- **Completed post-merge hardening on `dev`:**
  - **UX & Destructive Safety:** Added reusable `PocketConfirmDialog` across Downloads (Cancel `.part`, Clear Queue, Discard Resumable, Clear History), Settings (Reset Multi-Boot Engine, Clean Temp Cache noting paused downloads), DownloadScreen (Remove Custom Repo), SystemTweaksScreen (Delete Custom Preset + horizontal preview scroll), VentoyBuilderUi (Overwrite `.img` + multi-dot validation), CreateBlankSheet (multi-dot + `KeyboardType.Number`), and WindowsCustomization (password visibility eye toggle). Wrapped all remaining 12 `VentoyManagerUi` `opBusy` blocks in `try/finally` and reset `moveOnAdd` after add.
  - **Look & Feel / A11y:** Added adaptive + monochrome launcher icon (`mipmap-anydpi-v26/` + `ic_launcher_bg/fg/mono.xml`), light/dark launch window themes (`values/themes.xml` + `values-night/themes.xml`), long-press help on disabled `PartitionSchemeSelector` cards, and fixed `FirstLaunchFolderDialog` duplicate TalkBack focus targets.
  - **Performance & Security:** Switched `UsbGadgetEngine.readUsbActivitySample()` to reuse persistent `libsu` shell (no 1.5 s `ProcessBuilder("su")` spawn), locked `ImageLoopExplorer.listDir` + mounted with `nosuid,nodev,noexec` + GPT slice overflow guard, synchronized `FastIsoDownloader` queue mutations, added `webViewMutex` + `shouldOverrideUrlLoading` origin confinement in `WindowsDirectCatalog` and `NtriverCatalog`.
  - **CI & Tests:** Added weekly `.github/workflows/check-distros.yml` schema + HEAD link check and asserted all previously unchecked round-trip fields in `AppPrefsBackupTest`.
- **Completed in PR #1 (`71ec8a8`):** Waves A–D security/correctness/lifecycle fixes (all 68 JVM tests + CI green).
- **Fixed in `v4.13.0-final-r2`:**
  - `FastIsoDownloader`: switched to `registerDefaultNetworkCallback(cb)` (eliminates false cellular pauses while on Wi-Fi) and moved initial Wi-Fi-Only Guard pause after staging/chunk/`supportsRange` initialization.
  - `PocketBootWidgetProvider` + `AndroidManifest.xml`: `exported="true"` widget provider (`APPWIDGET_UPDATE` only) + non-exported `PocketBootWidgetActionReceiver` for privileged toggle/refresh actions (kept in `proguard-rules.pro`).
  - `WindowsCustomization` + `WindowsImageBuilder`: async `Dispatchers.IO` external XML preview + fail-fast external XML validation in builder.
  - `OtgUsbFlasher` (`allowReadOnly = true` in `verifyPhysicalOtgDisk` for Backup) + `CompressedImageEngine` (live Zstd compression progress polling).

## Previous Milestone Snapshot: v4.13.0 (Final — Waves 1–6 Complete, `versionCode = 44`)
- **Completed in `v4.13.0-final` (Wave 6 + Whole-App Pre-Push Audit):**
  - Fixed 5 pre-push issues found across Waves 1–5 (`CompressedImageEngine` `runIsolatedRootScript` signature, `DriverPackManager` `PocketStatusBadge` params + archive arch report, `FastIsoDownloader` network callback cleanup on all stop paths, `WindowsCustomization` scoped-storage root XML read + `Dispatchers.IO`, and `OtgFlasherUi` backup-aware progress labels).
  - Enabled R8 `isMinifyEnabled = true` + `isShrinkResources = true` + optional release signing in `app/build.gradle.kts`, hardened `proguard-rules.pro`, added static-ARM64 ELF verification + `build-provenance.txt` + Release APK job in `build-apk.yml`, and added `Wave9FeaturesTest.kt` (12 total JVM JUnit suites).
- **Full `v4.13.0` Feature & Hardening Summary (Waves 1–6):**
  - **Wave 1:** `PocketBootViewModel`, monolith UI/engine splits, atomic persistent download queue, mutex-serialized `ImageLoopExplorer`, `Wave8HardeningTest`.
  - **Wave 2:** Zero `Toast.makeText` (`0` left), Sheet-first dialogs, Drives batch multi-select + `Sparse` pills, Root Browser Boot Readiness, BIOS Compatibility Profile + Active-Transfer Eject Guard + 1-tap `RO ↔ RW` + USB-C Cable Speed diagnostic, Storage Hygiene Dashboard + `.img` → `.img.zst` archiver.
  - **Wave 3:** `ACCESS_NETWORK_STATE`, Wi-Fi-Only Guard, 120 s Auto-Wait on Network Drop, Token-Bucket Bandwidth Limiter, Queue Priority, Duplicate ISO Warning, `.sha256` sidecar probe, Persistent Download History & SHA-256 Ledger, Share-to-PocketBoot (`ACTION_SEND` / `ACTION_VIEW`).
  - **Wave 4:** Image Loop Explorer Rename + Batch Export/Delete + 512 KB Config/Log Viewer, Driver Pack `.inf` Arch Validator, 2×1 `PocketBootWidgetProvider` Home Screen Widget.
  - **Wave 5:** Slim Single-Edition Windows Builder (`wimlib-imagex export`), External `autounattend.xml` Importer (XXE-hardened) + Local-Only Product Key, Ventoy Visual Theme Studio (`Minimal Blue`, Canvas previews, `GUI`/`CLI`, `gfxmode`, `0–60 s` slider, `VTOY_DEFAULT_IMAGE`), Read-Only OTG USB Drive Cloner/Backup (`.img`/`.img.zst`).
  - **Wave 6:** R8 Release APK + optional signing, strict static-ARM64 ELF & provenance checks, `Wave9FeaturesTest`, and living docs sync.

## Previous Milestone: v4.12.0 (r9–r10) (`versionCode = 43`)
- **Completed in `v4.13.0-w5`:**
  - Slim Single-Edition Windows Builder (`wimlib-imagex export --compress=LZX` + automatic XML index `1` remap) in `WindowsImageBuilder` and `OtgFlasherUi`.
  - External `autounattend.xml` importer (XXE-hardened + 512 KB cap) and optional local-only Product Key with generic setup-only presets in `WindowsCustomization`, `WindowsImageBuilder`, and `VentoyImageBuilder`.
  - Ventoy Visual Boot-Menu & Theme Studio (4 Canvas-previewed presets incl. Minimal Blue, `GUI`/`CLI`, `gfxmode`, `0–60 s` slider, `VTOY_DEFAULT_IMAGE`) in `VentoyThemeCatalog` and `VentoyManagerUi`.
  - Read-only OTG USB Drive Cloner / Backup (`.img` / `.img.zst` + SHA-256 + `UsbBuildKind.OTG_BACKUP`) in `OtgUsbFlasher`, `OtgFlasherUi`, `UsbBuildService`, and `MainActivity`.
- **Completed in `v4.13.0-w1`–`w4`:**
  - `PocketBootViewModel`, monolith splits, persistent queue, zero-Toast Sheet-first UX, Drives batch multi-select, USB BIOS compat + RO↔RW + Eject guard, Storage Hygiene + Zstd archiver, Wi-Fi guard + 120 s reconnect wait + speed cap, Queue priority, Duplicate warning, `.sha256` sidecar probe, History ledger, Share-to-PocketBoot, Image Loop Explorer Pro, Driver Pack `.inf` arch validator, and 2×1 Home Screen widget.

## Previous Milestone: v4.12.0 (r9–r10) (`versionCode = 43`)
- **Completed in `v4.13.0-w4`:**
  - Upgraded `ImageLoopExplorer` with sanitized `renameEntry()`, long-press batch Export/Delete multi-select, and a 512 KB read-only copyable Text/Config Viewer (`unattend.xml`, `ventoy.json`, `grub.cfg`, `persistence.conf`, `.log`).
  - Added `.inf` architecture detection (`x64`/`ARM64`/`x86`/`Universal`) and ISO arch-mismatch warnings in `DriverPackManager`, `WindowsImageBuilder`, and `OtgFlasherUi`.
  - Added 2×1 `PocketBootWidgetProvider` AppWidget (live LUN 0/1 status + 1-tap Eject / Mount Favorite / Open) with auto-refresh hooks across `PocketBootViewModel`, `NotificationHelper`, and `UnmountTileService`, plus unit tests in `Wave8HardeningTest`.
- **Completed in `v4.13.0-w1`–`w3`:**
  - `PocketBootViewModel`, monolith splits, persistent queue, zero-Toast Sheet-first UX, Drives batch multi-select, USB BIOS compat + RO↔RW + Eject guard, Storage Hygiene + Zstd archiver, Wi-Fi guard + 120 s reconnect wait + speed cap, Queue priority, Duplicate warning, `.sha256` sidecar probe, History ledger, and Share-to-PocketBoot.

## Previous Milestone: v4.12.0 (r9–r10) (`versionCode = 43`)
- **Completed in `v4.13.0-w3`:**
  - Added `ACCESS_NETWORK_STATE`, Wi-Fi-Only Guard (`ConnectivityManager.NetworkCallback`), 120 s Auto-Wait on Network Drop, and shared Token-Bucket Bandwidth Limiter (`Unlimited`/`5`/`10`/`20 MB/s`) in `FastIsoDownloader`, `AppPrefs`, `DownloadsScreen`, and `SettingsScreen`.
  - Added Queue Priority (`moveQueueItemToTop`), Duplicate ISO Warning dialog, and sibling `.sha256` sidecar auto-probe.
  - Added persistent `DownloadHistoryStore` (`download_history.json`, 100-entry cap) + **History & SHA-256 Ledger** sheet (Re-Verify, Copy, Re-Download, Clear).
  - Added Share-to-PocketBoot (`ACTION_SEND` shared URLs + `ACTION_VIEW` `.iso`/`.img` URIs) and unit tests in `AppPrefsBackupTest` & `Wave8HardeningTest`.
- **Completed in `v4.13.0-w1`–`w2`:**
  - `PocketBootViewModel`, monolith splits, persistent queue, mutex `ImageLoopExplorer`, zero-Toast Sheet-first UX, Drives batch multi-select, USB BIOS compat + RO↔RW + Eject guard, Storage Hygiene, and Zstd `.img` archiver.

## Previous Milestone: v4.12.0 (r9–r10) (`versionCode = 43`)
- **Completed in `v4.13.0-w2`:**
  - Eliminated all `13` remaining `Toast.makeText` calls (`0` left in `src/main`) and upgraded 6 rich picker/input `AlertDialog`s to Material 3 `ModalBottomSheet`s.
  - Added Drives long-press batch multi-select (bulk Hide, Delete, Copy to Multi-Boot), `Sparse` pills, Active-Transfer Eject Guard, 1-tap `RO ↔ RW` remount on `.img` hero cards, BIOS Compatibility Profile (`AppPrefs` + ConfigFS `inquiry_string`), USB-C Cable & Link Speed diagnostic check, and Root Browser Boot Readiness card.
  - Added `StorageHygieneSheet` (real vs. virtual breakdown + bulk sparse reclaim + temp clean) and 1-tap `.img` → `.img.zst` archiver (`CompressedImageEngine.compressImageToZst` + `UsbBuildKind.COMPRESS` + `CompressImageSheet`).
- **Completed in `v4.13.0-w1`:**
  - `PocketBootViewModel`, monolith UI/engine splits, persistent atomic download queue, `ImageLoopExplorer` mutex cleanup, and `Wave8HardeningTest`.

## Previous Milestone: v4.12.0 (r9–r10) (`versionCode = 43`)
- **Completed in `v4.13.0-w1`:**
  - Version bumped to `4.13.0` (`versionCode = 44`); added `lifecycle-viewmodel-compose:2.8.7`.
  - Fixed `FastIsoDownloader` `autoMount` fallback (`false`), added atomic persistent queue (`download_queue.json`), and serialized `ImageLoopExplorer` mount/unmount via singleton `Mutex` + `cleanupScope`.
  - Introduced `PocketBootViewModel` (`StateFlow` + `SharedFlow`) and split `MainActivity.kt` -> `HomeScreen.kt` + `MountAndInfoSheets.kt`, `VentoyImageBuilder.kt` -> `VentoyBuilderUi.kt` + `VentoyManagerUi.kt`, and `OtgUsbFlasher.kt` -> `OtgFlasherUi.kt`.
  - Added `Wave8HardeningTest.kt` covering `BuildThermalHelper`, `WindowsDirectCatalog`, `LinkWatchdogTracker`, `UsbBuildManager`, and `FastIsoDownloader` persistent queue.
- **Upcoming Waves (`v4.13.0`):**
  - Wave 2: Toast removal & Sheet-first UX, Drives batch multi-select + sparse pills, 1-Tap Bootability Verifier, USB BIOS Compat + Active-Transfer Eject Guard + RO<->RW remount + Cable Speed diagnostic, Storage Hygiene Dashboard + `.img` -> `.img.zst` archiver.
  - Wave 3: Wi-Fi-Only Guard + Auto-Wait on Network Drop + Bandwidth Limiter, Queue Priority + Duplicate ISO Warning + `.sha256` sidecar probe, Download History Ledger, Share-to-PocketBoot (`ACTION_SEND`/`ACTION_VIEW`).
  - Wave 4: Image Loop Explorer Rename/Multi-Select/Text Viewer, Driver Pack `.inf` Arch Validator, 2x1 Home Screen Widget.
  - Wave 5: Slim Single-Edition Windows Builder (`wimlib` export), External `autounattend.xml` + Product Key, Ventoy Theme Studio, OTG USB Cloner/Backup (`.img`/`.img.zst`).
  - Wave 6: CI Supply-Chain SHA-256 Pinning, Signed Release Pipeline, Full Regression Suite & Docs.

## Previous Milestone: v4.12.0 (r9–r10) (`versionCode = 43`)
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
