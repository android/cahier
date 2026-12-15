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
import com.example.cahier.core.data.FakeNotesRepository
import com.example.cahier.core.data.Note
import com.example.cahier.core.navigation.DrawingCanvasDestination
import com.example.cahier.core.utils.FileHelper
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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
    return DrawingCanvasViewModel(
      context,
      savedStateHandle,
      notesRepository,
      fileHelper,
      imageLoader,
      customBrushDao,
      BrushRegistry(context, customBrushDao, textureStore),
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
    assertEquals("Drawing Test", viewModel.uiState.value.note.title)
    assertEquals(EraserMode.OFF, viewModel.eraserMode.value)
    assertFalse(viewModel.canUndo.value)
    assertFalse(viewModel.canRedo.value)
  }

  @Test
  fun setEraserMode_updates_eraserMode_state() = runTest {
    viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    assertEquals(EraserMode.PARTIAL_STROKE, viewModel.eraserMode.value)

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    assertEquals(EraserMode.WHOLE_STROKE, viewModel.eraserMode.value)

    viewModel.setEraserMode(EraserMode.OFF)
    assertEquals(EraserMode.OFF, viewModel.eraserMode.value)
  }

  @Test
  fun changeBrush_updates_selectedBrush_state() = runTest {
    val initialBrush = viewModel.getCurrentBrush()
    viewModel.changeBrushAndSize(StockBrushes.highlighter(), 20f)

    val newBrush = viewModel.getCurrentBrush()
    assertNotEquals(initialBrush.family, newBrush.family)
    assertEquals(StockBrushes.highlighter(), newBrush.family)
    assertEquals(20f, newBrush.size, 0.01f)
    assertTrue(newBrush.composeColor.alpha < 1.0f)
  }

  @Test
  fun changeBrushColor_updates_selectedBrush_state() = runTest {
    viewModel.changeBrushColor(Color.Red)
    assertEquals(Color.Red.value, viewModel.getCurrentBrush().composeColor.value)
  }

  @Test
  fun changeBrushColor_preserveAlpha_retains_custom_alpha() = runTest {
    val translucentBlue = Color(red = 0f, green = 0f, blue = 1f, alpha = 0.5f)
    viewModel.changeBrushColor(translucentBlue, preserveAlpha = true)
    assertEquals(0.5f, viewModel.getCurrentBrush().composeColor.alpha, 0.01f)

    viewModel.changeBrush(StockBrushes.highlighter())
    val customHighlighterColor = Color(red = 1f, green = 0f, blue = 0f, alpha = 0.6f)
    viewModel.changeBrushColor(customHighlighterColor, preserveAlpha = true)
    assertEquals(0.6f, viewModel.getCurrentBrush().composeColor.alpha, 0.01f)
  }

  @Test
  fun changeBrushSize_updates_selectedBrush_state() = runTest {
    viewModel.changeBrushSize(15f)
    assertEquals(15f, viewModel.getCurrentBrush().size, 0.01f)
  }

  @Test
  fun highlighter_brush_has_reduced_alpha() = runTest {
    viewModel.changeBrushAndSize(StockBrushes.highlighter(), 20f)
    val highlighterBrush = viewModel.getCurrentBrush()
    assertTrue(highlighterBrush.composeColor.alpha < 1.0f)

    viewModel.changeBrushAndSize(StockBrushes.marker(), 10f)
    val markerBrush = viewModel.getCurrentBrush()
    assertEquals(1.0f, markerBrush.composeColor.alpha, 0.01f)
  }

  @Test
  fun undo_restores_previous_strokes() = runTest {
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)

    viewModel.onStrokesFinished(listOf(stroke1))

    assertTrue(viewModel.canUndo.value)
    assertFalse(viewModel.canRedo.value)
    assertEquals(1, viewModel.uiState.value.strokes.size)

    viewModel.undo()

    assertFalse(viewModel.canUndo.value)
    assertTrue(viewModel.canRedo.value)
    assertEquals(0, viewModel.uiState.value.strokes.size)

    viewModel.redo()

    assertTrue(viewModel.canUndo.value)
    assertFalse(viewModel.canRedo.value)
    assertEquals(1, viewModel.uiState.value.strokes.size)
  }

  @Test
  fun clearStrokes_clears_and_saves_empty_strokes() = runTest {
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    viewModel.onStrokesFinished(listOf(stroke))

    assertEquals(1, viewModel.uiState.value.strokes.size)
    assertEquals(1, notesRepository.getNoteStrokes(noteId).size)

    viewModel.clearStrokes()

    assertEquals(0, viewModel.uiState.value.strokes.size)
    val repoStrokes = notesRepository.getNoteStrokes(noteId)
    assertTrue("Strokes should have been cleared from the repository.", repoStrokes.isEmpty())
  }

  @Test
  fun changeBrush_disables_eraserMode() = runTest {
    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    assertEquals(
      "Precondition failed: Eraser mode should be enabled.",
      EraserMode.WHOLE_STROKE,
      viewModel.eraserMode.value,
    )

    viewModel.changeBrush(StockBrushes.marker())

    assertEquals(
      "Calling changeBrush should disable eraser mode.",
      EraserMode.OFF,
      viewModel.eraserMode.value,
    )
  }

  @Test
  fun createExportedBitmap_returnsNullForEmptyBounds() = runTest {
    assertNull(viewModel.createExportedBitmap(0, 100))
    assertNull(viewModel.createExportedBitmap(100, 0))
  }

  @Test
  fun onStrokesFinished_doesNotReloadStrokesFromRepository() = runTest {
    assertEquals(1, notesRepository.getNoteStrokesCallCount)

    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val stroke2 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)

    viewModel.onStrokesFinished(listOf(stroke1))
    viewModel.onStrokesFinished(listOf(stroke2))
    viewModel.onTitleChanged("Updated Title")

    assertEquals(1, notesRepository.getNoteStrokesCallCount)
    assertEquals("Updated Title", viewModel.uiState.value.note.title)
    assertEquals(2, viewModel.uiState.value.strokes.size)
    assertSame(stroke1, viewModel.uiState.value.strokes[0])
    assertSame(stroke2, viewModel.uiState.value.strokes[1])
  }

  @Test
  fun init_restoresBrushSavedWithNote() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val brushNoteId =
      notesRepository.addNote(Note(title = "Brush Note", clientBrushFamilyId = "id"))

    val restoredViewModel = createViewModel(brushNoteId)

    assertEquals(StockBrushes.dashedLine(), restoredViewModel.currentBrush.value.family)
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
    assertEquals(preset.brushFamily, restoredViewModel.currentBrush.value.family)
  }

  @Test
  fun onStrokesFinished_brushWasRestoredFromNote_savesItsId() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val brushNoteId =
      notesRepository.addNote(Note(title = "Brush Note", clientBrushFamilyId = "id"))
    val restoredViewModel = createViewModel(brushNoteId)
    val stroke = Stroke(restoredViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)

    restoredViewModel.onStrokesFinished(listOf(stroke))

    assertEquals("id", notesRepository.getNoteStrokes(brushNoteId).single().customBrushId)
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
    assertEquals(0, notesRepository.updateNoteStrokesCallCount)

    advanceUntilIdle()
    // The save queued for stroke1 is skipped because a newer save was requested.
    assertEquals(1, notesRepository.updateNoteStrokesCallCount)
    assertEquals(listOf(stroke1, stroke2), notesRepository.getNoteStrokes(noteId).map { it.stroke })
  }

  @Test
  fun undo_savesRestoredStrokes() = runTest {
    val brush = Brush(StockBrushes.marker(), 10f, 1f)
    val stroke1 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val stroke2 = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    viewModel.onStrokesFinished(listOf(stroke1))
    viewModel.onStrokesFinished(listOf(stroke2))

    viewModel.undo()

    assertEquals(listOf(stroke1), notesRepository.getNoteStrokes(noteId).map { it.stroke })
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

    assertEquals(listOf(stroke1, stroke2), notesRepository.getNoteStrokes(noteId).map { it.stroke })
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

    assertEquals("second-id", notesRepository.getNoteStrokes(noteId).single().customBrushId)
    val savedNote = notesRepository.getNotes().single { it.id == noteId }
    assertEquals("second-id", savedNote.clientBrushFamilyId)
  }

  @Test
  fun onStrokesFinished_stockBrushWasPickedAfterCustomBrush_savesNoCustomBrushId() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val savingViewModel = createViewModel(noteId)
    savingViewModel.changeBrush(savingViewModel.customBrushes.value.single { it.id == "id" })
    savingViewModel.changeBrush(StockBrushes.marker())
    val stroke = Stroke(savingViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)

    savingViewModel.onStrokesFinished(listOf(stroke))

    assertNull(notesRepository.getNoteStrokes(noteId).single().customBrushId)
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

      assertEquals("dashed-id", notesRepository.getNoteStrokes(noteId).single().customBrushId)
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

      assertNull(notesRepository.getNoteStrokes(noteId).single().customBrushId)
    }

  @Test
  fun onStrokesFinished_stockBrushWasPickedDuringStrokeOfCustomBrush_savesItsId() = runTest {
    customBrushDao.saveCustomBrush(userBrush(name = "Brush", id = "id"))
    val savingViewModel = createViewModel(noteId)
    savingViewModel.changeBrush(savingViewModel.customBrushes.value.single { it.id == "id" })
    val stroke = Stroke(savingViewModel.getCurrentBrush(), ImmutableStrokeInputBatch.EMPTY)
    savingViewModel.changeBrush(StockBrushes.marker())

    savingViewModel.onStrokesFinished(listOf(stroke))

    assertEquals("id", notesRepository.getNoteStrokes(noteId).single().customBrushId)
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

    assertNull(notesRepository.getNoteStrokes(brushNoteId).single().customBrushId)
  }

  @Test
  fun saveCurrentBrushToAutosave_withValidBrush_savesToDao() = runTest {
    viewModel.changeBrush(StockBrushes.marker())

    viewModel.saveCurrentBrushToAutosave()

    val autosaveRow = checkNotNull(customBrushDao.getAutoSaveBrush().first())
    val savedBrushFamily =
      BrushFamily.decode(
        ByteArrayInputStream(autosaveRow.brushBytes),
        maxVersion = Version.DEVELOPMENT,
      ) { id: String, _: Bitmap? ->
        id
      }
    assertEquals(StockBrushes.marker(), savedBrushFamily)
  }

  @Test
  fun erase_acrossMiddleOfStroke_splitsItIntoTwoStrokes() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    viewModel.onStrokesFinished(listOf(eraserLine(100f, 0f, 100f, 200f)))
    defaultDispatcher.scheduler.advanceUntilIdle()

    val strokes = viewModel.renderedStrokes
    assertEquals(2, strokes.size)
    assertFalse("The original stroke should have been replaced.", stroke in strokes)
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

    assertEquals(
      listOf("id", "id"),
      notesRepository.getNoteStrokes(noteId).map { it.customBrushId },
    )
  }

  @Test
  fun erase_coveringWholeStroke_removesIt() = runTest {
    viewModel.onStrokesFinished(listOf(penLine(0f, 100f, 200f, 100f)))

    viewModel.onStrokesFinished(listOf(eraserLine(-50f, 100f, 250f, 100f, size = 50f)))
    defaultDispatcher.scheduler.advanceUntilIdle()

    assertTrue(viewModel.renderedStrokes.isEmpty())
  }

  @Test
  fun erase_touchingNoStrokes_clearsMaskWithoutAddingUndoStep() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    val missEraser = eraserLine(0f, 300f, 200f, 300f)
    viewModel.onStrokesFinished(listOf(missEraser))
    assertEquals(listOf(stroke, missEraser), viewModel.renderedStrokes)

    defaultDispatcher.scheduler.advanceUntilIdle()
    assertEquals(listOf(stroke), viewModel.renderedStrokes)

    // Undo should undo the drawn stroke directly, not the no-op erase.
    viewModel.undo()
    assertTrue(viewModel.renderedStrokes.isEmpty())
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

    assertEquals(listOf(before, eraser, after), viewModel.renderedStrokes)

    defaultDispatcher.scheduler.advanceUntilIdle()

    val strokes = viewModel.renderedStrokes
    assertEquals(3, strokes.size)
    assertFalse("The earlier stroke should have been erased.", before in strokes)
    assertSame("The later stroke should be untouched.", after, strokes.last())
  }

  @Test
  fun undo_whileEraseIsPending_restoresStrokesImmediately() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))
    val eraser = eraserLine(100f, 0f, 100f, 200f)
    viewModel.onStrokesFinished(listOf(eraser))
    assertEquals(listOf(stroke, eraser), viewModel.renderedStrokes)

    viewModel.undo()

    assertEquals(listOf(stroke), viewModel.renderedStrokes)
    defaultDispatcher.scheduler.advanceUntilIdle()
    assertEquals(listOf(stroke), viewModel.renderedStrokes)
  }

  @Test
  fun undoAndRedo_afterErase_restoreEachDocument() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))
    viewModel.onStrokesFinished(listOf(eraserLine(100f, 0f, 100f, 200f)))
    defaultDispatcher.scheduler.advanceUntilIdle()
    val erased = viewModel.renderedStrokes

    viewModel.undo()
    assertEquals(listOf(stroke), viewModel.renderedStrokes)

    viewModel.redo()
    assertEquals(erased, viewModel.renderedStrokes)
  }

  @Test
  fun undo_afterClear_restoresStrokes() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))
    viewModel.clearStrokes()
    assertTrue(viewModel.renderedStrokes.isEmpty())

    viewModel.undo()

    assertEquals(listOf(stroke), viewModel.renderedStrokes)
  }

  @Test
  fun eraserMode_usesEraserBrushWithItsOwnSize() = runTest {
    viewModel.changeBrushSize(15f)
    val penFamily = viewModel.getCurrentBrush().family

    viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    viewModel.changeBrushSize(40f)
    val eraserBrush = viewModel.getCurrentBrush()
    assertNotEquals(penFamily, eraserBrush.family)
    assertEquals(40f, eraserBrush.size, 0.01f)

    viewModel.setEraserMode(EraserMode.OFF)
    assertEquals(penFamily, viewModel.getCurrentBrush().family)
    assertEquals(15f, viewModel.getCurrentBrush().size, 0.01f)
  }

  @Test
  fun wholeStrokeErase_acrossMiddleOfStroke_removesEntireStroke() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    viewModel.onStrokesFinished(listOf(line(viewModel.getCurrentBrush(), 100f, 0f, 100f, 200f)))
    defaultDispatcher.scheduler.advanceUntilIdle()

    assertTrue(viewModel.renderedStrokes.isEmpty())
    assertTrue(notesRepository.getNoteStrokes(noteId).isEmpty())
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
    assertTrue(viewModel.renderedStrokes.isEmpty())

    viewModel.undo()
    assertEquals(listOf(stroke1, stroke2), viewModel.renderedStrokes)

    viewModel.redo()
    assertTrue(viewModel.renderedStrokes.isEmpty())
  }

  @Test
  fun wholeStrokeErase_touchingNoStrokes_clearsMaskWithoutAddingUndoStep() = runTest {
    val stroke = penLine(0f, 100f, 200f, 100f)
    viewModel.onStrokesFinished(listOf(stroke))

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    val missEraser = line(viewModel.getCurrentBrush(), 0f, 300f, 200f, 300f)
    viewModel.onStrokesFinished(listOf(missEraser))
    assertEquals(listOf(stroke, missEraser), viewModel.renderedStrokes)

    defaultDispatcher.scheduler.advanceUntilIdle()
    assertEquals(listOf(stroke), viewModel.renderedStrokes)

    viewModel.undo()
    assertTrue(viewModel.renderedStrokes.isEmpty())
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
    assertEquals(1, viewModel.renderedStrokes.size)
  }

  @Test
  fun wholeStrokeErase_reusesEraserBrushAndSize() = runTest {
    viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)
    viewModel.changeBrushSize(35f)
    val partialBrush = viewModel.getCurrentBrush()

    viewModel.setEraserMode(EraserMode.WHOLE_STROKE)
    assertEquals(partialBrush, viewModel.getCurrentBrush())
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
