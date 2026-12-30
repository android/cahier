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

package com.example.cahier.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.cahier.R
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w600dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class EmptyListStateTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun emptyListState_default_displaysTitleDescriptionAndActionPrompt() {
    composeTestRule.setContent {
      MaterialTheme {
        EmptyListState(
          icon = painterResource(R.drawable.stylus_note_24px),
          title = "No items yet",
          description = "Items you add will appear here.",
          actionPrompt = "Create your first item",
        )
      }
    }

    composeTestRule.onNodeWithText("No items yet").assertIsDisplayed()
    composeTestRule.onNodeWithText("Items you add will appear here.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create your first item").assertIsDisplayed()
  }

  @Test
  fun emptyListState_showActionPointerToggled_hidesAndRestoresActionPrompt() {
    var showPointer by mutableStateOf(true)
    composeTestRule.setContent {
      MaterialTheme {
        EmptyListState(
          icon = painterResource(R.drawable.stylus_note_24px),
          title = "No items yet",
          description = "Items you add will appear here.",
          actionPrompt = "Create your first item",
          showActionPointer = showPointer,
        )
      }
    }

    composeTestRule.onNodeWithText("Create your first item").assertIsDisplayed()

    showPointer = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Create your first item").assertDoesNotExist()
    composeTestRule.onNodeWithText("No items yet").assertIsDisplayed()

    showPointer = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Create your first item").assertIsDisplayed()
  }

  @Test
  fun emptyListState_inRtl_alignsActionPromptTowardLeftEndEdge() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme {
          Box(modifier = Modifier.size(width = 400.dp, height = 600.dp)) {
            EmptyListState(
              icon = painterResource(R.drawable.stylus_note_24px),
              title = "No items yet",
              description = "Items you add will appear here.",
              actionPrompt = "Create your first item",
            )
          }
        }
      }
    }

    val promptBounds =
      composeTestRule.onNodeWithText("Create your first item").getUnclippedBoundsInRoot()
    val promptCenterX = (promptBounds.left + promptBounds.right) / 2f
    assertThat(promptCenterX).isLessThan(200.dp)
  }

  @Test
  fun emptyListState_withWrappedPromptOnShortScreen_doesNotOverlapDescription() {
    val longPrompt = "Create or import your first item using the button below to begin"
    composeTestRule.setContent {
      MaterialTheme {
        Box(modifier = Modifier.size(width = 240.dp, height = 340.dp)) {
          EmptyListState(
            icon = painterResource(R.drawable.stylus_note_24px),
            title = "No items yet",
            description = "Items you add will appear here.",
            actionPrompt = longPrompt,
          )
        }
      }
    }

    val descriptionBounds =
      composeTestRule.onNodeWithText("Items you add will appear here.").getUnclippedBoundsInRoot()
    val promptBounds = composeTestRule.onNodeWithText(longPrompt).getUnclippedBoundsInRoot()
    assertThat(descriptionBounds.bottom).isAtMost(promptBounds.top)
  }

  @Test
  fun emptyListState_whenWidenedAfterWrapping_shrinksCalloutReservation() {
    val longPrompt = "Create or import your first item using the button below"
    var containerWidth by mutableStateOf(200.dp)
    composeTestRule.setContent {
      MaterialTheme {
        Box(modifier = Modifier.size(width = containerWidth, height = 500.dp)) {
          EmptyListState(
            icon = painterResource(R.drawable.stylus_note_24px),
            title = "Empty",
            description = "Notes",
            actionPrompt = longPrompt,
          )
        }
      }
    }

    val narrowTitleTop = composeTestRule.onNodeWithText("Empty").getUnclippedBoundsInRoot().top

    containerWidth = 500.dp
    composeTestRule.waitForIdle()

    val wideTitleTop = composeTestRule.onNodeWithText("Empty").getUnclippedBoundsInRoot().top
    assertThat(wideTitleTop).isGreaterThan(narrowTitleTop)
  }
}
