package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.dsp.DspParameters
import com.example.dsp.EngineMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dspDataStore: DataStore<Preferences> by preferencesDataStore(name = "jamesdsp_settings")

data class PersistedSettings(
    val activeParams: DspParameters = DspParameters(),
    val activePresetName: String = "Flat Reference",
    val engineMode: EngineMode = EngineMode.AUDITION,
    val sampleRateHz: Int = 48000,
    val bufferFrames: Int = 512,
    val dynamicColor: Boolean = false
)

class DspRepository(
    private val context: Context,
    private val presetDao: PresetDao
) {
    private val keyParamsJson = stringPreferencesKey("active_params_json")
    private val keyPresetName = stringPreferencesKey("active_preset_name")
    private val keyEngineMode = stringPreferencesKey("engine_mode")
    private val keySampleRate = intPreferencesKey("sample_rate_hz")
    private val keyBufferFrames = intPreferencesKey("buffer_frames")
    private val keyDynamicColor = booleanPreferencesKey("dynamic_color")

    val allPresets: Flow<List<PresetEntity>> = presetDao.getAllPresets()

    val settings: Flow<PersistedSettings> = context.dspDataStore.data.map { prefs ->
        val json = prefs[keyParamsJson]
        val parsed = json?.let { DspParameters.fromJsonString(it)?.second } ?: DspParameters()
        val presetName = prefs[keyPresetName] ?: "Flat Reference"
        val modeStr = prefs[keyEngineMode] ?: EngineMode.AUDITION.name
        val mode = EngineMode.entries.firstOrNull { it.name == modeStr } ?: EngineMode.AUDITION
        PersistedSettings(
            activeParams = parsed,
            activePresetName = presetName,
            engineMode = mode,
            sampleRateHz = prefs[keySampleRate] ?: 48000,
            bufferFrames = prefs[keyBufferFrames] ?: 512,
            dynamicColor = prefs[keyDynamicColor] ?: false
        )
    }

    suspend fun ensureSeeded() {
        if (presetDao.getPresetCount() == 0) {
            presetDao.insertAll(PresetSeeds.builtInPresets())
        }
    }

    suspend fun loadInitialSettings(): PersistedSettings = settings.first()

    suspend fun saveActiveParams(params: DspParameters, presetName: String) {
        context.dspDataStore.edit { prefs ->
            prefs[keyParamsJson] = params.toJsonString(presetName)
            prefs[keyPresetName] = presetName
        }
    }

    suspend fun saveEngineConfig(mode: EngineMode, sampleRateHz: Int, bufferFrames: Int) {
        context.dspDataStore.edit { prefs ->
            prefs[keyEngineMode] = mode.name
            prefs[keySampleRate] = sampleRateHz
            prefs[keyBufferFrames] = bufferFrames
        }
    }

    suspend fun saveDynamicColor(enabled: Boolean) {
        context.dspDataStore.edit { prefs ->
            prefs[keyDynamicColor] = enabled
        }
    }

    suspend fun saveCustomPreset(name: String, category: String, description: String, params: DspParameters): Long {
        val cleanName = name.trim().take(40).ifEmpty { "Custom Preset" }
        return presetDao.insertPreset(
            PresetEntity(
                name = cleanName,
                category = category,
                description = description.trim().ifEmpty { "Custom DSP profile" },
                paramsJson = params.toJsonString(cleanName),
                isBuiltIn = false,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCustomPreset(id: Int) {
        presetDao.deleteCustomPreset(id)
    }
}
