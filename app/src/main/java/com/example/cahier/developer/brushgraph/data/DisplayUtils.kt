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

package com.example.cahier.developer.brushgraph.data

import androidx.ink.brush.BrushFamily.InputModel
import androidx.ink.brush.BrushFamily.InputModel.SlidingWindowModel
import androidx.ink.brush.BrushPaint.AnimationRepeatMode
import androidx.ink.brush.BrushPaint.ColorFunction
import androidx.ink.brush.BrushPaint.ColorFunction.ChromaMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.HueOffset
import androidx.ink.brush.BrushPaint.ColorFunction.LightnessOffset
import androidx.ink.brush.BrushPaint.ColorFunction.OpacityMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.ReplaceColor
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TextureLayer.SizeUnit
import androidx.ink.brush.BrushPaint.TextureLayer.Wrap
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushPaint.TilingTexture.Origin
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.ExperimentalInkBarrelTwistApi
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.EasingFunction
import androidx.ink.brush.behavior.EasingFunction.CubicBezier
import androidx.ink.brush.behavior.EasingFunction.Linear
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.EasingFunction.StepPosition
import androidx.ink.brush.behavior.EasingFunction.Steps
import androidx.ink.brush.behavior.IntegralNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.InterpolationNode.Interpolation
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
import com.example.cahier.R
import kotlin.reflect.KClass

fun Version.displayStringRId(): Int =
  when (this) {
    Version.V0 -> R.string.bg_version_v0
    Version.V1 -> R.string.bg_version_v1
    Version.V2 -> R.string.bg_version_v2
    Version.DEVELOPMENT -> R.string.bg_version_development
    else -> R.string.bg_node_unknown
  }

val TextureLayer.clientTextureId: String
  get() =
    when (this) {
      is TilingTexture -> clientTextureId
      is StampingTexture -> clientTextureId
      else -> ""
    }

/**
 * Returns a copy of this layer that uses the texture [clientTextureId], or null if this layer has a
 * type that Brush Graph does not support.
 */
fun TextureLayer.withClientTextureId(clientTextureId: String): TextureLayer? =
  when (this) {
    is TilingTexture -> copy(clientTextureId = clientTextureId)
    is StampingTexture -> copy(clientTextureId = clientTextureId)
    else -> null
  }

