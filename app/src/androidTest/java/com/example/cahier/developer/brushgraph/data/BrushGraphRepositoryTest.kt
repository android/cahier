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

package com.example.cahier.developer.brushgraph.data

import android.content.Context
import android.net.Uri
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.Version
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.DraftBrushDao
import com.example.cahier.core.data.DraftBrushEntity
import com.example.cahier.core.data.FakeDraftBrushDao
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrushGraphRepositoryTest {

  @get:Rule val temporaryFolder = TemporaryFolder()

  private val testDispatcher = StandardTestDispatcher()
  private val testScope = TestScope(testDispatcher)

  private lateinit var draftBrushDao: FakeDraftBrushDao
  private lateinit var mockTextureStore: CahierTextureBitmapStore
  private lateinit var repository: DefaultBrushGraphRepository
  private lateinit var repoScope: CoroutineScope

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    draftBrushDao = FakeDraftBrushDao()
    val context = ApplicationProvider.getApplicationContext<Context>()
    mockTextureStore = CahierTextureBitmapStore(context)
    repoScope = CoroutineScope(testDispatcher + Job())
    repository =
      DefaultBrushGraphRepository(
        draftBrushDao,
        mockTextureStore,
        repoScope,
        context,
        ioDispatcher = testDispatcher,
      )
  }

  @After
  fun tearDown() {
    repoScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun importBrushFromUri_withValidBrush_replacesDraftWithThatBrush() = testScope.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    // The repository also saves the graph a moment after it changes, on its scope. This scope is
    // cancelled, so that only the import itself can have saved the brush.
    val cancelledScope = CoroutineScope(Job().apply { cancel() })
    val repositoryWithoutAutosave =
      DefaultBrushGraphRepository(
        draftBrushDao,
        mockTextureStore,
        cancelledScope,
        context,
        ioDispatcher = testDispatcher,
      )
    draftBrushDao.saveDraft(draft(id = "old-draft", brushBytes = encode(StockBrushes.dashedLine())))
    val tempFile = temporaryFolder.newFile("test_brush.brushfamily")
    tempFile.writeBytes(encode(StockBrushes.marker()))

    val result = repositoryWithoutAutosave.importBrushFromUri(Uri.fromFile(tempFile).toString())

    assertThat(result).isTrue()
    val draft = draftBrushDao.getDrafts().single()
    assertThat(draft.id).isNotEqualTo("old-draft")
    assertThat(decode(draft.brushBytes)).isEqualTo(StockBrushes.marker())
  }

  @Test
  fun importBrushFromUri_withInvalidBrush_keepsDraft() = testScope.runTest {
    draftBrushDao.saveDraft(draft(id = "old-draft", brushBytes = encode(StockBrushes.dashedLine())))
    val tempFile = temporaryFolder.newFile("invalid_brush.brushfamily")
    tempFile.writeBytes(byteArrayOf(1, 2, 3, 4, 5))

    val result = repository.importBrushFromUri(Uri.fromFile(tempFile).toString())

    assertThat(result).isFalse()
    assertThat(draftBrushDao.getDrafts().single().id).isEqualTo("old-draft")
  }

  @Test
  fun openBrush_loadsBrushIntoGraph() = testScope.runTest {
    val result = repository.openBrush(StockBrushes.dashedLine())

    assertThat(result).isTrue()
    assertThat(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun openBrush_savesBrushAsDraft() = testScope.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    // The repository also saves the graph a moment after it changes, on its scope. This scope is
    // cancelled, so that only openBrush itself can have saved the brush.
    val cancelledScope = CoroutineScope(Job().apply { cancel() })
    val repositoryWithoutAutosave =
      DefaultBrushGraphRepository(
        draftBrushDao,
        mockTextureStore,
        cancelledScope,
        context,
        ioDispatcher = testDispatcher,
      )

    repositoryWithoutAutosave.openBrush(StockBrushes.dashedLine())

    // Another repository stands for the editor, which loads the draft when it is opened.
    assertThat(repository.loadDraft()).isTrue()
    assertThat(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun openBrush_calledTwice_keepsOnlyDraftOfSecondBrush() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine())
    val firstDraftId = draftBrushDao.getDrafts().single().id

    repository.openBrush(StockBrushes.highlighter())

    val draft = draftBrushDao.getDrafts().single()
    assertThat(draft.id).isNotEqualTo(firstDraftId)
    assertThat(decode(draft.brushBytes)).isEqualTo(StockBrushes.highlighter())
  }

  @Test
  fun openBrush_graphChangesAfterwards_savesGraphToNewDraft() = testScope.runTest {
    // The repository saves the graph a moment after it changes. Let it start watching the graph.
    runCurrent()
    repository.openBrush(StockBrushes.dashedLine())
    val draftId = draftBrushDao.getDrafts().single().id

    repository.loadBrushFamily(StockBrushes.highlighter())
    advanceUntilIdle()

    val draft = draftBrushDao.getDrafts().single()
    assertThat(draft.id).isEqualTo(draftId)
    assertThat(decode(draft.brushBytes)).isEqualTo(StockBrushes.highlighter())
  }

  @Test
  fun openBrush_whileOldGraphIsBeingSaved_doesNotSaveOldGraph() = testScope.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pausingDao = PausingDraftBrushDao(draftBrushDao)
    val pausingRepository =
      DefaultBrushGraphRepository(
        pausingDao,
        mockTextureStore,
        repoScope,
        context,
        ioDispatcher = testDispatcher,
      )
    // The repository saves the graph a moment after it changes. Let it start watching the graph.
    runCurrent()
    pausingRepository.loadBrushFamily(StockBrushes.marker())

    val replacement = launch { pausingRepository.openBrush(StockBrushes.highlighter()) }
    // The replacement has now deleted the old draft, and has not saved the new one yet.
    pausingDao.awaitPaused()
    // Let the pending debounced save of the marker graph run until it blocks on draftMutex.
    advanceUntilIdle()
    pausingDao.resume()
    replacement.join()
    runCurrent()

    val draft = draftBrushDao.getDrafts().single()
    assertThat(decode(draft.brushBytes)).isEqualTo(StockBrushes.highlighter())
  }

  @Test
  fun loadDraft_noDraft_returnsFalse() = testScope.runTest {
    assertThat(repository.loadDraft()).isFalse()
  }

  @Test
  fun loadDraft_graphChangesAfterwards_savesGraphToDraftThatWasLoaded() = testScope.runTest {
    draftBrushDao.saveDraft(draft(id = "draft-id", brushBytes = encode(StockBrushes.dashedLine())))
    // The repository saves the graph a moment after it changes. Let it start watching the graph.
    runCurrent()
    repository.loadDraft()

    repository.loadBrushFamily(StockBrushes.highlighter())
    advanceUntilIdle()

    val draft = draftBrushDao.getDrafts().single()
    assertThat(draft.id).isEqualTo("draft-id")
    assertThat(decode(draft.brushBytes)).isEqualTo(StockBrushes.highlighter())
  }

  @Test
  fun loadDraft_draftCannotBeDecoded_returnsFalseAndNextSaveReplacesThatDraft() =
    testScope.runTest {
      draftBrushDao.saveDraft(draft(id = "draft-id", brushBytes = byteArrayOf(1, 2, 3)))
      // The repository saves the graph a moment after it changes. Let it start watching the graph.
      runCurrent()

      val result = repository.loadDraft()
      repository.loadBrushFamily(StockBrushes.highlighter())
      advanceUntilIdle()

      assertThat(result).isFalse()
      val draft = draftBrushDao.getDrafts().single()
      assertThat(draft.id).isEqualTo("draft-id")
      assertThat(decode(draft.brushBytes)).isEqualTo(StockBrushes.highlighter())
    }

  private fun encode(family: BrushFamily): ByteArray {
    val bytes = ByteArrayOutputStream()
    family.encode(bytes, mockTextureStore)
    return bytes.toByteArray()
  }

  private fun decode(brushBytes: ByteArray): BrushFamily =
    BrushFamily.decode(
      ByteArrayInputStream(brushBytes),
      maxVersion = Version.DEVELOPMENT,
      getClientTextureId = mockTextureStore.decodeCallback,
    )

  private fun draft(id: String, brushBytes: ByteArray) =
    DraftBrushEntity(
      id = id,
      name = "",
      brushBytes = brushBytes,
      position = 0,
      lastSelectedMillis = 1L,
    )

  /** A [DraftBrushDao] that stops inside [saveDraft] until [resume] is called. */
  private class PausingDraftBrushDao(private val delegate: DraftBrushDao) :
    DraftBrushDao by delegate {
    private val paused = CompletableDeferred<Unit>()
    private val resumed = CompletableDeferred<Unit>()

    suspend fun awaitPaused() {
      paused.await()
    }

    fun resume() {
      resumed.complete(Unit)
    }

    override suspend fun saveDraft(draft: DraftBrushEntity) {
      paused.complete(Unit)
      resumed.await()
      delegate.saveDraft(draft)
    }
  }
}
