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

import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.EasingFunction.Linear
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import com.example.cahier.R
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GraphDataModelTest {

  @Test
  fun getVisiblePorts_singleInputNodeNoConnections_returnsAddInputPort() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(ResponseNode::class)),
      )
    val graph = BrushGraph(nodes = listOf(node))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(1)
    assertThat(ports[0].id).isEqualTo("add_input")
    assertThat(ports[0].label).isEqualTo(DisplayText.Resource(R.string.bg_port_input))
  }

  @Test
  fun getVisiblePorts_singleInputNodeWithConnections_returnsInputAndAddInputPorts() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node = BehaviorNodeDefaults.defaultBehaviorNode(ResponseNode::class),
            inputPortIds = listOf("Input"),
          ),
      )
    val sourceNode =
      GraphNode(
        id = "2",
        data = NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )
    val edge = GraphEdge(fromNodeId = "2", toNodeId = "1", toPortId = "Input")
    val graph = BrushGraph(nodes = listOf(node, sourceNode), edges = listOf(edge))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(2)
    assertThat(ports[0].label).isEqualTo(DisplayText.Resource(R.string.bg_port_input))
    assertThat(ports[0].isAddPort).isFalse()

    assertThat(ports[1].label).isEqualTo(DisplayText.Resource(R.string.bg_port_input))
    assertThat(ports[1].isAddPort).isTrue()
  }

  @Test
  fun getVisiblePorts_binaryOpNoConnections_returnsAddInputPort() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node =
              BinaryOpNode(
                BinaryOp.SUM,
                BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
                BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
              )
          ),
      )
    val graph = BrushGraph(nodes = listOf(node))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(1)
    assertThat(ports[0].id).isEqualTo("add_input")
    assertThat(ports[0].label).isEqualTo(DisplayText.Resource(R.string.bg_port_input))
  }

  @Test
  fun getVisiblePorts_binaryOpWithConnections_returnsInputsAndAddInputPorts() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node =
              BinaryOpNode(
                BinaryOp.SUM,
                BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
                BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
              ),
            inputPortIds = listOf("input_0", "input_1"),
          ),
      )
    val sourceNode =
      GraphNode(
        id = "2",
        data = NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )
    val edge = GraphEdge(fromNodeId = "2", toNodeId = "1", toPortId = "input_0")
    val graph = BrushGraph(nodes = listOf(node, sourceNode), edges = listOf(edge))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(3)
    assertThat(ports[0].id).isEqualTo("input_0")
    assertThat(ports[0].label).isEqualTo(DisplayText.Literal("A"))
    assertThat(ports[1].id).isEqualTo("input_1")
    assertThat(ports[1].label).isEqualTo(DisplayText.Literal("B"))
    assertThat(ports[2].id).isEqualTo("add_input")
    assertThat(ports[2].label).isEqualTo(DisplayText.Resource(R.string.bg_port_input))
  }

  @Test
  fun getVisiblePorts_polarTargetNoConnections_returnsAddInputPort() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(PolarTargetNode::class)),
      )
    val graph = BrushGraph(nodes = listOf(node))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(1)
    assertThat(ports[0].id).isEqualTo("add_input")
    assertThat(ports[0].label).isEqualTo(DisplayText.Resource(R.string.bg_port_input))
  }

  @Test
  fun getVisiblePorts_polarTargetWithConnections_returnsInputsAndAddInputPorts() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node = BehaviorNodeDefaults.defaultBehaviorNode(PolarTargetNode::class),
            inputPortIds = listOf("angle_0", "mag_0"),
          ),
      )
    val sourceNode1 =
      GraphNode(
        id = "2",
        data = NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )
    val sourceNode2 =
      GraphNode(
        id = "3",
        data = NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )
    val edge1 = GraphEdge(fromNodeId = "2", toNodeId = "1", toPortId = "angle_0")
    val edge2 = GraphEdge(fromNodeId = "3", toNodeId = "1", toPortId = "mag_0")
    val graph =
      BrushGraph(nodes = listOf(node, sourceNode1, sourceNode2), edges = listOf(edge1, edge2))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(3)
    assertThat(ports[0].id).isEqualTo("angle_0")
    assertThat(ports[0].label).isEqualTo(DisplayText.Resource(R.string.bg_port_angle))
    assertThat(ports[1].id).isEqualTo("mag_0")
    assertThat(ports[1].label).isEqualTo(DisplayText.Resource(R.string.bg_port_mag))
    assertThat(ports[2].id).isEqualTo("add_input")
    assertThat(ports[2].label).isEqualTo(DisplayText.Resource(R.string.bg_port_input))
  }

  @Test
  fun getVisiblePorts_paintNoConnections_returnsAddTextureAndAddColorPorts() {
    val node = GraphNode(id = "1", data = NodeData.Paint(paint = BrushPaint()))
    val graph = BrushGraph(nodes = listOf(node))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(2)
    assertThat(ports[0].id).isEqualTo("add_texture")
    assertThat(ports[0].label).isEqualTo(DisplayText.Resource(R.string.bg_port_texture))
    assertThat(ports[1].id).isEqualTo("add_color")
    assertThat(ports[1].label).isEqualTo(DisplayText.Resource(R.string.bg_port_color))
  }

  @Test
  fun getVisiblePorts_paintWithConnections_returnsPortsAndAddPorts() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Paint(
            paint = BrushPaint(),
            texturePortIds = listOf("texture_0"),
            colorPortIds = listOf("color_0"),
          ),
      )
    val textureNode = GraphNode(id = "2", data = NodeData.TextureLayer())
    val colorNode = GraphNode(id = "3", data = NodeData.ColorFunction())

    val edge1 = GraphEdge(fromNodeId = "2", toNodeId = "1", toPortId = "texture_0")
    val edge2 = GraphEdge(fromNodeId = "3", toNodeId = "1", toPortId = "color_0")

    val graph =
      BrushGraph(nodes = listOf(node, textureNode, colorNode), edges = listOf(edge1, edge2))
    val ports = node.getVisiblePorts(graph)

    assertThat(ports).hasSize(4)
    assertThat(ports[0].label).isEqualTo(DisplayText.Resource(R.string.bg_port_texture))
    assertThat(ports[1].label).isEqualTo(DisplayText.Resource(R.string.bg_port_texture))
    assertThat(ports[2].label).isEqualTo(DisplayText.Resource(R.string.bg_port_color))
    assertThat(ports[3].label).isEqualTo(DisplayText.Resource(R.string.bg_port_color))
  }

  @Test
  fun preserveEdgesOnTypeChange_binaryOpToInterpolation_edgesArePreserved() {
    val targetNodeId = "1"
    val oldData =
      NodeData.Behavior(
        node = BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class),
        inputPortIds = listOf("input_0", "input_1", "input_2"),
      )

    val sourceId1 = "2"
    val sourceId2 = "3"
    val sourceId3 = "4"

    val edge1 = GraphEdge(fromNodeId = sourceId1, toNodeId = targetNodeId, toPortId = "input_0")
    val edge2 = GraphEdge(fromNodeId = sourceId2, toNodeId = targetNodeId, toPortId = "input_1")
    val edge3 = GraphEdge(fromNodeId = sourceId3, toNodeId = targetNodeId, toPortId = "input_2")

    val edges = listOf(edge1, edge2, edge3)

    val newData =
      NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(InterpolationNode::class))

    val (finalNewData, finalEdges) =
      preserveEdgesOnTypeChange(targetNodeId, oldData, newData, edges)

    assertThat(finalEdges).hasSize(3)

    val e1 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId1 })
    val behaviorData = finalNewData as NodeData.Behavior
    assertThat(e1.toPortId).isEqualTo(behaviorData.inputPortIds[0])

    val e2 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId2 })
    assertThat(e2.toPortId).isEqualTo(behaviorData.inputPortIds[1])

    val e3 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId3 })
    assertThat(e3.toPortId).isEqualTo(behaviorData.inputPortIds[2])

    assertThat(behaviorData.inputPortIds).hasSize(3)
  }

  @Test
  fun preserveEdgesOnTypeChange_interpolationToBinaryOp_edgesArePreserved() {
    val targetNodeId = "1"
    val oldData =
      NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(InterpolationNode::class))

    val sourceId1 = "2"
    val sourceId2 = "3"
    val sourceId3 = "4"

    val edge1 = GraphEdge(fromNodeId = sourceId1, toNodeId = targetNodeId, toPortId = "Value")
    val edge2 = GraphEdge(fromNodeId = sourceId2, toNodeId = targetNodeId, toPortId = "Start")
    val edge3 = GraphEdge(fromNodeId = sourceId3, toNodeId = targetNodeId, toPortId = "End")

    val edges = listOf(edge1, edge2, edge3)

    val newData =
      NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class))

    val (finalNewData, finalEdges) =
      preserveEdgesOnTypeChange(targetNodeId, oldData, newData, edges)

    assertThat(finalEdges).hasSize(3)

    val behaviorData = finalNewData as NodeData.Behavior
    val e1 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId1 })
    assertThat(e1.toPortId).isEqualTo(behaviorData.inputPortIds[0])

    val e2 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId2 })
    assertThat(e2.toPortId).isEqualTo(behaviorData.inputPortIds[1])

    val e3 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId3 })
    assertThat(e3.toPortId).isEqualTo(behaviorData.inputPortIds[2])

    assertThat(behaviorData.inputPortIds).hasSize(3)
  }

  @Test
  fun preserveEdgesOnTypeChange_binaryOpToPolarTarget_edgesArePreserved() {
    val targetNodeId = "1"
    val oldData =
      NodeData.Behavior(
        node = BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class),
        inputPortIds = listOf("input_0", "input_1"),
      )

    val sourceId1 = "2"
    val sourceId2 = "3"

    val edge1 = GraphEdge(fromNodeId = sourceId1, toNodeId = targetNodeId, toPortId = "input_0")
    val edge2 = GraphEdge(fromNodeId = sourceId2, toNodeId = targetNodeId, toPortId = "input_1")

    val edges = listOf(edge1, edge2)

    val newData =
      NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(PolarTargetNode::class))

    val (finalNewData, finalEdges) =
      preserveEdgesOnTypeChange(targetNodeId, oldData, newData, edges)

    assertThat(finalEdges).hasSize(2)

    val behaviorData = finalNewData as NodeData.Behavior
    val e1 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId1 })
    assertThat(e1.toPortId).isEqualTo(behaviorData.inputPortIds[0])

    val e2 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId2 })
    assertThat(e2.toPortId).isEqualTo(behaviorData.inputPortIds[1])

    assertThat(behaviorData.inputPortIds).hasSize(2)
  }

  @Test
  fun preserveEdgesOnTypeChange_toTargetNode_edgesArePreserved() {
    val targetNodeId = "1"
    val oldData =
      NodeData.Behavior(
        node = BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class),
        inputPortIds = listOf("input_0", "input_1"),
      )

    val sourceId1 = "2"
    val sourceId2 = "3"

    val edge1 = GraphEdge(fromNodeId = sourceId1, toNodeId = targetNodeId, toPortId = "input_0")
    val edge2 = GraphEdge(fromNodeId = sourceId2, toNodeId = targetNodeId, toPortId = "input_1")

    val edges = listOf(edge1, edge2)

    val newData =
      NodeData.Behavior(node = BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class))

    val (finalNewData, finalEdges) =
      preserveEdgesOnTypeChange(targetNodeId, oldData, newData, edges)

    assertThat(finalEdges).hasSize(2)

    val behaviorData = finalNewData as NodeData.Behavior
    val e1 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId1 })
    assertThat(e1.toPortId).isEqualTo(behaviorData.inputPortIds[0])

    val e2 = assertNotNull(finalEdges.find { it.fromNodeId == sourceId2 })
    assertThat(e2.toPortId).isEqualTo(behaviorData.inputPortIds[1])

    assertThat(behaviorData.inputPortIds).hasSize(2)
  }

  @Test
  fun subtitles_constantNode_formatsWithDotSeparator() {
    val node = GraphNode(id = "1", data = NodeData.Behavior(node = ConstantNode(value = 1.5f)))

    val subtitles = node.data.subtitles()

    assertThat(subtitles).hasSize(1)
    val subtitle = subtitles[0]
    assertThat(assertIs<DisplayText.Literal>(subtitle).text).isEqualTo("1.50")
  }

  @Test
  fun subtitles_textureLayerNodeWithUniqueTextureName_showsNameWithoutHash() {
    val pencilA = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.TextureLayer(
            layer = TilingTexture(clientTextureId = pencilA, sizeX = 1f, sizeY = 1f)
          ),
      )

    assertThat(node.data.subtitles(setOf(pencilA))).containsExactly(DisplayText.Literal("pencil"))
  }

  @Test
  fun subtitles_textureLayerNodeWithSharedTextureName_appendsShortHash() {
    val pencilA = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val pencilB = "pencil__CAHIER_TUID__e4b43f426c4bce06"
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.TextureLayer(
            layer = TilingTexture(clientTextureId = pencilA, sizeX = 1f, sizeY = 1f)
          ),
      )

    assertThat(node.data.subtitles(setOf(pencilA, pencilB)))
      .containsExactly(DisplayText.Literal("pencil (085f)"))
  }

  @Test
  fun subtitles_responseNodePredefinedEaseInOut_returnsEasingName() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node =
              ResponseNode(
                responseCurve = Predefined.EASE_IN_OUT,
                input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
              )
          ),
      )

    assertThat(node.data.subtitles())
      .containsExactly(DisplayText.Resource(R.string.bg_easing_ease_in_out))
  }

  @Test
  fun subtitles_responseNodePredefinedLinear_returnsLinearLabel() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node =
              ResponseNode(
                responseCurve = Predefined.LINEAR,
                input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
              )
          ),
      )

    assertThat(node.data.subtitles())
      .containsExactly(DisplayText.Resource(R.string.bg_easing_linear))
  }

  @Test
  fun subtitles_responseNodeCustomLinear_returnsLinearLabel() {
    val node =
      GraphNode(
        id = "1",
        data =
          NodeData.Behavior(
            node =
              ResponseNode(
                responseCurve = Linear(emptyList()),
                input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
              )
          ),
      )

    assertThat(node.data.subtitles()).containsExactly(DisplayText.Resource(R.string.bg_tab_linear))
  }

  @Test
  fun defaultBehaviorNode_repeatedLookup_returnsSameInstance() {
    assertThat(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class))
      .isSameInstanceAs(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class))
  }
}
