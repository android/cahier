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

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import android.view.DragAndDropPermissions
import androidx.annotation.UiThread
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.copyWithComposeColor
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.geometry.AffineTransform
import androidx.ink.geometry.BoxAccumulator
import androidx.ink.geometry.ImmutableBox
import androidx.ink.geometry.ImmutableVec
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.storage.encode
import androidx.ink.strokes.ExperimentalInkEraserApi
import androidx.ink.strokes.Stroke
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.example.cahier.core.data.AUTOSAVE_KEY
import com.example.cahier.core.data.BrushRegistry
import com.example.cahier.core.data.CahierStroke
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrush
import com.example.cahier.core.data.CustomBrushDao
import com.example.cahier.core.data.CustomBrushEntity
import com.example.cahier.core.data.Note
import com.example.cahier.core.data.NotesRepository
import com.example.cahier.core.di.ApplicationScope
import com.example.cahier.core.di.DefaultDispatcher
import com.example.cahier.core.di.IoDispatcher
import com.example.cahier.core.navigation.DrawingCanvasDestination
import com.example.cahier.core.ui.CahierUiState
import com.example.cahier.core.utils.FileHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private data class Document(
  val strokes: List<CahierStroke> = emptyList(),
  val selectedIndices: Set<Int> = emptySet(),
)

/** An edit operation to the document. */
private sealed interface DocumentEdit {
  class Add(val strokes: List<CahierStroke>) : DocumentEdit

  sealed interface Erase : DocumentEdit {
    val mask: Stroke
  }

  class PartialErase(override val mask: Stroke) : Erase

  class WholeStrokeErase(override val mask: Stroke) : Erase

  sealed interface Select : DocumentEdit {
    class Point(val hitBox: ImmutableBox) : Select

    class Area(val bounds: ImmutableBox) : Select

    data object Clear : Select
  }

  data object Clear : DocumentEdit
}

data class RenderedDocument(
  val strokes: List<Stroke> = emptyList(),
  val selectedBounds: RectF? = null,
)

sealed interface ActiveTool {
  data object Brush : ActiveTool

  data class Eraser(val mode: EraserMode) : ActiveTool

  data object Select : ActiveTool
}

enum class EraserMode {
  PARTIAL_STROKE,
  WHOLE_STROKE,
}

