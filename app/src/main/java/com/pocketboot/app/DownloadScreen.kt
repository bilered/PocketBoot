package com.pocketboot.app

import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.text.selection.SelectionContainer
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding

data class DistroVersion(
    val label: String,
    val date: String = "",
    val sizeLabel: String,
    val approxBytes: Long,
    val fileName: String,
    val url: String,
    val sha256: String = ""
)

data class CuratedIso(
    val title: String,
    val subtitle: String,
    val category: String,
    val sizeLabel: String,
    val approxBytes: Long,
    val fileName: String,
    val url: String,
    val versions: List<DistroVersion> = emptyList()
) {
    val effectiveVersions: List<DistroVersion>
        get() = versions.ifEmpty {
            listOf(
                DistroVersion(
                    label = "Default Release",
                    date = "",
                    sizeLabel = sizeLabel,
                    approxBytes = approxBytes,
                    fileName = fileName,
                    url = url
                )
            )
        }
}

const val DISTROS_MANIFEST_URL = "https://raw.githubusercontent.com/bilered/PocketBoot/main/distros.json"

private val fallbackIsos: List<CuratedIso> = listOf(
    CuratedIso(
        title = "Ubuntu Desktop",
        subtitle = "Most popular Linux desktop with full hardware support",
        category = "Linux",
        sizeLabel = "5.9 GB",
        approxBytes = 6335076761L,
        fileName = "ubuntu-26.04.1-desktop-amd64.iso",
        url = "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-desktop-amd64.iso",
        versions = listOf(
            DistroVersion("26.04.1 LTS (Latest · Resolute)", "2026", "5.9 GB", 6335076761L, "ubuntu-26.04.1-desktop-amd64.iso", "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-desktop-amd64.iso", ""),
            DistroVersion("24.04.5 LTS (Mature · Noble)", "2026", "5.8 GB", 6227702579L, "ubuntu-24.04.5.1-desktop-amd64.iso", "https://releases.ubuntu.com/noble/ubuntu-24.04.5.1-desktop-amd64.iso", ""),
            DistroVersion("22.04.5 LTS (Legacy · Jammy)", "2024", "4.7 GB", 5046586572L, "ubuntu-22.04.5-desktop-amd64.iso", "https://releases.ubuntu.com/jammy/ubuntu-22.04.5-desktop-amd64.iso", "")
        )
    ),
    CuratedIso(
        title = "Pop!_OS",
        subtitle = "System76 COSMIC desktop with Intel/AMD & NVIDIA editions",
        category = "Linux",
        sizeLabel = "2.8 GB",
        approxBytes = 3006477107L,
        fileName = "pop-os_latest_24.04_intel.iso",
        url = "https://api.pop-os.org/builds/24.04/intel",
        versions = listOf(
            DistroVersion("24.04 LTS COSMIC (Intel / AMD · Live API)", "2026", "2.8 GB", 3006477107L, "pop-os_latest_24.04_intel.iso", "https://api.pop-os.org/builds/24.04/intel", ""),
            DistroVersion("24.04 LTS COSMIC (NVIDIA · Live API)", "2026", "3.2 GB", 3435973836L, "pop-os_latest_24.04_nvidia.iso", "https://api.pop-os.org/builds/24.04/nvidia", ""),
            DistroVersion("22.04 LTS GNOME (Intel / AMD · Live API)", "2025", "2.6 GB", 2791728742L, "pop-os_latest_22.04_intel.iso", "https://api.pop-os.org/builds/22.04/intel", ""),
            DistroVersion("22.04 LTS GNOME (NVIDIA · Live API)", "2025", "3.0 GB", 3221225472L, "pop-os_latest_22.04_nvidia.iso", "https://api.pop-os.org/builds/22.04/nvidia", "")
        )
    ),
    CuratedIso(
        title = "Linux Mint",
        subtitle = "Familiar, fast desktop ideal for Windows switchers",
        category = "Linux",
        sizeLabel = "2.9 GB",
        approxBytes = 3113851289L,
        fileName = "linuxmint-22.1-cinnamon-64bit.iso",
        url = "https://mirrors.edge.kernel.org/linuxmint/stable/22.1/linuxmint-22.1-cinnamon-64bit.iso",
        versions = listOf(
            DistroVersion("22.1 Xia (Cinnamon · Recommended)", "2025", "2.9 GB", 3113851289L, "linuxmint-22.1-cinnamon-64bit.iso", "https://mirrors.edge.kernel.org/linuxmint/stable/22.1/linuxmint-22.1-cinnamon-64bit.iso", ""),
            DistroVersion("22.1 Xia (Xfce Lightweight)", "2025", "2.8 GB", 3006477107L, "linuxmint-22.1-xfce-64bit.iso", "https://mirrors.edge.kernel.org/linuxmint/stable/22.1/linuxmint-22.1-xfce-64bit.iso", ""),
            DistroVersion("22 Wilma (Cinnamon)", "2024", "2.9 GB", 3113851289L, "linuxmint-22-cinnamon-64bit.iso", "https://mirrors.edge.kernel.org/linuxmint/stable/22/linuxmint-22-cinnamon-64bit.iso", "")
        )
    ),
    CuratedIso(
        title = "Debian",
        subtitle = "Rock-solid universal Linux OS (Live GNOME, KDE & Netinst)",
        category = "Linux",
        sizeLabel = "3.6 GB",
        approxBytes = 3865470566L,
        fileName = "debian-live-13.7.0-amd64-gnome.iso",
        url = "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.7.0-amd64-gnome.iso",
        versions = listOf(
            DistroVersion("13.7 Trixie Live (GNOME)", "2026", "3.6 GB", 3865470566L, "debian-live-13.7.0-amd64-gnome.iso", "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.7.0-amd64-gnome.iso", ""),
            DistroVersion("13.7 Trixie Live (KDE Plasma)", "2026", "3.8 GB", 4080218931L, "debian-live-13.7.0-amd64-kde.iso", "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.7.0-amd64-kde.iso", ""),
            DistroVersion("13.7 Trixie Netinst (Minimal)", "2026", "680 MB", 713031680L, "debian-13.7.0-amd64-netinst.iso", "https://cdimage.debian.org/debian-cd/current/amd64/iso-cd/debian-13.7.0-amd64-netinst.iso", "")
        )
    ),
    CuratedIso(
        title = "Fedora Workstation",
        subtitle = "Cutting-edge GNOME desktop backed by Red Hat",
        category = "Linux",
        sizeLabel = "2.4 GB",
        approxBytes = 2576980377L,
        fileName = "Fedora-Workstation-Live-45-1.4.x86_64.iso",
        url = "https://download.fedoraproject.org/pub/fedora/linux/releases/45/Workstation/x86_64/iso/Fedora-Workstation-Live-45-1.4.x86_64.iso",
        versions = listOf(
            DistroVersion("Fedora 45 Workstation (Latest)", "2026", "2.4 GB", 2576980377L, "Fedora-Workstation-Live-45-1.4.x86_64.iso", "https://download.fedoraproject.org/pub/fedora/linux/releases/45/Workstation/x86_64/iso/Fedora-Workstation-Live-45-1.4.x86_64.iso", ""),
            DistroVersion("Fedora 44 Workstation", "2026", "2.4 GB", 2576980377L, "Fedora-Workstation-Live-44-1.7.x86_64.iso", "https://download.fedoraproject.org/pub/fedora/linux/releases/44/Workstation/x86_64/iso/Fedora-Workstation-Live-44-1.7.x86_64.iso", "")
        )
    ),
    CuratedIso(
        title = "Arch Linux",
        subtitle = "Minimalist rolling-release Linux with full DIY control",
        category = "Linux",
        sizeLabel = "1.2 GB",
        approxBytes = 1288490188L,
        fileName = "archlinux-x86_64.iso",
        url = "https://geo.mirror.pkgbuild.com/iso/latest/archlinux-x86_64.iso",
        versions = listOf(
            DistroVersion("Latest Monthly Rolling (x86_64)", "2026", "1.2 GB", 1288490188L, "archlinux-x86_64.iso", "https://geo.mirror.pkgbuild.com/iso/latest/archlinux-x86_64.iso", "")
        )
    ),
    CuratedIso(
        title = "openSUSE Tumbleweed",
        subtitle = "Reliable rolling release with YaST & Btrfs snapshots",
        category = "Linux",
        sizeLabel = "4.4 GB",
        approxBytes = 4724464025L,
        fileName = "openSUSE-Tumbleweed-DVD-x86_64-Current.iso",
        url = "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-DVD-x86_64-Current.iso",
        versions = listOf(
            DistroVersion("Tumbleweed DVD (Offline Installer)", "2026", "4.4 GB", 4724464025L, "openSUSE-Tumbleweed-DVD-x86_64-Current.iso", "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-DVD-x86_64-Current.iso", ""),
            DistroVersion("Tumbleweed GNOME Live", "2026", "1.1 GB", 1181116006L, "openSUSE-Tumbleweed-GNOME-Live-x86_64-Current.iso", "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-GNOME-Live-x86_64-Current.iso", ""),
            DistroVersion("Tumbleweed KDE Live", "2026", "1.1 GB", 1181116006L, "openSUSE-Tumbleweed-KDE-Live-x86_64-Current.iso", "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-KDE-Live-x86_64-Current.iso", "")
        )
    ),
    CuratedIso(
        title = "NixOS",
        subtitle = "Declarative, reproducible Linux distribution",
        category = "Linux",
        sizeLabel = "2.6 GB",
        approxBytes = 2791728742L,
        fileName = "latest-nixos-graphical-x86_64-linux.iso",
        url = "https://channels.nixos.org/nixos-unstable/latest-nixos-graphical-x86_64-linux.iso",
        versions = listOf(
            DistroVersion("Graphical GNOME (Latest x86_64)", "2026", "2.6 GB", 2791728742L, "latest-nixos-graphical-x86_64-linux.iso", "https://channels.nixos.org/nixos-unstable/latest-nixos-graphical-x86_64-linux.iso", ""),
            DistroVersion("Minimal CLI (Latest x86_64)", "2026", "1.1 GB", 1181116006L, "latest-nixos-minimal-x86_64-linux.iso", "https://channels.nixos.org/nixos-unstable/latest-nixos-minimal-x86_64-linux.iso", "")
        )
    ),
    CuratedIso(
        title = "Proxmox VE",
        subtitle = "Enterprise open-source hypervisor (KVM + LXC + ZFS)",
        category = "Server",
        sizeLabel = "1.71 GB",
        approxBytes = 1836098682L,
        fileName = "proxmox-ve_9.2-1.iso",
        url = "https://enterprise.proxmox.com/iso/proxmox-ve_9.2-1.iso",
        versions = listOf(
            DistroVersion("Proxmox VE 9.2-1 (x86_64 · Latest)", "2026", "1.71 GB", 1836098682L, "proxmox-ve_9.2-1.iso", "https://enterprise.proxmox.com/iso/proxmox-ve_9.2-1.iso", "4e88fe416df9b527624a175f24c9aa07c714d3332afb1ee3dbf3879573ef2c6c"),
            DistroVersion("Proxmox VE 8.4-1 (Legacy Stable)", "2025", "1.57 GB", 1685774663L, "proxmox-ve_8.4-1.iso", "https://enterprise.proxmox.com/iso/proxmox-ve_8.4-1.iso", "d237d70ca48a9f6eb47f95fd4fd337722c3f69f8106393844d027d28c26523d8")
        )
    ),
    CuratedIso(
        title = "Ubuntu Server",
        subtitle = "Headless LTS Linux server for homelabs & production",
        category = "Server",
        sizeLabel = "2.6 GB",
        approxBytes = 2791728742L,
        fileName = "ubuntu-26.04.1-live-server-amd64.iso",
        url = "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-live-server-amd64.iso",
        versions = listOf(
            DistroVersion("26.04.1 LTS Server (Latest · Resolute)", "2026", "2.6 GB", 2791728742L, "ubuntu-26.04.1-live-server-amd64.iso", "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-live-server-amd64.iso", ""),
            DistroVersion("24.04.5 LTS Server (Mature · Noble)", "2026", "2.6 GB", 2791728742L, "ubuntu-24.04.5-live-server-amd64.iso", "https://releases.ubuntu.com/noble/ubuntu-24.04.5-live-server-amd64.iso", "")
        )
    ),
    CuratedIso(
        title = "Alpine Linux",
        subtitle = "Ultra-lightweight security-oriented musl Linux",
        category = "Server",
        sizeLabel = "240 MB",
        approxBytes = 251658240L,
        fileName = "alpine-standard-3.24.4-x86_64.iso",
        url = "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/x86_64/alpine-standard-3.24.4-x86_64.iso",
        versions = listOf(
            DistroVersion("3.24.4 Standard (x86_64)", "2026", "240 MB", 251658240L, "alpine-standard-3.24.4-x86_64.iso", "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/x86_64/alpine-standard-3.24.4-x86_64.iso", ""),
            DistroVersion("3.24.4 Extended (Offline pkgs)", "2026", "860 MB", 901775360L, "alpine-extended-3.24.4-x86_64.iso", "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/x86_64/alpine-extended-3.24.4-x86_64.iso", "")
        )
    ),
    CuratedIso(
        title = "Kali Linux",
        subtitle = "Penetration testing, forensics & security auditing suite",
        category = "Security",
        sizeLabel = "4.3 GB",
        approxBytes = 4617089843L,
        fileName = "kali-linux-2026.3-live-amd64.iso",
        url = "https://cdimage.kali.org/kali-2026.3/kali-linux-2026.3-live-amd64.iso",
        versions = listOf(
            DistroVersion("2026.3 Live (amd64 · Recommended)", "2026", "4.3 GB", 4617089843L, "kali-linux-2026.3-live-amd64.iso", "https://cdimage.kali.org/kali-2026.3/kali-linux-2026.3-live-amd64.iso", ""),
            DistroVersion("2026.3 Installer (amd64)", "2026", "4.1 GB", 4402341478L, "kali-linux-2026.3-installer-amd64.iso", "https://cdimage.kali.org/kali-2026.3/kali-linux-2026.3-installer-amd64.iso", "")
        )
    ),
    CuratedIso(
        title = "Tails",
        subtitle = "Amnesic privacy OS routing all traffic through Tor",
        category = "Security",
        sizeLabel = "1.5 GB",
        approxBytes = 1610612736L,
        fileName = "tails-amd64-latest.img",
        url = "https://tails.net/install/v2/Tails/amd64/stable/latest.json",
        versions = listOf(
            DistroVersion("Latest Stable USB Image (Live API)", "2026", "1.5 GB", 1610612736L, "tails-amd64-latest.img", "https://tails.net/install/v2/Tails/amd64/stable/latest.json", "")
        )
    ),
    CuratedIso(
        title = "GParted Live",
        subtitle = "Resize, move, and repair disk partitions graphically",
        category = "Rescue",
        sizeLabel = "645 MB",
        approxBytes = 676331520L,
        fileName = "gparted-live-1.8.1-6-amd64.iso",
        url = "https://sourceforge.net/projects/gparted/files/gparted-live-stable/1.8.1-6/gparted-live-1.8.1-6-amd64.iso/download",
        versions = listOf(
            DistroVersion("1.8.1-6 (amd64 · Latest)", "2026", "645 MB", 676331520L, "gparted-live-1.8.1-6-amd64.iso", "https://sourceforge.net/projects/gparted/files/gparted-live-stable/1.8.1-6/gparted-live-1.8.1-6-amd64.iso/download", "d789c38779f0d6f7026c12f44c2c52a04f66e28a1aea7d51f3045ad1bbf28411"),
            DistroVersion("1.7.0-8 (amd64 · Legacy)", "2025", "560 MB", 587202560L, "gparted-live-1.7.0-8-amd64.iso", "https://sourceforge.net/projects/gparted/files/gparted-live-stable/1.7.0-8/gparted-live-1.7.0-8-amd64.iso/download", "")
        )
    ),
    CuratedIso(
        title = "Clonezilla Live",
        subtitle = "Bare-metal disk & partition cloning and imaging tool",
        category = "Rescue",
        sizeLabel = "460 MB",
        approxBytes = 482344960L,
        fileName = "clonezilla-live-3.3.3-37-amd64.iso",
        url = "https://sourceforge.net/projects/clonezilla/files/clonezilla_live_stable/3.3.3-37/clonezilla-live-3.3.3-37-amd64.iso/download",
        versions = listOf(
            DistroVersion("3.3.3-37 Stable (Debian amd64)", "2026", "460 MB", 482344960L, "clonezilla-live-3.3.3-37-amd64.iso", "https://sourceforge.net/projects/clonezilla/files/clonezilla_live_stable/3.3.3-37/clonezilla-live-3.3.3-37-amd64.iso/download", "")
        )
    ),
    CuratedIso(
        title = "Rescuezilla",
        subtitle = "Graphical disk backup & restore (Clonezilla compatible)",
        category = "Rescue",
        sizeLabel = "1.3 GB",
        approxBytes = 1395864371L,
        fileName = "rescuezilla-2.6.2-64bit.resolute.iso",
        url = "https://github.com/rescuezilla/rescuezilla/releases/download/2.6.2/rescuezilla-2.6.2-64bit.resolute.iso",
        versions = listOf(
            DistroVersion("2.6.2 (Ubuntu 26.04 Base)", "2026", "1.3 GB", 1395864371L, "rescuezilla-2.6.2-64bit.resolute.iso", "https://github.com/rescuezilla/rescuezilla/releases/download/2.6.2/rescuezilla-2.6.2-64bit.resolute.iso", ""),
            DistroVersion("2.5.1 (Ubuntu 24.04 Base)", "2024", "1.2 GB", 1288490188L, "rescuezilla-2.5.1-64bit.noble.iso", "https://github.com/rescuezilla/rescuezilla/releases/download/2.5.1/rescuezilla-2.5.1-64bit.noble.iso", "")
        )
    ),
    CuratedIso(
        title = "SystemRescue",
        subtitle = "Arch-based rescue toolkit for unbootable PCs & filesystems",
        category = "Rescue",
        sizeLabel = "1.2 GB",
        approxBytes = 1288490188L,
        fileName = "systemrescue-13.03-amd64.iso",
        url = "https://fastly-cdn.system-rescue.org/releases/13.03/systemrescue-13.03-amd64.iso",
        versions = listOf(
            DistroVersion("13.03 (Latest amd64)", "2026", "1.2 GB", 1288490188L, "systemrescue-13.03-amd64.iso", "https://fastly-cdn.system-rescue.org/releases/13.03/systemrescue-13.03-amd64.iso", ""),
            DistroVersion("12.01 (amd64)", "2025", "1.2 GB", 1288490188L, "systemrescue-12.01-amd64.iso", "https://fastly-cdn.system-rescue.org/releases/12.01/systemrescue-12.01-amd64.iso", "")
        )
    ),
    CuratedIso(
        title = "ShredOS (Nwipe)",
        subtitle = "Secure drive eraser with NVMe/SSD Hardware Sanitize",
        category = "Rescue",
        sizeLabel = "355 MB",
        approxBytes = 372244480L,
        fileName = "shredos-2025.11_32_x86-64_v0.43.1_20261010.img",
        url = "https://github.com/PartialVolume/shredos.x86_64/releases/download/v2025.11_32_x86-64_v0.43.1/shredos-2025.11_32_x86-64_v0.43.1_20261010.img",
        versions = listOf(
            DistroVersion("v0.43.1 USB Image (.img · x86_64)", "2026", "355 MB", 372244480L, "shredos-2025.11_32_x86-64_v0.43.1_20261010.img", "https://github.com/PartialVolume/shredos.x86_64/releases/download/v2025.11_32_x86-64_v0.43.1/shredos-2025.11_32_x86-64_v0.43.1_20261010.img", "c856cfb91ebd525e23caffc284d84764e9d9b5427ee1925783773642e3d50ae4"),
            DistroVersion("v0.43.1 Optical ISO (.iso · x86_64)", "2026", "342 MB", 358612992L, "shredos-2025.11_32_x86-64_v0.43.1_20261010.iso", "https://github.com/PartialVolume/shredos.x86_64/releases/download/v2025.11_32_x86-64_v0.43.1/shredos-2025.11_32_x86-64_v0.43.1_20261010.iso", "d0ffb8d7b346289db93094dbf1d2a64692b7f7cb179cc1ca76b74fdffbac1414")
        )
    ),
    CuratedIso(
        title = "Memtest86+",
        subtitle = "Open-source RAM diagnostic tool (auto-extracts .iso)",
        category = "Rescue",
        sizeLabel = "6 MB",
        approxBytes = 6291456L,
        fileName = "mt86plus_9.00_x86_64.iso.zip",
        url = "https://www.memtest.org/download/v9.00/mt86plus_9.00_x86_64.iso.zip",
        versions = listOf(
            DistroVersion("v9.00 (x86_64 · UEFI & BIOS)", "2026", "6 MB", 6291456L, "mt86plus_9.00_x86_64.iso.zip", "https://www.memtest.org/download/v9.00/mt86plus_9.00_x86_64.iso.zip", ""),
            DistroVersion("v9.00 (ARM64 · UEFI)", "2026", "5 MB", 5242880L, "mt86plus_9.00_arm64.iso.zip", "https://www.memtest.org/download/v9.00/mt86plus_9.00_arm64.iso.zip", "")
        )
    ),
    CuratedIso(
        title = "netboot.xyz",
        subtitle = "Network-boot 70+ OS installers & rescue tools over iPXE",
        category = "Lightweight",
        sizeLabel = "3 MB",
        approxBytes = 3145728L,
        fileName = "netboot.xyz.iso",
        url = "https://boot.netboot.xyz/ipxe/netboot.xyz.iso",
        versions = listOf(
            DistroVersion("Latest x86_64 iPXE ISO", "2026", "3 MB", 3145728L, "netboot.xyz.iso", "https://boot.netboot.xyz/ipxe/netboot.xyz.iso", ""),
            DistroVersion("Latest ARM64 iPXE ISO", "2026", "3 MB", 3145728L, "netboot.xyz-arm64.iso", "https://boot.netboot.xyz/ipxe/netboot.xyz-arm64.iso", "")
        )
    ),
    CuratedIso(
        title = "Tiny Core Linux",
        subtitle = "Ultra-tiny desktop Linux that runs entirely in RAM",
        category = "Lightweight",
        sizeLabel = "23 MB",
        approxBytes = 24117248L,
        fileName = "TinyCore-current.iso",
        url = "https://distro.ibiblio.org/tinycorelinux/15.x/x86/release/TinyCore-current.iso",
        versions = listOf(
            DistroVersion("15.x TinyCore (GUI · 23 MB)", "2025", "23 MB", 24117248L, "TinyCore-current.iso", "https://distro.ibiblio.org/tinycorelinux/15.x/x86/release/TinyCore-current.iso", ""),
            DistroVersion("15.x CorePlus (Wi-Fi + Tools · 248 MB)", "2025", "248 MB", 260046848L, "CorePlus-current.iso", "https://distro.ibiblio.org/tinycorelinux/15.x/x86/release/CorePlus-current.iso", "")
        )
    )
)

