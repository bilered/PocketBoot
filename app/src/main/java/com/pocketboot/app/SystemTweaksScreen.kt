package com.pocketboot.app

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun SystemTweaksScreen(
    config: WinUtilTweaksConfig,
    experience: WindowsExperienceConfig,
    customPresets: List<SystemTweaksPreset>,
    searchHistory: List<String>,
    onApply: (WinUtilTweaksConfig) -> Unit,
    onDismiss: () -> Unit,
    onSaveCustomPreset: (SystemTweaksPreset) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onUpdateSearchHistory: (List<String>) -> Unit
) {
    var draft by remember(config) { mutableStateOf(config) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeOnly by rememberSaveable { mutableStateOf(false) }
    var lastSelectedPreset by remember(config) {
        val norm = config.normalizedForComparison()
        mutableStateOf(
            WinUtilTweaksConfig.matchedBuiltInPresetName(norm)
                ?: customPresets.firstOrNull { WinUtilTweaksConfig.fromJsonString(it.tweaksJson).normalizedForComparison() == norm }?.name
        )
    }
    var essentialExpanded by remember { mutableStateOf(true) }
    var preferencesExpanded by remember { mutableStateOf(true) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var performanceExpanded by remember { mutableStateOf(true) }
    var appxPickerExpanded by remember { mutableStateOf(false) }

    var infoDialog by remember { mutableStateOf<TweakInfoDetail?>(null) }
    var pendingDeletePresetName by remember { mutableStateOf<String?>(null) }
    var showSaveCustomDialog by remember { mutableStateOf(false) }
    var showConfirmResetTweaks by remember { mutableStateOf(false) }
    var customPresetName by remember { mutableStateOf("") }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val normDraft = remember(draft) { draft.normalizedForComparison() }
    val hasUnsavedChanges = remember(normDraft, config) { normDraft != config.normalizedForComparison() }
    val totalActive = draft.activeCount()
    val exactBuiltInMatch = remember(normDraft) { WinUtilTweaksConfig.matchedBuiltInPresetName(normDraft) }
    val exactCustomMatch = remember(normDraft, customPresets) {
        customPresets.firstOrNull { WinUtilTweaksConfig.fromJsonString(it.tweaksJson).normalizedForComparison() == normDraft }?.name
    }
    val exactMatch = exactBuiltInMatch ?: exactCustomMatch
    val presetStatusLabel = when {
        exactMatch != null -> exactMatch
        totalActive == 0 -> null
        lastSelectedPreset != null -> "$lastSelectedPreset (Modified)"
        else -> "Custom"
    }

    fun requestClose() {
        if (hasUnsavedChanges) showUnsavedDialog = true else onDismiss()
    }

    fun commitSearchToHistory(query: String) {
        val clean = query.trim()
        if (clean.length >= 2) {
            onUpdateSearchHistory(AppPrefs.recordSearchQuery(searchHistory, clean))
        }
    }

    val trimmedQuery = searchQuery.trim().lowercase()
    val isFiltering = trimmedQuery.isNotEmpty() || activeOnly

    fun matchesQuery(spec: TweakItemSpec): Boolean {
        if (activeOnly && !spec.isChecked(draft)) return false
        if (trimmedQuery.isEmpty()) return true
        return spec.title.lowercase().contains(trimmedQuery) ||
            spec.subtitle.lowercase().contains(trimmedQuery) ||
            spec.keywords.lowercase().contains(trimmedQuery) ||
            spec.technicalDetails.lowercase().contains(trimmedQuery) ||
            spec.section.title.lowercase().contains(trimmedQuery)
    }

    val mpoMatchesFilter = (!activeOnly || draft.mpoMode != WinUtilTweaksConfig.MPO_DEFAULT) && (
        trimmedQuery.isEmpty() ||
            "multiplane overlay mpo gpu flicker stutter dwm customize preferences".contains(trimmedQuery)
        )

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = PocketColors.bgCanvas
        ) {
            PocketAnimatedScreenContent(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // ===== TOP HEADER BAR =====
                Surface(
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(onClick = { requestClose() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = PocketColors.textPrimary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("System Tweaks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = PocketColors.textPrimary)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (totalActive > 0) PocketColors.accentBg else PocketColors.surfaceSubtle
                                ) {
                                    Text(
                                        text = "$totalActive active",
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (totalActive > 0) PocketColors.accentSoft else PocketColors.textMuted
                                    )
                                }
                            }
                            Text(
                                text = if (presetStatusLabel != null) "Profile: $presetStatusLabel · Offline script (ISO untouched)" else "Offline first-boot script · Zero ISO file edits",
                                fontSize = 11.sp,
                                color = PocketColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { showConfirmResetTweaks = true },
                            enabled = totalActive > 0
                        ) {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                "Reset all tweaks",
                                tint = if (totalActive > 0) PocketColors.textPrimary else PocketColors.textMuted
                            )
                        }
                    }
                }

                // ===== SCROLLABLE BODY (Keyed LazyColumn) =====
                val visibleSectionsWithMatches = TweakSection.entries.mapNotNull { section ->
                    val sectionSpecs = TWEAK_CATALOG.filter { it.section == section && matchesQuery(it) }
                    val showMpoInSection = section == TweakSection.PREFERENCES && mpoMatchesFilter
                    if (sectionSpecs.isEmpty() && !showMpoInSection) null else Triple(section, sectionSpecs, showMpoInSection)
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "tweaks_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Search Bar with Persistent History
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search tweaks (AI, Edge, Update, Battery, MPO…)", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PocketColors.textSecondary, modifier = Modifier.size(19.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, "Clear search", tint = PocketColors.textMuted, modifier = Modifier.size(17.dp))
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            commitSearchToHistory(searchQuery)
                            focusManager.clearFocus()
                        }),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PocketColors.accent,
                            unfocusedBorderColor = PocketColors.border,
                            focusedContainerColor = PocketColors.surfaceInput,
                            unfocusedContainerColor = PocketColors.surfaceInput,
                            focusedTextColor = PocketColors.textPrimary,
                            unfocusedTextColor = PocketColors.textPrimary
                        )
                    )

                    // Search History Chips (or Starter Suggestions when empty)
                    if (searchQuery.isBlank()) {
                        if (searchHistory.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.History, null, tint = PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                searchHistory.forEach { term ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = PocketColors.surfaceInput,
                                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = term,
                                                fontSize = 11.5.sp,
                                                color = PocketColors.textPrimary,
                                                modifier = Modifier.clickable { searchQuery = term }
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable {
                                                        onUpdateSearchHistory(searchHistory.filterNot { it.equals(term, ignoreCase = true) })
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.Close, "Remove", tint = PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PocketColors.accentSoft,
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clickable { onUpdateSearchHistory(emptyList()) }
                                        .padding(horizontal = 8.dp, vertical = 12.dp)
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Try:", fontSize = 11.sp, color = PocketColors.textMuted)
                                STARTER_SEARCH_SUGGESTIONS.forEach { hint ->
                                    Surface(
                                        modifier = Modifier.bounceClick {
                                            searchQuery = hint
                                            commitSearchToHistory(hint)
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = PocketColors.surfaceInput,
                                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                    ) {
                                        Text(
                                            text = hint,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            fontSize = 11.sp,
                                            color = PocketColors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Filter & Optional "Add Undo Script" Badge Row
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Active Only filter chip
                        Surface(
                            modifier = Modifier.bounceClick { activeOnly = !activeOnly },
                            shape = RoundedCornerShape(9.dp),
                            color = if (activeOnly) PocketColors.accentBg else PocketColors.surfaceInput,
                            border = BorderStroke(0.75.dp, if (activeOnly) PocketColors.accent else PocketColors.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (activeOnly) Icon(Icons.Rounded.Check, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Active Only ($totalActive)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (activeOnly) PocketColors.accentSoft else PocketColors.textSecondary
                                )
                            }
                        }

                        // Optional "Add Undo Script" Badge Toggle (OFF by default; won't drop to Desktop if unchecked)
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (draft.addUndoScript) PocketColors.successBg else PocketColors.surfaceInput,
                            border = BorderStroke(0.75.dp, if (draft.addUndoScript) PocketColors.success else PocketColors.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable { draft = draft.copy(addUndoScript = !draft.addUndoScript) }
                                    .padding(start = 9.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    if (draft.addUndoScript) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    null,
                                    tint = if (draft.addUndoScript) PocketColors.success else PocketColors.textMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Icon(
                                    Icons.Rounded.Restore,
                                    null,
                                    tint = if (draft.addUndoScript) PocketColors.success else PocketColors.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Add Undo Script",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (draft.addUndoScript) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (draft.addUndoScript) PocketColors.success else PocketColors.textPrimary
                                )
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clickable {
                                            infoDialog = TweakInfoDetail(
                                                title = "Add Undo Script",
                                                impact = TweakImpact.SAFE,
                                                summary = "Drops an auto-elevated Undo_PocketBoot_Tweaks.cmd onto the Desktop so you can revert applied tweaks in one double-click.",
                                                technicalDetails = "When checked (and at least 1 tweak is active), PocketBoot copies C:\\Users\\Public\\Desktop\\Undo_PocketBoot_Tweaks.cmd with exact revert commands for every registry, service, Windows Update, Defender, MPO, and power tweak selected. When unchecked (default), nothing is placed on the Desktop.",
                                                sideEffects = "Excluded from tweak count and preset-modified status; never injects scripts on a pure stock ISO."
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        "About Add Undo Script",
                                        tint = if (draft.addUndoScript) PocketColors.success else PocketColors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Preset Strip (Official Presets + Desktop / Laptop + Custom Presets)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Presets", style = MaterialTheme.typography.labelMedium, color = PocketColors.textSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val builtIns = listOf(
                                Triple("Standard", "Recommended", WinUtilTweaksConfig.standardPreset()),
                                Triple("Minimal", null, WinUtilTweaksConfig.minimalPreset()),
                                Triple("Advanced", null, WinUtilTweaksConfig.advancedPreset()),
                                Triple("Desktop", null, WinUtilTweaksConfig.desktopPreset()),
                                Triple("Laptop", null, WinUtilTweaksConfig.laptopSafePreset())
                            )
                            builtIns.forEach { (name, tag, presetCfg) ->
                                val matched = exactBuiltInMatch == name
                                Surface(
                                    modifier = Modifier.bounceClick {
                                        draft = presetCfg.copy(addUndoScript = draft.addUndoScript)
                                        lastSelectedPreset = name
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (matched) PocketColors.accentBg else PocketColors.surfaceInput,
                                    border = BorderStroke(if (matched) 1.25.dp else 0.75.dp, if (matched) PocketColors.accent else PocketColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (matched) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (matched) PocketColors.accentSoft else PocketColors.textPrimary
                                        )
                                        if (tag != null) {
                                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(PocketColors.success))
                                        }
                                    }
                                }
                            }

                            // Save Custom Preset Button
                            Surface(
                                modifier = Modifier.bounceClick { showSaveCustomDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                color = PocketColors.violetBg,
                                border = BorderStroke(0.75.dp, PocketColors.violet)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.BookmarkAdd, null, tint = PocketColors.violet, modifier = Modifier.size(14.dp))
                                    Text("Save Preset", style = MaterialTheme.typography.labelSmall, color = PocketColors.violet)
                                }
                            }

                            // Saved Custom Presets
                            customPresets.forEach { cp ->
                                val matched = exactCustomMatch == cp.name
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (matched) PocketColors.accentBg else PocketColors.surfaceSubtle,
                                    border = BorderStroke(if (matched) 1.25.dp else 0.75.dp, if (matched) PocketColors.accent else PocketColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = cp.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (matched) PocketColors.accentSoft else PocketColors.textPrimary,
                                            modifier = Modifier.clickable {
                                                draft = WinUtilTweaksConfig.fromJsonString(cp.tweaksJson).copy(addUndoScript = draft.addUndoScript)
                                                lastSelectedPreset = cp.name
                                            }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clickable { pendingDeletePresetName = cp.name },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Close, "Delete preset ${cp.name}", tint = PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // First-Time Subtle Hint Banner (when 0 tweaks active & not searching)
                    if (totalActive == 0 && !isFiltering) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PocketColors.infoBlueBg,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.infoBlue.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Info, null, tint = PocketColors.infoBlue, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "First time? Tap Standard, Desktop, or Laptop above to apply recommended tweaks, or leave empty for stock.",
                                    fontSize = 11.sp,
                                    color = PocketColors.textPrimary
                                )
                            }
                        }
                    }

                    }
                    }

                    // ===== SECTIONED TWEAK LIST (Lazily Recycled by Section) =====
                    items(visibleSectionsWithMatches, key = { "sec_${it.first.name}" }) { (section, sectionSpecs, showMpoInSection) ->

                        val activeInSection = when (section) {
                            TweakSection.ESSENTIAL -> draft.essentialActiveCount()
                            TweakSection.PREFERENCES -> draft.preferencesActiveCount()
                            TweakSection.ADVANCED -> draft.advancedActiveCount()
                            TweakSection.PERFORMANCE -> draft.performanceActiveCount()
                        }
                        val totalInSection = TWEAK_CATALOG.count { it.section == section } + if (section == TweakSection.PREFERENCES) 1 else 0
                        val expanded = if (isFiltering) true else when (section) {
                            TweakSection.ESSENTIAL -> essentialExpanded
                            TweakSection.PREFERENCES -> preferencesExpanded
                            TweakSection.ADVANCED -> advancedExpanded
                            TweakSection.PERFORMANCE -> performanceExpanded
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PocketColors.surfaceInput,
                            border = BorderStroke(
                                0.75.dp,
                                when {
                                    section.isCaution && activeInSection > 0 -> PocketColors.warning.copy(alpha = 0.65f)
                                    activeInSection > 0 -> PocketColors.accent.copy(alpha = 0.55f)
                                    else -> PocketColors.border
                                }
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            when (section) {
                                                TweakSection.ESSENTIAL -> essentialExpanded = !essentialExpanded
                                                TweakSection.PREFERENCES -> preferencesExpanded = !preferencesExpanded
                                                TweakSection.ADVANCED -> advancedExpanded = !advancedExpanded
                                                TweakSection.PERFORMANCE -> performanceExpanded = !performanceExpanded
                                            }
                                        }
                                        .padding(horizontal = 13.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (section.isCaution) {
                                            Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(17.dp))
                                        }
                                        Text(
                                            text = section.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (section.isCaution) PocketColors.warning else PocketColors.textPrimary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = when {
                                                activeInSection > 0 && section.isCaution -> PocketColors.warningBg
                                                activeInSection > 0 -> PocketColors.accentBg
                                                else -> PocketColors.surfaceSubtle
                                            }
                                        ) {
                                            Text(
                                                text = "$activeInSection/$totalInSection",
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when {
                                                    activeInSection > 0 && section.isCaution -> PocketColors.warning
                                                    activeInSection > 0 -> PocketColors.accentSoft
                                                    else -> PocketColors.textMuted
                                                }
                                            )
                                        }
                                        Icon(
                                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            null,
                                            tint = PocketColors.textSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = expanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(start = 11.dp, end = 11.dp, bottom = 11.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        if (section.isCaution) {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = PocketColors.warningBg,
                                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.warning.copy(alpha = 0.6f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                                ) {
                                                    Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(15.dp))
                                                    Text(
                                                        text = "Advanced tweaks modify core policies, browsers, services, or power plans. Tap (i) on any tweak to see exact changes.",
                                                        fontSize = 11.sp,
                                                        color = PocketColors.textPrimary
                                                    )
                                                }
                                            }
                                        }

                                        sectionSpecs.forEach { spec ->
                                            val checked = spec.isChecked(draft)
                                            TweakSwitchRowWithInfo(
                                                title = spec.title,
                                                subtitle = spec.subtitle,
                                                checked = checked,
                                                warningAccent = section.isCaution || spec.impact != TweakImpact.SAFE,
                                                onInfoClick = {
                                                    infoDialog = TweakInfoDetail(
                                                        title = spec.title,
                                                        impact = spec.impact,
                                                        summary = spec.subtitle,
                                                        technicalDetails = spec.technicalDetails,
                                                        sideEffects = spec.sideEffects
                                                    )
                                                },
                                                onChange = { next ->
                                                    if (trimmedQuery.isNotEmpty()) commitSearchToHistory(searchQuery)
                                                    draft = spec.onToggle(draft, next)
                                                }
                                            )

                                            // Expandable AppX Debloat Sub-Picker right below Debloat Default AppX
                                            if (spec.id == "debloatDefaultAppx" && checked) {
                                                val totalApps = WinUtilTweaksConfig.DEFAULT_DEBLOAT_APPX.size
                                                val removingCount = draft.activeAppxPackages().size
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = PocketColors.bgCanvas,
                                                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                                ) {
                                                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth().clickable { appxPickerExpanded = !appxPickerExpanded },
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = "Removing $removingCount of $totalApps default apps (tap to keep specific apps)",
                                                                fontSize = 11.sp,
                                                                color = PocketColors.accentSoft,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Icon(
                                                                if (appxPickerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                                null,
                                                                tint = PocketColors.accentSoft,
                                                                modifier = Modifier.size(17.dp)
                                                            )
                                                        }
                                                        AnimatedVisibility(visible = appxPickerExpanded) {
                                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                WinUtilTweaksConfig.DEFAULT_DEBLOAT_APPX.forEach { (pkg, display) ->
                                                                    val willRemove = pkg !in draft.excludedAppxPackages
                                                                    Row(
                                                                        modifier = Modifier
                                                                            .fillMaxWidth()
                                                                            .clip(RoundedCornerShape(7.dp))
                                                                            .clickable {
                                                                                val nextExcluded = if (willRemove) draft.excludedAppxPackages + pkg else draft.excludedAppxPackages - pkg
                                                                                val allKept = nextExcluded.size >= WinUtilTweaksConfig.DEFAULT_DEBLOAT_APPX.size
                                                                                draft = draft.copy(
                                                                                    debloatDefaultAppx = !allKept,
                                                                                    excludedAppxPackages = if (allKept) emptySet() else nextExcluded
                                                                                )
                                                                            }
                                                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                    ) {
                                                                        Icon(
                                                                            if (willRemove) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                                                            null,
                                                                            tint = if (willRemove) PocketColors.accentSoft else PocketColors.textMuted,
                                                                            modifier = Modifier.size(16.dp)
                                                                        )
                                                                        Text(display, fontSize = 11.5.sp, color = PocketColors.textPrimary, modifier = Modifier.weight(1f))
                                                                        Text(if (willRemove) "Remove" else "Keep", fontSize = 11.sp, color = if (willRemove) PocketColors.warning else PocketColors.success)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // 3-State Multiplane Overlay (MPO) Selector inside Customize Preferences
                                        if (showMpoInSection) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = PocketColors.surfaceCard,
                                                border = BorderStroke(PocketTokens.CardBorderWidth,
                                                    if (draft.mpoMode != WinUtilTweaksConfig.MPO_DEFAULT) PocketColors.accent.copy(alpha = 0.6f) else PocketColors.border
                                                )
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text("Multiplane Overlay (MPO)", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                                            Text("Fixes GPU flicker/stutter in browsers & games on some drivers", fontSize = 11.sp, color = PocketColors.textSecondary)
                                                        }
                                                        IconButton(
                                                            onClick = {
                                                                infoDialog = TweakInfoDetail(
                                                                    title = "Multiplane Overlay (MPO)",
                                                                    impact = TweakImpact.SAFE,
                                                                    summary = "Controls Windows DWM Multiplane Overlay hardware composition.",
                                                                    technicalDetails = "• Default: Leaves DWM untouched.\n• Disable MPO: Sets HKLM\\SOFTWARE\\Microsoft\\Windows\\Dwm OverlayTestMode=5.\n• Force Enable: Removes OverlayTestMode and sets OverlayMinFPS=0.",
                                                                    sideEffects = "Disabling MPO fixes black-screen/flicker bugs on certain NVIDIA/AMD drivers with minimal overhead."
                                                                )
                                                            },
                                                            modifier = Modifier.size(44.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Info, "Info", tint = PocketColors.textMuted, modifier = Modifier.size(16.dp))
                                                        }
                                                    }
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        listOf(
                                                            WinUtilTweaksConfig.MPO_DEFAULT to "Default",
                                                            WinUtilTweaksConfig.MPO_DISABLE to "Disable MPO",
                                                            WinUtilTweaksConfig.MPO_ENABLE to "Force Enable"
                                                        ).forEach { (modeKey, lbl) ->
                                                            val sel = draft.mpoMode == modeKey
                                                            Surface(
                                                                modifier = Modifier.weight(1f).bounceClick {
                                                                    if (trimmedQuery.isNotEmpty()) commitSearchToHistory(searchQuery)
                                                                    draft = draft.copy(mpoMode = modeKey)
                                                                },
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                                                border = BorderStroke(if (sel) 1.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                                                            ) {
                                                                Box(modifier = Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                                                    Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) PocketColors.accentSoft else PocketColors.textSecondary)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (visibleSectionsWithMatches.isEmpty()) {
                        item(key = "tweaks_empty") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PocketColors.surfaceCard,
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (activeOnly && totalActive == 0) "No tweaks enabled yet" else "No matching tweaks found",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PocketColors.textPrimary
                                    )
                                    Text(
                                        text = if (activeOnly && totalActive == 0) "Turn off Active Only or select a preset above." else "Try a broader keyword or clear your search filter.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PocketColors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    item(key = "tweaks_spacer") {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                // ===== STICKY BOTTOM ACTION BAR =====
                Surface(
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showPreviewDialog = true },
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.75.dp, PocketColors.border)
                        ) {
                            Icon(Icons.Rounded.Preview, null, tint = PocketColors.textPrimary, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Preview .cmd", color = PocketColors.textPrimary, fontWeight = FontWeight.Medium)
                        }
                        Button(
                            onClick = {
                                if (trimmedQuery.isNotEmpty()) commitSearchToHistory(searchQuery)
                                onApply(draft)
                            },
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                        ) {
                            Text(
                                text = if (totalActive > 0) "Apply ($totalActive tweaks)" else "Apply (Stock)",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            }
        }
    }

    // ===== PER-TWEAK (i) INFO DIALOG =====
    infoDialog?.let { info ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            containerColor = PocketColors.surfaceCard,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(info.title, style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (info.impact == TweakImpact.SAFE) PocketColors.successBg else PocketColors.warningBg
                    ) {
                        Text(
                            text = info.impact.label,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (info.impact == TweakImpact.SAFE) PocketColors.success else PocketColors.warning
                        )
                    }
                }
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(info.summary, style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = PocketColors.bgCanvas,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Exact Changes", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                            Text(info.technicalDetails, style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                        }
                    }
                    if (info.sideEffects.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = PocketColors.warningBg,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.warning.copy(alpha = 0.6f))
                        ) {
                            Text(info.sideEffects, modifier = Modifier.padding(9.dp), fontSize = 11.sp, color = PocketColors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) {
                    Text("Got it", color = PocketColors.accentSoft)
                }
            }
        )
    }

    // ===== SAVE CUSTOM PRESET DIALOG =====
    if (showSaveCustomDialog) {
        val reservedNames = setOf("standard", "minimal", "advanced", "desktop", "laptop")
        val trimmedPresetName = customPresetName.trim()
        val isReservedName = trimmedPresetName.lowercase() in reservedNames
        val isExistingCustom = customPresets.any { it.name.equals(trimmedPresetName, ignoreCase = true) }
        val canSavePreset = trimmedPresetName.isNotEmpty() && !isReservedName && totalActive > 0
        AlertDialog(
            onDismissRequest = { showSaveCustomDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Save System Tweaks Preset", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (totalActive > 0) "Saves your current System Tweaks selection ($totalActive active) for quick reuse across Windows & Multi-Boot builds."
                        else "Select at least 1 tweak before saving a custom preset.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (totalActive > 0) PocketColors.textSecondary else PocketColors.warning
                    )
                    OutlinedTextField(
                        value = customPresetName,
                        onValueChange = { customPresetName = it.take(26) },
                        label = { Text("Preset name") },
                        placeholder = { Text("e.g., My Gaming Rig") },
                        isError = isReservedName,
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
                    if (isReservedName) {
                        Text(
                            text = "This name is reserved for a built-in preset. Choose a different name.",
                            fontSize = 11.sp,
                            color = PocketColors.warning
                        )
                    } else if (isExistingCustom) {
                        Text(
                            text = "A custom preset named \"$trimmedPresetName\" already exists — saving will overwrite it.",
                            fontSize = 11.sp,
                            color = PocketColors.warning
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (canSavePreset) {
                            onSaveCustomPreset(SystemTweaksPreset(trimmedPresetName, draft.normalizedForComparison().toJsonString()))
                            lastSelectedPreset = trimmedPresetName
                            customPresetName = ""
                            showSaveCustomDialog = false
                        }
                    },
                    enabled = canSavePreset,
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text(if (isExistingCustom) "Overwrite" else "Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveCustomDialog = false }) {
                    Text("Cancel", color = PocketColors.textSecondary)
                }
            }
        )
    }

    // ===== INLINE .CMD PREVIEW DIALOG =====
    if (showPreviewDialog) {
        var previewTab by remember { mutableIntStateOf(0) }
        val showUndoTab = draft.addUndoScript && draft.hasAnyActive()
        val tabs = if (showUndoTab) listOf("Specialize.cmd", "SetupComplete.cmd", "Undo.cmd") else listOf("Specialize.cmd", "SetupComplete.cmd")
        val specText = remember(experience, draft) {
            if (draft.hasAnyActive() || experience.needsSpecializeScript()) WindowsCustomizationEngine.buildSpecializeScript(experience, draft)
            else "; No tweaks active — zero scripts will be added to your USB."
        }
        val scText = remember(experience, draft) {
            if (draft.hasAnyActive() || experience.needsSpecializeScript()) WindowsCustomizationEngine.buildSetupCompleteScript(false, experience.customPostInstallScriptPath.isNotBlank(), experience.customPostInstallScriptPath.substringAfterLast('/'), draft)
            else "; No post-OOBE script needed."
        }
        val undoText = remember(experience, draft) {
            if (showUndoTab) WindowsCustomizationEngine.buildUndoScript(experience, draft)
            else "; Add Undo Script is OFF."
        }
        AlertDialog(
            onDismissRequest = { showPreviewDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Generated Script Preview", color = PocketColors.textPrimary) },
            text = {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (experience.externalUnattendXmlPath.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = PocketColors.warningBg,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.warning)
                        ) {
                            Text(
                                text = "External autounattend.xml is active — Windows builds will use that file instead of the generated scripts shown below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.warning,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tabs.forEachIndexed { idx, lbl ->
                            val sel = previewTab == idx
                            Surface(
                                modifier = Modifier.weight(1f).bounceClick { previewTab = idx },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(0.75.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                    Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (sel) PocketColors.accentSoft else PocketColors.textSecondary)
                                }
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = PocketColors.bgCanvas,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        val body = when (previewTab) {
                            0 -> specText
                            1 -> scText
                            else -> undoText
                        }
                        Text(body, style = PocketColors.monoStyle, color = PocketColors.textSecondary, modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreviewDialog = false }) {
                    Text("Close", color = PocketColors.accentSoft)
                }
            }
        )
    }

    pendingDeletePresetName?.let { presetToDel ->
        PocketConfirmDialog(
            title = "Delete Custom Preset?",
            message = "Delete saved preset \"$presetToDel\"? This cannot be undone.",
            confirmLabel = "Delete",
            onDismiss = { pendingDeletePresetName = null },
            onConfirm = {
                if (lastSelectedPreset.equals(presetToDel, ignoreCase = true)) {
                    lastSelectedPreset = null
                }
                onDeleteCustomPreset(presetToDel)
            }
        )
    }

    if (showConfirmResetTweaks) {
        PocketConfirmDialog(
            title = "Reset All Tweaks?",
            message = "This will clear all $totalActive selected tweak(s) from this draft.",
            confirmLabel = "Reset All",
            destructive = true,
            onDismiss = { showConfirmResetTweaks = false },
            onConfirm = {
                draft = WinUtilTweaksConfig(addUndoScript = draft.addUndoScript)
                lastSelectedPreset = null
            }
        )
    }

    // ===== UNSAVED CHANGES GUARD DIALOG =====
    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Apply System Tweaks?", color = PocketColors.textPrimary) },
            text = { Text("You changed your System Tweaks selection ($totalActive active). Apply these changes before going back?", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        onApply(draft)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text("Apply & Close", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUnsavedDialog = false
                    onDismiss()
                }) {
                    Text("Discard", color = PocketColors.danger)
                }
            }
        )
    }
}

@Composable
private fun TweakSwitchRowWithInfo(
    title: String,
    subtitle: String,
    checked: Boolean,
    warningAccent: Boolean = false,
    onInfoClick: () -> Unit,
    onChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = PocketColors.surfaceCard,
        border = BorderStroke(PocketTokens.CardBorderWidth,
            if (checked) (if (warningAccent) PocketColors.warning.copy(alpha = 0.6f) else PocketColors.accent.copy(alpha = 0.55f)) else PocketColors.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .padding(start = 11.dp, end = 9.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                Text(subtitle, fontSize = 11.sp, color = if (warningAccent && checked) PocketColors.warning else PocketColors.textSecondary)
            }
            IconButton(onClick = onInfoClick, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Info, "Details for $title", tint = PocketColors.textMuted, modifier = Modifier.size(16.dp))
            }
            PocketSwitch(
                checked = checked,
                onCheckedChange = onChange,
                activeColor = if (warningAccent) PocketColors.warning else PocketColors.accent,
                interactive = false
            )
        }
    }
}
