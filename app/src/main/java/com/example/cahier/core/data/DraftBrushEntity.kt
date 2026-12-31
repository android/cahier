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

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A brush that is open in the Brush Graph editor, as it was last edited.
 *
 * A draft is not a user brush: it is not in the brush menus, and notes do not refer to it. The
 * editor keeps it so that the brush is still there when the app is opened again.
 *
 * @property id Identifies this draft.
 * @property name The name of the brush in the editor. Empty if the brush has no name yet.
 * @property brushBytes The encoded brush. It is the last state of the brush that was valid.
 * @property position Where this draft is in the order of the open brushes. The first is 0.
 * @property lastSelectedMillis When this draft was last shown in the editor, in milliseconds since
 *   the epoch. The editor opens with the draft that was shown last.
 */
@Entity(tableName = "draft_brushes")
data class DraftBrushEntity(
  @PrimaryKey val id: String,
  val name: String,
  @ColumnInfo(name = "brush_bytes", typeAffinity = ColumnInfo.BLOB) val brushBytes: ByteArray,
  val position: Int,
  @ColumnInfo(name = "last_selected") val lastSelectedMillis: Long,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (javaClass != other?.javaClass) return false

    other as DraftBrushEntity

    if (id != other.id) return false
    if (name != other.name) return false
    if (!brushBytes.contentEquals(other.brushBytes)) return false
    if (position != other.position) return false
    if (lastSelectedMillis != other.lastSelectedMillis) return false

    return true
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + name.hashCode()
    result = 31 * result + brushBytes.contentHashCode()
    result = 31 * result + position
    result = 31 * result + lastSelectedMillis.hashCode()
    return result
  }
}
