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

import androidx.ink.brush.BrushFamily.InputModel
import androidx.ink.brush.BrushFamily.InputModel.SlidingWindowModel
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction.OpacityMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.ReplaceColor
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.IntegralNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.InterpolationNode.Interpolation
import androidx.ink.brush.behavior.Node
import androidx.ink.brush.behavior.NoiseNode
import androidx.ink.brush.behavior.OutOfRange
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.PolarTargetNode.PolarTarget
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TargetNode.Target
import androidx.ink.brush.behavior.ToolTypeFilterNode
import androidx.ink.brush.behavior.ValueNode
import com.example.cahier.R
import com.example.cahier.core.data.TextureIds
import java.util.Locale
import java.util.UUID
import kotlin.reflect.KClass

data class GraphPoint(val x: Float, val y: Float)

/** Representation of a single node in the brush behavior graph. */
data class GraphNode(
  val id: String = UUID.randomUUID().toString(),
  val data: NodeData,
  val isExpanded: Boolean = false,
  val hasError: Boolean = false,
  val hasWarning: Boolean = false,
  val isDisabled: Boolean = false,
)

/** Default [Node] instances and placeholder inputs used by the brush graph editor. */
object BehaviorNodeDefaults {
  /**
   * Canonical placeholder [ValueNode] used to populate child input slots of [Node] instances stored
   * in [NodeData.Behavior], where graph wiring is represented separately by [GraphEdge]s.
   */
  val PLACEHOLDER_VALUE_NODE: ValueNode by lazy { ConstantNode(0f) }

  /**
   * Lazily instantiated singleton default for each concrete [Node] subtype supported by the brush
   * graph editor.
   */
  val DEFAULT_BEHAVIOR_NODES: Map<KClass<out Node>, Lazy<Node>> =
    mapOf(
      SourceNode::class to
        lazy {
          SourceNode(
            source = Source.NORMALIZED_PRESSURE,
            sourceValueRangeStart = 0f,
            sourceValueRangeEnd = 1f,
            sourceOutOfRangeBehavior = OutOfRange.CLAMP,
          )
        },
      ConstantNode::class to lazy { ConstantNode(value = 0f) },
      NoiseNode::class to
        lazy {
          NoiseNode(
            seed = 0,
            varyOver = ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE,
            basePeriod = 1f,
          )
        },
      ToolTypeFilterNode::class to
        lazy {
          ToolTypeFilterNode(
            enabledToolTypes = setOf(InputToolType.STYLUS),
            input = PLACEHOLDER_VALUE_NODE,
          )
        },
      DampingNode::class to
        lazy {
          DampingNode(
            dampOver = ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE,
            strength = 0.1f,
            input = PLACEHOLDER_VALUE_NODE,
          )
        },
      ResponseNode::class to
        lazy { ResponseNode(responseCurve = Predefined.LINEAR, input = PLACEHOLDER_VALUE_NODE) },
      IntegralNode::class to
        lazy {
          IntegralNode(
            integrateOver = ProgressDomain.DISTANCE_IN_CENTIMETERS,
            integralValueRangeStart = 0f,
            integralValueRangeEnd = 1f,
            integralOutOfRangeBehavior = OutOfRange.CLAMP,
            input = PLACEHOLDER_VALUE_NODE,
          )
        },
      BinaryOpNode::class to
        lazy {
          BinaryOpNode(
            operation = BinaryOp.SUM,
            firstInput = PLACEHOLDER_VALUE_NODE,
            secondInput = PLACEHOLDER_VALUE_NODE,
          )
        },
      InterpolationNode::class to
        lazy {
          InterpolationNode(
            interpolation = Interpolation.LERP,
            paramInput = PLACEHOLDER_VALUE_NODE,
            startInput = PLACEHOLDER_VALUE_NODE,
            endInput = PLACEHOLDER_VALUE_NODE,
          )
        },
      TargetNode::class to
        lazy {
          TargetNode(
            target = Target.WIDTH_MULTIPLIER,
            targetModifierRangeStart = 0f,
            targetModifierRangeEnd = 1f,
            input = PLACEHOLDER_VALUE_NODE,
          )
        },
      PolarTargetNode::class to
        lazy {
          PolarTargetNode(
            target = PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
            angleRangeStart = 0f,
            angleRangeEnd = 6.28f,
            angleInput = PLACEHOLDER_VALUE_NODE,
            magnitudeRangeStart = 0f,
            magnitudeRangeEnd = 1f,
            magnitudeInput = PLACEHOLDER_VALUE_NODE,
          )
        },
    )

