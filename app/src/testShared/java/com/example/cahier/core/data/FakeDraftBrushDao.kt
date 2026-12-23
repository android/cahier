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

/** A [DraftBrushDao] that keeps the drafts in memory. */
class FakeDraftBrushDao : DraftBrushDao {
  /** The drafts by ID. */
  private val drafts = mutableMapOf<String, DraftBrushEntity>()

  override suspend fun getLastSelectedDraft(): DraftBrushEntity? =
    drafts.values.maxByOrNull { it.lastSelectedMillis }

  override suspend fun getDrafts(): List<DraftBrushEntity> = drafts.values.sortedBy { it.position }

  override suspend fun getDraft(id: String): DraftBrushEntity? = drafts[id]

  override suspend fun getNextPosition(): Int =
    (drafts.values.maxOfOrNull { it.position } ?: -1) + 1

  override suspend fun saveDraft(draft: DraftBrushEntity) {
    drafts[draft.id] = draft
  }

  override suspend fun updateDraft(
    id: String,
    newId: String,
    name: String,
    brushBytes: ByteArray,
  ): Int {
    val draft = drafts[id] ?: return 0
    drafts.remove(id)
    drafts[newId] =
      DraftBrushEntity(newId, name, brushBytes, draft.position, draft.lastSelectedMillis)
    return 1
  }

  override suspend fun setLastSelected(id: String, lastSelectedMillis: Long) {
    val draft = drafts[id] ?: return
    drafts[id] =
      DraftBrushEntity(draft.id, draft.name, draft.brushBytes, draft.position, lastSelectedMillis)
  }

  override suspend fun deleteDraft(id: String) {
    drafts.remove(id)
  }
}
