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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.EasingFunction
import androidx.ink.brush.behavior.EasingFunction.CubicBezier
import androidx.ink.brush.behavior.EasingFunction.Linear
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.EasingFunction.StepPosition
import androidx.ink.brush.behavior.EasingFunction.Steps
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.geometry.ImmutableVec
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.NumericField
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.reflect.KClass

@Composable
fun ResponseNodeFields(
  responseNode: ResponseNode,
  onUpdate: (NodeData) -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  Column(modifier = modifier) {
    CurvePreviewWidget(
      responseCurve = responseNode.responseCurve,
      modifier = Modifier.padding(bottom = 8.dp),
    )
    ResponseCurveWidget(
      responseCurve = responseNode.responseCurve,
      targetVersion = targetVersion,
      onResponseCurveChanged = {
        onUpdate(NodeData.Behavior(responseNode.safeCopy(responseCurve = it)))
      },
    )
  }
}

@Composable
fun CurvePreviewWidget(responseCurve: EasingFunction, modifier: Modifier = Modifier) {
  BoxWithConstraints(
    modifier =
      modifier.height(120.dp).fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant)
  ) {
    val widthPx = constraints.maxWidth.toFloat()
    val heightPx = constraints.maxHeight.toFloat()

    val backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outline
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = Modifier.fillMaxSize()) {
      // Background and Grid
      drawRect(backgroundColor)
      val centerY = heightPx * 0.8f
      val scaleY = heightPx * 0.6f

      // Zero line
      drawLine(outlineColor, Offset(0f, centerY), Offset(widthPx, centerY))
      // One line
      drawLine(outlineVariantColor, Offset(0f, centerY - scaleY), Offset(widthPx, centerY - scaleY))

      val path = Path()
      when (responseCurve) {
        is CubicBezier -> {
          path.moveTo(0f, centerY)
          path.cubicTo(
            responseCurve.p1.x * widthPx,
            centerY - responseCurve.p1.y * scaleY,
            responseCurve.p2.x * widthPx,
            centerY - responseCurve.p2.y * scaleY,
            widthPx,
            centerY - scaleY,
          )
        }

        is Steps -> {
          val steps = responseCurve.stepCount.coerceAtLeast(1)
          val position = responseCurve.stepPosition
          path.moveTo(0f, centerY)
          val numSamples = 200
          for (i in 0..numSamples) {
            val x = i.toFloat() / numSamples
            val yVal = evaluateSteps(x, steps, position)
            val px = x * widthPx
            val py = centerY - yVal * scaleY
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
          }
        }

        is Linear -> {
          val points = responseCurve.points
          path.moveTo(0f, centerY)
          if (points.isEmpty()) {
            path.lineTo(widthPx, centerY - scaleY)
          } else {
            for (pt in points) {
              path.lineTo(pt.x * widthPx, centerY - pt.y * scaleY)
            }
            path.lineTo(widthPx, centerY - scaleY)
          }
        }

        is Predefined -> {
          when (responseCurve) {
            Predefined.LINEAR -> {
              path.moveTo(0f, centerY)
              path.lineTo(widthPx, centerY - scaleY)
            }

            Predefined.STEP_START -> {
              path.moveTo(0f, centerY - scaleY)
              path.lineTo(widthPx, centerY - scaleY)
            }

            Predefined.STEP_END -> {
              path.moveTo(0f, centerY)
              path.lineTo(widthPx, centerY)
              path.lineTo(widthPx, centerY - scaleY)
            }

            else -> {
              val y1: Float
              val x2: Float
              val y2: Float
              val x1: Float

              when (responseCurve) {
                Predefined.EASE -> {
                  x1 = 0.25f
                  y1 = 0.1f
                  x2 = 0.25f
                  y2 = 1f
                }

                Predefined.EASE_IN -> {
                  x1 = 0.42f
                  y1 = 0f
                  x2 = 1f
                  y2 = 1f
                }

                Predefined.EASE_OUT -> {
                  x1 = 0f
                  y1 = 0f
                  x2 = 0.58f
                  y2 = 1f
                }

                Predefined.EASE_IN_OUT -> {
                  x1 = 0.42f
                  y1 = 0f
                  x2 = 0.58f
                  y2 = 1f
                }

                else -> {
                  x1 = 0f
                  y1 = 0f
                  x2 = 1f
                  y2 = 1f
                }
              }
              path.moveTo(0f, centerY)
              path.cubicTo(
                x1 * widthPx,
                centerY - y1 * scaleY,
                x2 * widthPx,
                centerY - y2 * scaleY,
                widthPx,
                centerY - scaleY,
              )
            }
          }
        }

        else -> {
          path.moveTo(0f, centerY)
          path.lineTo(widthPx, centerY - scaleY)
        }
      }
      drawPath(path, primaryColor, style = DrawStroke(width = 3.dp.toPx()))
    }
  }
}