  /**
   * Returns the lazily cached default [Node] instance with [PLACEHOLDER_VALUE_NODE] in all child
   * input slots.
   */
  fun defaultBehaviorNode(nodeClass: KClass<out Node>): Node =
    checkNotNull(DEFAULT_BEHAVIOR_NODES[nodeClass]) { "Unknown behavior node type: $nodeClass" }
      .value
}

/**
 * Returns a copy of this [Node] with all child input slots replaced by
 * [BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE], so [NodeData.Behavior] does not retain stale
 * subtrees and equality depends only on node config.
 */
internal fun Node.withPlaceholderInputs(): Node =
  when (this) {
    is SourceNode,
    is ConstantNode,
    is NoiseNode -> this
    is ToolTypeFilterNode ->
      ToolTypeFilterNode(enabledToolTypes, input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)
    is DampingNode ->
      DampingNode(dampOver, strength, input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)
    is ResponseNode ->
      ResponseNode(responseCurve, input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)
    is IntegralNode ->
      IntegralNode(
        integrateOver,
        integralValueRangeStart,
        integralValueRangeEnd,
        integralOutOfRangeBehavior,
        input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )
    is BinaryOpNode ->
      BinaryOpNode(
        operation,
        firstInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        secondInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )
    is InterpolationNode ->
      InterpolationNode(
        interpolation,
        paramInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        startInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        endInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )
    is TargetNode ->
      TargetNode(
        target,
        targetModifierRangeStart,
        targetModifierRangeEnd,
        input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )
    is PolarTargetNode ->
      PolarTargetNode(
        target,
        angleRangeStart,
        angleRangeEnd,
        angleInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        magnitudeRangeStart,
        magnitudeRangeEnd,
        magnitudeInput = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )
    else -> error("Unknown behavior node type: ${this::class}")
  }

/** Represents the core data/component within a node. */
sealed interface NodeData {
  /** Returns a list of the input ports visible on this node */
  fun getVisiblePorts(nodeId: String, graph: BrushGraph): List<Port> = emptyList()

  /** Metadata for the inputs of this node. */
  fun inputLabels(): List<Int> = emptyList()

  /** Returns whether this node has an output port. */
  fun hasOutput(): Boolean = true

  /** Title to be displayed on the node. */
  fun title(): Int

  /** Subtitle for additional context, if any. */
  fun subtitles(): List<DisplayText> = emptyList()

  /**
   * Subtitle formatted with knowledge of [allTextureIds] so colliding texture names disambiguate.
   */
  fun subtitles(allTextureIds: Set<String>): List<DisplayText> = subtitles()

  /** Returns the minimum Ink [Version] required by this node's own properties. */
  fun calculateMinimumRequiredVersion(): Version = Version.V0

  /** Wraps a [BrushTip]. */
  data class Tip(val tip: BrushTip = BrushTip(), val behaviorPortIds: List<String> = emptyList()) :
    NodeData {
    override fun inputLabels(): List<Int> = listOf(R.string.bg_port_behaviors)

    override fun title() = R.string.bg_tip

    @OptIn(ExperimentalInkCustomBrushApi::class)
    override fun calculateMinimumRequiredVersion(): Version = tip.calculateMinimumRequiredVersion()

    override fun getVisiblePorts(nodeId: String, graph: BrushGraph): List<Port> {
      val ports = mutableListOf<Port>()
      for (portId in behaviorPortIds) {
        ports.add(
          Port.Input(nodeId, portId, label = DisplayText.Resource(R.string.bg_port_behavior))
        )
      }
      ports.add(
        Port.AddBehavior(nodeId, "add_behavior", label = DisplayText.Resource(R.string.bg_behavior))
      )
      return ports
    }
  }

