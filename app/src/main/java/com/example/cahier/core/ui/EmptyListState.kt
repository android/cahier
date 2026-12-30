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

package com.example.cahier.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.cahier.R
import com.example.cahier.core.ui.theme.CahierAppTheme
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private object EmptyListStateDefaults {
  val FAB_SIZE = 56.dp
  val DEFAULT_FAB_MARGIN = 16.dp
  val ICON_CONTAINER_SIZE = 72.dp
  val ICON_SIZE = 36.dp
  val MAX_CONTENT_WIDTH = 300.dp
  val POINTER_GAP_TO_FAB = 12.dp
  val ARROW_WIDTH = 56.dp
  val ARROW_HEIGHT = 48.dp
  val ARROW_BOTTOM_OFFSET_FROM_FAB = 16.dp
  val ARROW_STROKE_WIDTH = 2.5.dp
  val ARROW_HEAD_LENGTH = 9.dp
  val PROMPT_END_OFFSET_FROM_FAB = 40.dp
  val PROMPT_BOTTOM_OFFSET_FROM_FAB = 68.dp
  val CALLOUT_TOP_CLEARANCE = 16.dp
  const val ARROW_ALPHA = 0.8f
  const val ARROW_HEAD_ANGLE_RADIANS = 32.0 * PI / 180.0
}

/**
 * Empty state for a list screen whose creation button is a bottom-end floating action button.
 *
 * Displays a centered [icon], [title], and [description], plus a bottom-end [actionPrompt] and
 * curved arrow pointing toward the floating action button. Set [showActionPointer] to `false` while
 * an expandable floating action button menu is open so the pointer does not sit behind the menu.
 *
 * @param icon Decorative icon representing the item type shown on the screen.
 * @param title Short heading stating that the list has no items yet.
 * @param description Supporting explanation of what will appear on the screen.
 * @param actionPrompt Callout text displayed near the curved arrow pointing to the create button.
 * @param modifier Modifier applied to the root container.
 * @param showActionPointer Whether to show the callout prompt and arrow pointing toward the FAB.
 * @param fabEndMargin Distance from this container's end edge to the FAB's end edge.
 * @param fabBottomMargin Distance from this container's bottom edge to the FAB's bottom edge.
 */
@Composable
fun EmptyListState(
  icon: Painter,
  title: String,
  description: String,
  actionPrompt: String,
  modifier: Modifier = Modifier,
  showActionPointer: Boolean = true,
  fabEndMargin: Dp = EmptyListStateDefaults.DEFAULT_FAB_MARGIN,
  fabBottomMargin: Dp = EmptyListStateDefaults.DEFAULT_FAB_MARGIN,
) {
  val density = LocalDensity.current
  var measuredCalloutHeightPx by
    remember(actionPrompt, fabEndMargin, fabBottomMargin) { mutableIntStateOf(0) }
  val minCalloutHeight =
    if (showActionPointer) {
      fabBottomMargin + EmptyListStateDefaults.FAB_SIZE
    } else {
      maxOf(
        fabBottomMargin + EmptyListStateDefaults.FAB_SIZE,
        with(density) { measuredCalloutHeightPx.toDp() },
      )
    }

  Column(modifier = modifier.fillMaxSize()) {
    Box(
      modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
          Modifier.widthIn(max = EmptyListStateDefaults.MAX_CONTENT_WIDTH)
            .verticalScroll(rememberScrollState()),
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.size(EmptyListStateDefaults.ICON_CONTAINER_SIZE),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              painter = icon,
              contentDescription = null,
              modifier = Modifier.size(EmptyListStateDefaults.ICON_SIZE),
            )
          }
        }
        Spacer(Modifier.height(20.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }

    // Reserve the measured callout height so expanded/translated prompts never overlap the centered
    // content and hiding the pointer while the FAB menu opens does not shift the centered content.
    Box(
      modifier = Modifier.fillMaxWidth().heightIn(min = minCalloutHeight),
      contentAlignment = Alignment.BottomEnd,
    ) {
      FabPointerCallout(
        visible = showActionPointer,
        prompt = actionPrompt,
        fabEndMargin = fabEndMargin,
        fabBottomMargin = fabBottomMargin,
        onMeasuredHeight = { heightPx ->
          if (showActionPointer && heightPx > 0) {
            measuredCalloutHeightPx = heightPx
          }
        },
      )
    }
  }
}

