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
import androidx.compose.material.icons.rounded.VerifiedUser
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

const val DISTROS_MANIFEST_URL = "https://bilered.github.io/PocketBoot/distros.json"
const val DISTROS_FALLBACK_URL = "https://raw.githubusercontent.com/bilered/PocketBoot/main/distros.json"

internal fun builtinCatalogHashes(): List<CatalogHashEntry> = fallbackIsos.flatMap { iso ->
    iso.versions.mapNotNull { v ->
        val h = v.sha256.trim().lowercase(Locale.ROOT)
        if (h.length == 64) CatalogHashEntry("${iso.title} — ${v.label}", h, "Built-in Catalog") else null
    }
}

private val fallbackIsos: List<CuratedIso> = listOf(
    CuratedIso(
        title = "Ubuntu Desktop",
        subtitle = "Most popular Linux desktop with full hardware support",
        category = "Linux",
        sizeLabel = "6.0 GB",
        approxBytes = 6482409472L,
        fileName = "ubuntu-26.04.1-desktop-amd64.iso",
        url = "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-desktop-amd64.iso",
        versions = listOf(
            DistroVersion("26.04.1 LTS (Latest · Resolute)", "2026", "6.0 GB", 6482409472L, "ubuntu-26.04.1-desktop-amd64.iso", "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-desktop-amd64.iso", "601e30fbf5d97759367c632e2c33630665039b7e2158fd068403da3ccf1bda1f"),
            DistroVersion("24.04.5 LTS (Mature · Noble)", "2026", "5.8 GB", 6227702579L, "ubuntu-24.04.5.1-desktop-amd64.iso", "https://releases.ubuntu.com/noble/ubuntu-24.04.5.1-desktop-amd64.iso", "4da4a0c9035da8e68a59a838674f403f0a54472c78a83b4fb7f78d03588f85a7"),
            DistroVersion("22.04.5 LTS (Legacy · Jammy)", "2024", "4.4 GB", 4762707968L, "ubuntu-22.04.5-desktop-amd64.iso", "https://releases.ubuntu.com/jammy/ubuntu-22.04.5-desktop-amd64.iso", "bfd1cee02bc4f35db939e69b934ba49a39a378797ce9aee20f6e3e3e728fefbf")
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
        sizeLabel = "3.1 GB",
        approxBytes = 3322363904L,
        fileName = "linuxmint-27-cinnamon-64bit.iso",
        url = "https://mirrors.edge.kernel.org/linuxmint/stable/27/linuxmint-27-cinnamon-64bit.iso",
        versions = listOf(
            DistroVersion("27 (Cinnamon · Recommended)", "2026", "3.1 GB", 3322363904L, "linuxmint-27-cinnamon-64bit.iso", "https://mirrors.edge.kernel.org/linuxmint/stable/27/linuxmint-27-cinnamon-64bit.iso", "ec7a7bf20016d2fcc571f3ab677a153086d190c2a956fd15d85e822f48aabbec"),
            DistroVersion("27 (MATE)", "2026", "3.2 GB", 3399122944L, "linuxmint-27-mate-64bit.iso", "https://mirrors.edge.kernel.org/linuxmint/stable/27/linuxmint-27-mate-64bit.iso", "0c15e6846a78485f371829cbe106545bd4fe76f5e7bfffa42323f04c17abbe18"),
            DistroVersion("27 (Xfce Lightweight)", "2026", "3.0 GB", 3271557120L, "linuxmint-27-xfce-64bit.iso", "https://mirrors.edge.kernel.org/linuxmint/stable/27/linuxmint-27-xfce-64bit.iso", "fe25a1fd43be35ca11634d9c4f351900d5dabc31599d89924eada674b9b8ff25")
        )
    ),
    CuratedIso(
        title = "Debian",
        subtitle = "Rock-solid universal Linux OS (Live GNOME, KDE & Netinst)",
        category = "Linux",
        sizeLabel = "3.6 GB",
        approxBytes = 3821469696L,
        fileName = "debian-live-13.8.0-amd64-gnome.iso",
        url = "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.8.0-amd64-gnome.iso",
        versions = listOf(
            DistroVersion("13.8 Trixie Live (GNOME)", "2026", "3.6 GB", 3821469696L, "debian-live-13.8.0-amd64-gnome.iso", "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.8.0-amd64-gnome.iso", "2135003cc5d324312720ab26161c1546b5e0a1a382d5e1a18bf0092bdeb7ff9c"),
            DistroVersion("13.8 Trixie Live (KDE Plasma)", "2026", "3.9 GB", 4206968832L, "debian-live-13.8.0-amd64-kde.iso", "https://cdimage.debian.org/debian-cd/current-live/amd64/iso-hybrid/debian-live-13.8.0-amd64-kde.iso", "6ef2eef1c21766fb9be53c668e4420719e4f0c07c836d9eaad8dcc74ad4dfc91"),
            DistroVersion("13.8 Trixie Netinst (Minimal)", "2026", "758 MB", 794820608L, "debian-13.8.0-amd64-netinst.iso", "https://cdimage.debian.org/debian-cd/current/amd64/iso-cd/debian-13.8.0-amd64-netinst.iso", "3770c7a54890f7574a68a8b402e553806a81d6bccfb379554caad3a9a857931e")
        )
    ),
    CuratedIso(
        title = "Fedora Workstation",
        subtitle = "Cutting-edge GNOME desktop backed by Red Hat",
        category = "Linux",
        sizeLabel = "2.7 GB",
        approxBytes = 2925092864L,
        fileName = "Fedora-Workstation-Live-45-1.4.x86_64.iso",
        url = "https://download.fedoraproject.org/pub/fedora/linux/releases/45/Workstation/x86_64/iso/Fedora-Workstation-Live-45-1.4.x86_64.iso",
        versions = listOf(
            DistroVersion("Fedora 45 Workstation (Latest)", "2026", "2.7 GB", 2925092864L, "Fedora-Workstation-Live-45-1.4.x86_64.iso", "https://download.fedoraproject.org/pub/fedora/linux/releases/45/Workstation/x86_64/iso/Fedora-Workstation-Live-45-1.4.x86_64.iso", "68338c6bfe4f0d64151f2e47efe9f44a8855ad05b460e56b844fb3fa2c9a3beb"),
            DistroVersion("Fedora 44 Workstation", "2026", "2.7 GB", 2851612672L, "Fedora-Workstation-Live-44-1.7.x86_64.iso", "https://download.fedoraproject.org/pub/fedora/linux/releases/44/Workstation/x86_64/iso/Fedora-Workstation-Live-44-1.7.x86_64.iso", "1620295f6a00c27c3208f0c00b8ece4eab1ec69b9002152d97488bf26a426ddf")
        )
    ),
    CuratedIso(
        title = "Arch Linux",
        subtitle = "Minimalist rolling-release Linux with full DIY control",
        category = "Linux",
        sizeLabel = "1.2 GB",
        approxBytes = 1333084160L,
        fileName = "archlinux-x86_64.iso",
        url = "https://geo.mirror.pkgbuild.com/iso/latest/archlinux-x86_64.iso",
        versions = listOf(
            DistroVersion("Latest Monthly Rolling (x86_64)", "2026", "1.2 GB", 1333084160L, "archlinux-x86_64.iso", "https://geo.mirror.pkgbuild.com/iso/latest/archlinux-x86_64.iso", "f8afaefe7db7f33017f6b510526f565867b4482977c68e8b2d3b6471f274f468")
        )
    ),
    CuratedIso(
        title = "openSUSE Tumbleweed",
        subtitle = "Reliable rolling release with YaST & Btrfs snapshots",
        category = "Linux",
        sizeLabel = "4.4 GB",
        approxBytes = 4672454656L,
        fileName = "openSUSE-Tumbleweed-DVD-x86_64-Current.iso",
        url = "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-DVD-x86_64-Current.iso",
        versions = listOf(
            DistroVersion("Tumbleweed DVD (Offline Installer)", "2026", "4.4 GB", 4672454656L, "openSUSE-Tumbleweed-DVD-x86_64-Current.iso", "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-DVD-x86_64-Current.iso", ""),
            DistroVersion("Tumbleweed GNOME Live", "2026", "1.2 GB", 1310734336L, "openSUSE-Tumbleweed-GNOME-Live-x86_64-Current.iso", "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-GNOME-Live-x86_64-Current.iso", ""),
            DistroVersion("Tumbleweed KDE Live", "2026", "1.2 GB", 1308395520L, "openSUSE-Tumbleweed-KDE-Live-x86_64-Current.iso", "https://download.opensuse.org/tumbleweed/iso/openSUSE-Tumbleweed-KDE-Live-x86_64-Current.iso", "")
        )
    ),
    CuratedIso(
        title = "NixOS",
        subtitle = "Declarative, reproducible Linux distribution",
        category = "Linux",
        sizeLabel = "3.7 GB",
        approxBytes = 4014735360L,
        fileName = "latest-nixos-graphical-x86_64-linux.iso",
        url = "https://channels.nixos.org/nixos-unstable/latest-nixos-graphical-x86_64-linux.iso",
        versions = listOf(
            DistroVersion("Graphical GNOME (Latest x86_64)", "2026", "3.7 GB", 4014735360L, "latest-nixos-graphical-x86_64-linux.iso", "https://channels.nixos.org/nixos-unstable/latest-nixos-graphical-x86_64-linux.iso", ""),
            DistroVersion("Minimal CLI (Latest x86_64)", "2026", "1.6 GB", 1764491264L, "latest-nixos-minimal-x86_64-linux.iso", "https://channels.nixos.org/nixos-unstable/latest-nixos-minimal-x86_64-linux.iso", "")
        )
    ),
    CuratedIso(
        title = "Fedora KDE Plasma",
        subtitle = "Modern Fedora desktop featuring KDE Plasma instead of GNOME",
        category = "Linux",
        sizeLabel = "3.3 GB",
        approxBytes = 3543603200L,
        fileName = "Fedora-KDE-Desktop-Live-45-1.4.x86_64.iso",
        url = "https://download.fedoraproject.org/pub/fedora/linux/releases/45/KDE/x86_64/iso/Fedora-KDE-Desktop-Live-45-1.4.x86_64.iso",
        versions = listOf(
            DistroVersion("Fedora 45 KDE Plasma (Latest)", "2026", "3.3 GB", 3543603200L, "Fedora-KDE-Desktop-Live-45-1.4.x86_64.iso", "https://download.fedoraproject.org/pub/fedora/linux/releases/45/KDE/x86_64/iso/Fedora-KDE-Desktop-Live-45-1.4.x86_64.iso", "79703d9f3b21a4f7873f2874ec129d6511cb00a08532d8f9b36daacaa96e97a5"),
            DistroVersion("Fedora 44 KDE Plasma", "2026", "3.1 GB", 3368683520L, "Fedora-KDE-Desktop-Live-44-1.7.x86_64.iso", "https://download.fedoraproject.org/pub/fedora/linux/releases/44/KDE/x86_64/iso/Fedora-KDE-Desktop-Live-44-1.7.x86_64.iso", "c8295961d4c41adbf785a31a17c21a971d3b7415fda72dcad0c11c49577bf03a")
        )
    ),
    CuratedIso(
        title = "Zorin OS",
        subtitle = "Polished Ubuntu-based desktop built for Windows & macOS switchers",
        category = "Linux",
        sizeLabel = "3.9 GB",
        approxBytes = 4227858432L,
        fileName = "Zorin-OS-18.2-Core-64-bit.iso",
        url = "https://mirrors.edge.kernel.org/zorinos-isos/18/Zorin-OS-18.2-Core-64-bit.iso",
        versions = listOf(
            DistroVersion("Zorin OS 18.2 (Core) · Latest", "2026", "3.9 GB", 4227858432L, "Zorin-OS-18.2-Core-64-bit.iso", "https://mirrors.edge.kernel.org/zorinos-isos/18/Zorin-OS-18.2-Core-64-bit.iso", "af074bb908490b31a9ccb0ae728b77a0928c8b53b35d0a527e772c94b01bbeac"),
            DistroVersion("Zorin OS 18.2 (Lite)", "2026", "4.0 GB", 4291854336L, "Zorin-OS-18.2-Lite-64-bit.iso", "https://mirrors.edge.kernel.org/zorinos-isos/18/Zorin-OS-18.2-Lite-64-bit.iso", "6cdc7072ccd3c97ab90e5d98327b1a5002aca53f0af2f5f70ad3aa0621c60210")
        )
    ),
    CuratedIso(
        title = "Manjaro Linux",
        subtitle = "User-friendly Arch-based desktop in KDE Plasma, Xfce & GNOME",
        category = "Linux",
        sizeLabel = "5.2 GB",
        approxBytes = 5534201856L,
        fileName = "manjaro-kde-26.1.0-260812-linux71.iso",
        url = "https://download.manjaro.org/kde/26.1.0/manjaro-kde-26.1.0-260812-linux71.iso",
        versions = listOf(
            DistroVersion("26.1.0 (KDE · Official)", "2026", "5.2 GB", 5534201856L, "manjaro-kde-26.1.0-260812-linux71.iso", "https://download.manjaro.org/kde/26.1.0/manjaro-kde-26.1.0-260812-linux71.iso", "711b64362abe0b45348dc33bd4a2c654641e069b50ae9ae37c01771da880aa99"),
            DistroVersion("26.1.0 (Xfce · Official)", "2026", "4.8 GB", 5142491136L, "manjaro-xfce-26.1.0-260812-linux71.iso", "https://download.manjaro.org/xfce/26.1.0/manjaro-xfce-26.1.0-260812-linux71.iso", "eb8e3d3f455475c06b508f0115e2247e8764562e36176203a2315552c84afc98"),
            DistroVersion("26.1.0 (Gnome · Official)", "2026", "4.9 GB", 5299992576L, "manjaro-gnome-26.1.0-260812-linux71.iso", "https://download.manjaro.org/gnome/26.1.0/manjaro-gnome-26.1.0-260812-linux71.iso", "b4c94d45c0da1992dfa9c7f3fbfd1bd5ebbdebaaa61f994660e0304357eb029f")
        )
    ),
    CuratedIso(
        title = "EndeavourOS",
        subtitle = "Lightweight, terminal-centric Arch Linux with Calamares installer",
        category = "Linux",
        sizeLabel = "3.6 GB",
        approxBytes = 3898638336L,
        fileName = "EndeavourOS_Titan-Nova-2026.08.15.iso",
        url = "https://mirror.alpix.eu/endeavouros/iso/EndeavourOS_Titan-Nova-2026.08.15.iso",
        versions = listOf(
            DistroVersion("2026.08.15 (Titan · Latest)", "2026", "3.6 GB", 3898638336L, "EndeavourOS_Titan-Nova-2026.08.15.iso", "https://mirror.alpix.eu/endeavouros/iso/EndeavourOS_Titan-Nova-2026.08.15.iso", "")
        )
    ),
    CuratedIso(
        title = "MX Linux",
        subtitle = "Fast, reliable Debian-based desktop with handy MX recovery tools",
        category = "Linux",
        sizeLabel = "2.7 GB",
        approxBytes = 2927624192L,
        fileName = "MX-25.3_Xfce_x64.iso",
        url = "https://sourceforge.net/projects/mx-linux/files/Final/Xfce/MX-25.3_Xfce_x64.iso/download",
        versions = listOf(
            DistroVersion("25.3 Xfce (Latest)", "2026", "2.7 GB", 2927624192L, "MX-25.3_Xfce_x64.iso", "https://sourceforge.net/projects/mx-linux/files/Final/Xfce/MX-25.3_Xfce_x64.iso/download", "")
        )
    ),
    CuratedIso(
        title = "Bazzite",
        subtitle = "Immutable Fedora-based gaming & SteamOS-style desktop OS",
        category = "Linux",
        sizeLabel = "7.4 GB",
        approxBytes = 7907770368L,
        fileName = "bazzite-stable-amd64.iso",
        url = "https://download.bazzite.gg/bazzite-stable-amd64.iso",
        versions = listOf(
            DistroVersion("Stable (Latest · Rolling)", "2026", "7.4 GB", 7907770368L, "bazzite-stable-amd64.iso", "https://download.bazzite.gg/bazzite-stable-amd64.iso", "")
        )
    ),
    CuratedIso(
        title = "Gentoo LiveGUI",
        subtitle = "Weekly rolling Gentoo Linux LiveGUI environment with KDE Plasma",
        category = "Linux",
        sizeLabel = "4.2 GB",
        approxBytes = 4542515200L,
        fileName = "livegui-amd64-20261217T134558Z.iso",
        url = "https://distfiles.gentoo.org/releases/amd64/autobuilds/20261217T134558Z/livegui-amd64-20261217T134558Z.iso",
        versions = listOf(
            DistroVersion("LiveGUI 2026-12-17 (Rolling)", "2026", "4.2 GB", 4542515200L, "livegui-amd64-20261217T134558Z.iso", "https://distfiles.gentoo.org/releases/amd64/autobuilds/20261217T134558Z/livegui-amd64-20261217T134558Z.iso", "")
        )
    ),
    CuratedIso(
        title = "Proxmox VE",
        subtitle = "Enterprise open-source hypervisor (KVM + LXC + ZFS)",
        category = "Server",
        sizeLabel = "1.7 GB",
        approxBytes = 1808074752L,
        fileName = "proxmox-ve_9.3-1.iso",
        url = "https://enterprise.proxmox.com/iso/proxmox-ve_9.3-1.iso",
        versions = listOf(
            DistroVersion("Proxmox VE 9.3-1 (x86_64 · Latest)", "2026", "1.7 GB", 1808074752L, "proxmox-ve_9.3-1.iso", "https://enterprise.proxmox.com/iso/proxmox-ve_9.3-1.iso", "cc4fc97b9ac3a5712ad5b665195753571923a18e11f5c2ebb113fdc29a50bd36"),
            DistroVersion("Proxmox VE 9.3-1 (ARM64)", "2026", "1.6 GB", 1665699840L, "proxmox-ve_9.3-1-arm64.iso", "https://enterprise.proxmox.com/iso/proxmox-ve_9.3-1-arm64.iso", "a09facb34d2fcc9f5d169a85b55b008784792ac4d6e25901397854251ed0a8de")
        )
    ),
    CuratedIso(
        title = "Ubuntu Server",
        subtitle = "Headless LTS Linux server for homelabs & production",
        category = "Server",
        sizeLabel = "2.7 GB",
        approxBytes = 2927861760L,
        fileName = "ubuntu-26.04.1-live-server-amd64.iso",
        url = "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-live-server-amd64.iso",
        versions = listOf(
            DistroVersion("26.04.1 LTS Server (Latest · Resolute)", "2026", "2.7 GB", 2927861760L, "ubuntu-26.04.1-live-server-amd64.iso", "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-live-server-amd64.iso", "cc8a95cde20f6ced61a322420de00f10cc3c90ced545daa46cb9c1a117f1d927"),
            DistroVersion("24.04.5 LTS Server (Mature · Noble)", "2026", "3.8 GB", 4080486400L, "ubuntu-24.04.5-live-server-amd64.iso", "https://releases.ubuntu.com/noble/ubuntu-24.04.5-live-server-amd64.iso", "97f3d7ffb032c3eb3b23d2c8be9cc76e60c2c1f2c0146ba5ba9fe01cafae0fd8")
        )
    ),
    CuratedIso(
        title = "Alpine Linux",
        subtitle = "Ultra-lightweight security-oriented musl Linux",
        category = "Server",
        sizeLabel = "378 MB",
        approxBytes = 396361728L,
        fileName = "alpine-standard-3.25.1-x86_64.iso",
        url = "https://dl-cdn.alpinelinux.org/alpine/v3.25/releases/x86_64/alpine-standard-3.25.1-x86_64.iso",
        versions = listOf(
            DistroVersion("3.25.1 Standard (Latest)", "2026", "378 MB", 396361728L, "alpine-standard-3.25.1-x86_64.iso", "https://dl-cdn.alpinelinux.org/alpine/v3.25/releases/x86_64/alpine-standard-3.25.1-x86_64.iso", "13057c3b790989a1a37a7543818545152a78d6eb7e90c8cbe7b48e98fc19fbc9"),
            DistroVersion("3.24.4 Extended (Offline pkgs)", "2026", "860 MB", 901775360L, "alpine-extended-3.24.4-x86_64.iso", "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/x86_64/alpine-extended-3.24.4-x86_64.iso", "")
        )
    ),
    CuratedIso(
        title = "Rocky Linux",
        subtitle = "Enterprise RHEL-compatible server Linux for production & labs",
        category = "Server",
        sizeLabel = "1.5 GB",
        approxBytes = 1592983552L,
        fileName = "Rocky-10.3-20261113.0-x86_64-minimal.iso",
        url = "https://download.rockylinux.org/pub/rocky/10/isos/x86_64/Rocky-10.3-20261113.0-x86_64-minimal.iso",
        versions = listOf(
            DistroVersion("Rocky 10.3 (Minimal · Latest)", "2026", "1.5 GB", 1592983552L, "Rocky-10.3-20261113.0-x86_64-minimal.iso", "https://download.rockylinux.org/pub/rocky/10/isos/x86_64/Rocky-10.3-20261113.0-x86_64-minimal.iso", "878a3f92281d3eb91ca9d1a195794d47b5bce4e02a85f351c606709e98481cc4"),
            DistroVersion("Rocky 9.9 (Minimal · Enterprise LTS)", "2026", "2.7 GB", 2950234112L, "Rocky-9.9-20261112.0-x86_64-minimal.iso", "https://download.rockylinux.org/pub/rocky/9/isos/x86_64/Rocky-9.9-20261112.0-x86_64-minimal.iso", "56772c6c07464ea8e55b64cb5ec2448d16e1b4673b8041678dacfd540131401c")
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
            DistroVersion("2026.3 Installer (amd64)", "2026", "4.7 GB", 5047031808L, "kali-linux-2026.3-installer-amd64.iso", "https://cdimage.kali.org/kali-2026.3/kali-linux-2026.3-installer-amd64.iso", "db9cbed33edb45727d16911813c2434fcd1419585007884153be22a03b30ec2f")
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
        title = "Parrot Security OS",
        subtitle = "Debian-based penetration testing, forensics & privacy suite",
        category = "Security",
        sizeLabel = "7.2 GB",
        approxBytes = 7772276736L,
        fileName = "Parrot-security-7.5_amd64.iso",
        url = "https://deb.parrot.sh/parrot/iso/7.5/Parrot-security-7.5_amd64.iso",
        versions = listOf(
            DistroVersion("7.5 (Security Edition · Pentest)", "2026", "7.2 GB", 7772276736L, "Parrot-security-7.5_amd64.iso", "https://deb.parrot.sh/parrot/iso/7.5/Parrot-security-7.5_amd64.iso", "37336807e077fa709fb4d8db75ada9dce0316b64e0badb046d21e0e99c369f97"),
            DistroVersion("7.5 (Home Edition · Privacy)", "2026", "3.3 GB", 3503013888L, "Parrot-home-7.5_amd64.iso", "https://deb.parrot.sh/parrot/iso/7.5/Parrot-home-7.5_amd64.iso", "f712c4ef0e0a47e4b32d67db74fc71d20e1b116a8a6e9f04fb735988a699da8d")
        )
    ),
    CuratedIso(
        title = "GParted Live",
        subtitle = "Resize, move, and repair disk partitions graphically",
        category = "Rescue",
        sizeLabel = "687 MB",
        approxBytes = 720371712L,
        fileName = "gparted-live-1.8.1-6-amd64.iso",
        url = "https://sourceforge.net/projects/gparted/files/gparted-live-stable/1.8.1-6/gparted-live-1.8.1-6-amd64.iso/download",
        versions = listOf(
            DistroVersion("1.8.1-6 (amd64 · Latest)", "2026", "687 MB", 720371712L, "gparted-live-1.8.1-6-amd64.iso", "https://sourceforge.net/projects/gparted/files/gparted-live-stable/1.8.1-6/gparted-live-1.8.1-6-amd64.iso/download", "d789c38779f0d6f7026c12f44c2c52a04f66e28a1aea7d51f3045ad1bbf28411"),
            DistroVersion("1.7.0-8 (amd64 · Legacy)", "2025", "560 MB", 587202560L, "gparted-live-1.7.0-8-amd64.iso", "https://sourceforge.net/projects/gparted/files/gparted-live-stable/1.7.0-8/gparted-live-1.7.0-8-amd64.iso/download", "")
        )
    ),
    CuratedIso(
        title = "Clonezilla Live",
        subtitle = "Bare-metal disk & partition cloning and imaging tool",
        category = "Rescue",
        sizeLabel = "502 MB",
        approxBytes = 526385152L,
        fileName = "clonezilla-live-3.3.5-7-amd64.iso",
        url = "https://sourceforge.net/projects/clonezilla/files/clonezilla_live_stable/3.3.5-7/clonezilla-live-3.3.5-7-amd64.iso/download",
        versions = listOf(
            DistroVersion("3.3.5-7 Stable (amd64)", "2026", "502 MB", 526385152L, "clonezilla-live-3.3.5-7-amd64.iso", "https://sourceforge.net/projects/clonezilla/files/clonezilla_live_stable/3.3.5-7/clonezilla-live-3.3.5-7-amd64.iso/download", "")
        )
    ),
    CuratedIso(
        title = "Rescuezilla",
        subtitle = "Graphical disk backup & restore (Clonezilla compatible)",
        category = "Rescue",
        sizeLabel = "1.5 GB",
        approxBytes = 1594339328L,
        fileName = "rescuezilla-2.6.2-64bit.noble.iso",
        url = "https://github.com/rescuezilla/rescuezilla/releases/download/2.6.2/rescuezilla-2.6.2-64bit.noble.iso",
        versions = listOf(
            DistroVersion("2.6.2 (Latest)", "2026", "1.5 GB", 1594339328L, "rescuezilla-2.6.2-64bit.noble.iso", "https://github.com/rescuezilla/rescuezilla/releases/download/2.6.2/rescuezilla-2.6.2-64bit.noble.iso", "285db0af83213e2297490ca1cfd74ecd607c3b0a2f1d14e11a8412c0b71eea50"),
            DistroVersion("2.5.1 (Ubuntu 24.04 Base)", "2024", "1.2 GB", 1288490188L, "rescuezilla-2.5.1-64bit.noble.iso", "https://github.com/rescuezilla/rescuezilla/releases/download/2.5.1/rescuezilla-2.5.1-64bit.noble.iso", "")
        )
    ),
    CuratedIso(
        title = "SystemRescue",
        subtitle = "Arch-based rescue toolkit for unbootable PCs & filesystems",
        category = "Rescue",
        sizeLabel = "1.4 GB",
        approxBytes = 1451065344L,
        fileName = "systemrescue-13.04-amd64.iso",
        url = "https://fastly-cdn.system-rescue.org/releases/13.04/systemrescue-13.04-amd64.iso",
        versions = listOf(
            DistroVersion("13.04 (Latest amd64)", "2026", "1.4 GB", 1451065344L, "systemrescue-13.04-amd64.iso", "https://fastly-cdn.system-rescue.org/releases/13.04/systemrescue-13.04-amd64.iso", "0bceef177de6a39b7088a2625ab9100b953470d02948a03fe81f5ee9dba68938")
        )
    ),
    CuratedIso(
        title = "ShredOS (Nwipe)",
        subtitle = "Secure drive eraser with NVMe/SSD Hardware Sanitize",
        category = "Rescue",
        sizeLabel = "355 MB",
        approxBytes = 372244480L,
        fileName = "shredos-2025.11_32_x86-64_v0.43.1_20261010.img",
        url = "https://github.com/PartialVolume/shredos.x86_64/releases/download/v2025.11_32_x86-64_0.43.1/shredos-2025.11_32_x86-64_v0.43.1_20261010.img",
        versions = listOf(
            DistroVersion("v0.43.1 USB Image (.img · x86_64)", "2026", "355 MB", 372244480L, "shredos-2025.11_32_x86-64_v0.43.1_20261010.img", "https://github.com/PartialVolume/shredos.x86_64/releases/download/v2025.11_32_x86-64_0.43.1/shredos-2025.11_32_x86-64_v0.43.1_20261010.img", "c856cfb91ebd525e23caffc284d84764e9d9b5427ee1925783773642e3d50ae4"),
            DistroVersion("v0.43.1 Optical ISO (.iso · x86_64)", "2026", "342 MB", 358612992L, "shredos-2025.11_32_x86-64_v0.43.1_20261010.iso", "https://github.com/PartialVolume/shredos.x86_64/releases/download/v2025.11_32_x86-64_v0.43.1/shredos-2025.11_32_x86-64_v0.43.1_20261010.iso", "d0ffb8d7b346289db93094dbf1d2a64692b7f7cb179cc1ca76b74fdffbac1414")
        )
    ),
    CuratedIso(
        title = "Memtest86+",
        subtitle = "Open-source RAM diagnostic tool (auto-extracts .iso)",
        category = "Rescue",
        sizeLabel = "1 MB",
        approxBytes = 335265L,
        fileName = "mt86plus_9.20_x86_64.iso.zip",
        url = "https://www.memtest.org/download/v9.20/mt86plus_9.20_x86_64.iso.zip",
        versions = listOf(
            DistroVersion("v9.20 (x86_64 · UEFI & BIOS)", "2026", "1 MB", 335265L, "mt86plus_9.20_x86_64.iso.zip", "https://www.memtest.org/download/v9.20/mt86plus_9.20_x86_64.iso.zip", ""),
            DistroVersion("v9.20 (arm64 · ARM64 · UEFI)", "2026", "1 MB", 188639L, "mt86plus_9.20_arm64.iso.zip", "https://www.memtest.org/download/v9.20/mt86plus_9.20_arm64.iso.zip", "")
        )
    ),
    CuratedIso(
        title = "Super Grub2 Disk",
        subtitle = "Boot into broken Linux or Windows installs with missing bootloaders",
        category = "Rescue",
        sizeLabel = "24 MB",
        approxBytes = 24905728L,
        fileName = "supergrub2-classic-2.06s4-multiarch-CD.iso",
        url = "https://sourceforge.net/projects/supergrub2/files/2.06s4/super_grub2_disk_2.06s4/supergrub2-classic-2.06s4-multiarch-CD.iso/download",
        versions = listOf(
            DistroVersion("2.06s4 Multi-Arch (UEFI & BIOS)", "2026", "24 MB", 24905728L, "supergrub2-classic-2.06s4-multiarch-CD.iso", "https://sourceforge.net/projects/supergrub2/files/2.06s4/super_grub2_disk_2.06s4/supergrub2-classic-2.06s4-multiarch-CD.iso/download", "")
        )
    ),
    CuratedIso(
        title = "netboot.xyz",
        subtitle = "Network-boot 70+ OS installers & rescue tools over iPXE",
        category = "Lightweight",
        sizeLabel = "3 MB",
        approxBytes = 3088384L,
        fileName = "netboot.xyz.iso",
        url = "https://boot.netboot.xyz/ipxe/netboot.xyz.iso",
        versions = listOf(
            DistroVersion("Latest x86_64 iPXE ISO", "2026", "3 MB", 3088384L, "netboot.xyz.iso", "https://boot.netboot.xyz/ipxe/netboot.xyz.iso", ""),
            DistroVersion("Latest ARM64 iPXE ISO", "2026", "3 MB", 2629632L, "netboot.xyz-arm64.iso", "https://boot.netboot.xyz/ipxe/netboot.xyz-arm64.iso", "")
        )
    ),
    CuratedIso(
        title = "Tiny Core Linux",
        subtitle = "Ultra-tiny desktop Linux that runs entirely in RAM",
        category = "Lightweight",
        sizeLabel = "24 MB",
        approxBytes = 25165824L,
        fileName = "TinyCore-current.iso",
        url = "https://distro.ibiblio.org/tinycorelinux/15.x/x86/release/TinyCore-current.iso",
        versions = listOf(
            DistroVersion("15.x TinyCore (GUI · 23 MB)", "2025", "24 MB", 25165824L, "TinyCore-current.iso", "https://distro.ibiblio.org/tinycorelinux/15.x/x86/release/TinyCore-current.iso", ""),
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

private data class FetchedCatalogResult(
    val distros: List<CuratedIso>,
    val remoteVersion: Int
)

private fun parseDistrosManifestVersion(rawJson: String): Int {
    val trimmed = rawJson.trim()
    if (!trimmed.startsWith("{")) return 0
    return runCatching { JSONObject(trimmed).optInt("version", 0) }.getOrDefault(0)
}

private fun serializeDistrosJson(list: List<CuratedIso>, version: Int = AppSettings.CURRENT_CATALOG_VERSION): String {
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
    return JSONObject().put("version", maxOf(version, AppSettings.CURRENT_CATALOG_VERSION)).put("distros", arr).toString()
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

private suspend fun fetchAllRepos(repoUrls: List<String>): FetchedCatalogResult {
    val merged = mutableListOf<CuratedIso>()
    val seenUrls = mutableSetOf<String>()
    var maxVersion = 0
    for (url in repoUrls) {
        val raw = fetchUrlText(url)
            ?: (if (url.equals(DISTROS_MANIFEST_URL, ignoreCase = true)) fetchUrlText(DISTROS_FALLBACK_URL) else null)
            ?: continue
        val v = parseDistrosManifestVersion(raw)
        if (v > maxVersion) maxVersion = v
        val parsed = parseDistrosJson(raw)
        parsed.forEach { iso ->
            if (seenUrls.add(iso.url.lowercase())) {
                merged.add(iso)
            }
        }
    }
    return FetchedCatalogResult(merged, maxVersion)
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
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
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
    val activeDownloads by FastIsoDownloader.activeDownloads.collectAsState()
    val runningDownloadsCount = activeDownloads.count { !it.isPaused }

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

    val anyDownloadActive = runningDownloadsCount >= settings.maxConcurrentDownloads.coerceIn(1, 4)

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
                val result = fetchAllRepos(activeRepoUrls)
                val fetched = result.distros
                if (fetched.isNotEmpty() && fetched.any { it.versions.isNotEmpty() }) {
                    distroList = fetched
                    val nextRemoteVer = maxOf(snapshotSettings.remoteDistrosVersion, result.remoteVersion)
                    onUpdateSettings(
                        snapshotSettings.copy(
                            cachedDistrosJson = serializeDistrosJson(fetched, nextRemoteVer),
                            remoteDistrosVersion = nextRemoteVer
                        )
                    )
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
                    placeholder = { Text("Search OS images…", style = MaterialTheme.typography.bodyMedium, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                            shape = RoundedCornerShape(PocketTokens.CardRadius),
                            color = PocketColors.surfaceCard,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "No OS images matched \"$catalogSearch\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary
                                )
                                TextButton(onClick = { catalogSearch = "" }) {
                                    Text("Clear Search", color = PocketColors.accentSoft, fontWeight = FontWeight.SemiBold)
                                }
                            }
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
                            shape = RoundedCornerShape(PocketTokens.CardRadius),
                            color = PocketColors.surfaceCard,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "No Windows images matched \"$catalogSearch\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary
                                )
                                TextButton(onClick = { catalogSearch = "" }) {
                                    Text("Clear Search", color = PocketColors.accentSoft, style = MaterialTheme.typography.labelLarge)
                                }
                            }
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
                        shape = RoundedCornerShape(PocketTokens.CardRadius),
                        color = PocketColors.surfaceCard,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (q.isNotEmpty()) "No $selectedCategory images matched \"$catalogSearch\"." else "No $selectedCategory images available.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textSecondary
                            )
                            if (q.isNotEmpty()) {
                                TextButton(onClick = { catalogSearch = ""; selectedCategory = "All" }) {
                                    Text("Reset Filters", color = PocketColors.accentSoft, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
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
            maxConcurrentDownloads = settings.maxConcurrentDownloads,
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
            onStartDirectDownload = { title, url, fileName, approxBytes, sha, refreshKey ->
                onStartTurboDownload(title, url, fileName, approxBytes, sha, refreshKey)
            }
        )
    }

    selectedDistroForVersion?.let { iso ->
        PocketModalBottomSheet(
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(meta, style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                                    if (ver.sha256.length == 64) {
                                        PocketStatusBadge("SHA-256", PocketColors.success, PocketColors.successBg)
                                    }
                                }
                                Text(ver.fileName, style = PocketColors.monoStyle, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (ver.sha256.length == 64) {
                                    Text(
                                        text = "SHA-256: ${ver.sha256.take(12)}…${ver.sha256.takeLast(8)}",
                                        style = PocketColors.monoStyle,
                                        color = PocketColors.success.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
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
                                            if (anyDownloadActive) "Queue" else "Re-download",
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PocketColors.textSecondary,
                                            maxLines = 1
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
                        Text("Signing…")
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
        PocketModalBottomSheet(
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
                                        modifier = Modifier.size(44.dp)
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
                                    val pasted = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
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
                                Text("Validating…")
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
                            Text(if (syncing) "Syncing…" else "Sync All", color = PocketColors.textPrimary, fontSize = 12.5.sp)
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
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
            .clip(RoundedCornerShape(PocketTokens.CardRadius))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(PocketTokens.CardRadius),
        color = PocketColors.surfaceCard,
        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                PocketOsIcon(
                    osType = IsoOsType.WINDOWS,
                    fileName = fam.title,
                    modifier = Modifier.size(25.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(fam.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(fam.subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${fam.badgeLabel} · ${fam.sizeHint}", style = PocketColors.monoStyle, color = PocketColors.textMuted)
            }
            Icon(Icons.Rounded.ChevronRight, "Select", tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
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
    val hasSha256 = versions.any { it.sha256.length == 64 }
    val guessedType = when {
        iso.category.equals("Windows", true) -> IsoOsType.WINDOWS
        iso.category.equals("Rescue", true) -> IsoOsType.UTILITY
        else -> IsoOsType.LINUX
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PocketTokens.CardRadius))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(PocketTokens.CardRadius),
        color = PocketColors.surfaceCard,
        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                PocketOsIcon(
                    osType = guessedType,
                    fileName = versions.firstOrNull()?.fileName ?: iso.title,
                    modifier = Modifier.size(25.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(iso.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(iso.subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val verNote = if (versions.size > 1) "${versions.size} versions · ${iso.sizeLabel}" else iso.sizeLabel
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(verNote, style = PocketColors.monoStyle, color = PocketColors.textMuted)
                    if (hasSha256) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "SHA-256 available",
                            tint = PocketColors.success,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (anyInLibrary) PocketStatusBadge("Saved", PocketColors.success, PocketColors.successBg)
                Icon(Icons.Rounded.ChevronRight, "Versions", tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}
