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
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.Node
import androidx.ink.brush.behavior.TerminalNode
import java.util.UUID

/** Utility to convert a functional [BrushFamily] into a [BrushGraph] data model. */
object BrushGraphConverter {

  /** Converts a [BrushFamily] into a [BrushGraph]. */
  @OptIn(ExperimentalInkCustomBrushApi::class)
  fun fromBrushFamily(family: BrushFamily): BrushGraph {
    val nodes = mutableListOf<GraphNode>()
    val edges = mutableListOf<GraphEdge>()

    val familyNodeId = UUID.randomUUID().toString()
    val coatPortIds = family.coats.indices.map { UUID.randomUUID().toString() }
    val familyData =
      NodeData.Family(
        clientBrushFamilyId = family.clientBrushFamilyId,
        developerComment = family.developerComment,
        inputModel = family.inputModel,
        coatPortIds = coatPortIds,
      )
    nodes.add(GraphNode(id = familyNodeId, data = familyData))

    val behaviorDeduplicationMap =
      mutableMapOf<Triple<Node, String, List<String>>, InternalNodeInfo>()
    val assignedNodeIds = mutableSetOf<String>()
    val textureDeduplicationMap = mutableMapOf<TextureLayer, String>()
    val colorDeduplicationMap = mutableMapOf<ColorFunction, String>()

    for ((index, coat) in family.coats.withIndex()) {
      val coatId = UUID.randomUUID().toString()
      val paintPortIds = coat.paintPreferences.indices.map { UUID.randomUUID().toString() }
      val coatData = NodeData.Coat(paintPortIds = paintPortIds)
      val coatNode = GraphNode(id = coatId, data = coatData)
      nodes.add(coatNode)
      edges.add(
        GraphEdge(fromNodeId = coatId, toNodeId = familyNodeId, toPortId = coatPortIds[index])
      )

      val (tipId, _) = convertTip(coat.tip, nodes, edges, behaviorDeduplicationMap, assignedNodeIds)
      edges.add(GraphEdge(fromNodeId = tipId, toNodeId = coatId, toPortId = coatData.tipPortId))

      var paintIndex = 0
      for (paint in coat.paintPreferences) {
        val (paintId, _) =
          convertPaint(paint, nodes, edges, textureDeduplicationMap, colorDeduplicationMap)
        edges.add(
          GraphEdge(fromNodeId = paintId, toNodeId = coatId, toPortId = paintPortIds[paintIndex++])
        )
      }
    }

    val initialGraph = BrushGraph(nodes = nodes, edges = edges)
    return deduplicateDownstream(initialGraph)
  }

  private fun convertTip(
    tip: BrushTip,
    nodes: MutableList<GraphNode>,
    edges: MutableList<GraphEdge>,
    deduplicationMap: MutableMap<Triple<Node, String, List<String>>, InternalNodeInfo>,
    assignedNodeIds: MutableSet<String>,
  ): Pair<String, String> {
    val tipId = UUID.randomUUID().toString()
    val usedPortIds = mutableListOf<String>()

    for (behavior in tip.behaviors) {
      val terminalNodes =
        convertBehaviorGraph(behavior, nodes, edges, deduplicationMap, assignedNodeIds)
      for ((terminalId, _) in terminalNodes) {
        val alreadyConnected = edges.any { it.toNodeId == tipId && it.fromNodeId == terminalId }
        if (!alreadyConnected) {
          val portId = UUID.randomUUID().toString()
          edges.add(GraphEdge(fromNodeId = terminalId, toNodeId = tipId, toPortId = portId))
          usedPortIds.add(portId)
        }
      }
    }

    // Behaviors have been unpacked into graph nodes and edges above, so clear them here to avoid
    // retaining stale behavior subtrees on the tip and to keep TipPreviewWidget tip-only.
    val tipData = NodeData.Tip(tip.copy(behaviors = emptyList()), behaviorPortIds = usedPortIds)
    nodes.add(GraphNode(id = tipId, data = tipData))

    return Pair(tipId, "output")
  }