private fun parseDistrosJson(rawJson: String): List<CuratedIso> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
        val trimmed = rawJson.trim()
        val arr: JSONArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("distros") ?: JSONArray()
        }
        val out = mutableListOf<CuratedIso>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val url = item.optString("url").trim()
            val fileName = item.optString("fileName").trim()
            val category = item.optString("category", "Linux")
            if (category.equals("Windows", true) && url.contains("microsoft.com/software-download", true)) continue
            if (title.isEmpty() || url.isEmpty() || fileName.isEmpty() || !ShellSafety.isValidHttpUrl(url)) continue
            val safeFileName = UsbGadgetEngine.sanitizeOutputFileName(fileName, if (fileName.contains('.')) ".${fileName.substringAfterLast('.')}" else ".iso")

            val versArr = item.optJSONArray("versions")
            val parsedVersions = mutableListOf<DistroVersion>()
            if (versArr != null) {
                for (j in 0 until versArr.length()) {
                    val v = versArr.optJSONObject(j) ?: continue
                    val vUrl = v.optString("url").trim()
                    val vName = v.optString("fileName").trim()
                    if (vUrl.isEmpty() || vName.isEmpty() || !ShellSafety.isValidHttpUrl(vUrl)) continue
                    val safeVName = UsbGadgetEngine.sanitizeOutputFileName(vName, if (vName.contains('.')) ".${vName.substringAfterLast('.')}" else ".iso")
                    val vDate = v.optString("date", "").ifBlank { v.optString("releaseYear", "") }
                    parsedVersions.add(
                        DistroVersion(
                            label = v.optString("label", safeVName),
                            date = vDate,
                            sizeLabel = v.optString("sizeLabel", "ISO"),
                            approxBytes = v.optLong("approxBytes", 0L).coerceAtLeast(0L),
                            fileName = safeVName,
                            url = vUrl,
                            sha256 = v.optString("sha256", "").trim().lowercase(Locale.ROOT)
                        )
                    )
                }
            }
            out.add(
                CuratedIso(
                    title = title,
                    subtitle = item.optString("subtitle", "Bootable OS image"),
                    category = category,
                    sizeLabel = item.optString("sizeLabel", "ISO"),
                    approxBytes = item.optLong("approxBytes", 0L).coerceAtLeast(0L),
                    fileName = safeFileName,
                    url = url,
                    versions = parsedVersions
                )
            )
        }
        out
    }.getOrDefault(emptyList())
}

