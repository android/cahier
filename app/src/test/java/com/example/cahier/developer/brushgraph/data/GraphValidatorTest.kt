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

package com.example.cahier.developer.brushgraph.data

import androidx.ink.brush.behavior.InterpolationNode
import com.example.cahier.R
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GraphValidatorTest {

  @Test
  fun validateAll_duplicateIssuesWithDifferentArgs_areNotDeduplicated() {
    val exc1 =
      GraphValidationException(
        displayMessage =
          DisplayText.Resource(
            R.string.bg_err_interp_missing_input,
            listOf(DisplayText.Literal("A")),
          ),
        nodeId = "1",
      )
    val exc2 =
      GraphValidationException(
        displayMessage =
          DisplayText.Resource(
            R.string.bg_err_interp_missing_input,
            listOf(DisplayText.Literal("B")),
          ),
        nodeId = "1",
      )

    val issues = listOf(exc1, exc2, exc1)
    val distinctIssues = issues.distinct()

    assertThat(distinctIssues).hasSize(2)
    assertThat(distinctIssues[0]).isEqualTo(exc1)
    assertThat(distinctIssues[1]).isEqualTo(exc2)
  }

  @Test
  fun validateAll_interpolationNodeWithExcessInputs_doesNotThrowIndexOutOfBounds() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node = BehaviorNodeDefaults.defaultBehaviorNode(InterpolationNode::class),
            inputPortIds = listOf("value", "start", "end", "excess_1", "excess_2"),
          ),
      )
    val graph = BrushGraph(nodes = listOf(node))

    val issues = GraphValidator.validateAll(graph)

    val missingInputIssues = issues.filter {
      it.displayMessage is DisplayText.Resource &&
        it.displayMessage.resId == R.string.bg_err_interp_missing_input
    }
    assertThat(missingInputIssues).hasSize(3)
  }
}
