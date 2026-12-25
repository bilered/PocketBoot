<div align="center">

<img src="assets/pocketboot-icon.png" alt="PocketBoot Icon" width="128" height="128" />

# PocketBoot

**Turn your rooted Android phone into a pocket bootable USB-C drive.**  
Mount ISOs & IMGs over USB ConfigFS, build customized Windows & Linux bootable drives, manage Ventoy Multi-Boot images, and flash physical USB-C OTG drives — all without a PC.

<p>
  <a href="https://github.com/bilered/PocketBoot/releases/latest">
    <img src="https://img.shields.io/github/v/release/bilered/PocketBoot?label=release&color=F59E0B&style=for-the-badge" alt="Latest Release" />
  </a>
  <a href="https://github.com/bilered/PocketBoot/actions/workflows/build-apk.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/bilered/PocketBoot/build-apk.yml?branch=main&label=build&color=22C55E&style=for-the-badge" alt="CI Build" />
  </a>
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 10+" />
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-1E2025?style=for-the-badge" alt="ARM64" />
  <img src="https://img.shields.io/badge/Root-Magisk%20%7C%20KernelSU%20%7C%20APatch-F59E0B?style=for-the-badge" alt="Root Required" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge" alt="GPL-3.0 License" />
  </a>
</p>

<p>
  <a href="https://github.com/bilered/PocketBoot/releases/latest"><strong>⬇️ Download v1.0.0 APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#-screenshots">Screenshots</a>
  &nbsp;·&nbsp;
  <a href="#-features">Features</a>
  &nbsp;·&nbsp;
  <a href="#-compatibility">Compatibility</a>
  &nbsp;·&nbsp;
  <a href="#-faq--troubleshooting">FAQ</a>
</p>

</div>

---

## ✨ Why PocketBoot?

Stop carrying a keychain full of flash drives. PocketBoot turns a rooted Android phone into a full OS rescue, installer, and multi-boot workstation — complete with native dark/amber Material 3 UI, adaptive + **Android 13+ Material You themed icon**, and bundled static ARM64 disk tools.

> **Zero telemetry · Open source · Built for real technicians and power users.**

---

## 📸 Screenshots

<div align="center">
<table>
  <tr>
    <td align="center" width="25%">
      <img src="assets/screenshots/01-home-dual-lun.jpg" alt="Dual-LUN Mounted Home Screen" width="210" /><br />
      <sub><strong>Dual-LUN Mounted</strong><br />USB 3.0 · RW→RO toggle</sub>
    </td>
    <td align="center" width="25%">
      <img src="assets/screenshots/02-catalog.jpg" alt="OS Catalog" width="210" /><br />
      <sub><strong>OS Catalog</strong><br />Windows & Linux distros</sub>
    </td>
    <td align="center" width="25%">
      <img src="assets/screenshots/03-catalog-versions.jpg" alt="Distro Versions Picker" width="210" /><br />
      <sub><strong>Version Picker</strong><br />Official SHA-256 hashes</sub>
    </td>
    <td align="center" width="25%">
      <img src="assets/screenshots/05-download-inspector.jpg" alt="Turbo Download Inspector" width="210" /><br />
      <sub><strong>Download Inspector</strong><br />Live chart · 8x chunks</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="assets/screenshots/04-transfers.jpg" alt="Transfers Screen" width="210" /><br />
      <sub><strong>Transfers & Queue</strong><br />1–4 active downloads</sub>
    </td>
    <td align="center" width="25%">
      <img src="assets/screenshots/06-multiboot-builder.jpg" alt="Create Multi-Boot Drive" width="210" /><br />
      <sub><strong>Multi-Boot Builder</strong><br />Sparse Ventoy .img</sub>
    </td>
    <td align="center" width="25%">
      <img src="assets/screenshots/07-image-explorer.jpg" alt="Image File Explorer" width="210" /><br />
      <sub><strong>Image Explorer</strong><br />Edit files inside .img</sub>
    </td>
    <td align="center" width="25%">
      <img src="assets/screenshots/08-blank-drive.jpg" alt="Create Blank USB Drive" width="210" /><br />
      <sub><strong>Blank USB Drive</strong><br />Custom Quick Templates</sub>
    </td>
  </tr>
</table>
</div>

---

## 🚀 Features

<details open>
<summary><strong>🔌 USB Gadget Mounting & Dual-LUN</strong></summary>

- Mount any `.iso` or `.img` directly over Linux **ConfigFS `f_mass_storage`** as **CD-ROM**, **Read-Only USB**, or **Writable USB**.
- Save 1-tap **Dual-LUN combos** (LUN 0 + LUN 1 simultaneously) when supported by your kernel, with live **RW ↔ RO** switching.
- **Dynamic SELinux patching (`ls -Z`)** for Magisk, KernelSU, and APatch — plus automatic **loop-device fallback** when a kernel rejects direct FUSE/SD paths.
- Post-mount **`lun.X/file` readback verification**, USB-C hot-plug **Keep-Alive Watchdog**, Quick Settings tile, and home screen widget.
</details>

