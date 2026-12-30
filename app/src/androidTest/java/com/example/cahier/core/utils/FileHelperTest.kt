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

package com.example.cahier.core.utils

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import javax.inject.Inject
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@ExperimentalCoroutinesApi
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class FileHelperTest {

  @get:Rule val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var fileHelper: FileHelper

  private lateinit var context: Context
  private lateinit var contentResolver: ContentResolver

  @Before
  fun setup() {
    hiltRule.inject()
    context = ApplicationProvider.getApplicationContext()
    contentResolver = context.contentResolver
  }

  @Test
  fun copyUriToInternalStorage_createsANewFile() = runTest {
    val sourceFile = File(context.cacheDir, "source.txt")
    sourceFile.writeText("hello world")
    val sourceUri = sourceFile.toUri()

    val resultUri = fileHelper.copyUriToInternalStorage(sourceUri)

    val resultFile = File(assertNotNull(resultUri?.path))
    assertThat(resultFile.exists()).isTrue()
    assertThat(resultFile.readText()).isEqualTo("hello world")

    sourceFile.delete()
    resultFile.delete()
  }

  @Test
  fun saveBitmapToCache_createsANewFile() = runTest {
    val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)

    val resultUri = fileHelper.saveBitmapToCache(bitmap)

    assertThat(resultUri).isNotNull()
    assertThat(resultUri.scheme).isEqualTo(ContentResolver.SCHEME_CONTENT)

    val inputStream = assertNotNull(contentResolver.openInputStream(resultUri))
    inputStream.close()
  }

  @Test
  fun saveBitmapToCache_reusesSameUriForSameFileName() = runTest {
    val bitmap1 = Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888)
    val bitmap2 = Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888)

    val uri1 = fileHelper.saveBitmapToCache(bitmap1, "shared_image_42.png")
    val uri2 = fileHelper.saveBitmapToCache(bitmap2, "shared_image_42.png")

    assertThat(uri2).isEqualTo(uri1)
  }

  @Test
  fun createShareableUri_createsANewFile() = runTest {
    val internalFile = File(context.filesDir, "internal.txt")
    internalFile.writeText("share me")

    val resultUri = fileHelper.createShareableUri(internalFile)

    assertThat(resultUri).isNotNull()
    assertThat(resultUri.scheme).isEqualTo(ContentResolver.SCHEME_CONTENT)

    internalFile.delete()
  }

  @Test
  fun deleteImageFileUri_refusesForeignAuthority() = runTest {
    val file = File(context.cacheDir, "delete_foreign_authority_test.png")
    file.parentFile?.mkdirs()
    file.writeBytes(byteArrayOf(1, 2, 3))
    val foreignUri = Uri.parse("content://com.other.app.provider/${file.name}")
    assertTrue(file.exists())

    fileHelper.deleteImageFileUri(foreignUri)
    assertTrue(file.exists())
    file.delete()
  }

  @Test
  fun deleteImageFileUri_deletesFileUri() = runTest {
    val file = File(context.cacheDir, "delete_file_test.jpg")
    file.writeText("image bytes")
    assertTrue(file.exists())

    fileHelper.deleteImageFileUri(file.toUri())

    assertFalse(file.exists())
    file.delete()
  }
}
