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
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.IntegralNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.Node
import androidx.ink.brush.behavior.NoiseNode
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TerminalNode
import androidx.ink.brush.behavior.ToolTypeFilterNode
import androidx.ink.brush.behavior.ValueNode
import com.example.cahier.R

private class ConversionContext(
  val graph: BrushGraph,
  val nodesById: Map<String, GraphNode>,
  val edgesByToNode: Map<String, List<GraphEdge>>,
  val behaviorCache: MutableMap<String, List<Node>> = mutableMapOf(),
)

/** Utility to convert a [BrushGraph] data model into a functional [BrushFamily] object. */
object BrushFamilyConverter {

  /**
   * Converts a [BrushGraph] into a [BrushFamily].
   *
   * @throws IllegalStateException if the graph is invalid.
   */
  @OptIn(ExperimentalInkCustomBrushApi::class)
  fun convert(graph: BrushGraph): BrushFamily {
    val issues = GraphValidator.validateAll(graph)
    val criticalErrors = issues.filter { it.severity == ValidationSeverity.ERROR }
    if (criticalErrors.isNotEmpty()) {
      throw criticalErrors.first()
    }

    val nodesById = graph.nodes.associateBy { it.id }
    val edgesByToNode = graph.edges.filter { !it.isDisabled }.groupBy { it.toNodeId }
    val context = ConversionContext(graph, nodesById, edgesByToNode)

    val familyNode = graph.nodes.first { it.data is NodeData.Family }
    val familyData = familyNode.data as NodeData.Family

    val coatEdges = context.edgesByToNode[familyNode.id] ?: emptyList()
    val sortedCoatEdges =
      familyData.coatPortIds.mapNotNull { portId -> coatEdges.find { it.toPortId == portId } }
    if (sortedCoatEdges.isEmpty()) {
      throw GraphValidationException(
        displayMessage = DisplayText.Resource(R.string.bg_err_family_no_coat),
        nodeId = familyNode.id,
      )
    }

    val coats = sortedCoatEdges.mapNotNull { edge ->
      val coatNode =
        context.nodesById[edge.fromNodeId]
          ?: throw GraphValidationException(
            displayMessage =
              DisplayText.Resource(R.string.bg_err_coat_node_not_found, listOf(edge.fromNodeId))
          )
      if (coatNode.isDisabled) null else createCoat(coatNode, context)
    }

    return BrushFamily(
      coats = coats,
      inputModel = familyData.inputModel,
      clientBrushFamilyId = familyData.clientBrushFamilyId,
      developerComment = familyData.developerComment,
    )
  }

  fun createCoat(
    coatNode: GraphNode,
    graph: BrushGraph,
    behaviorCache: MutableMap<String, List<Node>> = mutableMapOf(),
  ): BrushCoat {
    val nodesById = graph.nodes.associateBy { it.id }
    val edgesByToNode = graph.edges.filter { !it.isDisabled }.groupBy { it.toNodeId }
    val context = ConversionContext(graph, nodesById, edgesByToNode, behaviorCache)
    return createCoat(coatNode, context)
  }

  private fun createCoat(coatNode: GraphNode, context: ConversionContext): BrushCoat {
    val inputs = context.edgesByToNode[coatNode.id] ?: emptyList()
    val coatData = coatNode.data as NodeData.Coat

    val tipEdge =
      inputs.find { it.toPortId == coatData.tipPortId }
        ?: throw GraphValidationException(
          displayMessage =
            DisplayText.Resource(R.string.bg_err_coat_missing_tip_input, listOf(coatNode.id)),
          nodeId = coatNode.id,
        )

    val paintEdges =
      coatData.paintPortIds.mapNotNull { portId -> inputs.find { it.toPortId == portId } }
    val enabledPaintEdges = paintEdges.filter {
      context.nodesById[it.fromNodeId]?.isDisabled != true
    }
    if (enabledPaintEdges.isEmpty()) {
      throw GraphValidationException(
        displayMessage =
          DisplayText.Resource(R.string.bg_err_coat_missing_paint_input, listOf(coatNode.id)),
        nodeId = coatNode.id,
      )
    }

    val tip = createTip(tipEdge.fromNodeId, context, mutableSetOf())
    val paints = enabledPaintEdges.map { edge -> createPaint(edge.fromNodeId, context) }

    return BrushCoat(tip = tip, paintPreferences = paints)
  }

