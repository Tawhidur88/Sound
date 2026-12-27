package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PresetEntity
import com.example.dsp.DspParameters
import com.example.ui.DspUiState
import com.example.ui.components.MiniEqCurvePreview
import com.example.ui.components.StudioHeader
import com.example.ui.theme.LocalDspColors

@Composable
fun PresetsScreen(
    state: DspUiState,
    presets: List<PresetEntity>,
    onToggleMasterPower: () -> Unit,
    onApplyPreset: (PresetEntity) -> Unit,
    onSavePreset: (String, String, String) -> Unit,
    onDeletePreset: (PresetEntity) -> Unit,
    onImportJson: (Uri) -> Unit,
    onExportJson: (Uri, String, DspParameters) -> Unit,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showSaveDialog by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Pair<String, DspParameters>?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportJson) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val target = pendingExport
        if (uri != null && target != null) {
            onExportJson(uri, target.first, target.second)
        }
        pendingExport = null
    }

    val categories = remember { listOf("All", "Studio", "Bass", "Vocal", "Spatial", "Custom") }
    val filteredPresets = remember(presets, searchQuery, selectedCategory) {
        presets.filter { preset ->
            val matchesCat = selectedCategory == "All" || preset.category.equals(selectedCategory, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                preset.name.contains(searchQuery, ignoreCase = true) ||
                preset.description.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioHeader(
                title = stringResource(R.string.presets_title),
                subtitle = "${presets.size} acoustic profiles stored locally",
                masterEnabled = state.params.masterEnabled,
                statusLabel = if (state.params.masterEnabled) state.activePresetName.uppercase() else stringResource(R.string.status_bypassed),
                isSignalLive = state.telemetry.isAuditioning || state.telemetry.isCapturingSystem,
                onTogglePower = onToggleMasterPower
            )
        }

        // Hero Acoustic Wave Banner with Save / Import / Export actions
        item {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_dsp_hero_wave)
            } else null

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, dspColors.rackBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = R.drawable.img_dsp_hero_wave,
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7.5f)
                            .clip(RoundedCornerShape(20.dp))
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0x990E1014), Color(0xEE0E1014))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column {
                            Text(
                                text = "ACTIVE PROFILE",
                                style = MaterialTheme.typography.labelSmall,
                                color = dspColors.signalActive
                            )
                            Text(
                                text = state.activePresetName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${state.params.activeEffectCount} DSP modules engaged • Pre-gain ${"%.1f".format(state.params.preGainDb)} dB",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB7C2D4)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showSaveDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = dspColors.signalActive,
                                    contentColor = MaterialTheme.colorScheme.background
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .testTag("save_preset_button")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.presets_save_current), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .testTag("import_preset_button")
                            ) {
                                Icon(Icons.Rounded.FileUpload, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.presets_import), color = Color.White, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val safeName = state.activePresetName.replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
                                    pendingExport = state.activePresetName to state.params
                                    exportLauncher.launch("${safeName}.json")
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .testTag("export_preset_button")
                            ) {
                                Icon(Icons.Rounded.FileDownload, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.presets_export), color = Color.White, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.presets_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = dspColors.signalActive,
                    unfocusedBorderColor = dspColors.rackBorder,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("preset_search_input")
            )
        }

        // Category chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { cat ->
                    val selected = selectedCategory == cat
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = dspColors.signalActive.copy(alpha = 0.16f),
                            selectedLabelColor = dspColors.signalActive
                        ),
                        modifier = Modifier.testTag("preset_filter_${cat.lowercase()}")
                    )
                }
            }
        }

        if (filteredPresets.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, dspColors.rackBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text("No matching presets", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Try a different category or save your current DSP rack settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredPresets, key = { it.id }) { preset ->
                val isActive = state.activePresetName == preset.name
                val params = remember(preset.paramsJson) { preset.toParameters() }

                Surface(
                    onClick = { onApplyPreset(preset) },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isActive) dspColors.signalActive.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) dspColors.signalActive else dspColors.rackBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("preset_card_${preset.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiniEqCurvePreview(
                            params = params,
                            isActive = isActive,
                            modifier = Modifier
                                .width(84.dp)
                                .height(56.dp)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isActive) dspColors.signalActive else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isActive) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Active preset",
                                        tint = dspColors.signalActive,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = preset.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // Active module tags
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ModuleBadge(preset.category, isNeutral = true)
                                if (params.bassEnabled) ModuleBadge("Bass+")
                                if (params.tubeEnabled) ModuleBadge("Tube", amber = true)
                                if (params.stageEnabled) ModuleBadge("Stage")
                                if (params.companderEnabled) ModuleBadge("Comp")
                                if (params.reverbEnabled) ModuleBadge("Reverb")
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = {
                                    val safeName = preset.name.replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
                                    pendingExport = preset.name to params
                                    exportLauncher.launch("${safeName}.json")
                                },
                                modifier = Modifier.testTag("export_preset_${preset.id}")
                            ) {
                                Icon(
                                    Icons.Rounded.FileDownload,
                                    contentDescription = stringResource(R.string.cd_export_preset),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (!preset.isBuiltIn) {
                                IconButton(
                                    onClick = { onDeletePreset(preset) },
                                    modifier = Modifier.testTag("delete_preset_${preset.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_preset),
                                        tint = dspColors.clipAlert,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        SavePresetDialog(
            initialName = if (state.activePresetName == "Modified") "" else state.activePresetName,
            onDismiss = { showSaveDialog = false },
            onSave = { name, category, desc ->
                onSavePreset(name, category, desc)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun ModuleBadge(label: String, isNeutral: Boolean = false, amber: Boolean = false) {
    val dspColors = LocalDspColors.current
    val color = when {
        isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
        amber -> dspColors.amberWarm
        else -> dspColors.signalActive
    }
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = color.copy(alpha = if (isNeutral) 0.12f else 0.15f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SavePresetDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    val dspColors = LocalDspColors.current
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Custom") }
    val cats = listOf("Custom", "Studio", "Bass", "Vocal", "Spatial")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Save DSP Preset", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_preset_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cats) { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = c },
                            label = { Text(c) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = dspColors.signalActive.copy(alpha = 0.2f),
                                selectedLabelColor = dspColors.signalActive
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, category, description) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = dspColors.signalActive,
                    contentColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier.testTag("dialog_save_confirm")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
