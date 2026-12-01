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
   * Computes a deterministic 16-character lowercase hex SHA-256 prefix over the dimensions and
   * `ARGB_8888` pixel bytes of [bitmap].
   */
  fun contentHash(bitmap: Bitmap): String {
    val argbBitmap =
      if (bitmap.config == Bitmap.Config.ARGB_8888) {
        bitmap
      } else {
        checkNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, /* isMutable= */ false)) {
          "Could not convert ${bitmap.config} bitmap to ARGB_8888"
        }
      }
    val digest = MessageDigest.getInstance("SHA-256")
    val header = ByteBuffer.allocate(8).putInt(argbBitmap.width).putInt(argbBitmap.height)
    digest.update(header.array())
    val pixels = ByteBuffer.allocate(argbBitmap.byteCount)
    argbBitmap.copyPixelsToBuffer(pixels)
    digest.update(pixels.array())
    val hashBytes = digest.digest()
    return buildString(HASH_HEX_LENGTH) {
      for (i in 0 until HASH_HEX_LENGTH / 2) {
        append("%02x".format(hashBytes[i]))
      }
    }
  }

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
   * Reverses [withHash] by removing a trailing `__CAHIER_TUID__<16-char-hex>` suffix if present, or
   * returning [clientTextureId] unchanged otherwise.
   */
  fun withoutHash(clientTextureId: String): String =
    TUID_SUFFIX_REGEX.matchEntire(clientTextureId)?.groupValues?.get(1) ?: clientTextureId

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
