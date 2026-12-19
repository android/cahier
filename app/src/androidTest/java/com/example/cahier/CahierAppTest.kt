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

package com.example.cahier

import android.graphics.Color
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.cahier.core.data.CahierStroke
import com.example.cahier.core.data.Note
import com.example.cahier.core.data.NoteType
import com.example.cahier.core.data.NotesRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@HiltAndroidTest
class CahierAppTest {

  @get:Rule(order = 0) val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1) val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Inject lateinit var notesRepository: NotesRepository

  @Test
  fun homeScreen_displaysAndNavigatesToDrawing() {
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule
        .onAllNodesWithContentDescription("Add note")
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    composeTestRule.onNodeWithText("Home").assertExists()
    composeTestRule.onNodeWithText("Settings").assertExists()

    composeTestRule.onNodeWithContentDescription("Add note").performClick()
    composeTestRule.onNodeWithContentDescription("Drawing note").performClick()

    composeTestRule.onNodeWithText("Drawing title", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithContentDescription("Brush").assertExists()
    composeTestRule.onNodeWithContentDescription("Color").assertExists()
    composeTestRule.onNodeWithContentDescription("Eraser").assertExists()
    composeTestRule.onNodeWithContentDescription("Select").assertExists()
    composeTestRule.onNodeWithContentDescription("Clear").assertExists()
  }

  @Test
  fun drawingScreen_brushSizesAndCustomColorPicker() {
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule
        .onAllNodesWithContentDescription("Add note")
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    composeTestRule.onNodeWithContentDescription("Add note").performClick()
    composeTestRule.onNodeWithContentDescription("Drawing note").performClick()

    composeTestRule.onNodeWithContentDescription("Brush size").performClick()
    composeTestRule.onNodeWithText("2px").assertExists()
    composeTestRule.onNodeWithText("100px").assertExists().performClick()

    composeTestRule.onNodeWithContentDescription("Color").performClick()
    composeTestRule.onNodeWithText("Red").assertExists()
    composeTestRule
      .onNodeWithText(composeTestRule.activity.getString(R.string.brush_designer_custom_color))
      .performClick()

    composeTestRule
      .onNodeWithText(composeTestRule.activity.getString(R.string.brush_designer_pick_color))
      .assertExists()
    composeTestRule.onNodeWithText(composeTestRule.activity.getString(R.string.done)).performClick()
  }

  @Test
  fun drawingScreen_eraserDropdownSwitchesModes() {
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule
        .onAllNodesWithContentDescription("Add note")
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    composeTestRule.onNodeWithContentDescription("Add note").performClick()
    composeTestRule.onNodeWithContentDescription("Drawing note").performClick()

    val partialStroke = composeTestRule.activity.getString(R.string.partial_stroke_eraser)
    val wholeStroke = composeTestRule.activity.getString(R.string.whole_stroke_eraser)

    composeTestRule.onNodeWithContentDescription("Eraser").performClick()
    composeTestRule.onNodeWithText(partialStroke).assertIsNotSelected()
    composeTestRule.onNodeWithText(wholeStroke).assertIsNotSelected().performClick()

    composeTestRule.onNodeWithContentDescription("Eraser").performClick()
    composeTestRule.onNodeWithText(wholeStroke).assertIsSelected()
    composeTestRule.onNodeWithText(partialStroke).assertIsNotSelected().performClick()

    composeTestRule.onNodeWithContentDescription("Eraser").performClick()
    composeTestRule.onNodeWithText(partialStroke).assertIsSelected()
    composeTestRule.onNodeWithText(wholeStroke).assertIsNotSelected()
  }

  @Test
  fun drawingScreen_selectToolPointAndMarquee() {
    hiltRule.inject()
    runBlocking {
      val noteId = notesRepository.addNote(Note(title = "Select Demo", type = NoteType.Drawing))
      val strokes =
        listOf(
          CahierStroke(waveStroke(Color.rgb(26, 115, 232), 12f, 80f, 290f, 155f, 18f)),
          CahierStroke(waveStroke(Color.rgb(234, 67, 53), 12f, 95f, 275f, 260f, -22f)),
          CahierStroke(waveStroke(Color.rgb(52, 168, 83), 12f, 65f, 330f, 440f, 20f)),
        )
      notesRepository.updateNoteStrokes(noteId, strokes, clientBrushFamilyId = null)
    }

    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithText("Select Demo").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Select Demo").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithContentDescription("Select").fetchSemanticsNodes().isNotEmpty()
    }

    // Switch to Select tool and point-select the top stroke (waiting for Room strokes to load).
    composeTestRule.onNodeWithContentDescription("Select").performClick()
    composeTestRule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onRoot().performTouchInput { click(percentOffset(0.38f, 0.30f)) }
      composeTestRule
        .onAllNodes(hasContentDescription("Undo") and isEnabled())
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    // Undo clears the point selection.
    composeTestRule.onNodeWithContentDescription("Undo").performClick()
    composeTestRule.onNodeWithContentDescription("Undo").assertIsNotEnabled()

    // Drag a marquee rectangle enclosing the top 2 strokes and release to select them.
    composeTestRule.onRoot().performTouchInput {
      down(percentOffset(0.10f, 0.22f))
      moveTo(percentOffset(0.68f, 0.54f))
      up()
    }
    composeTestRule.onNodeWithContentDescription("Undo").assertIsEnabled()
  }

  private fun waveStroke(
    colorInt: Int,
    size: Float,
    xStart: Float,
    xEnd: Float,
    yCenter: Float,
    amplitude: Float,
  ): Stroke {
    val inputs = MutableStrokeInputBatch()
    val steps = 30
    for (i in 0..steps) {
      val t = i.toFloat() / steps
      val x = xStart + (xEnd - xStart) * t
      val y = yCenter + (sin(t * 2.0 * PI) * amplitude).toFloat()
      inputs.add(InputToolType.STYLUS, x = x, y = y, elapsedTimeMillis = i * 10L)
    }
    return Stroke(Brush.createWithColorIntArgb(StockBrushes.marker(), colorInt, size, 0.1f), inputs)
  }

  @Test
  fun homeScreen_navigateToSettings() {
    composeTestRule.onNodeWithText("Settings").assertExists().performClick()
    composeTestRule.onNodeWithText("Default notes app").assertExists()
  }

  @Test
  fun homeScreen_displaysAndNavigatesToText() {
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule
        .onAllNodesWithContentDescription("Add note")
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    composeTestRule.onNodeWithContentDescription("Add note").performClick()
    composeTestRule.onNodeWithContentDescription("Text note").performClick()

    composeTestRule
      .onNodeWithText(composeTestRule.activity.getString(R.string.title), useUnmergedTree = true)
      .assertExists()
    composeTestRule
      .onNodeWithText(composeTestRule.activity.getString(R.string.note), useUnmergedTree = true)
      .assertExists()
  }

  @Test
  fun textNoteCanvasScreen_savedState() {
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule
        .onAllNodesWithContentDescription("Add note")
        .fetchSemanticsNodes()
        .isNotEmpty()
    }

    composeTestRule.onNodeWithContentDescription("Add note").performClick()
    composeTestRule.onNodeWithContentDescription("Text note").performClick()

    val titleText = "My test title"
    composeTestRule
      .onNode(hasSetTextAction() and hasText(composeTestRule.activity.getString(R.string.title)))
      .performTextInput(titleText)

    val noteText = "This is a test note."
    composeTestRule
      .onNode(hasSetTextAction() and hasText(composeTestRule.activity.getString(R.string.note)))
      .performTextInput(noteText)

    composeTestRule.activityRule.scenario.recreate()

    composeTestRule.onNodeWithText(titleText, useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithText(noteText, useUnmergedTree = true).assertExists()
  }
}
