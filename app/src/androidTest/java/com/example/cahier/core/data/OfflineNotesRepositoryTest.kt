package com.example.cahier.core.data

import android.content.Context
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.storage.encode
import androidx.ink.strokes.ImmutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.test.core.app.ApplicationProvider
import com.example.cahier.core.utils.FileHelper
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import kotlin.test.assertNotNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class OfflineNotesRepositoryTest {

  @get:Rule val instantTaskExecutorRule = InstantTaskExecutorRule()

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var repository: OfflineNotesRepository
  private lateinit var textureStore: CahierTextureBitmapStore
  private lateinit var brushRegistry: BrushRegistry
  private val noteDao: NoteDao = mock()
  private val customBrushDao = FakeCustomBrushDao()

  @Before
  fun setup() = runTest {
    Dispatchers.setMain(testDispatcher)
    val context = ApplicationProvider.getApplicationContext<Context>()
    textureStore = CahierTextureBitmapStore(context)
    brushRegistry =
      BrushRegistry(context, customBrushDao, textureStore, ioDispatcher = testDispatcher)
    val fileHelper = FileHelper(context)
    repository = OfflineNotesRepository(noteDao, brushRegistry, textureStore, fileHelper)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun getNoteStrokes_deserializes_strokes_correctly() = runTest {
    val brush = Brush(StockBrushes.marker(), 1f, 1f)
    val stroke = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val serializedStroke = Converters(textureStore).serializeStroke(CahierStroke(stroke))
    val strokesJson = Json.encodeToString(listOf(serializedStroke))
    val note = Note(id = 1, strokesData = strokesJson)

    whenever(noteDao.getNoteById(1L)).thenReturn(note)

    val resultStrokes = repository.getNoteStrokes(1L)

    assertThat(resultStrokes).hasSize(1)
  }

  @Test
  fun updateNoteStrokes_calls_DAO_with_serialized_strokes() = runTest {
    val noteId = 1L
    val brush = Brush(StockBrushes.marker(), 1f, 1f)
    val stroke = Stroke(brush, ImmutableStrokeInputBatch.EMPTY)
    val note = Note(id = noteId, title = "Test")
    whenever(noteDao.getNoteById(noteId)).thenReturn(note)

    repository.updateNoteStrokes(noteId, listOf(CahierStroke(stroke)), null)

    verify(noteDao).updateNote(any())
  }

  @Test
  fun getNoteStrokes_readsStrokesInStoredFormat() = runTest {
    val preset = brushRegistry.getPresets().first { it.id == "Calligraphy" }
    val strokesJson =
      Json.encodeToString(listOf(storedStroke(STORED_MARKER), storedStroke(STORED_CALLIGRAPHY)))
    whenever(noteDao.getNoteById(id = 1L)).thenReturn(Note(id = 1, strokesData = strokesJson))

    val resultStrokes = repository.getNoteStrokes(noteId = 1L)

    assertThat(resultStrokes.map { it.stroke.brush.family })
      .containsExactly(StockBrushes.marker(), preset.brushFamily)
      .inOrder()
    assertThat(resultStrokes.map { it.customBrushId })
      .containsExactly(null, "Calligraphy")
      .inOrder()
  }

  @Test
  fun getNoteStrokes_strokeHasIdOfUserBrush_usesThatBrush() = runTest {
    customBrushDao.saveCustomBrush(
      CustomBrushEntity(name = "Name", brushBytes = encode(StockBrushes.dashedLine()), id = "id")
    )
    val strokesJson = Json.encodeToString(listOf(storedStroke(STORED_USER_BRUSH)))
    whenever(noteDao.getNoteById(1L)).thenReturn(Note(id = 1, strokesData = strokesJson))

    val resultStroke = repository.getNoteStrokes(1L).single()

    assertThat(resultStroke.stroke.brush.family).isEqualTo(StockBrushes.dashedLine())
    assertThat(resultStroke.customBrushId).isEqualTo("id")
  }

  @Test
  fun getNoteStrokes_userBrushWasDeleted_usesStockBrushAndKeepsId() = runTest {
    val strokesJson = Json.encodeToString(listOf(storedStroke(STORED_USER_BRUSH)))
    whenever(noteDao.getNoteById(1L)).thenReturn(Note(id = 1, strokesData = strokesJson))

    val resultStroke = repository.getNoteStrokes(1L).single()

    assertThat(resultStroke.stroke.brush.family).isEqualTo(StockBrushes.marker())
    assertThat(resultStroke.customBrushId).isEqualTo("id")
  }

  @Test
  fun updateNoteStrokes_writesBrushesInStoredFormat() = runTest {
    val preset = brushRegistry.getPresets().first { it.id == "Calligraphy" }
    val strokes =
      listOf(
        CahierStroke(
          Stroke(
            Brush(StockBrushes.marker(), size = 1f, epsilon = 1f),
            ImmutableStrokeInputBatch.EMPTY,
          )
        ),
        CahierStroke(
          Stroke(
            Brush(preset.brushFamily, size = 1f, epsilon = 1f),
            ImmutableStrokeInputBatch.EMPTY,
          ),
          customBrushId = preset.id,
        ),
      )
    whenever(noteDao.getNoteById(id = 1L)).thenReturn(Note(id = 1))

    repository.updateNoteStrokes(noteId = 1L, strokes, clientBrushFamilyId = null)

    val savedNote = argumentCaptor<Note>().also { verify(noteDao).updateNote(it.capture()) }
    val savedStrokes =
      Json.decodeFromString<List<String>>(assertNotNull(savedNote.firstValue.strokesData))
    assertThat(savedStrokes.map { Json.parseToJsonElement(it).jsonObject["brush"] })
      .isEqualTo(listOf(STORED_MARKER, STORED_CALLIGRAPHY).map { Json.parseToJsonElement(it) })
  }

  @Test
  fun toggleFavorite_updates_the_note_correctly() = runTest {
    val note = Note(id = 1L, isFavorite = false)
    whenever(noteDao.getNoteById(1L)).thenReturn(note)

    repository.toggleFavorite(1L)

    verify(noteDao).updateNote(note.copy(isFavorite = true))
  }

  @Test
  fun getAllNotesStream_returns_flow_from_DAO() = runTest {
    val notes = listOf(Note(id = 1), Note(id = 2))
    whenever(noteDao.getAllNotes()).thenReturn(flowOf(notes))

    val result = repository.getAllNotesStream().first()

    assertThat(result).hasSize(2)
    verify(noteDao).getAllNotes()
  }

  private fun encode(brushFamily: BrushFamily): ByteArray =
    ByteArrayOutputStream().use { stream ->
      brushFamily.encode(stream, textureStore)
      stream.toByteArray()
    }

  /** Returns a stroke as a note stores it, with no inputs and with the brush [storedBrush]. */
  private fun storedStroke(storedBrush: String) =
    """{"inputs":$STORED_EMPTY_INPUTS,"brush":$storedBrush}"""

  companion object {
    // What notes store, apart from the whitespace in the brushes. These must keep working,
    // because saved notes contain them.
    private const val STORED_EMPTY_INPUTS =
      "[31,-117,8,0,0,0,0,0,0,0,-13,101,0,-126,80,16,1,0,-35,-92,61,120,10,0,0,0]"
    private val STORED_MARKER =
      """
      {
        "size": 1.0,
        "color": -72057594037927936,
        "epsilon": 1.0,
        "stockBrush": "MarkerLatest"
      }
      """
        .trimIndent()
    private val STORED_CALLIGRAPHY =
      """
      {
        "size": 1.0,
        "color": -72057594037927936,
        "epsilon": 1.0,
        "stockBrush": "MarkerLatest",
        "clientBrushFamilyId": "Calligraphy"
      }
      """
        .trimIndent()
    private val STORED_USER_BRUSH =
      """
      {
        "size": 1.0,
        "color": -72057594037927936,
        "epsilon": 1.0,
        "stockBrush": "MarkerLatest",
        "clientBrushFamilyId": "id"
      }
      """
        .trimIndent()
  }
}