fun Source.displayStringRId(): Int =
  when (this) {
    Source.NORMALIZED_PRESSURE -> R.string.bg_source_normalized_pressure
    Source.TILT_IN_RADIANS -> R.string.bg_source_tilt
    Source.TILT_X_IN_RADIANS -> R.string.bg_source_tilt_x
    Source.TILT_Y_IN_RADIANS -> R.string.bg_source_tilt_y
    Source.ORIENTATION_IN_RADIANS -> R.string.bg_source_orientation
    Source.ORIENTATION_ABOUT_ZERO_IN_RADIANS -> R.string.bg_source_orientation_about_zero
    Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND -> R.string.bg_source_speed
    Source.VELOCITY_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND -> R.string.bg_source_velocity_x
    Source.VELOCITY_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND -> R.string.bg_source_velocity_y
    Source.DIRECTION_IN_RADIANS -> R.string.bg_source_direction
    Source.DIRECTION_ABOUT_ZERO_IN_RADIANS -> R.string.bg_source_direction_about_zero
    Source.NORMALIZED_DIRECTION_X -> R.string.bg_source_normalized_direction_x
    Source.NORMALIZED_DIRECTION_Y -> R.string.bg_source_normalized_direction_y
    Source.DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE -> R.string.bg_source_distance_traveled
    Source.TIME_OF_INPUT_IN_SECONDS -> R.string.bg_source_time_of_input_s
    Source.TIME_FROM_INPUT_TO_STROKE_END_IN_SECONDS ->
      R.string.bg_source_time_from_input_to_stroke_end_s
    Source.PREDICTED_DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_source_predicted_distance_traveled
    Source.PREDICTED_TIME_ELAPSED_IN_SECONDS -> R.string.bg_source_predicted_time_elapsed_s
    Source.DISTANCE_REMAINING_IN_MULTIPLES_OF_BRUSH_SIZE -> R.string.bg_source_distance_remaining
    Source.TIME_SINCE_INPUT_IN_SECONDS -> R.string.bg_source_time_since_input_s
    Source.TIME_SINCE_STROKE_END_IN_SECONDS -> R.string.bg_source_time_since_stroke_end
    Source.ACCELERATION_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration
    Source.ACCELERATION_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_x
    Source.ACCELERATION_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_y
    Source.ACCELERATION_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_forward
    Source.ACCELERATION_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_lateral
    Source.SPEED_IN_CENTIMETERS_PER_SECOND -> R.string.bg_source_speed_absolute
    Source.VELOCITY_X_IN_CENTIMETERS_PER_SECOND -> R.string.bg_source_velocity_x_absolute
    Source.VELOCITY_Y_IN_CENTIMETERS_PER_SECOND -> R.string.bg_source_velocity_y_absolute
    Source.DISTANCE_TRAVELED_IN_CENTIMETERS -> R.string.bg_source_distance_traveled_absolute
    Source.PREDICTED_DISTANCE_TRAVELED_IN_CENTIMETERS ->
      R.string.bg_source_predicted_distance_traveled_absolute
    Source.ACCELERATION_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_absolute
    Source.ACCELERATION_X_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_x_absolute
    Source.ACCELERATION_Y_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_y_absolute
    Source.ACCELERATION_FORWARD_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_forward_absolute
    Source.ACCELERATION_LATERAL_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_source_acceleration_lateral_absolute
    Source.DISTANCE_REMAINING_AS_FRACTION_OF_STROKE_LENGTH ->
      R.string.bg_source_distance_remaining_fraction
    Source.BARREL_TWIST_ABOUT_ZERO_IN_RADIANS -> R.string.bg_source_barrel_twist_about_zero
    Source.BARREL_TWIST_IN_RADIANS -> R.string.bg_source_barrel_twist
    else -> R.string.bg_node_unknown
  }

