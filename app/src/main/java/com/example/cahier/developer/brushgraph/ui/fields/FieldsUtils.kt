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
@file:OptIn(ExperimentalInkBarrelTwistApi::class, ExperimentalInkAnimationApi::class)

package com.example.cahier.developer.brushgraph.ui.fields

import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.ExperimentalInkBarrelTwistApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.IntegralNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.InterpolationNode.Interpolation
import androidx.ink.brush.behavior.Node
import androidx.ink.brush.behavior.NoiseNode
import androidx.ink.brush.behavior.OutOfRange
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.PolarTargetNode.PolarTarget
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TargetNode.Target
import androidx.ink.brush.behavior.ToolTypeFilterNode
import kotlin.reflect.KClass

internal val SOURCES_INPUT =
  listOf(
    Source.NORMALIZED_PRESSURE,
    Source.TILT_IN_RADIANS,
    Source.TILT_X_IN_RADIANS,
    Source.TILT_Y_IN_RADIANS,
    Source.ORIENTATION_IN_RADIANS,
    Source.ORIENTATION_ABOUT_ZERO_IN_RADIANS,
    Source.BARREL_TWIST_IN_RADIANS,
    Source.BARREL_TWIST_ABOUT_ZERO_IN_RADIANS,
  )

internal val SOURCES_MOVEMENT =
  listOf(
    Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND,
    Source.SPEED_IN_CENTIMETERS_PER_SECOND,
    Source.VELOCITY_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND,
    Source.VELOCITY_X_IN_CENTIMETERS_PER_SECOND,
    Source.VELOCITY_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND,
    Source.VELOCITY_Y_IN_CENTIMETERS_PER_SECOND,
    Source.DIRECTION_IN_RADIANS,
    Source.DIRECTION_ABOUT_ZERO_IN_RADIANS,
    Source.NORMALIZED_DIRECTION_X,
    Source.NORMALIZED_DIRECTION_Y,
  )

internal val SOURCES_DISTANCE =
  listOf(
    Source.DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE,
    Source.DISTANCE_TRAVELED_IN_CENTIMETERS,
    Source.PREDICTED_DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE,
    Source.PREDICTED_DISTANCE_TRAVELED_IN_CENTIMETERS,
    Source.DISTANCE_REMAINING_IN_MULTIPLES_OF_BRUSH_SIZE,
    Source.DISTANCE_REMAINING_AS_FRACTION_OF_STROKE_LENGTH,
  )

internal val SOURCES_TIME =
  listOf(
    Source.TIME_OF_INPUT_IN_SECONDS,
    Source.PREDICTED_TIME_ELAPSED_IN_SECONDS,
    Source.TIME_SINCE_INPUT_IN_SECONDS,
    Source.TIME_SINCE_STROKE_END_IN_SECONDS,
    Source.TIME_FROM_INPUT_TO_STROKE_END_IN_SECONDS,
  )

internal val SOURCES_ACCELERATION =
  listOf(
    Source.ACCELERATION_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_IN_CENTIMETERS_PER_SECOND_SQUARED,
    Source.ACCELERATION_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_X_IN_CENTIMETERS_PER_SECOND_SQUARED,
    Source.ACCELERATION_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_Y_IN_CENTIMETERS_PER_SECOND_SQUARED,
    Source.ACCELERATION_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_FORWARD_IN_CENTIMETERS_PER_SECOND_SQUARED,
    Source.ACCELERATION_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_LATERAL_IN_CENTIMETERS_PER_SECOND_SQUARED,
  )

internal val TARGETS_SIZE_SHAPE =
  listOf(
    Target.WIDTH_MULTIPLIER,
    Target.HEIGHT_MULTIPLIER,
    Target.SIZE_MULTIPLIER,
    Target.SLANT_OFFSET_IN_RADIANS,
    Target.PINCH_OFFSET,
    Target.ROTATION_OFFSET_IN_RADIANS,
    Target.CORNER_ROUNDING_OFFSET,
  )

internal val TARGETS_POSITION =
  listOf(
    Target.POSITION_OFFSET_X_IN_MULTIPLES_OF_BRUSH_SIZE,
    Target.POSITION_OFFSET_Y_IN_MULTIPLES_OF_BRUSH_SIZE,
    Target.POSITION_OFFSET_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE,
    Target.POSITION_OFFSET_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE,
  )

internal val TARGETS_COLOR_OPACITY =
  listOf(
    Target.HUE_OFFSET_IN_RADIANS,
    Target.CHROMA_MULTIPLIER,
    Target.LIGHTNESS_OFFSET,
    Target.OPACITY_MULTIPLIER,
  )

internal val ALL_POLAR_TARGETS =
  arrayOf(
    PolarTarget.POSITION_OFFSET_ABSOLUTE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
    PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
  )

internal val ALL_BINARY_OPS =
  arrayOf(
    BinaryOp.PRODUCT,
    BinaryOp.SUM,
    BinaryOp.MIN,
    BinaryOp.MAX,
    BinaryOp.AND_THEN,
    BinaryOp.OR_ELSE,
    BinaryOp.XOR_ELSE,
  )

internal val ALL_OUT_OF_RANGE = arrayOf(OutOfRange.CLAMP, OutOfRange.REPEAT, OutOfRange.MIRROR)

internal val ALL_PROGRESS_DOMAINS =
  arrayOf(
    ProgressDomain.DISTANCE_IN_CENTIMETERS,
    ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE,
    ProgressDomain.TIME_IN_SECONDS,
  )

internal val ALL_INTERPOLATIONS = arrayOf(Interpolation.LERP, Interpolation.INVERSE_LERP)

internal val ALL_TOOL_TYPES =
  arrayOf(InputToolType.STYLUS, InputToolType.TOUCH, InputToolType.MOUSE, InputToolType.UNKNOWN)

internal fun Source.isAngle(): Boolean {
  return this == Source.TILT_IN_RADIANS ||
    this == Source.TILT_X_IN_RADIANS ||
    this == Source.TILT_Y_IN_RADIANS ||
    this == Source.DIRECTION_IN_RADIANS ||
    this == Source.ORIENTATION_IN_RADIANS ||
    this == Source.DIRECTION_ABOUT_ZERO_IN_RADIANS ||
    this == Source.ORIENTATION_ABOUT_ZERO_IN_RADIANS
}

internal fun Target.isAngle(): Boolean {
  return this == Target.ROTATION_OFFSET_IN_RADIANS ||
    this == Target.HUE_OFFSET_IN_RADIANS ||
    this == Target.SLANT_OFFSET_IN_RADIANS
}

internal val NODE_TYPES_START: List<KClass<out Node>> =
  listOf(SourceNode::class, ConstantNode::class, NoiseNode::class)

internal val NODE_TYPES_OPERATOR: List<KClass<out Node>> =
  listOf(
    ToolTypeFilterNode::class,
    DampingNode::class,
    ResponseNode::class,
    IntegralNode::class,
    BinaryOpNode::class,
    InterpolationNode::class,
  )

internal val NODE_TYPES_TERMINAL: List<KClass<out Node>> =
  listOf(TargetNode::class, PolarTargetNode::class)