<details open>
<summary><strong>🪟 Rufus-Style Windows & 🐧 Linux USB Builders</strong></summary>

- Convert any **Windows 7 / 8.1 / 10 / 11 / Server** ISO into a bootable **GPT/MBR NTFS + UEFI:NTFS** `.img`:
  - TPM, Secure Boot, RAM & Microsoft Account (`BypassNRO`) bypasses
  - Local account setup, edition picker, `ei.cfg` unlock & **WinUtil-style System Tweaks**
  - Reusable `.inf` / `.zip` / `.7z` **Driver Pack Library** (Storage/VMD/Wi-Fi/LAN)
  - Offline `boot.wim` `LabConfig` hive patching + Undo script support
- Create **Linux Live USBs** in **Hybrid DD + ext4 Persistence** or **Extracted FAT32 (UEFI-only)** mode.
- **Background-safe foreground build service** with wake lock, live notification + Cancel, and Cool / Balanced / Max Speed thermal profiles.
</details>

<details open>
<summary><strong>📚 Ventoy Multi-Boot & On-Phone .img Explorer</strong></summary>

- Create, update, **resize (non-destructive)**, and reclaim sparse space on **Multi-Boot `.img`** drives.
- Manage per-ISO **Linux ext4 persistence `.dat`**, GRUB themes, menu aliases, timeouts, and per-ISO Windows tweak templates.
- **Built-in Image Loop Explorer:** Browse, import/export files & folders, preview/edit **UTF-8 / UTF-16** config files (atomic save, Discard returns to preview), and safely auto-close when mounted to PC.
- **Create Blank USB Drive** with custom **Quick Templates** (add your own, tap to apply, long-press to edit or delete) + **Grow & Shrink `.img`** slider (NTFS/ext4/Raw).
</details>

<details open>
<summary><strong>💾 Direct USB-C OTG Pen Drive Flasher</strong></summary>

- Flash physical USB-C OTG drives with **0 GB phone `.img` overhead** across 4 modes:
  1. **Direct Windows USB** (GPT/MBR + NTFS + UEFI:NTFS + tweaks & drivers)
  2. **Direct Linux + Persistence** (full-drive dynamic ext4 persistence)
  3. **Direct Multi-Boot USB**
  4. **Raw / Streaming DD** (`.img` / `.xz` / `.gz` / `.zst` with read-back verification)
- Backup/clone physical USB drives directly to `.img` or `.img.zst` (including read-only / write-protected drives).
- Protected by multi-layer hardware safety checks so internal storage can never be targeted.
</details>

<details open>
<summary><strong>⬇️ OS Catalog & Multi-Connection Turbo Downloader</strong></summary>

- Curated, auto-updating **Linux, Rescue, Server & Security** catalog backed by GitHub Pages (`distros.json`), plus **Windows Archive (NTriver)** and **Microsoft Direct CDN**.
- **Multiple concurrent active downloads (`1–4`)** with automatic FIFO queueing, duplicate protection, per-item controls, and aggregate progress notifications.
- **Resumable multi-chunk downloader** (up to 16 connections per file) with dynamic tail-splitting, live speed graph, Wi-Fi-only guard, shared bandwidth limiter, **SHA-256 auto-verification**, and expired-URL auto-refresh.
- **Compressed Image Engine:** Extract `.xz`, `.gz`, and `.zst` images using bundled static ARM64 `7zzs` and `zstd`.
</details>

<details open>
<summary><strong>🩺 Diagnostics, Persistent Logs & Polish</strong></summary>

- **Pre-Flight Diagnostics:** Checks Root, ConfigFS, Multi-LUN, ARM64 ABI, filesystems, and sequential storage speed — plus **one-tap privacy-safe Share Compatibility Report** (no personal filenames).
- **Persistent Activity Log** (`pocketboot.log`) with rotation and 1-tap export.
- **Adaptive Variation A icon** (fits all launcher mask shapes + **Android 13+ Material You Themed Icons**).
- **1-tap Battery Optimization helper** to protect long mounts and builds from OEM task killers.
- **In-app GitHub Release update checker** (HTTPS-enforced).
</details>

---

## 📱 Compatibility

| Requirement | Support |
|---|---|
| **Android Version** | Android 10 – 16 (`minSdk 29`, `targetSdk 35`) |
| **CPU Architecture** | **`arm64-v8a` only** (bundled native disk tools are static ARM64) |
| **Root Manager** | **Magisk**, **KernelSU**, or **APatch** (`su -mm` with `su -c` fallback) |
| **USB Controllers** | Qualcomm (`dwc3`), MediaTek (`ssusb` / `mtu3` / `musb`), Exynos, Tensor |
| **Kernel Requirement** | `ConfigFS` with `f_mass_storage` for virtual mounting *(OTG Flash works even without it)* |
| **Dual-LUN** | Auto-probed; gracefully falls back to Single-LUN if kernel disallows `lun.1` |

---

## ❓ FAQ & Troubleshooting

