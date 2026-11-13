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

/**
 * Details reported when decoding a texture layer without an embedded bitmap required choosing among
 * multiple stored textures that share [requestedShortName].
 */
data class AmbiguousTextureResolution(
  val requestedShortName: String,
  val chosenTextureId: String,
  val usedDefaultTexture: Boolean,
)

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
    )

  // Synchronized, because brushes are decoded on background threads and textures are read on the
  // main thread.
  private val loadedBitmaps: MutableMap<String, Bitmap> =
    Collections.synchronizedMap(LinkedHashMap())

  private val _generation = MutableStateFlow(0)
  val generation: StateFlow<Int> = _generation.asStateFlow()

  private val builtInIds: Map<String, String>

  init {
    val ids = LinkedHashMap<String, String>()
    for ((baseName, drawable) in textureResources) {
      val bitmap = loadBitmap(drawable)
      val id = TextureIds.withHash(baseName, bitmap)
      loadedBitmaps[id] = bitmap
      ids[baseName] = id
    }
    builtInIds = ids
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
    val added = loadedBitmaps.putIfAbsent(id, bitmap) == null
    if (added) {
      _generation.update { it + 1 }
    }
    return id
  }

  /**
   * Creates a [BrushFamilyDecodeCallback] that loads embedded bitmaps via [loadTexture] and
   * resolves bitmapless texture references against existing entries in this store, invoking
   * [onAmbiguousTexture] if multiple stored textures share the requested base name.
   */
  fun decodeCallback(
    onAmbiguousTexture: ((AmbiguousTextureResolution) -> Unit)? = null
  ): BrushFamilyDecodeCallback = BrushFamilyDecodeCallback { id: String, bitmap: Bitmap? ->
    if (bitmap != null) {
      loadTexture(id, bitmap)
    } else {
      resolveExistingTextureId(id, onAmbiguousTexture)
    }
  }

  private fun resolveExistingTextureId(
    rawId: String,
    onAmbiguousTexture: ((AmbiguousTextureResolution) -> Unit)?,
  ): String {
    val matches: List<String> =
      synchronized(loadedBitmaps) {
        if (loadedBitmaps.containsKey(rawId)) {
          return rawId
        }
        loadedBitmaps.keys.filter { TextureIds.withoutHash(it) == rawId }
      }
    return when (matches.size) {
      0 -> rawId
      1 -> matches.single()
      else -> {
        val defaultId = builtInIds[rawId]?.takeIf { it in matches }
        val chosen = defaultId ?: matches.last()
        onAmbiguousTexture?.invoke(
          AmbiguousTextureResolution(
            requestedShortName = rawId,
            chosenTextureId = chosen,
            usedDefaultTexture = defaultId != null,
          )
        )
        chosen
      }
    }
  }
}