private fun serializeDistrosJson(list: List<CuratedIso>): String {
    val arr = JSONArray()
    list.forEach { d ->
        val obj = JSONObject().apply {
            put("title", d.title)
            put("subtitle", d.subtitle)
            put("category", d.category)
            put("sizeLabel", d.sizeLabel)
            put("approxBytes", d.approxBytes)
            put("fileName", d.fileName)
            put("url", d.url)
            if (d.versions.isNotEmpty()) {
                val vArr = JSONArray()
                d.versions.forEach { v ->
                    vArr.put(
                        JSONObject().apply {
                            put("label", v.label)
                            put("releaseYear", v.date)
                            put("date", v.date)
                            put("sizeLabel", v.sizeLabel)
                            put("approxBytes", v.approxBytes)
                            put("fileName", v.fileName)
                            put("url", v.url)
                            if (v.sha256.isNotBlank()) put("sha256", v.sha256)
                        }
                    )
                }
                put("versions", vArr)
            }
        }
        arr.put(obj)
    }
    return JSONObject().put("version", AppSettings.CURRENT_CATALOG_VERSION).put("distros", arr).toString()
}

private suspend fun fetchUrlText(urlStr: String): String? = withContext(Dispatchers.IO) {
    if (!ShellSafety.isValidHttpUrl(urlStr)) return@withContext null
    runCatching {
        val conn = (URL(urlStr.trim()).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 12000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PocketBoot-Android")
        }
        try {
            val code = conn.responseCode
            val finalUrl = conn.url.toString()
            if (ShellSafety.isForbiddenHttpsDowngrade(urlStr, finalUrl)) return@withContext null
            if (code in 200..299) {
                val maxChars = 4 * 1024 * 1024
                val sb = StringBuilder()
                val buf = CharArray(8192)
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        val r = reader.read(buf)
                        if (r <= 0) break
                        if (sb.length + r > maxChars) return@withContext null
                        sb.append(buf, 0, r)
                    }
                }
                sb.toString()
            } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

private suspend fun fetchAllRepos(repoUrls: List<String>): List<CuratedIso> {
    val merged = mutableListOf<CuratedIso>()
    val seenUrls = mutableSetOf<String>()
    for (url in repoUrls) {
        val raw = fetchUrlText(url) ?: continue
        val parsed = parseDistrosJson(raw)
        parsed.forEach { iso ->
            if (seenUrls.add(iso.url.lowercase())) {
                merged.add(iso)
            }
        }
    }
    return merged
}

@Composable
private fun CatalogGroupHeader(
    icon: ImageVector,
    title: String,
    count: Int,
    tint: Color,
    bg: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        }
        Text(
            text = title.uppercase(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = tint
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(0.5.dp)
                .background(PocketColors.border)
        )
        Text(
            text = "$count",
            style = PocketColors.monoStyle,
            color = PocketColors.textMuted
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DownloadScreen(
    settings: AppSettings,
    existingFileNames: Set<String>,
    externalSyncNonce: Int = 0,
    externalReposNonce: Int = 0,
    onConsumeSyncNonce: () -> Unit = {},
    onConsumeReposNonce: () -> Unit = {},
    onUpdateSettings: (AppSettings) -> Unit,
    onStartTurboDownload: (title: String, url: String, fileName: String, approxBytes: Long, expectedSha256: String, refreshSourceKey: String) -> Unit,
    onAppendLog: (LogEntry) -> Unit,
    onMessage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultDir = settings.defaultDir
    val turboState by FastIsoDownloader.state.collectAsState()

    val initialList = remember(settings.cachedDistrosJson) {
        val cached = parseDistrosJson(settings.cachedDistrosJson)
        if (cached.isNotEmpty() && cached.any { it.versions.isNotEmpty() }) cached else fallbackIsos
    }
    var distroList by remember(initialList) { mutableStateOf(initialList) }
    var syncing by remember { mutableStateOf(false) }
    var showReposDialog by remember { mutableStateOf(false) }

    var selectedWindowsFamily by remember { mutableStateOf<WindowsCatalogFamily?>(null) }
    var showOtherWindowsVersions by rememberSaveable { mutableStateOf(false) }
    var selectedDistroForVersion by remember { mutableStateOf<CuratedIso?>(null) }
    var longPressedDistro by remember { mutableStateOf<CuratedIso?>(null) }
    var longPressedWindows by remember { mutableStateOf<WindowsCatalogFamily?>(null) }
    var catalogSearch by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }

    val anyDownloadActive = turboState != null

    val activeRepoUrls = remember(settings.useDefaultDistroRepo, settings.customRepoUrls) {
        buildList {
            if (settings.useDefaultDistroRepo) add(DISTROS_MANIFEST_URL)
            addAll(settings.customRepoUrls)
        }.distinct()
    }

    fun copyLinkToClipboard(label: String, url: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText(label, url))
        val isDynamicApi = url.contains("api.pop-os.org", ignoreCase = true) ||
            url.contains("tails.net/install/v2", ignoreCase = true)
        onMessage(
            if (isDynamicApi) "Copied live API metadata link (resolves latest ISO dynamically)."
            else "Copied direct link for external download managers.",
            false
        )
    }

    fun syncCatalogs(showToast: Boolean) {
        if (syncing) return
        if (activeRepoUrls.isEmpty()) {
            distroList = fallbackIsos
            if (showToast) onMessage("No repositories enabled. Showing built-in catalog.", false)
            return
        }
        val snapshotSettings = settings
        scope.launch {
            syncing = true
            try {
                val fetched = fetchAllRepos(activeRepoUrls)
                if (fetched.isNotEmpty() && fetched.any { it.versions.isNotEmpty() }) {
                    distroList = fetched
                    onUpdateSettings(snapshotSettings.copy(cachedDistrosJson = serializeDistrosJson(fetched)))
                    if (showToast) onMessage("Synced ${fetched.size} distros from ${activeRepoUrls.size} repo(s).", false)
                } else if (fetched.isNotEmpty()) {
                    val knownTitles = fallbackIsos.map { it.title.lowercase(Locale.ROOT) }.toSet()
                    val extras = fetched.filter { it.title.lowercase(Locale.ROOT) !in knownTitles }
                    distroList = fallbackIsos + extras
                    if (showToast) onMessage("Synced catalog (${distroList.size} distros).", false)
                } else {
                    if (showToast) onMessage("Could not reach remote repo. Using cached/built-in catalog.", true)
                }
            } finally {
                syncing = false
            }
        }
    }

    LaunchedEffect(activeRepoUrls) {
        if (activeRepoUrls.isNotEmpty()) {
            syncCatalogs(showToast = false)
        }
    }
    LaunchedEffect(externalSyncNonce) {
        if (externalSyncNonce > 0) {
            onConsumeSyncNonce()
            if (!syncing) syncCatalogs(showToast = true)
        }
    }
    LaunchedEffect(externalReposNonce) {
        if (externalReposNonce > 0) {
            onConsumeReposNonce()
            showReposDialog = true
        }
    }

    val dynamicCategories = remember(distroList) {
        val seen = mutableSetOf<String>()
        val cats = distroList
            .map { it.category.trim() }
            .filter { it.isNotBlank() && !it.equals("Windows", true) && seen.add(it.lowercase(Locale.ROOT)) }
        listOf("All", "Windows") + cats
    }
    LaunchedEffect(dynamicCategories) {
        if (dynamicCategories.none { it.equals(selectedCategory, ignoreCase = true) }) {
            selectedCategory = "All"
        }
    }
    val nonWinDistros = remember(distroList) {
        distroList.filterNot { it.category.equals("Windows", true) }
    }
    val q = catalogSearch.trim().lowercase(Locale.ROOT)
    val matchedWinFamilies = remember(q) {
        if (q.isEmpty()) WindowsCatalogFamily.entries.toList()
        else WindowsCatalogFamily.entries.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.subtitle.lowercase(Locale.ROOT).contains(q) ||
                it.searchTags.lowercase(Locale.ROOT).contains(q) ||
                (q.length >= 3 && "windows".contains(q))
        }
    }
    val matchedNonWin = remember(nonWinDistros, q) {
        if (q.isEmpty()) nonWinDistros
        else nonWinDistros.filter { iso ->
            iso.title.lowercase().contains(q) ||
                iso.subtitle.lowercase().contains(q) ||
                iso.category.lowercase().contains(q) ||
                iso.effectiveVersions.any { it.label.lowercase().contains(q) }
        }
    }
    val groupedNonWin = remember(matchedNonWin) {
        matchedNonWin.groupBy { it.category.trim().lowercase(Locale.ROOT) }
    }

    PullToRefreshBox(
        isRefreshing = syncing,
        onRefresh = { if (!syncing) syncCatalogs(showToast = true) },
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "dl_header_controls") {
            Column(
                modifier = Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (syncing) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp)),
                        color = PocketColors.accent,
                        trackColor = PocketColors.surfaceSubtle
                    )
                }

                OutlinedTextField(
                    value = catalogSearch,
                    onValueChange = { catalogSearch = it },
                    placeholder = { Text("Search OS catalog (Windows, Ubuntu, Kali, Rescue)...", fontSize = 12.5.sp, color = PocketColors.textMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (catalogSearch.isNotEmpty()) {
                        {
                            IconButton(onClick = { catalogSearch = "" }) {
                                Icon(Icons.Rounded.Close, "Clear search", tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PocketColors.accent,
                        unfocusedBorderColor = PocketColors.border,
                        focusedContainerColor = PocketColors.surfaceCard,
                        unfocusedContainerColor = PocketColors.surfaceCard,
                        focusedTextColor = PocketColors.textPrimary,
                        unfocusedTextColor = PocketColors.textPrimary
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    dynamicCategories.forEach { cat ->
                        val selected = selectedCategory.equals(cat, ignoreCase = true)
                        val chipBg by animateColorAsState(if (selected) PocketColors.accentBg else PocketColors.surfaceCard, tween(180), label = "catBg")
                        val chipBorder by animateColorAsState(if (selected) PocketColors.accent else PocketColors.border, tween(180), label = "catBorder")
                        val chipText by animateColorAsState(if (selected) PocketColors.accentSoft else PocketColors.textSecondary, tween(180), label = "catText")
                        Surface(
                            modifier = Modifier.bounceClick { selectedCategory = cat },
                            shape = RoundedCornerShape(999.dp),
                            color = chipBg,
                            border = BorderStroke(if (selected) 1.dp else 0.75.dp, chipBorder)
                        ) {
                            Text(
                                text = cat,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = chipText
                            )
                        }
                    }
                }

                if (selectedCategory == "All") {
                    if (matchedWinFamilies.isEmpty() && matchedNonWin.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = PocketColors.surfaceCard,
                            border = BorderStroke(0.5.dp, PocketColors.border)
                        ) {
                            Text(
                                text = "No OS images matched \"$catalogSearch\".",
                                modifier = Modifier.padding(18.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textSecondary
                            )
                        }
                    } else if (matchedWinFamilies.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            CatalogGroupHeader(
                                icon = Icons.Rounded.Window,
                                title = "Windows",
                                count = matchedWinFamilies.size,
                                tint = PocketColors.infoBlue,
                                bg = PocketColors.infoBlueBg
                            )
                            val primaryWin = matchedWinFamilies.filter { it.isPrimaryFamily }
                            val secondaryWin = matchedWinFamilies.filterNot { it.isPrimaryFamily }
                            primaryWin.forEach { fam ->
                                WindowsFamilyCard(
                                    fam = fam,
                                    onClick = { selectedWindowsFamily = fam },
                                    onLongClick = { longPressedWindows = fam }
                                )
                            }
                            if (secondaryWin.isNotEmpty()) {
                                val expandedOther = showOtherWindowsVersions || q.isNotEmpty()
                                Surface(
                                    modifier = Modifier.fillMaxWidth().bounceClick { showOtherWindowsVersions = !showOtherWindowsVersions },
                                    shape = RoundedCornerShape(13.dp),
                                    color = PocketColors.surfaceInput,
                                    border = BorderStroke(0.75.dp, if (expandedOther) PocketColors.infoBlue.copy(alpha = 0.6f) else PocketColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(PocketColors.infoBlueBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Window, null, tint = PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text("Other Windows Versions", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                            Text(
                                                secondaryWin.joinToString(" · ") { it.title.removePrefix("Windows ") },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PocketColors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        PocketStatusBadge("${secondaryWin.size}", PocketColors.infoBlue, PocketColors.infoBlueBg)
                                        Icon(
                                            imageVector = if (expandedOther) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = PocketColors.textSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = expandedOther,
                                    enter = fadeIn(tween(180)) + expandVertically(),
                                    exit = fadeOut(tween(150)) + shrinkVertically()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(start = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        secondaryWin.forEach { fam ->
                                            WindowsFamilyCard(
                                                fam = fam,
                                                onClick = { selectedWindowsFamily = fam },
                                                onLongClick = { longPressedWindows = fam }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (selectedCategory.equals("Windows", true)) {
                    if (matchedWinFamilies.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = PocketColors.surfaceCard,
                            border = BorderStroke(0.5.dp, PocketColors.border)
                        ) {
                            Text(
                                text = "No Windows images matched \"$catalogSearch\".",
                                modifier = Modifier.padding(18.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textSecondary
                            )
                        }
                    } else {
                        val primaryWin = matchedWinFamilies.filter { it.isPrimaryFamily }
                        val secondaryWin = matchedWinFamilies.filterNot { it.isPrimaryFamily }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            primaryWin.forEach { fam ->
                                WindowsFamilyCard(
                                    fam = fam,
                                    onClick = { selectedWindowsFamily = fam },
                                    onLongClick = { longPressedWindows = fam }
                                )
                            }
                            if (secondaryWin.isNotEmpty()) {
                                val expandedOther = showOtherWindowsVersions || q.isNotEmpty()
                                Surface(
                                    modifier = Modifier.fillMaxWidth().bounceClick { showOtherWindowsVersions = !showOtherWindowsVersions },
                                    shape = RoundedCornerShape(13.dp),
                                    color = PocketColors.surfaceInput,
                                    border = BorderStroke(0.75.dp, if (expandedOther) PocketColors.infoBlue.copy(alpha = 0.6f) else PocketColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(PocketColors.infoBlueBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Window, null, tint = PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text("Other Windows Versions", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                            Text(
                                                secondaryWin.joinToString(" · ") { it.title.removePrefix("Windows ") },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PocketColors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        PocketStatusBadge("${secondaryWin.size}", PocketColors.infoBlue, PocketColors.infoBlueBg)
                                        Icon(
                                            imageVector = if (expandedOther) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = PocketColors.textSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = expandedOther,
                                    enter = fadeIn(tween(180)) + expandVertically(),
                                    exit = fadeOut(tween(150)) + shrinkVertically()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(start = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        secondaryWin.forEach { fam ->
                                            WindowsFamilyCard(
                                                fam = fam,
                                                onClick = { selectedWindowsFamily = fam },
                                                onLongClick = { longPressedWindows = fam }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedCategory == "All") {
            groupedNonWin.forEach { (catKey, itemsInCat) ->
                val catName = itemsInCat.firstOrNull()?.category?.trim().orEmpty().ifBlank { catKey }
                item(key = "cat_hdr_$catKey") {
                    val secIcon = when (catKey) {
                        "linux" -> Icons.Rounded.Terminal
                        "server" -> Icons.Rounded.Dns
                        "security" -> Icons.Rounded.Security
                        "rescue" -> Icons.Rounded.BuildCircle
                        "lightweight" -> Icons.Rounded.Memory
                        else -> Icons.Rounded.Album
                    }
                    val secTint = when (catKey) {
                        "linux" -> PocketColors.success
                        "server" -> PocketColors.violet
                        "security" -> PocketColors.danger
                        "rescue" -> PocketColors.warning
                        "lightweight" -> PocketColors.infoBlue
                        else -> PocketColors.accentSoft
                    }
                    val secBg = when (catKey) {
                        "linux" -> PocketColors.successBg
                        "server" -> PocketColors.violetBg
                        "security" -> PocketColors.dangerBg
                        "rescue" -> PocketColors.warningBg
                        "lightweight" -> PocketColors.infoBlueBg
                        else -> PocketColors.accentBg
                    }
                    val secLabel = when (catKey) {
                        "linux" -> "Linux Desktop"
                        "server" -> "Server & Homelab"
                        "security" -> "Security & Pentest"
                        "rescue" -> "Rescue & Repair"
                        "lightweight" -> "Lightweight & Netboot"
                        else -> catName
                    }
                    CatalogGroupHeader(
                        icon = secIcon,
                        title = secLabel,
                        count = itemsInCat.size,
                        tint = secTint,
                        bg = secBg
                    )
                }
                itemsIndexed(itemsInCat, key = { _, iso -> "distro_${catKey}_${iso.url}_${iso.title}" }) { _, iso ->
                    DistroCatalogCard(
                        iso = iso,
                        existingFileNames = existingFileNames,
                        onClick = { selectedDistroForVersion = iso },
                        onLongClick = { longPressedDistro = iso }
                    )
                }
            }
        } else if (!selectedCategory.equals("Windows", true)) {
            val filtered = matchedNonWin.filter { it.category.equals(selectedCategory, true) }
            if (filtered.isEmpty()) {
                item(key = "cat_empty_$selectedCategory") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = PocketColors.surfaceCard,
                        border = BorderStroke(0.5.dp, PocketColors.border)
                    ) {
                        Text(
                            text = if (q.isNotEmpty()) "No $selectedCategory images matched \"$catalogSearch\"." else "No $selectedCategory images available.",
                            modifier = Modifier.padding(18.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary
                        )
                    }
                }
            } else {
                itemsIndexed(filtered, key = { _, iso -> "filtered_${selectedCategory.lowercase(Locale.ROOT)}_${iso.url}_${iso.title}" }) { _, iso ->
                    DistroCatalogCard(
                        iso = iso,
                        existingFileNames = existingFileNames,
                        onClick = { selectedDistroForVersion = iso },
                        onLongClick = { longPressedDistro = iso }
                    )
                }
            }
        }

        item(key = "dl_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
    }

    selectedWindowsFamily?.let { fam ->
        WindowsDownloadSheet(
            family = fam,
            turboConnections = settings.downloadConnections,
            defaultDir = defaultDir,
            existingFileNames = existingFileNames,
            preferredSourceName = settings.preferredWindowsSource,
            preferredArch = settings.preferredWindowsArch,
            onSaveWinPrefs = { srcName, arch ->
                if (settings.preferredWindowsSource != srcName || settings.preferredWindowsArch != arch) {
                    onUpdateSettings(settings.copy(preferredWindowsSource = srcName, preferredWindowsArch = arch))
                }
            },
            onAppendLog = onAppendLog,
            onDismiss = { selectedWindowsFamily = null },
            onStartDirectDownload = { title, url, fileName, sha, refreshKey ->
                onStartTurboDownload(title, url, fileName, 0L, sha, refreshKey)
            }
        )
    }

    selectedDistroForVersion?.let { iso ->
        ModalBottomSheet(
            onDismissRequest = { selectedDistroForVersion = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(iso.title, style = MaterialTheme.typography.titleLarge, color = PocketColors.textPrimary)
                    Text("Choose a version to download or copy the direct link", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                }

                iso.effectiveVersions.forEachIndexed { vIdx, ver ->
                    val saved = existingFileNames.contains(ver.fileName.lowercase())
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(0.75.dp, if (saved) PocketColors.success else PocketColors.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(ver.label, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (vIdx == 0) PocketStatusBadge("Latest", PocketColors.accentSoft, PocketColors.accentBg)
                                }
                                val meta = buildList {
                                    if (ver.date.isNotBlank()) add(ver.date)
                                    add(ver.sizeLabel)
                                }.joinToString(" · ")
                                Text(meta, style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                                Text(ver.fileName, style = PocketColors.monoStyle, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = { copyLinkToClipboard("${iso.title} ${ver.label}", ver.url) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, "Copy link", tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                            }
                            if (saved) {
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    PocketStatusBadge("Saved", PocketColors.success, PocketColors.successBg)
                                    Surface(
                                        modifier = Modifier.bounceClick {
                                            selectedDistroForVersion = null
                                            onStartTurboDownload("${iso.title} (${ver.label})", ver.url, ver.fileName, ver.approxBytes, ver.sha256, "")
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(0.75.dp, PocketColors.border)
                                    ) {
                                        Text(
                                            if (anyDownloadActive) "Queue" else "Re-dl",
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PocketColors.textSecondary
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    modifier = Modifier.bounceClick {
                                        selectedDistroForVersion = null
                                        onStartTurboDownload("${iso.title} (${ver.label})", ver.url, ver.fileName, ver.approxBytes, ver.sha256, "")
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (anyDownloadActive) PocketColors.infoBlueBg else PocketColors.accentBg,
                                    border = BorderStroke(0.75.dp, if (anyDownloadActive) PocketColors.infoBlue else PocketColors.accent.copy(alpha = 0.55f))
                                ) {
                                    Text(if (anyDownloadActive) "Queue" else "Download", modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = if (anyDownloadActive) PocketColors.infoBlue else PocketColors.accentSoft)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    longPressedDistro?.let { iso ->
        val latest = iso.effectiveVersions.first()
        AlertDialog(
            onDismissRequest = { longPressedDistro = null },
            containerColor = PocketColors.surfaceCard,
            title = { Text(iso.title, color = PocketColors.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Latest: ${latest.label} (${latest.sizeLabel})", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    Text(latest.url, style = PocketColors.monoStyle, color = PocketColors.accentSoft, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        copyLinkToClipboard("${iso.title} ${latest.label}", latest.url)
                        longPressedDistro = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Direct Link", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        longPressedDistro = null
                        selectedDistroForVersion = iso
                    }
                ) {
                    Text("All Versions", color = PocketColors.textSecondary)
                }
            }
        )
    }

    longPressedWindows?.let { fam ->
        var fetchingLink by remember(fam.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!fetchingLink) longPressedWindows = null },
            containerColor = PocketColors.surfaceCard,
            title = { Text(fam.title, color = PocketColors.textPrimary) },
            text = {
                Text(
                    "Fetch a fresh direct ISO link (English x64) for external download managers, or open the full edition & language selector.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            fetchingLink = true
                            var copiedUrl: String? = null
                            val ntRes = NtriverCatalog.fetchSections(context, fam, onLog = onAppendLog)
                            val ntSections = ntRes.data.orEmpty()
                            val prefSec = ntSections.firstOrNull { it.isRecommended } ?: ntSections.firstOrNull()
                            val x64Entries = prefSec?.entries?.filter { it.arch.equals("x64", true) }.orEmpty()
                                .ifEmpty { prefSec?.entries.orEmpty() }
                            val prefEntry = x64Entries.firstOrNull {
                                it.effectiveLanguageLabel.equals("English (US)", true) || it.effectiveLanguageLabel.equals("English", true)
                            } ?: x64Entries.firstOrNull { it.language.contains("English", true) }
                                ?: x64Entries.firstOrNull()
                            if (prefEntry != null) {
                                copiedUrl = NtriverCatalog.resolveDownloadUrl(context, prefEntry).url
                            }
                            if (copiedUrl == null && fam.supportsMicrosoftCdn) {
                                val rel = WindowsDirectCatalog.fetchReleases(fam).let { list -> list.firstOrNull { !it.isArm64Only } ?: list.firstOrNull() }
                                if (rel != null) {
                                    val skuRes = WindowsDirectCatalog.fetchLanguages(context, rel)
                                    val data = skuRes.data
                                    if (data != null) {
                                        val enSku = data.second.firstOrNull { it.localizedLanguage.contains("English (United States)", true) }
                                            ?: data.second.firstOrNull()
                                        if (enSku != null) {
                                            val dlRes = WindowsDirectCatalog.fetchDownloadLinks(context, rel, data.first, enSku.skuId)
                                            copiedUrl = (dlRes.data?.firstOrNull { it.arch.equals("x64", true) } ?: dlRes.data?.firstOrNull())?.url
                                        }
                                    }
                                }
                            }
                            fetchingLink = false
                            longPressedWindows = null
                            if (copiedUrl != null) {
                                copyLinkToClipboard("${fam.title} (English x64)", copiedUrl)
                            } else {
                                onMessage("Direct link unavailable right now. Open selector and tap Retry.", true)
                            }
                        }
                    },
                    enabled = !fetchingLink,
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    if (fetchingLink) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = PocketColors.onAccent)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Signing...")
                    } else {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Direct Link", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        longPressedWindows = null
                        selectedWindowsFamily = fam
                    },
                    enabled = !fetchingLink
                ) {
                    Text("Open Selector", color = PocketColors.textSecondary)
                }
            }
        )
    }

    if (showReposDialog) {
        var newRepoUrl by remember { mutableStateOf("") }
        var testingRepo by remember { mutableStateOf(false) }
        var testFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
        var showSchemaExample by remember { mutableStateOf(false) }
        var pendingRemoveRepo by remember { mutableStateOf<String?>(null) }
        val schemaSample = remember {
            """{
  "version": ${AppSettings.CURRENT_CATALOG_VERSION},
  "distros": [
    {
      "title": "My Custom Linux",
      "subtitle": "Minimal live rescue image",
      "category": "Rescue",
      "sizeLabel": "1.2 GB",
      "approxBytes": 1288490188,
      "fileName": "custom-live.iso",
      "url": "https://example.com/custom-live.iso",
      "versions": [
        {
          "label": "1.0 LTS",
          "releaseYear": "2026",
          "sizeLabel": "1.2 GB",
          "approxBytes": 1288490188,
          "fileName": "custom-live.iso",
          "url": "https://example.com/custom-live.iso"
        }
      ]
    }
  ]
}"""
        }
        pendingRemoveRepo?.let { repoToRm ->
            PocketConfirmDialog(
                title = "Remove Custom Repository?",
                message = "Remove $repoToRm from your catalog sources?",
                confirmLabel = "Remove",
                onDismiss = { pendingRemoveRepo = null },
                onConfirm = { onUpdateSettings(settings.copy(customRepoUrls = settings.customRepoUrls - repoToRm)) }
            )
        }
        ModalBottomSheet(
            onDismissRequest = { if (!testingRepo) showReposDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.Rounded.Source,
                    tint = PocketColors.violet,
                    iconBg = PocketColors.violetBg,
                    title = "Catalog Repositories",
                    subtitle = "${activeRepoUrls.size} active · ${distroList.size} distros loaded",
                    subtitleMono = true
                )

                PocketGroupedCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        PocketToggleRow(
                            title = "Official PocketBoot Catalog",
                            subtitle = "github.com/bilered/PocketBoot · Curated Linux & Rescue ISOs",
                            checked = settings.useDefaultDistroRepo,
                            onCheckedChange = { onUpdateSettings(settings.copy(useDefaultDistroRepo = it)) },
                            leadingIcon = Icons.Rounded.Source,
                            leadingIconTint = PocketColors.violet,
                            leadingIconBg = PocketColors.violetBg
                        )
                    }
                }

                if (settings.customRepoUrls.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PocketSectionHeader("Custom Repositories", trailing = "${settings.customRepoUrls.size}")
                        PocketGroupedCard {
                            settings.customRepoUrls.forEachIndexed { rIdx, repo ->
                                if (rIdx > 0) PocketHairlineDivider()
                                val hostLabel = remember(repo) { runCatching { URL(repo).host.orEmpty() }.getOrDefault(repo) }
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(hostLabel.ifBlank { "Custom Repo" }, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(repo, style = PocketColors.monoStyle, color = PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(
                                        onClick = { copyLinkToClipboard("Repo URL", repo) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, "Copy repo URL", tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { pendingRemoveRepo = repo },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, "Remove repo", tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PocketSectionHeader("Add JSON Repository")
                    OutlinedTextField(
                        value = newRepoUrl,
                        onValueChange = { newRepoUrl = it; testFeedback = null },
                        placeholder = { Text("https://example.com/distros.json", fontSize = 12.5.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                    if (pasted.isNotBlank()) {
                                        newRepoUrl = pasted
                                        testFeedback = null
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.ContentPaste, "Paste URL", tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PocketColors.accent,
                            unfocusedBorderColor = PocketColors.border,
                            focusedContainerColor = PocketColors.surfaceInput,
                            unfocusedContainerColor = PocketColors.surfaceInput,
                            focusedTextColor = PocketColors.textPrimary,
                            unfocusedTextColor = PocketColors.textPrimary
                        )
                    )
                    testFeedback?.let { (msg, isErr) ->
                        Text(msg, style = PocketColors.monoStyle, color = if (isErr) PocketColors.danger else PocketColors.success)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val clean = newRepoUrl.trim()
                                if (!ShellSafety.isValidHttpUrl(clean)) {
                                    testFeedback = "URL must start with http:// or https://" to true
                                    return@Button
                                }
                                if (settings.customRepoUrls.any { it.equals(clean, ignoreCase = true) } || (settings.useDefaultDistroRepo && clean.equals(DISTROS_MANIFEST_URL, ignoreCase = true))) {
                                    testFeedback = "Repository URL is already added." to true
                                    return@Button
                                }
                                scope.launch {
                                    testingRepo = true
                                    testFeedback = null
                                    val raw = fetchUrlText(clean)
                                    val parsed = raw?.let { parseDistrosJson(it) }.orEmpty()
                                    testingRepo = false
                                    if (parsed.isNotEmpty()) {
                                        onUpdateSettings(settings.copy(customRepoUrls = (settings.customRepoUrls + clean).distinct()))
                                        newRepoUrl = ""
                                        testFeedback = "Verified & added (${parsed.size} distros found)." to false
                                    } else {
                                        testFeedback = "Could not load valid distros.json from URL." to true
                                    }
                                }
                            },
                            enabled = newRepoUrl.isNotBlank() && !testingRepo,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(11.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                        ) {
                            if (testingRepo) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PocketColors.onAccent)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Validating...")
                            } else {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Test & Add", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                showReposDialog = false
                                if (!syncing) syncCatalogs(showToast = true)
                            },
                            enabled = !testingRepo && !syncing,
                            modifier = Modifier.height(44.dp),
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(0.75.dp, PocketColors.border)
                        ) {
                            Icon(Icons.Rounded.Sync, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (syncing) "Syncing..." else "Sync All", color = PocketColors.textPrimary, fontSize = 12.5.sp)
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(0.5.dp, PocketColors.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().bounceClick { showSchemaExample = !showSchemaExample }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Code, null, tint = PocketColors.infoBlue, modifier = Modifier.size(17.dp))
                            Text("JSON Format Example", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary, modifier = Modifier.weight(1f))
                            if (showSchemaExample) {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("distros.json template", schemaSample))
                                        onMessage("Copied JSON template.", false)
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, "Copy JSON", tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                                }
                            }
                            Icon(if (showSchemaExample) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = PocketColors.textSecondary, modifier = Modifier.size(18.dp))
                        }
                        AnimatedVisibility(visible = showSchemaExample) {
                            Column {
                                PocketHairlineDivider()
                                SelectionContainer {
                                    Text(
                                        text = schemaSample,
                                        style = PocketColors.monoStyle,
                                        fontSize = 11.sp,
                                        color = PocketColors.textSecondary,
                                        modifier = Modifier.fillMaxWidth().padding(11.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WindowsFamilyCard(
    fam: WindowsCatalogFamily,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(14.dp),
        color = PocketColors.surfaceCard,
        border = BorderStroke(1.dp, PocketColors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(PocketColors.infoBlueBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Window,
                    contentDescription = null,
                    tint = PocketColors.infoBlue,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(fam.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(fam.subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Surface(shape = RoundedCornerShape(5.dp), color = PocketColors.infoBlueBg) {
                        Text(
                            text = fam.badgeLabel,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = PocketColors.infoBlue
                        )
                    }
                    Text(fam.sizeHint, style = PocketColors.monoStyle, color = PocketColors.textMuted)
                }
            }
            Icon(Icons.Rounded.ChevronRight, "Select", tint = PocketColors.textMuted, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DistroCatalogCard(
    iso: CuratedIso,
    existingFileNames: Set<String>,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val versions = iso.effectiveVersions
    val anyInLibrary = versions.any { existingFileNames.contains(it.fileName.lowercase()) }
    val catSpec = PocketSmartIcons.forCategory(iso.category)
    val icon = catSpec.icon
    val tint = catSpec.tint
    val iconBg = catSpec.bg

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(14.dp),
        color = PocketColors.surfaceCard,
        border = BorderStroke(1.dp, if (anyInLibrary) PocketColors.success.copy(alpha = 0.6f) else PocketColors.border)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(if (anyInLibrary) PocketColors.successBg else iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (anyInLibrary) PocketColors.success else tint, modifier = Modifier.size(21.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(iso.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(iso.subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Surface(shape = RoundedCornerShape(5.dp), color = iconBg) {
                        Text(iso.category, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = tint)
                    }
                    val verNote = if (versions.size > 1) "${versions.size} versions · ${iso.sizeLabel}" else iso.sizeLabel
                    Text(verNote, style = PocketColors.monoStyle, color = PocketColors.textMuted)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (anyInLibrary) PocketStatusBadge("Saved", PocketColors.success, PocketColors.successBg)
                Icon(Icons.Rounded.ChevronRight, "Versions", tint = PocketColors.textMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}