  /** Wraps a [BrushPaint]. */
  data class Paint(
    val paint: BrushPaint = BrushPaint(),
    val texturePortIds: List<String> = emptyList(),
    val colorPortIds: List<String> = emptyList(),
  ) : NodeData {
    override fun inputLabels(): List<Int> {
      val labels = mutableListOf<Int>()
      for (i in texturePortIds.indices) labels.add(R.string.bg_port_texture)
      labels.add(R.string.bg_port_texture)
      for (i in colorPortIds.indices) labels.add(R.string.bg_port_color)
      labels.add(R.string.bg_port_color)
      return labels
    }

    override fun title() = R.string.bg_paint

    @OptIn(ExperimentalInkCustomBrushApi::class)
    override fun calculateMinimumRequiredVersion(): Version =
      paint.selfOverlap.calculateMinimumRequiredVersion()

    override fun subtitles(): List<DisplayText> =
      listOf(
        DisplayText.Resource(
          R.string.bg_overlap_label,
          listOf(DisplayText.Resource(paint.selfOverlap.displayStringRId())),
        )
      )

    override fun getVisiblePorts(nodeId: String, graph: BrushGraph): List<Port> {
      val ports = mutableListOf<Port>()
      for (portId in texturePortIds) {
        ports.add(
          Port.Input(nodeId, portId, label = DisplayText.Resource(R.string.bg_port_texture))
        )
      }
      ports.add(
        Port.AddTexture(
          nodeId,
          "add_texture",
          label = DisplayText.Resource(R.string.bg_port_texture),
        )
      )

      for (portId in colorPortIds) {
        ports.add(Port.Input(nodeId, portId, label = DisplayText.Resource(R.string.bg_port_color)))
      }
      ports.add(
        Port.AddColor(nodeId, "add_color", label = DisplayText.Resource(R.string.bg_port_color))
      )
      return ports
    }
  }

  /** Wraps a [BrushPaint.TextureLayer]. */
  data class TextureLayer(
    val layer: BrushPaint.TextureLayer = TilingTexture(clientTextureId = "", sizeX = 1f, sizeY = 1f)
  ) : NodeData {
    override fun title() = R.string.bg_texture_layer

    @OptIn(ExperimentalInkCustomBrushApi::class)
    override fun calculateMinimumRequiredVersion(): Version =
      layer.calculateMinimumRequiredVersion()

    override fun subtitles(): List<DisplayText> = subtitles(emptySet())

    override fun subtitles(allTextureIds: Set<String>): List<DisplayText> =
      listOf(DisplayText.Literal(TextureIds.displayName(layer.clientTextureId, allTextureIds)))
  }

  /** Wraps a [BrushPaint.ColorFunction]. */
  data class ColorFunction(val function: BrushPaint.ColorFunction = OpacityMultiplier(1f)) :
    NodeData {
    override fun title() = R.string.bg_color_function

    @OptIn(ExperimentalInkCustomBrushApi::class)
    override fun calculateMinimumRequiredVersion(): Version =
      function.calculateMinimumRequiredVersion()

    override fun subtitles(): List<DisplayText> =
      listOf(DisplayText.Resource(function.displayStringRId()))
  }