private fun evaluateSteps(x: Float, n: Int, position: StepPosition): Float {
  val xClamped = x.coerceIn(0f, 1f)
  return when (position) {
    StepPosition.JUMP_START -> {
      ceil(xClamped * n).coerceAtLeast(1f) / n
    }

    StepPosition.JUMP_BOTH -> {
      floor(xClamped * (n + 1) + 1f) / (n + 1)
    }

    StepPosition.JUMP_NONE -> {
      if (n <= 1) xClamped else floor(xClamped * (n - 1)) / (n - 1)
    }

    else -> {
      floor(xClamped * n) / n
    }
  }
}

private val DEFAULT_EASING_FUNCTIONS: Map<KClass<out EasingFunction>, Lazy<EasingFunction>> =
  mapOf(
    Predefined::class to lazy { Predefined.LINEAR },
    CubicBezier::class to lazy { CubicBezier(ImmutableVec(0.5f, 0f), ImmutableVec(0.5f, 1f)) },
    Steps::class to lazy { Steps(3, StepPosition.JUMP_START) },
    Linear::class to lazy { Linear(emptyList()) },
  )

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun ResponseCurveWidget(
  responseCurve: EasingFunction,
  onResponseCurveChanged: (EasingFunction) -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  val currentClass: KClass<out EasingFunction> = responseCurve::class
  val tabs: List<KClass<out EasingFunction>> = DEFAULT_EASING_FUNCTIONS.keys.toList()

  val selectedTabIndex = tabs.indexOf(currentClass).coerceAtLeast(0)

  Column(modifier = modifier) {
    // TODO(b/573252376)
    @Suppress("DEPRECATION")
    TabRow(selectedTabIndex = selectedTabIndex) {
      tabs.forEachIndexed { index, curveClass ->
        val tabVersion =
          DEFAULT_EASING_FUNCTIONS[curveClass]?.value?.calculateMinimumRequiredVersion()
            ?: Version.DEVELOPMENT
        val isSelected = selectedTabIndex == index
        Tab(
          selected = isSelected,
          enabled = tabVersion <= targetVersion || isSelected,
          onClick = {
            if (currentClass != curveClass) {
              DEFAULT_EASING_FUNCTIONS[curveClass]?.value?.let { onResponseCurveChanged(it) }
            }
          },
          text = { Text(stringResource(curveClass.displayStringRId())) },
        )
      }
    }

    Box(
      modifier =
        Modifier.padding(vertical = 8.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
      when (responseCurve) {
        is CubicBezier -> CubicBezierWidget(responseCurve) { onResponseCurveChanged(it) }

        is Steps ->
          StepsWidget(responseCurve, targetVersion = targetVersion) { onResponseCurveChanged(it) }

        is Predefined ->
          PredefinedFunctionWidget(responseCurve, targetVersion = targetVersion) {
            onResponseCurveChanged(it)
          }

        is Linear -> LinearWidget(responseCurve) { onResponseCurveChanged(it) }

        else ->
          Text(stringResource(R.string.bg_unknown_curve_type), modifier = Modifier.padding(16.dp))
      }
    }
  }
}

@Composable
fun LinearWidget(curve: Linear, modifier: Modifier = Modifier, onCurveChanged: (Linear) -> Unit) {
  val points = curve.points
  Column(modifier = modifier.padding(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(text = stringResource(R.string.bg_points), style = MaterialTheme.typography.titleSmall)
      IconButton(
        onClick = {
          val newX = if (points.isNotEmpty()) (points.last().x + 1f) / 2f else 0.5f
          val newY = if (points.isNotEmpty()) (points.last().y + 1f) / 2f else 0.5f
          onCurveChanged(curve.safeCopy(points + ImmutableVec(newX.coerceIn(0f, 1f), newY)))
        }
      ) {
        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.bg_cd_add_point))
      }
    }

    for (i in points.indices) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          val minX = if (i > 0) points[i - 1].x else 0f
          val maxX = if (i < points.lastIndex) points[i + 1].x else 1f
          NumericField(
            title = "X",
            value = points[i].x,
            limits = NumericLimits(minX, maxX, 0.01f),
            onValueChanged = { newValue ->
              val newPoints = points.toMutableList()
              newPoints[i] = ImmutableVec(newValue, points[i].y)
              onCurveChanged(curve.safeCopy(newPoints))
            },
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          NumericField(
            title = "Y",
            value = points[i].y,
            limits = NumericLimits(-2f, 2f, 0.01f),
            onValueChanged = { newValue ->
              val newPoints = points.toMutableList()
              newPoints[i] = ImmutableVec(points[i].x, newValue)
              onCurveChanged(curve.safeCopy(newPoints))
            },
          )
        }
        IconButton(
          onClick = {
            val newPoints = points.toMutableList()
            if (i < newPoints.size) {
              newPoints.removeAt(i)
            }
            onCurveChanged(curve.safeCopy(newPoints))
          }
        ) {
          Icon(
            Icons.Default.Remove,
            contentDescription = stringResource(R.string.bg_cd_remove_point),
          )
        }
      }
    }
  }
}

