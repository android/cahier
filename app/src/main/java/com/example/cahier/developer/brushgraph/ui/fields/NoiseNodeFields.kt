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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.NoiseNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.data.ProgressDomainContext
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.data.getNumericLimits
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.FieldWithTooltip
import com.example.cahier.developer.brushgraph.ui.NumericField
import com.example.cahier.developer.brushgraph.ui.getTooltip

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun NoiseNodeFields(
  noiseNode: NoiseNode,
  onUpdate: (NodeData) -> Unit,
  onFieldEditComplete: () -> Unit,
  onDropdownEditComplete: () -> Unit,
  textFieldsLocked: Boolean,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  val limits = noiseNode.varyOver.getNumericLimits(ProgressDomainContext.NOISE)

  Column(modifier = modifier) {
    NumericField(
      title = stringResource(R.string.bg_label_seed),
      value = noiseNode.seed.toFloat(),
      limits = NumericLimits(0f, 100f, 1f),
      onValueChanged = { onUpdate(NodeData.Behavior(noiseNode.safeCopy(seed = it.toInt()))) },
      onValueChangeFinished = onFieldEditComplete,
    )

    FieldWithTooltip(
      tooltipTitle =
        stringResource(
          R.string.bg_title_vary_over_format,
          stringResource(noiseNode.varyOver.displayStringRId()),
        ),
      tooltipText = stringResource(noiseNode.varyOver.getTooltip()),
    ) {
      EnumDropdown(
        label = stringResource(R.string.bg_vary_over),
        currentValue = noiseNode.varyOver,
        values = ALL_PROGRESS_DOMAINS,
        displayName = { stringResource(it.displayStringRId()) },
        getItemVersion = { it.calculateMinimumRequiredVersion() },
        maxVersion = targetVersion,
        onSelected = { domain ->
          val newLimits = domain.getNumericLimits(ProgressDomainContext.NOISE)
          val clampedBasePeriod = noiseNode.basePeriod.coerceIn(newLimits.min, newLimits.max)

          onUpdate(
            NodeData.Behavior(noiseNode.safeCopy(varyOver = domain, basePeriod = clampedBasePeriod))
          )
          onDropdownEditComplete()
        },
      )
    }

    NumericField(
      title = stringResource(R.string.bg_label_base_period),
      value = noiseNode.basePeriod,
      limits = limits,
      onValueChanged = { onUpdate(NodeData.Behavior(noiseNode.safeCopy(basePeriod = it))) },
      onValueChangeFinished = onFieldEditComplete,
    )
  }
}
