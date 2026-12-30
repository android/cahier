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

import androidx.annotation.VisibleForTesting
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.Version
import com.example.cahier.R
import com.example.cahier.core.data.CustomBrush
import com.example.cahier.core.ui.LocalTextureStore
import com.example.cahier.developer.brushgraph.data.TutorialStep
import com.example.cahier.developer.brushgraph.data.displayStringRId

@Composable
fun MoreOptionsMenu(
  expanded: Boolean,
  onDismiss: () -> Unit,
  isTutorialSandboxMode: Boolean,
  onSelectMode: () -> Unit,
  onTutorialAction: () -> Unit,
  onExport: () -> Unit,
  onImport: () -> Unit,
  onOrganize: () -> Unit,
  showTemplatesMenu: Boolean,
  onShowTemplatesMenuChange: (Boolean) -> Unit,
  onTemplateSelect: (BrushFamily) -> Unit,
  customBrushes: List<Pair<String, BrushFamily>>,
  onCustomBrushSelect: (BrushFamily) -> Unit,
  onOptions: () -> Unit,
) {
  val uriHandler = LocalUriHandler.current
  val textureStore = LocalTextureStore.current
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    DropdownMenuItem(text = { Text(stringResource(R.string.bg_select)) }, onClick = onSelectMode)
    DropdownMenuItem(
      text = {
        Text(
          if (isTutorialSandboxMode) {
            stringResource(R.string.bg_menu_exit_tutorial)
          } else {
            stringResource(R.string.bg_menu_tutorial)
          }
        )
      },
      onClick = onTutorialAction,
    )
    DropdownMenuItem(text = { Text(stringResource(R.string.bg_export)) }, onClick = onExport)
    DropdownMenuItem(
      text = { Text(stringResource(R.string.bg_import)) },
      onClick = onImport,
      // An import would replace the brush that the tutorial restores when it ends.
      enabled = !isTutorialSandboxMode,
    )
    DropdownMenuItem(text = { Text(stringResource(R.string.bg_organize)) }, onClick = onOrganize)
    var itemSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    Box {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.bg_templates)) },
        onClick = { onShowTemplatesMenuChange(true) },
        trailingIcon = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
        modifier = Modifier.onSizeChanged { itemSize = it },
      )
      DropdownMenu(
        expanded = showTemplatesMenu,
        onDismissRequest = { onShowTemplatesMenuChange(false) },
        offset = with(density) { DpOffset(x = itemSize.width.toDp(), y = -itemSize.height.toDp()) },
      ) {
        for ((title, brush) in
          listOf(
            R.string.bg_pressure_pen to StockBrushes.pressurePen(),
            R.string.marker to StockBrushes.marker(),
            R.string.highlighter to StockBrushes.highlighter(),
            R.string.dashed_line to StockBrushes.dashedLine(),
          )) {
          DropdownMenuItem(
            text = { Text(stringResource(title)) },
            onClick = {
              onTemplateSelect(brush)
              onShowTemplatesMenuChange(false)
            },
          )
        }
        var showEmojiSubMenu by remember { mutableStateOf(false) }
        var itemWidth by remember { mutableIntStateOf(0) }
        var itemHeight by remember { mutableIntStateOf(0) }
        val density = LocalDensity.current

        Box(
          modifier =
            Modifier.onSizeChanged {
              itemWidth = it.width
              itemHeight = it.height
            }
        ) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.emoji_highlighter)) },
            trailingIcon = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
            onClick = { showEmojiSubMenu = true },
          )
          DropdownMenu(
            expanded = showEmojiSubMenu,
            onDismissRequest = { showEmojiSubMenu = false },
            offset =
              DpOffset(
                x = density.run { itemWidth.toDp() },
                y = density.run { -itemHeight.toDp() },
              ),
            properties = PopupProperties(focusable = true),
          ) {
            for ((title, baseTextureId) in
              listOf(
                R.string.emoji_heart to "emoji-heart",
                R.string.emoji_star to "emoji-star",
                R.string.emoji_poop to "emoji-poop",
              )) {
              DropdownMenuItem(
                text = { Text(stringResource(title)) },
                onClick = {
                  onTemplateSelect(
                    StockBrushes.emojiHighlighter(
                      textureStore.builtInTextureId(baseTextureId),
                      showMiniEmojiTrail = true,
                    )
                  )
                  onShowTemplatesMenuChange(false)
                  showEmojiSubMenu = false
                },
              )
            }
          }
        }

        if (customBrushes.isNotEmpty()) {
          HorizontalDivider()
          Text(
            text = stringResource(R.string.bg_menu_custom_brushes),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          for ((name, family) in customBrushes) {
            DropdownMenuItem(
              text = { Text(name) },
              onClick = {
                onCustomBrushSelect(family)
                onShowTemplatesMenuChange(false)
              },
            )
          }
        }
      }
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
    DropdownMenuItem(text = { Text(stringResource(R.string.bg_options)) }, onClick = onOptions)
    DropdownMenuItem(
      text = { Text(stringResource(R.string.bg_menu_feedback)) },
      leadingIcon = {
        Icon(painterResource(R.drawable.outline_open_in_new_24), contentDescription = null)
      },
      onClick = {
        onDismiss()
        uriHandler.openUri("https://github.com/android/cahier/issues")
      },
    )
  }
}