fun Source.getNumericLimits(): NumericLimits {
  return when (this) {
    Source.NORMALIZED_PRESSURE -> NumericLimits(0f, 1f, 0.01f)
    Source.TILT_IN_RADIANS -> NumericLimits.radiansShownAsDegrees(0f, 90f)

    Source.TILT_X_IN_RADIANS,
    Source.TILT_Y_IN_RADIANS -> NumericLimits.radiansShownAsDegrees(-90f, 90f)
    Source.BARREL_TWIST_IN_RADIANS,
    Source.DIRECTION_IN_RADIANS,
    Source.ORIENTATION_IN_RADIANS -> NumericLimits.radiansShownAsDegrees(0f, 360f)
    Source.BARREL_TWIST_ABOUT_ZERO_IN_RADIANS,
    Source.DIRECTION_ABOUT_ZERO_IN_RADIANS,
    Source.ORIENTATION_ABOUT_ZERO_IN_RADIANS -> NumericLimits.radiansShownAsDegrees(-180f, 180f)

    Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND -> NumericLimits(0f, 1000f, 0.01f)

    Source.VELOCITY_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND,
    Source.VELOCITY_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND ->
      NumericLimits(-1000f, 1000f, 0.01f, "/s")

    Source.NORMALIZED_DIRECTION_X,
    Source.NORMALIZED_DIRECTION_Y -> NumericLimits(-1f, 1f, 0.01f)

    Source.DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE,
    Source.DISTANCE_REMAINING_IN_MULTIPLES_OF_BRUSH_SIZE -> NumericLimits(0f, 100f, 0.01f)

    Source.PREDICTED_DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE -> NumericLimits(0f, 100f, 0.01f)

    Source.TIME_FROM_INPUT_TO_STROKE_END_IN_SECONDS,
    Source.TIME_OF_INPUT_IN_SECONDS,
    Source.TIME_SINCE_INPUT_IN_SECONDS,
    Source.TIME_SINCE_STROKE_END_IN_SECONDS,
    Source.PREDICTED_TIME_ELAPSED_IN_SECONDS -> NumericLimits(0f, 10f, 0.001f, "s")

    Source.ACCELERATION_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      NumericLimits(0f, 100000f, 1f, "/s²")

    Source.ACCELERATION_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED,
    Source.ACCELERATION_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      NumericLimits(-100000f, 100000f, 1f, "/s²")

    Source.SPEED_IN_CENTIMETERS_PER_SECOND -> NumericLimits(0f, 100f, 0.1f, "cm/s")

    Source.VELOCITY_X_IN_CENTIMETERS_PER_SECOND,
    Source.VELOCITY_Y_IN_CENTIMETERS_PER_SECOND -> NumericLimits(-100f, 100f, 0.1f, "cm/s")

    Source.DISTANCE_TRAVELED_IN_CENTIMETERS -> NumericLimits(0f, 100f, 0.01f, "cm")

    Source.PREDICTED_DISTANCE_TRAVELED_IN_CENTIMETERS -> NumericLimits(0f, 10f, 0.01f, "cm")

    Source.ACCELERATION_IN_CENTIMETERS_PER_SECOND_SQUARED -> NumericLimits(0f, 5000f, 0.1f, "cm/s²")

    Source.ACCELERATION_X_IN_CENTIMETERS_PER_SECOND_SQUARED,
    Source.ACCELERATION_Y_IN_CENTIMETERS_PER_SECOND_SQUARED,
    Source.ACCELERATION_FORWARD_IN_CENTIMETERS_PER_SECOND_SQUARED,
    Source.ACCELERATION_LATERAL_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      NumericLimits(-5000f, 5000f, 0.1f, "cm/s²")

    Source.DISTANCE_REMAINING_AS_FRACTION_OF_STROKE_LENGTH ->
      NumericLimits.floatShownAsPercent(0f, 100f)

    else -> NumericLimits(-100f, 100f, 0.01f)
  }
}

fun Target.getNumericLimits(): NumericLimits {
  return when (this) {
    Target.ROTATION_OFFSET_IN_RADIANS,
    Target.HUE_OFFSET_IN_RADIANS -> NumericLimits.radiansShownAsDegrees(-360f, 360f)

    Target.SLANT_OFFSET_IN_RADIANS -> NumericLimits.radiansShownAsDegrees(-90f, 90f)

    Target.PINCH_OFFSET,
    Target.CORNER_ROUNDING_OFFSET,
    Target.LIGHTNESS_OFFSET -> NumericLimits.floatShownAsPercent(-100f, 100f)

    Target.WIDTH_MULTIPLIER,
    Target.HEIGHT_MULTIPLIER,
    Target.SIZE_MULTIPLIER,
    Target.CHROMA_MULTIPLIER,
    Target.OPACITY_MULTIPLIER -> NumericLimits(0f, 2f, 0.01f, "x")

    Target.POSITION_OFFSET_X_IN_MULTIPLES_OF_BRUSH_SIZE,
    Target.POSITION_OFFSET_Y_IN_MULTIPLES_OF_BRUSH_SIZE,
    Target.POSITION_OFFSET_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE,
    Target.POSITION_OFFSET_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE -> NumericLimits(-10.0f, 10.0f, 0.01f)

    else -> NumericLimits(-100f, 100f, 0.01f)
  }
}

fun PolarTarget.getMagnitudeLimits(): NumericLimits {
  return when (this) {
    PolarTarget.POSITION_OFFSET_ABSOLUTE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
    PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE ->
      NumericLimits(-10.0f, 10.0f, 0.01f)

    else -> NumericLimits(0.0f, 1.0f, 0.1f)
  }
}

