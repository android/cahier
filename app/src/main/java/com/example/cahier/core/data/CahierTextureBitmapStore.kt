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
    )

  // Synchronized, because brushes are decoded on background threads and textures are read on the
  // main thread.
  private val loadedBitmaps: MutableMap<String, Bitmap> =
    Collections.synchronizedMap(LinkedHashMap())

  private val _generation = MutableStateFlow(0)
  val generation: StateFlow<Int> = _generation.asStateFlow()

  override operator fun get(clientTextureId: String): Bitmap? {
    val id = getShortName(clientTextureId)
    // The read and the write of getOrPut need the map's lock to be one atomic step.
    return synchronized(loadedBitmaps) {
      loadedBitmaps.getOrPut(id) { textureResources[id]?.let { loadBitmap(it) } ?: return null }
    }
  }

  /** Returns all available texture IDs. */
  fun getAllIds(): Set<String> {
    // Iterating a synchronized map needs the map's lock.
    return synchronized(loadedBitmaps) { textureResources.keys + loadedBitmaps.keys }
  }

  private fun getShortName(clientTextureId: String): String =
    clientTextureId.removePrefix("ink://ink").removePrefix("/texture:")

  private fun loadBitmap(@DrawableRes drawable: Int): Bitmap {
    return BitmapFactory.decodeResource(resources, drawable)
      ?: throw IllegalStateException("Could not load bitmap for resource $drawable")
  }

  /**
   * Stores [bitmap] under [textureId], replacing any texture already stored under that ID. Does
   * nothing if an identical bitmap is already stored under [textureId].
   */
  fun loadTexture(textureId: String, bitmap: Bitmap) {
    val id = getShortName(textureId)
    // The check and the write need the map's lock to be one atomic step.
    synchronized(loadedBitmaps) {
      if (loadedBitmaps[id]?.sameAs(bitmap) == true) {
        return
      }
      loadedBitmaps[id] = bitmap
    }
    _generation.update { it + 1 }
  }

  /**
   * Creates a [BrushFamilyDecodeCallback] that stores each bitmap embedded in the decoded brush via
   * [loadTexture] and keeps the brush's texture IDs unchanged.
   */
  fun decodeCallback(): BrushFamilyDecodeCallback =
    BrushFamilyDecodeCallback { id: String, bitmap: Bitmap? ->
      if (bitmap != null) {
        loadTexture(id, bitmap)
      }
      id
    }
}
