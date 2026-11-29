# PocketBoot Pending Tasks (`v4.13.0`, `versionCode = 44`)

1. **GitHub Actions CI Verification (`v4.13.0-final`):** Push and confirm:
   - `gradle testDebugUnitTest --stacktrace` (all 12 JUnit suites including `Wave8HardeningTest` & `Wave9FeaturesTest`) passes green.
   - All 10 bundled ARM64 tools pass `test -x`, `ARM aarch64` ELF check, and zero-`INTERP` static check, generating `build-provenance.txt`.
   - `gradle lintDebug --stacktrace`, `gradle assembleDebug --stacktrace`, and `gradle assembleRelease --stacktrace` (R8 shrink/minify) all pass green.
2. **Optional Release Signing Secrets (GitHub Repository Settings):**
   - When ready to distribute signed public APKs on `v*` tags, configure `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` in GitHub Actions Secrets.
3. **On-Device Smoke & Hardware Verification (Pending CI APK Install):**
   - **UI/UX & Drives:** Verify Sheet-first modals, Drives long-press multi-select (Hide/Delete/Copy to Multi-Boot), Storage Hygiene Dashboard, Zstd `.img` archiving, Image Loop Explorer Rename/Multi-Select/Text Viewer, and 2×1 Home Screen Widget.
   - **Downloader:** Verify Wi-Fi-Only Guard (toggle Wi-Fi off/on), 120 s network-drop recovery, Bandwidth Limit (`5`/`10`/`20 MB/s`), Queue Move-to-Top, Duplicate ISO Warning, Download History Re-Verify, and Share-to-PocketBoot from Chrome & file managers.
   - **Windows & Multi-Boot:** Verify Slim Single-Edition trim (`wimlib-imagex export`), External `autounattend.xml` import, Generic Product Key injection, Driver Pack `.inf` arch badges, and Ventoy Visual Theme Studio on PC firmware.
   - **Rooted USB & Disposable OTG Media Only:** Verify BIOS Compatibility Profile, 1-tap `RO ↔ RW` remount, Active-Transfer Eject Guard, USB-C Cable Speed diagnostic, and Read-Only OTG USB Drive Backup (`.img` & `.img.zst`).