enum class ProgressDomainContext {
  DAMPING,
  INTEGRAL,
  NOISE,
}

fun ProgressDomain.getNumericLimits(context: ProgressDomainContext): NumericLimits {
  return when (context) {
    ProgressDomainContext.DAMPING ->
      when (this) {
        ProgressDomain.TIME_IN_SECONDS -> NumericLimits(0f, 10f, 0.001f, "s")
        ProgressDomain.DISTANCE_IN_CENTIMETERS -> NumericLimits(0f, 100f, 0.1f, "mm")
        ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE -> NumericLimits(0f, 10f, 0.01f)
        else -> NumericLimits(0f, 100f, 1f)
      }

    ProgressDomainContext.INTEGRAL ->
      when (this) {
        ProgressDomain.TIME_IN_SECONDS -> NumericLimits(0f, 10f, 0.001f, "s ⋅ input")
        ProgressDomain.DISTANCE_IN_CENTIMETERS -> NumericLimits(0f, 10f, 0.01f, "cm ⋅ input")
        ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE ->
          NumericLimits(0f, 10f, 0.01f, "⋅ input")
        else -> NumericLimits(0f, 100f, 1f)
      }

    ProgressDomainContext.NOISE ->
      when (this) {
        ProgressDomain.TIME_IN_SECONDS -> NumericLimits(0f, 10f, 0.01f, "s")
        ProgressDomain.DISTANCE_IN_CENTIMETERS -> NumericLimits(0f, 10f, 0.1f, "cm")
        ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE -> NumericLimits(0f, 10f, 0.01f)
        else -> NumericLimits(0f, 100f, 1f)
      }
  }
}

fun Target.displayStringRId(): Int =
  when (this) {
    Target.WIDTH_MULTIPLIER -> R.string.bg_target_width_multiplier
    Target.HEIGHT_MULTIPLIER -> R.string.bg_target_height_multiplier
    Target.SIZE_MULTIPLIER -> R.string.bg_target_size_multiplier
    Target.SLANT_OFFSET_IN_RADIANS -> R.string.bg_target_slant_offset
    Target.PINCH_OFFSET -> R.string.bg_target_pinch_offset
    Target.ROTATION_OFFSET_IN_RADIANS -> R.string.bg_target_rotation_offset
    Target.CORNER_ROUNDING_OFFSET -> R.string.bg_target_corner_rounding_offset
    Target.POSITION_OFFSET_X_IN_MULTIPLES_OF_BRUSH_SIZE -> R.string.bg_target_position_offset_x
    Target.POSITION_OFFSET_Y_IN_MULTIPLES_OF_BRUSH_SIZE -> R.string.bg_target_position_offset_y
    Target.POSITION_OFFSET_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_target_position_offset_forward
    Target.POSITION_OFFSET_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_target_position_offset_lateral
    Target.HUE_OFFSET_IN_RADIANS -> R.string.bg_target_hue_offset
    Target.CHROMA_MULTIPLIER -> R.string.bg_target_chroma_multiplier
    Target.LIGHTNESS_OFFSET -> R.string.bg_target_lightness_offset
    Target.OPACITY_MULTIPLIER -> R.string.bg_target_opacity_multiplier
    else -> R.string.bg_node_unknown
  }

fun PolarTarget.displayStringRId(): Int =
  when (this) {
    PolarTarget.POSITION_OFFSET_ABSOLUTE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_polar_target_position_offset_absolute
    PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_polar_target_position_offset_relative
    else -> R.string.bg_node_unknown
  }