@Composable
fun CreateNodeSpeedDial(
  isWideScreen: Boolean,
  isAnySidePaneOpen: Boolean,
  previewHeight: Dp,
  modifier: Modifier = Modifier,
  menuContent: @Composable (onClose: () -> Unit) -> Unit,
) {
  val fabPaddingBottom by
    animateDpAsState(
      targetValue =
        if (!isWideScreen && isAnySidePaneOpen) {
          maxOf(previewHeight, INSPECTOR_HEIGHT_PORTRAIT.dp) + 16.dp
        } else {
          previewHeight + 16.dp
        },
      label = "fabPaddingBottom",
    )

  val fabPaddingEnd by
    animateDpAsState(
      targetValue =
        if (isWideScreen && isAnySidePaneOpen) {
          (INSPECTOR_WIDTH_LANDSCAPE + 16).dp
        } else {
          16.dp
        },
      label = "fabPaddingEnd",
    )

  Box(modifier = modifier.padding(bottom = fabPaddingBottom, end = fabPaddingEnd).zIndex(2f)) {
    SpeedDial(
      contentDescription = stringResource(R.string.bg_cd_create_node),
      menuContent = menuContent,
    )
  }
}

/**
 * A round "+" button that opens a menu above it.
 *
 * @param contentDescription Describes the button to accessibility services.
 * @param menuContent The items of the menu. An item calls `onClose` to close the menu.
 */
@Composable
internal fun SpeedDial(
  contentDescription: String,
  modifier: Modifier = Modifier,
  menuContent: @Composable (onClose: () -> Unit) -> Unit,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  SpeedDial(
    expanded = expanded,
    onExpandedChange = { expanded = it },
    contentDescription = contentDescription,
    modifier = modifier,
    menuContent = menuContent,
  )
}

/**
 * Stateless overload of [SpeedDial] for callers that observe or control [expanded].
 *
 * @param expanded Whether the speed dial menu is currently open.
 * @param onExpandedChange Called when the user toggles or closes the speed dial menu.
 * @param contentDescription Describes the button to accessibility services.
 * @param menuContent The items of the menu. An item calls `onClose` to close the menu.
 */
@Composable
internal fun SpeedDial(
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  contentDescription: String,
  modifier: Modifier = Modifier,
  menuContent: @Composable (onClose: () -> Unit) -> Unit,
) {
  Column(modifier = modifier, horizontalAlignment = Alignment.End) {
    AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
      Surface(
        modifier = Modifier.padding(bottom = 8.dp).width(180.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
      ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
          menuContent { onExpandedChange(false) }
        }
      }
    }
    FloatingActionButton(
      onClick = { onExpandedChange(!expanded) },
      shape = CircleShape,
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
      Icon(
        if (expanded) Icons.Default.Close else Icons.Default.Add,
        contentDescription = contentDescription,
      )
    }
  }
}

/**
 * The color of Save and "Save As…" while the graph has an error. They look like disabled items, but
 * they can be tapped, so that a tap can say why the brush cannot be saved.
 */
@Composable
private fun cannotSaveContentColor(): Color =
  MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)

