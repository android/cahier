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
import androidx.ink.storage.BrushFamilyDecodeCallback
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import com.example.cahier.R
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class CahierTextureBitmapStoreTest {

  private val store = CahierTextureBitmapStore(ApplicationProvider.getApplicationContext<Context>())

  private fun solidBitmap(color: Int): Bitmap =
    Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

  @Test
  fun builtInTextures_areAllLoadedAndRetrievable() {
    val allIds = store.getAllIds()
    assertThat(allIds).hasSize(8)
    for (baseName in
      listOf(
        "music-clef-g",
        "music-note-sixteenth",
        "pencil",
        "emoji-heart",
        "emoji-star",
        "emoji-poop",
        "fire",
        "flame",
      )) {
      val id = store.builtInTextureId(baseName)
      assertThat(allIds).contains(id)
      assertThat(store[id]).isNotNull()
      assertThat(TextureIds.withoutHash(id)).isEqualTo(baseName)
      assertThat(id).isNotEqualTo(baseName)
    }
  }

  @Test
  fun loadTexture_distinctBitmapsWithSameName_storesBothUnderDistinctIds() {
    val red = solidBitmap(Color.RED)
    val blue = solidBitmap(Color.BLUE)

    val redId = store.loadTexture("custom", red)
    val blueId = store.loadTexture("custom", blue)

    assertThat(blueId).isNotEqualTo(redId)
    assertThat(store[redId]?.sameAs(red)).isTrue()
    assertThat(store[blueId]?.sameAs(blue)).isTrue()
  }

  @Test
  fun loadTexture_identicalBitmapWithSameName_returnsExistingId() {
    val redId = store.loadTexture("custom", solidBitmap(Color.RED))

    val redCopyId = store.loadTexture("custom", solidBitmap(Color.RED))

    assertThat(redCopyId).isEqualTo(redId)
  }

  @Test
  fun loadTexture_newTexture_incrementsGeneration() {
    val generationBefore = store.generation.value

    store.loadTexture("custom", solidBitmap(Color.RED))

    assertThat(store.generation.value).isEqualTo(generationBefore + 1)
  }

  @Test
  fun loadTexture_existingTexture_leavesGenerationUnchanged() {
    store.loadTexture("custom", solidBitmap(Color.RED))
    val generationBefore = store.generation.value

    store.loadTexture("custom", solidBitmap(Color.RED))

    assertThat(store.generation.value).isEqualTo(generationBefore)
  }

  @Test
  fun copyTexture_storedTexture_storesSameBitmapUnderNewName() {
    val redId = store.loadTexture("custom", solidBitmap(Color.RED))

    val copyId = assertNotNull(store.copyTexture(redId, "custom-copy"))

    assertThat(TextureIds.withoutHash(copyId)).isEqualTo("custom-copy")
    assertThat(store[copyId]).isSameInstanceAs(store[redId])
    assertThat(store.getAllIds()).containsAtLeast(redId, copyId)
  }

  @Test
  fun copyTexture_storedTexture_returnsIdOfThatBitmapUnderNewName() {
    val redId = store.loadTexture("custom", solidBitmap(Color.RED))

    val copyId = store.copyTexture(redId, "custom-copy")

    assertThat(copyId).isEqualTo(store.loadTexture("custom-copy", solidBitmap(Color.RED)))
  }

  @Test
  fun copyTexture_newCopy_incrementsGeneration() {
    val redId = store.loadTexture("custom", solidBitmap(Color.RED))
    val generationBefore = store.generation.value

    store.copyTexture(redId, "custom-copy")

    assertThat(store.generation.value).isEqualTo(generationBefore + 1)
  }

  @Test
  fun copyTexture_copyAlreadyStored_leavesGenerationUnchanged() {
    val redId = store.loadTexture("custom", solidBitmap(Color.RED))
    store.copyTexture(redId, "custom-copy")
    val generationBefore = store.generation.value

    store.copyTexture(redId, "custom-copy")

    assertThat(store.generation.value).isEqualTo(generationBefore)
  }

  @Test
  fun copyTexture_noTextureWithThatId_returnsNullAndLeavesGenerationUnchanged() {
    val generationBefore = store.generation.value

    val copyId = store.copyTexture("unknown__CAHIER_TUID__0123456789abcdef", "custom-copy")

    assertThat(copyId).isNull()
    assertThat(store.generation.value).isEqualTo(generationBefore)
  }

  @Test
  fun getEncodedTextureId_loadedTexture_returnsNameWithoutHash() {
    val id = store.loadTexture("custom", solidBitmap(Color.RED))

    assertThat(store.getEncodedTextureId(id)).isEqualTo("custom")
  }

  @Test
  fun decodeCallback_withoutBitmap_storedId_returnsIdUnchanged() {
    val callback = store.decodeCallback
    val pencilId = store.builtInTextureId("pencil")

    val resolvedId = callback.onDecodeTexture(pencilId, null)

    assertThat(resolvedId).isEqualTo(pencilId)
  }

  @Test
  fun decodeCallback_withoutBitmap_noMatch_returnsIdUnchanged() {
    val callback = store.decodeCallback

    val resolvedId = callback.onDecodeTexture("unknown-texture", null)

    assertThat(resolvedId).isEqualTo("unknown-texture")
  }

  @Test
  fun decodeCallback_withoutBitmap_singleMatch_resolvesToMatch() {
    val callback = store.decodeCallback

    val resolvedId = callback.onDecodeTexture("emoji-heart", null)

    assertThat(resolvedId).isEqualTo(store.builtInTextureId("emoji-heart"))
  }

  @Test
  fun decodeCallback_withoutBitmap_multipleMatchesIncludingBuiltIn_resolvesToBuiltIn() {
    val callback = store.decodeCallback
    store.loadTexture("pencil", solidBitmap(Color.MAGENTA))

    val resolvedId = callback.onDecodeTexture("pencil", null)

    assertThat(resolvedId).isEqualTo(store.builtInTextureId("pencil"))
  }

  @Test
  fun decodeCallback_withoutBitmap_multipleMatchesWithoutBuiltIn_resolvesToLastAdded() {
    val callback = store.decodeCallback
    store.loadTexture("grain", solidBitmap(Color.CYAN))
    val newerGrainId = store.loadTexture("grain", solidBitmap(Color.YELLOW))

    val resolvedId = callback.onDecodeTexture("grain", null)

    assertThat(resolvedId).isEqualTo(newerGrainId)
  }

  @Test
  fun encode_storedTexture_writesTextureNameWithoutHash() {
    val pencilId = store.loadTexture("pencil", solidBitmap(Color.RED))
    val brushFamily =
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(TilingTexture(clientTextureId = pencilId, sizeX = 1f, sizeY = 4f))
          )
      )

    val encoded = ByteArrayOutputStream().also { brushFamily.encode(it, store) }.toByteArray()

    val encodedTextureIds = mutableListOf<String>()
    ByteArrayInputStream(encoded).use {
      val unused =
        BrushFamily.decode(
          it,
          maxVersion = Version.DEVELOPMENT,
          getClientTextureId =
            BrushFamilyDecodeCallback { id, _ ->
              encodedTextureIds.add(id)
              id
            },
        )
    }
    assertThat(encodedTextureIds).containsExactly("pencil")
  }

  @Test
  fun decodeCallback_sameTextureNameWithDifferentPixels_keepsEveryTexture() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val aliceStore = CahierTextureBitmapStore(context)
    val aliceBrushFamily =
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(
                TilingTexture(
                  clientTextureId = aliceStore.loadTexture("pencil", solidBitmap(Color.RED)),
                  sizeX = 1f,
                  sizeY = 4f,
                )
              )
          )
      )
    val aliceEncoded =
      ByteArrayOutputStream().also { aliceBrushFamily.encode(it, aliceStore) }.toByteArray()
    val bobStore = CahierTextureBitmapStore(context)
    val bobBrushFamily =
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(
                TilingTexture(
                  clientTextureId = bobStore.loadTexture("pencil", solidBitmap(Color.BLUE)),
                  sizeX = 1f,
                  sizeY = 4f,
                )
              )
          )
      )
    val bobEncoded =
      ByteArrayOutputStream().also { bobBrushFamily.encode(it, bobStore) }.toByteArray()

    val decodedAlice =
      ByteArrayInputStream(aliceEncoded).use {
        BrushFamily.decode(it, Version.DEVELOPMENT, store.decodeCallback)
      }
    val decodedBob =
      ByteArrayInputStream(bobEncoded).use {
        BrushFamily.decode(it, Version.DEVELOPMENT, store.decodeCallback)
      }

    assertThat(decodedBob).isNotEqualTo(decodedAlice)
    // The built-in pencil, Alice's pencil, and Bob's pencil.
    assertThat(store.getAllIds().count { TextureIds.withoutHash(it) == "pencil" }).isEqualTo(3)
  }

  @Test
  fun encodeAndDecode_decodedBrushFamily_returnsEqualBrushFamilyWithoutAddingTextures() {
    val senderStore = CahierTextureBitmapStore(ApplicationProvider.getApplicationContext<Context>())
    val sentBrushFamily =
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(
                TilingTexture(
                  clientTextureId =
                    senderStore.loadTexture("pencil", solidBitmap(Color.argb(128, 255, 0, 0))),
                  sizeX = 1f,
                  sizeY = 4f,
                )
              )
          )
      )
    val sent =
      ByteArrayOutputStream().also { sentBrushFamily.encode(it, senderStore) }.toByteArray()
    val decoded =
      ByteArrayInputStream(sent).use {
        BrushFamily.decode(it, Version.DEVELOPMENT, store.decodeCallback)
      }
    val textureIdsBefore = store.getAllIds()

    val reencoded = ByteArrayOutputStream().also { decoded.encode(it, store) }.toByteArray()
    val redecoded =
      ByteArrayInputStream(reencoded).use {
        BrushFamily.decode(it, Version.DEVELOPMENT, store.decodeCallback)
      }

    assertThat(redecoded).isEqualTo(decoded)
    assertThat(store.getAllIds()).isEqualTo(textureIdsBefore)
  }

  @Test
  @Config(qualifiers = "xxhdpi")
  fun decodeCallback_bundledBrushesOnHighDensityDevice_reuseBuiltInTextures() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertThat(context.resources.configuration.densityDpi).isEqualTo(480)
    val highDensityStore = CahierTextureBitmapStore(context)
    val builtInIds = highDensityStore.getAllIds()
    val resolvedTextureIds = mutableSetOf<String>()
    val recordingCallback = BrushFamilyDecodeCallback { id, bitmap ->
      highDensityStore.decodeCallback.onDecodeTexture(id, bitmap).also {
        resolvedTextureIds.add(it)
      }
    }

    for (brushResource in listOf(R.raw.music, R.raw.shading_pencil, R.raw.fire)) {
      context.resources.openRawResource(brushResource).use {
        BrushFamily.decode(it, Version.DEVELOPMENT, recordingCallback)
      }
    }

    assertThat(resolvedTextureIds).isNotEmpty()
    assertThat(builtInIds).containsAtLeastElementsIn(resolvedTextureIds)
    assertThat(highDensityStore.getAllIds()).isEqualTo(builtInIds)
  }
}
