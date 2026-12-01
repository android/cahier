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

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextureIdsTest {

  @Test
  fun withoutHash_stripsMarkedSuffix() {
    assertThat(TextureIds.withoutHash("pencil__CAHIER_TUID__0123456789abcdef")).isEqualTo("pencil")
    assertThat(TextureIds.withoutHash("my_texture_name__CAHIER_TUID__fedcba9876543210"))
      .isEqualTo("my_texture_name")
  }

  @Test
  fun withoutHash_leavesUnmarkedOrMalformedSuffixesUnchanged() {
    assertThat(TextureIds.withoutHash("pencil")).isEqualTo("pencil")
    assertThat(TextureIds.withoutHash("wood_deadbeefdeadbeef")).isEqualTo("wood_deadbeefdeadbeef")
    assertThat(TextureIds.withoutHash("pencil__CAHIER_TUID__0123456789ABCDEF"))
      .isEqualTo("pencil__CAHIER_TUID__0123456789ABCDEF")
    assertThat(TextureIds.withoutHash("pencil__CAHIER_TUID__short"))
      .isEqualTo("pencil__CAHIER_TUID__short")
  }

  @Test
  fun displayName_uniqueName_returnsNameWithoutHash() {
    val pencil = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val heart = "emoji-heart__CAHIER_TUID__1111222233334444"

    assertThat(TextureIds.displayName(pencil, setOf(pencil, heart))).isEqualTo("pencil")
  }

  @Test
  fun displayName_nameSharedWithAnotherTexture_appendsShortHash() {
    val pencilA = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val pencilB = "pencil__CAHIER_TUID__e4b43f426c4bce06"

    assertThat(TextureIds.displayName(pencilA, setOf(pencilA, pencilB))).isEqualTo("pencil (085f)")
  }

  @Test
  fun displayName_idWithoutHash_returnsIdUnchanged() {
    val pencilA = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val pencilB = "pencil__CAHIER_TUID__e4b43f426c4bce06"

    assertThat(TextureIds.displayName("wood_deadbeefdeadbeef", setOf(pencilA, pencilB)))
      .isEqualTo("wood_deadbeefdeadbeef")
  }
}