  /**
   * Wraps an [androidx.ink.brush.behavior.Node]. Child input slots hold
   * [BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE]; [GraphEdge]s represent the actual graph wiring.
   */
  data class Behavior(
    val node: Node,
    val developerComment: String = "",
    val behaviorId: String = "",
    val inputPortIds: List<String> =
      when (node) {
        is InterpolationNode -> listOf("value", "start", "end")
        else -> emptyList()
      },
  ) : NodeData {
    override fun inputLabels(): List<Int> {
      return when (node) {
        is ToolTypeFilterNode -> listOf(R.string.bg_port_input)
        is DampingNode -> listOf(R.string.bg_port_input)
        is ResponseNode -> listOf(R.string.bg_port_input)
        is IntegralNode -> listOf(R.string.bg_port_input)
        is BinaryOpNode -> listOf(R.string.bg_port_a, R.string.bg_port_b)
        is InterpolationNode ->
          listOf(R.string.bg_port_value, R.string.bg_port_start, R.string.bg_port_end)
        is TargetNode -> listOf(R.string.bg_port_input)
        is PolarTargetNode -> listOf(R.string.bg_port_angle, R.string.bg_port_mag)
        else -> emptyList()
      }
    }

    val isOperator: Boolean
      get() =
        when (node) {
          is ToolTypeFilterNode,
          is DampingNode,
          is ResponseNode,
          is IntegralNode,
          is BinaryOpNode,
          is InterpolationNode -> true
          else -> false
        }

    override fun title() = node::class.displayStringRId()

    @OptIn(ExperimentalInkCustomBrushApi::class)
    override fun calculateMinimumRequiredVersion(): Version = node.calculateMinimumRequiredVersion()

    override fun subtitles(): List<DisplayText> {
      val s =
        when (val n = node) {
          is SourceNode -> DisplayText.Resource(n.source.displayStringRId())
          is ConstantNode -> DisplayText.Literal("%.2f".format(Locale.US, n.value))

          is NoiseNode ->
            return listOf(
              DisplayText.Resource(n.varyOver.displayStringRId()),
              DisplayText.Resource(R.string.bg_period_label, listOf(n.basePeriod.toString())),
            )

          is ToolTypeFilterNode -> {
            val enabled = mutableListOf<DisplayText>()
            if (InputToolType.UNKNOWN in n.enabledToolTypes)
              enabled.add(DisplayText.Resource(R.string.bg_tool_type_unknown))
            if (InputToolType.MOUSE in n.enabledToolTypes)
              enabled.add(DisplayText.Resource(R.string.bg_tool_type_mouse))
            if (InputToolType.TOUCH in n.enabledToolTypes)
              enabled.add(DisplayText.Resource(R.string.bg_tool_type_touch))
            if (InputToolType.STYLUS in n.enabledToolTypes)
              enabled.add(DisplayText.Resource(R.string.bg_tool_type_stylus))
            return if (enabled.isEmpty()) listOf(DisplayText.Resource(R.string.bg_none))
            else enabled
          }

          is DampingNode -> {
            val source = n.dampOver
            val unit =
              when (source) {
                ProgressDomain.DISTANCE_IN_CENTIMETERS -> DisplayText.Resource(R.string.bg_unit_cm)
                ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE ->
                  DisplayText.Resource(R.string.bg_unit_size)
                ProgressDomain.TIME_IN_SECONDS -> DisplayText.Resource(R.string.bg_unit_s)
                else -> DisplayText.Literal("")
              }
            return listOf(
              DisplayText.Resource(source.displayStringRId()),
              DisplayText.Resource(R.string.bg_gap_label, listOf(n.strength.toString(), unit)),
            )
          }

          is ResponseNode -> DisplayText.Resource(n.responseCurve.displayStringRId())
          is IntegralNode -> DisplayText.Resource(n.integrateOver.displayStringRId())
          is BinaryOpNode -> DisplayText.Resource(n.operation.displayStringRId())
          is InterpolationNode -> DisplayText.Resource(n.interpolation.displayStringRId())
          is TargetNode -> DisplayText.Resource(n.target.displayStringRId())
          is PolarTargetNode -> DisplayText.Resource(n.target.displayStringRId())
          else -> DisplayText.Resource(R.string.bg_node_unknown)
        }
      return listOf(s)
    }

    override fun getVisiblePorts(nodeId: String, graph: BrushGraph): List<Port> {
      val ports = mutableListOf<Port>()
      when (node) {
        is InterpolationNode -> {
          val labels = inputLabels()
          for (i in labels.indices) {
            val portId = inputPortIds.getOrElse(i) { "invalid_port_$i" }
            ports.add(Port.Input(nodeId, portId, label = DisplayText.Resource(labels[i])))
          }
        }

        is BinaryOpNode -> {
          var nextIndex = 0
          for (portId in inputPortIds) {
            var n = nextIndex + 1
            val builder = StringBuilder()
            while (n > 0) {
              val m = (n - 1) % 26
              builder.append(('A'.code + m).toChar())
              n = (n - 1) / 26
            }
            val label = builder.reverse().toString()
            ports.add(Port.Input(nodeId, portId, label = DisplayText.Literal(label)))
            nextIndex++
          }
          ports.add(
            Port.AddInput(nodeId, "add_input", label = DisplayText.Resource(R.string.bg_port_input))
          )
        }

        is PolarTargetNode -> {
          val labels = inputLabels()
          for (i in inputPortIds.indices) {
            val label = labels[i % labels.size]
            ports.add(Port.Input(nodeId, inputPortIds[i], label = DisplayText.Resource(label)))
          }
          ports.add(
            Port.AddInput(nodeId, "add_input", label = DisplayText.Resource(R.string.bg_port_input))
          )
        }

        else -> {
          val labels = inputLabels()
          if (labels.size == 1) {
            for (portId in inputPortIds) {
              ports.add(Port.Input(nodeId, portId, label = DisplayText.Resource(labels[0])))
            }
            ports.add(
              Port.AddInput(
                nodeId,
                "add_input",
                label = DisplayText.Resource(R.string.bg_port_input),
              )
            )
          } else {
            for (i in labels.indices) {
              val portId = inputPortIds.getOrElse(i) { "invalid_port_$i" }
              ports.add(Port.Input(nodeId, portId, label = DisplayText.Resource(labels[i])))
            }
          }
        }
      }
      return ports
    }
  }

