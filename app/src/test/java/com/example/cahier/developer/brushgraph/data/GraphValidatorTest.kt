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

import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction.HueOffset
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.OutOfRange
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TargetNode.Target
import com.example.cahier.R
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GraphValidatorTest {

  /** Returns the graph of a brush with one paint that has a texture layer for each texture ID. */
  private fun graphWithTextureLayers(vararg textureIds: String): BrushGraph =
    BrushGraphConverter.fromBrushFamily(
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              textureIds.mapIndexed { index, textureId ->
                // Give each layer a different size, so that layers with the same texture stay
                // separate nodes.
                TilingTexture(clientTextureId = textureId, sizeX = index + 1f, sizeY = 1f)
              }
          )
      )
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

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun validateAll_activeNodeExceedsTargetVersion_reportsError() {
    val family = GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))
    val coat = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))
    val tip = GraphNode(id = "tip", data = NodeData.Tip(BrushTip()))
    val paint =
      GraphNode(id = "paint", data = NodeData.Paint(BrushPaint(), colorPortIds = listOf("color_0")))
    val hueOffset = GraphNode(id = "color", data = NodeData.ColorFunction(HueOffset(45f)))
    val graph =
      BrushGraph(
        nodes = listOf(family, coat, tip, paint, hueOffset),
        edges =
          listOf(
            GraphEdge("coat", "family", "coat_0"),
            GraphEdge("tip", "coat", "tip"),
            GraphEdge("paint", "coat", "paint_0"),
            GraphEdge("color", "paint", "color_0"),
          ),
        targetVersion = Version.V1,
      )

    val versionIssues =
      GraphValidator.validateAll(graph).filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_version_incompatible
      }
    assertThat(versionIssues).hasSize(1)
    assertThat(versionIssues[0].nodeId).isEqualTo("color")
    assertThat(versionIssues[0].severity).isEqualTo(ValidationSeverity.ERROR)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun validateAll_orphanedNodeExceedsTargetVersion_reportsWarning() {
    val family = GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))
    val coat = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))
    val tip = GraphNode(id = "tip", data = NodeData.Tip(BrushTip()))
    val paint = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))
    val orphanedHueOffset = GraphNode(id = "orphan", data = NodeData.ColorFunction(HueOffset(45f)))
    val graph =
      BrushGraph(
        nodes = listOf(family, coat, tip, paint, orphanedHueOffset),
        edges =
          listOf(
            GraphEdge("coat", "family", "coat_0"),
            GraphEdge("tip", "coat", "tip"),
            GraphEdge("paint", "coat", "paint_0"),
          ),
        targetVersion = Version.V0,
      )

    val versionIssues =
      GraphValidator.validateAll(graph).filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_version_incompatible
      }
    assertThat(versionIssues).hasSize(1)
    assertThat(versionIssues[0].nodeId).isEqualTo("orphan")
    assertThat(versionIssues[0].severity).isEqualTo(ValidationSeverity.WARNING)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun validateAll_disabledNodeExceedsTargetVersion_reportsNoVersionIssue() {
    val family = GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))
    val coat = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))
    val tip = GraphNode(id = "tip", data = NodeData.Tip(BrushTip()))
    val paint = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))
    val disabledHueOffset =
      GraphNode(id = "color", data = NodeData.ColorFunction(HueOffset(45f)), isDisabled = true)
    val graph =
      BrushGraph(
        nodes = listOf(family, coat, tip, paint, disabledHueOffset),
        edges =
          listOf(
            GraphEdge("coat", "family", "coat_0"),
            GraphEdge("tip", "coat", "tip"),
            GraphEdge("paint", "coat", "paint_0"),
          ),
        targetVersion = Version.V0,
      )

    val versionIssues =
      GraphValidator.validateAll(graph).filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_version_incompatible
      }
    assertThat(versionIssues).isEmpty()
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun validateAll_nodeWithinTargetVersion_reportsNoVersionIssue() {
    val family = GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))
    val coat = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))
    val tip = GraphNode(id = "tip", data = NodeData.Tip(BrushTip()))
    val paint =
      GraphNode(id = "paint", data = NodeData.Paint(BrushPaint(), colorPortIds = listOf("color_0")))
    val hueOffset = GraphNode(id = "color", data = NodeData.ColorFunction(HueOffset(45f)))
    val graph =
      BrushGraph(
        nodes = listOf(family, coat, tip, paint, hueOffset),
        edges =
          listOf(
            GraphEdge("coat", "family", "coat_0"),
            GraphEdge("tip", "coat", "tip"),
            GraphEdge("paint", "coat", "paint_0"),
            GraphEdge("color", "paint", "color_0"),
          ),
        targetVersion = Version.V2,
      )

    val versionIssues =
      GraphValidator.validateAll(graph).filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_version_incompatible
      }
    assertThat(versionIssues).isEmpty()
  }

  @Test
  fun validateAll_v1SourceOnSecondPortOfDisabledBinaryOp_reportsError() {
    val family = GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))
    val coat = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))
    val tip =
      GraphNode(id = "tip", data = NodeData.Tip(BrushTip(), behaviorPortIds = listOf("beh_0")))
    val paint = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))
    val target =
      GraphNode(
        id = "target",
        data =
          NodeData.Behavior(
            TargetNode(
              target = Target.WIDTH_MULTIPLIER,
              targetModifierRangeStart = 0.5f,
              targetModifierRangeEnd = 1.5f,
              input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
            ),
            inputPortIds = listOf("in_0"),
          ),
      )
    val disabledBinaryOp =
      GraphNode(
        id = "binop",
        data =
          NodeData.Behavior(
            BinaryOpNode(
              operation = BinaryOp.SUM,
              firstInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
              secondInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
            ),
            inputPortIds = listOf("in_0", "in_1"),
          ),
        isDisabled = true,
      )
    val v0Source =
      GraphNode(
        id = "src_v0",
        data =
          NodeData.Behavior(
            SourceNode(
              source = Source.NORMALIZED_PRESSURE,
              sourceValueRangeStart = 0f,
              sourceValueRangeEnd = 1f,
              sourceOutOfRangeBehavior = OutOfRange.CLAMP,
            )
          ),
      )
    val v1Source =
      GraphNode(
        id = "src_v1",
        data =
          NodeData.Behavior(
            SourceNode(
              source = Source.TIME_SINCE_STROKE_END_IN_SECONDS,
              sourceValueRangeStart = 0f,
              sourceValueRangeEnd = 1f,
              sourceOutOfRangeBehavior = OutOfRange.CLAMP,
            )
          ),
      )
    val graph =
      BrushGraph(
        nodes = listOf(family, coat, tip, paint, target, disabledBinaryOp, v0Source, v1Source),
        edges =
          listOf(
            GraphEdge("coat", "family", "coat_0"),
            GraphEdge("tip", "coat", "tip"),
            GraphEdge("paint", "coat", "paint_0"),
            GraphEdge("target", "tip", "beh_0"),
            GraphEdge("binop", "target", "in_0"),
            GraphEdge("src_v0", "binop", "in_0"),
            GraphEdge("src_v1", "binop", "in_1"),
          ),
        targetVersion = Version.V0,
      )

    assertThat(graph.calculateMinimumRequiredVersion()).isEqualTo(Version.V1)
    val versionIssues =
      GraphValidator.validateAll(graph).filter {
        it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_version_incompatible
      }
    assertThat(versionIssues).hasSize(1)
    assertThat(versionIssues[0].nodeId).isEqualTo("src_v1")
    assertThat(versionIssues[0].severity).isEqualTo(ValidationSeverity.ERROR)
  }

  @Test
  fun validateAll_activeLayerUsesTextureThatIsNotStored_reportsWarningOnLayer() {
    val graph = graphWithTextureLayers("grain__CAHIER_TUID__085f5d1ec8042e62")

    val issues = GraphValidator.validateAll(graph) { it == "pencil__CAHIER_TUID__e4b43f426c4bce06" }

    val layerNodeId = graph.nodes.single { it.data is NodeData.TextureLayer }.id
    assertThat(issues)
      .containsExactly(
        GraphValidationException(
          displayMessage =
            DisplayText.Resource(R.string.bg_warn_texture_not_loaded, listOf("grain")),
          nodeId = layerNodeId,
          severity = ValidationSeverity.WARNING,
        )
      )
  }

  @Test
  fun validateAll_activeLayerHasEmptyTextureId_reportsNoTextureWarningOnLayer() {
    val graph = graphWithTextureLayers("")

    val issues = GraphValidator.validateAll(graph) { false }

    val layerNodeId = graph.nodes.single { it.data is NodeData.TextureLayer }.id
    assertThat(issues)
      .containsExactly(
        GraphValidationException(
          displayMessage = DisplayText.Resource(R.string.bg_warn_texture_layer_no_texture),
          nodeId = layerNodeId,
          severity = ValidationSeverity.WARNING,
        )
      )
  }

  @Test
  fun validateAll_activeLayerUsesStoredTexture_reportsNoIssue() {
    val graph = graphWithTextureLayers("grain__CAHIER_TUID__085f5d1ec8042e62")

    val issues = GraphValidator.validateAll(graph) { it == "grain__CAHIER_TUID__085f5d1ec8042e62" }

    assertThat(issues).isEmpty()
  }

  @Test
  fun validateAll_unconnectedLayerUsesTextureThatIsNotStored_reportsNoMissingTextureWarning() {
    val unconnectedLayer =
      GraphNode(
        id = "unconnected",
        data =
          NodeData.TextureLayer(
            TilingTexture(
              clientTextureId = "grain__CAHIER_TUID__085f5d1ec8042e62",
              sizeX = 1f,
              sizeY = 1f,
            )
          ),
      )
    val graph = BrushGraph(nodes = listOf(unconnectedLayer))

    val issues = GraphValidator.validateAll(graph) { false }

    assertThat(
        issues.filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_warn_texture_not_loaded
        }
      )
      .isEmpty()
  }

  @Test
  fun validateAll_isTextureStoredNotGiven_reportsNoMissingTextureWarning() {
    val graph = graphWithTextureLayers("grain__CAHIER_TUID__085f5d1ec8042e62")

    val issues = GraphValidator.validateAll(graph)

    assertThat(issues).isEmpty()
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
    assertThat(textureLayerNodeIds).hasSize(2)
    assertThat(
        issues
          .filter {
            it.displayMessage is DisplayText.Resource &&
              it.displayMessage.resId == R.string.bg_err_texture_name_conflict
          }
          .toSet()
      )
      .isEqualTo(
        textureLayerNodeIds
          .map {
            GraphValidationException(
              displayMessage =
                DisplayText.Resource(
                  R.string.bg_err_texture_name_conflict,
                  listOf("pencil", DisplayText.Resource(R.string.bg_copy_texture_as)),
                ),
              nodeId = it,
              severity = ValidationSeverity.ERROR,
            )
          }
          .toSet()
      )
  }

  @Test
  fun validateAll_someLayersUseDifferentTexturesWithSameName_reportsErrorOnlyOnThoseLayers() {
    val graph =
      graphWithTextureLayers(
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
        "pencil__CAHIER_TUID__e4b43f426c4bce06",
        "emoji-heart__CAHIER_TUID__1111222233334444",
      )

    val issues = GraphValidator.validateAll(graph)

    val firstPencilNodeId =
      graph.nodes
        .single {
          (it.data as? NodeData.TextureLayer)?.layer?.clientTextureId ==
            "pencil__CAHIER_TUID__085f5d1ec8042e62"
        }
        .id
    val secondPencilNodeId =
      graph.nodes
        .single {
          (it.data as? NodeData.TextureLayer)?.layer?.clientTextureId ==
            "pencil__CAHIER_TUID__e4b43f426c4bce06"
        }
        .id
    val conflictNodeIds =
      issues
        .filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_err_texture_name_conflict
        }
        .map { it.nodeId }
    assertThat(conflictNodeIds).containsExactly(firstPencilNodeId, secondPencilNodeId)
  }

  @Test
  fun validateAll_layersUseIdWithoutHashAndIdWithHashOfSameName_reportsErrorOnEachLayer() {
    val graph = graphWithTextureLayers("pencil", "pencil__CAHIER_TUID__085f5d1ec8042e62")

    val issues = GraphValidator.validateAll(graph)

    assertThat(
        issues.filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_err_texture_name_conflict
        }
      )
      .hasSize(2)
  }

  @Test
  fun validateAll_conflictingLayerUsesTextureThatIsNotStored_reportsErrorAndWarningOnLayer() {
    val graph =
      graphWithTextureLayers(
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
        "pencil__CAHIER_TUID__e4b43f426c4bce06",
      )

    val issues = GraphValidator.validateAll(graph) { it == "pencil__CAHIER_TUID__e4b43f426c4bce06" }

    val missingTextureLayerNodeId =
      graph.nodes
        .single {
          (it.data as? NodeData.TextureLayer)?.layer?.clientTextureId ==
            "pencil__CAHIER_TUID__085f5d1ec8042e62"
        }
        .id
    assertThat(issues.filter { it.nodeId == missingTextureLayerNodeId })
      .containsExactly(
        GraphValidationException(
          displayMessage =
            DisplayText.Resource(R.string.bg_warn_texture_not_loaded, listOf("pencil")),
          nodeId = missingTextureLayerNodeId,
          severity = ValidationSeverity.WARNING,
        ),
        GraphValidationException(
          displayMessage =
            DisplayText.Resource(
              R.string.bg_err_texture_name_conflict,
              listOf("pencil", DisplayText.Resource(R.string.bg_copy_texture_as)),
            ),
          nodeId = missingTextureLayerNodeId,
          severity = ValidationSeverity.ERROR,
        ),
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

    assertThat(graph.nodes.filter { it.data is NodeData.TextureLayer }).hasSize(2)
    assertThat(
        issues.filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_err_texture_name_conflict
        }
      )
      .isEmpty()
  }

  @Test
  fun validateAll_layersUseTexturesWithDifferentNames_reportsNoTextureNameConflict() {
    val graph =
      graphWithTextureLayers(
        "pencil__CAHIER_TUID__085f5d1ec8042e62",
        "emoji-heart__CAHIER_TUID__1111222233334444",
      )

    val issues = GraphValidator.validateAll(graph)

    assertThat(
        issues.filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_err_texture_name_conflict
        }
      )
      .isEmpty()
  }

  @Test
  fun validateAll_unconnectedLayerUsesDifferentTextureWithSameName_reportsNoTextureNameConflict() {
    val connectedGraph = graphWithTextureLayers("pencil__CAHIER_TUID__085f5d1ec8042e62")
    val unconnectedLayer =
      GraphNode(
        id = "unconnected",
        data =
          NodeData.TextureLayer(
            TilingTexture(
              clientTextureId = "pencil__CAHIER_TUID__e4b43f426c4bce06",
              sizeX = 1f,
              sizeY = 1f,
            )
          ),
      )
    val graph = connectedGraph.copy(nodes = connectedGraph.nodes + unconnectedLayer)

    val issues = GraphValidator.validateAll(graph)

    assertThat(
        issues.filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_err_texture_name_conflict
        }
      )
      .isEmpty()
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

    assertThat(
        issues.filter {
          it.displayMessage is DisplayText.Resource &&
            it.displayMessage.resId == R.string.bg_err_texture_name_conflict
        }
      )
      .isEmpty()
  }
}
