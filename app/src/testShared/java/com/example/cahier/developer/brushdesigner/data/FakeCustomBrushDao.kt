package com.example.cahier.developer.brushdesigner.data

import com.example.cahier.core.data.CustomBrushDao
import com.example.cahier.core.data.CustomBrushEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeCustomBrushDao : CustomBrushDao {
  /** The saved brushes by ID. */
  private val brushes = mutableMapOf<String, CustomBrushEntity>()

  /** Emits the saved brushes each time one of them is saved or deleted, as the table does. */
  private val brushesFlow = MutableStateFlow<List<CustomBrushEntity>>(emptyList())

  override fun getAllCustomBrushes(): Flow<List<CustomBrushEntity>> {
    return brushesFlow
  }

  override suspend fun getCustomBrushId(name: String): String? {
    return brushes.values.firstOrNull { it.name == name }?.id
  }

  override suspend fun saveCustomBrush(brush: CustomBrushEntity) {
    brushes[brush.id] = brush
    brushesFlow.value = brushes.values.toList()
  }

  override suspend fun deleteCustomBrush(id: String) {
    brushes.remove(id)
    brushesFlow.value = brushes.values.toList()
  }

  override suspend fun getAllCustomBrushesSync(): List<CustomBrushEntity> {
    return brushes.values.toList()
  }

  override suspend fun getCustomBrushById(id: String): CustomBrushEntity? {
    return brushes[id]
  }
}
