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

import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.Node
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode
import com.example.cahier.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BrushFamilyConverterTest {

  private fun BrushBehavior.allNodes(): List<Node> {
    val result = mutableListOf<Node>()
    fun visit(node: Node) {
      for (input in node.inputs) {
        visit(input)
      }
      result.add(node)
    }
    for (terminal in terminalNodes) {
      visit(terminal)
    }
    return result
  }

  @Test
  fun validateAll_disabledNonOperatorNode_isIgnored() {
    val disabledNode =
      GraphNode(
        id = "target_node",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
        isDisabled = true,
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "target_node", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes = listOf(familyNode, coatNode, tipNode, paintNode, disabledNode),
        edges = edges,
      )

    val issues = GraphValidator.validateAll(graph)

    // Target node should not report errors because it is disabled.
    assertTrue(issues.none { it.nodeId == "target_node" })
  }

  @Test
  fun validateAll_disabledOperatorNodeActsAsPassThrough_succeeds() {
    val sourceNode =
      GraphNode(
        id = "source",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val dampingNode =
      GraphNode(
        id = "damping",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(DampingNode::class)),
        isDisabled = true,
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source", toNodeId = "damping", toPortId = "Input"),
        GraphEdge(fromNodeId = "damping", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(familyNode, coatNode, tipNode, paintNode, targetNode, dampingNode, sourceNode),
        edges = edges,
      )

    val issues = GraphValidator.validateAll(graph)

    // Should pass because Damping passes through!
    assertTrue(issues.none { it.severity == ValidationSeverity.ERROR })
  }

  @Test
  fun validateAll_disabledMultiInputOperatorFirstInput_succeeds() {
    val sourceNode =
      GraphNode(
        id = "source",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val binaryOpNode =
      GraphNode(
        id = "binary_op",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class)),
        isDisabled = true,
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source", toNodeId = "binary_op", toPortId = "input_0"),
        GraphEdge(fromNodeId = "binary_op", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(familyNode, coatNode, tipNode, paintNode, targetNode, binaryOpNode, sourceNode),
        edges = edges,
      )

    val issues = GraphValidator.validateAll(graph)

    assertTrue(issues.none { it.severity == ValidationSeverity.ERROR })
  }

  @Test
  fun validateAll_disabledMultiInputOperatorSecondInput_noMissingSourceError() {
    val sourceNode =
      GraphNode(
        id = "source",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val binaryOpNode =
      GraphNode(
        id = "binary_op",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class)),
        isDisabled = true,
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source", toNodeId = "binary_op", toPortId = "input_1"),
        GraphEdge(fromNodeId = "binary_op", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(familyNode, coatNode, tipNode, paintNode, targetNode, binaryOpNode, sourceNode),
        edges = edges,
      )

    val issues = GraphValidator.validateAll(graph)

    assertFalse(
      issues.any { it.message?.contains("Missing source for pass-through connection") == true }
    )
  }

  @Test
  fun validateAll_downstreamNodeDisabled_reportsUnusedOutput() {
    val sourceNode =
      GraphNode(
        id = "source",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode =
      GraphNode(
        id = "coat",
        data = NodeData.Coat(paintPortIds = listOf("paint_0")),
        isDisabled = true,
      )

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes = listOf(familyNode, coatNode, tipNode, paintNode, targetNode, sourceNode),
        edges = edges,
      )

    val issues = GraphValidator.validateAll(graph)

    assertTrue(
      issues.any {
        it.nodeId == "tip" &&
          it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_unused_output
      }
    )
    assertTrue(
      issues.any {
        it.nodeId == "paint" &&
          it.displayMessage is DisplayText.Resource &&
          it.displayMessage.resId == R.string.bg_err_unused_output
      }
    )
  }

  @Test
  fun convert_startNodeReachedMultipleTimes_duplicatesSourceNode() {
    val sourceNode =
      GraphNode(
        id = "source",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val dampingNodeA =
      GraphNode(
        id = "dampingA",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(DampingNode::class)),
      )

    val dampingNodeB =
      GraphNode(
        id = "dampingB",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(DampingNode::class)),
      )

    val binaryOpNode =
      GraphNode(
        id = "binary_op",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class)),
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source", toNodeId = "dampingA", toPortId = "Input"),
        GraphEdge(fromNodeId = "source", toNodeId = "dampingB", toPortId = "Input"),
        GraphEdge(fromNodeId = "dampingA", toNodeId = "binary_op", toPortId = "input_0"),
        GraphEdge(fromNodeId = "dampingB", toNodeId = "binary_op", toPortId = "input_1"),
        GraphEdge(fromNodeId = "binary_op", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(
            familyNode,
            coatNode,
            tipNode,
            paintNode,
            targetNode,
            binaryOpNode,
            dampingNodeA,
            dampingNodeB,
            sourceNode,
          ),
        edges = edges,
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    val tip = brushFamily.coats[0].tip
    assertEquals(1, tip.behaviors.size)
    val behavior = tip.behaviors[0]

    val sourceNodeCount = behavior.allNodes().count { it is SourceNode }
    assertEquals(2, sourceNodeCount)
  }

  @Test
  fun convert_interpolationNodeWithFullSetOfInputs_createsInterpolationNode() {
    val valueNode =
      GraphNode(
        id = "value",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val startNode = GraphNode(id = "start", data = NodeData.Behavior(ConstantNode(value = 0f)))

    val endNode = GraphNode(id = "end", data = NodeData.Behavior(ConstantNode(value = 1f)))

    val lerpNode =
      GraphNode(
        id = "lerp",
        data =
          NodeData.Behavior(
            node = BehaviorNodeDefaults.defaultBehaviorNode(InterpolationNode::class),
            inputPortIds = listOf("Value", "Start", "End"),
          ),
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "value", toNodeId = "lerp", toPortId = "Value"),
        GraphEdge(fromNodeId = "start", toNodeId = "lerp", toPortId = "Start"),
        GraphEdge(fromNodeId = "end", toNodeId = "lerp", toPortId = "End"),
        GraphEdge(fromNodeId = "lerp", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(
            familyNode,
            coatNode,
            tipNode,
            paintNode,
            targetNode,
            lerpNode,
            valueNode,
            startNode,
            endNode,
          ),
        edges = edges,
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    val tip = brushFamily.coats[0].tip
    val behavior = tip.behaviors[0]
    val nodes = behavior.allNodes()

    assertEquals(5, nodes.size)
    assertTrue(nodes[3] is InterpolationNode)
  }

  @Test
  fun convert_coatWithMultiplePaints_createsMultiplePaints() {
    val valueNode =
      GraphNode(
        id = "value",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode1 = GraphNode(id = "paint1", data = NodeData.Paint(BrushPaint()))

    val paintNode2 = GraphNode(id = "paint2", data = NodeData.Paint(BrushPaint()))

    val coatNode =
      GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0", "paint_1")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "value", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "Input"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint1", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "paint2", toNodeId = "coat", toPortId = "paint_1"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(familyNode, coatNode, tipNode, paintNode1, paintNode2, targetNode, valueNode),
        edges = edges,
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    val coat = brushFamily.coats[0]
    assertEquals(2, coat.paintPreferences.size)
  }

  @Test
  fun convert_coatWithDisabledPaint_leavesOutDisabledPaint() {
    val graph =
      BrushGraph(
        nodes =
          listOf(
            GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0"))),
            GraphNode(
              id = "coat",
              data = NodeData.Coat(paintPortIds = listOf("paint_0", "paint_1")),
            ),
            GraphNode(id = "tip", data = NodeData.Tip(tip = BrushTip())),
            GraphNode(id = "paint1", data = NodeData.Paint(BrushPaint())),
            GraphNode(id = "paint2", data = NodeData.Paint(BrushPaint()), isDisabled = true),
          ),
        edges =
          listOf(
            GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
            GraphEdge(fromNodeId = "paint1", toNodeId = "coat", toPortId = "paint_0"),
            GraphEdge(fromNodeId = "paint2", toNodeId = "coat", toPortId = "paint_1"),
            GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
          ),
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    assertEquals(1, brushFamily.coats[0].paintPreferences.size)
  }

  @Test
  fun createCoat_onlyPaintIsDisabled_throwsGraphValidationException() {
    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))
    val graph =
      BrushGraph(
        nodes =
          listOf(
            coatNode,
            GraphNode(id = "tip", data = NodeData.Tip(tip = BrushTip())),
            GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()), isDisabled = true),
          ),
        edges =
          listOf(
            GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
            GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
          ),
      )

    assertThrows(GraphValidationException::class.java) {
      BrushFamilyConverter.createCoat(coatNode, graph)
    }
  }

  @Test
  fun convert_tipWithMultipleBehaviors_createsMultipleBehaviors() {
    val valueNode1 =
      GraphNode(
        id = "value1",
        data =
          NodeData.Behavior(
            SourceNode(
              source = Source.NORMALIZED_PRESSURE,
              sourceValueRangeStart = 0f,
              sourceValueRangeEnd = 1f,
            )
          ),
      )

    val targetNode1 =
      GraphNode(
        id = "target1",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val valueNode2 =
      GraphNode(
        id = "value2",
        data =
          NodeData.Behavior(
            SourceNode(
              source = Source.TILT_IN_RADIANS,
              sourceValueRangeStart = 0f,
              sourceValueRangeEnd = 1f,
            )
          ),
      )

    val targetNode2 =
      GraphNode(
        id = "target2",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("0", "1")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "value1", toNodeId = "target1", toPortId = "Input"),
        GraphEdge(fromNodeId = "target1", toNodeId = "tip", toPortId = "0"),
        GraphEdge(fromNodeId = "value2", toNodeId = "target2", toPortId = "Input"),
        GraphEdge(fromNodeId = "target2", toNodeId = "tip", toPortId = "1"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(
            familyNode,
            coatNode,
            tipNode,
            paintNode,
            targetNode1,
            targetNode2,
            valueNode1,
            valueNode2,
          ),
        edges = edges,
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    val tip = brushFamily.coats[0].tip
    assertEquals(2, tip.behaviors.size)
  }

  @Test
  fun convert_binaryOpWithMultipleInputs_chainsInputs() {
    val sourceNode1 =
      GraphNode(
        id = "source1",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val sourceNode2 =
      GraphNode(
        id = "source2",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val sourceNode3 =
      GraphNode(
        id = "source3",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val binaryOpNode =
      GraphNode(
        id = "binOp",
        data =
          NodeData.Behavior(
            node = BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class),
            inputPortIds = listOf("input_0", "input_1", "input_2"),
          ),
      )

    val targetNode =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("Input")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source1", toNodeId = "binOp", toPortId = "input_0"),
        GraphEdge(fromNodeId = "source2", toNodeId = "binOp", toPortId = "input_1"),
        GraphEdge(fromNodeId = "source3", toNodeId = "binOp", toPortId = "input_2"),
        GraphEdge(fromNodeId = "binOp", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "Input"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(
            familyNode,
            coatNode,
            tipNode,
            paintNode,
            targetNode,
            binaryOpNode,
            sourceNode1,
            sourceNode2,
            sourceNode3,
          ),
        edges = edges,
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    val coat = brushFamily.coats[0]
    val tip = coat.tip

    assertEquals(1, tip.behaviors.size)
    val behavior = tip.behaviors[0]
    val nodes = behavior.allNodes()
    assertEquals(6, nodes.size)

    assertTrue(nodes[0] is SourceNode)
    assertTrue(nodes[1] is SourceNode)
    assertTrue(nodes[2] is BinaryOpNode)
    assertTrue(nodes[3] is SourceNode)
    assertTrue(nodes[4] is BinaryOpNode)
    assertTrue(nodes[5] is TargetNode)
  }

  @Test
  fun convert_passThroughWithMultipleInputs_propagatesInputs() {
    val source1 =
      GraphNode(
        id = "source1",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val source2 =
      GraphNode(
        id = "source2",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val disabledResponse =
      GraphNode(
        id = "disabled_response",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class)),
        isDisabled = true,
      )

    val target =
      GraphNode(
        id = "target",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("Input")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source1", toNodeId = "disabled_response", toPortId = "input_0"),
        GraphEdge(fromNodeId = "source2", toNodeId = "disabled_response", toPortId = "input_1"),
        GraphEdge(fromNodeId = "disabled_response", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "Input"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes =
          listOf(
            familyNode,
            coatNode,
            tipNode,
            paintNode,
            target,
            disabledResponse,
            source1,
            source2,
          ),
        edges = edges,
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    val coat = brushFamily.coats[0]
    val tip = coat.tip

    assertEquals(2, tip.behaviors.size)

    val nodes1 = tip.behaviors[0].allNodes()
    val nodes2 = tip.behaviors[1].allNodes()

    assertEquals(2, nodes1.size)
    assertEquals(2, nodes2.size)

    assertTrue(nodes1[0] is SourceNode)
    assertTrue(nodes1[1] is TargetNode)

    assertTrue(nodes2[0] is SourceNode)
    assertTrue(nodes2[1] is TargetNode)
  }

  @Test
  fun convert_targetNodeWithComment_serializesCommentToBehavior() {
    val sourceNode =
      GraphNode(
        id = "source",
        data = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class)),
      )

    val targetNode =
      GraphNode(
        id = "target",
        data =
          NodeData.Behavior(
            node = BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class),
            developerComment = "Target Metadata Comment",
          ),
      )

    val tipNode =
      GraphNode(
        id = "tip",
        data = NodeData.Tip(tip = BrushTip(), behaviorPortIds = listOf("behavior_0")),
      )

    val paintNode = GraphNode(id = "paint", data = NodeData.Paint(BrushPaint()))

    val coatNode = GraphNode(id = "coat", data = NodeData.Coat(paintPortIds = listOf("paint_0")))

    val familyNode =
      GraphNode(id = "family", data = NodeData.Family(coatPortIds = listOf("coat_0")))

    val edges =
      listOf(
        GraphEdge(fromNodeId = "source", toNodeId = "target", toPortId = "Input"),
        GraphEdge(fromNodeId = "target", toNodeId = "tip", toPortId = "behavior_0"),
        GraphEdge(fromNodeId = "tip", toNodeId = "coat", toPortId = "tip"),
        GraphEdge(fromNodeId = "paint", toNodeId = "coat", toPortId = "paint_0"),
        GraphEdge(fromNodeId = "coat", toNodeId = "family", toPortId = "coat_0"),
      )

    val graph =
      BrushGraph(
        nodes = listOf(familyNode, coatNode, tipNode, paintNode, targetNode, sourceNode),
        edges = edges,
      )

    val brushFamily = BrushFamilyConverter.convert(graph)

    val tip = brushFamily.coats[0].tip
    assertEquals(1, tip.behaviors.size)
    assertEquals("Target Metadata Comment", tip.behaviors[0].developerComment)
  }
}
