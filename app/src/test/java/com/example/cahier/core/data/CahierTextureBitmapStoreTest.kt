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
import android.graphics.Color
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.Version
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class CahierTextureBitmapStoreTest {

  private val store = CahierTextureBitmapStore(ApplicationProvider.getApplicationContext<Context>())

  private fun solidBitmap(color: Int): Bitmap =
    Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

  @Test
  fun loadTexture_newTexture_incrementsGeneration() {
    val generationBefore = store.generation.value

    store.loadTexture("custom", solidBitmap(Color.RED))

    assertThat(store.generation.value).isEqualTo(generationBefore + 1)
  }

  @Test
  fun loadTexture_identicalBitmapWithSameId_leavesGenerationUnchanged() {
    store.loadTexture("custom", solidBitmap(Color.RED))
    val generationBefore = store.generation.value

    store.loadTexture("custom", solidBitmap(Color.RED))

    assertThat(store.generation.value).isEqualTo(generationBefore)
  }

  @Test
  fun loadTexture_differentBitmapWithSameId_replacesTextureAndIncrementsGeneration() {
    store.loadTexture("custom", solidBitmap(Color.RED))
    val generationBefore = store.generation.value
    val blue = solidBitmap(Color.BLUE)

    store.loadTexture("custom", blue)

    assertThat(assertNotNull(store["custom"]).sameAs(blue)).isTrue()
    assertThat(store.generation.value).isEqualTo(generationBefore + 1)
  }

  @Test
  fun decodeCallback_textureWithBitmap_storesBitmapAndReturnsSameId() {
    val red = solidBitmap(Color.RED)

    val returnedId = store.decodeCallback().onDecodeTexture("custom", red)

    assertThat(returnedId).isEqualTo("custom")
    assertThat(assertNotNull(store["custom"]).sameAs(red)).isTrue()
  }

  @Test
  fun decodeCallback_textureWithoutBitmap_returnsSameIdAndStoresNothing() {
    val returnedId = store.decodeCallback().onDecodeTexture("custom", null)

    assertThat(returnedId).isEqualTo("custom")
    assertThat(store["custom"]).isNull()
  }

  @Test
  fun decodeCallback_brushWithEmbeddedBitmap_storesBitmapUnderItsTextureId() {
    val senderStore = CahierTextureBitmapStore(ApplicationProvider.getApplicationContext<Context>())
    val red = solidBitmap(Color.RED)
    senderStore.loadTexture("custom", red)
    val brushFamily =
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(TilingTexture(clientTextureId = "custom", sizeX = 1f, sizeY = 4f))
          )
      )
    val encoded = ByteArrayOutputStream().also { brushFamily.encode(it, senderStore) }.toByteArray()

    val decoded =
      ByteArrayInputStream(encoded).use {
        BrushFamily.decode(it, Version.DEVELOPMENT, store.decodeCallback())
      }

    assertThat(decoded).isEqualTo(brushFamily)
    assertThat(assertNotNull(store["custom"]).sameAs(red)).isTrue()
  }
}
