/*
 * Copyright 2025 Google LLC. All rights reserved.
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

package com.example.cahier.core.data

import androidx.ink.brush.BrushFamily
import kotlin.time.Instant

/**
 * A preset or a user brush. A user brush is a brush that the user saved.
 *
 * @property id Identifies this brush for as long as it exists. Notes refer to a brush by this ID.
 * @property name The name that the user sees. It can change.
 * @property lastModified When a user brush was last saved. Null for a preset.
 */
data class CustomBrush(
  val id: String,
  val name: String,
  val icon: Int,
  val brushFamily: BrushFamily,
  val isRemovable: Boolean = false,
  val lastModified: Instant? = null,
)