fun BinaryOp.displayStringRId(): Int =
  when (this) {
    BinaryOp.PRODUCT -> R.string.bg_binary_op_product
    BinaryOp.SUM -> R.string.bg_binary_op_sum
    BinaryOp.MIN -> R.string.bg_binary_op_min
    BinaryOp.MAX -> R.string.bg_binary_op_max
    BinaryOp.AND_THEN -> R.string.bg_binary_op_and_then
    BinaryOp.OR_ELSE -> R.string.bg_binary_op_or_else
    BinaryOp.XOR_ELSE -> R.string.bg_binary_op_xor_else
    else -> R.string.bg_node_unknown
  }

fun OutOfRange.displayStringRId(): Int =
  when (this) {
    OutOfRange.CLAMP -> R.string.bg_out_of_range_clamp
    OutOfRange.REPEAT -> R.string.bg_out_of_range_repeat
    OutOfRange.MIRROR -> R.string.bg_out_of_range_mirror
    else -> R.string.bg_node_unknown
  }

fun ProgressDomain.displayStringRId(): Int =
  when (this) {
    ProgressDomain.DISTANCE_IN_CENTIMETERS -> R.string.bg_progress_domain_distance_absolute
    ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_progress_domain_distance_size_relative
    ProgressDomain.TIME_IN_SECONDS -> R.string.bg_progress_domain_time_seconds
    else -> R.string.bg_node_unknown
  }

fun Interpolation.displayStringRId(): Int =
  when (this) {
    Interpolation.LERP -> R.string.bg_interpolation_lerp
    Interpolation.INVERSE_LERP -> R.string.bg_interpolation_inverse_lerp
    else -> R.string.bg_node_unknown
  }

fun StepPosition.displayStringRId(): Int =
  when (this) {
    StepPosition.JUMP_START -> R.string.bg_step_position_jump_start
    StepPosition.JUMP_END -> R.string.bg_step_position_jump_end
    StepPosition.JUMP_BOTH -> R.string.bg_step_position_jump_both
    StepPosition.JUMP_NONE -> R.string.bg_step_position_jump_none
    else -> R.string.bg_node_unknown
  }

fun Predefined.displayStringRId(): Int =
  when (this) {
    Predefined.LINEAR -> R.string.bg_easing_linear
    Predefined.EASE -> R.string.bg_easing_ease
    Predefined.EASE_IN -> R.string.bg_easing_ease_in
    Predefined.EASE_OUT -> R.string.bg_easing_ease_out
    Predefined.EASE_IN_OUT -> R.string.bg_easing_ease_in_out
    Predefined.STEP_START -> R.string.bg_easing_step_start
    Predefined.STEP_END -> R.string.bg_easing_step_end
    else -> R.string.bg_node_unknown
  }

fun EasingFunction.displayStringRId(): Int =
  when (this) {
    is Predefined -> displayStringRId()
    else -> this::class.displayStringRId()
  }

fun InputToolType.displayStringRId(): Int =
  when (this) {
    InputToolType.UNKNOWN -> R.string.bg_tool_type_unknown
    InputToolType.MOUSE -> R.string.bg_tool_type_mouse
    InputToolType.TOUCH -> R.string.bg_tool_type_touch
    InputToolType.STYLUS -> R.string.bg_tool_type_stylus
    else -> R.string.bg_node_unknown
  }

fun SelfOverlap.displayStringRId(): Int =
  when (this) {
    SelfOverlap.ANY -> R.string.bg_self_overlap_any
    SelfOverlap.ACCUMULATE -> R.string.bg_self_overlap_accumulate
    SelfOverlap.DISCARD -> R.string.bg_self_overlap_discard
    else -> R.string.bg_node_unknown
  }

fun SizeUnit.displayStringRId(): Int =
  when (this) {
    SizeUnit.BRUSH_SIZE -> R.string.bg_size_unit_brush_size
    SizeUnit.STROKE_COORDINATES -> R.string.bg_size_unit_stroke_coordinates
    else -> R.string.bg_node_unknown
  }

