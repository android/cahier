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

/** Helpers for the texture IDs that [CahierTextureBitmapStore] stores textures under. */
object TextureIds {
  /**
   * Reserved marker separating a texture's name from its content hash in internal texture IDs. It
   * keeps internal IDs distinguishable from client texture IDs that happen to end in hex digits.
   */
  private const val TUID_MARKER = "__CAHIER_TUID__"
  private const val HASH_HEX_LENGTH = 16
  private const val SHORT_HASH_HEX_LENGTH = 4
  private val TUID_SUFFIX_REGEX = Regex("^(.*)$TUID_MARKER([0-9a-f]{$HASH_HEX_LENGTH})$")

  /**
   * Removes a trailing `__CAHIER_TUID__<16-char-hex>` suffix from [clientTextureId] if present, or
   * returns [clientTextureId] unchanged otherwise.
   */
  fun withoutHash(clientTextureId: String): String =
    TUID_SUFFIX_REGEX.matchEntire(clientTextureId)?.groupValues?.get(1) ?: clientTextureId

  /**
   * Formats [clientTextureId] for display in the UI.
   *
   * Strips any content-hash suffix to recover the base texture name, appending `" (<first-4-hex>)"`
   * (for example, `"pencil (085f)"`) only when [allTextureIds] contains another distinct texture ID
   * with the same base name.
   */
  fun displayName(clientTextureId: String, allTextureIds: Iterable<String>): String {
    val match = TUID_SUFFIX_REGEX.matchEntire(clientTextureId) ?: return clientTextureId
    val baseName = match.groupValues[1]
    val hasCollision = allTextureIds.any { it != clientTextureId && withoutHash(it) == baseName }
    if (!hasCollision) {
      return baseName
    }
    val shortHash = match.groupValues[2].take(SHORT_HASH_HEX_LENGTH)
    return "$baseName ($shortHash)"
  }
}
