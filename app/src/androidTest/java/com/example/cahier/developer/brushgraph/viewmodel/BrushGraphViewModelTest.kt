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

package com.example.cahier.developer.brushgraph.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushTip
import androidx.ink.brush.StockBrushes
import androidx.ink.storage.encode
import androidx.ink.strokes.ImmutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cahier.R
import com.example.cahier.core.data.BrushRegistry
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrushEntity
import com.example.cahier.core.data.DraftBrushEntity
import com.example.cahier.core.data.FakeDraftBrushDao
import com.example.cahier.core.data.TextureIds
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.example.cahier.developer.brushgraph.data.BrushGraph
import com.example.cahier.developer.brushgraph.data.DefaultBrushGraphRepository
import com.example.cahier.developer.brushgraph.data.DisplayText
import com.example.cahier.developer.brushgraph.data.GraphEdge
import com.example.cahier.developer.brushgraph.data.GraphNode
import com.example.cahier.developer.brushgraph.data.GraphPoint
import com.example.cahier.developer.brushgraph.data.GraphValidationException
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.ValidationSeverity
import com.example.cahier.developer.brushgraph.data.clientTextureId
import com.google.common.truth.Expect
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrushGraphViewModelTest {

  @get:Rule val expect: Expect = Expect.create()

  @get:Rule val temporaryFolder = TemporaryFolder()

  private val testDispatcher = StandardTestDispatcher()
  private val testScope = TestScope(testDispatcher)

  private lateinit var fakeDao: FakeCustomBrushDao
  private lateinit var mockTextureStore: CahierTextureBitmapStore
  private lateinit var repository: DefaultBrushGraphRepository
  private lateinit var viewModel: BrushGraphViewModel

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    fakeDao = FakeCustomBrushDao()
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    mockTextureStore = CahierTextureBitmapStore(context)

    val (repo, vm) = createViewModel(FakeDraftBrushDao())
    repository = repo
    viewModel = vm
  }

  private fun createViewModel(
    draftDao: FakeDraftBrushDao
  ): Pair<DefaultBrushGraphRepository, BrushGraphViewModel> {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val repoScope = CoroutineScope(SupervisorJob() + testDispatcher)
    val repo =
      DefaultBrushGraphRepository(
        draftDao,
        fakeDao,
        mockTextureStore,
        repoScope,
        context,
        ioDispatcher = testDispatcher,
      )
    val vm =
      BrushGraphViewModel(
        BrushRegistry(context, fakeDao, mockTextureStore, ioDispatcher = testDispatcher),
        mockTextureStore,
        repo,
        ioDispatcher = testDispatcher,
      )
    return repo to vm
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun initialState_isCorrect() = testScope.runTest {
    val state = viewModel.uiState.first()
    val defaultGraph = repository.createDefaultGraph()
    assertThat(state.graph.nodes).hasSize(defaultGraph.nodes.size)
    assertThat(state.graph.edges).hasSize(defaultGraph.edges.size)

    val expectedTypes = defaultGraph.nodes.map { it.data::class }.toSet()
    val actualTypes = state.graph.nodes.map { it.data::class }.toSet()
    assertThat(actualTypes).isEqualTo(expectedTypes)

    assertThat(state.isSelectionMode).isFalse()
    assertThat(state.selectedNodeIds).isEmpty()
    assertThat(state.selectedNodeId).isNull()
    assertThat(state.selectedEdge).isNull()
    assertThat(state.activeEdgeSourceId).isNull()
    assertThat(state.detachedEdge).isNull()

    assertThat(state.isErrorPaneOpen).isFalse()
    assertThat(state.textFieldsLocked).isFalse()
    assertThat(state.isDarkCanvas).isFalse()
    assertThat(state.isPreviewExpanded).isTrue()
    assertThat(state.testAutoUpdateStrokes).isTrue()

    assertThat(state.graphIssues).isEmpty()
  }

  @Test
  fun init_withExistingDraft_loadsDraftIntoRepository() = testScope.runTest {
    val seededDraftDao = FakeDraftBrushDao()
    val brushBytes =
      ByteArrayOutputStream()
        .also { StockBrushes.dashedLine().encode(it, mockTextureStore) }
        .toByteArray()
    seededDraftDao.saveDraft(
      DraftBrushEntity(
        id = "draft-id",
        name = "",
        brushBytes = brushBytes,
        position = 0,
        lastSelectedMillis = 1L,
      )
    )

    val (seededRepository, _) = createViewModel(seededDraftDao)
    testScope.advanceUntilIdle()

    assertThat(seededRepository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
  }

  @Test
  fun addNode_updatesSelectedNodeIdAndCallsRepo() = testScope.runTest {
    val nodeData = NodeData.Tip(BrushTip())

    val nodeId = viewModel.addNode(nodeData)

    testScope.advanceUntilIdle()

    val state = viewModel.uiState.first()
    assertThat(state.selectedNodeId).isEqualTo(nodeId)
    assertThat(state.graph.nodes.map { it.id }).contains(nodeId)
  }

  @Test
  fun enterSelectionMode_updatesState() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(nodes = listOf(GraphNode(id = nodeId, data = NodeData.Tip(BrushTip()))))
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode(nodeId)

    val state = viewModel.uiState.first()
    assertThat(state.isSelectionMode).isTrue()
    assertThat(state.selectedNodeIds).containsExactly(nodeId)
  }

  @Test
  fun toggleNodeSelection_updatesState() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(nodes = listOf(GraphNode(id = nodeId, data = NodeData.Tip(BrushTip()))))
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode(nodeId)

    viewModel.toggleNodeSelection(nodeId)

    val state = viewModel.uiState.first()
    assertThat(state.isSelectionMode).isFalse()
    assertThat(state.selectedNodeIds).isEmpty()
  }

  @Test
  fun onNodeClick_togglesSelection() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(nodes = listOf(GraphNode(id = nodeId, data = NodeData.Tip(BrushTip()))))
    )

    testScope.advanceUntilIdle()

    viewModel.onNodeClick(nodeId)

    var state = viewModel.uiState.first()
    assertThat(state.selectedNodeId).isEqualTo(nodeId)

    viewModel.onNodeClick(nodeId)

    state = viewModel.uiState.first()
    assertThat(state.selectedNodeId).isNull()
  }

  @Test
  fun dismissPanes_clearsSelections() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(nodes = listOf(GraphNode(id = nodeId, data = NodeData.Tip(BrushTip()))))
    )

    testScope.advanceUntilIdle()

    viewModel.onNodeClick(nodeId)

    viewModel.dismissPanes()

    val state = viewModel.uiState.first()
    assertThat(state.selectedNodeId).isNull()
    assertThat(state.selectedEdge).isNull()
    assertThat(state.isErrorPaneOpen).isFalse()
  }

  @Test
  fun selectAllNodes_updatesState() = testScope.runTest {
    val node1 = "node1"
    val node2 = "node2"
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(
            GraphNode(id = node1, data = NodeData.Tip(BrushTip())),
            GraphNode(id = node2, data = NodeData.Coat()),
          )
      )
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode()
    viewModel.selectAllNodes()

    val state = viewModel.uiState.first()
    assertThat(state.selectedNodeIds).containsExactly(node1, node2)
  }

  @Test
  fun exitSelectionMode_clearsState() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(nodes = listOf(GraphNode(id = nodeId, data = NodeData.Tip(BrushTip()))))
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode(nodeId)
    assertThat(viewModel.uiState.first().isSelectionMode).isTrue()

    viewModel.exitSelectionMode()

    val state = viewModel.uiState.first()
    assertThat(state.isSelectionMode).isFalse()
    assertThat(state.selectedNodeIds).isEmpty()
  }

  @Test
  fun onEdgeClick_togglesEdgeSelection() = testScope.runTest {
    val edge = GraphEdge(fromNodeId = "node1", toNodeId = "node2", toPortId = "tip")

    viewModel.onEdgeClick(edge)

    var state = viewModel.uiState.first()
    assertThat(state.selectedEdge).isEqualTo(edge)

    viewModel.onEdgeClick(edge)

    state = viewModel.uiState.first()
    assertThat(state.selectedEdge).isNull()
  }

  @Test
  fun toggleErrorPane_togglesState() = testScope.runTest {
    assertThat(viewModel.uiState.first().isErrorPaneOpen).isFalse()

    viewModel.toggleErrorPane()
    assertThat(viewModel.uiState.first().isErrorPaneOpen).isTrue()

    viewModel.toggleErrorPane()
    assertThat(viewModel.uiState.first().isErrorPaneOpen).isFalse()
  }

  @Test
  fun updateTestBrushColor_updatesState() = testScope.runTest {
    val color = Color.Green
    viewModel.updateTestBrushColor(color)
    assertThat(viewModel.uiState.first().testBrushColor).isEqualTo(color)
  }

  @Test
  fun updateTestBrushSize_updatesState() = testScope.runTest {
    val size = 15f
    viewModel.updateTestBrushSize(size)
    assertThat(viewModel.uiState.first().testBrushSize).isWithin(0.01f).of(size)
  }

  @Test
  fun setTestAutoUpdateStrokes_updatesState() = testScope.runTest {
    assertThat(viewModel.uiState.first().testAutoUpdateStrokes).isTrue()

    viewModel.setTestAutoUpdateStrokes(false)
    assertThat(viewModel.uiState.first().testAutoUpdateStrokes).isFalse()
  }

  @Test
  fun updateZoom_updatesState() = testScope.runTest {
    val zoom = 2f
    viewModel.updateZoom(zoom)
    assertThat(viewModel.uiState.first().zoom).isWithin(0.01f).of(zoom)
  }

  @Test
  fun updateOffset_updatesState() = testScope.runTest {
    val offset = GraphPoint(10f, 20f)
    viewModel.updateOffset(offset)
    assertThat(viewModel.uiState.first().offset).isEqualTo(offset)
  }

  @Test
  fun toggleTextFieldsLocked_updatesState() = testScope.runTest {
    assertThat(viewModel.uiState.first().textFieldsLocked).isFalse()

    viewModel.toggleTextFieldsLocked()
    assertThat(viewModel.uiState.first().textFieldsLocked).isTrue()
  }

  @Test
  fun toggleCanvasTheme_updatesState() = testScope.runTest {
    assertThat(viewModel.uiState.first().isDarkCanvas).isFalse()

    viewModel.toggleCanvasTheme()
    assertThat(viewModel.uiState.first().isDarkCanvas).isTrue()
  }

  @Test
  fun togglePreviewExpanded_updatesState() = testScope.runTest {
    assertThat(viewModel.uiState.first().isPreviewExpanded).isTrue()

    viewModel.togglePreviewExpanded()
    assertThat(viewModel.uiState.first().isPreviewExpanded).isFalse()
  }

  @Test
  fun startTutorial_callsTutorialManager() = testScope.runTest {
    viewModel.startTutorial()
    assertThat(viewModel.currentStepIndex).isEqualTo(0)

    viewModel.advanceTutorial()
    assertThat(viewModel.currentStepIndex).isEqualTo(1)

    viewModel.startTutorial()
    assertThat(viewModel.currentStepIndex).isEqualTo(0)
  }

  @Test
  fun startTutorialSandbox_updatesState() = testScope.runTest {
    assertThat(viewModel.isTutorialSandboxMode).isFalse()

    viewModel.startTutorialSandbox()
    assertThat(viewModel.isTutorialSandboxMode).isTrue()
  }

  @Test
  fun advanceTutorial_updatesStep() = testScope.runTest {
    viewModel.startTutorial()
    val initialStep = viewModel.currentStepIndex

    val advanced = viewModel.advanceTutorial()
    assertThat(advanced).isTrue()
    assertThat(viewModel.currentStepIndex).isEqualTo(initialStep + 1)
  }

  @Test
  fun regressTutorial_updatesStep() = testScope.runTest {
    viewModel.startTutorial()
    viewModel.advanceTutorial()
    val stepAfterAdvance = viewModel.currentStepIndex

    viewModel.regressTutorial()
    assertThat(viewModel.currentStepIndex).isEqualTo(stepAfterAdvance - 1)
  }

  @Test
  fun endTutorialSandbox_updatesState() = testScope.runTest {
    viewModel.startTutorialSandbox()
    assertThat(viewModel.isTutorialSandboxMode).isTrue()

    viewModel.endTutorialSandbox(keepChanges = false)
    assertThat(viewModel.isTutorialSandboxMode).isFalse()
  }

  @Test
  fun saveBrush_brushHasNoName_savesNothingUntilNameIsGiven() = testScope.runTest {
    val isSavedWithoutName = viewModel.saveBrush()
    testScope.advanceUntilIdle()
    val userBrushesWithoutName = fakeDao.getAllCustomBrushesSync()

    val isSavedWithName = viewModel.saveBrush("Pencil")
    testScope.advanceUntilIdle()

    expect.that(isSavedWithoutName).isFalse()
    expect.that(userBrushesWithoutName).isEmpty()
    expect.that(isSavedWithName).isTrue()
    expect.that(fakeDao.getAllCustomBrushesSync().map { it.name }).containsExactly("Pencil")
    expect.that(viewModel.uiState.value.graph.brushName).isEqualTo("Pencil")
  }

  @Test
  fun saveBrush_brushHasName_savesUserBrushWithIdAndNameOfBrush() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")
    testScope.advanceUntilIdle()

    val isSaved = viewModel.saveBrush()
    testScope.advanceUntilIdle()

    expect.that(isSaved).isTrue()
    val userBrush = fakeDao.getAllCustomBrushesSync().single()
    expect.that(userBrush.id).isEqualTo("brush-id")
    expect.that(userBrush.name).isEqualTo("Dashes")
    expect
      .that(viewModel.uiState.value.graphIssues.map { it.displayMessage })
      .contains(DisplayText.Resource(R.string.bg_msg_brush_saved))
  }

  @Test
  fun saveBrushAs_addsUserBrushWithThatNameAndIgnoresBlankName() = testScope.runTest {
    repository.openBrush(StockBrushes.dashedLine(), id = "brush-id", name = "Dashes")

    viewModel.saveBrushAs(" ")
    testScope.advanceUntilIdle()
    expect.that(fakeDao.getAllCustomBrushesSync()).isEmpty()

    viewModel.saveBrushAs("Copy of Dashes")
    testScope.advanceUntilIdle()

    val userBrush = fakeDao.getAllCustomBrushesSync().single()
    expect.that(userBrush.id).isNotEqualTo("brush-id")
    expect.that(userBrush.name).isEqualTo("Copy of Dashes")
    expect.that(viewModel.uiState.value.graph.brushName).isEqualTo("Copy of Dashes")
  }

  @Test
  fun tutorialSandbox_ignoresSaveAndImport() = testScope.runTest {
    val file = temporaryFolder.newFile("Imported.brushfamily")
    file.outputStream().use { StockBrushes.marker().encode(it, mockTextureStore) }
    viewModel.startTutorialSandbox()

    // The brush has no name. A result of false would make the screen ask for one.
    val isNameAccepted = viewModel.saveBrush()
    viewModel.saveBrush("Pencil")
    viewModel.saveBrushAs("Pencil")
    viewModel.importBrushFromUri(Uri.fromFile(file))
    testScope.advanceUntilIdle()

    expect.that(isNameAccepted).isTrue()
    expect.that(fakeDao.getAllCustomBrushesSync()).isEmpty()
    expect.that(repository.graph.value.brushName).isEmpty()
  }

  @Test
  fun importBrushFromUri_thenSaveBrush_addsUserBrushAndKeepsUserBrushThatWasOpen() =
    testScope.runTest {
      val openUserBrush =
        CustomBrushEntity("Open", byteArrayOf(1), id = "open-id", lastModifiedMillis = 1L)
      fakeDao.saveCustomBrush(openUserBrush)
      repository.openBrush(StockBrushes.dashedLine(), id = "open-id", name = "Open")
      val file = temporaryFolder.newFile("Imported.brushfamily")
      file.outputStream().use { StockBrushes.marker().encode(it, mockTextureStore) }

      viewModel.importBrushFromUri(Uri.fromFile(file))
      testScope.advanceUntilIdle()
      viewModel.saveBrush()
      testScope.advanceUntilIdle()

      expect.that(fakeDao.getCustomBrushById("open-id")).isEqualTo(openUserBrush)
      val importedUserBrush = fakeDao.getAllCustomBrushesSync().single { it.id != "open-id" }
      expect.that(importedUserBrush.name).isEqualTo("Imported")
    }

  @Test
  fun importBrushFromUri_brushHasEmbeddedTexture_addsTextureToAllTextureIds() = testScope.runTest {
    // The texture is in another store, so only loading the brush can add it to the view model.
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val storeWithTexture = CahierTextureBitmapStore(context)
    val textureId =
      storeWithTexture.loadTexture(
        "test-texture",
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888),
      )
    val file = temporaryFolder.newFile()
    file.outputStream().use {
      StockBrushes.emojiHighlighter(textureId).encode(it, storeWithTexture)
    }

    viewModel.importBrushFromUri(Uri.fromFile(file))
    testScope.advanceUntilIdle()

    assertThat(viewModel.uiState.value.allTextureIds.map(TextureIds::withoutHash))
      .contains("test-texture")
  }

  @Test
  fun canSave_isFalseOnlyWhenGraphHasError() = testScope.runTest {
    testScope.advanceUntilIdle()
    expect.that(viewModel.uiState.value.canSave).isTrue()
    expect
      .that(
        BrushGraphUiState(
            graphIssues =
              listOf(
                GraphValidationException(
                  DisplayText.Literal("Warning"),
                  severity = ValidationSeverity.WARNING,
                ),
                GraphValidationException(
                  DisplayText.Literal("Debug message"),
                  severity = ValidationSeverity.DEBUG,
                ),
              )
          )
          .canSave
      )
      .isTrue()

    // A graph without a Family node has an error.
    repository.setGraph(BrushGraph())
    viewModel.validate()
    testScope.advanceUntilIdle()
    expect.that(viewModel.uiState.value.canSave).isFalse()
  }

  @Test
  fun exportFileName_sanitizesNameOrFallsBackToTimestamp() = testScope.runTest {
    expect.that(viewModel.exportFileName()).matches("custom_\\d{8}_\\d{6}\\.brushfamily")

    repository.openBrush(StockBrushes.dashedLine(), name = "   ")
    expect.that(viewModel.exportFileName()).matches("custom_\\d{8}_\\d{6}\\.brushfamily")

    repository.openBrush(StockBrushes.dashedLine(), name = "My brush 2: a/b\\c*d?e\"f<g>h|i\n\t")
    expect.that(viewModel.exportFileName()).isEqualTo("My brush 2_ a_b_c_d_e_f_g_h_i__.brushfamily")
  }

  @Test
  fun uploadTexture_newTexture_addsTextureToAllTextureIds() = testScope.runTest {
    viewModel.uploadTexture(
      "uploaded-texture",
      Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888),
      layerNodeId = null,
    )

    testScope.advanceUntilIdle()

    assertThat(viewModel.uiState.value.allTextureIds.map(TextureIds::withoutHash))
      .contains("uploaded-texture")
  }

  @Test
  fun uploadTexture_textureLayerNode_makesNodeUseUploadedTexture() = testScope.runTest {
    val layerNodeId = viewModel.addTextureLayerNode()

    viewModel.uploadTexture(
      "uploaded-texture",
      Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888),
      layerNodeId,
    )

    testScope.advanceUntilIdle()

    val layerNode = viewModel.uiState.value.graph.nodes.single { it.id == layerNodeId }
    val textureId = (layerNode.data as NodeData.TextureLayer).layer.clientTextureId
    assertThat(TextureIds.withoutHash(textureId)).isEqualTo("uploaded-texture")
    assertThat(viewModel.uiState.value.allTextureIds).contains(textureId)
  }

  @Test
  fun uploadTexture_recycledBitmap_addsNoTextureAndReportsError() = testScope.runTest {
    testScope.advanceUntilIdle()
    val textureIdsBefore = viewModel.uiState.value.allTextureIds
    val recycledBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { recycle() }

    viewModel.uploadTexture("uploaded-texture", recycledBitmap, layerNodeId = null)

    testScope.advanceUntilIdle()

    assertThat(viewModel.uiState.value.allTextureIds).isEqualTo(textureIdsBefore)
    assertThat(
        viewModel.uiState.value.graphIssues.map {
          (it.displayMessage as? DisplayText.Resource)?.resId
        }
      )
      .contains(R.string.bg_err_load_texture_failed_with_msg)
  }

  @Test
  fun copyTextureAs_textureUsedByLayer_makesLayerUseCopyUnderNewName() = testScope.runTest {
    val layerNodeId = viewModel.addTextureLayerNode()
    viewModel.uploadTexture(
      "uploaded-texture",
      Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888),
      layerNodeId,
    )
    testScope.advanceUntilIdle()
    val uploadedId =
      assertIs<NodeData.TextureLayer>(
          viewModel.uiState.value.graph.nodes.single { it.id == layerNodeId }.data
        )
        .layer
        .clientTextureId

    viewModel.copyTextureAs(uploadedId, "copied-texture")

    testScope.advanceUntilIdle()

    val layerNode = viewModel.uiState.value.graph.nodes.single { it.id == layerNodeId }
    val copyId = assertIs<NodeData.TextureLayer>(layerNode.data).layer.clientTextureId
    assertThat(TextureIds.withoutHash(copyId)).isEqualTo("copied-texture")
    assertThat(viewModel.uiState.value.allTextureIds).contains(copyId)
  }

  @Test
  fun copyTextureAs_unknownTexture_reportsError() = testScope.runTest {
    testScope.advanceUntilIdle()

    viewModel.copyTextureAs("unknown__CAHIER_TUID__0123456789abcdef", "copied-texture")

    testScope.advanceUntilIdle()

    assertThat(viewModel.uiState.value.graphIssues.map { it.displayMessage })
      .contains(DisplayText.Resource(R.string.bg_err_copy_texture_failed))
  }

  @Test
  fun uploadTexture_nodeIsNotTextureLayer_leavesGraphUnchanged() = testScope.runTest {
    val tipNodeId = viewModel.addTipNode()
    testScope.advanceUntilIdle()
    val graphBefore = viewModel.uiState.value.graph

    viewModel.uploadTexture(
      "uploaded-texture",
      Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888),
      tipNodeId,
    )

    testScope.advanceUntilIdle()

    assertThat(viewModel.uiState.value.graph).isEqualTo(graphBefore)
  }

  @Test
  fun importBrushFromUri_validBrushFile_loadsBrushIntoGraph() = testScope.runTest {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val brushFile = File.createTempFile("test_brush", ".brushfamily", context.cacheDir)
    brushFile.outputStream().use { StockBrushes.dashedLine().encode(it, mockTextureStore) }
    testScope.advanceUntilIdle()
    val graphBefore = viewModel.uiState.value.graph

    viewModel.importBrushFromUri(Uri.fromFile(brushFile))

    // The import reads the file on the IO dispatcher, so wait until it has changed the graph.
    viewModel.uiState.first { it.graph != graphBefore }
    assertThat(repository.getBrushFamily()).isEqualTo(StockBrushes.dashedLine())
    brushFile.delete()
  }

  @Test
  fun importBrushFromUri_invalidBrushFile_keepsGraphAndReportsError() = testScope.runTest {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val brushFile = File.createTempFile("invalid_brush", ".brushfamily", context.cacheDir)
    brushFile.writeBytes(byteArrayOf(1, 2, 3))
    testScope.advanceUntilIdle()
    val graphBefore = viewModel.uiState.value.graph

    viewModel.importBrushFromUri(Uri.fromFile(brushFile))

    // The import reads the file on the IO dispatcher, so wait for its message.
    val errorMessage = DisplayText.Resource(R.string.bg_err_load_brush)
    viewModel.uiState.first { state -> state.graphIssues.any { it.displayMessage == errorMessage } }
    assertThat(viewModel.uiState.value.graph).isEqualTo(graphBefore)
    brushFile.delete()
  }

  @Test
  fun presetBrushes_emitsPresets() = testScope.runTest {
    val presetBrushes = viewModel.presetBrushes.first { it.isNotEmpty() }

    assertThat(presetBrushes.first().id).isEqualTo("Calligraphy")
  }

  @Test
  fun addFamilyNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addFamilyNode()
    testScope.advanceUntilIdle()
    val node = assertNotNull(viewModel.uiState.first().graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isInstanceOf(NodeData.Family::class.java)
  }

  @Test
  fun addCoatNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addCoatNode()
    testScope.advanceUntilIdle()
    val node = assertNotNull(viewModel.uiState.first().graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isInstanceOf(NodeData.Coat::class.java)
  }

  @Test
  fun addPaintNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addPaintNode()
    testScope.advanceUntilIdle()
    val node = assertNotNull(viewModel.uiState.first().graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isInstanceOf(NodeData.Paint::class.java)
  }

  @Test
  fun addTipNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addTipNode()
    testScope.advanceUntilIdle()
    val node = assertNotNull(viewModel.uiState.first().graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isInstanceOf(NodeData.Tip::class.java)
  }

  @Test
  fun addColorFunctionNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addColorFunctionNode()
    testScope.advanceUntilIdle()
    val node = assertNotNull(viewModel.uiState.first().graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isInstanceOf(NodeData.ColorFunction::class.java)
  }

  @Test
  fun addTextureLayerNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addTextureLayerNode()
    testScope.advanceUntilIdle()
    val node = assertNotNull(viewModel.uiState.first().graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isInstanceOf(NodeData.TextureLayer::class.java)
  }

  @Test
  fun addBehaviorNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addBehaviorNode()
    testScope.advanceUntilIdle()
    val node = assertNotNull(viewModel.uiState.first().graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isInstanceOf(NodeData.Behavior::class.java)
  }

  @Test
  fun deleteEdge_updatesState() = testScope.runTest {
    val node1 = "node1"
    val node2 = "node2"
    val edge = GraphEdge(fromNodeId = node1, toNodeId = node2, toPortId = "tip")
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(
            GraphNode(id = node1, data = NodeData.Tip(BrushTip())),
            GraphNode(id = node2, data = NodeData.Coat()),
          ),
        edges = listOf(edge),
      )
    )

    testScope.advanceUntilIdle()

    viewModel.onEdgeClick(edge)
    assertThat(viewModel.uiState.first().selectedEdge).isEqualTo(edge)

    viewModel.deleteEdge(edge)
    testScope.advanceUntilIdle()

    val state = viewModel.uiState.first()
    assertThat(state.selectedEdge).isNull()
    assertThat(state.graph.edges).doesNotContain(edge)
  }

  @Test
  fun finalizeEdgeEdit_updatesState() = testScope.runTest {
    val node1 = "node1"
    val node2 = "node2"
    val node3 = "node3"
    val oldEdge = GraphEdge(fromNodeId = node1, toNodeId = node2, toPortId = "tip")
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(
            GraphNode(id = node1, data = NodeData.Tip(BrushTip())),
            GraphNode(id = node2, data = NodeData.Coat()),
            GraphNode(id = node3, data = NodeData.Coat(paintPortIds = listOf("color"))),
          ),
        edges = listOf(oldEdge),
      )
    )

    testScope.advanceUntilIdle()

    viewModel.detachEdge(oldEdge)
    assertThat(viewModel.uiState.first().detachedEdge).isEqualTo(oldEdge)

    viewModel.finalizeEdgeEdit(oldEdge, node1, node3, "color")
    testScope.advanceUntilIdle()

    val state = viewModel.uiState.first()
    assertThat(state.detachedEdge).isNull()
    assertThat(
        state.graph.edges.any {
          it.fromNodeId == node1 && it.toNodeId == node3 && it.toPortId == "color"
        }
      )
      .isTrue()
  }

  @Test
  fun detachEdge_updatesState() = testScope.runTest {
    val edge = GraphEdge(fromNodeId = "node1", toNodeId = "node2", toPortId = "tip")

    viewModel.detachEdge(edge)

    val state = viewModel.uiState.first()
    assertThat(state.detachedEdge).isEqualTo(edge)
  }

  @Test
  fun addNodeAndConnect_addsNodeAndEdge() = testScope.runTest {
    val nodeData = NodeData.Tip(BrushTip())
    val targetNodeId = "node2"
    val targetPortId = "tip"

    repository.setGraph(
      BrushGraph(
        nodes = listOf(GraphNode(id = targetNodeId, data = NodeData.Coat(tipPortId = targetPortId)))
      )
    )
    testScope.advanceUntilIdle()

    val newNodeId = viewModel.addNodeAndConnect(nodeData, targetNodeId, targetPortId)
    testScope.advanceUntilIdle()

    val state = viewModel.uiState.first()
    assertThat(state.graph.nodes.map { it.id }).contains(newNodeId)
    assertThat(
        state.graph.edges.any {
          it.fromNodeId == newNodeId && it.toNodeId == targetNodeId && it.toPortId == targetPortId
        }
      )
      .isTrue()
  }

  @Test
  fun clearStrokes_clearsList() = testScope.runTest {
    viewModel.strokeList.add(
      Stroke(Brush(StockBrushes.marker(), 1f, 1f), ImmutableStrokeInputBatch.EMPTY)
    )
    assertThat(viewModel.strokeList).isNotEmpty()

    viewModel.clearStrokes()
    assertThat(viewModel.strokeList).isEmpty()
  }

  @Test
  fun getBrushColor_returnsColor() = testScope.runTest {
    val color = Color.Green
    viewModel.updateTestBrushColor(color)

    testScope.advanceUntilIdle()

    assertThat(viewModel.getBrushColor()).isEqualTo(color)
  }

  @Test
  fun updateAllTextureIds_updatesState() = testScope.runTest {
    viewModel.updateAllTextureIds()

    val state = viewModel.uiState.first()
    assertThat(state.allTextureIds).isEqualTo(mockTextureStore.getAllIds())
  }
}
