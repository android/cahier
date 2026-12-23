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
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.junit.runners.Parameterized.Parameters

@RunWith(Parameterized::class)
class DraftBrushDaoTest(private val useFake: Boolean) {

  @get:Rule val expect = Expect.create()

  private var db: NoteDatabase? = null
  private lateinit var draftBrushDao: DraftBrushDao

  @Before
  fun createDao() {
    if (useFake) {
      draftBrushDao = FakeDraftBrushDao()
    } else {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val database = Room.inMemoryDatabaseBuilder(context, NoteDatabase::class.java).build()
      db = database
      draftBrushDao = database.draftBrushDao()
    }
  }

  @After
  fun closeDb() {
    db?.close()
  }

  @Test
  fun getLastSelectedDraft_returnsNullWhenEmptyAndLatestSelectedDraftWithAllColumns() = runTest {
    expect.that(draftBrushDao.getLastSelectedDraft()).isNull()

    draftBrushDao.saveDraft(draft(id = "first", lastSelectedMillis = 1L))
    draftBrushDao.saveDraft(
      DraftBrushEntity(
        id = "last",
        name = "Name",
        brushBytes = byteArrayOf(1, 2, 3),
        position = 4,
        lastSelectedMillis = 5L,
      )
    )
    draftBrushDao.saveDraft(draft(id = "second", lastSelectedMillis = 2L))

    val draft = assertNotNull(draftBrushDao.getLastSelectedDraft())
    expect.that(draft.id).isEqualTo("last")
    expect.that(draft.name).isEqualTo("Name")
    expect.that(draft.brushBytes).isEqualTo(byteArrayOf(1, 2, 3))
    expect.that(draft.position).isEqualTo(4)
    expect.that(draft.lastSelectedMillis).isEqualTo(5L)
  }

  @Test
  fun saveDraft_idOfExistingDraft_replacesThatDraft() = runTest {
    draftBrushDao.saveDraft(draft(id = "id", brushBytes = byteArrayOf(1)))

    draftBrushDao.saveDraft(draft(id = "id", brushBytes = byteArrayOf(2)))

    assertThat(draftBrushDao.getLastSelectedDraft()?.brushBytes).isEqualTo(byteArrayOf(2))
  }

  @Test
  fun getDrafts_returnsDraftsInOrderOfTheirPositions() = runTest {
    draftBrushDao.saveDraft(draft(id = "second", position = 2))
    draftBrushDao.saveDraft(draft(id = "third", position = 4))
    draftBrushDao.saveDraft(draft(id = "first", position = 0))

    assertThat(draftBrushDao.getDrafts().map { it.id })
      .containsExactly("first", "second", "third")
      .inOrder()
  }

  @Test
  fun deleteDraft_deletesOnlyMatchingDraftAndIgnoresMissingId() = runTest {
    draftBrushDao.saveDraft(draft(id = "deleted-id", position = 0))
    draftBrushDao.saveDraft(draft(id = "kept-id", position = 1))

    draftBrushDao.deleteDraft("deleted-id")
    draftBrushDao.deleteDraft("missing")

    assertThat(draftBrushDao.getDrafts().map { it.id }).containsExactly("kept-id")
  }

  @Test
  fun getDraft_returnsMatchingDraftOrNull() = runTest {
    draftBrushDao.saveDraft(draft(id = "id", name = "Name"))
    draftBrushDao.saveDraft(draft(id = "other-id", name = "Other name"))

    expect.that(draftBrushDao.getDraft("id")?.name).isEqualTo("Name")
    expect.that(draftBrushDao.getDraft("missing")).isNull()
  }

  @Test
  fun getNextPosition_returnsZeroWhenEmptyAndMaxPlusOneOtherwise() = runTest {
    expect.that(draftBrushDao.getNextPosition()).isEqualTo(0)

    draftBrushDao.saveDraft(draft(id = "first", position = 0))
    draftBrushDao.saveDraft(draft(id = "last", position = 4))
    draftBrushDao.saveDraft(draft(id = "second", position = 2))

    expect.that(draftBrushDao.getNextPosition()).isEqualTo(5)
  }

  @Test
  fun updateDraft_updatesSameOrNewIdKeepingPositionAndTimeAndReturnsZeroWhenMissing() = runTest {
    draftBrushDao.saveDraft(
      draft(
        id = "id",
        name = "Old name",
        brushBytes = byteArrayOf(1),
        position = 2,
        lastSelectedMillis = 3L,
      )
    )
    draftBrushDao.saveDraft(
      draft(id = "other-id", name = "Other name", brushBytes = byteArrayOf(4))
    )

    expect
      .that(draftBrushDao.updateDraft("missing", "missing", "Ignored", byteArrayOf(9)))
      .isEqualTo(0)
    expect.that(draftBrushDao.updateDraft("id", "id", "Updated", byteArrayOf(5))).isEqualTo(1)
    val sameIdDraft = assertNotNull(draftBrushDao.getDraft("id"))
    expect.that(sameIdDraft.name).isEqualTo("Updated")
    expect.that(sameIdDraft.brushBytes).isEqualTo(byteArrayOf(5))
    expect.that(sameIdDraft.position).isEqualTo(2)
    expect.that(sameIdDraft.lastSelectedMillis).isEqualTo(3L)

    expect.that(draftBrushDao.updateDraft("id", "new-id", "Renamed", byteArrayOf(6))).isEqualTo(1)
    expect.that(draftBrushDao.getDraft("id")).isNull()
    val newIdDraft = assertNotNull(draftBrushDao.getDraft("new-id"))
    expect.that(newIdDraft.name).isEqualTo("Renamed")
    expect.that(newIdDraft.brushBytes).isEqualTo(byteArrayOf(6))
    expect.that(newIdDraft.position).isEqualTo(2)
    expect.that(newIdDraft.lastSelectedMillis).isEqualTo(3L)

    val otherDraft = assertNotNull(draftBrushDao.getDraft("other-id"))
    expect.that(otherDraft.name).isEqualTo("Other name")
    expect.that(otherDraft.brushBytes).isEqualTo(byteArrayOf(4))
  }

  @Test
  fun setLastSelected_updatesMatchingDraftOnlyAndIgnoresMissingId() = runTest {
    draftBrushDao.saveDraft(draft(id = "id", lastSelectedMillis = 1L))
    draftBrushDao.saveDraft(draft(id = "other-id", lastSelectedMillis = 2L))

    draftBrushDao.setLastSelected("id", 3L)
    draftBrushDao.setLastSelected("missing", 9L)

    expect.that(draftBrushDao.getDraft("id")?.lastSelectedMillis).isEqualTo(3L)
    expect.that(draftBrushDao.getDraft("other-id")?.lastSelectedMillis).isEqualTo(2L)
    expect.that(draftBrushDao.getDraft("missing")).isNull()
  }

  private fun draft(
    id: String,
    name: String = "",
    brushBytes: ByteArray = byteArrayOf(1),
    position: Int = 0,
    lastSelectedMillis: Long = 1L,
  ) =
    DraftBrushEntity(
      id = id,
      name = name,
      brushBytes = brushBytes,
      position = position,
      lastSelectedMillis = lastSelectedMillis,
    )

  companion object {
    @JvmStatic
    @Parameters(name = "useFake={0}")
    fun parameters(): List<Boolean> = listOf(false, true)
  }
}
