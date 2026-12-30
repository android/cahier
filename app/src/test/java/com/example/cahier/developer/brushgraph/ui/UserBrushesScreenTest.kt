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

package com.example.cahier.developer.brushgraph.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.ink.brush.StockBrushes
import com.example.cahier.R
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrush
import com.example.cahier.core.ui.LocalTextureStore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class UserBrushesScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context
    get() = RuntimeEnvironment.getApplication()

  @Test
  fun userBrushesContent_whenEmpty_showsEmptyStatePrompt() {
    setUserBrushesContent(userBrushes = emptyList())

    composeTestRule
      .onNodeWithText(context.getString(R.string.bg_no_saved_brushes))
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithText(context.getString(R.string.user_brushes_empty_description))
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithText(context.getString(R.string.user_brushes_empty_action_prompt))
      .assertIsDisplayed()
  }

  @Test
  fun userBrushesContent_whenEmptyAndSpeedDialExpanded_hidesActionPromptUntilCollapsed() {
    setUserBrushesContent(userBrushes = emptyList())
    val addBrushCd = context.getString(R.string.user_brushes_cd_add_brush)
    val actionPrompt = context.getString(R.string.user_brushes_empty_action_prompt)

    composeTestRule.onNodeWithContentDescription(addBrushCd).performClick()

    composeTestRule.onNodeWithText(actionPrompt).assertDoesNotExist()
    composeTestRule.onNodeWithText(context.getString(R.string.user_brushes_new)).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.bg_import)).assertIsDisplayed()

    composeTestRule.onNodeWithContentDescription(addBrushCd).performClick()

    composeTestRule.onNodeWithText(actionPrompt).assertIsDisplayed()
  }

  @Test
  fun userBrushesContent_withBrushes_hidesEmptyState() {
    val brush =
      CustomBrush(
        id = "brush-1",
        name = "Calligraphy",
        icon = R.drawable.edit_24px,
        brushFamily = StockBrushes.marker(),
        isRemovable = true,
      )
    setUserBrushesContent(userBrushes = listOf(brush))

    composeTestRule.onNodeWithText("Calligraphy").assertIsDisplayed()
    composeTestRule
      .onNodeWithText(context.getString(R.string.bg_no_saved_brushes))
      .assertDoesNotExist()
    composeTestRule
      .onNodeWithText(context.getString(R.string.user_brushes_empty_action_prompt))
      .assertDoesNotExist()
  }

  private fun setUserBrushesContent(userBrushes: List<CustomBrush>) {
    val textureStore = CahierTextureBitmapStore(context)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalTextureStore provides textureStore) {
        MaterialTheme {
          UserBrushesContent(
            userBrushes = userBrushes,
            onNewBrush = {},
            onImportBrush = {},
            onOpenBrush = {},
            onDeleteBrush = {},
          )
        }
      }
    }
  }
}
