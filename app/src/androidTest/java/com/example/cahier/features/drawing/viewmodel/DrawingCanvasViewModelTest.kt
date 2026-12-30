/*
 * Copyright 2025 Google LLC. All rights reserved.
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

package com.example.cahier.features.drawing.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.compose.ui.graphics.Color
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.Version
import androidx.ink.brush.compose.composeColor
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.ImmutableStrokeInputBatch
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import com.example.cahier.core.data.BrushRegistry
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrushEntity
import com.example.cahier.core.data.FakeDraftBrushDao
import com.example.cahier.core.data.FakeNotesRepository
import com.example.cahier.core.data.Note
import com.example.cahier.core.navigation.DrawingCanvasDestination
import com.example.cahier.core.utils.FileHelper
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.example.cahier.developer.brushgraph.data.DefaultBrushGraphRepository
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@HiltAndroidTest
class DrawingCanvasViewModelTest {

  @get:Rule var hiltRule = HiltAndroidRule(this)

  @get:Rule val instantTaskExecutorRule = InstantTaskExecutorRule()

  private val testDispatcher = UnconfinedTestDispatcher()

  // Background work queues on this dispatcher until the test advances the shared scheduler, so
  // tests can observe and act on the state while an edit is still pending.
  private val defaultDispatcher = StandardTestDispatcher(testDispatcher.scheduler)

  @Inject lateinit var fileHelper: FileHelper

  @Inject lateinit var imageLoader: ImageLoader

  private lateinit var notesRepository: FakeNotesRepository
  private val customBrushDao = FakeCustomBrushDao()
  private val draftBrushDao = FakeDraftBrushDao()
  private lateinit var brushGraphRepository: DefaultBrushGraphRepository
  private lateinit var viewModel: DrawingCanvasViewModel
  private var noteId: Long = 0L

  @Before
  fun setup() {
    hiltRule.inject()
    Dispatchers.setMain(testDispatcher)
    notesRepository = FakeNotesRepository()
    noteId = runBlocking { notesRepository.addNote(Note(title = "Drawing Test")) }

    viewModel = createViewModel(noteId)
  }

  private fun createViewModel(
    noteId: Long,
    applicationScope: CoroutineScope = CoroutineScope(testDispatcher),
  ): DrawingCanvasViewModel {
    val savedStateHandle = SavedStateHandle(mapOf(DrawingCanvasDestination.NOTE_ID_ARG to noteId))
    val context = ApplicationProvider.getApplicationContext<Context>()
    val textureStore = CahierTextureBitmapStore(context)
    // The repository saves the graph of the Brush Graph editor on its scope. This scope is
    // cancelled, so that only the view model can have saved the draft.
    brushGraphRepository =
      DefaultBrushGraphRepository(
        draftBrushDao,
        customBrushDao,
        textureStore,
        CoroutineScope(Job().apply { cancel() }),
        context,
        ioDispatcher = testDispatcher,
      )
    return DrawingCanvasViewModel(
      context,
      savedStateHandle,
      notesRepository,
      fileHelper,
      imageLoader,
      brushGraphRepository,
      BrushRegistry(context, customBrushDao, textureStore, ioDispatcher = testDispatcher),
      textureStore,
      ioDispatcher = testDispatcher,
      defaultDispatcher = defaultDispatcher,
      applicationScope = applicationScope,
    )
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun initial_state_is_correct() = runTest {
    assertThat(viewModel.uiState.value.note.title).isEqualTo("Drawing Test")
    assertThat(viewModel.eraserMode.value).isEqualTo(EraserMode.OFF)
    assertThat(viewModel.canUndo.value).isFalse()
    assertThat(viewModel.canRedo.value).isFalse()
  }

  @Test
  fun setEraserMode_updates_eraserMode_state() = runTest {
    viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    assertThat(viewModel.eraserMode.value).isEqualTo(EraserMode.PARTIAL_STROKE)

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    assertThat(viewModel.eraserMode.value).isEqualTo(EraserMode.WHOLE_STROKE)

    viewModel.setEraserMode(EraserMode.OFF)
    assertThat(viewModel.eraserMode.value).isEqualTo(EraserMode.OFF)
  }

  @Test
  fun changeBrush_updates_selectedBrush_state() = runTest {
    val initialBrush = viewModel.getCurrentBrush()
    viewModel.changeBrushAndSize(StockBrushes.highlighter(), 20f)

    val newBrush = viewModel.getCurrentBrush()
    assertThat(newBrush.family).isNotEqualTo(initialBrush.family)
    assertThat(newBrush.family).isEqualTo(StockBrushes.highlighter())
    assertThat(newBrush.size).isWithin(0.01f).of(20f)
    assertThat(newBrush.composeColor.alpha).isLessThan(1.0f)
  }

  @Test
  fun changeBrushColor_updates_selectedBrush_state() = runTest {
    viewModel.changeBrushColor(Color.Red)
    assertThat(viewModel.getCurrentBrush().composeColor.value).isEqualTo(Color.Red.value)
  }

  @Test
  fun changeBrushColor_preserveAlpha_retains_custom_alpha() = runTest {
    val translucentBlue = Color(red = 0f, green = 0f, blue = 1f, alpha = 0.5f)
    viewModel.changeBrushColor(translucentBlue, preserveAlpha = true)
    assertThat(viewModel.getCurrentBrush().composeColor.alpha).isWithin(0.01f).of(0.5f)

    viewModel.changeBrush(StockBrushes.highlighter())
    val customHighlighterColor = Color(red = 1f, green = 0f, blue = 0f, alpha = 0.6f)
    viewModel.changeBrushColor(customHighlighterColor, preserveAlpha = true)
    assertThat(viewModel.getCurrentBrush().composeColor.alpha).isWithin(0.01f).of(0.6f)
  }

  @Test
  fun changeBrushSize_updates_selectedBrush_state() = runTest {
    viewModel.changeBrushSize(15f)
    assertThat(viewModel.getCurrentBrush().size).isWithin(0.01f).of(15f)
  }

  @Test
  fun highlighter_brush_has_reduced_alpha() = runTest {
    viewModel.changeBrushAndSize(StockBrushes.highlighter(), 20f)
    val highlighterBrush = viewModel.getCurrentBrush()
    assertThat(highlighterBrush.composeColor.alpha).isLessThan(1.0f)

    viewModel.changeBrushAndSize(StockBrushes.marker(), 10f)
    val markerBrush = viewModel.getCurrentBrush()
    assertThat(markerBrush.composeColor.alpha).isWithin(0.01f).of(1.0f)
  }

  @Test
  fun undo_restores_previous_strokes() = runTest {
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)

    viewModel.onStrokesFinished(listOf(stroke1))

    assertThat(viewModel.canUndo.value).isTrue()
    assertThat(viewModel.canRedo.value).isFalse()
    assertThat(viewModel.uiState.value.strokes).hasSize(1)

    viewModel.undo()

    assertThat(viewModel.canUndo.value).isFalse()
    assertThat(viewModel.canRedo.value).isTrue()
    assertThat(viewModel.uiState.value.strokes).isEmpty()

    viewModel.redo()

    assertThat(viewModel.canUndo.value).isTrue()
    assertThat(viewModel.canRedo.value).isFalse()
    assertThat(viewModel.uiState.value.strokes).hasSize(1)
  }

  @Test
  fun clearStrokes_clears_and_saves_empty_strokes() = runTest {
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    viewModel.onStrokesFinished(listOf(stroke))

    assertThat(viewModel.uiState.value.strokes).hasSize(1)
    assertThat(notesRepository.getNoteStrokes(noteId)).hasSize(1)

    viewModel.clearStrokes()

    assertThat(viewModel.uiState.value.strokes).isEmpty()
    val repoStrokes = notesRepository.getNoteStrokes(noteId)
    assertWithMessage("Strokes should have been cleared from the repository.")
      .that(repoStrokes)
      .isEmpty()
  }

  @Test
  fun changeBrush_disables_eraserMode() = runTest {
    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    assertWithMessage("Precondition failed: Eraser mode should be enabled.")
      .that(viewModel.eraserMode.value)
      .isEqualTo(EraserMode.WHOLE_STROKE)

    viewModel.changeBrush(StockBrushes.marker())

    assertWithMessage("Calling changeBrush should disable eraser mode.")
      .that(viewModel.eraserMode.value)
      .isEqualTo(EraserMode.OFF)
  }

  @Test
  fun createExportedBitmap_returnsNullForEmptyBounds() = runTest {
    assertThat(viewModel.createExportedBitmap(0, 100)).isNull()
    assertThat(viewModel.createExportedBitmap(100, 0)).isNull()
  }

  @Test
  fun onStrokesFinished_doesNotReloadStrokesFromRepository() = runTest {
    assertThat(notesRepository.getNoteStrokesCallCount).isEqualTo(1)

    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val stroke2 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)

    viewModel.onStrokesFinished(listOf(stroke1))
    viewModel.onStrokesFinished(listOf(stroke2))
    viewModel.onTitleChanged("Updated Title")

    assertThat(notesRepository.getNoteStrokesCallCount).isEqualTo(1)
    assertThat(viewModel.uiState.value.note.title).isEqualTo("Updated Title")
    assertThat(viewModel.uiState.value.strokes).hasSize(2)
    assertThat(viewModel.uiState.value.strokes[0]).isSameInstanceAs(stroke1)
    assertThat(viewModel.uiState.value.strokes[1]).isSameInstanceAs(stroke2)
  }

  @Test
  fun init_restoresBrushSavedWithNote() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val brushNoteId =
      notesRepository.addNote(Note(title = "Brush Note", clientBrushFamilyId = "id"))

    val restoredViewModel = createViewModel(brushNoteId)

    assertThat(restoredViewModel.currentBrush.value.family).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun init_userBrushHasIdOfPreset_restoresPreset() = runTest {
    // A user brush can have the ID of a preset: before new brushes got random IDs, a brush that
    // was saved under the name of a preset got that name as its ID. Strokes with that ID are drawn
    // with the preset, so the preset is restored.
    customBrushDao.saveCustomBrush(userBrush(name = "Calligraphy", id = "Calligraphy"))
    val brushNoteId =
      notesRepository.addNote(Note(title = "Brush Note", clientBrushFamilyId = "Calligraphy"))

    val restoredViewModel = createViewModel(brushNoteId)

    val preset =
      restoredViewModel.customBrushes.value.single { it.id == "Calligraphy" && !it.isRemovable }
    assertThat(restoredViewModel.currentBrush.value.family).isEqualTo(preset.brushFamily)
  }

  @Test
  fun onStrokesFinished_brushWasRestoredFromNote_savesItsId() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val brushNoteId =
      notesRepository.addNote(Note(title = "Brush Note", clientBrushFamilyId = "id"))
    val restoredViewModel = createViewModel(brushNoteId)
    val stroke = Stroke(restoredViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)

    restoredViewModel.onStrokesFinished(listOf(stroke))

    assertThat(notesRepository.getNoteStrokes(brushNoteId).single().customBrushId).isEqualTo("id")
  }

  @Test
  fun onStrokesFinished_savesLatestStrokesInBackground() = runTest {
    val backgroundDispatcher = StandardTestDispatcher(testScheduler)
    val savingViewModel = createViewModel(noteId, CoroutineScope(backgroundDispatcher))
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val stroke2 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)

    savingViewModel.onStrokesFinished(listOf(stroke1))
    savingViewModel.onStrokesFinished(listOf(stroke2))
    assertThat(notesRepository.updateNoteStrokesCallCount).isEqualTo(0)

    advanceUntilIdle()
    // The save queued for stroke1 is skipped because a newer save was requested.
    assertThat(notesRepository.updateNoteStrokesCallCount).isEqualTo(1)
    assertThat(notesRepository.getNoteStrokes(noteId).map { it.stroke })
      .containsExactly(stroke1, stroke2)
      .inOrder()
  }

  @Test
  fun undo_savesRestoredStrokes() = runTest {
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val stroke2 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    viewModel.onStrokesFinished(listOf(stroke1))
    viewModel.onStrokesFinished(listOf(stroke2))

    viewModel.undo()

    assertThat(notesRepository.getNoteStrokes(noteId).map { it.stroke }).containsExactly(stroke1)
  }

  @Test
  fun redo_savesRestoredStrokes() = runTest {
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val stroke2 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    viewModel.onStrokesFinished(listOf(stroke1))
    viewModel.onStrokesFinished(listOf(stroke2))
    viewModel.undo()

    viewModel.redo()

    assertThat(notesRepository.getNoteStrokes(noteId).map { it.stroke })
      .containsExactly(stroke1, stroke2)
      .inOrder()
  }

  @Test
  fun onStrokesFinished_customBrushWasPicked_savesItsId() = runTest {
    // Both user brushes have the content of the stock brush that is selected at first. Only the
    // pick tells the three apart.
    val pressurePen = StockBrushes.pressurePen()
    customBrushDao.saveCustomBrush(userBrush(name = "First", id = "first-id", pressurePen))
    customBrushDao.saveCustomBrush(userBrush(name = "Second", id = "second-id", pressurePen))
    val savingViewModel = createViewModel(noteId)
    val secondBrush = savingViewModel.customBrushes.value.single { it.id == "second-id" }
    savingViewModel.changeBrush(secondBrush)
    val stroke = Stroke(savingViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)

    savingViewModel.onStrokesFinished(listOf(stroke))

    assertThat(notesRepository.getNoteStrokes(noteId).single().customBrushId).isEqualTo("second-id")
    val savedNote = notesRepository.getNotes().single { it.id == noteId }
    assertThat(savedNote.clientBrushFamilyId).isEqualTo("second-id")
  }

  @Test
  fun onStrokesFinished_stockBrushWasPickedAfterCustomBrush_savesNoCustomBrushId() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val savingViewModel = createViewModel(noteId)
    savingViewModel.changeBrush(savingViewModel.customBrushes.value.single { it.id == "id" })
    savingViewModel.changeBrush(StockBrushes.marker())
    val stroke = Stroke(savingViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)

    savingViewModel.onStrokesFinished(listOf(stroke))

    assertThat(notesRepository.getNoteStrokes(noteId).single().customBrushId).isNull()
  }

  @Test
  fun onStrokesFinished_otherCustomBrushWasPickedDuringStroke_savesIdOfBrushThatDrewStroke() =
    runTest {
      customBrushDao.saveCustomBrush(
        userBrush(name = "Dashed", id = "dashed-id", StockBrushes.dashedLine())
      )
      customBrushDao.saveCustomBrush(
        userBrush(name = "Marker", id = "marker-id", StockBrushes.marker())
      )
      val savingViewModel = createViewModel(noteId)
      val customBrushes = savingViewModel.customBrushes.value
      savingViewModel.changeBrush(customBrushes.single { it.id == "dashed-id" })
      val stroke = Stroke(savingViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)
      savingViewModel.changeBrush(customBrushes.single { it.id == "marker-id" })

      savingViewModel.onStrokesFinished(listOf(stroke))

      assertThat(notesRepository.getNoteStrokes(noteId).single().customBrushId)
        .isEqualTo("dashed-id")
    }

  @Test
  fun onStrokesFinished_customBrushWasPickedDuringStrokeOfStockBrush_savesNoCustomBrushId() =
    runTest {
      customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
      val savingViewModel = createViewModel(noteId)
      savingViewModel.changeBrush(StockBrushes.marker())
      val stroke = Stroke(savingViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)
      savingViewModel.changeBrush(savingViewModel.customBrushes.value.single { it.id == "id" })

      savingViewModel.onStrokesFinished(listOf(stroke))

      assertThat(notesRepository.getNoteStrokes(noteId).single().customBrushId).isNull()
    }

  @Test
  fun onStrokesFinished_stockBrushWasPickedDuringStrokeOfCustomBrush_savesItsId() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val savingViewModel = createViewModel(noteId)
    savingViewModel.changeBrush(savingViewModel.customBrushes.value.single { it.id == "id" })
    val stroke = Stroke(savingViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)
    savingViewModel.changeBrush(StockBrushes.marker())

    savingViewModel.onStrokesFinished(listOf(stroke))

    assertThat(notesRepository.getNoteStrokes(noteId).single().customBrushId).isEqualTo("id")
  }

  @Test
  fun onStrokesFinished_strokeStartedBeforeNoteBrushWasRestored_savesNoCustomBrushId() = runTest {
    // A stroke can start with the default brush before the brush of the note is restored.
    val defaultBrush = viewModel.getCurrentBrush()
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val brushNoteId =
      notesRepository.addNote(Note(title = "Brush Note", clientBrushFamilyId = "id"))
    val restoredViewModel = createViewModel(brushNoteId)
    val stroke = Stroke(defaultBrush, ImmutableStrokeInputBatch.EMPTY)

    restoredViewModel.onStrokesFinished(listOf(stroke))

    assertThat(notesRepository.getNoteStrokes(brushNoteId).single().customBrushId).isNull()
  }

  @Test
  fun putCurrentBrushIntoEditor_savesSelectedBrushAsDraft() = runTest {
    viewModel.changeBrush(StockBrushes.marker())

    viewModel.putCurrentBrushIntoEditor()

    val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
    val savedBrushFamily =
      BrushFamily.decode(
        ByteArrayInputStream(draft.brushBytes),
        maxVersion = Version.DEVELOPMENT,
      ) { id: String, _: Bitmap? ->
        id
      }
    assertThat(savedBrushFamily).isEqualTo(StockBrushes.marker())
    assertThat(brushGraphRepository.getBrushFamily()).isEqualTo(StockBrushes.marker())
  }

  @Test
  fun putCurrentBrushIntoEditor_userBrush_opensItUnderItsIdAndName() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val userBrushViewModel = createViewModel(noteId)
    userBrushViewModel.changeBrush(userBrushViewModel.customBrushes.value.single { it.id == "id" })

    userBrushViewModel.putCurrentBrushIntoEditor()

    val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
    assertThat(draft.id).isEqualTo("id")
    assertThat(draft.name).isEqualTo("Brush")
  }

  @Test
  fun putCurrentBrushIntoEditor_preset_opensItAsBrushThatWasNeverSaved() = runTest {
    val preset = viewModel.customBrushes.value.first { !it.isRemovable }
    viewModel.changeBrush(preset)

    viewModel.putCurrentBrushIntoEditor()

    val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
    assertThat(draft.id).isNotEqualTo(preset.id)
    assertThat(draft.name).isEmpty()
  }

  @Test
  fun putCurrentBrushIntoEditor_userBrushHasSameIdAsPreset_opensPresetAsBrushThatWasNeverSaved() =
    runTest {
      val preset = viewModel.customBrushes.value.first { !it.isRemovable }
      customBrushDao.saveCustomBrush(userBrush(name = "Colliding", id = preset.id))
      val vmWithCollision = createViewModel(noteId)
      vmWithCollision.changeBrush(preset)

      vmWithCollision.putCurrentBrushIntoEditor()

      val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
      assertThat(draft.id).isNotEqualTo(preset.id)
      assertThat(draft.name).isEmpty()
    }

  @Test
  fun putCurrentBrushIntoEditor_stockBrushAfterUserBrush_opensItAsBrushThatWasNeverSaved() =
    runTest {
      customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
      val userBrushViewModel = createViewModel(noteId)
      userBrushViewModel.changeBrush(
        userBrushViewModel.customBrushes.value.single { it.id == "id" }
      )
      userBrushViewModel.putCurrentBrushIntoEditor()
      userBrushViewModel.changeBrush(StockBrushes.marker())

      userBrushViewModel.putCurrentBrushIntoEditor()

      val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
      assertThat(draft.id).isNotEqualTo("id")
      assertThat(draft.name).isEmpty()
    }

  @Test
  fun erase_acrossMiddleOfStroke_splitsItIntoTwoStrokes() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    viewModel.onStrokesFinished(listOf(eraserLine(100f, 0f, 100f, 200f)))
    defaultDispatcher.scheduler.advanceUntilIdle()

    val strokes = viewModel.renderedStrokes
    assertThat(strokes).hasSize(2)
    assertWithMessage("The original stroke should have been replaced.")
      .that(strokes)
      .doesNotContain(stroke)
  }

  @Test
  fun erase_acrossMiddleOfCustomBrushStroke_keepsItsIdOnBothPieces() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id", StockBrushes.marker()))
    val erasingViewModel = createViewModel(noteId)
    val customBrush = erasingViewModel.customBrushes.value.single { it.id == "id" }
    erasingViewModel.changeBrush(customBrush)
    val stroke = line(Brush(customBrush.brushFamily, 10f, 1f), 0f, 100f, 200f, 100f)
    erasingViewModel.onStrokesFinished(listOf(stroke))
    // The eraser brush belongs to its view model, so eraserLine() cannot be used here.
    erasingViewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    erasingViewModel.changeBrushSize(20f)
    val eraser = line(erasingViewModel.getCurrentBrush(), 100f, 0f, 100f, 200f)

    erasingViewModel.onStrokesFinished(listOf(eraser))
    defaultDispatcher.scheduler.advanceUntilIdle()

    assertThat(notesRepository.getNoteStrokes(noteId).map { it.customBrushId })
      .containsExactly("id", "id")
      .inOrder()
  }

  @Test
  fun erase_coveringWholeStroke_removesIt() = runTest {
    viewModel.onStrokesFinished(listOf(penLine(0f, 100f, 200f, 100f)))

    viewModel.onStrokesFinished(listOf(eraserLine(-50f, 100f, 250f, 100f, size = 50f)))
    defaultDispatcher.scheduler.advanceUntilIdle()

    assertThat(viewModel.renderedStrokes).isEmpty()
  }

  @Test
  fun erase_touchingNoStrokes_clearsMaskWithoutAddingUndoStep() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    val missEraser = eraserLine(0f, 300f, 200f, 300f)
    viewModel.onStrokesFinished(listOf(missEraser))
    assertThat(viewModel.renderedStrokes).containsExactly(stroke, missEraser).inOrder()

    defaultDispatcher.scheduler.advanceUntilIdle()
    assertThat(viewModel.renderedStrokes).containsExactly(stroke)

    // Undo should undo the drawn stroke directly, not the no-op erase.
    viewModel.undo()
    assertThat(viewModel.renderedStrokes).isEmpty()
  }

  @Test
  fun erase_onlyAffectsStrokesDrawnBeforeIt() = runTest {
    val before = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(before))
    val eraser = eraserLine(100f, 0f, 100f, 200f)
    viewModel.onStrokesFinished(listOf(eraser))
    // Drawn over the same spot while the erase is still pending.
    val after = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(after))

    assertThat(viewModel.renderedStrokes).containsExactly(before, eraser, after).inOrder()

    defaultDispatcher.scheduler.advanceUntilIdle()

    val strokes = viewModel.renderedStrokes
    assertThat(strokes).hasSize(3)
    assertWithMessage("The earlier stroke should have been erased.")
      .that(strokes)
      .doesNotContain(before)
    assertWithMessage("The later stroke should be untouched.")
      .that(strokes.last())
      .isSameInstanceAs(after)
  }

  @Test
  fun undo_whileEraseIsPending_restoresStrokesImmediately() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))
    val eraser = eraserLine(100f, 0f, 100f, 200f)
    viewModel.onStrokesFinished(listOf(eraser))
    assertThat(viewModel.renderedStrokes).containsExactly(stroke, eraser).inOrder()

    viewModel.undo()

    assertThat(viewModel.renderedStrokes).containsExactly(stroke)
    defaultDispatcher.scheduler.advanceUntilIdle()
    assertThat(viewModel.renderedStrokes).containsExactly(stroke)
  }

  @Test
  fun undoAndRedo_afterErase_restoreEachDocument() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))
    viewModel.onStrokesFinished(listOf(eraserLine(100f, 0f, 100f, 200f)))
    defaultDispatcher.scheduler.advanceUntilIdle()
    val erased = viewModel.renderedStrokes

    viewModel.undo()
    assertThat(viewModel.renderedStrokes).containsExactly(stroke)

    viewModel.redo()
    assertThat(viewModel.renderedStrokes).isEqualTo(erased)
  }

  @Test
  fun undo_afterClear_restoresStrokes() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))
    viewModel.clearStrokes()
    assertThat(viewModel.renderedStrokes).isEmpty()

    viewModel.undo()

    assertThat(viewModel.renderedStrokes).containsExactly(stroke)
  }

  @Test
  fun eraserMode_usesEraserBrushWithItsOwnSize() = runTest {
    viewModel.changeBrushSize(15f)
    val penFamily = viewModel.getCurrentBrush().family

    viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    viewModel.changeBrushSize(40f)
    val eraserBrush = viewModel.getCurrentBrush()
    assertThat(eraserBrush.family).isNotEqualTo(penFamily)
    assertThat(eraserBrush.size).isWithin(0.01f).of(40f)

    viewModel.setEraserMode(EraserMode.OFF)
    assertThat(viewModel.getCurrentBrush().family).isEqualTo(penFamily)
    assertThat(viewModel.getCurrentBrush().size).isWithin(0.01f).of(15f)
  }

  @Test
  fun wholeStrokeErase_acrossMiddleOfStroke_removesEntireStroke() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    viewModel.onStrokesFinished(listOf(line(viewModel.getCurrentBrush(), 100f, 0f, 100f, 200f)))
    defaultDispatcher.scheduler.advanceUntilIdle()

    assertThat(viewModel.renderedStrokes).isEmpty()
    assertThat(notesRepository.getNoteStrokes(noteId)).isEmpty()
  }

  @Test
  fun wholeStrokeErase_touchingMultipleStrokes_removesAllAndUndoesTogether() = runTest {
    val stroke1 = penLine(0f, 100f, 200f, 100f)
    val stroke2 = penLine(0f, 160f, 200f, 160f)
    viewModel.onStrokesFinished(listOf(stroke1))
    viewModel.onStrokesFinished(listOf(stroke2))

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    viewModel.onStrokesFinished(listOf(line(viewModel.getCurrentBrush(), 100f, 50f, 100f, 200f)))
    defaultDispatcher.scheduler.advanceUntilIdle()
    assertThat(viewModel.renderedStrokes).isEmpty()

    viewModel.undo()
    assertThat(viewModel.renderedStrokes).containsExactly(stroke1, stroke2).inOrder()

    viewModel.redo()
    assertThat(viewModel.renderedStrokes).isEmpty()
  }

  @Test
  fun wholeStrokeErase_touchingNoStrokes_clearsMaskWithoutAddingUndoStep() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    val missEraser = line(viewModel.getCurrentBrush(), 0f, 300f, 200f, 300f)
    viewModel.onStrokesFinished(listOf(missEraser))
    assertThat(viewModel.renderedStrokes).containsExactly(stroke, missEraser).inOrder()

    defaultDispatcher.scheduler.advanceUntilIdle()
    assertThat(viewModel.renderedStrokes).containsExactly(stroke)

    viewModel.undo()
    assertThat(viewModel.renderedStrokes).isEmpty()
  }

  @Test
  fun wholeStrokeErase_afterPendingPartialErase_appliesInFifoOrder() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))
    // Split the stroke into left and right pieces, leaving the partial erase pending.
    viewModel.onStrokesFinished(listOf(eraserLine(100f, 0f, 100f, 200f)))

    // Sweep only over the left piece while the partial erase is still pending.
    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    viewModel.onStrokesFinished(listOf(line(viewModel.getCurrentBrush(), 30f, 50f, 30f, 150f)))

    defaultDispatcher.scheduler.advanceUntilIdle()
    assertThat(viewModel.renderedStrokes).hasSize(1)
  }

  @Test
  fun wholeStrokeErase_reusesEraserBrushAndSize() = runTest {
    viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    viewModel.changeBrushSize(35f)
    val partialBrush = viewModel.getCurrentBrush()

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    assertThat(viewModel.getCurrentBrush()).isEqualTo(partialBrush)
  }

  private fun penLine(x0: Float, y0: Float, x1: Float, y1: Float): Stroke =
    line(Brush(StockBrushes.marker(), 10f, 1f), x0, y0, x1, y1)

  private fun eraserLine(x0: Float, y0: Float, x1: Float, y1: Float, size: Float = 20f): Stroke {
    viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    viewModel.changeBrushSize(size)
    val eraserBrush = viewModel.getCurrentBrush()
    viewModel.setEraserMode(EraserMode.OFF)
    return line(eraserBrush, x0, y0, x1, y1)
  }

  /** Returns a straight-line stroke from (x0, y0) to (x1, y1). */
  private fun line(brush: Brush, x0: Float, y0: Float, x1: Float, y1: Float): Stroke {
    val inputs = MutableStrokeInputBatch()
    val steps = 20
    for (i in 0..steps) {
      val t = i.toFloat() / steps
      inputs.add(
        InputToolType.STYLUS,
        x = x0 + (x1 - x0) * t,
        y = y0 + (y1 - y0) * t,
        elapsedTimeMillis = i * 10L,
      )
    }
    return Stroke(brush, inputs)
  }

  /** Returns a user brush with the content of [brushFamily]. */
  private fun userBrush(
    name: String,
    id: String,
    brushFamily: BrushFamily = StockBrushes.dashedLine(),
  ): CustomBrushEntity {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val brushBytes =
      ByteArrayOutputStream().use { stream ->
        brushFamily.encode(stream, CahierTextureBitmapStore(context))
        stream.toByteArray()
      }
    return CustomBrushEntity(name = name, brushBytes = brushBytes, id = id)
  }
}
