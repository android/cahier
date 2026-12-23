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

import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction.HueOffset
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.EasingFunction.Linear
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.IntegralNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.OutOfRange
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TargetNode.Target
import com.example.cahier.R
import com.google.common.truth.Truth.assertThat
import java.lang.reflect.Modifier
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

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun calculateMinimumRequiredVersion_perNodeData_matchesInkVersions() {
    assertThat(NodeData.Family().calculateMinimumRequiredVersion()).isEqualTo(Version.V0)
    assertThat(NodeData.Coat().calculateMinimumRequiredVersion()).isEqualTo(Version.V0)
    assertThat(NodeData.Tip(BrushTip()).calculateMinimumRequiredVersion()).isEqualTo(Version.V0)
    assertThat(NodeData.Paint(BrushPaint()).calculateMinimumRequiredVersion()).isEqualTo(Version.V0)
    assertThat(NodeData.ColorFunction(HueOffset(10f)).calculateMinimumRequiredVersion())
      .isEqualTo(Version.V2)
    assertThat(
        NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(IntegralNode::class))
          .calculateMinimumRequiredVersion()
      )
      .isEqualTo(Version.V1)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun calculateMinimumRequiredVersion_activeGraph_matchesConvertedBrushFamily() {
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
      )

    assertThat(graph.calculateMinimumRequiredVersion()).isEqualTo(Version.V2)
    assertThat(graph.calculateMinimumRequiredVersion())
      .isEqualTo(BrushFamilyConverter.convert(graph).calculateMinimumRequiredVersion())
  }

  @Test
  fun calculateMinimumRequiredVersion_ignoresOrphanedAndDisabledNodes() {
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
    val disabledIntegral =
      GraphNode(
        id = "integral",
        data =
          NodeData.Behavior(
            IntegralNode(
              integrateOver = ProgressDomain.DISTANCE_IN_CENTIMETERS,
              integralValueRangeStart = 0f,
              integralValueRangeEnd = 1f,
              integralOutOfRangeBehavior = OutOfRange.CLAMP,
              input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
            ),
            inputPortIds = listOf("in_0"),
          ),
        isDisabled = true,
      )
    val source =
      GraphNode(
        id = "source",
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
    @OptIn(ExperimentalInkCustomBrushApi::class)
    val orphanedHueOffset = GraphNode(id = "orphan", data = NodeData.ColorFunction(HueOffset(45f)))

    val graph =
      BrushGraph(
        nodes =
          listOf(family, coat, tip, paint, target, disabledIntegral, source, orphanedHueOffset),
        edges =
          listOf(
            GraphEdge("coat", "family", "coat_0"),
            GraphEdge("tip", "coat", "tip"),
            GraphEdge("paint", "coat", "paint_0"),
            GraphEdge("target", "tip", "beh_0"),
            GraphEdge("integral", "target", "in_0"),
            GraphEdge("source", "integral", "in_0"),
          ),
      )

    assertThat(graph.calculateMinimumRequiredVersion()).isEqualTo(Version.V0)
  }

  @Test
  fun versionDisplayStringRId_eachVersionHasUniqueStringResource() {
    val allVersions =
      Version::class
        .java
        .declaredFields
        .filter { Modifier.isStatic(it.modifiers) && it.type == Version::class.java }
        .map { it.get(null) as Version }
        .toSet()

    val resIds = allVersions.map { it.displayStringRId() }
    assertThat(resIds).containsNoDuplicates()
    assertThat(resIds).doesNotContain(R.string.bg_node_unknown)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun calculateMinimumRequiredVersion_convertedPaintWithRemovedColorFunction_dropsToV0() {
    val family =
      BrushFamily(
        coats =
          listOf(
            BrushCoat(
              tip = BrushTip(),
              paintPreferences = listOf(BrushPaint(colorFunctions = listOf(HueOffset(45f)))),
            )
          )
      )
    val convertedGraph = BrushGraphConverter.fromBrushFamily(family)
    val graphWithColorFunctionDisabled =
      convertedGraph.copy(
        nodes =
          convertedGraph.nodes.map { node ->
            if (node.data is NodeData.ColorFunction) node.copy(isDisabled = true) else node
          }
      )

    val paintNode = graphWithColorFunctionDisabled.nodes.first { it.data is NodeData.Paint }
    assertThat(paintNode.data.calculateMinimumRequiredVersion()).isEqualTo(Version.V0)
    assertThat(graphWithColorFunctionDisabled.calculateMinimumRequiredVersion())
      .isEqualTo(Version.V0)
  }

  @Test
  fun brushName_graphWithFamilyNode_returnsFamilyName() {
    val graph =
      BrushGraph(nodes = listOf(GraphNode(id = "family", data = NodeData.Family(name = "Marker"))))

    assertThat(graph.brushName).isEqualTo("Marker")
  }

  @Test
  fun withBrushName_graphWithFamilyNode_updatesFamilyNameAndKeepsOtherNodes() {
    val coatNode = GraphNode(id = "coat", data = NodeData.Coat())
    val graph =
      BrushGraph(
        nodes = listOf(GraphNode(id = "family", data = NodeData.Family(name = "Old")), coatNode)
      )

    val renamed = graph.withBrushName("New")

    assertThat(renamed.brushName).isEqualTo("New")
    assertThat(renamed.nodes.single { it.id == "coat" }).isEqualTo(coatNode)
  }

  @Test
  fun brushName_graphWithoutFamilyNode_isEmpty() {
    val graph = BrushGraph(nodes = listOf(GraphNode(id = "coat", data = NodeData.Coat())))

    assertThat(graph.brushName).isEmpty()
  }

  @Test
  fun withBrushName_graphWithoutFamilyNode_returnsEqualGraph() {
    val graph = BrushGraph(nodes = listOf(GraphNode(id = "coat", data = NodeData.Coat())))

    assertThat(graph.withBrushName("Name")).isEqualTo(graph)
  }
}
