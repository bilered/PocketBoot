## v4.13.0 (Final r2 — Deep Adversarial Recheck Fixes, 2026-11-29)
- **Fixed Wi-Fi-Only Guard Deadlock & Background-Network False Pauses (`FastIsoDownloader.kt`):**
  - Switched `ConnectivityManager` watcher from `registerNetworkCallback(NetworkRequest.Builder().build(), cb)` (which fired on background cellular/IMS interfaces even while on Wi-Fi) to `registerDefaultNetworkCallback(cb)` tracking only the active default route.
  - Moved the initial Wi-Fi-Only Guard pause check to run *after* `stagingFile`, `sidecarFile`, chunk arrays, and `supportsRange` state are initialized so pausing on cellular and auto-resuming on Wi-Fi work cleanly without deadlocking or missing staging files.
- **Fixed Android 12–16 Home Screen Widget Discovery & Broadcast Security (`AndroidManifest.xml`, `PocketBootWidgetProvider.kt`, `app/proguard-rules.pro`):**
  - Set `android:exported="true"` on `PocketBootWidgetProvider` with `APPWIDGET_UPDATE` only (required by Android 12+ launchers & Samsung One UI) and routed privileged `ACTION_WIDGET_TOGGLE` / `ACTION_WIDGET_REFRESH` actions through a dedicated `android:exported="false"` `PocketBootWidgetActionReceiver`.
- **Fixed UI-Thread External XML Preview I/O & Validation Fail-Fast (`WindowsCustomization.kt`, `WindowsImageBuilder.kt`):**
  - Loaded external `autounattend.xml` preview content asynchronously on `Dispatchers.IO` instead of synchronously inside Compose `remember {}`, and added fail-fast validation in `WindowsImageBuilder` so invalid external XML files return a clear error before patching `boot.wim`.
- **OTG Read-Only Backup & Zstd Compression Polish (`OtgUsbFlasher.kt`, `CompressedImageEngine.kt`):**
  - Passed `allowReadOnly = true` through `verifyPhysicalOtgDisk()` for read-only USB cloning and added live byte-written progress polling during `.img` → `.img.zst` compression.

## v4.13.0 (Final — Wave 6 & Whole-App Audit Fixes, 2026-11-29) — R8 Release Pipeline, Strict ARM64 Binary Verification & Pre-Push Bug Fixes
- **Pre-Push Whole-App Static & Runtime Audit Fixes (Waves 1–5):**
  - **Fixed `CompressedImageEngine.kt` (`compressImageToZst`):** Updated `BuildThermalHelper.runIsolatedRootScript(context, "pb_compress", script, trackPid = true)` to pass the full 4-argument signature with PID cancellation tracking.
  - **Fixed `DriverPackManager.kt` (`DriverPackMultiSelectorSection` & `DriverPackManagerSheet`):** Fixed `PocketStatusBadge` parameter names (`tint` / `background`) and added detected architecture reporting to `importPackFromArchive()`.
  - **Fixed `FastIsoDownloader.kt`:** Ensured `unregisterNetworkGuard()` runs on all error/failure `TurboDownloadService.stop()` paths so `ConnectivityManager.NetworkCallback` never leaks.
  - **Fixed `WindowsCustomization.kt` (`loadValidatedExternalXml`):** Added root `Shell.cmd` read fallback (capped at `512 KB`) for Android 13–15 scoped storage paths and moved XML validation inside `withContext(Dispatchers.IO)` in `LaunchedEffect`.
  - **Fixed `OtgFlasherUi.kt`:** Made progress warning text and cancel button label context-aware (`"Cancel Backup"` / `"while cloning"`) during read-only OTG USB backups.
- **6A — Supply-Chain Verification, R8 Shrinking & Signed Release Pipeline (`.github/workflows/build-apk.yml`, `app/build.gradle.kts`, `app/proguard-rules.pro`):**
  - Enabled `isMinifyEnabled = true` and `isShrinkResources = true` on `release`, expanded `proguard-rules.pro` to preserve all manifest receivers, services, tile service, widget provider, and `PocketBootViewModel`, and added optional environment-driven release signing.
  - Hardened `build-apk.yml` to trigger on `v*` tags, pin Rufus `uefi-ntfs.img` to release tag `v4.6` (with `master` fallback), assert every one of the 10 bundled tools is a static `ARM aarch64` ELF with zero `INTERP`, export `build-provenance.txt` SHA-256 sums, and build + upload both Debug and R8-shrunk Release APKs.
- **6B — Final Regression Suite & Living Docs (`Wave9FeaturesTest.kt`, `TODO.md`, `KNOWN_ISSUES.md`, `CHANGELOG.md`, `PROGRESS.md`):**
  - Added `Wave9FeaturesTest.kt` (bringing total to 12 JVM JUnit suites) covering backup round-trip + productKey exclusion, generic setup key validation, Driver Pack path arch detection, Ventoy CLI/gfxmode/pruned-default handling, Image Loop Explorer sanitizer edge cases, Storage Hygiene zero-state, and LUN 1 widget state.

## v4.13.0 (Wave 5, 2026-11-29) — Slim Single-Edition Windows Builder, External XML + Product Key, Ventoy Theme Studio & OTG USB Cloner/Backup
- **5A — Slim Single-Edition Windows USB Builder (`WindowsImageBuilder.kt`, `OtgFlasherUi.kt`):**
  - Added optional **"Trim to Selected Edition Only"** toggle (`trimToSelectedEdition`) when a single Windows edition is pre-selected in both Virtual Windows USB Builder and OTG Direct Windows Mode.
  - Exports only the selected edition index via bundled `libwimlib_imagex.so` (`export <src> <idx> <dst> --compress=LZX`), automatically remaps `Autounattend.xml` to index `1` for the trimmed WIM, and falls back safely to the full multi-edition image if unavailable.
- **5B — External `autounattend.xml` Importer & Optional Product Key (`WindowsCustomization.kt`, `WindowsImageBuilder.kt`, `VentoyImageBuilder.kt`):**
  - Added external `autounattend.xml` file import (`<= 512 KB`, XXE-disabled `DocumentBuilderFactory`, `<unattend>` root validation) honored by Preview XML, Windows USB Builder, and Ventoy Multi-Boot.
  - Added optional local-only **Product Key** input (`XXXXX-XXXXX-XXXXX-XXXXX-XXXXX` validation) with safe generic setup-only edition key chips (**Home**, **Pro**, **Pro Workstation**) clearly labeled as non-activating and excluded from JSON backup exports.
- **5C — Ventoy Visual Boot-Menu & Theme Studio (`VentoyThemeCatalog.kt`, `VentoyManagerUi.kt`):**
  - Added **Minimal Blue** GRUB theme preset alongside Stock, Dark Emerald, and AMOLED Cyan, rendered with live Canvas mini boot-menu preview cards.
  - Added **Display Mode** (`GUI`/`CLI`), **Resolution (`gfxmode`)** (`Auto`/`1080p`/`720p`/`Max`), **Boot Menu Timeout slider (`0–60 s`)**, and **Default Boot ISO** (`VTOY_DEFAULT_IMAGE`) controls preserving all existing `ventoy.json` sections.
- **5D — OTG USB Drive Cloner / Backup (`OtgUsbFlasher.kt`, `OtgFlasherUi.kt`, `UsbBuildService.kt`, `MainActivity.kt`):**
  - Added 5th OTG mode (**Backup / Clone USB**) reusing Layer 10 physical USB identity verification strictly in **read-only** mode (`dd if=<usb>` — zero writes to USB).
  - Supports raw sparse `.img` or streaming Zstd `.img.zst` backup with upfront phone free-space check, disconnect watchdog, cancellation cleanup, optional post-backup SHA-256 computation, and automatic Drives library addition.