  private fun convertPaint(
    paint: BrushPaint,
    nodes: MutableList<GraphNode>,
    edges: MutableList<GraphEdge>,
    textureDeduplicationMap: MutableMap<TextureLayer, String>,
    colorDeduplicationMap: MutableMap<ColorFunction, String>,
  ): Pair<String, String> {
    val paintId = UUID.randomUUID().toString()
    val texturePortIds = paint.textureLayers.indices.map { UUID.randomUUID().toString() }
    val colorPortIds = paint.colorFunctions.indices.map { UUID.randomUUID().toString() }
    // Texture layers and color functions are unpacked into separate graph nodes below, so clear
    // them on the stored BrushPaint to avoid retaining stale child lists.
    val strippedPaint = BrushPaint(selfOverlap = paint.selfOverlap)
    val paintData =
      NodeData.Paint(strippedPaint, texturePortIds = texturePortIds, colorPortIds = colorPortIds)
    nodes.add(GraphNode(id = paintId, data = paintData))

    val tempTexturePortIds = texturePortIds
    val tempColorPortIds = colorPortIds
    val usedTexturePortIds = mutableListOf<String>()
    val usedColorPortIds = mutableListOf<String>()

    var layerIndex = 0
    for (layer in paint.textureLayers) {
      val isNew = !textureDeduplicationMap.containsKey(layer)
      val layerId = textureDeduplicationMap.getOrPut(layer) { UUID.randomUUID().toString() }
      val layerData = NodeData.TextureLayer(layer)

      val alreadyConnected = edges.any { it.toNodeId == paintId && it.fromNodeId == layerId }
      if (!alreadyConnected) {
        val portId = tempTexturePortIds[layerIndex]
        edges.add(GraphEdge(fromNodeId = layerId, toNodeId = paintId, toPortId = portId))
        usedTexturePortIds.add(portId)
      }

      if (isNew) {
        nodes.add(GraphNode(id = layerId, data = layerData))
      }
      layerIndex++
    }

    var colorIndex = 0
    for (cf in paint.colorFunctions) {
      val isNew = !colorDeduplicationMap.containsKey(cf)
      val cfId = colorDeduplicationMap.getOrPut(cf) { UUID.randomUUID().toString() }
      val cfData = NodeData.ColorFunction(cf)

      val alreadyConnected = edges.any { it.toNodeId == paintId && it.fromNodeId == cfId }
      if (!alreadyConnected) {
        val portId = tempColorPortIds[colorIndex]
        edges.add(GraphEdge(fromNodeId = cfId, toNodeId = paintId, toPortId = portId))
        usedColorPortIds.add(portId)
      }

      if (isNew) {
        nodes.add(GraphNode(id = cfId, data = cfData))
      }
      colorIndex++
    }

    val finalPaintData =
      NodeData.Paint(
        strippedPaint,
        texturePortIds = usedTexturePortIds,
        colorPortIds = usedColorPortIds,
      )
    nodes.removeIf { it.id == paintId }
    nodes.add(GraphNode(id = paintId, data = finalPaintData))

    return Pair(paintId, "output")
  }

  private fun convertBehaviorGraph(
    behavior: BrushBehavior,
    nodes: MutableList<GraphNode>,
    edges: MutableList<GraphEdge>,
    deduplicationMap: MutableMap<Triple<Node, String, List<String>>, InternalNodeInfo>,
    assignedNodeIds: MutableSet<String>,
  ): List<Pair<String, String>> {
    val behaviorId = UUID.randomUUID().toString()
    val behaviorNodes = mutableListOf<InternalNodeInfo>()

    fun convertNode(node: Node): InternalNodeInfo {
      val children = node.inputs.map { convertNode(it) }
      val detachedNode = node.withPlaceholderInputs()
      val isTarget = node is TerminalNode
      val comment = if (isTarget) behavior.developerComment else ""
      val childrenIds = children.map { it.id }
      val key = Triple(detachedNode, comment, childrenIds)

      val existingInfo = deduplicationMap[key]
      if (existingInfo != null) {
        behaviorNodes.add(existingInfo)
        return existingInfo
      }

      val nodeId = UUID.randomUUID().toString()
      val inputPortIds = children.indices.map { UUID.randomUUID().toString() }
      val nodeData =
        NodeData.Behavior(
          node = detachedNode,
          developerComment = comment,
          behaviorId = behaviorId,
          inputPortIds = inputPortIds,
        )
      val info = InternalNodeInfo(nodeId, nodeData, children)
      behaviorNodes.add(info)
      deduplicationMap[key] = info
      return info
    }

    val terminalNodeInfos = behavior.terminalNodes.map { convertNode(it) }

    fun buildGraphNode(info: InternalNodeInfo, depth: Int) {
      if (assignedNodeIds.contains(info.id)) {
        return
      }

      nodes.add(GraphNode(id = info.id, data = info.data))

      info.children.forEachIndexed { index, child ->
        edges.add(
          GraphEdge(
            fromNodeId = child.id,
            toNodeId = info.id,
            toPortId = info.data.inputPortIds[index],
          )
        )
      }
      assignedNodeIds.add(info.id)

      for (child in info.children) {
        buildGraphNode(child, depth + 1)
      }
    }

    for (root in terminalNodeInfos) {
      buildGraphNode(root, 0)
    }

    return terminalNodeInfos.map { it.id to "output" }
  }

