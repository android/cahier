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

package com.example.cahier.core.data

import androidx.ink.strokes.Stroke

/**
 * A stroke in a note.
 *
 * It wraps the Ink [Stroke], so that Cahier can record things about a stroke that the Ink stroke
 * does not hold.
 *
 * @property customBrushId The [CustomBrush.id] of the preset or user brush that the stroke was
 *   drawn with, or null if it was drawn with a stock brush. It is recorded when the user picks the
 *   brush, because the content of a brush does not say which brush it is: two brushes can have the
 *   same content.
 */
data class CahierStroke(val stroke: Stroke, val customBrushId: String? = null)
