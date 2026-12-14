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
import androidx.ink.brush.behavior.ConstantNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.ui.NumericField

@Composable
fun ConstantNodeFields(
  constantNode: ConstantNode,
  onUpdate: (NodeData) -> Unit,
  onFieldEditComplete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  NumericField(
    modifier = modifier,
    title = stringResource(R.string.bg_port_value),
    value = constantNode.value,
    limits = NumericLimits(-100f, 100f, 0.01f),
    onValueChanged = { onUpdate(NodeData.Behavior(constantNode.safeCopy(value = it))) },
    onValueChangeFinished = onFieldEditComplete,
  )
}
