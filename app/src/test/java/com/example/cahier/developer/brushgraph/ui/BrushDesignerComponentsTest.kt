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

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.ink.brush.Version
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BrushDesignerComponentsTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun enumDropdown_disablesOptionsAboveMaxVersion() {
    val options = listOf("Option 0", "Option 1", "Option 2")
    composeTestRule.setContent {
      EnumDropdown(
        label = "Test",
        currentValue = "Option 0",
        values = options,
        displayName = { it },
        getItemVersion = {
          when (it) {
            "Option 0" -> Version.V0
            "Option 1" -> Version.V1
            else -> Version.DEVELOPMENT
          }
        },
        maxVersion = Version.V1,
        onSelected = {},
      )
    }

    composeTestRule.onNodeWithText("Option 0").performClick()

    composeTestRule.onNodeWithText("Option 1").assertIsEnabled()
    composeTestRule.onNodeWithText("Option 2 (requires Development)").assertIsNotEnabled()
  }

  @Test
  fun enumDropdown_incompatibleCurrentValue_showsRequiresVersionSupportingText() {
    composeTestRule.setContent {
      EnumDropdown(
        label = "Test",
        currentValue = "Option 2",
        values = listOf("Option 0", "Option 2"),
        displayName = { it },
        getItemVersion = { if (it == "Option 0") Version.V0 else Version.V2 },
        maxVersion = Version.V1,
        onSelected = {},
      )
    }

    composeTestRule.onNodeWithText("Requires V2").assertIsDisplayed()
  }

  @Test
  fun groupedEnumDropdown_disablesOptionsAboveMaxVersionAndShowsMismatch() {
    composeTestRule.setContent {
      GroupedEnumDropdown(
        label = "Grouped",
        currentValue = "V2 Item",
        groups =
          listOf(
            DropdownGroup("Group A", listOf("V0 Item")),
            DropdownGroup("Group B", listOf("V2 Item")),
          ),
        displayName = { it },
        getItemVersion = { if (it == "V0 Item") Version.V0 else Version.V2 },
        maxVersion = Version.V1,
        onSelected = {},
      )
    }

    composeTestRule.onNodeWithText("Requires V2").assertIsDisplayed()

    composeTestRule.onNodeWithText("V2 Item").performClick()

    composeTestRule.onNodeWithText("V0 Item").assertIsEnabled()
    composeTestRule.onNodeWithText("V2 Item (requires V2)").assertIsNotEnabled()
  }
}
