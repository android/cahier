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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.IntegralNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.ProgressDomainContext
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.data.getNumericLimits
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.NumericField

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun IntegralNodeFields(
  integralNode: IntegralNode,
  onUpdate: (NodeData) -> Unit,
  onFieldEditComplete: () -> Unit,
  onDropdownEditComplete: () -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  val limits = integralNode.integrateOver.getNumericLimits(ProgressDomainContext.INTEGRAL)
  Column(modifier = modifier) {
    Row(modifier = Modifier.fillMaxWidth()) {
      EnumDropdown(
        label = stringResource(R.string.bg_integrate_over),
        currentValue = integralNode.integrateOver,
        values = ALL_PROGRESS_DOMAINS,
        modifier = Modifier.weight(1f),
        displayName = { stringResource(it.displayStringRId()) },
        getItemVersion = { it.calculateMinimumRequiredVersion() },
        maxVersion = targetVersion,
        onSelected = { domain ->
          val newLimits = domain.getNumericLimits(ProgressDomainContext.INTEGRAL)
          val clampedStart =
            integralNode.integralValueRangeStart.coerceIn(newLimits.min, newLimits.max)
          val clampedEnd = integralNode.integralValueRangeEnd.coerceIn(newLimits.min, newLimits.max)

          onUpdate(
            NodeData.Behavior(
              integralNode.safeCopy(
                integrateOver = domain,
                integralValueRangeStart = clampedStart,
                integralValueRangeEnd = clampedEnd,
              )
            )
          )
          onDropdownEditComplete()
        },
      )
    }

    NumericField(
      title = stringResource(R.string.bg_label_range_start),
      value = integralNode.integralValueRangeStart,
      limits = limits,
      onValueChangeFinished = onFieldEditComplete,
    ) {
      onUpdate(NodeData.Behavior(integralNode.safeCopy(integralValueRangeStart = it)))
    }
    NumericField(
      title = stringResource(R.string.bg_label_range_end),
      value = integralNode.integralValueRangeEnd,
      limits = limits,
      onValueChangeFinished = onFieldEditComplete,
    ) {
      onUpdate(NodeData.Behavior(integralNode.safeCopy(integralValueRangeEnd = it)))
    }

    Row(modifier = Modifier.fillMaxWidth()) {
      EnumDropdown(
        label = stringResource(R.string.bg_out_of_range_behavior),
        currentValue = integralNode.integralOutOfRangeBehavior,
        values = ALL_OUT_OF_RANGE,
        modifier = Modifier.weight(1f),
        displayName = { stringResource(it.displayStringRId()) },
        getItemVersion = { it.calculateMinimumRequiredVersion() },
        maxVersion = targetVersion,
        onSelected = { oor ->
          onUpdate(NodeData.Behavior(integralNode.safeCopy(integralOutOfRangeBehavior = oor)))
        },
      )
    }
  }
}
