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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrushRegistryTest {

  @get:Rule val expect = Expect.create()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val customBrushDao = FakeCustomBrushDao()
  private val textureStore = CahierTextureBitmapStore(context)
  private val testScope = TestScope()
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
    // Brushes must be decoded on the IO dispatcher and not on the thread that collects the flow.
    // To see where they are decoded, this registry gets an IO dispatcher with its own scheduler:
    // a task on that dispatcher runs only when this test runs that scheduler.
    val ioDispatcher = StandardTestDispatcher(TestCoroutineScheduler())
    val registryWithIoDispatcher =
      BrushRegistry(context, customBrushDao, textureStore, ioDispatcher)
    val emittedBrushes = mutableListOf<List<CustomBrush>>()
    // The collector has its own scope, because the scope of runTest does not accept a dispatcher
    // with another scheduler. Its dispatcher is unconfined, so it runs without being scheduled.
    val collectorScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
    val collectJob = collectorScope.launch {
      registryWithIoDispatcher.customBrushes.collect { emittedBrushes += it }
    }

    // The IO dispatcher has not run. Nothing was emitted, so the brushes were not decoded on the
    // dispatcher of the collector.
    assertThat(emittedBrushes).isEmpty()

    // Run the IO dispatcher. Now the brushes are there, so they were decoded on it.
    ioDispatcher.scheduler.advanceUntilIdle()
    assertThat(emittedBrushes.single().first().id).isEqualTo("Calligraphy")
    collectJob.cancel()
  }

  @Test
  fun getPresets_hasEveryPresetWithItsId() {
    assertThat(brushRegistry.getPresets().map { it.id })
      .containsExactly(
        "Calligraphy",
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
  fun getPresets_calledTwice_reusesDecodedBrushes() {
    val firstBrushFamily = brushRegistry.getPresets().first().brushFamily

    val secondBrushFamily = brushRegistry.getPresets().first().brushFamily

    assertThat(secondBrushFamily).isSameInstanceAs(firstBrushFamily)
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
    // As in customBrushes_decodesBrushesOnIoDispatcher: the registry gets an IO dispatcher that
    // runs only when this test runs its scheduler, and the caller gets its own unconfined scope.
    customBrushDao.saveCustomBrush(userBrush(StockBrushes.dashedLine()))
    val ioDispatcher = StandardTestDispatcher(TestCoroutineScheduler())
    val registryWithIoDispatcher =
      BrushRegistry(context, customBrushDao, textureStore, ioDispatcher)
    val callerScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
    val userBrush = callerScope.async { registryWithIoDispatcher.getUserBrush(USER_BRUSH_ID) }

    // The IO dispatcher has not run. The call has not returned, so the brush was not decoded on
    // the dispatcher of the caller.
    assertThat(userBrush.isCompleted).isFalse()

    // Run the IO dispatcher. Now the call returns the brush, so it was decoded there.
    ioDispatcher.scheduler.advanceUntilIdle()
    assertThat(userBrush.await()?.id).isEqualTo(USER_BRUSH_ID)
  }

  @Test
  fun customBrushes_userBrushHasEmbeddedTexture_addsTextureToTextureStore() = testScope.runTest {
    // The texture is in another store, so only decoding the brush can add it to textureStore.
    val storeWithTexture = CahierTextureBitmapStore(context)
    storeWithTexture.loadTexture(TEXTURE_ID, Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
    customBrushDao.saveCustomBrush(
      userBrush(StockBrushes.emojiHighlighter(TEXTURE_ID), storeWithTexture)
    )

    brushRegistry.customBrushes.first()

    assertThat(textureStore[TEXTURE_ID]).isNotNull()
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
    private const val TEXTURE_ID = "test-texture"
  }
}