  /** Represents a [androidx.ink.brush.BrushCoat]. */
  data class Coat(val tipPortId: String = "tip", val paintPortIds: List<String> = emptyList()) :
    NodeData {
    override fun inputLabels(): List<Int> {
      val labels = mutableListOf(R.string.bg_port_tip)
      for (i in paintPortIds.indices) {
        labels.add(R.string.bg_port_paint)
      }
      labels.add(R.string.bg_port_paint)
      return labels
    }

    override fun title() = R.string.bg_coat

    override fun getVisiblePorts(nodeId: String, graph: BrushGraph): List<Port> {
      val ports = mutableListOf<Port>()
      ports.add(Port.AddTip(nodeId, tipPortId, label = DisplayText.Resource(R.string.bg_port_tip)))
      for (portId in paintPortIds) {
        ports.add(Port.Input(nodeId, portId, label = DisplayText.Resource(R.string.bg_port_paint)))
      }
      ports.add(
        Port.AddPaint(nodeId, "add_paint", label = DisplayText.Resource(R.string.bg_port_paint))
      )
      return ports
    }
  }

  /** Represents the [BrushFamily] root. */
  data class Family(
    val clientBrushFamilyId: String = "",
    val name: String = "",
    val developerComment: String = "",
    val inputModel: InputModel =
      SlidingWindowModel(windowDurationMillis = 20L, upsamplingFrequencyHz = 200),
    val coatPortIds: List<String> = emptyList(),
  ) : NodeData {
    override fun inputLabels(): List<Int> {
      val labels = mutableListOf<Int>()
      for (i in coatPortIds.indices) {
        labels.add(R.string.bg_port_coat)
      }
      labels.add(R.string.bg_coat)
      return labels
    }

    override fun title() = R.string.bg_family

    @OptIn(ExperimentalInkCustomBrushApi::class)
    override fun calculateMinimumRequiredVersion(): Version =
      inputModel.calculateMinimumRequiredVersion()

    override fun subtitles(): List<DisplayText> = listOf(DisplayText.Literal(name))

    override fun hasOutput() = false

    override fun getVisiblePorts(nodeId: String, graph: BrushGraph): List<Port> {
      val ports = mutableListOf<Port>()
      for (i in coatPortIds.indices) {
        ports.add(
          Port.Input(
            nodeId,
            coatPortIds[i],
            label = DisplayText.Resource(R.string.bg_port_coat, listOf(i)),
          )
        )
      }
      ports.add(Port.AddCoat(nodeId, "add_coat", label = DisplayText.Resource(R.string.bg_coat)))
      return ports
    }
  }
}