  private fun createTip(
    nodeId: String,
    context: ConversionContext,
    path: MutableSet<String>,
  ): BrushTip {
    val graphNode =
      context.nodesById[nodeId]
        ?: throw GraphValidationException(
          displayMessage = DisplayText.Resource(R.string.bg_err_node_not_found, listOf(nodeId))
        )
    val data =
      graphNode.data as? NodeData.Tip
        ?: throw GraphValidationException(
          displayMessage =
            DisplayText.Resource(
              R.string.bg_err_expected_node_type,
              listOf("Tip", graphNode.data::class.simpleName ?: "Unknown"),
            ),
          nodeId = nodeId,
        )

    val behaviors = mutableListOf<BrushBehavior>()
    val behaviorEdges =
      data.behaviorPortIds.mapNotNull { portId ->
        context.edgesByToNode[nodeId]?.find { it.toPortId == portId }
      }
    for (edge in behaviorEdges) {
      val targetNode = context.nodesById[edge.fromNodeId]
      val comment = (targetNode?.data as? NodeData.Behavior)?.developerComment ?: ""
      val actualSources = GraphValidator.findActualSourceNode(context.graph, edge.fromNodeId)
      for (actualSourceNode in actualSources) {
        val behaviorNodes = collectBehaviorNodes(actualSourceNode.id, context, path)
        for (node in behaviorNodes) {
          if (node is TerminalNode) {
            behaviors.add(BrushBehavior(terminalNodes = listOf(node), developerComment = comment))
          }
        }
      }
    }

    return data.tip.copy(behaviors = behaviors)
  }