@HiltViewModel
class DrawingCanvasViewModel
@Inject
constructor(
  @param:ApplicationContext private val context: Context,
  savedStateHandle: SavedStateHandle,
  private val noteRepository: NotesRepository,
  val fileHelper: FileHelper,
  private val imageLoader: ImageLoader,
  private val customBrushDao: CustomBrushDao,
  private val brushRegistry: BrushRegistry,
  val textureStore: CahierTextureBitmapStore,
  @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
  @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
  @ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CahierUiState())
  val uiState: StateFlow<CahierUiState> = _uiState.asStateFlow()

  private val noteId: Long = savedStateHandle[DrawingCanvasDestination.NOTE_ID_ARG] ?: 0L

  private val currentNightMode = AppCompatDelegate.getDefaultNightMode()

  private val heartHighlighter =
    StockBrushes.emojiHighlighter(
      textureStore.builtInTextureId("emoji-heart"),
      showMiniEmojiTrail = true,
    )
  private val poopHighlighter =
    StockBrushes.emojiHighlighter(
      textureStore.builtInTextureId("emoji-poop"),
      showMiniEmojiTrail = true,
    )
  private val starHighlighter =
    StockBrushes.emojiHighlighter(
      textureStore.builtInTextureId("emoji-star"),
      showMiniEmojiTrail = true,
    )
  private val highlighter = StockBrushes.highlighter()

  private val _defaultBrush =
    MutableStateFlow(
      Brush.createWithComposeColor(
        family = StockBrushes.pressurePen(),
        color =
          if (currentNightMode == AppCompatDelegate.MODE_NIGHT_YES) {
            ComposeColor.White
          } else {
            ComposeColor.Gray
          },
        size = 5F,
        epsilon = 0.1F,
      )
    )

  private val _selectedBrush = MutableStateFlow(_defaultBrush.value)
  val currentBrush: StateFlow<Brush> = _selectedBrush.asStateFlow()

  /** The ID of the selected brush if it is a preset or a user brush. Null for a stock brush. */
  private var selectedCustomBrushId: String? = null

  private val _activeTool = MutableStateFlow<ActiveTool>(ActiveTool.Brush)
  val activeTool: StateFlow<ActiveTool> = _activeTool.asStateFlow()

  private var eraserSize = DEFAULT_ERASER_SIZE
  // TODO(b/562033248): Take the mask color from the theme's canvas background instead of assuming.
  private val eraserMaskColor = ComposeColor.White
  private val eraserBrushFamily = BrushFamily()

  /** History of document snapshots, with the latest document on top (`last()`). */
  private val documentStack = ArrayDeque(listOf(Document()))

  /** Pending document edits. */
  private val pendingEdits = ArrayDeque<DocumentEdit>()

  /** Redo stack of documents and edits. */
  private val redoDocuments = ArrayDeque<Document>()
  private val redoEdits = ArrayDeque<DocumentEdit>()

  /** Wakes the worker coroutine started to handle pending edits. */
  private val editsPending = Channel<Unit>(Channel.CONFLATED)

  // Saves run one at a time under saveMutex. Each save gets a new ID from latestSaveRequestId and
  // only writes if its ID is still the latest, so a stale save never overwrites a newer one.
  private val saveMutex = Mutex()
  private val latestSaveRequestId = AtomicLong(0L)

  /** The render state: the current document with the queued edits temporarily drawn on top. */
  var renderedDocument: RenderedDocument by mutableStateOf(RenderedDocument())
    private set

  private val _canUndo = MutableStateFlow(false)
  val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
  private val _canRedo = MutableStateFlow(false)
  val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

  private val _customBrushes = MutableStateFlow<List<CustomBrush>>(emptyList())
  val customBrushes: StateFlow<List<CustomBrush>> = _customBrushes.asStateFlow()

  private var isBrushSelectedInSession = false

  init {
    viewModelScope.launch {
      var isInitialLoad = true
      noteRepository.getNoteStream(noteId).filterNotNull().collect { note ->
        if (isInitialLoad) {
          isInitialLoad = false
          loadInitialNote(note)
        } else {
          _uiState.update { it.copy(note = note) }
        }
      }
    }

    viewModelScope.launch { for (unused in editsPending) processPendingEdits() }

    loadCustomBrushes()
  }

  private suspend fun loadInitialNote(note: Note) {
    val initialStrokes = noteRepository.getNoteStrokes(note.id)

    note.clientBrushFamilyId?.let { restoreSavedBrush(it) }

    _uiState.update { it.copy(note = note, strokes = initialStrokes.map(CahierStroke::stroke)) }
    pendingEdits.clear()
    redoDocuments.clear()
    redoEdits.clear()
    documentStack.clear()
    documentStack.addLast(Document(initialStrokes))
    updateDocumentState(shouldSave = false)
  }

  private fun restoreSavedBrush(brushId: String) {
    viewModelScope.launch {
      // Custom brushes load asynchronously, so wait for them before looking up the saved brush.
      val brushes = customBrushes.first { it.isNotEmpty() }
      if (isBrushSelectedInSession) return@launch
      val customBrush = brushes.find { it.id == brushId } ?: return@launch
      selectedCustomBrushId = customBrush.id
      _selectedBrush.update { it.copy(family = customBrush.brushFamily) }
    }
  }

  fun addImageWithLocalUri(localUri: Uri?) {
    if (localUri == null) return
    val newImageUri = localUri.toString()
    val updatedNote = _uiState.value.note.copy(imageUriList = listOf(newImageUri))
    viewModelScope.launch { noteRepository.updateNote(updatedNote) }
  }

  /** Queues a new edit, discarding everything that could be redone. */
  @UiThread
  private fun enqueueEdit(edit: DocumentEdit) {
    redoDocuments.clear()
    redoEdits.clear()
    pendingEdits.addLast(edit)
    updateDocumentState()
  }

  /** Undoes the newest pending edit, or if none is pending, the current document. */
  fun undo() {
    when {
      pendingEdits.isNotEmpty() -> redoEdits.addLast(pendingEdits.removeLast())
      documentStack.size > 1 -> redoDocuments.addLast(documentStack.removeLast())
      else -> return
    }
    updateDocumentState()
  }

  /** Redoes the most recently undone edit, restoring documents before edits. */
  fun redo() {
    when {
      redoDocuments.isNotEmpty() -> documentStack.addLast(redoDocuments.removeLast())
      redoEdits.isNotEmpty() -> pendingEdits.addLast(redoEdits.removeLast())
      else -> return
    }
    updateDocumentState()
  }

  /** Processes pending edits in order until [pendingEdits] is empty. */
  @UiThread
  private suspend fun processPendingEdits() {
    while (pendingEdits.isNotEmpty()) {
      val edit = pendingEdits.first()
      val document = documentStack.last()
      val result = applyEdit(document, edit)
      // Undo may have removed the edit while it was being applied. Then drop its result.
      if (pendingEdits.firstOrNull() !== edit) continue
      pendingEdits.removeFirst()
      // An edit that changed nothing doesn't get a document, so it can't be undone.
      if (result != document) documentStack.addLast(result)
      updateDocumentState()
    }
  }

  private suspend fun applyEdit(document: Document, edit: DocumentEdit): Document =
    when (edit) {
      is DocumentEdit.Add -> document.copy(strokes = document.strokes + edit.strokes)
      // Too slow for the UI thread.
      is DocumentEdit.Erase ->
        Document(withContext(defaultDispatcher) { erase(document.strokes, edit) })
      is DocumentEdit.Select -> document.copy(selectedIndices = select(document.strokes, edit))
      DocumentEdit.Clear -> Document()
    }

  /**
   * Updates everything derived from the edit history: [renderedDocument] and undo/redo state. Then
   * wakes the worker if edits are pending, or else saves the document.
   */
  @UiThread
  private fun updateDocumentState(shouldSave: Boolean = true) {
    val rendered = computeRenderedDocument()
    val strokes = rendered.strokes.map(CahierStroke::stroke)
    renderedDocument =
      RenderedDocument(
        strokes = strokes,
        selectedBounds = computeUnionBounds(rendered.selectedIndices.map { strokes[it] }),
      )
    _canUndo.value = documentStack.size > 1 || pendingEdits.isNotEmpty()
    _canRedo.value = redoDocuments.isNotEmpty() || redoEdits.isNotEmpty()
    when {
      pendingEdits.isNotEmpty() -> {
        val unused = editsPending.trySend(Unit)
      }
      shouldSave -> saveDocument(documentStack.last())
    }
  }

  /** Returns the current document with each pending edit applied on top, in order. */
  private fun computeRenderedDocument(): Document =
    pendingEdits.fold(documentStack.last()) { doc, edit ->
      when (edit) {
        is DocumentEdit.Add -> doc.copy(strokes = doc.strokes + edit.strokes)
        // The mask is painted in the background color, so it looks like the finished erase.
        is DocumentEdit.Erase ->
          doc.copy(strokes = doc.strokes + CahierStroke(edit.mask), selectedIndices = emptySet())
        is DocumentEdit.Select ->
          doc.copy(selectedIndices = select(doc.strokes, edit, isEraser = { it.isEraserStroke() }))
        DocumentEdit.Clear -> Document()
      }
    }

  /** Publishes [document]'s strokes to [uiState] and saves them when they changed. */
  private fun saveDocument(document: Document) {
    val strokes = document.strokes.map(CahierStroke::stroke)
    if (strokes == _uiState.value.strokes) return
    _uiState.update { it.copy(strokes = strokes) }
    saveStrokes(document.strokes)
  }

  fun toggleFavorite() {
    viewModelScope.launch { noteRepository.toggleFavorite(noteId) }
  }

  fun processAndAddImageFromPicker(uri: Uri?) {
    viewModelScope.launch { processAndAddImage(uri) }
  }

  suspend fun processAndAddImage(uri: Uri?) {
    if (uri == null) return
    val localFileUri = fileHelper.copyUriToInternalStorage(uri)
    addImageWithLocalUri(localFileUri)
  }

  fun replaceImage(uri: Uri?) {
    viewModelScope.launch { processAndAddImage(uri) }
  }

  @SuppressLint("RestrictedApi")
  suspend fun createExportedBitmap(width: Int, height: Int): Uri? {
    if (width <= 0 || height <= 0) return null
    val backgroundImageUri = _uiState.value.note.imageUriList?.firstOrNull()
    val strokes = renderedDocument.strokes

    return withContext(ioDispatcher) {
      val backgroundBitmap =
        if (backgroundImageUri != null) {
          val request =
            ImageRequest.Builder(context)
              .data(backgroundImageUri.toUri())
              .allowHardware(false)
              .build()
          imageLoader.execute(request).image?.toBitmap()
        } else {
          null
        }

      ensureActive()
      val exportBitmap = createBitmap(width, height)
      try {
        val canvas = Canvas(exportBitmap)

        val backgroundColor =
          if (currentNightMode == AppCompatDelegate.MODE_NIGHT_YES) {
            Color.BLACK
          } else {
            Color.WHITE
          }
        canvas.drawColor(backgroundColor)

        backgroundBitmap?.let { bmp ->
          val canvasWidth = width.toFloat()
          val canvasHeight = height.toFloat()
          val bmpWidth = bmp.width.toFloat()
          val bmpHeight = bmp.height.toFloat()

          val scaleX = canvasWidth / bmpWidth
          val scaleY = canvasHeight / bmpHeight

          val scale = maxOf(scaleX, scaleY)

          val dx = (canvasWidth - bmpWidth * scale) / 2f
          val dy = (canvasHeight - bmpHeight * scale) / 2f

          val matrix = Matrix()
          matrix.setScale(scale, scale)
          matrix.postTranslate(dx, dy)

          canvas.drawBitmap(bmp, matrix, null)
        }

        val strokeRenderer = CanvasStrokeRenderer.create(textureStore = textureStore)
        val strokeToScreenTransform = Matrix()
        for (stroke in strokes) {
          ensureActive()
          strokeRenderer.draw(canvas, stroke, strokeToScreenTransform)
        }
        ensureActive()
        fileHelper.saveBitmapToCache(exportBitmap, "shared_image_$noteId.png")
      } finally {
        exportBitmap.recycle()
      }
    }
  }

  /**
   * Saves [strokes] on [applicationScope], off the main thread, so serializing every stroke doesn't
   * delay drawing and the save still finishes if the screen closes. Saves run one at a time, and a
   * save is skipped if a newer one was requested while it waited.
   */
  private fun saveStrokes(strokes: List<CahierStroke>) {
    val clientBrushFamilyId = strokes.lastOrNull()?.customBrushId
    val request = latestSaveRequestId.incrementAndGet()
    applicationScope.launch {
      saveMutex.withLock {
        if (request == latestSaveRequestId.get()) {
          noteRepository.updateNoteStrokes(noteId, strokes, clientBrushFamilyId)
        }
      }
    }
  }

  fun onTitleChanged(newTitle: String) {
    viewModelScope.launch { updateNoteTitle(newTitle) }
  }

  suspend fun updateNoteTitle(newTitle: String) {
    val updatedNote = _uiState.value.note.copy(title = newTitle)
    noteRepository.updateNote(updatedNote)
  }

  @UiThread
  fun onStrokesFinished(finishedStrokes: List<Stroke>) {
    val drawn = mutableListOf<CahierStroke>()
    for (stroke in finishedStrokes) {
      if (stroke.isEraserStroke()) {
        if (drawn.isNotEmpty()) enqueueEdit(DocumentEdit.Add(drawn.toList()))
        drawn.clear()
        // TODO(b/562033248): Find a better way to handle this; branching on the mode is fragile
        // (if the mode is changed during handoff), and branching on the brush introduces a
        // different set of issues.
        val eraseEdit =
          if (_activeTool.value == ActiveTool.Eraser(EraserMode.WHOLE_STROKE)) {
            DocumentEdit.WholeStrokeErase(stroke)
          } else {
            DocumentEdit.PartialErase(stroke)
          }
        enqueueEdit(eraseEdit)
      } else {
        drawn += CahierStroke(stroke, customBrushIdOf(stroke))
      }
    }
    if (drawn.isNotEmpty()) enqueueEdit(DocumentEdit.Add(drawn.toList()))
  }

  /**
   * Returns the ID of the preset or user brush that [stroke] was drawn with, or null if it was
   * drawn with a stock brush.
   *
   * A stroke is drawn with the brush that was selected when it started. The selection can change
   * before the stroke is finished. So the ID of the selected brush is used only if the stroke has
   * the content of the selected brush. Otherwise the brush is found by its content.
   */
  private fun customBrushIdOf(stroke: Stroke): String? {
    val brushFamily = stroke.brush.family
    if (brushFamily == _selectedBrush.value.family) return selectedCustomBrushId
    return _customBrushes.value.find { it.brushFamily == brushFamily }?.id
  }

  /** Selects a preset or a user brush. */
  fun changeBrush(customBrush: CustomBrush) {
    changeBrush(customBrush.brushFamily)
    selectedCustomBrushId = customBrush.id
  }

  /** Selects a stock brush. */
  fun changeBrush(brushFamily: BrushFamily) {
    setActiveTool(ActiveTool.Brush)
    isBrushSelectedInSession = true
    selectedCustomBrushId = null
    _selectedBrush.update { currentBrush ->
      val newBrush = currentBrush.copy(family = brushFamily)
      val colorToApply =
        when (newBrush.family) {
          highlighter -> newBrush.composeColor.copy(alpha = HIGHLIGHTER_ALPHA)
          heartHighlighter -> ComposeColor(0xFFFF45CA).copy(alpha = HIGHLIGHTER_ALPHA)
          poopHighlighter -> ComposeColor(0xFF783013).copy(alpha = HIGHLIGHTER_ALPHA)
          starHighlighter -> ComposeColor(0xFFFFE100).copy(alpha = HIGHLIGHTER_ALPHA)
          else -> newBrush.composeColor.copy(alpha = 1f)
        }
      newBrush.copyWithComposeColor(colorToApply)
    }
  }

  /** Selects a stock brush and sets its size. */
  fun changeBrushAndSize(brushFamily: BrushFamily, size: Float) {
    isBrushSelectedInSession = true
    selectedCustomBrushId = null
    _selectedBrush.update { currentBrush ->
      val newBrush = currentBrush.copy(family = brushFamily, size = size)
      val colorToApply =
        when (newBrush.family) {
          highlighter -> newBrush.composeColor.copy(alpha = HIGHLIGHTER_ALPHA)
          heartHighlighter -> ComposeColor(0xFFFF45CA).copy(alpha = HIGHLIGHTER_ALPHA)
          poopHighlighter -> ComposeColor(0xFF783013).copy(alpha = HIGHLIGHTER_ALPHA)
          starHighlighter -> ComposeColor(0xFFFFE100).copy(alpha = HIGHLIGHTER_ALPHA)
          else -> newBrush.composeColor.copy(alpha = 1f)
        }
      newBrush.copyWithComposeColor(colorToApply)
    }
  }

  fun changeBrushColor(color: ComposeColor, preserveAlpha: Boolean = false) {
    isBrushSelectedInSession = true
    _selectedBrush.update { currentBrush ->
      val colorToApply =
        when {
          preserveAlpha -> color
          currentBrush.family in
            setOf(heartHighlighter, poopHighlighter, starHighlighter, highlighter) ->
            color.copy(alpha = HIGHLIGHTER_ALPHA)
          else -> color.copy(alpha = 1f)
        }
      currentBrush.copyWithComposeColor(color = colorToApply)
    }
  }

  fun changeBrushSize(size: Float) {
    if (_activeTool.value is ActiveTool.Eraser) {
      eraserSize = size
      return
    }
    isBrushSelectedInSession = true
    _selectedBrush.update { currentBrush -> currentBrush.copy(size = size) }
  }

  fun setActiveTool(tool: ActiveTool) {
    _activeTool.value = tool
    if (tool !is ActiveTool.Select) {
      clearSelection()
    }
  }

  /** Selects the topmost stroke intersecting a hit box around ([x], [y]). */
  fun selectAt(x: Float, y: Float, hitRadius: Float) {
    enqueueEdit(
      DocumentEdit.Select.Point(
        ImmutableBox.fromCenterAndDimensions(ImmutableVec(x, y), hitRadius * 2f, hitRadius * 2f)
      )
    )
  }

  /** Selects all strokes whose bounding box is fully enclosed by the rectangle. */
  fun selectInRect(left: Float, top: Float, right: Float, bottom: Float) {
    enqueueEdit(
      DocumentEdit.Select.Area(
        ImmutableBox.fromTwoPoints(ImmutableVec(left, top), ImmutableVec(right, bottom))
      )
    )
  }

  fun clearSelection() {
    if (computeRenderedDocument().selectedIndices.isEmpty()) return
    enqueueEdit(DocumentEdit.Select.Clear)
  }

  fun clearStrokes() {
    enqueueEdit(DocumentEdit.Clear)
  }

  fun clearImages() {
    val updatedNote = _uiState.value.note.copy(imageUriList = emptyList())
    viewModelScope.launch { noteRepository.updateNote(updatedNote) }
  }

  fun clearScreen() {
    clearStrokes()
    clearImages()
  }

  fun handleDroppedUri(uri: Uri, permissions: DragAndDropPermissions?) {
    viewModelScope.launch {
      try {
        val localUri = fileHelper.copyUriToInternalStorage(uri)
        addImageWithLocalUri(localUri)
      } finally {
        permissions?.release()
      }
    }
  }

  fun getCurrentBrush(): Brush {
    if (_activeTool.value !is ActiveTool.Eraser) return _selectedBrush.value
    return Brush.createWithComposeColor(
      family = eraserBrushFamily,
      color = eraserMaskColor,
      size = eraserSize,
      epsilon = 0.1f,
    )
  }

  suspend fun saveCurrentBrushToAutosave() {
    withContext(ioDispatcher) {
      try {
        val stream = ByteArrayOutputStream()
        _selectedBrush.value.family.encode(stream, textureStore)
        val encodedBrushFamily = stream.toByteArray()
        customBrushDao.saveCustomBrush(
          CustomBrushEntity(AUTOSAVE_KEY, encodedBrushFamily, id = AUTOSAVE_KEY)
        )
        Log.d(TAG, "Auto saved brush to database successfully")
      } catch (e: Exception) {
        Log.e(TAG, "Error auto saving brush to database", e)
      }
    }
  }

  private fun loadCustomBrushes() {
    viewModelScope.launch(ioDispatcher) {
      brushRegistry.customBrushes.collect { _customBrushes.value = it }
    }
  }

  private fun Stroke.isEraserStroke(): Boolean = brush.family === eraserBrushFamily

  companion object {
    private const val TAG = "DrawingCanvasViewModel"
    private const val HIGHLIGHTER_ALPHA = 0.3f
    private const val DEFAULT_ERASER_SIZE = 20f
  }
}