/**
 * The bar of actions at the top of the Brush Graph editor.
 *
 * @param canSave False while the graph has an error. Save and "Save As…" then look disabled, and
 *   [onSave] and [onSaveAs] are still called when they are tapped.
 */
@Composable
fun GraphActionMenu(
  onClose: () -> Unit,
  onExport: () -> Unit,
  onLoadBrushFile: () -> Unit,
  canSave: Boolean,
  onSave: () -> Unit,
  onSaveAs: () -> Unit,
  onOrganize: () -> Unit,
  onTutorialExitRequested: () -> Unit,
  presetBrushes: List<CustomBrush>,
  tutorialStep: TutorialStep?,
  isTutorialSandboxMode: Boolean,
  onEnterSelectionMode: () -> Unit,
  onLoadBrushFamily: (BrushFamily) -> Unit,
  onStartTutorialSandbox: () -> Unit,
  textFieldsLocked: Boolean,
  onToggleTextFieldsLocked: () -> Unit,
  modifier: Modifier = Modifier,
  currentVersion: Version = Version.V0,
  targetVersion: Version = Version.DEVELOPMENT,
  onTargetVersionSelected: (Version) -> Unit = {},
) {
  var showMoreMenu by rememberSaveable { mutableStateOf(false) }
  var showReorganizeConfirmation by rememberSaveable { mutableStateOf(false) }
  var showTemplatesMenu by rememberSaveable { mutableStateOf(false) }
  var showOptionsDialog by rememberSaveable { mutableStateOf(false) }
  var showTutorialWarningDialog by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(tutorialStep) {
    if (isTutorialSandboxMode && tutorialStep == null) {
      onTutorialExitRequested()
    }
  }

  TutorialWarningDialog(
    show = showTutorialWarningDialog,
    onDismiss = { showTutorialWarningDialog = false },
    onConfirm = {
      onStartTutorialSandbox()
      showTutorialWarningDialog = false
    },
  )

  OptionsDialog(
    show = showOptionsDialog,
    onDismiss = { showOptionsDialog = false },
    textFieldsLocked = textFieldsLocked,
    onToggleTextFieldsLocked = onToggleTextFieldsLocked,
  )

  ReorganizeConfirmationDialog(
    show = showReorganizeConfirmation,
    onDismiss = { showReorganizeConfirmation = false },
    onConfirm = {
      onOrganize()
      showReorganizeConfirmation = false
    },
  )

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(32.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
    tonalElevation = 4.dp,
    shadowElevation = 8.dp,
  ) {
    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onClose,
        colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Transparent),
      ) {
        Icon(
          Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = stringResource(R.string.bg_cd_exit),
        )
      }

      VerticalDivider(
        modifier = Modifier.height(24.dp).padding(horizontal = 4.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
      )

      Box {
        IconButton(onClick = { showMoreMenu = true }) {
          Icon(
            Icons.Default.MoreVert,
            contentDescription = stringResource(R.string.bg_cd_more_options),
          )
        }

        MoreOptionsMenu(
          expanded = showMoreMenu,
          onDismiss = { showMoreMenu = false },
          isTutorialSandboxMode = isTutorialSandboxMode,
          onSelectMode = {
            onEnterSelectionMode()
            showTemplatesMenu = false
            showMoreMenu = false
          },
          onTutorialAction = {
            showMoreMenu = false
            if (isTutorialSandboxMode) {
              onTutorialExitRequested()
            } else {
              showTutorialWarningDialog = true
            }
          },
          onExport = {
            showMoreMenu = false
            onExport()
          },
          onImport = {
            showMoreMenu = false
            onLoadBrushFile()
          },
          onOrganize = {
            showMoreMenu = false
            showReorganizeConfirmation = true
          },
          showTemplatesMenu = showTemplatesMenu,
          onShowTemplatesMenuChange = { showTemplatesMenu = it },
          onTemplateSelect = { family ->
            onLoadBrushFamily(family)
            showTemplatesMenu = false
            showMoreMenu = false
          },
          customBrushes = presetBrushes.map { it.name to it.brushFamily },
          onCustomBrushSelect = { family ->
            onLoadBrushFamily(family)
            showTemplatesMenu = false
            showMoreMenu = false
          },
          onOptions = {
            showMoreMenu = false
            showOptionsDialog = true
          },
        )
      }

      Spacer(Modifier.width(4.dp))

      VersionSelectorMenu(
        currentVersion = currentVersion,
        targetVersion = targetVersion,
        onTargetVersionSelected = onTargetVersionSelected,
      )

      Spacer(Modifier.width(8.dp))

      SaveSplitButton(
        canSave = canSave,
        // The tutorial builds its brush in place of the brush in the editor, so that brush cannot
        // be saved while the tutorial runs.
        enabled = !isTutorialSandboxMode,
        onSave = onSave,
        onSaveAs = onSaveAs,
      )
    }
  }
}

