package com.pocketboot.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferSettingsBottomSheet(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    PocketModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PocketColors.surfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PocketSheetHeader(
                icon = Icons.Rounded.Bolt,
                tint = PocketColors.accentSoft,
                iconBg = PocketColors.accentBg,
                title = "Transfer Settings",
                subtitle = "Connections, bandwidth cap & network resilience"
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PocketSectionHeader(
                    "Max active downloads",
                    trailing = if (settings.maxConcurrentDownloads == 1) "1 · Sequential" else "${settings.maxConcurrentDownloads} simultaneous"
                )
                PocketSegmentedControl(
                    options = listOf(1, 2, 3, 4),
                    selected = settings.maxConcurrentDownloads.coerceIn(1, 4),
                    labelFor = { "$it" },
                    onSelect = { onUpdateSettings(settings.copy(maxConcurrentDownloads = it)) }
                )
                Text(
                    text = if (settings.maxConcurrentDownloads == 1) {
                        "Extra downloads wait in queue and run one after another."
                    } else {
                        "Up to ${settings.maxConcurrentDownloads} files download at once; extra items queue automatically."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textMuted
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PocketSectionHeader("Parallel connections", trailing = if (settings.downloadConnections == 8) "8x · Recommended" else "${settings.downloadConnections}x")
                PocketSegmentedControl(
                    options = listOf(4, 8, 12, 16),
                    selected = settings.downloadConnections,
                    labelFor = { "${it}x" },
                    onSelect = { onUpdateSettings(settings.copy(downloadConnections = it)) }
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PocketSectionHeader(
                    "Bandwidth limit",
                    trailing = if (settings.downloadSpeedLimitMbSec == 0) "Unlimited" else "${settings.downloadSpeedLimitMbSec} MB/s"
                )
                PocketSegmentedControl(
                    options = listOf(0, 5, 10, 20),
                    selected = settings.downloadSpeedLimitMbSec,
                    labelFor = { if (it == 0) "Max" else "${it}M" },
                    onSelect = { onUpdateSettings(settings.copy(downloadSpeedLimitMbSec = it)) }
                )
            }
            PocketGroupedCard {
                PocketToggleRow(
                    title = "Download on Wi-Fi only",
                    subtitle = "Auto-pause on cellular and resume when Wi-Fi returns",
                    checked = settings.pauseDownloadOnCellular,
                    onCheckedChange = { onUpdateSettings(settings.copy(pauseDownloadOnCellular = it)) },
                    activeColor = PocketColors.infoBlue
                )
                PocketHairlineDivider()
                PocketToggleRow(
                    title = "Wi-Fi + charging for large ISOs",
                    subtitle = "Guard downloads >1 GB unless connected to Wi-Fi and charger",
                    checked = settings.wifiChargingOnlyDownloads,
                    onCheckedChange = { onUpdateSettings(settings.copy(wifiChargingOnlyDownloads = it)) },
                    activeColor = PocketColors.warning
                )
                PocketHairlineDivider()
                PocketToggleRow(
                    title = "Auto-wait on network drop",
                    subtitle = "Wait up to 2 min for signal recovery before failing",
                    checked = settings.autoWaitOnNetworkDrop,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoWaitOnNetworkDrop = it)) },
                    activeColor = PocketColors.accent
                )
                PocketHairlineDivider()
                PocketToggleRow(
                    title = "Auto-verify SHA-256",
                    subtitle = "Verify integrity & probe .sha256 sidecars automatically",
                    checked = settings.autoVerifySha256,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoVerifySha256 = it)) },
                    activeColor = PocketColors.success
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
internal fun InspectorMetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
        Text(value, style = PocketColors.monoStyle, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