fun Origin.displayStringRId(): Int =
  when (this) {
    Origin.STROKE_SPACE_ORIGIN -> R.string.bg_origin_stroke_space_origin
    Origin.FIRST_STROKE_INPUT -> R.string.bg_origin_first_stroke_input
    Origin.LAST_STROKE_INPUT -> R.string.bg_origin_last_stroke_input
    else -> R.string.bg_node_unknown
  }

fun Wrap.displayStringRId(): Int =
  when (this) {
    Wrap.REPEAT -> R.string.bg_wrap_repeat
    Wrap.MIRROR -> R.string.bg_wrap_mirror
    Wrap.CLAMP -> R.string.bg_wrap_clamp
    else -> R.string.bg_node_unknown
  }

fun BlendMode.displayStringRId(): Int =
  when (this) {
    BlendMode.SRC -> R.string.bg_blend_mode_src
    BlendMode.SRC_OVER -> R.string.bg_blend_mode_src_over
    BlendMode.SRC_ATOP -> R.string.bg_blend_mode_src_atop
    BlendMode.SRC_IN -> R.string.bg_blend_mode_src_in
    BlendMode.SRC_OUT -> R.string.bg_blend_mode_src_out
    BlendMode.DST -> R.string.bg_blend_mode_dst
    BlendMode.DST_OVER -> R.string.bg_blend_mode_dst_over
    BlendMode.DST_ATOP -> R.string.bg_blend_mode_dst_atop
    BlendMode.DST_IN -> R.string.bg_blend_mode_dst_in
    BlendMode.DST_OUT -> R.string.bg_blend_mode_dst_out
    BlendMode.MODULATE -> R.string.bg_blend_mode_modulate
    BlendMode.XOR -> R.string.bg_blend_mode_xor
    else -> R.string.bg_node_unknown
  }

fun AnimationRepeatMode.displayStringRId(): Int =
  when (this) {
    AnimationRepeatMode.RESTART -> R.string.bg_animation_repeat_restart
    AnimationRepeatMode.REVERSE -> R.string.bg_animation_repeat_reverse
    else -> R.string.bg_node_unknown
  }

fun KClass<*>.displayStringRId(): Int =
  when (this) {
    SourceNode::class -> R.string.bg_node_source
    ConstantNode::class -> R.string.bg_node_constant
    NoiseNode::class -> R.string.bg_node_noise
    ToolTypeFilterNode::class -> R.string.bg_node_tool_type_filter
    DampingNode::class -> R.string.bg_node_damping
    ResponseNode::class -> R.string.bg_node_response
    IntegralNode::class -> R.string.bg_node_integral
    BinaryOpNode::class -> R.string.bg_node_binary_op
    InterpolationNode::class -> R.string.bg_node_interpolation
    TargetNode::class -> R.string.bg_node_target
    PolarTargetNode::class -> R.string.bg_node_polar_target
    TilingTexture::class -> R.string.bg_mapping_tiling
    StampingTexture::class -> R.string.bg_mapping_stamping
    Predefined::class -> R.string.bg_tab_predefined
    CubicBezier::class -> R.string.bg_tab_cubic_bezier
    Linear::class -> R.string.bg_tab_linear
    Steps::class -> R.string.bg_tab_steps
    else -> R.string.bg_node_unknown
  }

fun InputModel.displayStringRId(): Int =
  when (this) {
    is SlidingWindowModel -> R.string.bg_model_sliding_window
    InputModel.PASSTHROUGH_MODEL -> R.string.bg_model_passthrough
    else -> R.string.bg_unknown_model
  }

@OptIn(ExperimentalInkCustomBrushApi::class)
fun ColorFunction.displayStringRId(): Int =
  when (this) {
    is OpacityMultiplier -> R.string.bg_target_opacity_multiplier
    is ReplaceColor -> R.string.bg_replace_color
    is HueOffset -> R.string.bg_target_hue_offset
    is ChromaMultiplier -> R.string.bg_target_chroma_multiplier
    is LightnessOffset -> R.string.bg_target_lightness_offset
    else -> R.string.bg_node_unknown
  }
