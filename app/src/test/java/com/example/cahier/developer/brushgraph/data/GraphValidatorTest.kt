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

import com.example.cahier.R
import ink.proto.BrushBehavior as ProtoBrushBehavior
import ink.proto.BrushBehaviorKt
import ink.proto.BrushPaintKt
import ink.proto.brushCoat
import ink.proto.brushFamily
import ink.proto.brushPaint
import ink.proto.brushTip
import org.junit.Assert.assertEquals
import org.junit.Test

class GraphValidatorTest {

  /** Returns the graph of a brush with one paint that has a texture layer for each texture ID. */
  private fun graphWithTextureLayers(vararg textureIds: String): BrushGraph =
    BrushGraphConverter.fromProtoBrushFamily(
      brushFamily {
        coats += brushCoat {
          tip = brushTip {}
          paintPreferences += brushPaint {
            for ((index, textureId) in textureIds.withIndex()) {
              textureLayers += BrushPaintKt.textureLayer {
                clientTextureId = textureId
                // Give each layer a different size, so that layers with the same texture stay
                // separate nodes.
                sizeX = index + 1f
              }
            }
          }
        }
      }
    )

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

    assertEquals(2, distinctIssues.size)
    assertEquals(exc1, distinctIssues[0])
    assertEquals(exc2, distinctIssues[1])
  }

  @Test
  fun validateAll_interpolationNodeWithExcessInputs_doesNotThrowIndexOutOfBounds() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node =
              BrushBehaviorKt.node {
                interpolationNode = ProtoBrushBehavior.InterpolationNode.getDefaultInstance()
              },
            inputPortIds = listOf("value", "start", "end", "excess_1", "excess_2"),
          ),
      )
    val graph = BrushGraph(nodes = listOf(node))

    val issues = GraphValidator.validateAll(graph)

    val missingInputIssues = issues.filter {
      it.displayMessage is DisplayText.Resource &&
        it.displayMessage.resId == R.string.bg_err_interp_missing_input
    }
    assertEquals(3, missingInputIssues.size)
  }

  @Test
  fun validateAll_sourceRangeEqual_producesMessageWithoutNestedLists() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node =
              BrushBehaviorKt.node {
                sourceNode = BrushBehaviorKt.sourceNode {
                  sourceValueRangeStart = 1.0f
                  sourceValueRangeEnd = 1.0f
                }
              }
          ),
      )
    val graph = BrushGraph(nodes = listOf(node))

    val issues = GraphValidator.validateAll(graph)

    val rangeIssues = issues.filter {
      it.displayMessage is DisplayText.Resource &&
        it.displayMessage.resId == R.string.bg_err_source_range_equal
    }
    assertEquals(1, rangeIssues.size)

    val displayMessage = rangeIssues[0].displayMessage as DisplayText.Resource
    assertEquals(1, displayMessage.args.size)

    val arg = displayMessage.args[0]
    assert(arg is DisplayText)
  }

  @Test
  fun validateAll_layersUseDifferentTexturesWithSameName_reportsErrorOnEachLayer() {
    val graph =
      graphWithTextureLayers(
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
        "pencil__CAHIER_TUID__e4b43f426c4bce06",
      )

    val issues = GraphValidator.validateAll(graph)

    val textureLayerNodeIds = graph.nodes.filter { it.data is NodeData.TextureLayer }.map { it.id }
    assertEquals(2, textureLayerNodeIds.size)
    assertEquals(
      textureLayerNodeIds
        .map {
          GraphValidationException(
            displayMessage =
              DisplayText.Resource(R.string.bg_err_texture_name_conflict, listOf("pencil")),
            nodeId = it,
            severity = ValidationSeverity.ERROR,
          )
        }
        .toSet(),
      issues
        .filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_err_texture_name_conflict
        }
        .toSet(),
    )
  }

  @Test
  fun validateAll_layersUseSameTexture_reportsNoTextureNameConflict() {
    val graph =
      graphWithTextureLayers(
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
      )

    val issues = GraphValidator.validateAll(graph)

    assertEquals(2, graph.nodes.count { it.data is NodeData.TextureLayer })
    assertEquals(
      emptyList<GraphValidationException>(),
      issues.filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_texture_name_conflict
      },
    )
  }

  @Test
  fun validateAll_layersUseTexturesWithDifferentNames_reportsNoTextureNameConflict() {
    val graph =
      graphWithTextureLayers(
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
        "emoji-heart__CAHIER_TUID__1111222233334444",
      )

    val issues = GraphValidator.validateAll(graph)

    assertEquals(
      emptyList<GraphValidationException>(),
      issues.filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_texture_name_conflict
      },
    )
  }

  @Test
  fun validateAll_unconnectedLayerUsesDifferentTextureWithSameName_reportsNoTextureNameConflict() {
    val connectedGraph = graphWithTextureLayers("pencil__CAHIER_TUID__085f5d1ec8042e62")
    val unconnectedLayer =
      GraphNode(
        id = "unconnected",
        data =
          NodeData.TextureLayer(
            BrushPaintKt.textureLayer { clientTextureId = "pencil__CAHIER_TUID__e4b43f426c4bce06" }
          ),
      )
    val graph = connectedGraph.copy(nodes = connectedGraph.nodes + unconnectedLayer)

    val issues = GraphValidator.validateAll(graph)

    assertEquals(
      emptyList<GraphValidationException>(),
      issues.filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_texture_name_conflict
      },
    )
  }

  @Test
  fun validateAll_disabledLayerUsesDifferentTextureWithSameName_reportsNoTextureNameConflict() {
    val enabledGraph =
      graphWithTextureLayers(
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
        "pencil__CAHIER_TUID__e4b43f426c4bce06",
      )
    val graph =
      enabledGraph.copy(
        nodes =
          enabledGraph.nodes.map { node ->
            val isSecondLayer =
              (node.data as? NodeData.TextureLayer)?.layer?.clientTextureId ==
                "pencil__CAHIER_TUID__e4b43f426c4bce06"
            if (isSecondLayer) node.copy(isDisabled = true) else node
          }
      )

    val issues = GraphValidator.validateAll(graph)

    assertEquals(
      emptyList<GraphValidationException>(),
      issues.filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_texture_name_conflict
      },
    )
  }
}
