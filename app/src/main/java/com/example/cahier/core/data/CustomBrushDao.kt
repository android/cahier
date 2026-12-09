/*
 * Copyright 2025 Google LLC. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.cahier.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** The ID of the row that holds the Brush Graph's unsaved brush. It is not a saved brush. */
public const val AUTOSAVE_KEY = "__autosave__"

@Dao
interface CustomBrushDao {
  @Query("SELECT * FROM custom_brushes WHERE id != :autosaveKey")
  fun getAllCustomBrushes(autosaveKey: String = AUTOSAVE_KEY): Flow<List<CustomBrushEntity>>

  @Query("SELECT * FROM custom_brushes WHERE id != :autosaveKey")
  suspend fun getAllCustomBrushesSync(autosaveKey: String = AUTOSAVE_KEY): List<CustomBrushEntity>

  /** Returns the saved brush with this ID, or null if there is none. */
  @Query("SELECT * FROM custom_brushes WHERE id = :id AND id != :autosaveKey")
  suspend fun getCustomBrushById(id: String, autosaveKey: String = AUTOSAVE_KEY): CustomBrushEntity?

  @Query("SELECT * FROM custom_brushes WHERE id = :autosaveKey")
  fun getAutoSaveBrush(autosaveKey: String = AUTOSAVE_KEY): Flow<CustomBrushEntity?>

  // TODO(b/514378862): Remove getCustomBrushId and saveCustomBrushByName. A brush should be found
  // by its ID. The Brush Graph does not yet know the ID of the brush that it has open, so it can
  // only save over a brush by name. That works while no two saved brushes have the same name,
  // which is the case today. Saving by ID has to land before brushes can be renamed.
  /** Returns the ID of the saved brush with this name, or null if there is none. */
  @Query("SELECT id FROM custom_brushes WHERE name = :name AND id != :autosaveKey LIMIT 1")
  suspend fun getCustomBrushId(name: String, autosaveKey: String = AUTOSAVE_KEY): String?

  /** Saves [brush], replacing the brush that has the same ID, if any. */
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun saveCustomBrush(brush: CustomBrushEntity)

  /**
   * Saves a brush under [name]. If a saved brush already has that name, it is replaced and keeps
   * its ID, so notes that use it get the new brush. Otherwise the brush gets its name as its ID.
   */
  @Transaction
  suspend fun saveCustomBrushByName(name: String, brushBytes: ByteArray) {
    // TODO(b/514378862): Give new brushes a generated ID instead of their name.
    val id = getCustomBrushId(name) ?: name
    saveCustomBrush(CustomBrushEntity(name = name, brushBytes = brushBytes, id = id))
  }

  @Query("DELETE FROM custom_brushes WHERE id = :id") suspend fun deleteCustomBrush(id: String)
}
