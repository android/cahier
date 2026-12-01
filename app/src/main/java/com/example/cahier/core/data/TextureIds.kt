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

import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min

/** Helpers for the texture IDs that [CahierTextureBitmapStore] stores textures under. */
object TextureIds {
  /**
   * Reserved marker separating a texture's name from its content hash in internal texture IDs. It
   * keeps internal IDs distinguishable from client texture IDs that happen to end in hex digits.
   */
  const val TUID_MARKER = "__CAHIER_TUID__"
  private const val HASH_HEX_LENGTH = 16
  private const val SHORT_HASH_HEX_LENGTH = 4

  // The name can contain any character, line breaks included.
  private val TUID_SUFFIX_REGEX =
    Regex("^(.*)$TUID_MARKER([0-9a-f]{$HASH_HEX_LENGTH})$", RegexOption.DOT_MATCHES_ALL)

  /** The most pixels that [contentHash] reads from a bitmap at a time. */
  private const val MAX_PIXELS_PER_READ = 1 shl 16

  /**
   * Computes a deterministic 16-character lowercase hex SHA-256 prefix over the dimensions and the
   * ARGB colors of the pixels of [bitmap].
   *
   * The pixels are read a few rows at a time, so that a large bitmap is never copied as a whole.
   *
   * [bitmap] must not have the [Bitmap.Config.HARDWARE] config, which does not allow its pixels to
   * be read. To hash such a bitmap, hash a software copy of it, made with [Bitmap.copy]:
   * ```
   * val readableBitmap =
   *   if (bitmap.config == Bitmap.Config.HARDWARE) {
   *     bitmap.copy(Bitmap.Config.ARGB_8888, isMutable = false)
   *   } else {
   *     bitmap
   *   }
   * val hash = TextureIds.contentHash(readableBitmap)
   * ```
   *
   * See https://developer.android.com/reference/android/graphics/Bitmap.Config#HARDWARE and
   * https://developer.android.com/reference/android/graphics/Bitmap#copy(android.graphics.Bitmap.Config,%20boolean).
   *
   * @throws IllegalStateException if [bitmap] has the `HARDWARE` config or is recycled.
   */
  fun contentHash(bitmap: Bitmap): String {
    val width = bitmap.width
    val height = bitmap.height
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(ByteBuffer.allocate(8).putInt(width).putInt(height).array())
    val rowsPerRead = max(1, MAX_PIXELS_PER_READ / width)
    val pixels = IntArray(width * rowsPerRead)
    val pixelBytes = ByteBuffer.allocate(pixels.size * Int.SIZE_BYTES)
    for (firstRow in 0 until height step rowsPerRead) {
      val rows = min(rowsPerRead, height - firstRow)
      bitmap.getPixels(pixels, /* offset= */ 0, /* stride= */ width, 0, firstRow, width, rows)
      pixelBytes.clear()
      pixelBytes.asIntBuffer().put(pixels, 0, width * rows)
      digest.update(pixelBytes.array(), 0, width * rows * Int.SIZE_BYTES)
    }
    return digest.digest().take(HASH_HEX_LENGTH / 2).joinToString("") { "%02x".format(it) }
  }

  /**
   * Returns the name that a texture is stored under for a name that the user typed: [input] without
   * leading and trailing whitespace. Returns null if no texture can have that name, which is when
   * it is blank or contains the reserved `__CAHIER_TUID__` marker.
   */
  fun nameFromUserInput(input: String): String? =
    input.trim().takeIf { it.isNotEmpty() && TUID_MARKER !in it }

  /**
   * Returns an internal texture ID embedding both [textureId] and the content hash of [bitmap],
   * formatted as `<textureId>__CAHIER_TUID__<16-char-hex-hash>`.
   *
   * [textureId] is kept as is, except that an existing `__CAHIER_TUID__<16-char-hex>` suffix is
   * replaced so that repeated calls are idempotent.
   */
  fun withHash(textureId: String, bitmap: Bitmap): String =
    "${withoutHash(textureId)}$TUID_MARKER${contentHash(bitmap)}"

  /**
   * Removes a trailing `__CAHIER_TUID__<16-char-hex>` suffix from [clientTextureId] if present, or
   * returns [clientTextureId] unchanged otherwise.
   */
  fun withoutHash(clientTextureId: String): String =
    TUID_SUFFIX_REGEX.matchEntire(clientTextureId)?.groupValues?.get(1) ?: clientTextureId

  /**
   * Returns the internal texture ID that has the content hash of [textureId] and the name
   * [newName], or null if [textureId] has no content hash.
   */
  fun withName(textureId: String, newName: String): String? {
    val match = TUID_SUFFIX_REGEX.matchEntire(textureId) ?: return null
    return "$newName$TUID_MARKER${match.groupValues[2]}"
  }

  /** Returns whether any of [allTextureIds] is a texture named [name]. */
  fun isNameInUse(name: String, allTextureIds: Iterable<String>): Boolean = allTextureIds.any {
    withoutHash(it) == name
  }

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
