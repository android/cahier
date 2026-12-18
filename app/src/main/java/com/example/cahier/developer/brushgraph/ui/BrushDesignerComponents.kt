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

package com.example.cahier.developer.brushgraph.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.ink.brush.Version
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.displayStringRId
import java.util.Locale

/** A reusable slider control for brush property editing. */
@Composable
internal fun BrushSliderControl(
  label: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
) {
  Column(modifier = Modifier.padding(vertical = 8.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(text = label, style = MaterialTheme.typography.bodyMedium)
      Text(
        text = String.format(Locale.US, "%.2f", value),
        style = MaterialTheme.typography.bodySmall,
      )
    }
    // TODO(b/573585033)
    @Suppress("DEPRECATION")
    Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
  }
}

/** A generic [ExposedDropdownMenuBox] for selecting from enum-like value lists. */
@Composable
internal fun <T> EnumDropdown(
  label: String,
  currentValue: T,
  values: List<T>,
  displayName: @Composable (T) -> String,
  onSelected: (T) -> Unit,
  modifier: Modifier = Modifier,
  getItemVersion: (T) -> Version = { Version.V0 },
  maxVersion: Version = Version.DEVELOPMENT,
  enabled: Boolean = true,
) {
  GroupedEnumDropdown(
    label = label,
    currentValue = currentValue,
    groups = listOf(DropdownGroup(label = null, items = values)),
    displayName = displayName,
    onSelected = onSelected,
    modifier = modifier,
    getItemVersion = getItemVersion,
    maxVersion = maxVersion,
    enabled = enabled,
  )
}

/** A section of items inside a [GroupedEnumDropdown]. Omit [label] to render without a header. */
internal data class DropdownGroup<T>(val label: String?, val items: List<T>)

/** A generic [ExposedDropdownMenuBox] displaying options organized into optional labeled groups. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> GroupedEnumDropdown(
  label: String,
  currentValue: T,
  groups: List<DropdownGroup<T>>,
  displayName: @Composable (T) -> String,
  onSelected: (T) -> Unit,
  modifier: Modifier = Modifier,
  getItemVersion: (T) -> Version = { Version.V0 },
  maxVersion: Version = Version.DEVELOPMENT,
  enabled: Boolean = true,
) {
  var expanded by remember { mutableStateOf(false) }
  val currentRequiredVersion = getItemVersion(currentValue)
  val isVersionMismatch = currentRequiredVersion > maxVersion
  val textFieldColors =
    if (isVersionMismatch) {
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.errorContainer,
        unfocusedContainerColor = MaterialTheme.colorScheme.errorContainer,
        errorContainerColor = MaterialTheme.colorScheme.errorContainer,
      )
    } else {
      OutlinedTextFieldDefaults.colors()
    }

  ExposedDropdownMenuBox(
    // NOMUTANTS -- Expanded semantics only; ExposedDropdownMenu controls menu visibility.
    expanded = expanded && enabled,
    onExpandedChange = { if (enabled) expanded = it },
    modifier = modifier,
  ) {
    // TODO(b/573149579)
    @Suppress("DEPRECATION")
    OutlinedTextField(
      value = displayName(currentValue),
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      label = { Text(label) },
      isError = isVersionMismatch,
      supportingText =
        if (isVersionMismatch) {
          {
            Text(
              stringResource(
                R.string.bg_requires_version,
                stringResource(currentRequiredVersion.displayStringRId()),
              )
            )
          }
        } else {
          null
        },
      // NOMUTANTS -- Only changes which way the arrow icon points.
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
      colors = textFieldColors,
      modifier =
        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled)
          .fillMaxWidth(),
    )
    ExposedDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
      for (group in groups) {
        if (group.label != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp),
          ) {
            HorizontalDivider(modifier = Modifier.weight(1f))
            Text(
              text = group.label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.outline,
              modifier = Modifier.padding(horizontal = 8.dp),
            )
            HorizontalDivider(modifier = Modifier.weight(1f))
          }
        }
        for (value in group.items) {
          val itemVersion = getItemVersion(value)
          val isCompatible = itemVersion <= maxVersion
          val itemLabel = displayName(value)
          DropdownMenuItem(
            enabled = isCompatible,
            text = {
              Text(
                if (isCompatible) {
                  itemLabel
                } else {
                  stringResource(
                    R.string.bg_requires_version_suffix,
                    itemLabel,
                    stringResource(itemVersion.displayStringRId()),
                  )
                }
              )
            },
            onClick = {
              onSelected(value)
              expanded = false
            },
          )
        }
      }
    }
  }
}
