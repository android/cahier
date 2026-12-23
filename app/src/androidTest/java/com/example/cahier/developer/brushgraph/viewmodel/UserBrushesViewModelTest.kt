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

package com.example.cahier.developer.brushgraph.viewmodel

import android.content.Context
import android.net.Uri
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.Version
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import com.example.cahier.core.data.BrushRegistry
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrushEntity
import com.example.cahier.core.data.FakeDraftBrushDao
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.example.cahier.developer.brushgraph.data.BrushFamilyConverter
import com.example.cahier.developer.brushgraph.data.DefaultBrushGraphRepository
import com.google.common.truth.Expect
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserBrushesViewModelTest {

  @get:Rule val expect: Expect = Expect.create()

  @get:Rule val temporaryFolder = TemporaryFolder()

  private val testDispatcher = StandardTestDispatcher()
  private val testScope = TestScope(testDispatcher)

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val customBrushDao = FakeCustomBrushDao()
  private val draftBrushDao = FakeDraftBrushDao()
  private val textureStore = CahierTextureBitmapStore(context)

  // The repository also saves the graph a moment after it changes, on its scope. This scope is
  // cancelled, so that only the view model can have saved the draft.
  private val repository =
    DefaultBrushGraphRepository(
      draftBrushDao,
      customBrushDao,
      textureStore,
      CoroutineScope(Job().apply { cancel() }),
      context,
      ioDispatcher = testDispatcher,
    )

  // Lazy, because the view model needs the main dispatcher that setUp sets.
  private val viewModel by lazy {
    UserBrushesViewModel(
      BrushRegistry(context, customBrushDao, textureStore, ioDispatcher = testDispatcher),
      customBrushDao,
      repository,
      ioDispatcher = testDispatcher,
    )
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun userBrushes_emitsMostRecentlyModifiedFirst() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(id = "oldest", lastModifiedMillis = 1L))
    customBrushDao.saveCustomBrush(userBrush(id = "newest", lastModifiedMillis = 3L))
    customBrushDao.saveCustomBrush(userBrush(id = "middle", lastModifiedMillis = 2L))

    val userBrushes = viewModel.userBrushes.first { it.isNotEmpty() }

    assertThat(userBrushes.map { it.id }).containsExactly("newest", "middle", "oldest").inOrder()
  }

  @Test
  fun openUserBrush_putsBrushIntoEditorAndCallsCallback() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(id = "id", brushFamily = StockBrushes.dashedLine()))
    var isOpened = false

    viewModel.openUserBrush("id") { isOpened = true }
    advanceUntilIdle()

    expect.that(isOpened).isTrue()
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
    expect.that(draftBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun openUserBrush_givesBrushInEditorIdAndNameOfUserBrush() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(id = "id", name = "Dashes"))

    viewModel.openUserBrush("id") {}
    advanceUntilIdle()

    val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
    expect.that(draft.id).isEqualTo("id")
    expect.that(draft.name).isEqualTo("Dashes")
    expect.that(repository.graph.value.brushName).isEqualTo("Dashes")
  }

  @Test
  fun openUserBrush_noUserBrushWithThatId_reportsFailureAndDoesNotCallCallback() =
    testScope.runTest {
      var isOpened = false

      viewModel.openUserBrush("missing-id") { isOpened = true }
      viewModel.loadFailed.first()

      assertThat(isOpened).isFalse()
    }

  @Test
  fun openUserBrush_calledAgainWhileFirstCallIsRunning_ignoresSecondCall() = testScope.runTest {
    customBrushDao.saveCustomBrush(
      userBrush(id = "first-id", brushFamily = StockBrushes.dashedLine())
    )
    customBrushDao.saveCustomBrush(
      userBrush(id = "second-id", brushFamily = StockBrushes.highlighter())
    )
    var openedCount = 0

    viewModel.openUserBrush("first-id") { openedCount++ }
    viewModel.openUserBrush("second-id") { openedCount++ }
    advanceUntilIdle()

    expect.that(openedCount).isEqualTo(1)
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun openUserBrush_afterCallThatFailed_putsBrushIntoEditor() = testScope.runTest {
    // Nothing collects loadFailed in this test. The failed call must finish anyway, or the view
    // model would ignore the next call.
    customBrushDao.saveCustomBrush(userBrush(id = "id", brushFamily = StockBrushes.dashedLine()))
    viewModel.openUserBrush("missing-id") {}
    advanceUntilIdle()
    var isOpened = false

    viewModel.openUserBrush("id") { isOpened = true }
    advanceUntilIdle()

    assertThat(isOpened).isTrue()
  }

  @Test
  fun startNewBrush_putsDefaultBrushIntoEditorAndCallsCallback() = testScope.runTest {
    repository.loadBrushFamily(StockBrushes.dashedLine())
    val defaultBrushFamily = BrushFamilyConverter.convert(repository.createDefaultGraph())
    var isStarted = false

    viewModel.startNewBrush { isStarted = true }
    advanceUntilIdle()

    expect.that(isStarted).isTrue()
    expect.that(repository.getBrushFamily()).isEqualTo(defaultBrushFamily)
    expect.that(draftBrushFamily()).isEqualTo(defaultBrushFamily)
  }

  @Test
  fun startNewBrush_afterUserBrushWasOpened_givesBrushInEditorNewIdAndNoName() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(id = "id", name = "Dashes"))
    viewModel.openUserBrush("id") {}
    advanceUntilIdle()

    viewModel.startNewBrush {}
    advanceUntilIdle()

    val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
    expect.that(draft.id).isNotEqualTo("id")
    expect.that(draft.name).isEmpty()
    expect.that(repository.graph.value.brushName).isEmpty()
  }

  @Test
  fun importBrush_putsBrushIntoEditorAndCallsCallback() = testScope.runTest {
    val file = temporaryFolder.newFile()
    file.outputStream().use { StockBrushes.dashedLine().encode(it, textureStore) }
    val imported = CompletableDeferred<Unit>()

    viewModel.importBrush(Uri.fromFile(file).toString()) { imported.complete(Unit) }
    // The repository reads the file on Dispatchers.IO, which the test scheduler does not run. So
    // wait for the callback.
    imported.await()

    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
    expect.that(draftBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun importBrush_fileIsNotABrush_reportsFailureAndDoesNotCallCallback() = testScope.runTest {
    val file = temporaryFolder.newFile()
    file.writeBytes(byteArrayOf(1, 2, 3))
    var isImported = false

    viewModel.importBrush(Uri.fromFile(file).toString()) { isImported = true }
    viewModel.loadFailed.first()

    assertThat(isImported).isFalse()
  }

  @Test
  fun deleteUserBrush_deletesUserBrushWithThatId() = testScope.runTest {
    customBrushDao.saveCustomBrush(userBrush(id = "deleted-id"))
    customBrushDao.saveCustomBrush(userBrush(id = "kept-id"))

    viewModel.deleteUserBrush("deleted-id")
    advanceUntilIdle()

    assertThat(customBrushDao.getAllCustomBrushesSync().map { it.id }).containsExactly("kept-id")
  }

  private fun userBrush(
    id: String,
    brushFamily: BrushFamily = StockBrushes.marker(),
    lastModifiedMillis: Long = 0L,
    name: String = "User brush",
  ): CustomBrushEntity {
    val brushBytes =
      ByteArrayOutputStream().use { stream ->
        brushFamily.encode(stream, textureStore)
        stream.toByteArray()
      }
    return CustomBrushEntity(name, brushBytes, id, lastModifiedMillis)
  }

  /** Returns the brush of the draft. The editor loads that brush when it is opened. */
  private suspend fun draftBrushFamily(): BrushFamily? {
    val draft = draftBrushDao.getLastSelectedDraft() ?: return null
    return BrushFamily.decode(
      ByteArrayInputStream(draft.brushBytes),
      maxVersion = Version.DEVELOPMENT,
    )
  }
}