## v4.13.0 (Wave 4, 2026-11-29) — Image Loop Explorer Pro, Driver Pack `.inf` Arch Validator & 2×1 Home Screen Widget
- **4A — Image Loop Explorer: Rename, Batch Multi-Select & Text/Config Viewer (`ImageLoopExplorer.kt`):**
  - Added `renameEntry()` (blocks `/`, `\`, `..`, illegal FAT/NTFS chars, and collisions; supports case-only renames safely) with a Material 3 **Rename Inside Image** bottom sheet.
  - Added long-press batch multi-select inside `ImageExplorerSheet` for bulk **Export** and bulk **Delete** (single confirmation).
  - Added a read-only copyable (`SelectionContainer` + 1-tap **Copy**) **Text/Config Viewer** (`<= 512 KB`, UTF-8 / binary NUL guard) for inspecting `autounattend.xml`, `ventoy.json`, `grub.cfg`, `persistence.conf`, and `PocketBoot_Setup.log` directly inside any `.img`.
- **4B — Driver Pack `.inf` & Architecture Validator (`DriverPackManager.kt`, `WindowsImageBuilder.kt`, `OtgFlasherUi.kt`):**
  - Added `DriverPackManager.detectArchitectureFromInfContent()` and `isArchMismatch()` scanning `.inf` headers (`NTamd64`, `NTARM64`, `NTx86`) and folder paths to classify packs as `x64`, `ARM64`, `x86`, `x64 + ARM64`, or `Universal`.
  - Displayed architecture badges and explicit warnings when a pack has `0` `.inf` files or mismatches the selected Windows ISO architecture in `WindowsImageBuilder` and `OtgFlasherUi`.
- **4C — 2×1 Home Screen AppWidget (`PocketBootWidgetProvider.kt`, `res/layout/widget_pocketboot.xml`, `res/xml/pocketboot_widget_info.xml`, `AndroidManifest.xml`, `PocketBootViewModel.kt`, `NotificationHelper.kt`, `UnmountTileService.kt`):**
  - Added a compact 2×1 Home Screen widget showing live LUN 0/1 mount status and drive filename, with a 1-tap **Eject** action when mounted, **Mount** when a Favorite Quick-Mount drive is set, or **Open** when idle.
  - Auto-refreshes widget state on every mount/unmount from the app, notification action, or Quick Settings tile.

## v4.13.0 (Wave 3, 2026-11-29) — Resilient Downloader (Wi-Fi Guard, Auto-Wait, Bandwidth Cap), History Ledger, Queue Priority & Share-to-PocketBoot
- **3A — Wi-Fi-Only Guard, Auto-Wait on Network Drop & Bandwidth Limiter (`AndroidManifest.xml`, `AppPrefs.kt`, `FastIsoDownloader.kt`, `DownloadsScreen.kt`, `SettingsScreen.kt`):**
  - Added `ACCESS_NETWORK_STATE` permission and persisted/backed-up `pauseDownloadOnCellular`, `autoWaitOnNetworkDrop`, and `downloadSpeedLimitMbSec` (`Unlimited`, `5`, `10`, `20 MB/s`).
  - Added live `ConnectivityManager.NetworkCallback` watcher in `FastIsoDownloader` that auto-pauses with `"Paused · Waiting for Wi-Fi"` when switching off Wi-Fi and auto-resumes when Wi-Fi returns.
  - Added 120-second clean reconnect backoff in chunk workers when internet connectivity drops unexpectedly, plus a shared token-bucket byte-rate throttle across all workers.
  - Upgraded `DownloadsScreen` **Turbo Settings** to a Material 3 `ModalBottomSheet` matching `SettingsScreen`, exposing Connections, Bandwidth Limit, Wi-Fi Only Guard, Auto-Wait, and Auto-Verify SHA-256.
- **3B — Queue Priority, Duplicate ISO Warning & Auto-Fetch `.sha256` Sidecars (`FastIsoDownloader.kt`, `DownloadsScreen.kt`, `PocketBootViewModel.kt`, `MainActivity.kt`):**
  - Added `moveQueueItemUp()` / `moveQueueItemToTop()` and 1-tap priority promotion on queued downloads.
  - Added duplicate-ISO detection before starting catalog/direct/shared downloads (warns with existing folder + size before re-downloading).
  - Added automatic sibling `.sha256` sidecar probing (3 s timeout, HTTPS-safe, 64 KB cap, GNU/BSD/single-hash parser) for direct URLs without an embedded checksum.
- **3C — Persistent Download History & SHA-256 Ledger (`DownloadHistoryStore.kt`, `FastIsoDownloader.kt`, `DownloadsScreen.kt`):**
  - Atomically logs up to 100 completed transfers (`download_history.json`) with timestamps, hosts, sizes, and hashes; added a **History** sheet in `DownloadsScreen` with 1-tap **Re-Verify SHA-256**, **Copy Hash**, **Re-Download**, and **Clear**.
- **3D — Share-to-PocketBoot (`AndroidManifest.xml`, `DownloadHistoryStore.kt`, `MainActivity.kt`):**
  - Added `ACTION_SEND` (`text/plain`) intent support to extract shared `http(s)://` links straight into a pre-filled **Download Shared Link** bottom sheet, and `ACTION_VIEW` support for `.iso`/`.img` files to add and open them directly in PocketBoot.

## v4.13.0 (Wave 2, 2026-11-29) — Zero-Toast Sheet-First UX, Drives Batch Multi-Select, USB Safety Controls, Storage Hygiene & Zstd Archiver
- **2A — Zero `Toast.makeText` & Sheet-First Consistency:**
  - Eliminated all `13` remaining `Toast.makeText` calls across `BrowseAndBrowserSheets`, `DiagnosticsSheet`, `DownloadScreen`, `DownloadsScreen`, `MountAndInfoSheets`, `OtgFlasherUi`, `WindowsCustomization`, `WindowsDownloadSheet`, and `WindowsImageBuilder` (replaced with unified Snackbar callbacks or inline `Copied!` button/banner feedback).
  - Converted rich input/picker `AlertDialog`s (**Add Scan Folder**, **Custom Accent**, **Turbo Settings**, **Pre-Select Edition**, **Add ISO to Multi-Boot**, and **Save Unified Preset**) to Material 3 `ModalBottomSheet`s while keeping short destructive confirmations as `AlertDialog`.
- **2B — Drives Batch Multi-Select & Sparse Size Pill (`HomeScreen.kt`, `PocketBootViewModel.kt`, `MainActivity.kt`):**
  - Long-pressing any Drives card enters multi-select mode with bulk **Hide**, bulk **Delete** (single confirmation showing file count & real bytes, auto-skipping mounted drives), and bulk **Copy to Multi-Boot**.
  - Added a `Sparse` pill beside real-vs-virtual disk sizes on sparse `.img` cards and a free-space **Storage Hygiene** shortcut in the Drives header.
- **2C — Boot Readiness Verifier Everywhere (`BrowseAndBrowserSheets.kt`, `MountAndInfoSheets.kt`):**
  - Extended the live **Boot Readiness** checklist (`Partition Scheme`, `Filesystem`, `UEFI x64`, `ARM64`, `BIOS`) into Root File Browser's File Info dialog alongside Drives File Info.
- **2D — USB BIOS Compatibility, Active-Transfer Eject Guard, 1-Tap RO↔RW Remount & Cable Speed Diagnostic (`AppPrefs.kt`, `UsbGadgetEngine.kt`, `HomeScreen.kt`, `SettingsScreen.kt`, `DiagnosticsSheet.kt`):**
  - Added **BIOS Compatibility Profile** setting (persisted + JSON backup round-trip) that writes a standard `Generic Flash Disk` SCSI inquiry string on supported ConfigFS kernels.
  - Added an **Active-Transfer Eject Guard** warning dialog in `ConnectionStatusCard` whenever the PC is actively reading/writing (`pcReadingActive || ioBytesPerSec >= 1024L`).
  - Added 1-tap **RO → RW / RW → RO** remount pills on mounted `.img` hero cards (LUN 0 & LUN 1; blocked for ISO/CD-ROMs).
  - Added a dedicated **USB-C Cable & Link Speed** diagnostic check in `Pre-Flight Diagnostics` distinguishing SuperSpeed (USB 3.x), High-Speed (USB 2.0), and disconnected/charge-only links.
- **2E — Storage Hygiene Dashboard & 1-Tap `.img` → `.img.zst` Archiver (`StorageHygieneSheet.kt`, `CompressedImageEngine.kt`, `UsbBuildService.kt`, `MountAndInfoSheets.kt`, `SettingsScreen.kt`):**
  - Added **Storage Hygiene Dashboard** breaking down real vs. virtual sparse usage across ISOs, `.img` drives, compressed archives, Driver Packs, and temp cache with 1-tap **Clean Orphan Temp** and **Reclaim Sparse Space (All Unmounted Multi-Boot Drives)**.
  - Added `CompressedImageEngine.compressImageToZst()` + `UsbBuildKind.COMPRESS` + `CompressImageSheet` using bundled `libzstd.so` (levels 1/3/6, free-space guard, atomic rename, optional source delete) accessible from File Info → **Archive / Compress to .zst**.

## v4.13.0 (Wave 1, 2026-11-29) — Architecture Refactor (`PocketBootViewModel` + Monolith Splits), Stability Fixes & Test Coverage
- **Version Bump (`versionCode = 44`, `versionName = "4.13.0"`):** Updated `app/build.gradle.kts` (adding `androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7`) and synced runtime version strings across `SettingsScreen.kt`, `DiagnosticsSheet.kt`, `FastIsoDownloader.kt`, and `WindowsCustomization.kt`.
- **Stability & Race-Condition Fixes (`FastIsoDownloader.kt`, `ImageLoopExplorer.kt`):**
  - Fixed `FastIsoDownloader.scanPendingResumableDownloads()` legacy `autoMount` fallback from `true` to `false`.
  - Added atomic persistent download queue (`download_queue.json` via `writeSidecarAtomically`) with `initQueue()`, `encodeQueueJson()`, and `parseQueueJson()` so queued ISOs survive app restarts.
  - Serialized `ImageLoopExplorer.openSession()`, `closeSession()`, and `closeSessionAsync()` through a singleton `Mutex` + `SupervisorJob` cleanup scope to prevent loop-device race conditions on rapid close/reopen.
- **`PocketBootViewModel` & Monolith Extraction (`PocketBootViewModel.kt`, `MainActivity.kt`, `HomeScreen.kt`, `MountAndInfoSheets.kt`, `VentoyBuilderUi.kt`, `VentoyManagerUi.kt`, `OtgFlasherUi.kt`):**
  - Lifted core app state (`settings`, `status`, `images`, `isoTypes`, `logs`, `busy`, `refreshingDrives`, storage metrics, resumables count) and mount/unmount/rename/delete/download orchestration out of `MainActivity.kt` into `PocketBootViewModel` (`StateFlow` + `SharedFlow` feedback events).
  - Split `MainActivity.kt` (4,232 LOC -> ~1,520 LOC) by extracting `HomeScreen.kt` and `MountAndInfoSheets.kt`.
  - Separated Compose UI from root shell engines by extracting `VentoyBuilderUi.kt` and `VentoyManagerUi.kt` from `VentoyImageBuilder.kt` (4,191 LOC -> 2,361 LOC) and `OtgFlasherUi.kt` from `OtgUsbFlasher.kt` (1,929 LOC -> 895 LOC).
- **New Unit Tests (`Wave8HardeningTest.kt`, `BuildThermalHelper.kt`, `WindowsDirectCatalog.kt`):**
  - Added 4 JUnit suites testing `BuildThermalHelper.computeCpuMasksFromFreqPairs()`, `WindowsDirectCatalog.parseReleaseTable()` / `groupReleases()`, `LinkWatchdogTracker` & `UsbBuildManager` lifecycle transitions, and `FastIsoDownloader` persistent queue JSON serialization & deduplication.

## v4.12.0 (r9, 2026-11-29) — Post-r8 Deep Recheck Fixes (Smooth Drag-to-Trash, Safe Edition Inspection Locks & Visual Polish)
- **Fixed Preset Drag-to-Trash Feedback-Loop Jitter (`WindowsCustomization.kt`):** Moved `.pointerInput(preset.name)` ahead of `.graphicsLayer { translationX; translationY; scaleX; scaleY }` (removing `.offset` before `.pointerInput`) so dragged chips glide smoothly under the finger without oscillating, added `LaunchedEffect(presets)` stale-hover cleanup, and added long-press info sheets to the remaining 4 Windows switches (`Create Local Admin`, `Full OOBE Skip`, `CA 2023`, `SkuSiPolicy`).
- **Guaranteed Edition Inspection Unlocks (`WindowsImageBuilder.kt`, `OtgUsbFlasher.kt`):** Wrapped `inspectingEditions`, `winLoadingEditions`, and `linuxProbingIso` in `try / finally` blocks so unexpected ISO read failures can never leave the Build / Flash CTA stuck disabled.
- **App-Wide Visual & Logic Consistency (`SystemTweaksScreen.kt`, `MainActivity.kt`, `DownloadScreen.kt`, `VentoyPersistenceHelper.kt`, `SettingsScreen.kt`):**
  - Replaced the oversized inline `"Recommended"` pill inside `SystemTweaksScreen`'s `Standard` preset chip with the same 6 dp green dot (Option A) for uniform chip sizing.
  - Added dedicated `refreshingDrives` state so `HomeScreen`'s `PullToRefreshBox` spinner only shows during list refreshes (not mount/eject actions).
  - Added explicit duplicate-URL feedback in Catalog Repositories `Test & Add`, unified `VentoyPersistenceHelper.guessStyleForIso()` to delegate to `LinuxImageBuilder.recommendedPersistenceStyle()`, and added long-press info to Settings' `Auto Thermal Cooldown` and `Keep Screen Awake` toggles.

## v4.12.0 (r8, 2026-11-29) — Preset Drag-to-Trash, Copyable XML, Compact Chunk Boxes, Upgraded Repos Sheet, Long-Press Info & Visual Harmony
- **Windows Customization, Presets & QoL (`WindowsCustomization.kt`, `WindowsImageBuilder.kt`, `OtgUsbFlasher.kt`):**
  - Reorganized presets into a clean `FlowRow` above the utility bar (**Preview XML** on the left, **Save Preset** on the right) and removed `Privacy + Local`.
  - Matched saved preset chip styling with built-in presets (no `X` button); long-pressing a saved preset lifts/hovers it (`1.08x`) and reveals a red **Trash Drop Zone** so you can drag-and-drop (or tap trash) to delete.
  - Updated **Win 11 Bypasses** to enable only the 4 core bypasses (**RAM/Secure Boot/TPM 2.0**, **Online MS Account**, **Data Collection**, and **Automatic BitLocker**).
  - Removed `HideFileExt = 0` from **QoL Improvements Bundle** (remains available independently under System Tweaks).
  - Upgraded **Preview XML** to a `ModalBottomSheet` with selectable/copyable `SelectionContainer` text and a 1-tap **Copy** button.
  - Blocked building/flashing while **Inspecting Windows editions** is in progress (inline spinner + `"Inspecting ISO Editions..."` button state in both `WindowsImageBuilder` and `OtgUsbFlasher`).
- **Text Formatting, Permanently Unified Drive Name & Clear Persistence Formats (`BuilderComponents.kt`, `LinuxImageBuilder.kt`, `Theme.kt`, `VentoyImageBuilder.kt`):**
  - Permanently unified **Drive Name** and **USB Volume Name** into a single field (removed `Custom`/`Sync` toggle button across Windows, Linux, and Multi-Boot builders).
  - Renamed Linux persistence formats cleanly (**Ubuntu & Mint (Modern)** `writable`, **Pop!_OS & Older Ubuntu** `casper-rw`, **Debian, Kali & Rescue** `persistence`), added centralized `LinuxImageBuilder.recommendedPersistenceStyle()`, auto-selected the best match for the ISO, and added an `Auto` badge.
  - Fixed clipped labels across the app (`Extracted FAT32`, `Presets, Classic Menu & AI removal`, and 2-line `PocketSheetHeader` titles).
- **Windows Download Pill Harmony (`WindowsDownloadSheet.kt`):**
  - Replaced inline `"Latest"` text inside version pills with a minimal **6 dp green dot** (Option A) and moved `Latest: <ver>` into the section header so all version pills (`26H2`, `25H2`, `24H2`, etc.) maintain uniform sizing.
- **Modern Downloader Chunk Grid & Solid Progress (`DownloadsScreen.kt`):**
  - Replaced dashed/segmented progress bars with a continuous **100% solid filled progress bar** (`SolidDownloadProgressBar`) on both the Active Download card and Inspector sheet.
  - Replaced the 8 tall chunk progress lines with a **compact 4-column filling chunk box grid** (`CompactChunkGrid`), gave the live speed sparkline `1.22x` vertical headroom, and pinned the Pause / Refresh URL / Cancel action bar at the bottom of the Inspector sheet.
- **Upgraded Catalog Repositories, Long-Press Info & Tactile UX (`DownloadScreen.kt`, `Theme.kt`, `MainActivity.kt`, `SettingsScreen.kt`):**
  - Upgraded **Catalog Repositories** to a `ModalBottomSheet` with Official Catalog card, inline **Paste**, live **Test & Add** JSON validation, custom repo cards (host, Copy, Delete), **Sync All**, and a collapsible copyable **JSON Format Example**.
  - Added reusable **`FeatureInfoBottomSheet`** triggered by long-pressing options across GPT/MBR, Linux USB Mode / Write Method / Persistence Formats, Windows Bypasses & `ei.cfg`, Home Quick Dock tiles, and Settings USB Gadget toggles.
  - Added native **`PullToRefreshBox`** on both **Drives** and **Catalog**, smooth `animateColorAsState` selection transitions, and consistent haptic feedback.

## v4.12.0 (r6, 2026-11-29) — Deep Recheck Fixes (Work-Steal Sidecar Resume, Name-Sync Precision, Complete Animations & Smart Icons)
- **FastIsoDownloader Hardening (`FastIsoDownloader.kt`, `DownloadsScreen.kt`, `Wave7ProductionReadinessTest.kt`):**
  - Fixed `parseValidatedSidecarChunks` accepting only `1..16` chunks while `MAX_WORK_STEAL_CHUNKS` is `24` (now uses `1..MAX_WORK_STEAL_CHUNKS` with a 20-chunk JUnit regression test).
  - Cleared `activeChunkRanges` cleanly on new `start()` and download completion, set `start()` default `autoMount = false`, updated paused chunk statuses to `"Paused"` (`0 KB/s`), and avoided stopping `TurboDownloadService` mid-handoff when a queued download is waiting.
  - Auto-reset `showInspectorSheet = false` when an active download ends so the inspector sheet never auto-pops on the next download.
- **Strict Drive Name / Volume Label Sync & Backup Completeness (`WindowsImageBuilder.kt`, `LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`, `AppPrefs.kt`):**
  - Removed async `LaunchedEffect` overwrites of `volumeLabel` and eliminated 1-character state lag in `onDriveNameChange` across Windows, Linux, and Multi-Boot builders.
  - Added `preferredWindowsSource` and `preferredWindowsArch` to `AppPrefs.exportBackupJson()` / `importBackupJson()` with JUnit round-trip assertions.
- **Complete Animations, Uniform Arch Cards & Smart Icons (`VentoyImageBuilder.kt`, `WindowsDownloadSheet.kt`, `MainActivity.kt`, `BrowseAndBrowserSheets.kt`):**
  - Added `AnimatedContent` cross-fades to `VentoyManagerSheet` tabs (`ISOs` / `Boot & Tweaks` / `Tools`) and `WindowsDownloadSheet` source toggle (`NTriver` / `MS CDN`).
  - Always display `WindowsArchitectureSelector` on MS CDN (even for single-arch releases), include `queuedTurboDownloads` in `hasTransferActivity`, and wire `PocketSmartIcons.forFile(...)` into `MountProtocolSheet` and `RootFileBrowserSheet` file rows.

## v4.12.0 (r5, 2026-11-29) — Multicolor Smart Icons, Stock & Auto-Mount Defaults, Chunk Inspector + Queue, Animations & Unified Architecture Cards
- **Multicolor Dynamic Semantic Icons & Smart Icons (`Theme.kt`, `MainActivity.kt`, `SettingsScreen.kt`, `DownloadScreen.kt`, all headers/sheets):**
  - Restored dynamic multicolor semantic icon badges across Settings, Home Quick Dock (`Multi-Boot` violet, `Blank` blue, `OTG Flash` amber, `Import` green), and all full-screen top bars & sheet headers.
  - Centralized `PocketSmartIcons` (`forFile` & `forCategory`) for consistent contextual OS/security/rescue/server/archive icons across Drives, Catalog, File Info, Mount Sheet, and OTG Source Picker.
- **Navigation Bug Fix (`DownloadScreen.kt`, `MainActivity.kt`):**
  - Added one-shot consumption callbacks (`onConsumeReposNonce`, `onConsumeSyncNonce`) so returning to the Catalog tab never re-opens the Catalog Repositories dialog.
- **Smooth Screen & Progress Animations (`Theme.kt`, `MainActivity.kt`, `DownloadsScreen.kt`, all full-screen workflows):**
  - Added `PocketAnimatedScreenContent` (ReducedMotion-aware slide-up + fade entrance) across all full-screen dialogs, `AnimatedVisibility` slide/fade for the Downloads overlay, and `animateFloatAsState` smooth progress bars.
- **Stock & Auto-Mount Defaults + Startup Folder Hygiene (`WindowsCustomization.kt`, `AppPrefs.kt`, `MainActivity.kt`, all builders):**
  - Made **Stock (0 tweaks)** the strict default across all Windows builders, Ventoy, and OTG (`WindowsExperienceConfig`, `defaultForOs`, `VentoyBuildConfig`) with 1-tap `Stock (Default)` | `Win 11 Bypasses` | `Privacy + Local` chips inside the customizer.
  - Set **Auto-mount** OFF by default across Downloads, Windows Builder, Linux Builder, Multi-Boot Builder, Blank Drive, and Decompress.
  - Removed `/data/media/0/Download` from default `scanDirs` before startup setup, added a **Browse…** folder picker directly inside `FirstLaunchFolderDialog`, and set `scanDirs = listOf(chosenDir)` exclusively on confirmation.
- **Centered Option Cards, Unified Drive/Volume Name & Unified Architecture Selector (`BuilderComponents.kt`, `WindowsDownloadSheet.kt`, `NtriverCatalog.kt`, all builders):**
  - Centered titles and subtitles inside `PartitionSchemeSelector` (GPT/MBR), `LinuxPersistenceConfigurator` (USB Mode & Write Method), and `PocketSegmentedControl`.
  - Replaced separate Drive Name + Volume Label inputs with `UnifiedDriveNameField` (live synced `USB Volume` preview chip + optional `Custom` override).
  - Unified NTriver Archive and Microsoft CDN to use the same chip-icon **`WindowsArchitectureSelector`** cards sorted deterministically **`x64` → `x86` → `ARM64`** and persisted preferred Windows source & arch in `AppPrefs`.
- **Modern Active Downloader (`FastIsoDownloader.kt`, `DownloadsScreen.kt`):**
  - Added tappable **Download Inspector Bottom Sheet** with a live **Segmented Chunk File Map**, 24-sample **Live Speed Sparkline (`Canvas`)**, Current/Peak/Avg speed & smoothed ETA telemetry, per-chunk live progress list, 1-tap **Copy URL** and **Refresh URL**, **IDM-style dynamic tail-chunk work-stealing** (4 KiB-aligned, pause/resume-safe), and a **FIFO Download Queue** with auto-advance.

## v4.12.0 (2026-11-29) — Unified Anti-Slop UI/UX Overhaul & Critical NTriver/OTG Fixes
- **Critical Windows Catalog Fix (`NtriverCatalog.kt`, `Wave6NtriverTest.kt`):**
  - Mapped 40+ Windows MVS locale prefixes (`bg-bg` → Bulgarian, `cs-cz` → Czech, `el-gr` → Greek, etc.) and removed the `else -> "English"` fallback so Bulgarian ISOs are never mislabeled or auto-selected as `"English (Consumer)"`.
  - Fixed HTML table/heading scanning to inspect all table cells, sweep non-table heading blocks for ISO anchors + nearby SHA-256 hashes, and group loose-fallback entries by `(Version, Edition)` (`26H2 · Consumer`, `25H2 · Business`, etc.) instead of collapsing all releases into `"1 available"`.
- **Unified Design System Primitives (`Theme.kt`, new `BuilderComponents.kt`):**
  - Added `PocketScreenTopBar`, `PocketStickyBottomBar`, `PocketSegmentedControl` (equal-height `IntrinsicSize.Min`), `PocketToggleRow` (lifts `Role.Switch` to parent row, eliminating all 18 double-TalkBack focus traps), `PocketGroupedCard`, `PocketSourcePickerRow`, and shared `PartitionSchemeSelector`, `VentoyFilesystemSelector`, `LinuxPersistenceConfigurator`, and `CollapsibleWindowsCustomizationCard`.
- **Context-Truthful Top Bars & Main 3 Tabs (`MainActivity.kt`, `DownloadScreen.kt`, `DownloadsScreen.kt`, `SettingsScreen.kt`):**
  - **Drives:** Slim standby connection strip, 1-row 4-icon quick action dock, hidden empty Dual-LUN banner (accessible beside `Sort`), free-space readout in section header, and quiet tonal `Mount` buttons.
  - **Catalog:** Moved Sync & Repos into the Catalog `TopAppBar`, removed redundant top utility bars, unified Windows & Linux cards to clean trailing chevrons `>`, and toned down Distro version sheet actions.
  - **Downloads & Settings:** Unified `PocketScreenTopBar`, fixed jagged `Turbo Settings` segmented row, split Settings `USB & Engine` into focused neutral-icon groups (`USB Gadget`, `Builders & Performance`, standalone red `Reset Normal USB`), made About kernel telemetry 2-line non-clipped, and routed all 15 Settings toasts through the shared `SnackbarHost`.
- **Full-Screen Workflows & Secondary Sheets (`WindowsDownloadSheet.kt`, `OtgUsbFlasher.kt`, `VentoyImageBuilder.kt`, `WindowsImageBuilder.kt`, `LinuxImageBuilder.kt`, `BrowseAndBrowserSheets.kt`, `CreateBlankSheet.kt`, `CompressedImageEngine.kt`, `DiagnosticsSheet.kt`, `ImageLoopExplorer.kt`):**
  - Promoted `Create Multi-Boot Drive` and `Root File Browser` (with folder-up `BackHandler`) to full-screen non-sliding screens with sticky bottom bars.
  - Fixed OTG wrong-OS auto-selection when switching modes, added wrong-OS warnings, replaced nested scrolling lists with `PocketSourcePickerRow`, fixed `"Max 16 GB"` when unplugged, and pinned `Erase & Flash` to `PocketStickyBottomBar`.
  - Added readable default USB image names (`Win11-26H2-USB.img`), edition picker dialogs, live `Est. size · Phone free` sticky footers on Windows/Linux builders, **Paste-to-Compare SHA-256** (`MATCH` / `MISMATCH`) in File Info, live free space in `CreateBlankSheet`, and a 1-tap `Fix` button for Stay Awake in `DiagnosticsSheet`.

## v4.11.0 (2026-11-29) — Wave 7 (r9): Full Non-Blocking Polish, Accessible Switch, Reduced Motion, Home LazyColumn, All Scrollable Dialogs & Pinned Actions
- **Accessibility & Reduced-Motion (`Theme.kt`, `MainActivity.kt`, `SystemTweaksScreen.kt`, `WindowsCustomization.kt`):**
  - Upgraded `PocketSwitch` to a `48.dp` touch target with `Modifier.toggleable(role = Role.Switch)` semantics while preserving its compact `44×24dp` visual track.
  - Added `LocalReducedMotion` reading `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` to pause `PulsingStatusDot` and flatten `Modifier.bounceClick` when Android "Remove animations" is enabled.
  - Upgraded the `16.dp` watchdog banner close icon to a `44.dp` `IconButton` and enlarged tiny `13–15dp` chip action icons in `SystemTweaksScreen` and `WindowsCustomization`.
- **Scrollable Dialogs, `HomeScreen` `LazyColumn` & Consistent Headers (`MainActivity.kt`, `BrowseAndBrowserSheets.kt`, `DriverPackManager.kt`, `ImageLoopExplorer.kt`, `SettingsScreen.kt`, `SystemTweaksScreen.kt`, `VentoyImageBuilder.kt`, `WindowsCustomization.kt`, `WindowsImageBuilder.kt`, `LinuxImageBuilder.kt`, `OtgUsbFlasher.kt`):**
  - Made all `13` remaining multi-line / text-input `AlertDialog`s scrollable (`verticalScroll(rememberScrollState())`).
  - Migrated `HomeScreen` to a keyed `LazyColumn` with 1-tap **Open Catalog** / **Import File** / **Clear Filters** empty-state CTAs.
  - Added busy-dismiss guards to `FileInfoBottomSheet` (`!hashing`) and `ImageLoopExplorer` (`!opBusy`), renamed `"Remove"` to `"Hide"` in `FileInfoBottomSheet` with adaptive `heightIn(min = 44.dp)` buttons, added a confirmation dialog before **Clear Activity Log**, removed unused `@OptIn(ExperimentalMaterial3Api::class)` annotations, and unified `36.dp` full-screen top bars across `WindowsImageBuilder` and `LinuxImageBuilder`.
- **CI Supply-Chain Hardening (`.github/workflows/build-apk.yml`):**
  - Pinned all 4 GitHub Actions (`checkout`, `setup-java`, `setup-gradle`, `upload-artifact`) to their verified commit SHAs.

## v4.11.0 (2026-11-29) — Wave 7 (r7–r8): Dedicated Downloads Screen, Non-Sliding Pickers/Builders, Build+Date Formatting & Full Accent WCAG AA
- **Dedicated Full-Screen Downloads Manager & Adaptive 3-Tab TopAppBar (`DownloadsScreen.kt`, `MainActivity.kt`, `DownloadScreen.kt`):**
  - Preserved the 3-tab bottom bar (`Drives`, `Catalog`, `Settings`) while adding a persistent live **Active Downloads** progress/status pill in the `TopAppBar` across all 3 tabs whenever a download is active, verifying, resumable, or recently completed—and a clean Downloads icon in the `Catalog` tab when idle.
  - Moved Direct URL downloading, destination/Multi-Boot target selection, Turbo speed settings, Android 13+ notification permission hint, active transfer telemetry, resumable `.part` downloads, and completed SHA-256 actions into dedicated full-screen `DownloadsScreen.kt`, decluttering `Catalog` to focus on OS discovery with a 1-tap Snackbar **View** shortcut.
- **Zero Accidental Scroll-to-Close on Heavy Workflows (`WindowsDownloadSheet.kt`, `OtgUsbFlasher.kt`, `WindowsImageBuilder.kt`, `LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`):**
  - Promoted the Windows Version Picker, USB-C OTG Pen Drive Flasher, Windows USB Builder, Linux USB Builder, and Multi-Boot Manager from swipe-dismissable `ModalBottomSheet`s to full-screen non-sliding `Dialog` screens with fixed top bars and Back arrows.
  - Added a sticky bottom action bar with live **Phone free space** readout and a **Searchable Language Picker Dialog** (pinning English options at the top) to `WindowsDownloadSheet`.
- **Build Number + Date Formatting Instead of `"Available ISOs"` (`NtriverCatalog.kt`, `WindowsDownloadSheet.kt`, `Wave6NtriverTest.kt`):**
  - Removed hardcoded `"Available ISOs"` fallback labels, expanded heading parsing to `h1`–`h5`, added `NtriverCatalog.formatBuildWithDate()` (e.g., `26300.9974 · Nov 2026`) and `stripTrailingDateParen()` for cleaner Edition chips, and updated the Windows picker `BUILD & DATE` card to 2 lines.
- **P1 Accessibility & Safety Polish (`Theme.kt`, `OtgUsbFlasher.kt`, `SettingsScreen.kt`, `VentoyImageBuilder.kt`, `Wave7ProductionReadinessTest.kt`):**
  - Upgraded `buildPocketPalette()` with a real WCAG 2.1 contrast-ratio solver guaranteeing `>= 4.5:1` across all 6 built-in accent swatches, custom accents, and Monet palettes across Light/Dark/AMOLED (verified by 18-combination JUnit test).
  - Made `Confirm Destructive Flash` dialog scrollable for large font scales/IME and added confirmation dialogs before **Reset Normal USB** and **Remove ISO from Multi-Boot**.

## v4.11.0 (2026-11-28) — Wave 7: Production-Readiness Security, USB Safety, UI/UX Accessibility, Lifecycle & CI Hardening
- **Critical Build, Concurrency & Runtime Fixes (`UsbBuildService.kt`, `UsbKeepAliveService.kt`, `FastIsoDownloader.kt`, `OtgUsbFlasher.kt`):**
  - Fixed `UsbBuildService.onTimeout()` to call `UsbBuildManager.cancelActiveBuild(this)` and sequenced child-process termination ahead of coroutine job cancellation.
  - Hardened `UsbKeepAliveService` `START_STICKY` null-intent restarts to restore persisted `keepAdbActive` from `AppPrefs` and live mounted LUN status from `UsbGadgetEngine.getStatus()`.
  - Upgraded `FastIsoDownloader.chunkCursors` to `AtomicLongArray` and made `.pbmeta` sidecar persistence atomic via sibling `.tmp` + `renameTo` (`writeSidecarAtomically`).
  - Verified `sync` + `blockdev --flushbufs` exit codes before reporting `"Safe to unplug"` in `OtgUsbFlasher`, and displayed kernel `major:minor` + logical sector size (`512 B`) in the typed `FLASH` confirmation dialog.
- **UI/UX Excellence, WCAG 2.1 AA Accessibility & Compose Performance (`Theme.kt`, `MainActivity.kt`, `DownloadScreen.kt`, `SystemTweaksScreen.kt`, `SettingsScreen.kt` + 6 sheets):**
  - Recalibrated `SurfaceMode.LIGHT`, `DARK`, and `AMOLED` semantic palette tokens so all text/status pairs exceed **WCAG 2.1 AA (`>= 4.5:1`)** (guarded by a new JUnit contrast-ratio test).
  - Upgraded `Modifier.bounceClick` with `LocalIndication.current` ripple/focus indication and `Role.Button` semantics, added reusable `PocketStatusBadge` and `PocketBanner` primitives, removed all 9 decorative gradients and both raw `⚡` emojis, raised all undersized interactive `IconButton`s to `44.dp`, and lifted all sub-`11.sp` text to `>= 11.sp`.
  - Migrated `DownloadScreen` and `SystemTweaksScreen` to keyed `LazyColumn`s, persisted primary navigation/filter/search state with `rememberSaveable`, and added `BackHandler` navigation back to Home.
- **CI Reproducibility (`.github/workflows/build-apk.yml`):**
  - Pinned official Ventoy asset bundling to immutable `v1.1.18` (replacing floating `releases/latest`).
- **Centralized Root-Shell & URL Security (`ShellSafety.kt`):**
  - Consolidated all 12 duplicated `shellQuote()` implementations into pure-JVM testable `ShellSafety.shellQuote()` alongside strict path-containment (`isCleanAbsolutePath`, `isStrictChildPath`), exact/dot-bounded host validation (`isHostOrSubdomain`), URL validation (`isValidHttpUrl`), and trusted-host HTTPS-to-HTTP redirect downgrade blocking (`isForbiddenHttpsDowngrade`).
- **10-Layer Physical OTG Identity Lock (`OtgUsbFlasher.kt`):**
  - Captured kernel `major:minor` (`/sys/block/<dev>/dev`) during OTG scanning and upgraded pre-wipe revalidation (`matchesVerifiedOtgTarget`) to require exact match across `devName`, canonical `sysfsRealPath`, `devMajorMinor`, `logicalBlockSize == 512`, writable state, exact `sizeBytes`, `vendor`, and `model` so hot-swapping another USB drive into the same port fails closed.
- **Root Shell & Archive Safety (`DriverPackManager.kt`, `UsbGadgetEngine.kt`, `VentoyImageBuilder.kt`, `FastIsoDownloader.kt`):**
  - Stripped symlinks after `7zzs` driver-pack extraction, enforced a `2 GiB` extracted driver-pack cap and non-dereferencing copy (`cp -rPf`), and guarded `deletePack()` with `ShellSafety.isStrictChildPath()`.
  - Quoted all 11 ConfigFS/UDC/LUN paths in `UsbGadgetEngine.getStatus()`.
  - Verified tarball extraction exit status and canonical path containment in `VentoyImageBuilder.downloadAndInstallVentoyEngine()`, and quoted remaining shell variables.
  - Added a `32 GiB` streaming cap to `FastIsoDownloader.extractImageFromZipArchive()`, verified extracted destination byte count **before** deleting source `.zip`, and blocked HTTPS-to-HTTP redirect downgrades from trusted catalog hosts.
- **Backup, Updater & Android 14/15 Lifecycle Hardening (`AppPrefs.kt`, `AppUpdateChecker.kt`, `UsbBuildService.kt`, `UsbKeepAliveService.kt`, `FastIsoDownloader.kt`):**
  - Added `2 MiB` backup JSON cap and path/URL scheme sanitization in `AppPrefs.importBackupJson()`.
  - Enforced post-redirect HTTPS and strict `github.com`/`githubusercontent.com` host allowlisting in `AppUpdateChecker`.
  - Replaced unbounded `wakeLock.acquire()` calls with bounded timeouts (`2h` builds/downloads, `6h` keep-alive) and added Android 15 `onTimeout(startId, fgsType)` handlers to `UsbBuildService` and `UsbKeepAliveService`.
- **UI Design-System Polish, ProGuard & CI Hardening (`Theme.kt`, `MainActivity.kt`, `SettingsScreen.kt`, `app/proguard-rules.pro`, `app/build.gradle.kts`, `.github/workflows/build-apk.yml`):**
  - Replaced the last 2 hardcoded `Color(0xFF09090B)` literals outside `Theme.kt` with semantic `PocketColors.onBrightSurface`.
  - Added `app/proguard-rules.pro` preserving `@JavascriptInterface` bridges and `libsu`, configured `lint` in `app/build.gradle.kts`, added least-privilege `permissions: contents: read`, enforced `test -x` on **all 10** static ARM64 binaries + `test -s` on boot assets, added `lintDebug` and APK SHA-256 logging in CI.
- **Wave 7 JVM Unit Tests (`Wave7ProductionReadinessTest.kt`):**
  - Added 10th JUnit suite covering `ShellSafety`, `DriverPackManager.isSafeChildOfLibrary`, `OtgUsbFlasher.matchesVerifiedOtgTarget`, `AppPrefs.importBackupJson` adversarial input rejection, and `AppUpdateChecker.isTrustedReleaseUrl`.

## v4.10.0 (2026-11-27) — Wave 6: NTriver Direct Windows Archive & Downloader Hardening
- **NTriver Direct Windows Archive Engine (`NtriverCatalog.kt`):**
  - Dynamically discovers OS routes from `https://ntriver.org/download-windows-office` (with verified fallback slugs), parses rendered Docusaurus HTML tables, and automatically falls back to raw GitHub Markdown (`ntriver-org/ntriver-org-site` via dynamic tree lookup) if Cloudflare blocks plain HTTP.
  - Automatically prefers permanent **Microsoft Static Links** (`MS Static`) whenever listed on a row before calling `GET https://ntriver.org/api/drive/generate-link?filename=...` (with a strict-SSL headless WebView fallback on browser challenge).
  - Strictly filters non-`.iso` files (`.esd`, `.exe`) and non-bootable clutter (`IA-64`, `ARM32 RT`, `SDK`, `WDK`, `WAIK`, `Symbols`, `Language Packs`, `rg-adguard`), defaults to recommended PC editions with a **"More Editions"** toggle, and surfaces partial-language notes plus a 1-tap **"Switch to previous month"** shortcut.
- **Expanded Windows Catalog & Dual-Source Sheet (`WindowsDirectCatalog.kt`, `WindowsDownloadSheet.kt`, `DownloadScreen.kt`):**
  - Adds **Windows 10 / 11 LTSC**, **Windows 7 SP1**, and **Windows Server 2025 / 2022 / 2019** cards alongside **Windows 11**, **Windows 10**, and **Windows 8.1** with a 2-tab **NTriver Archive / Microsoft CDN** switcher, SHA-256 auto-verification badge, **"Saved"** local-library detection, and NTriver-first long-press quick link copy.
- **Turbo Downloader & Detection Hardening (`FastIsoDownloader.kt`, `WindowsCustomization.kt`, `IsoInspector.kt`, `network_security_config.xml`):**
  - Scoped redirect cookies strictly by hostname (`selectCookiesForHost`) so foreign Cloudflare cookies never leak to external storage mirrors.
  - Added `Mutex`-guarded single-flight expired-URL auto-refresh (`refreshSourceKey` persisted in `.pbmeta`) on sidecar resume, in-memory resume, and mid-download HTTP `401`/`403`/`404`/`410`, with fail-closed `Content-Length` verification.
  - Switched range probing to verified `GET bytes=0-32767` (`206 Partial Content`) checks and enforced strict HTTPS on `ntriver.org`.
  - Extended filename OS/architecture detection for `windows_7`, `windows_8`, `_x32`, and `serverdc` RTM filenames.
- **Wave 6 JVM Unit Tests (`Wave6NtriverTest.kt`):**
  - Added 9th JUnit suite covering index discovery, HTML & Markdown table parsing, `.esd`/clutter filtering, `generate-link` JSON validation, host-scoped cookie isolation, CDN fail-closed guard, and RTM filename detection.

## v4.9.0 (2026-11-27) — Wave 5: Direct-Mode USB-C OTG Upgrade (4 Modes)
- **Fixed-Disk Physical Partition Engine (`DiskPartitioner.kt`):**
  - Added `calculateFixedDiskLayout()`, `calculateFixedVentoyLayout()`, `calculateFixedLinuxFat32Layout()`, `maxLinuxPersistenceGb()`, `findPersistenceSlotIndex()`, and `effectiveSchemeForDisk()` utilizing 100% of a physical pen drive's capacity, placing Backup GPT at exact `totalSectors - 1`, and enforcing a strict `2 TiB` MBR 32-bit LBA guard (auto-locking `> 2 TiB` USB SSDs to GPT).
- **9-Layer Anti-Brick OTG Hardening (`OtgUsbFlasher.kt`):**
  - Added `512 B` logical sector-size verification (`queue/logical_block_size`, rejecting `4Kn` enclosures), multi-namespace Android `sm unmount` (`parseSmPublicVolumeIds`) before `vold` unmount, `4 MiB` header + `2 MiB` tail wipe, silent `losetup`-over-block partition slicing with `blockdev --rereadpt` fallback, live USB-yank disconnect detection, and a safe-to-unplug write-cache flush gate.
- **4-Mode Direct USB-C OTG Flasher (`OtgUsbFlasher.kt`, `WindowsImageBuilder.kt`, `LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`, `UsbBuildService.kt`, `MainActivity.kt`):**
  - **Mode 1 — Direct Windows USB:** Writes GPT/MBR + NTFS + UEFI:NTFS directly to `/dev/block/sdX` with Edition Picker, offline `boot.wim` `LabConfig` bypass, full Windows Experience & System Tweaks (`WindowsTwoPaneCustomizer` + saved presets), `ei.cfg`, CA 2023 bootloaders, and **Driver Pack Library** injection into `/Drivers` using **0 GB phone `.img` storage**.
  - **Mode 2 — Direct Linux + Persistence:** Writes Extracted FAT32 (with auto `grub.cfg`/`syslinux.cfg` label & `persistent` boot-flag patching) or Hybrid DD directly to `/dev/block/sdX` with dynamic ext4 persistence (`writable`, `casper-rw`, `persistence`) scaling up to the pen drive's real remaining space.
  - **Mode 3 — Direct Multi-Boot Pen Drive:** Installs full-capacity Multi-Boot (GPT/MBR, exFAT/NTFS) + optional initial ISO + Windows tweaks & WinPE driver packs directly onto a physical USB pen drive.
  - **Mode 4 — Raw / Streaming DD:** Preserves raw `.img`/`.iso` and streaming `.xz`/`.gz`/`.zst` flashing with Head+Tail / Full SHA-256 read-back verification.
- **Wave 5 JVM Unit Tests (`Wave5OtgRufusTest.kt`):**
  - Added tests verifying exact physical-end Backup GPT headers, `2 TiB` MBR guard, `32 MiB` Multi-Boot EFI placement, dynamic Linux persistence sizing, `4Kn` sector rejection, and exact `(major:minor)` `sm` public volume isolation.

## v4.8.0 (2026-11-27) — Wave 4: Compressed Image Engine & Physical USB-C OTG Pen Drive Flasher
- **Compressed Image Engine (`CompressedImageEngine.kt`, `IsoInspector.kt`, `UsbGadgetEngine.kt`, `BrowseAndBrowserSheets.kt`, `build-apk.yml`):**
  - Cross-compiled and bundled static ARM64 **`zstd`** (`libzstd.so`, stripped ELF, zero `PT_INTERP`) in GitHub Actions CI alongside `lib7zzs.so`.
  - Added full detection and on-phone background extraction (`UsbBuildKind.DECOMPRESS`) for `.img.xz`, `.img.gz`, `.img.zst`, `.iso.xz`, `.iso.gz`, and `.iso.zst` images with uncompressed-size probing, gzip 32-bit `ISIZE` wrap detection, live `256 MB` phone storage floor guard, atomic temp-file replacement, optional post-verify archive deletion, and auto-mount.
  - Enforced strict isolation blocking compressed archives from direct ConfigFS LUN mounting, Dual-LUN Combos, and `.img` File Explorer.
- **Physical USB-C OTG Pen Drive Flasher (`OtgUsbFlasher.kt`, `UsbBuildService.kt`, `MainActivity.kt`):**
  - Added direct raw (`dd bs=4M conv=fsync`) and streaming compressed flashing (`UsbBuildKind.OTG_FLASH`) onto physical USB-C OTG pen drives directly from **Home → OTG Flash** or any file's tap sheet.
  - Built a **7-Layer Anti-Brick Hardware Safety Lock** verifying whole-disk `sd[a-z]+`, strict canonical sysfs `/usb[0-9]+/` bus path + internal UFS/eMMC/NVMe/loop/dm/zram denylist, `/proc/mounts` system-path cross-check, writable & minimum capacity check, source-fit check, ConfigFS mutual-exclusion guard, clean Android `vold` unmount gate, and typed **`FLASH`** confirmation.
  - Added Toybox-universal `/sys/block/<dev>/stat` progress polling and post-flash read-back verification (Head `16 MB` + Tail `16 MB` or optional Full SHA-256).
- **Wave 4 JVM Unit Tests (`Wave4FeaturesTest.kt`):**
  - Added comprehensive tests covering `.xz`/`.gz`/`.zst` format & size parsing, gzip wrap detection, Dual-LUN compressed-file rejection, and a 10-case anti-brick sysfs + `/proc/mounts` safety matrix.

## v4.7.2 (2026-11-27) — Wave 3: Driver Pack Library & Dual-LUN Quick-Mount Combos
- **Storage & Wi-Fi Driver Pack Manager (`DriverPackManager.kt`, `WindowsImageBuilder.kt`, `VentoyImageBuilder.kt`, `SettingsScreen.kt`):**
  - Added a reusable **Driver Pack Library** (`<defaultDir>/PocketBoot_Drivers/`) reachable from **Settings → Driver Pack Library** and directly inside **Windows USB Builder** and **Multi-Boot Builder / Manager**.
  - Import packs from extracted folders or `.zip`/`.7z`/`.tar`/`.gz` archives (using bundled `lib7zzs.so`) with automatic `.inf` validation (fail-closed if zero `.inf` files exist), automatic category tagging (**Intel VMD/RST**, **AMD RAID**, **Wi-Fi / LAN**, **Custom**), file/size stats, and one-tap deletion.
  - Select multiple saved driver packs at once in **Windows USB Builder** (merged cleanly into `/Drivers/<pack>/`) and **Multi-Boot Builder / Manager** (merged into verified `drivers_inject.zip` alongside `VentoyAutoRun.bat`).
- **Dual-LUN Quick-Mount Combos (`AppPrefs.kt`, `UsbGadgetEngine.kt`, `MainActivity.kt`):**
  - Added `DualLunCombo` presets persisted in `AppPrefs` and included in **Backup & Restore JSON** (`pocketbootBackupVersion = 4`, backward-compatible).
  - Added `UsbGadgetEngine.mountDualLunCombo()` to configure both `lun.0` and `lun.1` in a **single atomic USB ConfigFS controller rebind** (avoiding double PC disconnect/reconnect chimes), with path validation and clean fallback when a kernel lacks LUN 1 support.
  - Added the **Dual-LUN Combos** bar and creator/manager sheet on the Home tab for 1-tap combo mounting.
- **Wave 3 JVM Unit Tests (`Wave3FeaturesTest.kt`):**
  - Added unit tests covering `DriverPackManager` slug sanitization & category detection, `DualLunCombo` backup JSON round-trip, and `UsbGadgetEngine.validateDualLunComboPaths()`.

## v4.7.1 (2026-11-27) — Wave 2: Multi-Boot Power Features & On-Phone `.img` Explorer
- **Linux Persistence Inside Multi-Boot Drives (`VentoyPersistenceHelper.kt`, `VentoyImageBuilder.kt`):**
  - Attach ext4 `.dat` persistence volumes (`1–16 GB`, Ubuntu/Mint `casper-rw` or Debian/Kali `persistence` with `/ union` `persistence.conf`) to any Linux ISO inside a Multi-Boot drive (`/ventoy/persistence/*.dat` + `ventoy.json` `"persistence"` array) with fail-closed Partition 1 & host storage checks, clean loop teardown, and one-tap removal.
- **Boot Menu Aliases, Timeout & Built-In GRUB Themes (`VentoyThemeCatalog.kt`, `VentoyImageBuilder.kt`):**
  - Edit per-ISO boot menu display names (`menu_alias`), configure auto-boot menu timeout (`VTOY_MENU_TIMEOUT`), and switch between **Stock Default**, **PocketBoot Dark**, and **High-Contrast** GRUB2 themes while preserving all sibling `ventoy.json` sections (`control`, `auto_install`, `injection`, `persistence`).
- **Per-ISO Multi-Template Windows Tweak Profiles (`VentoyImageBuilder.kt`):**
  - Upgraded `pocketboot_meta.json` (`isoProfileIds` + `savedCustomProfiles`, backward-compatible) so each eligible Windows 10/11 ISO can be set to **Stock**, assigned a single built-in/custom preset, or given **multiple boot-menu templates** (`autosel: 0, timeout: 10`) selectable directly at PC boot time.
- **Direct `.img` File Explorer (`ImageLoopExplorer.kt`, `MainActivity.kt`):**
  - Browse, import files from phone storage, export files to phone storage, create folders, and delete entries inside Partition 1 of any `.img` (GPT, MBR, or raw superfloppy) with mounted-to-PC guard, exact copy verification, and guaranteed `unmountAndDetachClean()` teardown on close or dispose.
- **Wave 2 JVM Unit Tests (`VentoyWave2Test.kt`):**
  - Added 5 unit test cases validating `VentoyThemeCatalog` JSON preservation, `VentoyPersistenceHelper` path sanitization, multi-template profile serialization, and `ImageLoopExplorer` GPT/MBR/Raw partition slicing + folder name sanitization.

## v4.7.0 (2026-11-27) — Wave 1: Background Build Reliability, Telemetry, Updater & CI Test Gate
- **Foreground USB Build Service (`UsbBuildService.kt`, `NotificationHelper.kt`, `MainActivity.kt`, `AndroidManifest.xml`):**
  - Moved Windows, Linux, and Multi-Boot image builds into a dedicated app-scoped `UsbBuildManager` + `UsbBuildService` (`foregroundServiceType="specialUse"`, `PARTIAL_WAKE_LOCK`, fail-safe `stopSelf()` on `startForeground()` error) so switching apps or locking the phone never kills active USB builds.
  - Added live build progress notifications (`BUILD_NOTIF_ID = 1004`), one-tap **Cancel** notification action (`UsbBuildActionReceiver`), completion alert (`BUILD_DONE_NOTIF_ID = 1005`), and a compact live progress banner on the Home tab whenever a build runs in the background.
- **Upgraded Live USB Transfer Telemetry (`UsbGadgetEngine.kt`, `MainActivity.kt`):**
  - Fixed `readUsbActivitySample()` to discover the `file-storage` kernel thread directly via `/proc/[0-9]*/comm` (Android Toybox `pidof`/`pgrep` skips kernel threads), eliminated `rchar + read_bytes` double-counting, added `file-storage` CPU tick + hardware USB controller IRQ (`/proc/interrupts`) fallbacks for GKI kernels, updated live Link Speed dynamically, and displayed **Transfer Stats** reliably whenever connected.
- **Fixed Blank `.img` Auto-Mount, Partial Unmount & Multi-Boot Sparse Reclaim (`UsbGadgetEngine.kt`, `VentoyImageBuilder.kt`):**
  - Wrapped `set -e` inside subshells `( set -e ... )` in `createBlankImage()` and `packDriversInjectionOnMounted()` and added defensive `set +e` to `mountImage()`/`unmountImage()`, preventing libsu's persistent root shell from aborting auto-mount right after locking ConfigFS.
  - Fixed ConfigFS `[ -s ".../lun.X/file" ]` false-positive on empty 4096-byte sysfs nodes in `unmountImage()` and `mountImage()` so deleting/unmounting a single LUN cleanly restores normal USB.
  - Added an Android-universal pure-Kotlin `RandomAccessFile` sparse hole-puncher (`reclaimViaKotlinSparseCopy`) + already-compact fast-path and host free-space guard in `reclaimSparseSpace()`, eliminating failures on Toybox ROMs lacking `fallocate -d` and `cp --sparse=always`.
- **In-App Release Update Checker & Repo Link Fix (`AppUpdateChecker.kt`, `SettingsScreen.kt`, `DownloadScreen.kt`):**
  - Fixed all repository URLs to point to **`https://github.com/bilered/PocketBoot`** (Settings GitHub link, release checker API, and `DISTROS_MANIFEST_URL` raw catalog URL).
  - Added **Settings → About → Updates** with HTTPS-enforced GitHub Releases checking, SemVer comparison, scrollable release notes preview, and one-tap **Download APK** / **Open Release** action.
- **Automated JVM Unit Test Suite & CI Gate (`app/src/test`, `app/build.gradle.kts`, `.github/workflows/build-apk.yml`, `WindowsCustomization.kt`):**
  - Added JUnit 4 test suites (`DiskPartitionerTest`, `WindowsCustomizationTest`, `AppPrefsBackupTest`, `FilenameAndVersionTest`), switched `WindowsCustomizationEngine.gzipToBase64()` to `java.util.Base64` for pure JVM compatibility, and wired `gradle testDebugUnitTest --stacktrace` into GitHub Actions ahead of `assembleDebug`.

## v4.6.9 (2026-11-26)
- **Multi-Boot Capacity Guard & Exact Copy Integrity (`VentoyImageBuilder.kt`):**
  - Added live capacity validation in **Multi-Boot Builder** without auto-changing the user's selected size: if the selected sparse capacity is smaller than the initial ISO (+ drivers + filesystem metadata headroom), shows an explicit danger error banner with a clear note telling you the minimum size required for your ISO and disables the Create button until you increase the drive capacity.
  - Added hard pre-flight checks in `buildVentoyImage()` and `addIsoToVentoy()` verifying Partition 1 capacity, Android host free storage, and fail-closed post-format `df -B1` free space before copying.
  - Added exact post-copy byte-count verification (`cpRes.isSuccess && copiedBytes == srcSize`): any truncated/incomplete copy now immediately deletes the partial file (and aborts/cleans up a failed initial build) instead of reporting false success.
- **Conflict-Free Multi-ISO Windows Tweaks (`VentoyImageBuilder.kt`, `IsoInspector.kt`):**
  - Replaced the single hardcoded `amd64` unattend template with per-architecture templates (`/ventoy/scripts/pocketboot_unattend_<arch>.xml` for `amd64`, `x86`, and `arm64`), automatically regenerated whenever ISOs are added, removed, or toggled.
  - Scoped Multi-Boot auto-install tweaks exclusively to **Windows 10 & Windows 11** desktop ISOs (leaving Windows 7, Windows 8.1, Windows Server, and Linux ISOs stock so Setup never hits answer-file schema errors).
  - Added a per-ISO **`Tweaks` / `Stock`** toggle pill on every eligible Windows 10/11 ISO inside **Multi-Boot Manager** (`excludedAutoInstallIsos` persisted in `pocketboot_meta.json`), so tweaked and pure-stock Windows ISOs can coexist cleanly on the same drive.
  - Unified Multi-Boot Windows ISO scanning depth to `-maxdepth 3` (matching Multi-Boot Manager) and expanded `IsoInspector.quickGuessByName()` with `26h1`, `26h2`, `win7`, `win8`, and `server2019` hints.
- **Full Codebase Audit Hardening (`PB-01`–`PB-16`):**
  - **Blank Drive Integrity (`UsbGadgetEngine.kt`):** Hardened `createBlankImage()` with `set -e`, `rm -f`, overwrite-aware free-space checks, exact post-create byte verification (`createdBytes == expectedBytes`), and `IsoInspector` cache invalidation.
  - **Android Toybox Portability (`UsbGadgetEngine.kt`, `WindowsImageBuilder.kt`, `VentoyImageBuilder.kt`):** Replaced all `du -sb | awk` calls with shared Android-universal `queryDirSizeBytes()` (`du -sb` → POSIX `du -sk * 1024`) and failed Windows USB builds loudly if Drivers folder injection fails.
  - **exFAT Resize & Linux DD Safety (`VentoyImageBuilder.kt`, `LinuxImageBuilder.kt`):** Passed `WindowsExperienceConfig.stock()` and cleared `$NEW_MNT/ventoy` before copying during exFAT resize (preventing stale tweaks from leaking into resized stock drives), added exact post-copy byte verification to Linux DD builds, and made Windows/Linux free-space checks overwrite-aware with a `dd` fallback for `truncate`.
  - **Concurrency, Downloads & Security (`MainActivity.kt`, `FastIsoDownloader.kt`, `UsbKeepAliveService.kt`, `WindowsDirectCatalog.kt`, `AndroidManifest.xml`):** Offloaded build cancellation root scripts to `Dispatchers.IO` with `try/finally` job cleanup, hardened ZIP extraction against path traversal (`\`/`..`) and low cache space, added pre-download free-space checks, exited foreground services cleanly (`stopSelf()`) if `startForeground()` fails, sanitized `renameImageFile()` with `IsoInspector` + MediaStore invalidation, filtered Multi-Boot Add-ISO replacement matching to root-level files, read live size in Resize Drive dialog, surfaced driver-pack errors, disabled WebView `allowFileAccess`/`allowContentAccess`, enforced HTTPS strictly on Microsoft/GitHub domains via `network_security_config.xml` + Kotlin protocol guards while preserving HTTP mirror redirects & LAN repos (`GAP-01`), removed unsafe UI `!!` assertions, and upgraded CI actions (`checkout@v5`, `setup-java@v5`).
  - **Second-Pass Audit Closure (`GAP-02`–`GAP-11`):** Added mounted-drive guards to all 8 mutating Multi-Boot operations, verified host free space & exact byte counts during sparse reclaim fallback and NTFS resize, invalidated `IsoInspector` on resize/reclaim, eliminated all remaining `awk` and `sed -i` Toybox dependencies across SHA-256 / USB I/O telemetry / ISO edition & size probes / Linux FAT32 config patching, made build cancellation race-free (`markBuildCancelled()` + `CancellationException` feedback), synced `downloadTargetMultiBootPath` in Settings backup/restore, made Windows/Linux sheet `lowSpace` indicators overwrite-aware, surfaced Multi-Boot driver-pack warnings in build completion feedback, quoted temp symlink test path, removed duplicate HTTP keep-alive header, and walked ancestor dirs in `getFreeSpaceBytes()`.
  - **Third-Pass Audit Closure (`R3-01`–`R3-04`):** Hardened Multi-Boot driver packing (`packDriversInjectionOnMounted`) with exact byte verification, partial-file removal, guaranteed `/data/local/tmp` cleanup, and `ventoy.json` injection gating; added mounted-file collision avoidance, exact byte verification, fail-loud error handling, and `IsoInspector` invalidation to `FastIsoDownloader` finalization; released `TurboDownloadService` WakeLock/WifiLock while paused and replaced blocking `Thread.sleep` with coroutine `delay()` in chunk retries; wired `VentoyManagerSheet` busy state into `FLAG_KEEP_SCREEN_ON` & temp-cache guard and removed unused `moveFileToDir()`.
  - **Fourth-Pass Airtight Closure (`FINAL-01`–`FINAL-07`):** Fixed `inspectWindowsEditions()` to fall back to bundled `7zzs` + `wimlib-imagex` when non-UDF Android kernels mount only the ISO9660 `README.TXT` bridge, and verified `sources/install.*` or `sources/boot.wim` after Windows ISO extraction; added `android:launchMode="singleTop"`, `FLAG_ACTIVITY_SINGLE_TOP`, and `onNewIntent()` to `MainActivity` so Home Screen quick-mount shortcuts never destroy running builds; resolved actual ISO byte size asynchronously before launching `WindowsBuilderSheet` from download completion; eliminated early-cancel WebView leak and added fast-fail `onReceivedError`/`onReceivedSslError` handlers in `WindowsDirectCatalog`; sanitized dynamic API filenames and new-folder inputs against `..`/`\`; preserved paused resumable downloads when starting a new download and removed ~700 lines of dead legacy downloader code; moved synchronous `StatFs` free-space checks in Compose sheets off the main thread onto `Dispatchers.IO`.

## v4.6.8 (2026-11-26)
- **Dedicated Full-Screen System Tweaks Screen (`SystemTweaksScreen.kt`, `WindowsCustomization.kt`, `AppPrefs.kt`):**
  - Replaced the nested bottom sheet with an edge-to-edge full-screen **System Tweaks** screen featuring collapsible sections with live active counts, an **"Active Only"** filter chip, unsaved-changes Back guard, inline `.cmd` preview (`Specialize.cmd`, `SetupComplete.cmd`, `Undo.cmd`), and a subtle first-time hint banner.
  - Added a live **Search Bar with Persistent Search History** (up to 8 recent queries stored in `AppPrefs.kt`, quick starter suggestion chips when empty, per-chip `×` removal, and Clear History).
  - Added a small **`ⓘ` Info Dialog** on every tweak explaining exact registry paths, services, scheduled tasks, impact level (`Safe` / `Caution` / `Removes Component`), and side effects.
  - Added **Custom System Tweaks Presets** (`+ Save Preset`, tap-to-apply, `×` delete, backed up in Settings Export/Import JSON v3) plus a live preset match / `(Modified)` badge.
  - Added an optional **"Add Undo Script"** badge toggle (OFF by default; excluded from active count and preset-modified status): when checked with active tweaks, drops an auto-elevated `Undo_PocketBoot_Tweaks.cmd` onto `%PUBLIC%\Desktop\`; when unchecked, drops nothing.
- **1:1 System Tweaks Parity, Official Presets & Pane 1 Cleanup (`WindowsCustomization.kt`, `SystemTweaksScreen.kt`):**
  - Expanded offline script catalog to 72 tweaks (DNS section, Aggressive WU Disable, and Block WU Driver Installs omitted): **Essential (21)** including an expandable **AppX Debloat Sub-Picker** (keep individual apps while removing the rest), **Customize Preferences (21)** including a 3-state **Multiplane Overlay (MPO)** selector (`Default`, `Disable MPO`, `Force Enable`), **Advanced — Caution (29)**, and **Performance Plans (1)**.
  - Added exact upstream **`Standard`**, **`Minimal`**, and **`Advanced`** presets alongside updated **`Desktop`** and **`Laptop`** presets built on the `Standard` baseline.
  - Moved **Classic Windows 10 Right-Click Menu** out of Pane 1 into **System Tweaks → Advanced** and auto-migrated legacy saved presets and Multi-Boot metadata cleanly (zero ghost counts).
- **Store-Safe Windows Update Pause, Security-Only Deferral & Windows Security (`WindowsCustomization.kt`, `SystemTweaksScreen.kt`):**
  - Added **Disable Windows Update (Store-Safe)**: sets dynamic install-UTC StartTime + `2099-12-31T23:59:59Z` EndTime/ExpiryTime + `FlightSettingsMaxPauseDays=30000` in `WindowsUpdate\UX\Settings` (Home & Pro) + `Policies\WindowsUpdate\AU` (`NoAutoUpdate=1`, `AUOptions=2`, `NoAutoRebootWithLoggedOnUsers=1`) while preserving Microsoft Store, Xbox Game Pass, Optional Features, and Windows Update driver installs.
  - Added **Security-Only Windows Updates** (365-day Feature / 4-day Quality deferral, mutually exclusive with Disable Windows Update) and **Disable Windows Security (Defender)** policies with clear `ⓘ` Tamper Protection guidance.
- **Reliability & Multi-Boot Parity Hardening (`WindowsCustomization.kt`, `WindowsImageBuilder.kt`):**
  - Upgraded Multi-Boot self-contained unattend XML to GZip-compress and chunk `PocketBoot_Specialize.cmd`, `SetupComplete.cmd`, and optional `Undo_PocketBoot_Tweaks.cmd` into short (~1,200-char) stagers, preventing 8 KB command-line overflows and giving Multi-Boot full parity for Restore Point, Cleanup, and Undo Script.
  - Wired `winUtil` into `buildSetupCompleteScript()` with headless DISM cleanup (no Session-0 `cleanmgr` hang) and VSS-ready Restore Point creation (`SystemRestorePointCreationFrequency` throttle bypass).
- **Clean Attribution (`SettingsScreen.kt`, `WindowsCustomization.kt`, `WindowsImageBuilder.kt`):**
  - Scrubbed all remaining user-facing `WinUtil` strings from UI and logs; credited **Chris Titus Tech WinUtil (MIT)** exclusively inside **Settings → Open-Source Credits**.

## v4.6.7 (2026-11-26)
- **Fixed Windows Setup "Install driver to show hardware" & Missing Drive on Auto-Mount (`MainActivity.kt`, `WindowsImageBuilder.kt`, `VentoyImageBuilder.kt`, `BuildThermalHelper.kt`):**
  - Switched post-build auto-mount for Windows USB and Multi-Boot drives (and Multi-Boot recommended mount mode) from Read-Only USB (`USB_RO`) to **Writable USB (`USB_RW`)** so Windows/WinPE `ntfs.sys` can cleanly mount fresh Linux-created NTFS volumes.
  - Added shared `BuildThermalHelper.unmountAndDetachClean()` clean-flush unmount loop (up to 10 × 1 s `sync` + real `umount` retries before lazy fallback, loop detach, and final `sync`) across Windows, Linux, and Multi-Boot builders (with `\040` space-escaped `/proc/mounts` matching) to prevent unflushed NTFS handoffs.
  - Updated auto-mount switch subtitles across Windows, Multi-Boot, and Linux builders (Linux now accurately reflects RW vs. RO based on persistence mode).
- **Hidden `UEFI:NTFS` Partition in Windows Explorer (`DiskPartitioner.kt`):**
  - Updated GPT Partition 2 (`UEFI:NTFS`) attributes from `0x9000000000000000` to **`0xD000000000000001`** (`PLATFORM_REQUIRED | READ_ONLY | HIDDEN | NO_DRIVE_LETTER`) so the 1 MB helper partition no longer appears as an extra drive letter (`G:`) in Windows Explorer while remaining UEFI-bootable and ignored by Windows Setup.
- **Hybrid 1-Line Editable Volume Labels & Multi-Boot Polish (`IsoInspector.kt`, `WindowsImageBuilder.kt`, `LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`):**
  - **Windows USB:** Shortened default NTFS label to 1-line Explorer-safe **`POCKETBOOT-WIN 11`** (`WIN 10`, `WIN 8.1`, `WIN 7`, `WIN SRV`; FAT32 `PB-WIN11`) so Windows 11 Tiles view always displays free/total drive capacity, with an editable **USB Volume Label** box, >20-char wrap warning, and automatic WIM-edition OS upgrade for generic ISO filenames.
  - **Multi-Boot:** Changed default filename and NTFS label to **`POCKETBOOT Multi ISO`** (`PB MultiISO` on exFAT), added editable **USB Volume Label** box, added `-c 4096` to NTFS formatting, preserved custom labels during Resize Path B via Toybox-compatible `blkid` parsing (with PID-tracked cancel & clean flush), fixed untouched `Auto Select` exFAT default (`PB MultiISO`), cleaned partial `.img` on build error, and updated `IsoInspector.quickGuessByName()` to recognize `"multi iso"` / `"multi boot"` immediately.
  - **Linux & Tool (Extracted FAT32):** Defaulted FAT32 volume label to the **original ISO-9660 disc label trimmed to 11 chars** (editable), added case-insensitive boot-config label syncing (`CDLABEL=`, `root=live:LABEL=`, `archisolabel=`, `misolabel=`, and GRUB `search -l/--label`), deduplicated `persistent`/`persistence` injection across case-insensitive `.cfg` files, and wrote standard LBA CHS (`FE FF FF`) MBR entries via `DiskPartitioner.buildLinuxFat32MbrSector()`.
- **Native Setup Preserved with Full Unattended OOBE + Edition Choice (`WindowsImageBuilder.kt`, `WindowsCustomization.kt`):**
  - Routed `Full Unattended OOBE Skip` + `"Ask during Setup"` strictly through `Panther\unattend.xml` (no `windowsPE` pass), keeping *"Previous version of Setup"*, Edition picker, and *"I accept"* while skipping all OOBE screens; pre-selecting an edition chip still injects `/Autounattend.xml` into `boot.wim`.
- **App-Wide Brand Scrub (`MainActivity.kt`, `WindowsImageBuilder.kt`, `WindowsCustomization.kt`, `LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`):**
  - Scrubbed all user-facing `IDM`, `Ventoy`, and `Rufus` branding from UI text, badges, progress dialogs, and Activity Log messages app-wide while keeping open-source attributions exclusively in **Settings → Open-Source Credits**.

## v4.6.6 (2026-11-25)
- **Versioned USB Volume Labels (`WindowsImageBuilder.kt`):**
  - Probed Windows version and exact `BUILD.SPBUILD` from the source ISO's WIM XML header (with filename and PID-tracked `boot.wim` fallbacks) to label NTFS Partition 1 as **`POCKETBOOT- Win 11 -26300.9974`** (up to 32 chars; FAT32 fallback `PB11-26300`).
- **Exact Rufus OOBE & Local Admin Account Parity (`WindowsCustomization.kt`):**
  - Decoupled `Bypass Online Microsoft Account` from `HideWirelessSetupInOOBE` (so turning OFF *Skip Wi-Fi Setup* is respected) and gated `HideLocalAccountScreen` + `HideOnlineAccountScreens` strictly to pre-created local accounts (preventing OOBE dead-ends when *Full Unattended OOBE Skip* is enabled without a username, with an inline UI tip).
  - Added `<HideLocalAccountScreen>true</HideLocalAccountScreen>` and `<FirstLogonCommands>` (`net accounts /maxpwage:unlimited`, disabling 42-day password expiry) for pre-created Local Admin accounts, with strict alphabetical XSD child element ordering across `Microsoft-Windows-Shell-Setup`, `<OOBE>`, `<AutoLogon>`, `<FirstLogonCommands>`, and `<LocalAccount>`.
- **Single-Pass `boot.wim` Update, Tracked Cancel & Accurate Preview (`WindowsCustomization.kt`, `WindowsImageBuilder.kt`):**
  - Unified `LabConfig` hive patching and `/Autounattend.xml` injection into a single `wimlib-imagex update` pass (`patchBootWimSnippet`), fixed the Unattended Mode fallback so replacement `Autounattend.xml` (with `LabConfig`) cleanly overwrites `/Autounattend.xml` in `boot.wim` if `reged` fails, and updated the Activity Log to `Part2 UEFI:NTFS`.
  - Routed Win 7 UEFI, CA 2023 bootloaders (with `sources/boot.wim` Index 2 fallback), Step 3 label-probe `7zzs`, and `/Drivers` `cp -rf` through `BuildThermalHelper.runIsolatedRootScript(..., trackPid = true)` with instant cancel checks.
  - Passed `selectedEditionIndex` into `WindowsTwoPaneCustomizer` so **Preview XML** accurately displays `boot.wim\Autounattend.xml`, `Panther\unattend.xml`, or a clean Pure Stock note.

## v4.6.5 (2026-11-25)
- **Fixed Windows Setup `PrepareSystemVolume` (`0x80004005`) Failure (`DiskPartitioner.kt`):**
  - Changed Windows USB GPT Partition 2 (`UEFI:NTFS`) from `GUID_ESP` (`Type: System`) to **Microsoft Basic Data Partition (`GUID_BASIC_DATA`)** with GPT attributes `0x9000000000000000` (`NO_DRIVE_LETTER | READ_ONLY`) and name `UEFI:NTFS`, matching official Rufus byte-for-byte.
  - Resolves *"Windows could not prepare the computer to boot into the next phase of installation"* across both Windows 11 Setup and *"Previous version of Setup"*, while keeping `GUID_ESP` explicitly enabled for Ventoy `VTOYEFI`.
- **Core Rufus Engine Parity (`WindowsCustomization.kt`, `WindowsImageBuilder.kt`):**
  - Exported `TMPDIR`, `HOME`, and `WIMLIB_IMAGEX_IGNORE_CASE=1` in all offline `wimlib-imagex` helpers (`boot.wim` LabConfig patch, `Autounattend.xml` injection, CA 2023 bootloaders, Win 7 UEFI fix) and added `>= 4096 B` hive integrity checks before/after `reged`.
  - Injected `/Autounattend.xml` directly into `sources/boot.wim` Index 2 root (official Rufus method) whenever WinPE unattended mode is needed (pre-selected edition, Skip OOBE, or LabConfig fallback), eliminating duplicate USB-root + `Panther/unattend.xml` conflicts.
  - Added `WindowsCustomizationEngine.sanitizeWindowsUsername()` (Rufus `#2991` parity) to strip `&` and Windows-illegal characters and reject reserved names (`Administrator`, `Guest`, `CON`, `NUL`, etc.) so OOBE account creation never fails.
  - Updated CA 2023 bootloader patching to also replace `efi/microsoft/boot/bootmgfw.efi` when present, and automatically enforced CA 2023 bootloaders whenever `Apply SkuSiPolicy.p7b` is enabled.
- **Filesystem & OEM Compatibility (`WindowsImageBuilder.kt`):**
  - Added explicit 4 KB cluster sizing (`mkntfs -c 4096`) and preserved the source ISO's PVD volume label (fallback `POCKETBOOT`) when formatting Partition 1 on NTFS and FAT32.
  - Upgraded `sources/ei.cfg` unlock template to `[EditionID]` (blank) + `[Channel] Retail` + `[VL] 0` so OEM Home-keyed laptops reliably show all Windows editions.
- **UI/UX Transparency (`WindowsCustomization.kt`, `WindowsImageBuilder.kt`):**
  - Added a live Setup Mode pill in `WindowsBuilderSheet` (*Pure Stock ISO*, *Rufus Native Mode*, or *Unattended Mode*), a one-tap **"Stock (No Tweaks)"** chip, live reserved-username error feedback, CA 2023 ↔ `SkuSiPolicy` switch interlocking, dynamic Preview XML tab title, and wired-Ethernet OOBE guidance on `Bypass Online Microsoft Account`.

## v4.6.4 (2026-11-25)
- **True Official Rufus Parity in Windows USB Builder (`WindowsImageBuilder.kt`, `WindowsCustomization.kt`, `build-apk.yml`):**
  - Re-bundled static ARM64 `libchntpw.so` (`reged-static`) to patch the 5 `Setup\LabConfig` hardware bypass keys directly into `sources/boot.wim` Index 2 offline `SYSTEM` hive.
  - Stopped writing USB-root `autounattend.xml` for standard builds—staging OOBE/Specialize tweaks solely in `sources/$OEM$/$$/Panther/unattend.xml` (`includeWindowsPePass = false`). Restores ***"Previous version of Setup"***, Product Key, Edition picker, and the ***"I accept"*** License Terms screen in Windows 11 24H2/25H2/26H2 Setup.
  - Defaulted `qolImprovements` to `false` and added `needsSpecializeScript()` so standard Rufus-style builds inject pure XML with zero `.cmd` scripts (`SetupComplete.cmd` / `PocketBoot_Specialize.cmd` are only written when QoL, Classic Menu, Sponsored Bloat, WinUtil, or a Custom Script is opted in).
  - Scoped `<HideEULAPage>true</HideEULAPage>` strictly to `skipOobe`, wired bundled `libmkfs_fat.so` into the FAT32 fallback, tracked PID on loop-mount fallback copy, updated Preview XML & Pre-Select Edition helper text, and removed dead `WindowsBuildConfig` fields and unused `xmlEscape()`.
- **Diagnostics & Credits (`BuildThermalHelper.kt`, `DiagnosticsSheet.kt`, `SettingsScreen.kt`):**
  - Added `reged` (`libchntpw.so`) check to **Pre-Flight Diagnostics → Windows Imaging Tools** and credited `chntpw / reged (GPLv2)` in Open-Source Credits.

## v4.6.3 (2026-11-25)
- **Android 15 Lifecycle & Edge-to-Edge Fixes (`AndroidManifest.xml`, `FastIsoDownloader.kt`, all 10 UI files):**
  - Preserved `MainActivity` across orientation/screen-size/keyboard config changes so rotating the phone never kills active USB or Ventoy builds.
  - Added `TurboDownloadService.onTimeout(startId, fgsType)` for Android 15 `dataSync` foreground service compliance (pauses cleanly with `.pbmeta` state saved).
  - Applied `.navigationBarsPadding().imePadding()` to all 12 `ModalBottomSheet`s so primary CTA buttons and text inputs never hide behind 3-button navigation bars or software keyboards.
- **Unified Thermal Control, PID-Tree Cancel & Conflict Guards (`LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`, `MainActivity.kt`, `SettingsScreen.kt`):**
  - Wired `BuildThermalHelper` thermal limits, cooldown checks, and immediate PID-tree process termination on Cancel into both Linux and Ventoy builders.
  - Blocked concurrent USB/Ventoy builds and locked **Settings → Clean Temp** while any build or download is active.
- **Data Safety & Dual-LUN Fixes (`UsbGadgetEngine.kt`, `MainActivity.kt`, `BrowseAndBrowserSheets.kt`, `WindowsImageBuilder.kt`, `CreateBlankSheet.kt`):**
  - Fixed Dual-LUN deletion in both the Drives screen and Root File Browser so deleting a mounted image only unmounts its specific LUN and keeps `UsbKeepAliveService` alive if the other LUN is still mounted.
  - Added `UsbGadgetEngine.sanitizeOutputFileName()`, mounted-target & source-ISO overwrite guards, inline overwrite warning banners across all 4 image builders, `extraDriversDir` sizing in `WindowsImageBuilder.kt`, and `syncMediaStoreFileSize()` in `createBlankImage()`.
- **Network Thread Safety, Copy & Code Hygiene (`WindowsDirectCatalog.kt`, `FastIsoDownloader.kt`, `distros.json`, `AppPrefs.kt`):**
  - Replaced unsynchronized WebView flags with `AtomicBoolean`, isolated Microsoft CDN cookies to a local `CookieManager` (no global `CookieHandler.setDefault` mutation), updated all 6 stale `'All Channels'` error strings, synced catalog version to `463`, and removed all 38 unused imports across 7 Kotlin files.

## v4.6.2 (2026-11-25)
- **Removed Windows ISO Slimmer (`WindowsIsoSlimmer.kt`):** Completely removed `WindowsIsoSlimmer.kt`, its File Info action card, bottom sheet, and coroutine state in `MainActivity.kt`, plus unused `cleanStock()` in `WindowsCustomization.kt`.
- **Dropped Unused `GNU xorriso` Binary (`build-apk.yml`, `BuildThermalHelper.kt`, `DiagnosticsSheet.kt`, `SettingsScreen.kt`):** Removed `libxorriso.so` cross-compilation and `XOR_SMOKE` from GitHub Actions CI, removed `xorriso` from open-source credits and diagnostics (`Windows Imaging Tools` now checks `7zzs` and `wimlib`), and simplified `BuildThermalHelper.kt` for **Windows USB Builder**.

## v4.6.1 (2026-11-25)
- **ISO Slimmer Official-ISO Parity (`WindowsIsoSlimmer.kt`):**
  - Added case-insensitive resolution for `sources/`, `efi/`, and `boot/` folders plus full split-WIM (`install.swm` `--ref`) source support.
  - Defaulted ISO Slimmer to **Clean Official Stock** (all tweaks OFF unless enabled), auto-enabled `sources/ei.cfg` when trimming editions, decoupled `useCa2023Bootloaders` from `autounattend.xml`, and auto-detected `uiLang` from `lang.ini`.
  - Switched UEFI boot image preference to official `efisys.bin` (preventing Setup reboot loops), added >3.95 GiB multi-edition ESD auto-fallback to split WIM (`install*.swm`), added Win 7 UEFI fix, preserved source ISO-9660 volume IDs, and added atomic `.tmp.iso` packing with PVD size + `7zzs -tiso` verification.
- **Windows USB Builder & Customization Fixes (`WindowsImageBuilder.kt`, `WindowsCustomization.kt`):**
  - Made `sources/`, `efi/`, CA 2023, and Win 7 UEFI snippets case-safe and `.swm`-aware; updated `inspectEditionsViaBundledTools()` to detect `install.swm`.
  - Separated `Panther/unattend.xml` (`includeWindowsPePass = false`) from root `autounattend.xml` and passed auto-detected `uiLang`.
- **Reliable Cancel & MTP Sync (`BuildThermalHelper.kt`, `MainActivity.kt`, `FastIsoDownloader.kt`, `LinuxImageBuilder.kt`, `VentoyImageBuilder.kt`, `UsbGadgetEngine.kt`):**
  - Added native PID-tree tracking and immediate process termination when cancelling ISO Slimmer or Windows USB Builder.
  - Wired `UsbGadgetEngine.syncMediaStoreFileSize()` into all ISO/IMG builders and downloads so overwritten images sync byte-exact over USB MTP, and removed stale `pb_winbuild_cache` temp stat counting.

## v4.6.0 (2026-11-25)
- **Removed On-Phone UUP ISO Builder:** Removed `WindowsBuildEngine.kt`, `MicrosoftUupClient.kt`, `VirtualEditionsPlugin.kt`, `WindowsBuildMonitorSheet.kt`, `sync-uup-builds.yml`, `uup-builds.json`, UUP settings/caches, and `IsoBuilderService` / `IsoBuilderActionReceiver`. Eliminates OOBE servicing loops, offline Edge/AppX issues, and ~400 KB of high-maintenance code.
- **Standalone Build Thermal Helper (`BuildThermalHelper.kt`):** Preserved **Cool / Balanced / Max Speed** thermal profiles (`taskset` core affinity, `nice`/`ionice`, thread limits) and **Auto Thermal Cooldown** and wired them into both **Windows ISO Slimmer** and **Windows USB Builder** — with zero impact on normal USB Gadget ISO/IMG mounting.
- **Streamlined Official Windows Downloads (`WindowsDownloadSheet.kt`, `WindowsDirectCatalog.kt`):** Tapping Windows 11, 10, or 8.1 opens straight into Official Microsoft Retail ISOs with Release, Architecture, Language search, Copy Link, and Turbo Download.
- **Leaner CI & Cleaner Diagnostics (`build-apk.yml`, `DiagnosticsSheet.kt`, `UsbGadgetEngine.kt`):** Dropped unused `cabextract` and `chntpw` cross-compilation steps, updated Pre-Flight Diagnostics for `7zzs`/`wimlib`/`xorriso`, and simplified temp cache cleanup to reclaim any old `.pocketboot_tmp` UUP folders.

## v4.5.0-v26.4.1 (2026-11-25)
- **OOBE "Why did my PC restart?" Hotfix:** Removed the premature `Winlogon\Shell` overwrite and `taskkill /im explorer.exe` from the top of `PocketBoot_Updates.cmd` (which fired ~3 s after `SetupComplete.cmd` before `OOBEInProgress` flipped to `0x1`, crashing `defaultuser0` OOBE).
- **Safe Fullscreen Pre-Desktop Overlay on Boot 1 & Boot 2:** Boot 1 launches `PocketBoot_WaitScreen.ps1` directly from `HKLM\...\Run` (zero CMD flash, fullscreen `TopMost` dark overlay after OOBE without killing `explorer.exe`), while Boot 2 sets `Winlogon\Shell` only *after* Phase 1 DISM completes and verifies `OOBEInProgress`, `WWAHost.exe`, and `msoobe.exe` are all inactive.
- **Reliable Offline Edge MSI Install:** Deferred `MicrosoftEdgeEnterprise.msi` installation to `PocketBoot_Updates.cmd` (`SystemSetupInProgress=0`) when updates are queued so Windows Installer (`msiserver`) installs it cleanly on the first attempt.

## v4.5.0-v26.4 (2026-11-25)
- **All Inbox Store Apps Default ON + UI Simplification:** Removed extra 4-way Store App sub-options in Download & Offline Rebuild sheets; replaced with a single default-ON *Include All Inbox Store Apps* toggle (always visible for Win 11 builds).
- **Bulletproof Store Apps Fetcher (Zero Silent Loss):** Added 2.2 s UUPdump pacing, fixed `MicrosoftUupClient.kt` to always merge embedded `<Files>` from `GetExtendedUpdateInfo2`, added zero-rate-limit Direct Microsoft Store App failover, pre-build manifest audit logging, and a hard guard that aborts instead of building a 0-app ISO.
- **Guaranteed Offline Microsoft Edge:** Added automatic fallback to official Microsoft Edge Enterprise Stable MSI (`edgeupdates.microsoft.com/api/products?view=enterprise` + Microsoft fwlink fallback) cached in `PKGS/` and installed silently during `SetupComplete.cmd` (with post-boot retry) when `Edge.wim` is absent.
- **Restored "Previous version of Setup":** Patched the 5 `LabConfig` hardware bypass keys directly into `boot.wim` Index 2's offline `SYSTEM` hive (`chntpw`) and omitted root `autounattend.xml` while keeping `$OEM$\$$\Panther\unattend.xml` (Microsoft Implicit Search Order #3).
- **Full Pre-Desktop Installation & Dark-Mode Progress Screen:** Locked `Winlogon\Shell` immediately after `OOBEInProgress=0x0` (before Phase 1 DISM starts), suppressed early `explorer.exe`, and added a fullscreen dark-mode WinForms overlay (`PocketBoot_WaitScreen.ps1`) with live phase indicator, single progress bar, elapsed timer, and anti-lockout watchdog so the user never sees a `24H2` desktop before `26H2` finishes.
- **Servicing Reliability & Polish:** Checked CBS `RebootInProgress` before burning servicing boot attempts, extended post-LCU `TiWorker` settle wait, fixed `/ResetBase` via a self-deleting post-reboot background task, skipped known-failing `MicrosoftSolitaireCollection` retries, fixed unescaped `&` in batch `echo` lines, and auto-saved `PocketBoot_LastBuild.log` on every successful build.

# Changelog

## v4.5.0-v26.3.2 (2026-11-24)
- **Gate 2B (`7zzs`) Fix:** Renamed Step 4 atomic temp ISO from `.iso.tmp` to `.tmp.iso` and passed `-tiso` explicitly so `7zzs` never misidentifies or deletes a valid freshly packed ISO; cleaned orphan temp ISOs on cancel/failure.
- **MTP / MediaStore Sync Hardening (`Gate 2C`):** Added `--user 0` to all root `content` CLI calls, forced FUSE `/storage/emulated/0` dentry revalidation before scanning, and replaced the blind 600 ms sleep with a blocking `CountDownLatch` `MediaScannerConnection` callback.
- **UUP Retention & Cache UX Fixes:** Replaced GNU `\|` regex in `updateConversionKeepPackages()` with Toybox-compatible `sed -e` expressions; honored explicit OFF toggles in both Download and Offline Rebuild sheets; excluded kept `isCachedReady` `PKGS/` folders from Settings *Temp & Build Cache* size stats.
- **Offline `Edge.wim` Merge Fix:** Exported `WIMLIB_IMAGEX_IGNORE_CASE=1` and passed `--no-acls` on `wimlib-imagex update` so Edge overlays cleanly without case-duplicate directories on Android/Linux.

## v4.5.0-v26.3.1 (2026-11-24)
- Fixed Kotlin compilation errors in `WindowsBuildEngine.kt` (raw-string escaping for `sed`/`grep` commands and removed duplicate `qOutIso` declaration; credited existing ISO size in Step 4 free-space check).

## v4.5.0-v26.3 (2026-11-24)
- **MTP Truncation Fix (3-layer):** Pre-pack MediaProvider purge before `xorriso` writes, atomic `.tmp` ISO packing + rename, and `Gate 2C` MediaStore `_size` verification & force-sync.
- **UUP Package Retention Fix:** Persisted `keepUupPackagesAfterBuild` (default `true`) in `AppPrefs.kt`, synced live Build Monitor toggle to `pb_build.json`, protected existing cached builds on re-runs, and preserved `isCachedReady` folders during temporary cache cleanup.
- **Offline Microsoft Edge (`Edge.wim`):** Added `Edge.wim` manifest support and automatic Step 3/4 `install.wim` integration when present.
- **Documentation:** Added `PROGRESS.md`, `TODO.md`, `KNOWN_ISSUES.md`, and `CHANGELOG.md`.

## v4.5.0-v26.2 (2026-11-24)
- Fixed OOBE *"Why did my PC restart?"* loop by keeping `Winlogon\Shell = explorer.exe` during OOBE and polling `OOBEInProgress = 0` before servicing.
- Fixed non-elevated `PocketBoot_WaitScreen.cmd` watchdog check.
- Added `Gate 2A` ISO-9660 Primary Volume Descriptor exact byte-size audit.
