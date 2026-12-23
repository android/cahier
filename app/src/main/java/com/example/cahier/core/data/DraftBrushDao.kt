/*
 * Copyright 2026 Google LLC. All rights reserved.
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

/** Stores the brushes that are open in the Brush Graph editor. */
@Dao
interface DraftBrushDao {
  /** Returns the draft that was shown last in the editor, or null if there is no draft. */
  @Query("SELECT * FROM draft_brushes ORDER BY last_selected DESC LIMIT 1")
  suspend fun getLastSelectedDraft(): DraftBrushEntity?

  /** Returns the drafts in the order of the open brushes. */
  @Query("SELECT * FROM draft_brushes ORDER BY position")
  suspend fun getDrafts(): List<DraftBrushEntity>

  /** Returns the draft with this ID, or null if there is none. */
  @Query("SELECT * FROM draft_brushes WHERE id = :id")
  suspend fun getDraft(id: String): DraftBrushEntity?

  /** Returns the position for a draft that is added after the other drafts. The first is 0. */
  @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM draft_brushes")
  suspend fun getNextPosition(): Int

  /** Saves [draft], replacing the draft that has the same ID, if any. */
  @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveDraft(draft: DraftBrushEntity)

  /**
   * Gives the draft with this ID the ID [newId], the name [name] and the brush [brushBytes]. The
   * draft keeps its position and the time it was last shown. Pass [id] as [newId] to keep the ID.
   * Returns the number of drafts that were changed: 0 if there is no draft with this ID.
   */
  @Query(
    "UPDATE draft_brushes SET id = :newId, name = :name, brush_bytes = :brushBytes WHERE id = :id"
  )
  suspend fun updateDraft(id: String, newId: String, name: String, brushBytes: ByteArray): Int

  /** Records that the draft with this ID was shown in the editor at [lastSelectedMillis]. */
  @Query("UPDATE draft_brushes SET last_selected = :lastSelectedMillis WHERE id = :id")
  suspend fun setLastSelected(id: String, lastSelectedMillis: Long)

  /** Deletes the draft with this ID. Does nothing if there is no such draft. */
  @Query("DELETE FROM draft_brushes WHERE id = :id") suspend fun deleteDraft(id: String)
}
