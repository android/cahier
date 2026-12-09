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
import com.google.common.truth.Expect
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CustomBrushDaoTest {

  private lateinit var customBrushDao: CustomBrushDao
  private lateinit var db: NoteDatabase

  @get:Rule val expect = Expect.create()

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
  fun saveCustomBrushByName_newName_givesBrushAnIdThatIsNotItsName() = runTest {
    customBrushDao.saveCustomBrushByName("Calligraphy", byteArrayOf(1))

    val savedBrush = customBrushDao.getAllCustomBrushesSync().single()
    expect.that(savedBrush.name).isEqualTo("Calligraphy")
    expect.that(savedBrush.id).isNotEqualTo("Calligraphy")
    expect.that(savedBrush.brushBytes).isEqualTo(byteArrayOf(1))
  }

  @Test
  fun saveCustomBrushByName_twoNewNames_givesBrushesDifferentIds() = runTest {
    customBrushDao.saveCustomBrushByName("First", byteArrayOf(1))
    customBrushDao.saveCustomBrushByName("Second", byteArrayOf(2))

    val savedBrushes = customBrushDao.getAllCustomBrushesSync()
    expect.that(savedBrushes.map { it.name }).containsExactly("First", "Second")
    expect.that(savedBrushes.map { it.id }).containsNoDuplicates()
  }

  @Test
  fun saveCustomBrushByName_existingName_replacesBrushAndKeepsItsId() = runTest {
    customBrushDao.saveCustomBrush(
      CustomBrushEntity(name = "Brush", brushBytes = byteArrayOf(1), id = "existing-id")
    )

    customBrushDao.saveCustomBrushByName("Brush", byteArrayOf(2))

    val savedBrush = customBrushDao.getAllCustomBrushesSync().single()
    expect.that(savedBrush.id).isEqualTo("existing-id")
    expect.that(savedBrush.brushBytes).isEqualTo(byteArrayOf(2))
  }

  @Test
  fun saveCustomBrushByName_nameOfAutosaveRow_savesNewBrushAndKeepsAutosaveRow() = runTest {
    val autosaveRow =
      CustomBrushEntity(name = "Brush", brushBytes = byteArrayOf(1), id = AUTOSAVE_KEY)
    customBrushDao.saveCustomBrush(autosaveRow)

    customBrushDao.saveCustomBrushByName("Brush", byteArrayOf(2))

    expect.that(customBrushDao.getAutoSaveBrush().first()).isEqualTo(autosaveRow)
    val savedBrush = customBrushDao.getAllCustomBrushesSync().single()
    expect.that(savedBrush.name).isEqualTo("Brush")
    expect.that(savedBrush.brushBytes).isEqualTo(byteArrayOf(2))
  }

  @Test
  fun saveCustomBrushByName_nameIsAutosaveKey_savesNewBrushAndKeepsAutosaveRow() = runTest {
    val autosaveRow =
      CustomBrushEntity(name = AUTOSAVE_KEY, brushBytes = byteArrayOf(1), id = AUTOSAVE_KEY)
    customBrushDao.saveCustomBrush(autosaveRow)

    customBrushDao.saveCustomBrushByName(AUTOSAVE_KEY, byteArrayOf(2))

    expect.that(customBrushDao.getAutoSaveBrush().first()).isEqualTo(autosaveRow)
    val savedBrush = customBrushDao.getAllCustomBrushesSync().single()
    expect.that(savedBrush.name).isEqualTo(AUTOSAVE_KEY)
    expect.that(savedBrush.brushBytes).isEqualTo(byteArrayOf(2))
  }

  @Test
  fun autosaveRow_isFoundByIdAndNotByName() = runTest {
    val autosaveRow =
      CustomBrushEntity(name = "Draft", brushBytes = byteArrayOf(1), id = AUTOSAVE_KEY)
    val savedBrush =
      CustomBrushEntity(name = AUTOSAVE_KEY, brushBytes = byteArrayOf(2), id = "saved-id")
    customBrushDao.saveCustomBrush(autosaveRow)
    customBrushDao.saveCustomBrush(savedBrush)

    expect.that(customBrushDao.getAutoSaveBrush().first()).isEqualTo(autosaveRow)
    expect.that(customBrushDao.getAllCustomBrushesSync()).containsExactly(savedBrush)
    expect.that(customBrushDao.getAllCustomBrushes().first()).containsExactly(savedBrush)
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
  fun getCustomBrushById_idOfAutosaveRow_returnsNull() = runTest {
    customBrushDao.saveCustomBrush(CustomBrushEntity("Draft", byteArrayOf(1), id = AUTOSAVE_KEY))

    assertThat(customBrushDao.getCustomBrushById(AUTOSAVE_KEY)).isNull()
  }

  @Test
  fun deleteCustomBrush_deletesOnlyBrushWithThatId() = runTest {
    customBrushDao.saveCustomBrush(CustomBrushEntity("Brush", byteArrayOf(1), id = "deleted-id"))
    customBrushDao.saveCustomBrush(CustomBrushEntity("Brush", byteArrayOf(2), id = "kept-id"))

    customBrushDao.deleteCustomBrush("deleted-id")

    assertThat(customBrushDao.getAllCustomBrushesSync().map { it.id }).containsExactly("kept-id")
  }

  @Test
  fun saveCustomBrushByName_sameNewNameSavedConcurrently_savesOneBrush() = runTest {
    withContext(Dispatchers.IO) {
      List(CONCURRENT_SAVES) {
          async { customBrushDao.saveCustomBrushByName("Brush", byteArrayOf(1)) }
        }
        .awaitAll()
    }

    assertThat(customBrushDao.getAllCustomBrushesSync()).hasSize(1)
  }

  companion object {
    private const val CONCURRENT_SAVES = 50
  }
}
