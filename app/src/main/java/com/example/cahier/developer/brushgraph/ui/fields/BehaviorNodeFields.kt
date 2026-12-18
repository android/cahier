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

package com.example.cahier.developer.brushgraph.ui.fields

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.IntegralNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.NoiseNode
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TerminalNode
import androidx.ink.brush.behavior.ToolTypeFilterNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.BehaviorNodeDefaults
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.ui.DropdownGroup
import com.example.cahier.developer.brushgraph.ui.GroupedEnumDropdown

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun BehaviorNodeFields(
  data: NodeData.Behavior,
  onUpdate: (NodeData) -> Unit,
  onDropdownEditComplete: () -> Unit,
  onFieldEditComplete: () -> Unit,
  textFieldsLocked: Boolean,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  val behaviorNode = data.node
  val nodeClass = behaviorNode::class

  Column(modifier = modifier) {
    // Node Type Selector
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      GroupedEnumDropdown(
        label = stringResource(R.string.bg_node_type),
        currentValue = nodeClass,
        groups =
          listOf(
            DropdownGroup(stringResource(R.string.bg_section_start_nodes), NODE_TYPES_START),
            DropdownGroup(stringResource(R.string.bg_section_operator_nodes), NODE_TYPES_OPERATOR),
            DropdownGroup(stringResource(R.string.bg_section_terminal_nodes), NODE_TYPES_TERMINAL),
          ),
        displayName = { stringResource(it.displayStringRId()) },
        getItemVersion = {
          BehaviorNodeDefaults.defaultBehaviorNode(it).calculateMinimumRequiredVersion()
        },
        maxVersion = targetVersion,
        onSelected = { type ->
          if (type != nodeClass) {
            onUpdate(createDefaultNode(type))
            onDropdownEditComplete()
          }
        },
        modifier = Modifier.weight(1f),
      )
    }

    // Developer Comment
    if (behaviorNode is TerminalNode) {
      // TODO(b/573149579)
      @Suppress("DEPRECATION")
      OutlinedTextField(
        value = data.developerComment,
        onValueChange = { onUpdate(data.copy(developerComment = it)) },
        label = { Text(stringResource(R.string.bg_developer_comment)) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        minLines = 2,
        enabled = !textFieldsLocked,
      )
    }

    // Dispatch to specific node fields
    when (behaviorNode) {
      is SourceNode -> {
        SourceNodeFields(
          sourceNode = behaviorNode,
          onUpdate = onUpdate,
          onDropdownEditComplete = onDropdownEditComplete,
          onFieldEditComplete = onFieldEditComplete,
          targetVersion = targetVersion,
        )
      }

      is ConstantNode -> {
        ConstantNodeFields(
          constantNode = behaviorNode,
          onUpdate = onUpdate,
          onFieldEditComplete = onFieldEditComplete,
        )
      }

      is NoiseNode -> {
        NoiseNodeFields(
          noiseNode = behaviorNode,
          onUpdate = onUpdate,
          onFieldEditComplete = onFieldEditComplete,
          onDropdownEditComplete = onDropdownEditComplete,
          textFieldsLocked = textFieldsLocked,
          targetVersion = targetVersion,
        )
      }

      is ToolTypeFilterNode -> {
        ToolTypeFilterNodeFields(
          filterNode = behaviorNode,
          onUpdate = onUpdate,
          targetVersion = targetVersion,
        )
      }

      is DampingNode -> {
        DampingNodeFields(
          dampingNode = behaviorNode,
          onUpdate = onUpdate,
          onFieldEditComplete = onFieldEditComplete,
          onDropdownEditComplete = onDropdownEditComplete,
          targetVersion = targetVersion,
        )
      }

      is ResponseNode -> {
        ResponseNodeFields(
          responseNode = behaviorNode,
          onUpdate = onUpdate,
          targetVersion = targetVersion,
        )
      }

      is IntegralNode -> {
        IntegralNodeFields(
          integralNode = behaviorNode,
          onUpdate = onUpdate,
          onFieldEditComplete = onFieldEditComplete,
          onDropdownEditComplete = onDropdownEditComplete,
          targetVersion = targetVersion,
        )
      }

      is BinaryOpNode -> {
        BinaryOpNodeFields(
          binaryNode = behaviorNode,
          onUpdate = onUpdate,
          onDropdownEditComplete = onDropdownEditComplete,
          targetVersion = targetVersion,
        )
      }

      is InterpolationNode -> {
        InterpolationNodeFields(
          interpNode = behaviorNode,
          onUpdate = onUpdate,
          targetVersion = targetVersion,
        )
      }

      is TargetNode -> {
        TargetNodeFields(
          targetNode = behaviorNode,
          onUpdate = onUpdate,
          onFieldEditComplete = onFieldEditComplete,
          onDropdownEditComplete = onDropdownEditComplete,
          targetVersion = targetVersion,
        )
      }

      is PolarTargetNode -> {
        PolarTargetNodeFields(
          polarNode = behaviorNode,
          onUpdate = onUpdate,
          onFieldEditComplete = onFieldEditComplete,
          onDropdownEditComplete = onDropdownEditComplete,
          targetVersion = targetVersion,
        )
      }
    }
  }
}
