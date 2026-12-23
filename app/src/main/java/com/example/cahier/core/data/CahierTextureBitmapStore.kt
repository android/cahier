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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.ink.brush.TextureBitmapStore
import androidx.ink.storage.BrushFamilyDecodeCallback
import com.example.cahier.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Singleton
class CahierTextureBitmapStore @Inject constructor(@ApplicationContext context: Context) :
  TextureBitmapStore {
  private val resources = context.resources

  private val textureResources: Map<String, Int> =
    mapOf(
      "music-clef-g" to R.drawable.music_clef_g,
      "music-note-sixteenth" to R.drawable.music_note_sixteenth,
      "pencil" to R.drawable.pencil,
      "emoji-heart" to R.drawable.emoji_heart,
      "emoji-star" to R.drawable.emoji_star,
      "emoji-poop" to R.drawable.emoji_poop,
      "fire" to R.drawable.fire,
      "flame" to R.drawable.flame,
    )

  // Synchronized, because brushes are decoded on background threads and textures are read on the
  // main thread.
  private val loadedBitmaps: MutableMap<String, Bitmap> =
    Collections.synchronizedMap(LinkedHashMap())

  private val _generation = MutableStateFlow(0)
  val generation: StateFlow<Int> = _generation.asStateFlow()

  /**
   * The texture ID of each pre-installed texture, by its name.
   *
   * A pre-installed texture is stored like any other texture. This map exists because code that
   * builds a brush with one, such as an emoji highlighter, has only its name: the ID has a content
   * hash, and the name alone does not identify the texture when an imported texture has it too.
   */
  // TODO(b/594394953): Build the stock brushes in BrushRegistry only, so that this lookup has one
  // caller and not one for each place that builds an emoji highlighter.
  private val builtInIds: Map<String, String> = textureResources.mapValues { (name, drawable) ->
    loadTexture(name, loadBitmap(drawable))
  }

  override operator fun get(clientTextureId: String): Bitmap? = loadedBitmaps[clientTextureId]

  override fun getEncodedTextureId(clientTextureId: String): String =
    TextureIds.withoutHash(clientTextureId)

  /** Returns the stored texture ID for a pre-installed texture resource (e.g., `"emoji-heart"`). */
  fun builtInTextureId(baseName: String): String =
    requireNotNull(builtInIds[baseName]) { "Unknown built-in texture: $baseName" }

  /** Returns all available texture IDs in insertion order. */
  fun getAllIds(): Set<String> {
    // Iterating a synchronized map needs the map's lock.
    return synchronized(loadedBitmaps) { LinkedHashSet(loadedBitmaps.keys) }
  }

  private fun loadBitmap(@DrawableRes drawable: Int): Bitmap {
    val options = BitmapFactory.Options().apply { inScaled = false }
    return BitmapFactory.decodeResource(resources, drawable, options)
      ?: throw IllegalStateException("Could not load bitmap for resource $drawable")
  }

  /**
   * Stores [bitmap] in the texture store and returns the client texture ID to reference it by.
   *
   * Internally, the returned ID embeds a content hash of [bitmap] so distinct textures with the
   * same base name coexist without overwriting one another, while identical `(name, pixels)` pairs
   * deduplicate to the same entry.
   */
  fun loadTexture(textureId: String, bitmap: Bitmap): String {
    val id = TextureIds.withHash(textureId, bitmap)
    storeIfAbsent(id, bitmap)
    return id
  }

  /**
   * Stores the bitmap of the texture [textureId] under the name [newName] too, and returns the
   * texture ID to reference it by, or null if no texture is stored under [textureId]. The bitmap
   * itself is shared, not copied.
   */
  fun copyTexture(textureId: String, newName: String): String? {
    val bitmap = loadedBitmaps[textureId] ?: return null
    // The bitmap is the same, so the copy has the same content hash.
    val id = TextureIds.withName(textureId, newName) ?: return null
    storeIfAbsent(id, bitmap)
    return id
  }

  private fun storeIfAbsent(id: String, bitmap: Bitmap) {
    val added = loadedBitmaps.putIfAbsent(id, bitmap) == null
    if (added) {
      _generation.update { it + 1 }
    }
  }

  /**
   * A [BrushFamilyDecodeCallback] that loads embedded bitmaps via [loadTexture] and resolves
   * bitmapless texture references against existing entries in this store.
   *
   * If multiple stored textures share the requested base name, the callback chooses the built-in
   * one, or else the one that was added last.
   */
  val decodeCallback = BrushFamilyDecodeCallback { id: String, bitmap: Bitmap? ->
    if (bitmap != null) {
      loadTexture(id, bitmap)
    } else {
      resolveExistingTextureId(id)
    }
  }

  private fun resolveExistingTextureId(rawId: String): String {
    val matches: List<String> =
      synchronized(loadedBitmaps) {
        if (rawId in loadedBitmaps) {
          return rawId
        }
        loadedBitmaps.keys.filter { TextureIds.withoutHash(it) == rawId }
      }
    return when (matches.size) {
      0 -> rawId
      1 -> matches.single()
      // Prefer the built-in texture, then the texture that was added last.
      else -> builtInIds[rawId]?.takeIf { it in matches } ?: matches.last()
    }
  }
}
