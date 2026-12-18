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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.TargetNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.data.getNumericLimits
import com.example.cahier.developer.brushgraph.ui.DropdownGroup
import com.example.cahier.developer.brushgraph.ui.GroupedEnumDropdown
import com.example.cahier.developer.brushgraph.ui.NumericField
import com.example.cahier.developer.brushgraph.ui.TooltipDialog
import com.example.cahier.developer.brushgraph.ui.getTooltip

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun TargetNodeFields(
  targetNode: TargetNode,
  onUpdate: (NodeData) -> Unit,
  onFieldEditComplete: () -> Unit,
  onDropdownEditComplete: () -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  val limits = targetNode.target.getNumericLimits()
  var showTargetTooltip by remember { mutableStateOf(false) }

  Column(modifier = modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      GroupedEnumDropdown(
        label = stringResource(R.string.bg_target),
        currentValue = targetNode.target,
        groups =
          listOf(
            DropdownGroup(stringResource(R.string.bg_section_size_shape), TARGETS_SIZE_SHAPE),
            DropdownGroup(stringResource(R.string.bg_section_position), TARGETS_POSITION),
            DropdownGroup(stringResource(R.string.bg_section_color_opacity), TARGETS_COLOR_OPACITY),
          ),
        displayName = { stringResource(it.displayStringRId()) },
        getItemVersion = { it.calculateMinimumRequiredVersion() },
        maxVersion = targetVersion,
        modifier = Modifier.weight(1f),
        onSelected = { target ->
          val currentDisplayStart =
            if (targetNode.target.isAngle())
              Math.toDegrees(targetNode.targetModifierRangeStart.toDouble()).toFloat()
            else targetNode.targetModifierRangeStart
          val currentDisplayEnd =
            if (targetNode.target.isAngle())
              Math.toDegrees(targetNode.targetModifierRangeEnd.toDouble()).toFloat()
            else targetNode.targetModifierRangeEnd

          val newLimits = target.getNumericLimits()
          val clampedDisplayStart = currentDisplayStart.coerceIn(newLimits.min, newLimits.max)
          val clampedDisplayEnd = currentDisplayEnd.coerceIn(newLimits.min, newLimits.max)

          val newStart =
            if (target.isAngle()) Math.toRadians(clampedDisplayStart.toDouble()).toFloat()
            else clampedDisplayStart
          val newEnd =
            if (target.isAngle()) Math.toRadians(clampedDisplayEnd.toDouble()).toFloat()
            else clampedDisplayEnd

          onUpdate(
            NodeData.Behavior(
              targetNode.safeCopy(
                target = target,
                targetModifierRangeStart = newStart,
                targetModifierRangeEnd = newEnd,
              )
            )
          )
          onDropdownEditComplete()
        },
      )
      IconButton(onClick = { showTargetTooltip = true }) {
        Icon(
          Icons.AutoMirrored.Filled.Help,
          contentDescription = stringResource(R.string.bg_cd_help),
        )
      }
    }
    if (showTargetTooltip) {
      TooltipDialog(
        title =
          stringResource(
            R.string.bg_title_target_format,
            stringResource(targetNode.target.displayStringRId()),
          ),
        text = stringResource(targetNode.target.getTooltip()),
        onDismiss = { showTargetTooltip = false },
      )
    }
    NumericField(
      title = stringResource(R.string.bg_label_range_start),
      value = targetNode.targetModifierRangeStart,
      limits = limits,
      onValueChanged = {
        onUpdate(NodeData.Behavior(targetNode.safeCopy(targetModifierRangeStart = it)))
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_range_end),
      value = targetNode.targetModifierRangeEnd,
      limits = limits,
      onValueChanged = {
        onUpdate(NodeData.Behavior(targetNode.safeCopy(targetModifierRangeEnd = it)))
      },
      onValueChangeFinished = onFieldEditComplete,
    )
  }
}
