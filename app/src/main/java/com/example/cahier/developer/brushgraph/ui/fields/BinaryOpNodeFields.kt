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

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.FieldWithTooltip
import com.example.cahier.developer.brushgraph.ui.getTooltip

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun BinaryOpNodeFields(
  binaryNode: BinaryOpNode,
  onUpdate: (NodeData) -> Unit,
  onDropdownEditComplete: () -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  FieldWithTooltip(
    modifier = modifier,
    tooltipTitle =
      stringResource(
        R.string.bg_title_operation_format,
        stringResource(binaryNode.operation.displayStringRId()),
      ),
    tooltipText = stringResource(binaryNode.operation.getTooltip()),
  ) {
    EnumDropdown(
      label = stringResource(R.string.bg_operation),
      currentValue = binaryNode.operation,
      values = ALL_BINARY_OPS,
      displayName = { stringResource(it.displayStringRId()) },
      getItemVersion = { it.calculateMinimumRequiredVersion() },
      maxVersion = targetVersion,
      onSelected = { op ->
        onUpdate(NodeData.Behavior(binaryNode.safeCopy(operation = op)))
        onDropdownEditComplete()
      },
    )
  }
}