private fun select(
  strokes: List<CahierStroke>,
  edit: DocumentEdit.Select,
  isEraser: (Stroke) -> Boolean = { false },
): Set<Int> =
  when (edit) {
    is DocumentEdit.Select.Point -> {
      val hitIndex = strokes.indexOfLast {
        !isEraser(it.stroke) && edit.hitBox.intersects(it.stroke.shape, AffineTransform.IDENTITY)
      }
      if (hitIndex >= 0) setOf(hitIndex) else emptySet()
    }
    is DocumentEdit.Select.Area ->
      strokes.indices
        .filter { i ->
          val stroke = strokes[i].stroke
          !isEraser(stroke) && stroke.shape.computeBoundingBox()?.let { it in edit.bounds } == true
        }
        .toSet()
    DocumentEdit.Select.Clear -> emptySet()
  }

private fun computeUnionBounds(strokes: List<Stroke>): RectF? =
  BoxAccumulator()
    .apply { strokes.forEach { add(it.shape) } }
    .box
    ?.let { RectF(it.xMin, it.yMin, it.xMax, it.yMax) }

private fun erase(strokes: List<CahierStroke>, edit: DocumentEdit.Erase): List<CahierStroke> =
  when (edit) {
    is DocumentEdit.PartialErase -> erasePartial(strokes, edit.mask)
    is DocumentEdit.WholeStrokeErase -> eraseWholeStrokes(strokes, edit.mask)
  }