<details>
<summary><strong>My phone says the kernel lacks <code>f_mass_storage</code></strong></summary>

Some stock OEM kernels strip the USB Mass Storage gadget driver. You can either flash a custom kernel with `CONFIG_USB_F_MASS_STORAGE=y`, or use PocketBoot's **Direct USB-C OTG Flasher** (which writes to physical flash drives and doesn't need `f_mass_storage`).
</details>

<details>
<summary><strong>PC doesn't detect the mounted drive after plugging in</strong></summary>

1. Use the **Reconnect** button on the mounted status card.
2. Disable Battery Optimization via **Settings → System → Battery Optimization** (especially on HyperOS, ColorOS, and One UI).
3. Run **Settings → Pre-Flight Diagnostics → Share** to inspect your kernel's UDC and ConfigFS setup.
</details>

<details>
<summary><strong>Microsoft Direct or Archive links fail / rate-limit</strong></summary>

Microsoft occasionally rate-limits VPN or datacenter IPs — switch networks or try the other Windows source tab. If an ISP blocks `ntriver.org` at the DNS level, enable Android Private DNS (`one.one.one.one` or `dns.google`).
</details>

<details>
<summary><strong>Upgrading from an older Debug build to v1.0.0</strong></summary>

Because **v1.0.0** is signed with PocketBoot's official release key, uninstall any earlier Debug APK **once** before installing the signed Release APK. Future releases will update cleanly in place.
</details>

<details>
<summary><strong>How do I enable the dynamic wallpaper-colored app icon?</strong></summary>

On **Android 13+**, open your phone's **Wallpaper & Style** settings and toggle **Themed icons** ON. PocketBoot includes a matching `<monochrome>` vector layer that automatically adapts to your wallpaper palette.
</details>

---

<details>
<summary><strong>🙏 Open-Source Credits & Third-Party Notices</strong></summary>

PocketBoot is built on top of incredible open-source projects, libraries, and static ARM64 utilities:

#### Bundled Native Tools & Boot Assets
| Project | Purpose | License |
|---|---|---|
| [Ventoy](https://github.com/ventoy/Ventoy) | Multi-Boot engine & boot images (`boot.img`, `core.img.xz`, `ventoy.disk.img.xz`) | GPLv3 |
| [Rufus (`uefi-ntfs`)](https://github.com/pbatard/rufus) | `uefi-ntfs.img` boot bridge for UEFI NTFS Windows drives | GPLv3 |
| [NTFS-3G (`tuxera/ntfs-3g`)](https://github.com/tuxera/ntfs-3g) | `mkntfs`, `ntfs-3g` FUSE driver & `ntfsresize` | GPLv2+ |
| [exfatprogs](https://github.com/exfatprogs/exfatprogs) | `mkfs.exfat` formatter | GPLv2 |
| [dosfstools](https://github.com/dosfstools/dosfstools) | `mkfs.fat` FAT32 formatter | GPLv3+ |
| [ms-sys](https://github.com/pbatard/ms-sys) | MBR / Legacy BIOS VBR boot sector writer | GPLv2+ |
| [wimlib](https://wimlib.net/) | `wimlib-imagex` WIM inspection & bootloader extraction | GPLv3+ / LGPLv3+ |
| [chntpw (`reged`)](https://github.com/Tody-Guo/chntpw) | Offline `boot.wim` `LabConfig` registry patching | GPLv2 |
| [7-Zip (`ip7z/7zip`)](https://github.com/ip7z/7zip) | `7zzs` static ARM64 ISO/archive extraction | LGPLv2.1+ |
| [Zstandard (`facebook/zstd`)](https://github.com/facebook/zstd) | `zstd` compression & streaming `.zst` flashing | BSD-3-Clause / GPLv2 |
| [libxml2](https://gitlab.gnome.org/GNOME/libxml2) | Static XML dependency for `wimlib` | MIT |

#### Android Libraries & Typography
| Project | Purpose | License |
|---|---|---|
| [libsu](https://github.com/topjohnwu/libsu) | Root shell management for Magisk, KernelSU & APatch | Apache-2.0 |
| [Jetpack Compose / AndroidX / Material 3](https://developer.android.com/jetpack/compose) | UI toolkit, lifecycle & architecture components | Apache-2.0 |
| [Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines) | Asynchronous concurrency & streaming I/O | Apache-2.0 |
| [Inter](https://github.com/rsms/inter) & [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) | UI and monospace typography | SIL OFL 1.1 |

<sub>Bundled standalone CLI binaries remain under their respective upstream licenses and are compiled directly from upstream source in GitHub Actions CI. Brand icons and OS trademarks belong to their respective owners.</sub>

</details>

---

<div align="center">

**Built with Kotlin, Jetpack Compose, Material 3 & `libsu`.**  
Licensed under the [GNU General Public License v3.0](LICENSE) · Copyright © 2026 `bilered`  
Found a kernel quirk on your phone? Open an issue and attach **Pre-Flight Diagnostics → Share**!

</div>
