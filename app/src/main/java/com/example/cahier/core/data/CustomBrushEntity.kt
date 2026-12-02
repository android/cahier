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

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A brush that the user saved.
 *
 * @property name The name that the user sees. It can change.
 * @property id Identifies this brush for as long as it exists. Notes refer to a brush by this ID. A
 *   brush that was saved before database version 10 keeps the name it had then as its ID.
 * @property lastModifiedMillis When this brush was last saved, in milliseconds since the epoch.
 */
@Suppress("KotlinArray") // Room stores a BLOB column as a ByteArray.
@Entity(tableName = "custom_brushes")
data class CustomBrushEntity(
  val name: String,
  @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val brushBytes: ByteArray,
  // TODO(b/514378862): Give new brushes a generated ID instead of defaulting to the name.
  @PrimaryKey val id: String = name,
  @ColumnInfo(name = "last_modified") val lastModifiedMillis: Long = System.currentTimeMillis(),
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (javaClass != other?.javaClass) return false

    other as CustomBrushEntity

    if (name != other.name) return false
    if (!brushBytes.contentEquals(other.brushBytes)) return false
    if (id != other.id) return false
    if (lastModifiedMillis != other.lastModifiedMillis) return false

    return true
  }

  override fun hashCode(): Int {
    var result = name.hashCode()
    result = 31 * result + brushBytes.contentHashCode()
    result = 31 * result + id.hashCode()
    result = 31 * result + lastModifiedMillis.hashCode()
    return result
  }
}
