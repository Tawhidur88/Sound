package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.DspRepository
import com.example.dsp.AudioAuditionEngine
import com.example.dsp.AudioSessionFxBridge
import com.example.dsp.DspParameters
import com.example.dsp.DspProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manual dependency injection container holding the singleton DSP engine, audio bridges,
 * and local Room/DataStore repository.
 */
class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val repository: DspRepository = DspRepository(application, database.presetDao())
    val dspProcessor: DspProcessor = DspProcessor(48000)
    val auditionEngine: AudioAuditionEngine = AudioAuditionEngine(application, dspProcessor)
    val sessionFxBridge: AudioSessionFxBridge = AudioSessionFxBridge(application)

    private val _liveParams = MutableStateFlow(DspParameters())
    val liveParams: StateFlow<DspParameters> = _liveParams.asStateFlow()

    fun pushParams(params: DspParameters) {
        _liveParams.value = params
        dspProcessor.updateParameters(params)
        sessionFxBridge.updateParameters(params)
    }

    fun toggleMasterBypassFromService() {
        val current = _liveParams.value
        pushParams(current.copy(masterEnabled = !current.masterEnabled))
    }
}

class JamesDspApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
