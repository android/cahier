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

package com.example.cahier.features.drawing

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.ink.brush.compose.composeColor
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import com.example.cahier.core.data.BrushRegistry
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.FakeNotesRepository
import com.example.cahier.core.data.Note
import com.example.cahier.core.data.NoteType
import com.example.cahier.core.navigation.DrawingCanvasDestination
import com.example.cahier.core.ui.LocalTextureStore
import com.example.cahier.core.ui.theme.CahierAppTheme
import com.example.cahier.core.utils.FileHelper
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.example.cahier.features.drawing.viewmodel.DrawingCanvasViewModel
import com.example.cahier.features.drawing.viewmodel.EraserMode
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@HiltAndroidTest
class DrawingCanvasTest {

  @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1) val composeTestRule = createComposeRule()

  @Inject lateinit var fileHelper: FileHelper

  @Inject lateinit var imageLoader: ImageLoader

  @Before
  fun setUp() {
    hiltRule.inject()
  }

  @Test
  fun eraserStroke_lightTheme_matchesThemeBackgroundColor() {
    assertEraserStrokeMatchesThemeBackground(darkTheme = false)
  }

  @Test
  fun eraserStroke_darkTheme_matchesThemeBackgroundColor() {
    assertEraserStrokeMatchesThemeBackground(darkTheme = true)
  }

  private fun assertEraserStrokeMatchesThemeBackground(darkTheme: Boolean) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val textureStore = CahierTextureBitmapStore(context)
    val notesRepository = FakeNotesRepository()
    // Use an isolated scheduler so Compose's test rule does not advance pausedDefaultDispatcher
    // before we inspect the pending eraser mask stroke in viewModel.renderedStrokes.
    val testScheduler = TestCoroutineScheduler()
    val ioDispatcher = UnconfinedTestDispatcher(testScheduler)
    val pausedDefaultDispatcher = StandardTestDispatcher(testScheduler)
    val testScope = TestScope(ioDispatcher)
    try {
      var noteId = 0L
      testScope.launch { noteId = notesRepository.addNote(Note(type = NoteType.Drawing)) }
      assertThat(noteId).isNotEqualTo(0L)

      val customBrushDao = FakeCustomBrushDao()
      val viewModel =
        DrawingCanvasViewModel(
          context = context,
          savedStateHandle =
            SavedStateHandle(mapOf(DrawingCanvasDestination.NOTE_ID_ARG to noteId)),
          noteRepository = notesRepository,
          fileHelper = fileHelper,
          imageLoader = imageLoader,
          customBrushDao = customBrushDao,
          brushRegistry =
            BrushRegistry(context, customBrushDao, textureStore, ioDispatcher = ioDispatcher),
          textureStore = textureStore,
          ioDispatcher = ioDispatcher,
          defaultDispatcher = pausedDefaultDispatcher,
          applicationScope = testScope.backgroundScope,
        )
      viewModel.setEraserMode(EraserMode.PARTIAL_STROKE)

      var themeBackgroundColor = Color.Unspecified
      composeTestRule.setContent {
        CahierAppTheme(darkTheme = darkTheme, dynamicColor = false) {
          themeBackgroundColor = MaterialTheme.colorScheme.background
          CompositionLocalProvider(LocalTextureStore provides textureStore) {
            DrawingCanvas(
              navigateUp = {},
              navigateToBrushGraph = {},
              drawingCanvasViewModel = viewModel,
            )
          }
        }
      }
      composeTestRule.waitForIdle()
      assertThat(themeBackgroundColor).isNotEqualTo(Color.Unspecified)
      assertThat(themeBackgroundColor).isNotEqualTo(Color.White)

      composeTestRule.onRoot().performTouchInput {
        swipe(
          start = Offset(width * 0.2f, height * 0.6f),
          end = Offset(width * 0.6f, height * 0.6f),
          durationMillis = 100L,
        )
      }

      composeTestRule.waitUntil(timeoutMillis = 5_000L) { viewModel.renderedStrokes.isNotEmpty() }
      composeTestRule.waitForIdle()
      assertThat(viewModel.renderedStrokes.single().brush.composeColor)
        .isEqualTo(themeBackgroundColor)

      val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
      val expectedArgb = themeBackgroundColor.toArgb()
      // Both the untouched canvas background and the pending eraser mask stroke drawn along the
      // swipe path must render in the exact theme background color.
      assertThat(bitmap.getPixel((bitmap.width * 0.4f).toInt(), (bitmap.height * 0.75f).toInt()))
        .isEqualTo(expectedArgb)
      assertThat(bitmap.getPixel((bitmap.width * 0.4f).toInt(), (bitmap.height * 0.6f).toInt()))
        .isEqualTo(expectedArgb)

      pausedDefaultDispatcher.scheduler.advanceUntilIdle()
      composeTestRule.waitUntil(timeoutMillis = 5_000L) { viewModel.renderedStrokes.isEmpty() }
    } finally {
      testScope.cancel()
    }
  }
}