/** Side of a node where a port is located. */
enum class PortSide {
  INPUT,
  OUTPUT,
}

/** Represents a connection between two nodes. */
data class GraphEdge(
  val fromNodeId: String,
  val toNodeId: String,
  val toPortId: String,
  val isDisabled: Boolean = false,
)

/** Represents the entire node graph state. */
data class BrushGraph(
  val nodes: List<GraphNode> = emptyList(),
  val edges: List<GraphEdge> = emptyList(),
  val targetVersion: Version = Version.DEVELOPMENT,
) {
  /**
   * Returns the minimum Ink [Version] required by all active (non-disabled, reachable from Family)
   * nodes in this graph, or [Version.V0] if there are none.
   */
  fun calculateMinimumRequiredVersion(): Version {
    val activeNodeIds = GraphValidator.findActiveNodes(this)
    return nodes
      .asSequence()
      .filter { !it.isDisabled && it.id in activeNodeIds }
      .map { it.data.calculateMinimumRequiredVersion() }
      .maxOrNull() ?: Version.V0
  }

  /**
   * The name of the brush. It is the name on the Family node. Empty if the brush has no name or the
   * graph has no Family node.
   */
  val brushName: String
    get() = nodes.firstNotNullOfOrNull { (it.data as? NodeData.Family)?.name } ?: ""

  /** Returns this graph with [name] as the name of the brush. */
  fun withBrushName(name: String): BrushGraph =
    copy(
      nodes =
        nodes.map { node ->
          val data = node.data
          if (data is NodeData.Family) node.copy(data = data.copy(name = name)) else node
        }
    )
}

sealed class Port(
  val nodeId: String,
  val id: String,
  val label: DisplayText? = null,
  val isAddPort: Boolean = false,
) {
  abstract val side: PortSide

  companion object {
    const val OUTPUT_PORT_ID = "output"
  }

  class Output(nodeId: String, id: String = OUTPUT_PORT_ID, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = false) {
    override val side = PortSide.OUTPUT
  }

  class Input(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = false) {
    override val side = PortSide.INPUT
  }

  class AddCoat(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = true) {
    override val side = PortSide.INPUT
  }

  class AddBehavior(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = true) {
    override val side = PortSide.INPUT
  }

  class AddInput(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = true) {
    override val side = PortSide.INPUT
  }

  class AddTexture(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = true) {
    override val side = PortSide.INPUT
  }

  class AddColor(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = true) {
    override val side = PortSide.INPUT
  }

  class AddTip(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = true) {
    override val side = PortSide.INPUT
  }

  class AddPaint(nodeId: String, id: String, label: DisplayText? = null) :
    Port(nodeId, id, label, isAddPort = true) {
    override val side = PortSide.INPUT
  }
}

fun GraphNode.getVisiblePorts(graph: BrushGraph): List<Port> {
  return data.getVisiblePorts(this.id, graph)
}

