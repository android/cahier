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
import android.graphics.Bitmap
import android.net.Uri
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.Version
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrushEntity
import com.example.cahier.core.data.DraftBrushDao
import com.example.cahier.core.data.DraftBrushEntity
import com.example.cahier.core.data.FakeDraftBrushDao
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.google.common.truth.Expect
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertNotNull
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

  @get:Rule val expect: Expect = Expect.create()
  @get:Rule val temporaryFolder: TemporaryFolder = TemporaryFolder()

  private val testDispatcher = StandardTestDispatcher()
  private val testScope = TestScope(testDispatcher)

  private lateinit var draftBrushDao: FakeDraftBrushDao
  private lateinit var customBrushDao: FakeCustomBrushDao
  private lateinit var mockTextureStore: CahierTextureBitmapStore
  private lateinit var repository: DefaultBrushGraphRepository
  private lateinit var repoScope: CoroutineScope

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    draftBrushDao = FakeDraftBrushDao()
    customBrushDao = FakeCustomBrushDao()
    val context = ApplicationProvider.getApplicationContext<Context>()
    mockTextureStore = CahierTextureBitmapStore(context)
    repoScope = CoroutineScope(testDispatcher + Job())
    repository = createRepository(repoScope)
  }

  @After
  fun tearDown() {
    repoScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun importBrushFromUri_withValidBrush_addsDraftAndNamesBrushAfterFile() = testScope.runTest {
    // The repository also saves the graph a moment after it changes, on its scope. This scope is
    // cancelled, so that only the import itself can have saved the brush.
    val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))
    draftBrushDao.saveDraft(draft(id = "old-draft", brushBytes = encode(StockBrushes.dashedLine())))
    val tempFile = temporaryFolder.newFile("test_brush.brushfamily")
    tempFile.writeBytes(encode(StockBrushes.marker()))

    val result = repositoryWithoutAutosave.importBrushFromUri(Uri.fromFile(tempFile).toString())

    expect.that(result).isTrue()
    val drafts = draftBrushDao.getDrafts()
    expect.that(drafts).hasSize(2)
    val importedDraft = drafts.single { it.id != "old-draft" }
    expect.that(importedDraft.name).isEqualTo("test_brush")
    expect.that(decode(importedDraft.brushBytes)).isEqualTo(StockBrushes.marker())
    expect.that(repositoryWithoutAutosave.getBrushFamily()).isEqualTo(StockBrushes.marker())
    expect.that(repositoryWithoutAutosave.graph.value.brushName).isEqualTo("test_brush")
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
  fun openBrush_withIdAndName_savesDraftAndLoadsIntoGraph() = testScope.runTest {
    // The repository also saves the graph a moment after it changes, on its scope. This scope is
    // cancelled, so that only openBrush itself can have saved the brush.
    val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))

    val result =
      repositoryWithoutAutosave.openBrush(
        StockBrushes.dashedLine(),
        id = "brush-id",
        name = "Dashes",
      )

    expect.that(result).isTrue()
    expect.that(repositoryWithoutAutosave.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
    expect.that(repositoryWithoutAutosave.graph.value.brushName).isEqualTo("Dashes")
    val draft = draftBrushDao.getDrafts().single()
    expect.that(draft.id).isEqualTo("brush-id")
    expect.that(draft.name).isEqualTo("Dashes")
    // Another repository stands for the editor, which loads the draft when it is opened.
    expect.that(repository.loadDraft()).isTrue()
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
    expect.that(repository.graph.value.brushName).isEqualTo("Dashes")
  }

  @Test
  fun openBrush_withoutIdAndName_addsDraftWithoutName() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")

    repository.openBrush(StockBrushes.highlighter())

    val draft = draftBrushDao.getDrafts().single { it.id != "brush-id" }
    expect.that(draft.name).isEmpty()
    expect.that(repository.graph.value.brushName).isEmpty()
  }

  @Test
  fun openBrush_otherBrushIsOpen_keepsItsDraftAndAddsDraftAfterIt() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")

    repository.openBrush(StockBrushes.highlighter(), id = "second-id", name = "Second")

    val drafts = draftBrushDao.getDrafts().associateBy { it.id }
    expect.that(drafts.keys).containsExactly("first-id", "second-id")
    val firstDraft = assertNotNull(drafts["first-id"])
    expect.that(firstDraft.position).isEqualTo(0)
    expect.that(firstDraft.name).isEqualTo("First")
    expect.that(decode(firstDraft.brushBytes)).isEqualTo(StockBrushes.dashedLine())
    val secondDraft = assertNotNull(drafts["second-id"])
    expect.that(secondDraft.position).isEqualTo(1)
    expect.that(decode(secondDraft.brushBytes)).isEqualTo(StockBrushes.highlighter())
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.highlighter())
  }

  @Test
  fun openBrush_brushIsSelected_keepsChangesThatWereNotSaved() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")
    repository.loadBrushFamily(StockBrushes.highlighter())

    val result = repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")

    expect.that(result).isTrue()
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.highlighter())
    expect.that(draftBrushDao.getDrafts()).hasSize(1)
  }

  @Test
  fun openBrush_brushWasOpenBefore_showsItWithChangesAndTargetVersion() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
    repository.loadBrushFamily(StockBrushes.highlighter())
    repository.setTargetVersion(Version.V1)
    repository.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")
    val targetVersionOfSecondBrush = repository.graph.value.targetVersion

    val result = repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")

    expect.that(result).isTrue()
    expect.that(targetVersionOfSecondBrush).isEqualTo(Version.DEVELOPMENT)
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.highlighter())
    expect.that(repository.graph.value.brushName).isEqualTo("First")
    expect.that(repository.graph.value.targetVersion).isEqualTo(Version.V1)
    expect.that(draftBrushDao.getDrafts()).hasSize(2)
  }

  @Test
  fun openBrush_brushWasOpenBeforeWithError_showsGraphWithThatError() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
    // A graph without a Family node has an error, so it cannot be saved to the draft.
    repository.setGraph(BrushGraph())
    repository.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")
    val graphOfSecondBrush = repository.graph.value
    val familyOfSecondBrush = repository.getBrushFamily()

    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")

    expect.that(graphOfSecondBrush.nodes).isNotEmpty()
    expect.that(familyOfSecondBrush).isEqualTo(StockBrushes.marker())
    expect.that(repository.graph.value).isEqualTo(BrushGraph())
    // The graph has an error, so there is no brush. The brush is not that of the second brush.
    expect.that(repository.getBrushFamily()).isNull()
    val firstDraft = draftBrushDao.getDrafts().single { it.id == "first-id" }
    expect.that(decode(firstDraft.brushBytes)).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun openBrush_brushHasDraftFromEarlierRun_showsDraftAndNotBrushThatWasPassed() =
    testScope.runTest {
      draftBrushDao.saveDraft(
        draft(id = "brush-id", name = "Draft name", brushBytes = encode(StockBrushes.highlighter()))
      )

      val result =
        repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Saved name")

      expect.that(result).isTrue()
      expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.highlighter())
      expect.that(repository.graph.value.brushName).isEqualTo("Draft name")
      expect.that(draftBrushDao.getDrafts()).hasSize(1)
    }

  @Test
  fun openBrush_selectedGraphChangedJustBefore_savesItToItsDraft() = testScope.runTest {
    // The repository also saves the graph a moment after it changes, on its scope. This scope is
    // cancelled, so that only openBrush itself can have saved the change.
    val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))
    repositoryWithoutAutosave.openBrush(StockBrushes.marker(), id = "zero-id", name = "Zero")
    repositoryWithoutAutosave.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
    repositoryWithoutAutosave.loadBrushFamily(StockBrushes.highlighter())
    val firstDraftBefore = draftBrushDao.getDrafts().single { it.id == "first-id" }

    repositoryWithoutAutosave.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")

    val firstDraft = draftBrushDao.getDrafts().single { it.id == "first-id" }
    expect.that(decode(firstDraft.brushBytes)).isEqualTo(StockBrushes.highlighter())
    expect.that(firstDraft.position).isEqualTo(1)
    expect.that(firstDraft.lastSelectedMillis).isEqualTo(firstDraftBefore.lastSelectedMillis)
  }

  @Test
  fun openBrush_initialGraphWasEditedBeforeAutosave_keepsEditedBrushAsDraft() = testScope.runTest {
    val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))
    repositoryWithoutAutosave.loadBrushFamily(StockBrushes.highlighter())

    repositoryWithoutAutosave.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")

    val drafts = draftBrushDao.getDrafts()
    expect.that(drafts).hasSize(2)
    val editedInitialDraft = drafts.single { it.id != "second-id" }
    expect.that(editedInitialDraft.position).isEqualTo(0)
    expect.that(decode(editedInitialDraft.brushBytes)).isEqualTo(StockBrushes.highlighter())
    expect.that(drafts.single { it.id == "second-id" }.position).isEqualTo(1)
  }

  @Test
  fun openBrush_initialGraphHasError_keepsErrorGraphInMemoryAndSavesDraftRow() = testScope.runTest {
    val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))
    repositoryWithoutAutosave.setGraph(BrushGraph())

    repositoryWithoutAutosave.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")

    val drafts = draftBrushDao.getDrafts()
    expect.that(drafts).hasSize(2)
    val editedInitialId = drafts.single { it.id != "second-id" }.id
    repositoryWithoutAutosave.openBrush(StockBrushes.dashedLine(), id = editedInitialId)
    expect.that(repositoryWithoutAutosave.graph.value).isEqualTo(BrushGraph())
  }

  @Test
  fun openBrush_graphChangesAfterwards_savesGraphToDraftOfThatBrushOnly() = testScope.runTest {
    // The repository saves the graph a moment after it changes. Let it start watching the graph.
    runCurrent()
    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
    repository.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")
    val secondDraftBefore = draftBrushDao.getDrafts().single { it.id == "second-id" }

    repository.loadBrushFamily(StockBrushes.highlighter())
    advanceUntilIdle()

    val drafts = draftBrushDao.getDrafts().associateBy { it.id }
    expect.that(drafts.keys).containsExactly("first-id", "second-id")
    val firstDraft = assertNotNull(drafts["first-id"])
    expect.that(decode(firstDraft.brushBytes)).isEqualTo(StockBrushes.dashedLine())
    val secondDraft = assertNotNull(drafts["second-id"])
    expect.that(decode(secondDraft.brushBytes)).isEqualTo(StockBrushes.highlighter())
    expect.that(secondDraft.position).isEqualTo(1)
    expect.that(secondDraft.lastSelectedMillis).isEqualTo(secondDraftBefore.lastSelectedMillis)
  }

  @Test
  fun openBrush_whileGraphOfOtherBrushIsBeingSaved_doesNotSaveThatGraphToDraftOfOpenedBrush() =
    testScope.runTest {
      val pausingDao = PausingDraftBrushDao(draftBrushDao)
      val pausingRepository = createRepository(repoScope, pausingDao)
      // The repository saves the graph a moment after it changes. Let it start watching the graph.
      runCurrent()
      pausingRepository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
      pausingRepository.loadBrushFamily(StockBrushes.marker())
      pausingDao.pause()

      val opening = launch {
        pausingRepository.openBrush(StockBrushes.highlighter(), id = "second-id", name = "Second")
      }
      // Wait until saveDraft pauses while opening the second brush.
      pausingDao.awaitPaused()
      // Let the pending debounced save of the marker graph run until it blocks on draftMutex.
      advanceUntilIdle()
      pausingDao.resume()
      opening.join()
      runCurrent()

      val drafts = draftBrushDao.getDrafts().associateBy { it.id }
      expect.that(drafts.keys).containsExactly("first-id", "second-id")
      expect
        .that(decode(assertNotNull(drafts["first-id"]).brushBytes))
        .isEqualTo(StockBrushes.marker())
      expect
        .that(decode(assertNotNull(drafts["second-id"]).brushBytes))
        .isEqualTo(StockBrushes.highlighter())
    }

  @Test
  fun openBrush_draftCannotBeDecoded_opensBrushThatWasPassedAndReplacesThatDraft() =
    testScope.runTest {
      // This scope is cancelled, so that only openBrush itself can have saved a draft.
      val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))
      draftBrushDao.saveDraft(draft(id = "second-id", brushBytes = byteArrayOf(1, 2, 3)))
      repositoryWithoutAutosave.openBrush(StockBrushes.dashedLine(), id = "first-id")

      val result =
        repositoryWithoutAutosave.openBrush(
          StockBrushes.marker(),
          id = "second-id",
          name = "Second",
        )

      expect.that(result).isTrue()
      expect.that(repositoryWithoutAutosave.getBrushFamily()).isEqualTo(StockBrushes.marker())
      expect.that(repositoryWithoutAutosave.graph.value.brushName).isEqualTo("Second")
      val drafts = draftBrushDao.getDrafts().associateBy { it.id }
      expect.that(drafts.keys).containsExactly("first-id", "second-id")
      val secondDraft = assertNotNull(drafts["second-id"])
      expect.that(decode(secondDraft.brushBytes)).isEqualTo(StockBrushes.marker())
      expect.that(secondDraft.name).isEqualTo("Second")
      // The draft was there before the first brush was opened, and it keeps its place.
      expect.that(secondDraft.position).isEqualTo(0)
      expect.that(assertNotNull(drafts["first-id"]).position).isEqualTo(1)
    }

  @Test
  fun openBrush_callerIsCancelledWhileDraftIsSaved_stillOpensBrush() = testScope.runTest {
    val pausingDao = PausingDraftBrushDao(draftBrushDao)
    val pausingRepository = createRepository(repoScope, pausingDao)
    pausingDao.pause()

    val opening = launch { pausingRepository.openBrush(StockBrushes.marker(), id = "brush-id") }
    pausingDao.awaitPaused()
    opening.cancel()
    pausingDao.resume()
    opening.join()

    expect.that(draftBrushDao.getDrafts().single().id).isEqualTo("brush-id")
    expect.that(pausingRepository.getBrushFamily()).isEqualTo(StockBrushes.marker())
  }

  @Test
  fun reorganize_keepsNameOfBrush() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")

    repository.reorganize()

    expect.that(repository.graph.value.brushName).isEqualTo("Dashes")
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun saveBrush_brushWasNeverSaved_addsUserBrushAndUpdatesDraftAndName() = testScope.runTest {
    // This scope is cancelled, so that only saveBrush itself can have saved the draft.
    val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))
    repositoryWithoutAutosave.openBrush(StockBrushes.dashedLine())
    val draftId = draftBrushDao.getDrafts().single().id
    repositoryWithoutAutosave.loadBrushFamily(StockBrushes.highlighter())

    val result = repositoryWithoutAutosave.saveBrush("Highlighter")

    expect.that(result).isTrue()
    val userBrush = customBrushDao.getAllCustomBrushesSync().single()
    expect.that(userBrush.id).isEqualTo(draftId)
    expect.that(userBrush.name).isEqualTo("Highlighter")
    expect.that(decode(userBrush.brushBytes)).isEqualTo(StockBrushes.highlighter())
    expect.that(repositoryWithoutAutosave.graph.value.brushName).isEqualTo("Highlighter")
    // Another repository stands for the editor after the app was restarted.
    repository.loadDraft()
    expect.that(repository.graph.value.brushName).isEqualTo("Highlighter")
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.highlighter())
    expect.that(draftBrushDao.getDrafts().single().id).isEqualTo(userBrush.id)
  }

  @Test
  fun saveBrush_brushIsUserBrush_replacesThatUserBrushAndKeepsOtherDrafts() = testScope.runTest {
    customBrushDao.saveCustomBrush(
      CustomBrushEntity("Dashes", encode(StockBrushes.dashedLine()), id = "brush-id")
    )
    customBrushDao.saveCustomBrush(
      CustomBrushEntity("Other", encode(StockBrushes.marker()), id = "other-id")
    )
    repository.openBrush(StockBrushes.marker(), id = "other-id", name = "Other")
    repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")
    val otherDraftBefore = draftBrushDao.getDrafts().single { it.id == "other-id" }
    repository.loadBrushFamily(StockBrushes.highlighter())
    expect.that(repository.graph.value.brushName).isEqualTo("Dashes")

    repository.saveBrush("Dashes")

    val userBrushes = customBrushDao.getAllCustomBrushesSync().associateBy { it.id }
    expect.that(userBrushes.keys).containsExactly("brush-id", "other-id")
    expect
      .that(decode(assertNotNull(userBrushes["brush-id"]).brushBytes))
      .isEqualTo(StockBrushes.highlighter())
    expect
      .that(decode(assertNotNull(userBrushes["other-id"]).brushBytes))
      .isEqualTo(StockBrushes.marker())
    val drafts = draftBrushDao.getDrafts().associateBy { it.id }
    expect.that(drafts.keys).containsExactly("other-id", "brush-id")
    expect.that(assertNotNull(drafts["other-id"]).position).isEqualTo(0)
    expect.that(assertNotNull(drafts["other-id"]).brushBytes).isEqualTo(otherDraftBefore.brushBytes)
    expect.that(assertNotNull(drafts["brush-id"]).position).isEqualTo(1)
  }

  @Test
  fun saveBrushAndSaveBrushAs_graphHasError_returnFalseAndSaveNothing() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
    // A graph without a Family node has an error.
    repository.setGraph(BrushGraph())

    expect.that(repository.saveBrush("First")).isFalse()
    expect.that(repository.saveBrushAs("Second")).isFalse()
    expect.that(customBrushDao.getAllCustomBrushesSync()).isEmpty()
    expect.that(draftBrushDao.getDrafts().single().id).isEqualTo("first-id")
  }

  @Test
  fun saveBrushAs_addsUserBrushSwitchesDraftAndKeepsOriginalUserBrush() = testScope.runTest {
    // This scope is cancelled, so that only saveBrushAs itself can have saved the draft.
    val repositoryWithoutAutosave = createRepository(CoroutineScope(Job().apply { cancel() }))
    repositoryWithoutAutosave.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
    repositoryWithoutAutosave.saveBrush("First")
    val firstUserBrush = customBrushDao.getCustomBrushById("first-id")
    repositoryWithoutAutosave.loadBrushFamily(StockBrushes.highlighter())

    val result = repositoryWithoutAutosave.saveBrushAs("Second")

    expect.that(result).isTrue()
    expect.that(customBrushDao.getCustomBrushById("first-id")).isEqualTo(firstUserBrush)
    val secondUserBrush = customBrushDao.getAllCustomBrushesSync().single { it.id != "first-id" }
    expect.that(secondUserBrush.name).isEqualTo("Second")
    expect.that(decode(secondUserBrush.brushBytes)).isEqualTo(StockBrushes.highlighter())
    val draft = draftBrushDao.getDrafts().single()
    expect.that(draft.id).isEqualTo(secondUserBrush.id)
    expect.that(draft.name).isEqualTo("Second")
    expect.that(repositoryWithoutAutosave.graph.value.brushName).isEqualTo("Second")

    // A later saveBrush updates the new user brush rather than the original one.
    repositoryWithoutAutosave.loadBrushFamily(StockBrushes.marker())
    repositoryWithoutAutosave.saveBrush("Second")
    expect.that(customBrushDao.getCustomBrushById("first-id")).isEqualTo(firstUserBrush)
    expect
      .that(decode(assertNotNull(customBrushDao.getCustomBrushById(secondUserBrush.id)).brushBytes))
      .isEqualTo(StockBrushes.marker())
  }

  @Test
  fun saveBrushAs_otherDraftsExist_givesDraftNewIdAndKeepsItsPositionAndOtherDrafts() =
    testScope.runTest {
      repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
      repository.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")
      repository.openBrush(StockBrushes.highlighter(), id = "third-id", name = "Third")
      repository.openBrush(StockBrushes.marker(), id = "second-id", name = "Second")
      val secondDraftBefore = draftBrushDao.getDrafts().single { it.id == "second-id" }

      repository.saveBrushAs("Copy")

      val drafts = draftBrushDao.getDrafts().associateBy { it.id }
      val copyId = customBrushDao.getAllCustomBrushesSync().single().id
      expect.that(drafts.keys).containsExactly("first-id", copyId, "third-id")
      val copyDraft = assertNotNull(drafts[copyId])
      expect.that(copyDraft.name).isEqualTo("Copy")
      expect.that(copyDraft.position).isEqualTo(1)
      expect.that(copyDraft.lastSelectedMillis).isEqualTo(secondDraftBefore.lastSelectedMillis)
      expect.that(decode(copyDraft.brushBytes)).isEqualTo(StockBrushes.marker())
      expect.that(assertNotNull(drafts["first-id"]).position).isEqualTo(0)
      expect.that(assertNotNull(drafts["third-id"]).position).isEqualTo(2)
    }

  @Test
  fun saveBrushAs_thenOpenBrushItCameFrom_addsDraftThatShowsThatBrush() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")
    repository.loadBrushFamily(StockBrushes.highlighter())
    repository.saveBrushAs("Second")

    repository.openBrush(StockBrushes.dashedLine(), id = "first-id", name = "First")

    // The changes that were not saved went to the new brush. The first brush is opened as it was
    // passed.
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
    val drafts = draftBrushDao.getDrafts()
    expect.that(drafts).hasSize(2)
    expect.that(drafts.single { it.id == "first-id" }.position).isEqualTo(1)
    expect.that(drafts.single { it.id != "first-id" }.position).isEqualTo(0)
  }

  @Test
  fun loadDraft_brushWasOpened_keepsGraphOfThatBrush() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")
    // A graph without a Family node has an error, so it is not in the draft.
    repository.setGraph(BrushGraph())

    val result = repository.loadDraft()

    expect.that(result).isTrue()
    expect.that(repository.graph.value).isEqualTo(BrushGraph())
  }

  @Test
  fun loadDraft_severalDrafts_loadsDraftThatWasSelectedLast() = testScope.runTest {
    draftBrushDao.saveDraft(
      draft(
        id = "first-id",
        brushBytes = encode(StockBrushes.dashedLine()),
        lastSelectedMillis = 1L,
      )
    )
    draftBrushDao.saveDraft(
      draft(id = "second-id", brushBytes = encode(StockBrushes.marker()), lastSelectedMillis = 2L)
    )
    // This repository stands for an earlier run of the app, in which the first brush was opened
    // again. Its scope is cancelled, so that only openBrush itself can have changed the drafts.
    val earlierRepository = createRepository(CoroutineScope(Job().apply { cancel() }))
    earlierRepository.openBrush(StockBrushes.highlighter(), id = "first-id")

    val result = repository.loadDraft()

    expect.that(result).isTrue()
    expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun loadDraft_textureWasLoadedBeforeEditorWasOpened_loadsDraftAndAddsNoDraft() =
    testScope.runTest {
      draftBrushDao.saveDraft(
        draft(id = "draft-id", brushBytes = encode(StockBrushes.dashedLine()))
      )
      // The repository saves the graph a moment after a texture is loaded. Let it start watching.
      runCurrent()
      mockTextureStore.loadTexture("texture", Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
      advanceUntilIdle()

      val result = repository.loadDraft()

      expect.that(result).isTrue()
      expect.that(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
      expect.that(draftBrushDao.getDrafts().map { it.id }).containsExactly("draft-id")
    }

  @Test
  fun loadDraft_noDraft_returnsFalse() = testScope.runTest {
    assertThat(repository.loadDraft()).isFalse()
  }

  @Test
  fun loadDraft_graphChangesAfterwards_savesGraphAndNameToDraftThatWasLoaded() = testScope.runTest {
    draftBrushDao.saveDraft(draft(id = "draft-id", brushBytes = encode(StockBrushes.dashedLine())))
    // The repository saves the graph a moment after it changes. Let it start watching the graph.
    runCurrent()
    repository.loadDraft()

    repository.loadBrushFamily(StockBrushes.highlighter())
    val familyNode = repository.graph.value.nodes.first { it.data is NodeData.Family }
    repository.updateNodeData(
      familyNode.id,
      (familyNode.data as NodeData.Family).copy(name = "Typed name"),
    )
    advanceUntilIdle()

    val draft = draftBrushDao.getDrafts().single()
    expect.that(draft.id).isEqualTo("draft-id")
    expect.that(draft.name).isEqualTo("Typed name")
    expect.that(decode(draft.brushBytes)).isEqualTo(StockBrushes.highlighter())
    // Another repository stands for the editor after the app was restarted.
    val restartedRepository = createRepository(repoScope)
    expect.that(restartedRepository.loadDraft()).isTrue()
    expect.that(restartedRepository.graph.value.brushName).isEqualTo("Typed name")
    expect.that(restartedRepository.getBrushFamily()).isEqualTo(StockBrushes.highlighter())
  }

  @Test
  fun loadDraft_draftCannotBeDecoded_returnsFalseAndDoesNotAdoptItsId() = testScope.runTest {
    val userBrush =
      CustomBrushEntity(
        "Dashes",
        encode(StockBrushes.dashedLine()),
        id = "brush-id",
        lastModifiedMillis = 1L,
      )
    customBrushDao.saveCustomBrush(userBrush)
    draftBrushDao.saveDraft(draft(id = "brush-id", brushBytes = byteArrayOf(1, 2, 3)))
    // The repository saves the graph a moment after it changes. Let it start watching the graph.
    runCurrent()

    val result = repository.loadDraft()
    repository.loadBrushFamily(StockBrushes.highlighter())
    advanceUntilIdle()
    repository.saveBrush("x")

    expect.that(result).isFalse()
    val drafts = draftBrushDao.getDrafts()
    expect.that(drafts).hasSize(2)
    expect.that(drafts.single { it.id == "brush-id" }.brushBytes).isEqualTo(byteArrayOf(1, 2, 3))
    val draftOfGraph = drafts.single { it.id != "brush-id" }
    expect.that(decode(draftOfGraph.brushBytes)).isEqualTo(StockBrushes.highlighter())
    expect.that(draftOfGraph.position).isEqualTo(1)
    expect.that(customBrushDao.getCustomBrushById("brush-id")).isEqualTo(userBrush)
    expect
      .that(customBrushDao.getAllCustomBrushesSync().map { it.name })
      .containsExactly("Dashes", "x")
  }

  /** Returns a repository that saves the graph on [scope] and keeps its drafts in [draftDao]. */
  private fun createRepository(
    scope: CoroutineScope,
    draftDao: DraftBrushDao = draftBrushDao,
  ): DefaultBrushGraphRepository {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return DefaultBrushGraphRepository(
      draftDao,
      customBrushDao,
      mockTextureStore,
      scope,
      context,
      ioDispatcher = testDispatcher,
    )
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

  private fun draft(
    id: String,
    brushBytes: ByteArray,
    name: String = "",
    lastSelectedMillis: Long = 1L,
  ) =
    DraftBrushEntity(
      id = id,
      name = name,
      brushBytes = brushBytes,
      position = 0,
      lastSelectedMillis = lastSelectedMillis,
    )

  /**
   * A [DraftBrushDao] that can stop in [saveDraft], before the draft is saved. It stops there from
   * when [pause] is called until [resume] is called.
   */
  private class PausingDraftBrushDao(private val delegate: DraftBrushDao) :
    DraftBrushDao by delegate {
    private var paused = CompletableDeferred(Unit)
    private var resumed = CompletableDeferred(Unit)

    fun pause() {
      paused = CompletableDeferred()
      resumed = CompletableDeferred()
    }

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
