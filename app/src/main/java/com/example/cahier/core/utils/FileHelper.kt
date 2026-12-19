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
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

class FileHelper(private val context: Context) {

  /**
   * Authority of this app's `FileProvider`, `<packageName>.provider`. Matches the
   * `${applicationId}.provider` authority declared in the manifest.
   */
  private val fileProviderAuthority: String by lazy {
    "${context.packageName}.provider"
  }


  /**
   * Copies the content from a given URI to a new file in the app's internal storage. This is
   * crucial for handling URIs from external sources like drag-and-drop, where permissions are
   * temporary.
   *
   * @param uri The content URI to copy from.
   * @return The URI of the newly created local file, or null if the copy operation fails.
   */
  suspend fun copyUriToInternalStorage(uri: Uri): Uri? {
    return try {
      withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(uri)
        val imagesDir = File(context.filesDir, "images")
        if (!imagesDir.exists()) {
          imagesDir.mkdirs()
        }
        val outputFile = File(imagesDir, "img_${UUID.randomUUID()}.jpg")
        val outputStream = FileOutputStream(outputFile)
        inputStream?.use { input -> outputStream.use { output -> input.copyTo(output) } }
        Uri.fromFile(outputFile)
      }
    } catch (e: SecurityException) {
      Log.e("FileHelper", "SecurityException for URI: $uri", e)
      null
    } catch (e: IOException) {
      Log.e("FileHelper", "IOException for URI: $uri", e)
      null
    }
  }

  /**
   * Saves a bitmap to a temporary cache file and returns a shareable content URI.
   *
   * @param bitmap The bitmap to save.
   * @param fileName Name of the cache file to write (reused across exports for the same note).
   * @return A shareable content URI for the saved image.
   */
  suspend fun saveBitmapToCache(bitmap: Bitmap, fileName: String = "shared_image.png"): Uri {
    return withContext(Dispatchers.IO) {
      val cachePath = File(context.cacheDir, "images")
      cachePath.mkdirs()
      val file = File(cachePath, fileName)
      val fileOutputStream = FileOutputStream(file)
      fileOutputStream.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
      FileProvider.getUriForFile(context, fileProviderAuthority, file)
    }
  }

  /**
   * Creates a temporary, shareable copy of a permanent file from internal storage.
   *
   * @param originalFile The File object from internal storage (e.g. in filesDir).
   * @return A secure, shareable content URI for the temporary copy.
   */
  suspend fun createShareableUri(originalFile: File): Uri {
    return withContext(Dispatchers.IO) {
      val shareCachePath = File(context.cacheDir, "shares")
      shareCachePath.mkdirs()

      val tempFile = File(shareCachePath, originalFile.name)
      originalFile.copyTo(tempFile, overwrite = true)
      FileProvider.getUriForFile(context, fileProviderAuthority, tempFile)
    }
  }

  /**
   * Deletes the image at [imageUri]: a `file://` file, or a `content://` entry whose authority is
   * [fileProviderAuthority]. Failures are logged, not thrown.
   *
   * @param imageUri The `file://` or `content://` URI of the image to delete.
   */
  suspend fun deleteImageFileUri(imageUri: Uri) {
    withContext(Dispatchers.IO) {
      try {
        when (imageUri.scheme) {
          ContentResolver.SCHEME_CONTENT -> {
            if (imageUri.authority != fileProviderAuthority) {
              Log.w("FileHelper","Refusing to delete URI with foreign authority: $imageUri")
              return@withContext
            }
            context.contentResolver.delete(imageUri, null, null) > 0
          }

          ContentResolver.SCHEME_FILE -> {
            imageUri.path?.let { path ->
              File(path).delete()
            }
          }

          else -> Unit
        }
      } catch (e: SecurityException) {
        Log.e("FileHelper", "Permission denied deleting URI: $imageUri", e)
      } catch (e: IllegalArgumentException) {
        // Thrown by FileProvider when the URI doesn't map to a configured path
        Log.e("FileHelper", "URI not handled by provider: $imageUri", e)
      }
    }
  }

}
