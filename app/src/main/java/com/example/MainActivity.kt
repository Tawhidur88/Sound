package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.DspTab
import com.example.ui.DspViewModel
import com.example.ui.screens.EffectsScreen
import com.example.ui.screens.EngineScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.PresetsScreen
import com.example.ui.theme.LocalDspColors
import com.example.ui.theme.RootlessJamesDSPTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as JamesDspApplication).container

        setContent {
            val viewModel: DspViewModel = viewModel(factory = DspViewModel.Factory(appContainer))
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val presets by viewModel.presets.collectAsStateWithLifecycle()

            RootlessJamesDSPTheme(
                darkTheme = true,
                dynamicColor = uiState.dynamicColor
            ) {
                RootlessJamesDspApp(
                    viewModel = viewModel,
                    uiState = uiState,
                    presets = presets
                )
            }
        }
    }
}

private data class NavDestination(
    val tab: DspTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun RootlessJamesDspApp(
    viewModel: DspViewModel,
    uiState: com.example.ui.DspUiState,
    presets: List<com.example.data.PresetEntity>
) {
    val context = LocalContext.current
    val dspColors = LocalDspColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(DspTab.EQ) }

    // Return to primary EQ tab when pressing back on secondary tabs
    BackHandler(enabled = currentTab != DspTab.EQ) {
        currentTab = DspTab.EQ
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(DspTab.EQ, "EQ", Icons.Rounded.Equalizer, Icons.Outlined.Equalizer),
            NavDestination(DspTab.EFFECTS, "DSP", Icons.Rounded.Tune, Icons.Outlined.Tune),
            NavDestination(DspTab.PRESETS, "Presets", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks),
            NavDestination(DspTab.ENGINE, "Engine", Icons.Rounded.Memory, Icons.Outlined.Memory)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = dspColors.signalActive,
                                    selectedTextColor = dspColors.signalActive,
                                    indicatorColor = dspColors.signalActive.copy(alpha = 0.14f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = dspColors.signalActive,
                                    selectedTextColor = dspColors.signalActive,
                                    indicatorColor = dspColors.signalActive.copy(alpha = 0.14f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${dest.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Crossfade(
                        targetState = currentTab,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 780.dp),
                        label = "tabTransition"
                    ) { tab ->
                        when (tab) {
                            DspTab.EQ -> EqualizerScreen(
                                state = uiState,
                                presets = presets,
                                onToggleMasterPower = viewModel::toggleMasterPower,
                                onSetEqEnabled = viewModel::setEqEnabled,
                                onSelectBand = viewModel::selectBand,
                                onBandGainChange = viewModel::setEqBand,
                                onPreGainChange = viewModel::setPreGain,
                                onQFactorChange = viewModel::setEqQFactor,
                                onFlatten = viewModel::flattenEq,
                                onApplyPreset = viewModel::applyPreset,
                                onImportAutoEq = { uri -> viewModel.importAutoEqFile(context, uri) },
                                onSelectAuditionSource = viewModel::selectAuditionSource,
                                onToggleAudition = viewModel::toggleAuditionPlayback,
                                onPickAudioFile = viewModel::loadLocalAudioFile
                            )

                            DspTab.EFFECTS -> EffectsScreen(
                                state = uiState,
                                onToggleMasterPower = viewModel::toggleMasterPower,
                                onSetLimiterEnabled = viewModel::setLimiterEnabled,
                                onSetLimiterThreshold = viewModel::setLimiterThreshold,
                                onSetLimiterRelease = viewModel::setLimiterRelease,
                                onSetOutputGain = viewModel::setOutputGain,
                                onSetBassEnabled = viewModel::setBassEnabled,
                                onSetBassGain = viewModel::setBassGain,
                                onSetBassFreq = viewModel::setBassFreq,
                                onSetBassQ = viewModel::setBassQ,
                                onSetTubeEnabled = viewModel::setTubeEnabled,
                                onSetTubeDrive = viewModel::setTubeDrive,
                                onSetTubeWarmth = viewModel::setTubeWarmth,
                                onSetStageEnabled = viewModel::setStageEnabled,
                                onSetStereoWidth = viewModel::setStereoWidth,
                                onSetCrossfeedEnabled = viewModel::setCrossfeedEnabled,
                                onSetCrossfeedCutoff = viewModel::setCrossfeedCutoff,
                                onSetCrossfeedLevel = viewModel::setCrossfeedLevel,
                                onSetCompanderEnabled = viewModel::setCompanderEnabled,
                                onSetCompThreshold = viewModel::setCompThreshold,
                                onSetCompRatio = viewModel::setCompRatio,
                                onSetCompMakeup = viewModel::setCompMakeup,
                                onSetReverbEnabled = viewModel::setReverbEnabled,
                                onSetReverbProfile = viewModel::setReverbProfile,
                                onSetReverbMix = viewModel::setReverbMix,
                                onImportAutoEq = { uri -> viewModel.importAutoEqFile(context, uri) }
                            )

                            DspTab.PRESETS -> PresetsScreen(
                                state = uiState,
                                presets = presets,
                                onToggleMasterPower = viewModel::toggleMasterPower,
                                onApplyPreset = viewModel::applyPreset,
                                onSavePreset = viewModel::saveCurrentAsPreset,
                                onDeletePreset = viewModel::deletePreset,
                                onImportJson = { uri -> viewModel.importPresetJson(context, uri) },
                                onExportJson = { uri, name, params ->
                                    viewModel.exportPresetJson(context, uri, name, params)
                                }
                            )

                            DspTab.ENGINE -> EngineScreen(
                                state = uiState,
                                onToggleMasterPower = viewModel::toggleMasterPower,
                                onSelectEngineMode = viewModel::setEngineMode,
                                onAttachGlobalSession = viewModel::attachGlobalOutputSession,
                                onStartCaptureResult = { code, data ->
                                    viewModel.startRootlessCapture(context, code, data)
                                },
                                onStopCapture = { viewModel.stopRootlessCapture(context) },
                                onUpdateAudioConfig = viewModel::updateAudioConfig,
                                onSetDynamicColor = viewModel::setDynamicColor,
                                onResetAll = viewModel::resetAllToFlat,
                                onNotify = viewModel::notifyMessage
                            )
                        }
                    }
                }
            }
        }
    }
}
