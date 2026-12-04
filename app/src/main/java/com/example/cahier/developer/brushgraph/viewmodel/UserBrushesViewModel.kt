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
 * Lists the user brushes, and puts a brush into the Brush Graph editor.
 *
 * Only one brush is put into the editor at a time. A request to open, start or import a brush is
 * ignored while an earlier request is still running.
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

  /** Emits each time a brush could not be put into the editor. */
  val loadFailed: Flow<Unit> = _loadFailed.receiveAsFlow()

  /** The request that is putting a brush into the editor. Null if there has been none. */
  private var replaceJob: Job? = null

  /**
   * Puts the user brush with this ID into the editor, then calls [onOpened] on the main thread. If
   * that fails, [loadFailed] emits instead.
   */
  fun openUserBrush(id: String, onOpened: () -> Unit) {
    replaceEditorBrush(onOpened) {
      val userBrush = brushRegistry.getUserBrush(id)
      userBrush != null && repository.replaceBrushFamily(userBrush.brushFamily)
    }
  }

  /**
   * Puts the default brush into the editor, then calls [onStarted] on the main thread. If that
   * fails, [loadFailed] emits instead.
   */
  fun startNewBrush(onStarted: () -> Unit) {
    replaceEditorBrush(onStarted) {
      repository.replaceBrushFamily(BrushFamilyConverter.convert(repository.createDefaultGraph()))
    }
  }

  /**
   * Puts the brush in the file at [uriString] into the editor, then calls [onImported] on the main
   * thread. If that fails, [loadFailed] emits instead.
   */
  fun importBrush(uriString: String, onImported: () -> Unit) {
    replaceEditorBrush(onImported) { repository.importBrushFromUri(uriString) }
  }

  /** Deletes the user brush with this ID. */
  fun deleteUserBrush(id: String) {
    viewModelScope.launch { customBrushDao.deleteCustomBrush(id) }
  }

  /**
   * Runs [replace] off the main thread. If it returns true, calls [onReplaced] on the main thread.
   * Otherwise [loadFailed] emits.
   *
   * Does nothing while an earlier call is still running. Otherwise two quick taps would open the
   * editor twice.
   */
  private fun replaceEditorBrush(onReplaced: () -> Unit, replace: suspend () -> Boolean) {
    if (replaceJob?.isActive == true) return
    replaceJob = viewModelScope.launch {
      if (withContext(ioDispatcher) { replace() }) {
        onReplaced()
      } else {
        _loadFailed.send(Unit)
      }
    }
  }

  companion object {
    private const val TIMEOUT_MILLIS = 5_000L
  }
}
