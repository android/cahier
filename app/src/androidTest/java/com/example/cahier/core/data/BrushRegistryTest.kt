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
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.google.common.truth.Expect
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class BrushRegistryTest {

  @get:Rule val expect = Expect.create()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val customBrushDao = FakeCustomBrushDao()
  private val textureStore = CahierTextureBitmapStore(context)
  private val testScope = TestScope()

  // The IO dispatcher of this registry only queues its tasks. The test scheduler runs them.
  private val brushRegistry =
    BrushRegistry(
      context,
      customBrushDao,
      textureStore,
      ioDispatcher = StandardTestDispatcher(testScope.testScheduler),
    )

  @Test
  fun customBrushes_emitsPresetsFollowedByUserBrushes() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))

    val customBrushes = brushRegistry.customBrushes.first()

    expect.that(customBrushes.first().id).isEqualTo("Calligraphy")
    val userBrush = customBrushes.last()
    expect.that(userBrush.id).isEqualTo(USER_BRUSH_ID)
    expect.that(userBrush.name).isEqualTo(USER_BRUSH_NAME)
    expect.that(userBrush.brushFamily).isEqualTo(StockBrushes.dashedLine())
    expect.that(userBrush.isRemovable).isTrue()
  }

  @Test
  fun customBrushes_userBrushIsUnchanged_reusesDecodedBrush() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))
    val firstBrushFamily = brushRegistry.customBrushes.first().last().brushFamily

    val secondBrushFamily = brushRegistry.customBrushes.first().last().brushFamily

    assertThat(secondBrushFamily).isSameInstanceAs(firstBrushFamily)
  }

  @Test
  fun customBrushes_userBrushIsChanged_decodesItAgain() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))
    brushRegistry.customBrushes.first()
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.highlighter()))

    val customBrushes = brushRegistry.customBrushes.first()

    assertThat(customBrushes.last().brushFamily).isEqualTo(StockBrushes.highlighter())
  }

  @Test
  fun customBrushes_userBrushIsDeletedAndSavedAgain_decodesItAgain() = testScope.runTest {
    // The registry does not keep the decoded brush of a deleted row. That shows only when the same
    // row is saved again.
    val userBrush = userBrush(StockBrushes.dashedLine())
    customBrushDao.saveCustomBrush(userBrush)
    val firstBrushFamily = brushRegistry.customBrushes.first().last().brushFamily
    customBrushDao.deleteCustomBrush(USER_BRUSH_ID)
    brushRegistry.customBrushes.first()
    customBrushDao.saveCustomBrush(userBrush)

    val secondBrushFamily = brushRegistry.customBrushes.first().last().brushFamily

    assertThat(secondBrushFamily).isNotSameInstanceAs(firstBrushFamily)
  }

  @Test
  fun customBrushes_userBrushCannotBeDecoded_leavesItOut() = testScope.runTest {
    customBrushDao.saveCustomBrush(
      CustomBrushEntity(
        name = USER_BRUSH_NAME,
        brushBytes = byteArrayOf(1, 2, 3),
        id = USER_BRUSH_ID,
      )
    )

    val customBrushes = brushRegistry.customBrushes.first()

    assertThat(customBrushes.map { it.id }).doesNotContain(USER_BRUSH_ID)
  }

  @Test
  fun customBrushes_decodesBrushesOnIoDispatcher() = testScope.runTest {
    // Brushes must be decoded on the IO dispatcher and not on the dispatcher of the collector.
    // To see where they are decoded, the two dispatchers differ: the collector has an unconfined
    // dispatcher, which runs code at once. The IO dispatcher of the registry only queues its tasks;
    // they run when this test calls runCurrent().
    val emittedBrushes = mutableListOf<List<CustomBrush>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      brushRegistry.customBrushes.collect { emittedBrushes += it }
    }

    // The collector has run as far as it can. Nothing was emitted, so the brushes were not decoded
    // on the dispatcher of the collector.
    assertThat(emittedBrushes).isEmpty()

    // Run the tasks of the IO dispatcher. Now the brushes are there, so they were decoded on it.
    runCurrent()
    assertThat(emittedBrushes.single().first().id).isEqualTo("Calligraphy")
  }

  @Test
  fun userBrushes_emitsUserBrushesWithoutPresets() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))

    val userBrushes = brushRegistry.userBrushes.first()

    assertThat(userBrushes.map { it.id }).containsExactly(USER_BRUSH_ID)
  }

  @Test
  fun userBrushes_userBrushHasLastModifiedOfItsRow() = testScope.runTest {
    customBrushDao.saveCustomBrush(
      userBrush(StockBrushes.dashedLine()).copy(lastModifiedMillis = 1234L)
    )

    val userBrushes = brushRegistry.userBrushes.first()

    assertThat(userBrushes.single().lastModified).isEqualTo(Instant.fromEpochMilliseconds(1234L))
  }

  @Test
  fun userBrushes_decodesBrushesOnIoDispatcher() = testScope.runTest {
    // As in customBrushes_decodesBrushesOnIoDispatcher: the collector runs at once, and the IO
    // dispatcher only queues its tasks.
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))
    val emittedBrushes = mutableListOf<List<CustomBrush>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      brushRegistry.userBrushes.collect { emittedBrushes += it }
    }

    // The collector has run as far as it can. Nothing was emitted, so the brushes were not decoded
    // on the dispatcher of the collector.
    assertThat(emittedBrushes).isEmpty()

    // Run the tasks of the IO dispatcher. Now the brushes are there, so they were decoded on it.
    runCurrent()
    assertThat(emittedBrushes.single().single().id).isEqualTo(USER_BRUSH_ID)
  }

  @Test
  fun getPresets_presetsHaveNoLastModified() = testScope.runTest {
    assertThat(brushRegistry.getPresets().mapNotNull { it.lastModified }).isEmpty()
  }

  @Test
  fun getPresets_hasEveryPresetWithItsId() = testScope.runTest {
    assertThat(brushRegistry.getPresets().map { it.id })
      .containsExactly(
        "Calligraphy",
        "Fire",
        "Flag Banner",
        "Graffiti",
        "Groovy",
        "Holiday Lights",
        "Jelly Wobble",
        "Lace",
        "Music",
        "Pressure Wave",
        "Shading Pencil",
        "Shadow",
        "Twisted Yarn",
        "Wet Paint",
      )
      .inOrder()
  }

  @Test
  fun getPresets_calledTwice_reusesDecodedBrushes() = testScope.runTest {
    val firstBrushFamily = brushRegistry.getPresets().first().brushFamily

    val secondBrushFamily = brushRegistry.getPresets().first().brushFamily

    assertThat(secondBrushFamily).isSameInstanceAs(firstBrushFamily)
  }

  @Test
  fun getPresets_decodesPresetsOnIoDispatcher() = testScope.runTest {
    // As in customBrushes_decodesBrushesOnIoDispatcher: the caller runs at once, and the IO
    // dispatcher only queues its tasks.
    val presets =
      backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) { brushRegistry.getPresets() }

    // The caller has run as far as it can. The call has not returned, so the presets were not
    // decoded on the dispatcher of the caller.
    assertThat(presets.isCompleted).isFalse()

    // Run the tasks of the IO dispatcher. Now the call returns the presets, so they were decoded
    // on it.
    runCurrent()
    assertThat(presets.await().first().id).isEqualTo("Calligraphy")
  }

  @Test
  fun getUserBrush_returnsUserBrushWithThatId() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.marker()).copy(id = "other-id"))
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))

    val userBrush = brushRegistry.getUserBrush(USER_BRUSH_ID)

    assertThat(userBrush?.brushFamily).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun getUserBrush_userBrushWasDecodedBefore_reusesDecodedBrush() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))
    val firstBrushFamily = brushRegistry.customBrushes.first().last().brushFamily

    val userBrush = brushRegistry.getUserBrush(USER_BRUSH_ID)

    assertThat(userBrush?.brushFamily).isSameInstanceAs(firstBrushFamily)
  }

  @Test
  fun getUserBrush_userBrushHasIdOfPreset_returnsUserBrush() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()).copy(id = "Calligraphy"))

    val userBrush = brushRegistry.getUserBrush("Calligraphy")

    assertThat(userBrush?.brushFamily).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun getUserBrush_noUserBrushWithThatId_returnsNull() = testScope.runTest {
    assertThat(brushRegistry.getUserBrush(USER_BRUSH_ID)).isNull()
  }

  @Test
  fun getUserBrush_decodesBrushOnIoDispatcher() = testScope.runTest {
    // As in customBrushes_decodesBrushesOnIoDispatcher: the caller runs at once, and the IO
    // dispatcher only queues its tasks.
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))
    val userBrush =
      backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) {
        brushRegistry.getUserBrush(USER_BRUSH_ID)
      }

    // The caller has run as far as it can. The call has not returned, so the brush was not decoded
    // on the dispatcher of the caller.
    assertThat(userBrush.isCompleted).isFalse()

    // Run the tasks of the IO dispatcher. Now the call returns the brush, so it was decoded on it.
    runCurrent()
    assertThat(userBrush.await()?.id).isEqualTo(USER_BRUSH_ID)
  }

  @Test
  fun customBrushes_userBrushHasEmbeddedTexture_addsTextureToTextureStore() = testScope.runTest {
    // The texture is in another store, so only decoding the brush can add it to textureStore.
    val storeWithTexture = CahierTextureBitmapStore(context)
    val textureId =
      storeWithTexture.loadTexture(TEXTURE_NAME, Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
    customBrushDao.saveCustomBrush(
      userBrush(StockBrushes.emojiHighlighter(textureId), storeWithTexture)
    )

    brushRegistry.customBrushes.first()

    assertThat(textureStore.getAllIds().map(TextureIds::withoutHash)).contains(TEXTURE_NAME)
  }

  /** Returns a user brush with the content of [brushFamily], encoded with [textureStore]. */
  private fun userBrush(
    brushFamily: BrushFamily,
    textureStore: CahierTextureBitmapStore = this.textureStore,
  ): CustomBrushEntity {
    val stream = ByteArrayOutputStream()
    brushFamily.encode(stream, textureStore)
    return CustomBrushEntity(
      name = USER_BRUSH_NAME,
      brushBytes = stream.toByteArray(),
      id = USER_BRUSH_ID,
    )
  }

  companion object {
    private const val USER_BRUSH_ID = "user-brush-id"
    private const val USER_BRUSH_NAME = "User brush"
    private const val TEXTURE_NAME = "test-texture"
  }
}
