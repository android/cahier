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

package com.example.cahier.features.home.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import app.cash.turbine.test
import com.example.cahier.core.data.FakeNotesRepository
import com.example.cahier.core.data.Note
import com.example.cahier.core.data.NoteType
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertNotNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HomeScreenViewModelTest {

  @get:Rule val instantTaskExecutorRule = InstantTaskExecutorRule()

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var viewModel: HomeScreenViewModel
  private lateinit var notesRepository: FakeNotesRepository

  @Before
  fun setup() {
    Dispatchers.setMain(testDispatcher)
    notesRepository = FakeNotesRepository()
    viewModel = HomeScreenViewModel(noteRepository = notesRepository)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun selectNote_updates_uiState_with_the_correct_note() = runTest {
    val noteId = notesRepository.addNote(Note(title = "Selected Note", type = NoteType.Drawing))

    viewModel.selectNote(noteId)

    viewModel.uiState.test {
      val state = awaitItem()
      assertThat(state.note.id).isEqualTo(noteId)
      assertThat(state.note.title).isEqualTo("Selected Note")
      assertThat(state.strokes).isNotNull()
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun addDrawingNote_adds_a_drawing_note_to_repository() = runTest {
    var createdNoteId: Long? = null
    viewModel.addDrawingNote { id -> createdNoteId = id }

    val notes = notesRepository.getNotes()
    assertThat(notes).hasSize(1)
    assertThat(notes.first().type).isEqualTo(NoteType.Drawing)
    assertThat(notes.first().id).isEqualTo(createdNoteId)
  }

  @Test
  fun deleteNote_removes_note_from_repository() = runTest {
    val noteId = notesRepository.addNote(Note(title = "To Delete"))
    val noteToDelete = notesRepository.getNotes().first { it.id == noteId }

    viewModel.deleteNote(noteToDelete)

    assertThat(notesRepository.getNotes()).isEmpty()
  }

  @Test
  fun toggleFavorite_toggles_favorite_status_in_repository() = runTest {
    val noteId = notesRepository.addNote(Note(title = "My Note", isFavorite = false))
    viewModel.toggleFavorite(noteId)

    notesRepository.getNoteStream(noteId).test {
      assertThat(assertNotNull(awaitItem()).isFavorite).isTrue()
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun clearSelection_clears_selection_in_uiState() = runTest {
    val noteId = notesRepository.addNote(Note(title = "A Note"))
    viewModel.selectNote(noteId)

    viewModel.clearSelection()

    viewModel.uiState.test {
      assertThat(awaitItem().note).isEqualTo(Note())
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun selectNote_defersStrokeReloadWhileUnsubscribed() = runTest {
    val noteId = notesRepository.addNote(Note(title = "Drawing Note", type = NoteType.Drawing))
    viewModel.selectNote(noteId)
    assertThat(notesRepository.getNoteStrokesCallCount).isEqualTo(1)
    assertThat(viewModel.uiState.value.isLoading).isFalse()

    notesRepository.updateNoteStrokes(noteId, emptyList(), "brush-1")
    notesRepository.updateNoteStrokes(noteId, emptyList(), "brush-2")
    assertThat(notesRepository.getNoteStrokesCallCount).isEqualTo(1)

    viewModel.uiState.test {
      awaitItem()
      cancelAndIgnoreRemainingEvents()
    }
    assertThat(notesRepository.getNoteStrokesCallCount).isEqualTo(2)
  }
}