/**
 * Returns [strokes] with [mask] subtracted from every stroke it touches, with strokes that break
 * apart split into independent strokes. Returns [strokes] unchanged if [mask] touches no stroke.
 */
@OptIn(ExperimentalInkEraserApi::class)
@SuppressLint("RestrictedApi")
private fun erasePartial(strokes: List<CahierStroke>, mask: Stroke): List<CahierStroke> {
  // TODO(b/562033248): Add a broad-phase intersection check (e.g., via a spatial index on the
  // document) instead of testing every stroke linearly.
  val firstTouched = strokes.indexOfFirst { isTouched(it.stroke, mask) }
  if (firstTouched < 0) return strokes

  val identity = AffineTransform.IDENTITY
  // TODO(b/562033248): Subtract touched strokes in parallel (async per stroke on the default
  // dispatcher, then awaitAll in order).
  return buildList(strokes.size) {
    for ((i, cahierStroke) in strokes.withIndex()) {
      val stroke = cahierStroke.stroke
      if (i < firstTouched || (i > firstTouched && !isTouched(stroke, mask))) {
        add(cahierStroke)
      } else {
        val pieces = stroke.subtract(mask.shape, identity, identity).split(identity, tolerance = 0f)
        addAll(pieces.map { cahierStroke.copy(stroke = it) })
      }
    }
  }
}

/**
 * Returns [strokes] with every stroke intersecting [mask] removed. Returns [strokes] unchanged if
 * no stroke is touched.
 */
private fun eraseWholeStrokes(strokes: List<CahierStroke>, mask: Stroke): List<CahierStroke> =
  strokes
    .filterNot { isTouched(it.stroke, mask) }
    .let { remaining -> if (remaining.size == strokes.size) strokes else remaining }

private fun isTouched(stroke: Stroke, mask: Stroke): Boolean =
  mask.shape.intersects(stroke.shape, AffineTransform.IDENTITY, AffineTransform.IDENTITY)