  /**
   * Performs a top-down deduplication pass on behavior nodes.
   *
   * NOTE: This method assumes that the `nodes` list is ordered bottom-up (sources first, then
   * operators, then targets) as a result of the post-order traversal during construction. By
   * processing the reversed list, we achieve top-down processing in a single pass. If the graph
   * construction order changes in the future, this may need to be updated to perform a full
   * topological sort first.
   */
  private fun deduplicateDownstream(graph: BrushGraph): BrushGraph {
    val nodes = graph.nodes.toMutableList()
    val edges = graph.edges.toMutableList()
    val nodesById = nodes.associateBy { it.id }.toMutableMap()

    // Filter and reverse behavior nodes to process top-down
    val behaviorNodes = nodes.filter { it.data is NodeData.Behavior }.reversed()

    val removedNodeIds = mutableSetOf<String>()
    val processedNodes = mutableMapOf<Triple<Node, String, List<String>>, GraphNode>()

    for (node in behaviorNodes) {
      if (removedNodeIds.contains(node.id)) continue

      val nodeData = node.data as NodeData.Behavior
      if (nodeData.node is InterpolationNode || nodeData.node is BinaryOpNode) continue

      val nodeOutputSet =
        edges.filter { it.fromNodeId == node.id && !it.isDisabled }.map { it.toNodeId }.sorted()

      if (nodeOutputSet.isEmpty()) continue

      val key = Triple(nodeData.node, nodeData.developerComment, nodeOutputSet)
      val existingNode = processedNodes[key]

      if (existingNode != null) {
        val keptNode = existingNode
        val nodeToRemove = node

        val keptData = keptNode.data as NodeData.Behavior
        val newData = keptData.copy(inputPortIds = keptData.inputPortIds + nodeData.inputPortIds)

        nodes.remove(keptNode)
        val updatedKeptNode = keptNode.copy(data = newData)
        nodes.add(updatedKeptNode)
        nodesById[keptNode.id] = updatedKeptNode

        processedNodes[key] = updatedKeptNode

        // Redirect incoming edges
        val incomingEdges = edges.filter { it.toNodeId == nodeToRemove.id }
        for (edge in incomingEdges) {
          edges.remove(edge)
          edges.add(edge.copy(toNodeId = keptNode.id))
        }

        // Remove outgoing edges of removed node and cleanup ports!
        val outgoingEdges = edges.filter { it.fromNodeId == nodeToRemove.id }
        for (edge in outgoingEdges) {
          val parentNode = nodesById[edge.toNodeId]
          if (parentNode != null) {
            val updatedParent = removePortFromNode(parentNode, edge.toPortId)
            nodes.remove(parentNode)
            nodes.add(updatedParent)
            nodesById[parentNode.id] = updatedParent
          }
        }
        edges.removeAll(outgoingEdges)

        nodes.remove(nodeToRemove)
        nodesById.remove(nodeToRemove.id)
        removedNodeIds.add(nodeToRemove.id)
      } else {
        processedNodes[key] = node
      }
    }
    return BrushGraph(nodes = nodes, edges = edges)
  }

  private fun removePortFromNode(node: GraphNode, portId: String): GraphNode {
    val data = node.data
    val newData =
      when (data) {
        is NodeData.Behavior -> {
          data.copy(inputPortIds = data.inputPortIds.filter { it != portId })
        }

        is NodeData.Tip -> {
          data.copy(behaviorPortIds = data.behaviorPortIds.filter { it != portId })
        }

        is NodeData.Paint -> {
          data.copy(
            texturePortIds = data.texturePortIds.filter { it != portId },
            colorPortIds = data.colorPortIds.filter { it != portId },
          )
        }

        else -> data
      }
    return node.copy(data = newData)
  }

  private data class InternalNodeInfo(
    val id: String,
    val data: NodeData.Behavior,
    val children: List<InternalNodeInfo>,
  )
}
