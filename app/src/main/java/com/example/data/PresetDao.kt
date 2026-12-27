package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PresetDao {
    @Query("SELECT * FROM dsp_presets ORDER BY isBuiltIn DESC, updatedAt DESC")
    fun getAllPresets(): Flow<List<PresetEntity>>

    @Query("SELECT COUNT(*) FROM dsp_presets")
    suspend fun getPresetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: PresetEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(presets: List<PresetEntity>)

    @Query("DELETE FROM dsp_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomPreset(id: Int)
}