@Composable
private fun FabPointerCallout(
  visible: Boolean,
  prompt: String,
  fabEndMargin: Dp,
  fabBottomMargin: Dp,
  onMeasuredHeight: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
    Box(
      modifier = Modifier.onSizeChanged { onMeasuredHeight(it.height) },
      contentAlignment = Alignment.BottomEnd,
    ) {
      Text(
        text = prompt,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.End,
        modifier =
          Modifier.padding(
            start = 16.dp,
            top = EmptyListStateDefaults.CALLOUT_TOP_CLEARANCE,
            end = fabEndMargin + EmptyListStateDefaults.PROMPT_END_OFFSET_FROM_FAB,
            bottom = fabBottomMargin + EmptyListStateDefaults.PROMPT_BOTTOM_OFFSET_FROM_FAB,
          ),
      )
      CurvedFabArrow(
        color = MaterialTheme.colorScheme.primary.copy(alpha = EmptyListStateDefaults.ARROW_ALPHA),
        modifier =
          Modifier.padding(
              end =
                fabEndMargin +
                  EmptyListStateDefaults.FAB_SIZE +
                  EmptyListStateDefaults.POINTER_GAP_TO_FAB,
              bottom = fabBottomMargin + EmptyListStateDefaults.ARROW_BOTTOM_OFFSET_FROM_FAB,
            )
            .size(
              width = EmptyListStateDefaults.ARROW_WIDTH,
              height = EmptyListStateDefaults.ARROW_HEIGHT,
            ),
      )
    }
  }
}

/**
 * Draws a curved arrow sweeping from top-start to bottom-end (mirrored horizontally in RTL) so its
 * tip points horizontally toward the vertical center of an adjacent bottom-end FAB.
 */
@Composable
private fun CurvedFabArrow(color: Color, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val strokeWidthPx = EmptyListStateDefaults.ARROW_STROKE_WIDTH.toPx()
    val headLengthPx = EmptyListStateDefaults.ARROW_HEAD_LENGTH.toPx()
    val stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)

    val start = Offset(size.width * 0.14f, size.height * 0.06f)
    val control1 = Offset(size.width * 0.10f, size.height * 0.58f)
    val control2 = Offset(size.width * 0.46f, size.height * 0.78f)
    val end = Offset(size.width * 0.94f, size.height * 0.75f)

    // For a cubic Bezier curve, the tangent direction at t = 1 is along (end - control2).
    val angle = atan2((end.y - control2.y).toDouble(), (end.x - control2.x).toDouble())
    val wingAngle = EmptyListStateDefaults.ARROW_HEAD_ANGLE_RADIANS
    val upperWing =
      Offset(
        x = end.x - (headLengthPx * cos(angle - wingAngle)).toFloat(),
        y = end.y - (headLengthPx * sin(angle - wingAngle)).toFloat(),
      )
    val lowerWing =
      Offset(
        x = end.x - (headLengthPx * cos(angle + wingAngle)).toFloat(),
        y = end.y - (headLengthPx * sin(angle + wingAngle)).toFloat(),
      )

    val shaftPath =
      Path().apply {
        moveTo(start.x, start.y)
        cubicTo(control1.x, control1.y, control2.x, control2.y, end.x, end.y)
      }
    val headPath =
      Path().apply {
        moveTo(upperWing.x, upperWing.y)
        lineTo(end.x, end.y)
        lineTo(lowerWing.x, lowerWing.y)
      }

    val isRtl = layoutDirection == LayoutDirection.Rtl
    withTransform({
      if (isRtl) {
        scale(scaleX = -1f, scaleY = 1f, pivot = Offset(size.width / 2f, size.height / 2f))
      }
    }) {
      drawPath(path = shaftPath, color = color, style = stroke)
      drawPath(path = headPath, color = color, style = stroke)
    }
  }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 700)
@Composable
private fun EmptyListStatePreview() {
  CahierAppTheme {
    EmptyListState(
      icon = painterResource(R.drawable.stylus_note_24px),
      title = stringResource(R.string.no_notes_yet),
      description = stringResource(R.string.notes_empty_description),
      actionPrompt = stringResource(R.string.notes_empty_action_prompt),
    )
  }
}