  private fun collectBehaviorNodes(
    nodeId: String,
    context: ConversionContext,
    path: MutableSet<String>,
  ): List<Node> {
    if (path.contains(nodeId)) {
      throw GraphValidationException(
        displayMessage = DisplayText.Resource(R.string.bg_err_cycle_detected, listOf(nodeId)),
        nodeId = nodeId,
      )
    }
    context.behaviorCache[nodeId]?.let {
      return it
    }

    val graphNode = context.nodesById[nodeId] ?: return emptyList()
    val data = graphNode.data as? NodeData.Behavior ?: return emptyList()
    val inputEdges = context.edgesByToNode[nodeId] ?: emptyList()

    path.add(nodeId)
    val resultNodes = mutableListOf<Node>()

    fun collectValueInputs(edge: GraphEdge?): List<ValueNode> {
      val sources =
        edge?.let { GraphValidator.findActualSourceNode(context.graph, it.fromNodeId) }
          ?: emptyList()
      val valueNodes = mutableListOf<ValueNode>()
      if (sources.isEmpty()) {
        valueNodes.add(BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)
      } else {
        for (source in sources) {
          for (child in collectBehaviorNodes(source.id, context, path)) {
            if (child is ValueNode) {
              valueNodes.add(child)
            }
          }
        }
        if (valueNodes.isEmpty()) {
          valueNodes.add(BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)
        }
      }
      return valueNodes
    }

    val labels = data.inputLabels()
    val behaviorNode = data.node

    val ids =
      if (data.inputPortIds.isEmpty()) {
        when (behaviorNode) {
          is BinaryOpNode -> listOf("input_0", "input_1")
          is PolarTargetNode -> listOf("angle_0", "mag_0")
          is InterpolationNode -> listOf("Value", "Start", "End")
          else -> if (labels.size == 1) listOf("Input") else emptyList()
        }
      } else data.inputPortIds

    val sortedEdges = ids.map { portId -> inputEdges.find { it.toPortId == portId } }

    when (behaviorNode) {
      is SourceNode,
      is ConstantNode,
      is NoiseNode -> {
        resultNodes.add(behaviorNode)
      }

      is BinaryOpNode -> {
        val setLists = sortedEdges.map { collectValueInputs(it) }
        if (setLists.size >= 2) {
          var currentCombined = setLists[0]
          for (i in 1 until setLists.size) {
            val nextList = setLists[i]
            val numInstances = maxOf(currentCombined.size, nextList.size)
            val newCombined = mutableListOf<ValueNode>()
            for (j in 0 until numInstances) {
              val firstInput = currentCombined.getOrNull(j) ?: currentCombined.last()
              val secondInput = nextList.getOrNull(j) ?: nextList.last()
              newCombined.add(
                BinaryOpNode(
                  operation = behaviorNode.operation,
                  firstInput = firstInput,
                  secondInput = secondInput,
                )
              )
            }
            currentCombined = newCombined
          }
          resultNodes.addAll(currentCombined)
        } else {
          val firstInput =
            setLists.firstOrNull()?.firstOrNull() ?: BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE
          resultNodes.add(
            BinaryOpNode(
              operation = behaviorNode.operation,
              firstInput = firstInput,
              secondInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
            )
          )
        }
      }

      is InterpolationNode -> {
        val setLists = (0 until 3).map { idx -> collectValueInputs(sortedEdges.getOrNull(idx)) }
        val numInstances = setLists.maxOfOrNull { it.size } ?: 0
        for (j in 0 until numInstances) {
          val paramInput = setLists[0].getOrNull(j) ?: setLists[0].last()
          val startInput = setLists[1].getOrNull(j) ?: setLists[1].last()
          val endInput = setLists[2].getOrNull(j) ?: setLists[2].last()
          resultNodes.add(
            InterpolationNode(
              interpolation = behaviorNode.interpolation,
              paramInput = paramInput,
              startInput = startInput,
              endInput = endInput,
            )
          )
        }
      }

      is PolarTargetNode -> {
        val chunkedEdges = sortedEdges.chunked(2)
        for (set in chunkedEdges) {
          val setLists = (0 until 2).map { idx -> collectValueInputs(set.getOrNull(idx)) }
          val numInstances = setLists.maxOfOrNull { it.size } ?: 0
          for (j in 0 until numInstances) {
            val angleInput = setLists[0].getOrNull(j) ?: setLists[0].last()
            val magInput = setLists[1].getOrNull(j) ?: setLists[1].last()
            resultNodes.add(
              PolarTargetNode(
                target = behaviorNode.target,
                angleRangeStart = behaviorNode.angleRangeStart,
                angleRangeEnd = behaviorNode.angleRangeEnd,
                angleInput = angleInput,
                magnitudeRangeStart = behaviorNode.magnitudeRangeStart,
                magnitudeRangeEnd = behaviorNode.magnitudeRangeEnd,
                magnitudeInput = magInput,
              )
            )
          }
        }
      }

      is ToolTypeFilterNode,
      is DampingNode,
      is ResponseNode,
      is IntegralNode,
      is TargetNode -> {
        val edgesToProcess = if (sortedEdges.isEmpty()) listOf(null) else sortedEdges
        for (edge in edgesToProcess) {
          val childInputs = collectValueInputs(edge)
          for (childInput in childInputs) {
            val createdNode: Node =
              when (behaviorNode) {
                is ToolTypeFilterNode ->
                  ToolTypeFilterNode(
                    enabledToolTypes = behaviorNode.enabledToolTypes,
                    input = childInput,
                  )
                is DampingNode ->
                  DampingNode(
                    dampOver = behaviorNode.dampOver,
                    strength = behaviorNode.strength,
                    input = childInput,
                  )
                is ResponseNode ->
                  ResponseNode(responseCurve = behaviorNode.responseCurve, input = childInput)
                is IntegralNode ->
                  IntegralNode(
                    integrateOver = behaviorNode.integrateOver,
                    integralValueRangeStart = behaviorNode.integralValueRangeStart,
                    integralValueRangeEnd = behaviorNode.integralValueRangeEnd,
                    integralOutOfRangeBehavior = behaviorNode.integralOutOfRangeBehavior,
                    input = childInput,
                  )
                is TargetNode ->
                  TargetNode(
                    target = behaviorNode.target,
                    targetModifierRangeStart = behaviorNode.targetModifierRangeStart,
                    targetModifierRangeEnd = behaviorNode.targetModifierRangeEnd,
                    input = childInput,
                  )
                else -> error("Unknown behavior node type: ${behaviorNode::class}")
              }
            resultNodes.add(createdNode)
          }
        }
      }
    }

    path.remove(nodeId)
    context.behaviorCache[nodeId] = resultNodes
    return resultNodes
  }