@Composable
fun CubicBezierWidget(
  curve: CubicBezier,
  modifier: Modifier = Modifier,
  onCurveChanged: (CubicBezier) -> Unit,
) {
  Column(modifier = modifier.padding(8.dp)) {
    NumericField(
      title = "x1",
      value = curve.p1.x,
      limits = NumericLimits(0f, 1f, 0.01f),
      onValueChanged = { onCurveChanged(curve.safeCopy(p1 = ImmutableVec(it, curve.p1.y))) },
    )
    NumericField(
      title = "y1",
      value = curve.p1.y,
      limits = NumericLimits(-2f, 2f, 0.01f),
      onValueChanged = { onCurveChanged(curve.safeCopy(p1 = ImmutableVec(curve.p1.x, it))) },
    )
    NumericField(
      title = "x2",
      value = curve.p2.x,
      limits = NumericLimits(0f, 1f, 0.01f),
      onValueChanged = { onCurveChanged(curve.safeCopy(p2 = ImmutableVec(it, curve.p2.y))) },
    )
    NumericField(
      title = "y2",
      value = curve.p2.y,
      limits = NumericLimits(-2f, 2f, 0.01f),
      onValueChanged = { onCurveChanged(curve.safeCopy(p2 = ImmutableVec(curve.p2.x, it))) },
    )
  }
}

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun StepsWidget(
  curve: Steps,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
  onCurveChanged: (Steps) -> Unit,
) {
  Column(modifier = modifier.padding(8.dp)) {
    NumericField(
      title = stringResource(R.string.bg_label_step_count),
      value = curve.stepCount.toFloat(),
      limits = NumericLimits(1f, 20f, 1f),
      onValueChanged = { onCurveChanged(curve.safeCopy(stepCount = it.toInt())) },
    )
    EnumDropdown(
      label = stringResource(R.string.bg_step_position),
      currentValue = curve.stepPosition,
      values =
        listOf(
          StepPosition.JUMP_END,
          StepPosition.JUMP_START,
          StepPosition.JUMP_NONE,
          StepPosition.JUMP_BOTH,
        ),
      displayName = { stringResource(it.displayStringRId()) },
      getItemVersion = { it.calculateMinimumRequiredVersion() },
      maxVersion = targetVersion,
      onSelected = { position -> onCurveChanged(curve.safeCopy(stepPosition = position)) },
    )
  }
}

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun PredefinedFunctionWidget(
  current: Predefined,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
  onChanged: (Predefined) -> Unit,
) {
  EnumDropdown(
    label = stringResource(R.string.bg_predefined_function),
    currentValue = current,
    values =
      listOf(
        Predefined.LINEAR,
        Predefined.EASE,
        Predefined.EASE_IN,
        Predefined.EASE_OUT,
        Predefined.EASE_IN_OUT,
        Predefined.STEP_START,
        Predefined.STEP_END,
      ),
    modifier = modifier.padding(8.dp),
    displayName = { stringResource(it.displayStringRId()) },
    getItemVersion = { it.calculateMinimumRequiredVersion() },
    maxVersion = targetVersion,
    onSelected = { func -> onChanged(func) },
  )
}