/** Preserves input edges when changing node types by mapping them to new port IDs. */
internal fun preserveEdgesOnTypeChange(
  nodeId: String,
  oldData: NodeData?,
  newData: NodeData,
  edges: List<GraphEdge>,
): Pair<NodeData, List<GraphEdge>> {
  var finalNewData = newData
  var finalEdges = edges

  if (oldData is NodeData.Behavior && newData is NodeData.Behavior) {
    when {
      oldData.node::class != newData.node::class -> {
        val incomingEdges = edges.filter { it.toNodeId == nodeId }
        val newIds = mutableListOf<String>()
        val updatedEdges = mutableListOf<GraphEdge>()

        when (newData.node) {
          is InterpolationNode -> {
            val defaultIds = listOf("value", "start", "end")
            for (i in 0..2) {
              val edge = incomingEdges.getOrNull(i)
              val portId = edge?.toPortId ?: defaultIds[i]
              newIds.add(portId)
              if (edge != null) {
                updatedEdges.add(edge.copy(toPortId = portId))
              }
            }
          }

          is BinaryOpNode -> {
            incomingEdges.take(26).forEachIndexed { index, edge ->
              val portId =
                if (index < newData.inputPortIds.size) newData.inputPortIds[index]
                else UUID.randomUUID().toString()
              newIds.add(portId)
              updatedEdges.add(edge.copy(toPortId = portId))
            }
          }

          is PolarTargetNode -> {
            incomingEdges.forEachIndexed { index, edge ->
              val portId =
                if (index < newData.inputPortIds.size) newData.inputPortIds[index]
                else UUID.randomUUID().toString()
              newIds.add(portId)
              updatedEdges.add(edge.copy(toPortId = portId))
            }
          }

          else -> {
            val labels = newData.inputLabels()
            if (labels.size == 1) {
              incomingEdges.forEachIndexed { index, edge ->
                val portId =
                  if (index < newData.inputPortIds.size) newData.inputPortIds[index]
                  else UUID.randomUUID().toString()
                newIds.add(portId)
                updatedEdges.add(edge.copy(toPortId = portId))
              }
            }
          }
        }

        finalNewData = newData.copy(inputPortIds = newIds)
        val edgesWithoutIncoming = edges.filter { it.toNodeId != nodeId }
        finalEdges = edgesWithoutIncoming + updatedEdges
      }
      newData.inputPortIds.isEmpty() && oldData.inputPortIds.isNotEmpty() -> {
        finalNewData = newData.copy(inputPortIds = oldData.inputPortIds)
      }
    }
  }
  return Pair(finalNewData, finalEdges)
}

/** Based on [Port] subtype, create default [NodeData] to populate it. */
fun Port.inferNodeData(node: GraphNode): NodeData? =
  when (this) {
    is Port.AddCoat -> NodeData.Coat()
    is Port.AddTip -> NodeData.Tip(BrushTip())
    is Port.AddPaint -> NodeData.Paint(BrushPaint())
    is Port.AddTexture ->
      NodeData.TextureLayer(TilingTexture(clientTextureId = "", sizeX = 1f, sizeY = 1f))
    is Port.AddColor -> NodeData.ColorFunction(ReplaceColor.withColorIntArgb(0xFF000000.toInt()))

    is Port.AddBehavior -> {
      NodeData.Behavior(
        TargetNode(
          target = Target.OPACITY_MULTIPLIER,
          targetModifierRangeStart = 0.0f,
          targetModifierRangeEnd = 1.0f,
          input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        ),
        "",
        UUID.randomUUID().toString(),
      )
    }

    is Port.AddInput -> {
      val data = node.data as NodeData.Behavior
      NodeData.Behavior(
        BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class),
        "",
        data.behaviorId,
      )
    }

    is Port.Input -> {
      val data = node.data
      if (data is NodeData.Behavior) {
        NodeData.Behavior(
          BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class),
          "",
          data.behaviorId,
        )
      } else {
        null
      }
    }

    else -> null
  }

/** Determines if a given [Port] can be reordered with drag handles in the UI. */
fun NodeData.isPortReorderable(port: Port, index: Int, hasAddPort: Boolean): Boolean {
  return !port.isAddPort &&
    hasAddPort &&
    when (this) {
      is NodeData.Coat -> index != 0
      is NodeData.Behavior -> {
        if (this.node is PolarTargetNode) {
          index % 2 == 0
        } else {
          true
        }
      }

      else -> true
    }
}