/**
 * Split button for saving the brush in the editor: the leading button saves directly, and the
 * trailing dropdown exposes "Save As…".
 */
@Composable
private fun SaveSplitButton(
  canSave: Boolean,
  enabled: Boolean,
  onSave: () -> Unit,
  onSaveAs: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  val colors =
    if (canSave) {
      ButtonDefaults.buttonColors()
    } else {
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
        contentColor = cannotSaveContentColor(),
      )
    }

  Box(modifier = modifier) {
    SplitButtonLayout(
      leadingButton = {
        SplitButtonDefaults.LeadingButton(onClick = onSave, enabled = enabled, colors = colors) {
          Text(stringResource(R.string.bg_save), maxLines = 1, softWrap = false)
        }
      },
      trailingButton = {
        val rotation by
          animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            label = "SaveMenuArrowRotation",
          )
        val expandedStateDescription =
          stringResource(if (expanded) R.string.bg_state_expanded else R.string.bg_state_collapsed)
        SplitButtonDefaults.TrailingButton(
          checked = expanded,
          onCheckedChange = { expanded = it },
          enabled = enabled,
          colors = colors,
          modifier = Modifier.semantics { stateDescription = expandedStateDescription },
        ) {
          Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = stringResource(R.string.bg_cd_more_save_options),
            modifier =
              Modifier.size(SplitButtonDefaults.SmallTrailingButtonIconSize).graphicsLayer {
                rotationZ = rotation
              },
          )
        }
      },
    )

    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = {
          Text(
            stringResource(R.string.bg_menu_save_as),
            color = if (canSave) Color.Unspecified else cannotSaveContentColor(),
          )
        },
        onClick = {
          expanded = false
          onSaveAs()
        },
      )
    }
  }
}

private val ALL_VERSIONS: List<Version> =
  listOf(Version.V0, Version.V1, Version.V2, Version.DEVELOPMENT)

@VisibleForTesting
@Composable
internal fun VersionSelectorMenu(
  currentVersion: Version,
  targetVersion: Version,
  onTargetVersionSelected: (Version) -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  val isVersionMismatch = currentVersion > targetVersion

  Box(modifier = modifier) {
    Surface(
      onClick = { expanded = true },
      shape = RoundedCornerShape(16.dp),
      color =
        if (isVersionMismatch) {
          MaterialTheme.colorScheme.errorContainer
        } else {
          MaterialTheme.colorScheme.surfaceVariant
        },
      contentColor =
        if (isVersionMismatch) {
          MaterialTheme.colorScheme.onErrorContainer
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      modifier = Modifier.heightIn(min = 40.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 12.dp, end = 6.dp),
      ) {
        Text(
          text = stringResource(targetVersion.shortDisplayStringRId()),
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          softWrap = false,
        )
        Icon(
          imageVector = Icons.Default.ArrowDropDown,
          contentDescription = stringResource(R.string.bg_cd_target_version),
        )
      }
    }

    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
          text =
            stringResource(
              R.string.bg_version_current_brush,
              stringResource(currentVersion.displayStringRId()),
            ),
          style = MaterialTheme.typography.labelMedium,
          color =
            if (isVersionMismatch) {
              MaterialTheme.colorScheme.error
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = stringResource(R.string.bg_version_select_target),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      HorizontalDivider()
      for (version in ALL_VERSIONS) {
        DropdownMenuItem(
          text = { Text(stringResource(version.displayStringRId())) },
          trailingIcon =
            if (version == targetVersion) {
              { Icon(Icons.Default.Check, contentDescription = null) }
            } else {
              null
            },
          onClick = {
            onTargetVersionSelected(version)
            expanded = false
          },
        )
      }
    }
  }
}
