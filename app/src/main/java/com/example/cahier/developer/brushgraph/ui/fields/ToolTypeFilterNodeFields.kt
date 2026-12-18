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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.ToolTypeFilterNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.displayStringRId

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun ToolTypeFilterNodeFields(
  filterNode: ToolTypeFilterNode,
  onUpdate: (NodeData) -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  Column(modifier = modifier) {
    Text(stringResource(R.string.bg_enabled_tool_types), style = MaterialTheme.typography.bodySmall)
    for (toolType in ALL_TOOL_TYPES) {
      val itemVersion = toolType.calculateMinimumRequiredVersion()
      val isChecked = toolType in filterNode.enabledToolTypes
      val isCompatible = itemVersion <= targetVersion
      val isVersionMismatch = isChecked && !isCompatible
      val label = stringResource(toolType.displayStringRId())
      val displayLabel =
        if (isCompatible) {
          label
        } else {
          stringResource(
            R.string.bg_requires_version_suffix,
            label,
            stringResource(itemVersion.displayStringRId()),
          )
        }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier.fillMaxWidth()
            .background(
              if (isVersionMismatch) MaterialTheme.colorScheme.errorContainer else Color.Transparent
            ),
      ) {
        Checkbox(
          checked = isChecked,
          enabled = isCompatible || isChecked,
          onCheckedChange = { checked ->
            val newSet =
              if (checked) {
                filterNode.enabledToolTypes + toolType
              } else {
                filterNode.enabledToolTypes - toolType
              }
            onUpdate(NodeData.Behavior(filterNode.safeCopy(enabledToolTypes = newSet)))
          },
        )
        Text(
          text = displayLabel,
          color =
            if (isVersionMismatch) {
              MaterialTheme.colorScheme.onErrorContainer
            } else {
              Color.Unspecified
            },
        )
      }
    }
  }
}
