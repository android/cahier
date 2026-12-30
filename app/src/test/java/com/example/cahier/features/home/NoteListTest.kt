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

package com.example.cahier.features.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.cahier.R
import com.example.cahier.core.data.Note
import com.example.cahier.core.data.NoteType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class NoteListTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context
    get() = RuntimeEnvironment.getApplication()

  @Test
  fun noteList_whenEmpty_showsEmptyStatePrompt() {
    setNoteListContent(favorites = emptyList(), otherNotes = emptyList())

    composeTestRule.onNodeWithText(context.getString(R.string.no_notes_yet)).assertIsDisplayed()
    composeTestRule
      .onNodeWithText(context.getString(R.string.notes_empty_description))
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithText(context.getString(R.string.notes_empty_action_prompt))
      .assertIsDisplayed()
  }

  @Test
  fun noteList_whenEmptyAndFabExpanded_hidesActionPromptUntilCollapsed() {
    setNoteListContent(favorites = emptyList(), otherNotes = emptyList())
    val addNoteCd = context.getString(R.string.add_note)
    val actionPrompt = context.getString(R.string.notes_empty_action_prompt)

    composeTestRule.onNodeWithContentDescription(addNoteCd).performClick()

    composeTestRule.onNodeWithText(actionPrompt).assertDoesNotExist()
    composeTestRule.onNodeWithText(context.getString(R.string.no_notes_yet)).assertIsDisplayed()

    composeTestRule.onNodeWithContentDescription(addNoteCd).performClick()

    composeTestRule.onNodeWithText(actionPrompt).assertIsDisplayed()
  }

  @Test
  fun noteList_withNotes_hidesEmptyState() {
    setNoteListContent(
      favorites = emptyList(),
      otherNotes = listOf(Note(id = 1L, title = "Shopping list", type = NoteType.Text)),
    )

    composeTestRule.onNodeWithText("Shopping list").assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.no_notes_yet)).assertDoesNotExist()
    composeTestRule
      .onNodeWithText(context.getString(R.string.notes_empty_action_prompt))
      .assertDoesNotExist()
  }

  @Test
  fun noteList_withOnlyFavoriteNotes_hidesEmptyState() {
    setNoteListContent(
      favorites = listOf(Note(id = 1L, title = "Pinned sketch", isFavorite = true)),
      otherNotes = emptyList(),
    )

    composeTestRule.onNodeWithText("Pinned sketch").assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.no_notes_yet)).assertDoesNotExist()
  }

  private fun setNoteListContent(favorites: List<Note>, otherNotes: List<Note>) {
    composeTestRule.setContent {
      MaterialTheme {
        NoteList(
          favorites = favorites,
          otherNotes = otherNotes,
          isCompact = true,
          selectedNoteId = null,
          onAddNewTextNote = {},
          onAddNewDrawingNote = {},
          onNoteClick = {},
          onToggleFavorite = {},
          onNewWindow = {},
        )
      }
    }
  }
}
