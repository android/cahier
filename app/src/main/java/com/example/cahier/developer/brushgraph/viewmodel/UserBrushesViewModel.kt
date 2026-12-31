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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cahier.core.data.BrushRegistry
import com.example.cahier.core.data.CustomBrush
import com.example.cahier.core.data.CustomBrushDao
import com.example.cahier.core.di.IoDispatcher
import com.example.cahier.developer.brushgraph.data.BrushFamilyConverter
import com.example.cahier.developer.brushgraph.data.BrushGraphRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lists the user brushes, and opens a brush in the Brush Graph editor.
 *
 * Only one brush is opened at a time. A request to open, start or import a brush is ignored while
 * an earlier request is still running.
 */
@HiltViewModel
class UserBrushesViewModel
@Inject
constructor(
  private val brushRegistry: BrushRegistry,
  private val customBrushDao: CustomBrushDao,
  private val repository: BrushGraphRepository,
  @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

  /** The user brushes, most recently modified first. */
  val userBrushes: StateFlow<List<CustomBrush>> =
    brushRegistry.userBrushes
      .map { userBrushes -> userBrushes.sortedByDescending { it.lastModified } }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(TIMEOUT_MILLIS),
        initialValue = emptyList(),
      )

  // Buffered, so that a failure can be reported while nothing collects loadFailed.
  private val _loadFailed = Channel<Unit>(Channel.BUFFERED)

  /** Emits each time a brush could not be opened in the editor. */
  val loadFailed: Flow<Unit> = _loadFailed.receiveAsFlow()

  /** The request that is opening a brush in the editor. Null if there has been none. */
  private var openJob: Job? = null

  /**
   * Opens the user brush with this ID in the editor, then calls [onOpened] on the main thread. If
   * that fails, [loadFailed] emits instead.
   *
   * The brush in the editor has the ID and the name of the user brush, so saving it replaces the
   * user brush. If the brush was open in the editor before, the editor shows it with the changes
   * that were not saved.
   */
  fun openUserBrush(id: String, onOpened: () -> Unit) {
    openEditorBrush(onOpened) {
      val userBrush = brushRegistry.getUserBrush(id)
      userBrush != null && repository.openBrush(userBrush.brushFamily, userBrush.id, userBrush.name)
    }
  }

  /**
   * Opens a new brush, which is the default brush, in the editor, then calls [onStarted] on the
   * main thread. If that fails, [loadFailed] emits instead.
   */
  fun startNewBrush(onStarted: () -> Unit) {
    openEditorBrush(onStarted) {
      repository.openBrush(BrushFamilyConverter.convert(repository.createDefaultGraph()))
    }
  }

  /**
   * Opens the brush in the file at [uriString] in the editor, then calls [onImported] on the main
   * thread. If that fails, [loadFailed] emits instead.
   */
  fun importBrush(uriString: String, onImported: () -> Unit) {
    openEditorBrush(onImported) { repository.importBrushFromUri(uriString) }
  }

  /** Deletes the user brush with this ID. */
  fun deleteUserBrush(id: String) {
    viewModelScope.launch { customBrushDao.deleteCustomBrush(id) }
  }

  /**
   * Runs [open] off the main thread. If it returns true, calls [onOpened] on the main thread.
   * Otherwise [loadFailed] emits.
   *
   * Does nothing while an earlier call is still running. Otherwise two quick taps would open the
   * editor twice.
   */
  private fun openEditorBrush(onOpened: () -> Unit, open: suspend () -> Boolean) {
    if (openJob?.isActive == true) return
    openJob = viewModelScope.launch {
      if (withContext(ioDispatcher) { open() }) {
        onOpened()
      } else {
        _loadFailed.send(Unit)
      }
    }
  }

  companion object {
    private const val TIMEOUT_MILLIS = 5_000L
  }
}
