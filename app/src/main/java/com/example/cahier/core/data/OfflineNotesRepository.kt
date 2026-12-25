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

package com.example.cahier.core.data

import androidx.core.net.toUri
import com.example.cahier.core.utils.FileHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

class OfflineNotesRepository(
  private val notesDao: NoteDao,
  private val brushRegistry: BrushRegistry,
  textureStore: CahierTextureBitmapStore,
  private val fileHelper: FileHelper,
) : NotesRepository {

  private val converters = Converters(textureStore)

  override fun getAllNotesStream(): Flow<List<Note>> = notesDao.getAllNotes()

  override fun getNoteStream(id: Long): Flow<Note?> = notesDao.getNote(id)

  override suspend fun addNote(note: Note): Long {
    return notesDao.addNote(note)
  }

  override suspend fun deleteNote(note: Note) {
    notesDao.deleteNote(note)
    note.imageUriList?.forEach { img -> fileHelper.deleteImageFileUri(img.toUri()) }
  }

  override suspend fun updateNote(note: Note) = notesDao.updateNote(note)

  override suspend fun updateNoteStrokes(
    noteId: Long,
    strokes: List<CahierStroke>,
    clientBrushFamilyId: String?,
  ) {
    val strokesData = strokes.map { converters.serializeStroke(it) }
    val strokesJson = Json.encodeToString(strokesData)

    val note = notesDao.getNoteById(noteId)
    if (note != null) {
      val updatedNote =
        note.copy(strokesData = strokesJson, clientBrushFamilyId = clientBrushFamilyId)
      notesDao.updateNote(updatedNote)
    }
  }

  override suspend fun getNoteStrokes(noteId: Long): List<CahierStroke> {
    val note = notesDao.getNoteById(noteId)
    val strokesJson = note?.strokesData ?: return emptyList()
    val customBrushes = brushRegistry.customBrushes.first()

    val strokesData = Json.decodeFromString<List<String>>(strokesJson)
    return strokesData.mapNotNull { converters.deserializeStrokeFromString(it, customBrushes) }
  }

  override suspend fun toggleFavorite(noteId: Long) {
    val note = notesDao.getNoteById(noteId)
    if (note != null) {
      val updatedNote = note.copy(isFavorite = !note.isFavorite)
      notesDao.updateNote(updatedNote)
    }
  }

  override suspend fun updateNoteImageUriList(noteId: Long, imageUriList: List<String>) {
    val note = notesDao.getNoteById(noteId)
    if (note != null) {
      val updatedNote = note.copy(imageUriList = imageUriList)
      notesDao.updateNote(updatedNote)
    }
  }
}