  private fun createPaint(nodeId: String, context: ConversionContext): BrushPaint {
    val graphNode =
      context.nodesById[nodeId]
        ?: throw GraphValidationException(
          displayMessage = DisplayText.Resource(R.string.bg_err_node_not_found, listOf(nodeId))
        )
    val data =
      graphNode.data as? NodeData.Paint
        ?: throw GraphValidationException(
          displayMessage =
            DisplayText.Resource(
              R.string.bg_err_expected_node_type,
              listOf("Paint", graphNode.data::class.simpleName ?: "Unknown"),
            ),
          nodeId = nodeId,
        )

    val textureEdges =
      data.texturePortIds.mapNotNull { portId ->
        context.edgesByToNode[nodeId]?.find { edge ->
          if (edge.toPortId != portId) return@find false
          val fromNode = context.nodesById[edge.fromNodeId]
          fromNode != null && !fromNode.isDisabled && fromNode.data is NodeData.TextureLayer
        }
      }

    val colorEdges =
      data.colorPortIds.mapNotNull { portId ->
        context.edgesByToNode[nodeId]?.find { edge ->
          if (edge.toPortId != portId) return@find false
          val fromNode = context.nodesById[edge.fromNodeId]
          fromNode != null && !fromNode.isDisabled && fromNode.data is NodeData.ColorFunction
        }
      }

    val textureLayers = textureEdges.map { createTextureLayer(it.fromNodeId, context) }
    val colorFunctions = colorEdges.map { createColorFunction(it.fromNodeId, context) }

    return BrushPaint(
      textureLayers = textureLayers,
      colorFunctions = colorFunctions,
      selfOverlap = data.paint.selfOverlap,
    )
  }

  private fun createTextureLayer(nodeId: String, context: ConversionContext): TextureLayer {
    val graphNode =
      context.nodesById[nodeId]
        ?: throw GraphValidationException(
          displayMessage = DisplayText.Resource(R.string.bg_err_node_not_found, listOf(nodeId))
        )
    val data =
      graphNode.data as? NodeData.TextureLayer
        ?: throw GraphValidationException(
          displayMessage =
            DisplayText.Resource(
              R.string.bg_err_expected_node_type,
              listOf("TextureLayer", graphNode.data::class.simpleName ?: "Unknown"),
            ),
          nodeId = nodeId,
        )
    return data.layer
  }

  private fun createColorFunction(nodeId: String, context: ConversionContext): ColorFunction {
    val graphNode =
      context.nodesById[nodeId]
        ?: throw GraphValidationException(
          displayMessage = DisplayText.Resource(R.string.bg_err_node_not_found, listOf(nodeId))
        )
    val data =
      graphNode.data as? NodeData.ColorFunction
        ?: throw GraphValidationException(
          displayMessage =
            DisplayText.Resource(
              R.string.bg_err_expected_node_type,
              listOf("ColorFunction", graphNode.data::class.simpleName ?: "Unknown"),
            ),
          nodeId = nodeId,
        )
    return data.function
  }
}
