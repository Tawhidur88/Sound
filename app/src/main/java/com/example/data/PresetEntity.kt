package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.dsp.DspParameters

@Entity(tableName = "dsp_presets")
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val category: String,
    val description: String,
    val paramsJson: String,
    val isBuiltIn: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toParameters(): DspParameters {
        return DspParameters.fromJsonString(paramsJson)?.second ?: DspParameters()
    }
}
