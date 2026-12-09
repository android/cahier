package com.example.cahier.developer.brushdesigner.data

import com.example.cahier.core.data.AUTOSAVE_KEY
import com.example.cahier.core.data.CustomBrushDao
import com.example.cahier.core.data.CustomBrushEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

class FakeCustomBrushDao : CustomBrushDao {
  /** The saved brushes by ID. */
  private val brushes = mutableMapOf<String, CustomBrushEntity>()
  private val autoSaveFlow = MutableStateFlow<CustomBrushEntity?>(null)

  override fun getAllCustomBrushes(autosaveKey: String): Flow<List<CustomBrushEntity>> {
    return flowOf(brushes.values.filter { it.id != autosaveKey })
  }

  override fun getAutoSaveBrush(autosaveKey: String): Flow<CustomBrushEntity?> {
    return autoSaveFlow.asStateFlow()
  }

  override suspend fun getCustomBrushId(name: String, autosaveKey: String): String? {
    return brushes.values.firstOrNull { it.name == name && it.id != autosaveKey }?.id
  }

  override suspend fun saveCustomBrush(brush: CustomBrushEntity) {
    brushes[brush.id] = brush
    if (brush.id == AUTOSAVE_KEY) {
      autoSaveFlow.value = brush
    }
  }

  override suspend fun deleteCustomBrush(id: String) {
    brushes.remove(id)
    if (id == AUTOSAVE_KEY) {
      autoSaveFlow.value = null
    }
  }

  override suspend fun getAllCustomBrushesSync(autosaveKey: String): List<CustomBrushEntity> {
    return brushes.values.filter { it.id != autosaveKey }
  }

  override suspend fun getCustomBrushById(id: String, autosaveKey: String): CustomBrushEntity? {
    return brushes[id]?.takeIf { it.id != autosaveKey }
  }
}
