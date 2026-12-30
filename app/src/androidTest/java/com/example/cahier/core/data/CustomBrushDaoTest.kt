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

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class CustomBrushDaoTest {

  private lateinit var customBrushDao: CustomBrushDao
  private lateinit var db: NoteDatabase

  @Before
  fun createDb() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, NoteDatabase::class.java).build()
    customBrushDao = db.customBrushDao()
  }

  @After
  fun closeDb() {
    db.close()
  }

  @Test
  fun getAllCustomBrushes_emitsSavedBrushes() = runTest {
    val brush = CustomBrushEntity(name = "Brush", brushBytes = byteArrayOf(1), id = "id")
    customBrushDao.saveCustomBrush(brush)

    assertThat(customBrushDao.getAllCustomBrushes().first()).containsExactly(brush)
  }

  @Test
  fun getCustomBrushById_returnsBrushWithThatId() = runTest {
    val brush = CustomBrushEntity("Brush", byteArrayOf(1), id = "id")
    customBrushDao.saveCustomBrush(brush)
    customBrushDao.saveCustomBrush(CustomBrushEntity("Brush", byteArrayOf(2), id = "other-id"))

    assertThat(customBrushDao.getCustomBrushById("id")).isEqualTo(brush)
  }

  @Test
  fun getCustomBrushById_noBrushWithThatId_returnsNull() = runTest {
    customBrushDao.saveCustomBrush(CustomBrushEntity("Brush", byteArrayOf(1), id = "other-id"))

    assertThat(customBrushDao.getCustomBrushById("id")).isNull()
  }

  @Test
  fun deleteCustomBrush_deletesOnlyBrushWithThatId() = runTest {
    customBrushDao.saveCustomBrush(CustomBrushEntity("Brush", byteArrayOf(1), id = "deleted-id"))
    customBrushDao.saveCustomBrush(CustomBrushEntity("Brush", byteArrayOf(2), id = "kept-id"))

    customBrushDao.deleteCustomBrush("deleted-id")

    assertThat(customBrushDao.getAllCustomBrushesSync().map { it.id }).containsExactly("kept-id")
  }
}
