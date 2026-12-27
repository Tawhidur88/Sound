package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.PresetEntity
import com.example.dsp.AuditionSource
import com.example.dsp.DspParameters
import com.example.dsp.DspTelemetry
import com.example.dsp.EngineMode
import com.example.dsp.ReverbProfile
import com.example.dsp.RootlessCaptureService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DspTab(val label: String) {
    EQ("EQ"),
    EFFECTS("DSP"),
    PRESETS("Presets"),
    ENGINE("Engine")
}

data class DspUiState(
    val params: DspParameters = DspParameters(),
    val activePresetName: String = "Flat Reference",
    val engineMode: EngineMode = EngineMode.AUDITION,
    val sampleRateHz: Int = 48000,
    val bufferFrames: Int = 512,
    val dynamicColor: Boolean = false,
    val telemetry: DspTelemetry = DspTelemetry(),
    val selectedBandIndex: Int? = null,
    val isInitialized: Boolean = false
)

class DspViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(DspUiState())
    val uiState: StateFlow<DspUiState> = _uiState.asStateFlow()

    val presets: StateFlow<List<PresetEntity>> = container.repository.allPresets
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private var persistJob: Job? = null

    init {
        viewModelScope.launch {
            container.repository.ensureSeeded()
            val saved = container.repository.loadInitialSettings()
            container.pushParams(saved.activeParams)
            container.auditionEngine.updateAudioConfig(saved.sampleRateHz, saved.bufferFrames)
            _uiState.update {
                it.copy(
                    params = saved.activeParams,
                    activePresetName = saved.activePresetName,
                    engineMode = saved.engineMode,
                    sampleRateHz = saved.sampleRateHz,
                    bufferFrames = saved.bufferFrames,
                    dynamicColor = saved.dynamicColor,
                    isInitialized = true
                )
            }
        }

        // Mirror bypass toggles triggered from the foreground service notification
        viewModelScope.launch {
            container.liveParams.collect { live ->
                if (_uiState.value.isInitialized && live != _uiState.value.params) {
                    _uiState.update { it.copy(params = live) }
                    schedulePersist(live, _uiState.value.activePresetName)
                }
            }
        }

        // Poll real-time DSP metering & FFT spectrum telemetry
        viewModelScope.launch {
            while (true) {
                val p = container.dspProcessor
                val auditionPlaying = container.auditionEngine.isPlaying
                val capturing = RootlessCaptureService.isServiceCapturing
                val state = _uiState.value
                _uiState.update {
                    it.copy(
                        telemetry = DspTelemetry(
                            leftRmsDb = if (auditionPlaying || capturing) p.leftRmsDb else -60f,
                            rightRmsDb = if (auditionPlaying || capturing) p.rightRmsDb else -60f,
                            leftPeakDb = if (auditionPlaying || capturing) p.leftPeakDb else -60f,
                            rightPeakDb = if (auditionPlaying || capturing) p.rightPeakDb else -60f,
                            limiterGainReductionDb = if (auditionPlaying || capturing) p.lastGainReductionDb else 0f,
                            spectrumBands = if (auditionPlaying || capturing) p.spectrumSnapshot else List(32) { 0f },
                            isAuditioning = auditionPlaying,
                            activeAuditionSource = container.auditionEngine.currentSource,
                            loadedFileName = container.auditionEngine.loadedFileName,
                            isCapturingSystem = capturing,
                            sessionFxStatus = container.sessionFxBridge.statusText,
                            attachedSessionCount = container.sessionFxBridge.attachedCount,
                            sampleRateHz = state.sampleRateHz,
                            bufferFrames = state.bufferFrames
                        )
                    )
                }
                delay(if (auditionPlaying || capturing) 45L else 280L)
            }
        }
    }

    private fun updateParams(
        presetLabel: String = "Modified",
        transform: (DspParameters) -> DspParameters
    ) {
        val next = transform(_uiState.value.params)
        container.pushParams(next)
        _uiState.update { it.copy(params = next, activePresetName = presetLabel) }
        schedulePersist(next, presetLabel)
    }

    private fun schedulePersist(params: DspParameters, presetName: String) {
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(250L)
            container.repository.saveActiveParams(params, presetName)
        }
    }

    fun toggleMasterPower() {
        val currentName = _uiState.value.activePresetName
        updateParams(presetLabel = currentName) { it.copy(masterEnabled = !it.masterEnabled) }
    }

    fun selectBand(index: Int?) {
        _uiState.update { it.copy(selectedBandIndex = index) }
    }

    fun setEqEnabled(enabled: Boolean) = updateParams { it.copy(eqEnabled = enabled) }

    fun setEqBand(index: Int, gainDb: Float) {
        val clamped = gainDb.coerceIn(-12f, 12f)
        updateParams { p ->
            val updated = p.eqBandsDb.toMutableList()
            if (index in updated.indices) updated[index] = clamped
            p.copy(eqBandsDb = updated)
        }
    }

    fun setPreGain(db: Float) = updateParams { it.copy(preGainDb = db.coerceIn(-12f, 12f)) }

    fun setEqQFactor(q: Float) = updateParams { it.copy(eqQFactor = q.coerceIn(0.4f, 4.0f)) }

    fun flattenEq() = updateParams(presetLabel = "Flat EQ") {
        it.copy(eqBandsDb = List(15) { 0f }, preGainDb = 0f, autoEqName = null)
    }

    fun resetAllToFlat() {
        val flat = DspParameters(masterEnabled = true, eqEnabled = true, limiterEnabled = true)
        container.pushParams(flat)
        _uiState.update { it.copy(params = flat, activePresetName = "Flat Reference") }
        schedulePersist(flat, "Flat Reference")
        _messages.tryEmit("All DSP modules reset to flat reference")
    }

    // Effect racks
    fun setBassEnabled(enabled: Boolean) = updateParams { it.copy(bassEnabled = enabled) }
    fun setBassGain(db: Float) = updateParams { it.copy(bassGainDb = db.coerceIn(0f, 12f)) }
    fun setBassFreq(hz: Float) = updateParams { it.copy(bassFreqHz = hz.coerceIn(35f, 160f)) }
    fun setBassQ(q: Float) = updateParams { it.copy(bassQ = q.coerceIn(0.4f, 2.5f)) }

    fun setTubeEnabled(enabled: Boolean) = updateParams { it.copy(tubeEnabled = enabled) }
    fun setTubeDrive(drive: Float) = updateParams { it.copy(tubeDrive = drive.coerceIn(0f, 1f)) }
    fun setTubeWarmth(warmth: Float) = updateParams { it.copy(tubeWarmth = warmth.coerceIn(0f, 1f)) }

    fun setStageEnabled(enabled: Boolean) = updateParams { it.copy(stageEnabled = enabled) }
    fun setStereoWidth(width: Float) = updateParams { it.copy(stereoWidth = width.coerceIn(0f, 2f)) }
    fun setCrossfeedEnabled(enabled: Boolean) = updateParams { it.copy(crossfeedEnabled = enabled) }
    fun setCrossfeedCutoff(hz: Float) = updateParams { it.copy(crossfeedCutoffHz = hz.coerceIn(300f, 1500f)) }
    fun setCrossfeedLevel(db: Float) = updateParams { it.copy(crossfeedLevelDb = db.coerceIn(-15f, -1f)) }

    fun setCompanderEnabled(enabled: Boolean) = updateParams { it.copy(companderEnabled = enabled) }
    fun setCompThreshold(db: Float) = updateParams { it.copy(compThresholdDb = db.coerceIn(-36f, -3f)) }
    fun setCompRatio(ratio: Float) = updateParams { it.copy(compRatio = ratio.coerceIn(1.2f, 8f)) }
    fun setCompMakeup(db: Float) = updateParams { it.copy(compMakeupDb = db.coerceIn(0f, 12f)) }

    fun setReverbEnabled(enabled: Boolean) = updateParams { it.copy(reverbEnabled = enabled) }
    fun setReverbProfile(profile: ReverbProfile) = updateParams { it.copy(reverbProfile = profile) }
    fun setReverbMix(mix: Float) = updateParams { it.copy(reverbMix = mix.coerceIn(0f, 0.85f)) }

    fun setLimiterEnabled(enabled: Boolean) = updateParams { it.copy(limiterEnabled = enabled) }
    fun setLimiterThreshold(db: Float) = updateParams { it.copy(limiterThresholdDb = db.coerceIn(-12f, 0f)) }
    fun setLimiterRelease(ms: Float) = updateParams { it.copy(limiterReleaseMs = ms.coerceIn(10f, 300f)) }
    fun setOutputGain(db: Float) = updateParams { it.copy(outputGainDb = db.coerceIn(-12f, 6f)) }

    // Presets
    fun applyPreset(preset: PresetEntity) {
        val loaded = preset.toParameters().copy(masterEnabled = true)
        container.pushParams(loaded)
        _uiState.update { it.copy(params = loaded, activePresetName = preset.name) }
        schedulePersist(loaded, preset.name)
        _messages.tryEmit("Applied preset: ${preset.name}")
    }

    fun saveCurrentAsPreset(name: String, category: String, description: String) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            _messages.tryEmit("Enter a preset name first")
            return
        }
        val params = _uiState.value.params
        viewModelScope.launch {
            container.repository.saveCustomPreset(clean, category, description, params)
            _uiState.update { it.copy(activePresetName = clean) }
            container.repository.saveActiveParams(params, clean)
            _messages.tryEmit("Saved custom preset: $clean")
        }
    }

    fun deletePreset(preset: PresetEntity) {
        if (preset.isBuiltIn) return
        viewModelScope.launch {
            container.repository.deleteCustomPreset(preset.id)
            _messages.tryEmit("Deleted ${preset.name}")
        }
    }

    fun importPresetJson(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: return@runCatching null
                    DspParameters.fromJsonString(text)
                }.getOrNull()
            }
            if (result != null) {
                val (name, params) = result
                container.repository.saveCustomPreset(name, "Custom", "Imported JSON DSP preset", params)
                container.pushParams(params)
                _uiState.update { it.copy(params = params, activePresetName = name) }
                container.repository.saveActiveParams(params, name)
                _messages.tryEmit("Imported preset: $name")
            } else {
                _messages.tryEmit("Could not read valid DSP preset JSON")
            }
        }
    }

    fun exportPresetJson(context: Context, uri: Uri, name: String = _uiState.value.activePresetName, params: DspParameters = _uiState.value.params) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                        it.write(params.toJsonString(name))
                    }
                    true
                }.getOrDefault(false)
            }
            _messages.tryEmit(if (ok) "Exported \"$name\"" else "Export failed")
        }
    }

    fun importAutoEqFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: return@runCatching null
                    val rawName = uri.lastPathSegment?.substringAfterLast("/")?.substringBeforeLast(".") ?: "AutoEQ Profile"
                    val parsed = DspParameters.parseAutoEqText(text, rawName) ?: return@runCatching null
                    Triple(rawName, parsed.first, parsed.second)
                }.getOrNull()
            }
            if (result != null) {
                val (label, preamp, bands) = result
                updateParams(presetLabel = "AutoEQ: $label") {
                    it.copy(
                        eqEnabled = true,
                        preGainDb = preamp,
                        eqBandsDb = bands,
                        autoEqName = label
                    )
                }
                _messages.tryEmit("Loaded AutoEQ curve: $label")
            } else {
                _messages.tryEmit("Invalid AutoEQ file (expected GraphicEQ or Filter lines)")
            }
        }
    }

    // Audition / Signal generator
    fun selectAuditionSource(source: AuditionSource) {
        container.auditionEngine.setSource(source)
        if (!_uiState.value.telemetry.isAuditioning) {
            container.auditionEngine.start()
        }
    }

    fun toggleAuditionPlayback() {
        if (container.auditionEngine.isPlaying) {
            container.auditionEngine.stop()
        } else {
            container.auditionEngine.start()
        }
    }

    fun loadLocalAudioFile(uri: Uri) {
        val name = container.auditionEngine.setLocalAudioUri(uri)
        if (!container.auditionEngine.isPlaying) {
            container.auditionEngine.start()
        }
        _messages.tryEmit("Playing through DSP: ${name ?: "Audio File"}")
    }

    // Engine & routing
    fun setEngineMode(mode: EngineMode) {
        _uiState.update { it.copy(engineMode = mode) }
        if (mode == EngineMode.SESSION_FX) {
            container.sessionFxBridge.startListening()
        }
        viewModelScope.launch {
            val s = _uiState.value
            container.repository.saveEngineConfig(mode, s.sampleRateHz, s.bufferFrames)
        }
    }

    fun attachGlobalOutputSession() {
        container.sessionFxBridge.startListening()
        val ok = container.sessionFxBridge.attachGlobalOutputSession()
        _messages.tryEmit(
            if (ok) "Attached DynamicsProcessing to global audio mix"
            else "Global session restricted on this device — use Rootless Capture or Local DSP"
        )
    }

    fun startRootlessCapture(context: Context, resultCode: Int, data: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _messages.tryEmit("Rootless capture requires Android 10 or newer")
            return
        }
        val intent = RootlessCaptureService.startIntent(context, resultCode, data)
        ContextCompat.startForegroundService(context, intent)
        setEngineMode(EngineMode.ROOTLESS_CAPTURE)
        _messages.tryEmit("Rootless playback capture started")
    }

    fun stopRootlessCapture(context: Context) {
        context.startService(RootlessCaptureService.stopIntent(context))
        _messages.tryEmit("Rootless playback capture stopped")
    }

    fun updateAudioConfig(sampleRateHz: Int, bufferFrames: Int) {
        container.auditionEngine.updateAudioConfig(sampleRateHz, bufferFrames)
        _uiState.update { it.copy(sampleRateHz = sampleRateHz, bufferFrames = bufferFrames) }
        viewModelScope.launch {
            container.repository.saveEngineConfig(_uiState.value.engineMode, sampleRateHz, bufferFrames)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        _uiState.update { it.copy(dynamicColor = enabled) }
        viewModelScope.launch {
            container.repository.saveDynamicColor(enabled)
        }
    }

    fun notifyMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    override fun onCleared() {
        super.onCleared()
        container.auditionEngine.stop()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DspViewModel(container) as T
        }
    }
}
