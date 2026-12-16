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

import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode.Target
import com.example.cahier.developer.brushgraph.data.BehaviorNodeDefaults
import com.example.cahier.developer.brushgraph.ui.fields.NODE_TYPES_OPERATOR
import com.example.cahier.developer.brushgraph.ui.fields.NODE_TYPES_START
import com.example.cahier.developer.brushgraph.ui.fields.NODE_TYPES_TERMINAL
import com.example.cahier.developer.brushgraph.ui.fields.SOURCES_ACCELERATION
import com.example.cahier.developer.brushgraph.ui.fields.SOURCES_DISTANCE
import com.example.cahier.developer.brushgraph.ui.fields.SOURCES_INPUT
import com.example.cahier.developer.brushgraph.ui.fields.SOURCES_MOVEMENT
import com.example.cahier.developer.brushgraph.ui.fields.SOURCES_TIME
import com.example.cahier.developer.brushgraph.ui.fields.TARGETS_COLOR_OPACITY
import com.example.cahier.developer.brushgraph.ui.fields.TARGETS_POSITION
import com.example.cahier.developer.brushgraph.ui.fields.TARGETS_SIZE_SHAPE
import com.example.cahier.developer.brushgraph.ui.fields.isAngle
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.lang.reflect.Modifier
import org.junit.Test

class NodeFieldsTest {

  @Test
  fun sources_allValues_areCategorized() {
    // Source and Target are non-enum classes exposing @JvmField companion constants, so reflect
    // over static fields to catch any newly added Ink values that are not yet categorized.
    val allSources =
      Source::class
        .java
        .declaredFields
        .filter { Modifier.isStatic(it.modifiers) && it.type == Source::class.java }
        .map { it.get(null) as Source }
        .toSet()

    val categorizedSources =
      (SOURCES_INPUT + SOURCES_MOVEMENT + SOURCES_DISTANCE + SOURCES_TIME + SOURCES_ACCELERATION)
        .toSet()

    assertWithMessage("Not all sources are accounted for!")
      .that(categorizedSources)
      .isEqualTo(allSources)
  }

  @Test
  fun targets_allValues_areCategorized() {
    val allTargets =
      Target::class
        .java
        .declaredFields
        .filter { Modifier.isStatic(it.modifiers) && it.type == Target::class.java }
        .filter { it.name != "PAINT_ANIMATION_PROGRESS_OFFSET" }
        .map { it.get(null) as Target }
        .toSet()

    val categorizedTargets = (TARGETS_SIZE_SHAPE + TARGETS_POSITION + TARGETS_COLOR_OPACITY).toSet()

    assertWithMessage("Not all targets are accounted for!")
      .that(categorizedTargets)
      .isEqualTo(allTargets)
  }

  @Test
  fun nodeTypes_allValues_areCategorized() {
    val allBehaviorNodes = BehaviorNodeDefaults.DEFAULT_BEHAVIOR_NODES.keys

    val categorizedNodeTypes =
      (NODE_TYPES_START + NODE_TYPES_OPERATOR + NODE_TYPES_TERMINAL).toSet()

    assertWithMessage("Not all behavior node types are accounted for!")
      .that(categorizedNodeTypes)
      .isEqualTo(allBehaviorNodes)
  }

  @Test
  fun source_isAngle_returnsTrueForAngleSources() {
    assertThat(Source.TILT_IN_RADIANS.isAngle()).isTrue()
    assertThat(Source.TILT_X_IN_RADIANS.isAngle()).isTrue()
    assertThat(Source.TILT_Y_IN_RADIANS.isAngle()).isTrue()
    assertThat(Source.DIRECTION_IN_RADIANS.isAngle()).isTrue()
    assertThat(Source.ORIENTATION_IN_RADIANS.isAngle()).isTrue()
    assertThat(Source.DIRECTION_ABOUT_ZERO_IN_RADIANS.isAngle()).isTrue()
    assertThat(Source.ORIENTATION_ABOUT_ZERO_IN_RADIANS.isAngle()).isTrue()

    assertThat(Source.NORMALIZED_PRESSURE.isAngle()).isFalse()
    assertThat(Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND.isAngle()).isFalse()
  }

  @Test
  fun target_isAngle_returnsTrueForAngleTargets() {
    assertThat(Target.ROTATION_OFFSET_IN_RADIANS.isAngle()).isTrue()
    assertThat(Target.HUE_OFFSET_IN_RADIANS.isAngle()).isTrue()
    assertThat(Target.SLANT_OFFSET_IN_RADIANS.isAngle()).isTrue()

    assertThat(Target.WIDTH_MULTIPLIER.isAngle()).isFalse()
    assertThat(Target.OPACITY_MULTIPLIER.isAngle()).isFalse()
  }
}
