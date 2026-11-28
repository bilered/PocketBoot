package com.pocketboot.app

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class WindowsDownloadSource(val label: String, val badge: String) {
    NTRIVER_ARCHIVE("NTriver Archive", "Latest · SHA-256"),
    MICROSOFT_CDN("Microsoft CDN", "Official 24h")
}

private data class LanguagePickerChoice(
    val id: String,
    val label: String,
    val subtitle: String,
    val isPinnedEnglish: Boolean
)

@Composable
fun WindowsDownloadSheet(
    family: WindowsCatalogFamily,
    turboConnections: Int,
    defaultDir: String = "/data/media/0/Download",
    existingFileNames: Set<String> = emptySet(),
    onAppendLog: (LogEntry) -> Unit = {},
    onDismiss: () -> Unit,
    onStartDirectDownload: (title: String, url: String, fileName: String, expectedSha256: String, refreshSourceKey: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentActiveDl by FastIsoDownloader.state.collectAsState()
    val anotherDownloadRunning = currentActiveDl != null && currentActiveDl?.isPaused != true

    var activeSource by remember(family.id) { mutableStateOf(WindowsDownloadSource.NTRIVER_ARCHIVE) }
    var freeBytes by remember(defaultDir) { mutableStateOf(0L) }
    LaunchedEffect(defaultDir) {
        freeBytes = withContext(Dispatchers.IO) { UsbGadgetEngine.getFreeSpaceBytes(defaultDir) }
    }

    // ─── NTriver Archive State ───────────────────────────────────────────
    var ntLoading by remember(family.id) { mutableStateOf(false) }
    var ntSections by remember(family.id) { mutableStateOf<List<NtriverReleaseSection>>(emptyList()) }
    var ntShowAllEditions by remember(family.id) { mutableStateOf(false) }
    var selectedNtMajorVersion by remember(family.id) { mutableStateOf("") }
    var selectedNtSection by remember(family.id) { mutableStateOf<NtriverReleaseSection?>(null) }
    var selectedNtArch by remember(family.id) { mutableStateOf("x64") }
    var selectedNtFileName by remember(family.id) { mutableStateOf("") }
    var ntError by remember(family.id) { mutableStateOf<String?>(null) }
    var ntResolving by remember(family.id) { mutableStateOf(false) }
    var ntResolveGen by remember(family.id) { mutableIntStateOf(0) }
    var ntRetryNonce by remember(family.id) { mutableIntStateOf(0) }

    // ─── Microsoft Direct CDN State (lazy-loaded only when tab selected) ─
    var directLoadingReleases by remember(family.id) { mutableStateOf(false) }
    var directReleaseGroups by remember(family.id) { mutableStateOf<List<DirectReleaseGroup>>(emptyList()) }
    var selectedDirectGroup by remember(family.id) { mutableStateOf<DirectReleaseGroup?>(null) }
    var directWantArm64 by remember(family.id) { mutableStateOf(false) }
    var directWin10Arch by remember(family.id) { mutableStateOf("x64") }
    var directSessionId by remember(family.id) { mutableStateOf("") }
    var directSkus by remember(family.id) { mutableStateOf<List<DirectLanguageSku>>(emptyList()) }
    var selectedDirectSku by remember(family.id) { mutableStateOf<DirectLanguageSku?>(null) }
    var directSkuLoading by remember(family.id) { mutableStateOf(false) }
    var directLinks by remember(family.id) { mutableStateOf<List<DirectIsoLink>>(emptyList()) }
    var selectedDirectLink by remember(family.id) { mutableStateOf<DirectIsoLink?>(null) }
    var directLinkLoading by remember(family.id) { mutableStateOf(false) }
    var directError by remember(family.id) { mutableStateOf<String?>(null) }
    var retryNonce by remember(family.id) { mutableIntStateOf(0) }
    var directRefreshNonce by remember(family.id) { mutableIntStateOf(0) }

    var langPickerOpen by remember(family.id) { mutableStateOf(false) }
    var langSearch by remember { mutableStateOf("") }

    // ─── NTriver 2-Level Hierarchy (Main Version -> Edition Sub-Category) ──
    val ntMajorVersions = remember(ntSections) {
        ntSections.map { it.effectiveMajorVersion }.distinct()
    }
    val sectionsInSelectedMajor = remember(ntSections, selectedNtMajorVersion) {
        if (selectedNtMajorVersion.isBlank()) ntSections
        else ntSections.filter { it.effectiveMajorVersion.equals(selectedNtMajorVersion, ignoreCase = true) }
    }
    val visibleNtSections = remember(sectionsInSelectedMajor, ntShowAllEditions) {
        if (ntShowAllEditions) sectionsInSelectedMajor
        else {
            val rec = sectionsInSelectedMajor.filter { it.isRecommended }
            if (rec.isNotEmpty()) rec else sectionsInSelectedMajor
        }
    }
    val hiddenNicheCount = (sectionsInSelectedMajor.size - sectionsInSelectedMajor.count { it.isRecommended }).coerceAtLeast(0)

    // Strip redundant trailing "(November 2026)" from edition chips only if it doesn't cause duplicate chip labels
    val ntEditionChipLabels = remember(visibleNtSections, ntMajorVersions.size) {
        val raw = visibleNtSections.map { sec ->
            if (ntMajorVersions.size > 1) sec.effectiveEditionLabel else sec.shortChipLabel
        }
        val stripped = raw.map { NtriverCatalog.stripTrailingDateParen(it) }
        val dupStripped = stripped.groupingBy { it.lowercase(Locale.US) }.eachCount().filterValues { it > 1 }.keys
        visibleNtSections.indices.associate { idx ->
            val useLabel = if (stripped[idx].lowercase(Locale.US) in dupStripped) raw[idx] else stripped[idx]
            visibleNtSections[idx].id to useLabel
        }
    }

    val ntArchesForSection = remember(selectedNtSection) {
        selectedNtSection?.distinctArches.orEmpty()
    }
    val ntEntriesForArch = remember(selectedNtSection, selectedNtArch) {
        val sec = selectedNtSection ?: return@remember emptyList()
        val matching = sec.entries.filter { it.arch.equals(selectedNtArch, ignoreCase = true) }
        if (matching.isNotEmpty()) matching else sec.entries
    }
    val activeNtEntry = remember(ntEntriesForArch, selectedNtFileName) {
        ntEntriesForArch.firstOrNull { it.fileName.equals(selectedNtFileName, ignoreCase = true) }
            ?: ntEntriesForArch.firstOrNull {
                it.effectiveLanguageLabel.equals("English (US)", true) ||
                    it.effectiveLanguageLabel.equals("English", true) ||
                    it.effectiveLanguageLabel.equals("English (United States)", true)
            }
            ?: ntEntriesForArch.firstOrNull { it.language.contains("English", true) }
            ?: ntEntriesForArch.firstOrNull()
    }
    val fullLangFallbackSection = remember(sectionsInSelectedMajor, selectedNtSection) {
        val cur = selectedNtSection ?: return@remember null
        if (cur.entries.size >= 15) return@remember null
        sectionsInSelectedMajor.firstOrNull { it.id != cur.id && it.entries.size >= 20 }
            ?: ntSections.firstOrNull { it.id != cur.id && it.entries.size >= 20 }
    }

    fun selectNtSectionAndDefaults(sec: NtriverReleaseSection?) {
        selectedNtSection = sec
        ntResolveGen++
        ntResolving = false
        ntError = null
        if (sec != null) {
            selectedNtMajorVersion = sec.effectiveMajorVersion
            val arches = sec.distinctArches
            val prefArch = arches.firstOrNull { it.equals("x64", true) } ?: arches.firstOrNull() ?: "x64"
            selectedNtArch = prefArch
            val entries = sec.entries.filter { it.arch.equals(prefArch, true) }.ifEmpty { sec.entries }
            val pref = entries.firstOrNull {
                it.effectiveLanguageLabel.equals("English (US)", true) ||
                    it.effectiveLanguageLabel.equals("English", true) ||
                    it.effectiveLanguageLabel.equals("English (United States)", true)
            } ?: entries.firstOrNull { it.language.contains("English", true) }
                ?: entries.firstOrNull()
            selectedNtFileName = pref?.fileName.orEmpty()
        } else {
            selectedNtFileName = ""
        }
    }

    // Auto-load NTriver Archive when sheet opens
    LaunchedEffect(family.id, ntRetryNonce) {
        ntLoading = true
        ntError = null
        val res = NtriverCatalog.fetchSections(context, family, forceRefresh = ntRetryNonce > 0, onLog = onAppendLog)
        val loaded = res.data.orEmpty()
        ntSections = loaded
        if (loaded.isNotEmpty()) {
            val firstMajor = loaded.first().effectiveMajorVersion
            selectedNtMajorVersion = firstMajor
            val inFirst = loaded.filter { it.effectiveMajorVersion.equals(firstMajor, true) }
            val pref = inFirst.firstOrNull { it.isRecommended } ?: inFirst.firstOrNull() ?: loaded.first()
            selectNtSectionAndDefaults(pref)
        } else {
            selectedNtMajorVersion = ""
            selectedNtSection = null
            ntError = res.errorMessage
        }
        ntLoading = false
    }

    LaunchedEffect(visibleNtSections) {
        if (visibleNtSections.isNotEmpty() && visibleNtSections.none { it.id == selectedNtSection?.id }) {
            selectNtSectionAndDefaults(visibleNtSections.first())
        }
    }
    LaunchedEffect(selectedNtArch, selectedNtSection?.id) {
        val sec = selectedNtSection ?: return@LaunchedEffect
        val entries = sec.entries.filter { it.arch.equals(selectedNtArch, true) }.ifEmpty { sec.entries }
        if (entries.none { it.fileName.equals(selectedNtFileName, true) }) {
            selectedNtFileName = (entries.firstOrNull { it.language.contains("English", true) } ?: entries.firstOrNull())?.fileName.orEmpty()
        }
    }

    // ─── Microsoft Direct CDN Lazy-Load Effects ──────────────────────────
    val activeDirectRelease: DirectWindowsRelease? = remember(selectedDirectGroup, directWantArm64) {
        val grp = selectedDirectGroup ?: return@remember null
        if (directWantArm64 && grp.arm64Release != null) grp.arm64Release else grp.defaultRelease
    }

    LaunchedEffect(activeSource, family.id, directRefreshNonce) {
        if (activeSource != WindowsDownloadSource.MICROSOFT_CDN || !family.supportsMicrosoftCdn) return@LaunchedEffect
        if (directRefreshNonce == 0 && directReleaseGroups.isNotEmpty()) return@LaunchedEffect
        directLoadingReleases = true
        directError = null
        val raw = WindowsDirectCatalog.fetchReleases(family, forceRefresh = directRefreshNonce > 0)
        val groups = WindowsDirectCatalog.groupReleases(raw)
        directReleaseGroups = groups
        selectedDirectGroup = groups.firstOrNull()
        directWantArm64 = false
        directLoadingReleases = false
    }

    LaunchedEffect(activeSource, directLoadingReleases, activeDirectRelease?.editionId, retryNonce) {
        if (activeSource != WindowsDownloadSource.MICROSOFT_CDN || directLoadingReleases) return@LaunchedEffect
        val rel = activeDirectRelease ?: return@LaunchedEffect
        directSkuLoading = true
        directError = null
        directSkus = emptyList()
        selectedDirectSku = null
        directLinks = emptyList()
        selectedDirectLink = null
        val res = WindowsDirectCatalog.fetchLanguages(context, rel)
        val payload = res.data
        if (payload != null) {
            directSessionId = payload.first
            directSkus = payload.second
            selectedDirectSku = payload.second.firstOrNull { it.localizedLanguage.contains("English (United States)", true) }
                ?: payload.second.firstOrNull { it.language.contains("English", true) }
                ?: payload.second.firstOrNull()
        } else {
            directError = res.errorMessage
        }
        directSkuLoading = false
    }

    LaunchedEffect(activeSource, activeDirectRelease?.editionId, selectedDirectSku?.skuId, retryNonce) {
        if (activeSource != WindowsDownloadSource.MICROSOFT_CDN) return@LaunchedEffect
        val rel = activeDirectRelease ?: return@LaunchedEffect
        val sku = selectedDirectSku ?: return@LaunchedEffect
        if (directSessionId.isBlank()) return@LaunchedEffect
        directLinkLoading = true
        directError = null
        directLinks = emptyList()
        selectedDirectLink = null
        val res = WindowsDirectCatalog.fetchDownloadLinks(context, rel, directSessionId, sku.skuId)
        val links = res.data
        if (!links.isNullOrEmpty()) {
            directLinks = links
            selectedDirectLink = links.firstOrNull { it.arch.equals(directWin10Arch, true) } ?: links.first()
        } else {
            directError = res.errorMessage
        }
        directLinkLoading = false
    }

    LaunchedEffect(directWin10Arch, directLinks) {
        if (directLinks.isNotEmpty()) {
            selectedDirectLink = directLinks.firstOrNull { it.arch.equals(directWin10Arch, true) } ?: directLinks.firstOrNull()
        }
    }

    val lowSpaceWarning = freeBytes in 1L until (7L * 1024L * 1024L * 1024L)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = PocketColors.bgCanvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // ===== FIXED TOP HEADER BAR =====
                Surface(
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(0.5.dp, PocketColors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = PocketColors.textPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PocketColors.infoBlueBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Window, null, tint = PocketColors.infoBlue, modifier = Modifier.size(19.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = family.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = PocketColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (activeSource == WindowsDownloadSource.NTRIVER_ARCHIVE) {
                                    "Latest RTM & Monthly MVS ISOs · SHA-256"
                                } else {
                                    "Official Retail ISO from Microsoft CDN"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                if (activeSource == WindowsDownloadSource.NTRIVER_ARCHIVE) {
                                    ntRetryNonce++
                                } else {
                                    directRefreshNonce++
                                    retryNonce++
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Refresh, "Refresh", tint = PocketColors.textSecondary)
                        }
                    }
                }

                // ===== SCROLLABLE BODY =====
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 13.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    if (family.supportsMicrosoftCdn) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WindowsDownloadSource.entries.forEach { src ->
                                val sel = activeSource == src
                                Surface(
                                    modifier = Modifier.weight(1f).bounceClick {
                                        activeSource = src
                                        ntResolveGen++
                                        ntResolving = false
                                        langPickerOpen = false
                                    },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (sel) PocketColors.accentBg else PocketColors.surfaceCard,
                                    border = BorderStroke(if (sel) 1.25.dp else 0.75.dp, if (sel) PocketColors.accent else PocketColors.border)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = src.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = src.badge,
                                            fontSize = 11.sp,
                                            color = if (sel) PocketColors.success else PocketColors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeSource == WindowsDownloadSource.NTRIVER_ARCHIVE) {
                        if (ntLoading) {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(color = PocketColors.accent)
                                    Text("Loading latest ${family.title} RTM catalog...", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                                }
                            }
                        } else {
                            if (ntMajorVersions.size > 1) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PocketSectionHeader("Main Version", trailing = "${ntMajorVersions.size} releases")
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        ntMajorVersions.forEachIndexed { idx, ver ->
                                            val isSel = ver.equals(selectedNtMajorVersion, ignoreCase = true)
                                            Surface(
                                                modifier = Modifier.bounceClick {
                                                    selectedNtMajorVersion = ver
                                                    ntShowAllEditions = false
                                                    val inVer = ntSections.filter { it.effectiveMajorVersion.equals(ver, true) }
                                                    val pick = inVer.firstOrNull { it.isRecommended } ?: inVer.firstOrNull()
                                                    selectNtSectionAndDefaults(pick)
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSel) PocketColors.accentBg else PocketColors.surfaceCard,
                                                border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, if (isSel) PocketColors.accent else PocketColors.border)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = ver,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                        color = if (isSel) PocketColors.accentSoft else PocketColors.textSecondary
                                                    )
                                                    if (idx == 0) {
                                                        Text("Latest", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PocketColors.success)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (visibleNtSections.isNotEmpty() && (visibleNtSections.size > 1 || hiddenNicheCount > 0 || ntMajorVersions.size <= 1)) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PocketSectionHeader(
                                        title = if (ntMajorVersions.size > 1) "Edition · $selectedNtMajorVersion" else "Release / Edition",
                                        trailing = if (hiddenNicheCount > 0) {
                                            if (ntShowAllEditions) "All (${sectionsInSelectedMajor.size})" else "${visibleNtSections.size} recommended"
                                        } else "${visibleNtSections.size} available"
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        visibleNtSections.forEachIndexed { idx, sec ->
                                            val isSel = sec.id == selectedNtSection?.id
                                            val chipText = ntEditionChipLabels[sec.id] ?: sec.effectiveEditionLabel
                                            Surface(
                                                modifier = Modifier.bounceClick { selectNtSectionAndDefaults(sec) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSel) PocketColors.infoBlueBg else PocketColors.surfaceCard,
                                                border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, if (isSel) PocketColors.infoBlue else PocketColors.border)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = chipText,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                        color = if (isSel) PocketColors.infoBlue else PocketColors.textSecondary
                                                    )
                                                    if (idx == 0 && ntMajorVersions.size <= 1) {
                                                        Text("Latest", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PocketColors.success)
                                                    }
                                                }
                                            }
                                        }
                                        if (hiddenNicheCount > 0) {
                                            Surface(
                                                modifier = Modifier.bounceClick { ntShowAllEditions = !ntShowAllEditions },
                                                shape = RoundedCornerShape(10.dp),
                                                color = PocketColors.surfaceSubtle,
                                                border = BorderStroke(0.75.dp, PocketColors.border)
                                            ) {
                                                Text(
                                                    text = if (ntShowAllEditions) "Recommended Only" else "+$hiddenNicheCount More",
                                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PocketColors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            selectedNtSection?.let { sec ->
                                val buildAndDate = NtriverCatalog.formatBuildWithDate(
                                    buildBadge = sec.buildBadge,
                                    sectionTitle = sec.title,
                                    fileName = activeNtEntry?.fileName.orEmpty()
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        modifier = Modifier.weight(1.15f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(0.75.dp, PocketColors.border)
                                    ) {
                                        Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.CalendarMonth, null, tint = PocketColors.success, modifier = Modifier.size(18.dp))
                                            Column {
                                                Text("BUILD & DATE", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = PocketColors.textMuted)
                                                Text(buildAndDate, style = PocketColors.monoStyle, color = PocketColors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(0.85f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(0.75.dp, PocketColors.border)
                                    ) {
                                        val isStatic = activeNtEntry?.isMicrosoftStatic == true
                                        Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.VerifiedUser, null, tint = if (isStatic) PocketColors.success else PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                                            Column {
                                                Text("SOURCE", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = PocketColors.textMuted)
                                                Text(
                                                    if (isStatic) "MS Static" else "NTriver",
                                                    style = PocketColors.monoStyle,
                                                    color = if (isStatic) PocketColors.success else PocketColors.textPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                if (sec.note.isNotBlank() || fullLangFallbackSection != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = PocketColors.infoBlueBg,
                                        border = BorderStroke(0.75.dp, PocketColors.infoBlue)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (sec.note.isNotBlank()) {
                                                Text(sec.note, style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                                            }
                                            fullLangFallbackSection?.let { prevSec ->
                                                OutlinedButton(
                                                    onClick = { selectNtSectionAndDefaults(prevSec) },
                                                    shape = RoundedCornerShape(9.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    border = BorderStroke(0.75.dp, PocketColors.infoBlue)
                                                ) {
                                                    Text(
                                                        "Need another language? Switch to ${prevSec.shortChipLabel}",
                                                        fontSize = 11.5.sp,
                                                        color = PocketColors.infoBlue,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (ntArchesForSection.size > 1) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        PocketSectionHeader("Architecture")
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ntArchesForSection.forEach { arch ->
                                                val isSel = selectedNtArch.equals(arch, true)
                                                Surface(
                                                    modifier = Modifier.weight(1f).bounceClick {
                                                        selectedNtArch = arch
                                                        ntResolveGen++
                                                        ntResolving = false
                                                        ntError = null
                                                    },
                                                    shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                                    color = if (isSel) PocketColors.infoBlueBg else PocketColors.surfaceCard,
                                                    border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, if (isSel) PocketColors.infoBlue else PocketColors.border)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                                        horizontalArrangement = Arrangement.Center,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Rounded.Memory, null, tint = if (isSel) PocketColors.infoBlue else PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text(arch, style = MaterialTheme.typography.labelMedium, color = if (isSel) PocketColors.infoBlue else PocketColors.textPrimary, maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (ntEntriesForArch.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        PocketSectionHeader("Language", trailing = "${ntEntriesForArch.size} available")
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().bounceClick {
                                                langSearch = ""
                                                langPickerOpen = true
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = PocketColors.surfaceCard,
                                            border = BorderStroke(0.75.dp, PocketColors.accent.copy(alpha = 0.7f))
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(Icons.Rounded.Language, null, tint = PocketColors.accentSoft, modifier = Modifier.size(19.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(activeNtEntry?.effectiveLanguageLabel ?: "Select language", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        text = activeNtEntry?.fileName ?: "",
                                                        style = PocketColors.monoStyle,
                                                        color = PocketColors.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Icon(Icons.Rounded.ExpandMore, null, tint = PocketColors.textSecondary, modifier = Modifier.size(19.dp))
                                            }
                                        }
                                    }
                                }

                                activeNtEntry?.let { entry ->
                                    val cleanLocalName = entry.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                    val alreadyDownloaded = existingFileNames.contains(entry.fileName.lowercase(Locale.US)) ||
                                        existingFileNames.contains(cleanLocalName.lowercase(Locale.US))
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(0.75.dp, if (alreadyDownloaded) PocketColors.success else PocketColors.border)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = entry.fileName,
                                                    modifier = Modifier.weight(1f),
                                                    style = PocketColors.monoStyle,
                                                    color = PocketColors.textPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (alreadyDownloaded) {
                                                    PocketStatusBadge("Saved", PocketColors.success, PocketColors.successBg)
                                                }
                                            }
                                            if (entry.sha256.length == 64) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Rounded.Tag, null, tint = PocketColors.success, modifier = Modifier.size(14.dp))
                                                    Text(
                                                        text = "SHA-256: ${entry.sha256.take(16)}…${entry.sha256.takeLast(8)} (auto-verified)",
                                                        style = PocketColors.monoStyle,
                                                        color = PocketColors.success,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val curNtError = ntError
                            if (!curNtError.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PocketColors.warningBg,
                                    border = BorderStroke(0.75.dp, PocketColors.warning)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.ErrorOutline, null, tint = PocketColors.warning, modifier = Modifier.size(18.dp))
                                            Text(curNtError, style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (ntSections.isEmpty()) {
                                                Button(
                                                    onClick = { ntRetryNonce++ },
                                                    shape = RoundedCornerShape(9.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                                                ) {
                                                    Text("Retry Archive", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { ntError = null },
                                                    shape = RoundedCornerShape(9.dp),
                                                    border = BorderStroke(0.75.dp, PocketColors.border)
                                                ) {
                                                    Text("Dismiss", fontSize = 12.sp, color = PocketColors.textPrimary)
                                                }
                                            }
                                            if (family.supportsMicrosoftCdn) {
                                                OutlinedButton(
                                                    onClick = {
                                                        ntResolveGen++
                                                        ntResolving = false
                                                        activeSource = WindowsDownloadSource.MICROSOFT_CDN
                                                    },
                                                    shape = RoundedCornerShape(9.dp),
                                                    border = BorderStroke(0.75.dp, PocketColors.border)
                                                ) {
                                                    Text("Try MS CDN", fontSize = 12.sp, color = PocketColors.textPrimary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (directLoadingReleases) {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(color = PocketColors.accent)
                                    Text("Loading official Windows retail releases...", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                                }
                            }
                        } else {
                            if (directReleaseGroups.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PocketSectionHeader("Release Version", trailing = "${directReleaseGroups.size} available")
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        directReleaseGroups.forEachIndexed { idx, grp ->
                                            val isSel = grp.shortChipLabel == selectedDirectGroup?.shortChipLabel
                                            Surface(
                                                modifier = Modifier.bounceClick {
                                                    selectedDirectGroup = grp
                                                    if (directWantArm64 && grp.arm64Release == null) directWantArm64 = false
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSel) PocketColors.accentBg else PocketColors.surfaceCard,
                                                border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, if (isSel) PocketColors.accent else PocketColors.border)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = grp.shortChipLabel,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                        color = if (isSel) PocketColors.accentSoft else PocketColors.textSecondary
                                                    )
                                                    if (idx == 0) {
                                                        Text("Latest", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PocketColors.success)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            selectedDirectGroup?.let { grp ->
                                val hasWin11Pair = grp.x64Release != null && grp.arm64Release != null
                                val isWin10Dual = grp.osFamily == "win10" || grp.osFamily == "win81"
                                if (hasWin11Pair || isWin10Dual) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        PocketSectionHeader("Architecture")
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (hasWin11Pair) {
                                                listOf(false to "x64 (PC / Laptop)", true to "ARM64 (Snapdragon)").forEach { (isArm, lbl) ->
                                                    val isSel = directWantArm64 == isArm
                                                    Surface(
                                                        modifier = Modifier.weight(1f).bounceClick { directWantArm64 = isArm },
                                                        shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                                        color = if (isSel) PocketColors.infoBlueBg else PocketColors.surfaceCard,
                                                        border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, if (isSel) PocketColors.infoBlue else PocketColors.border)
                                                    ) {
                                                        Row(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(Icons.Rounded.Memory, null, tint = if (isSel) PocketColors.infoBlue else PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                                            Spacer(modifier = Modifier.width(5.dp))
                                                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = if (isSel) PocketColors.infoBlue else PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                }
                                            } else {
                                                listOf("x64" to "x64 (64-bit)", "x86" to "x86 (32-bit)").forEach { (archCode, lbl) ->
                                                    val isSel = directWin10Arch.equals(archCode, true)
                                                    Surface(
                                                        modifier = Modifier.weight(1f).bounceClick { directWin10Arch = archCode },
                                                        shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                                        color = if (isSel) PocketColors.infoBlueBg else PocketColors.surfaceCard,
                                                        border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, if (isSel) PocketColors.infoBlue else PocketColors.border)
                                                    ) {
                                                        Row(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(Icons.Rounded.Memory, null, tint = if (isSel) PocketColors.infoBlue else PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                                            Spacer(modifier = Modifier.width(5.dp))
                                                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = if (isSel) PocketColors.infoBlue else PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            activeDirectRelease?.let { rel ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(0.75.dp, PocketColors.border)
                                    ) {
                                        Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.Tag, null, tint = PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                                            Column {
                                                Text("EDITION ID", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = PocketColors.textMuted)
                                                val badgeArch = if (rel.osFamily == "win10" || rel.osFamily == "win81") directWin10Arch else if (rel.isArm64Only) "ARM64" else "x64"
                                                Text("#${rel.editionId} · $badgeArch", style = PocketColors.monoStyle, color = PocketColors.textPrimary)
                                            }
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(0.75.dp, PocketColors.border)
                                    ) {
                                        Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.CalendarMonth, null, tint = PocketColors.success, modifier = Modifier.size(18.dp))
                                            Column {
                                                Text("RELEASE", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = PocketColors.textMuted)
                                                Text(rel.releaseLabel, style = PocketColors.monoStyle, color = PocketColors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }

                            if (directSkuLoading) {
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Loading Microsoft languages...", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                                }
                            } else if (directError != null) {
                                Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.warningBg, border = BorderStroke(0.75.dp, PocketColors.warning)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.ErrorOutline, null, tint = PocketColors.warning, modifier = Modifier.size(18.dp))
                                            Text(directError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                                        }
                                        Button(
                                            onClick = { retryNonce++ },
                                            shape = RoundedCornerShape(9.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                                        ) {
                                            Text("Retry Microsoft CDN", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            } else if (directSkus.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PocketSectionHeader("Language", trailing = "${directSkus.size} available")
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().bounceClick {
                                            langSearch = ""
                                            langPickerOpen = true
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(0.75.dp, PocketColors.accent.copy(alpha = 0.7f))
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.Language, null, tint = PocketColors.accentSoft, modifier = Modifier.size(19.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(selectedDirectSku?.localizedLanguage ?: "Select language", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    text = if (directLinkLoading) "Generating official 24h CDN URL..." else (selectedDirectLink?.fileName ?: "Official Microsoft CDN"),
                                                    style = PocketColors.monoStyle,
                                                    color = PocketColors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(Icons.Rounded.ExpandMore, null, tint = PocketColors.textSecondary, modifier = Modifier.size(19.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // ===== STICKY BOTTOM ACTION BAR =====
                Surface(
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(0.5.dp, PocketColors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (anotherDownloadRunning) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Download active (${currentActiveDl?.fileName.orEmpty()}). Pause or cancel in Downloads first.",
                                    style = PocketColors.monoStyle,
                                    color = PocketColors.warning,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (freeBytes > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (lowSpaceWarning) Icons.Rounded.WarningAmber else Icons.Rounded.Storage,
                                    contentDescription = null,
                                    tint = if (lowSpaceWarning) PocketColors.warning else PocketColors.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (lowSpaceWarning) {
                                        "Low storage: ${UsbGadgetEngine.formatBytes(freeBytes)} free in ${UsbGadgetEngine.friendlyFolderName(defaultDir)} (Windows ISOs typically need 5–7 GB)"
                                    } else {
                                        "Phone free: ${UsbGadgetEngine.formatBytes(freeBytes)} · Save to ${UsbGadgetEngine.friendlyFolderName(defaultDir)}"
                                    },
                                    style = PocketColors.monoStyle,
                                    color = if (lowSpaceWarning) PocketColors.warning else PocketColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (activeSource == WindowsDownloadSource.NTRIVER_ARCHIVE) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val entry = activeNtEntry ?: return@OutlinedButton
                                        val reqGen = ++ntResolveGen
                                        scope.launch {
                                            ntResolving = true
                                            ntError = null
                                            val res = NtriverCatalog.resolveDownloadUrl(context, entry)
                                            if (reqGen != ntResolveGen) return@launch
                                            ntResolving = false
                                            if (res.url != null) {
                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                cm?.setPrimaryClip(ClipData.newPlainText("Windows ISO Link", res.url))
                                                Toast.makeText(context, "Copied direct ISO link.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                ntError = res.errorMessage ?: "Could not generate direct link."
                                            }
                                        }
                                    },
                                    enabled = activeNtEntry != null && !ntResolving && !ntLoading,
                                    modifier = Modifier.weight(0.95f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    border = BorderStroke(0.75.dp, PocketColors.border)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Copy Link", fontSize = 12.5.sp, color = PocketColors.textPrimary)
                                }

                                Button(
                                    onClick = {
                                        val entry = activeNtEntry ?: return@Button
                                        val secTitle = selectedNtSection?.shortChipLabel ?: family.title
                                        val reqGen = ++ntResolveGen
                                        scope.launch {
                                            ntResolving = true
                                            ntError = null
                                            val res = NtriverCatalog.resolveDownloadUrl(context, entry)
                                            if (reqGen != ntResolveGen) return@launch
                                            ntResolving = false
                                            val finalUrl = res.url
                                            if (finalUrl != null) {
                                                onDismiss()
                                                onStartDirectDownload(
                                                    "$secTitle (${entry.effectiveLanguageLabel} ${entry.arch})",
                                                    finalUrl,
                                                    entry.fileName,
                                                    entry.sha256,
                                                    NtriverCatalog.buildRefreshKey(entry)
                                                )
                                            } else {
                                                ntError = res.errorMessage ?: "Could not generate direct link."
                                            }
                                        }
                                    },
                                    enabled = activeNtEntry != null && !ntResolving && !ntLoading && !anotherDownloadRunning,
                                    modifier = Modifier.weight(1.35f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                                ) {
                                    if (ntResolving) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PocketColors.onAccent)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Resolving...")
                                    } else {
                                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Turbo (${turboConnections}x)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    }
                                }
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val link = selectedDirectLink ?: return@OutlinedButton
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("Windows ISO Link", link.url))
                                        Toast.makeText(context, "Copied direct link.", Toast.LENGTH_SHORT).show()
                                    },
                                    enabled = selectedDirectLink != null && !directLinkLoading && !directLoadingReleases,
                                    modifier = Modifier.weight(0.95f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    border = BorderStroke(0.75.dp, PocketColors.border)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Copy Link", fontSize = 12.5.sp, color = PocketColors.textPrimary)
                                }

                                Button(
                                    onClick = {
                                        val link = selectedDirectLink ?: return@Button
                                        val relName = activeDirectRelease?.releaseLabel ?: family.title
                                        onDismiss()
                                        onStartDirectDownload("$relName (${selectedDirectSku?.localizedLanguage ?: link.arch})", link.url, link.fileName, "", "")
                                    },
                                    enabled = selectedDirectLink != null && !directLinkLoading && !directLoadingReleases && !anotherDownloadRunning,
                                    modifier = Modifier.weight(1.35f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                                ) {
                                    if (directLinkLoading) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PocketColors.onAccent)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Signing...")
                                    } else {
                                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Turbo (${turboConnections}x)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ===== SEARCHABLE LANGUAGE PICKER DIALOG =====
    if (langPickerOpen) {
        val rawChoices = if (activeSource == WindowsDownloadSource.NTRIVER_ARCHIVE) {
            ntEntriesForArch.map { item ->
                val low = item.effectiveLanguageLabel.lowercase(Locale.US)
                val pinned = low.startsWith("english (us") || low.startsWith("english (united states") ||
                    low.startsWith("english international") || low == "english"
                LanguagePickerChoice(
                    id = item.fileName,
                    label = item.effectiveLanguageLabel,
                    subtitle = item.fileName,
                    isPinnedEnglish = pinned
                )
            }
        } else {
            directSkus.map { sku ->
                val low = sku.localizedLanguage.lowercase(Locale.US)
                val pinned = low.contains("english (united states)") || low.contains("english international") || low == "english"
                LanguagePickerChoice(
                    id = sku.skuId,
                    label = sku.localizedLanguage,
                    subtitle = sku.language,
                    isPinnedEnglish = pinned
                )
            }
        }
        val selectedChoiceId = if (activeSource == WindowsDownloadSource.NTRIVER_ARCHIVE) {
            activeNtEntry?.fileName.orEmpty()
        } else {
            selectedDirectSku?.skuId.orEmpty()
        }
        val q = langSearch.trim()
        val filteredChoices = rawChoices
            .filter {
                q.isBlank() ||
                    it.label.contains(q, ignoreCase = true) ||
                    it.subtitle.contains(q, ignoreCase = true)
            }
            .sortedWith(compareByDescending<LanguagePickerChoice> { it.isPinnedEnglish })

        AlertDialog(
            onDismissRequest = { langPickerOpen = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Select Language", color = PocketColors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = langSearch,
                        onValueChange = { langSearch = it },
                        placeholder = { Text("Search language or edition...", fontSize = 12.sp, color = PocketColors.textMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(17.dp)) },
                        trailingIcon = if (langSearch.isNotEmpty()) {
                            {
                                IconButton(onClick = { langSearch = "" }) {
                                    Icon(Icons.Rounded.Close, "Clear search", tint = PocketColors.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PocketColors.accent,
                            unfocusedBorderColor = PocketColors.border,
                            focusedContainerColor = PocketColors.surfaceInput,
                            unfocusedContainerColor = PocketColors.surfaceInput,
                            focusedTextColor = PocketColors.textPrimary,
                            unfocusedTextColor = PocketColors.textPrimary
                        )
                    )
                    if (filteredChoices.isEmpty()) {
                        Text(
                            "No languages matched \"$langSearch\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            itemsIndexed(filteredChoices, key = { idx, c -> "${idx}_${c.id}" }) { _, choice ->
                                val isSel = choice.id.equals(selectedChoiceId, ignoreCase = true)
                                Surface(
                                    modifier = Modifier.fillMaxWidth().bounceClick {
                                        if (activeSource == WindowsDownloadSource.NTRIVER_ARCHIVE) {
                                            selectedNtFileName = choice.id
                                            ntResolveGen++
                                            ntResolving = false
                                            ntError = null
                                        } else {
                                            selectedDirectSku = directSkus.firstOrNull { it.skuId == choice.id }
                                        }
                                        langPickerOpen = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) PocketColors.accentBg else PocketColors.surfaceInput,
                                    border = BorderStroke(if (isSel) 1.dp else 0.5.dp, if (isSel) PocketColors.accent else PocketColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = choice.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (choice.subtitle.isNotBlank() && !choice.subtitle.equals(choice.label, true)) {
                                                Text(
                                                    text = choice.subtitle,
                                                    style = PocketColors.monoStyle,
                                                    color = PocketColors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (isSel) {
                                            Icon(Icons.Rounded.Check, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { langPickerOpen = false }) {
                    Text("Close", color = PocketColors.accentSoft)
                }
            }
        )
    }
}
