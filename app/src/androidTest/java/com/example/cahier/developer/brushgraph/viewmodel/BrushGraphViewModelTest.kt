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
import androidx.compose.ui.graphics.Color
import androidx.ink.brush.Brush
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
import com.example.cahier.core.data.TextureIds
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.example.cahier.developer.brushgraph.data.BrushGraph
import com.example.cahier.developer.brushgraph.data.DefaultBrushGraphRepository
import com.example.cahier.developer.brushgraph.data.DisplayText
import com.example.cahier.developer.brushgraph.data.GraphEdge
import com.example.cahier.developer.brushgraph.data.GraphNode
import com.example.cahier.developer.brushgraph.data.GraphPoint
import com.example.cahier.developer.brushgraph.data.NodeData
import ink.proto.BrushTip as ProtoBrushTip
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class BrushGraphViewModelTest {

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

    val repoScope = CoroutineScope(SupervisorJob() + testDispatcher)
    repository = DefaultBrushGraphRepository(fakeDao, mockTextureStore, repoScope, context)
    viewModel =
      BrushGraphViewModel(
        fakeDao,
        BrushRegistry(context, fakeDao, mockTextureStore),
        mockTextureStore,
        repository,
        ioDispatcher = testDispatcher,
      )
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun initialState_isCorrect() = testScope.runTest {
    val state = viewModel.uiState.first()
    val defaultGraph = repository.createDefaultGraph()
    assertEquals(defaultGraph.nodes.size, state.graph.nodes.size)
    assertEquals(defaultGraph.edges.size, state.graph.edges.size)

    val expectedTypes = defaultGraph.nodes.map { it.data::class }.toSet()
    val actualTypes = state.graph.nodes.map { it.data::class }.toSet()
    assertEquals(expectedTypes, actualTypes)

    assertFalse(state.isSelectionMode)
    assertTrue(state.selectedNodeIds.isEmpty())
    assertNull(state.selectedNodeId)
    assertNull(state.selectedEdge)
    assertNull(state.activeEdgeSourceId)
    assertNull(state.detachedEdge)

    assertFalse(state.isErrorPaneOpen)
    assertFalse(state.textFieldsLocked)
    assertFalse(state.isDarkCanvas)
    assertTrue(state.isPreviewExpanded)
    assertTrue(state.testAutoUpdateStrokes)

    assertTrue(state.graphIssues.isEmpty())
  }

  @Test
  fun addNode_updatesSelectedNodeIdAndCallsRepo() = testScope.runTest {
    val nodeData = NodeData.Tip(ProtoBrushTip.getDefaultInstance())

    val nodeId = viewModel.addNode(nodeData)

    testScope.advanceUntilIdle()

    val state = viewModel.uiState.first()
    assertEquals(nodeId, state.selectedNodeId)
    assertTrue(state.graph.nodes.any { it.id == nodeId })
  }

  @Test
  fun enterSelectionMode_updatesState() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(GraphNode(id = nodeId, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())))
      )
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode(nodeId)

    val state = viewModel.uiState.first()
    assertTrue(state.isSelectionMode)
    assertEquals(setOf(nodeId), state.selectedNodeIds)
  }

  @Test
  fun toggleNodeSelection_updatesState() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(GraphNode(id = nodeId, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())))
      )
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode(nodeId)

    viewModel.toggleNodeSelection(nodeId)

    val state = viewModel.uiState.first()
    assertFalse(state.isSelectionMode)
    assertTrue(state.selectedNodeIds.isEmpty())
  }

  @Test
  fun onNodeClick_togglesSelection() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(GraphNode(id = nodeId, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())))
      )
    )

    testScope.advanceUntilIdle()

    viewModel.onNodeClick(nodeId)

    var state = viewModel.uiState.first()
    assertEquals(nodeId, state.selectedNodeId)

    viewModel.onNodeClick(nodeId)

    state = viewModel.uiState.first()
    assertNull(state.selectedNodeId)
  }

  @Test
  fun dismissPanes_clearsSelections() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(GraphNode(id = nodeId, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())))
      )
    )

    testScope.advanceUntilIdle()

    viewModel.onNodeClick(nodeId)

    viewModel.dismissPanes()

    val state = viewModel.uiState.first()
    assertNull(state.selectedNodeId)
    assertNull(state.selectedEdge)
    assertFalse(state.isErrorPaneOpen)
  }

  @Test
  fun selectAllNodes_updatesState() = testScope.runTest {
    val node1 = "node1"
    val node2 = "node2"
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(
            GraphNode(id = node1, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())),
            GraphNode(id = node2, data = NodeData.Coat()),
          )
      )
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode()
    viewModel.selectAllNodes()

    val state = viewModel.uiState.first()
    assertEquals(setOf(node1, node2), state.selectedNodeIds)
  }

  @Test
  fun exitSelectionMode_clearsState() = testScope.runTest {
    val nodeId = "node1"
    repository.setGraph(
      BrushGraph(
        nodes =
          listOf(GraphNode(id = nodeId, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())))
      )
    )

    testScope.advanceUntilIdle()

    viewModel.enterSelectionMode(nodeId)
    assertTrue(viewModel.uiState.first().isSelectionMode)

    viewModel.exitSelectionMode()

    val state = viewModel.uiState.first()
    assertFalse(state.isSelectionMode)
    assertTrue(state.selectedNodeIds.isEmpty())
  }

  @Test
  fun onEdgeClick_togglesEdgeSelection() = testScope.runTest {
    val edge = GraphEdge(fromNodeId = "node1", toNodeId = "node2", toPortId = "tip")

    viewModel.onEdgeClick(edge)

    var state = viewModel.uiState.first()
    assertEquals(edge, state.selectedEdge)

    viewModel.onEdgeClick(edge)

    state = viewModel.uiState.first()
    assertNull(state.selectedEdge)
  }

  @Test
  fun toggleErrorPane_togglesState() = testScope.runTest {
    assertFalse(viewModel.uiState.first().isErrorPaneOpen)

    viewModel.toggleErrorPane()
    assertTrue(viewModel.uiState.first().isErrorPaneOpen)

    viewModel.toggleErrorPane()
    assertFalse(viewModel.uiState.first().isErrorPaneOpen)
  }

  @Test
  fun updateTestBrushColor_updatesState() = testScope.runTest {
    val color = Color.Green
    viewModel.updateTestBrushColor(color)
    assertEquals(color, viewModel.uiState.first().testBrushColor)
  }

  @Test
  fun updateTestBrushSize_updatesState() = testScope.runTest {
    val size = 15f
    viewModel.updateTestBrushSize(size)
    assertEquals(size, viewModel.uiState.first().testBrushSize, 0.01f)
  }

  @Test
  fun setTestAutoUpdateStrokes_updatesState() = testScope.runTest {
    assertTrue(viewModel.uiState.first().testAutoUpdateStrokes)

    viewModel.setTestAutoUpdateStrokes(false)
    assertFalse(viewModel.uiState.first().testAutoUpdateStrokes)
  }

  @Test
  fun updateZoom_updatesState() = testScope.runTest {
    val zoom = 2f
    viewModel.updateZoom(zoom)
    assertEquals(zoom, viewModel.uiState.first().zoom, 0.01f)
  }

  @Test
  fun updateOffset_updatesState() = testScope.runTest {
    val offset = GraphPoint(10f, 20f)
    viewModel.updateOffset(offset)
    assertEquals(offset, viewModel.uiState.first().offset)
  }

  @Test
  fun toggleTextFieldsLocked_updatesState() = testScope.runTest {
    assertFalse(viewModel.uiState.first().textFieldsLocked)

    viewModel.toggleTextFieldsLocked()
    assertTrue(viewModel.uiState.first().textFieldsLocked)
  }

  @Test
  fun toggleCanvasTheme_updatesState() = testScope.runTest {
    assertFalse(viewModel.uiState.first().isDarkCanvas)

    viewModel.toggleCanvasTheme()
    assertTrue(viewModel.uiState.first().isDarkCanvas)
  }

  @Test
  fun togglePreviewExpanded_updatesState() = testScope.runTest {
    assertTrue(viewModel.uiState.first().isPreviewExpanded)

    viewModel.togglePreviewExpanded()
    assertFalse(viewModel.uiState.first().isPreviewExpanded)
  }

  @Test
  fun startTutorial_callsTutorialManager() = testScope.runTest {
    viewModel.startTutorial()
    assertEquals(0, viewModel.currentStepIndex)

    viewModel.advanceTutorial()
    assertEquals(1, viewModel.currentStepIndex)

    viewModel.startTutorial()
    assertEquals(0, viewModel.currentStepIndex)
  }

  @Test
  fun startTutorialSandbox_updatesState() = testScope.runTest {
    assertFalse(viewModel.isTutorialSandboxMode)

    viewModel.startTutorialSandbox()
    assertTrue(viewModel.isTutorialSandboxMode)
  }

  @Test
  fun advanceTutorial_updatesStep() = testScope.runTest {
    viewModel.startTutorial()
    val initialStep = viewModel.currentStepIndex

    val advanced = viewModel.advanceTutorial()
    assertTrue(advanced)
    assertEquals(initialStep + 1, viewModel.currentStepIndex)
  }

  @Test
  fun regressTutorial_updatesStep() = testScope.runTest {
    viewModel.startTutorial()
    viewModel.advanceTutorial()
    val stepAfterAdvance = viewModel.currentStepIndex

    viewModel.regressTutorial()
    assertEquals(stepAfterAdvance - 1, viewModel.currentStepIndex)
  }

  @Test
  fun endTutorialSandbox_updatesState() = testScope.runTest {
    viewModel.startTutorialSandbox()
    assertTrue(viewModel.isTutorialSandboxMode)

    viewModel.endTutorialSandbox(keepChanges = false)
    assertFalse(viewModel.isTutorialSandboxMode)
  }

  @Test
  fun saveToPalette_callsDao() = testScope.runTest {
    val brushName = "testBrush"

    viewModel.saveToPalette(brushName)

    testScope.advanceUntilIdle()

    val savedBrushes = fakeDao.getAllCustomBrushes().first()
    assertTrue(savedBrushes.any { it.name == brushName })
  }

  @Test
  fun saveToPalette_existingName_replacesBrushAndKeepsItsId() = testScope.runTest {
    fakeDao.saveCustomBrush(
      CustomBrushEntity(name = "testBrush", brushBytes = byteArrayOf(), id = "existing-id")
    )

    viewModel.saveToPalette("testBrush")

    testScope.advanceUntilIdle()

    val savedBrush = fakeDao.getAllCustomBrushes().first().single()
    assertEquals("existing-id", savedBrush.id)
    assertTrue(savedBrush.brushBytes.isNotEmpty())
  }

  @Test
  fun deleteFromPalette_deletesBrushWithThatId() = testScope.runTest {
    fakeDao.saveCustomBrush(CustomBrushEntity("testBrush", byteArrayOf(), id = "deleted-id"))
    fakeDao.saveCustomBrush(CustomBrushEntity("testBrush", byteArrayOf(), id = "kept-id"))

    viewModel.deleteFromPalette("deleted-id")

    testScope.advanceUntilIdle()

    val savedBrushes = fakeDao.getAllCustomBrushes().first()
    assertEquals(listOf("kept-id"), savedBrushes.map { it.id })
  }

  @Test
  fun loadFromPalette_loadsUserBrushIntoGraph() = testScope.runTest {
    val baos = ByteArrayOutputStream()
    StockBrushes.dashedLine().encode(baos, mockTextureStore)
    val entity = CustomBrushEntity(name = "testBrush", brushBytes = baos.toByteArray(), id = "id")
    fakeDao.saveCustomBrush(entity)

    viewModel.loadFromPalette(entity)

    testScope.advanceUntilIdle()

    assertEquals(StockBrushes.dashedLine(), repository.getBrushFamily())
  }

  @Test
  fun loadFromPalette_userBrushHasEmbeddedTexture_addsTextureToAllTextureIds() = testScope.runTest {
    // The texture is in another store, so only loading the brush can add it to the view model.
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val storeWithTexture = CahierTextureBitmapStore(context)
    val textureId =
      storeWithTexture.loadTexture(
        "test-texture",
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888),
      )
    val baos = ByteArrayOutputStream()
    StockBrushes.emojiHighlighter(textureId).encode(baos, storeWithTexture)
    val entity = CustomBrushEntity(name = "testBrush", brushBytes = baos.toByteArray(), id = "id")
    fakeDao.saveCustomBrush(entity)

    viewModel.loadFromPalette(entity)

    testScope.advanceUntilIdle()

    assertTrue("test-texture" in viewModel.uiState.value.allTextureIds.map(TextureIds::withoutHash))
  }

  @Test
  fun loadTexture_newTexture_addsTextureToAllTextureIds() = testScope.runTest {
    val textureId =
      viewModel.loadTexture("uploaded-texture", Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))

    testScope.advanceUntilIdle()

    assertTrue(textureId in viewModel.uiState.value.allTextureIds)
  }

  @Test
  fun loadFromPalette_brushCannotBeDecoded_keepsGraphAndReportsError() = testScope.runTest {
    val entity = CustomBrushEntity(name = "testBrush", brushBytes = byteArrayOf(1, 2, 3), id = "id")
    fakeDao.saveCustomBrush(entity)
    val graphBefore = viewModel.uiState.value.graph

    viewModel.loadFromPalette(entity)

    testScope.advanceUntilIdle()

    assertEquals(graphBefore, viewModel.uiState.value.graph)
    val errorMessage = DisplayText.Resource(R.string.bg_err_load, listOf("testBrush"))
    assertTrue(repository.graphIssues.value.any { it.displayMessage == errorMessage })
  }

  @Test
  fun presetBrushes_emitsPresets() = testScope.runTest {
    val presetBrushes = viewModel.presetBrushes.first { it.isNotEmpty() }

    assertEquals("Calligraphy", presetBrushes.first().id)
  }

  @Test
  fun presetBrushes_decodesPresetsOnIoDispatcher() = testScope.runTest {
    // Decoding the presets reads files, so it must run on the IO dispatcher and not on the main
    // thread. To see where it runs, this view model gets an IO dispatcher with its own scheduler:
    // a task on that dispatcher runs only when this test runs that scheduler.
    val ioDispatcher = StandardTestDispatcher(TestCoroutineScheduler())
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val viewModelWithIoDispatcher =
      BrushGraphViewModel(
        fakeDao,
        BrushRegistry(context, fakeDao, mockTextureStore),
        mockTextureStore,
        repository,
        ioDispatcher = ioDispatcher,
      )
    // The presets are decoded only while presetBrushes is collected.
    val collectJob = launch { viewModelWithIoDispatcher.presetBrushes.collect {} }

    // Run the main dispatcher only. The presets are still missing, so they were not decoded there.
    testScope.advanceUntilIdle()
    assertTrue(viewModelWithIoDispatcher.presetBrushes.value.isEmpty())

    // Run the IO dispatcher, and then the main dispatcher, which delivers the result. Now the
    // presets are there, so they were decoded on the IO dispatcher.
    ioDispatcher.scheduler.advanceUntilIdle()
    testScope.advanceUntilIdle()
    assertEquals("Calligraphy", viewModelWithIoDispatcher.presetBrushes.value.first().id)
    collectJob.cancel()
  }

  @Test
  fun addFamilyNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addFamilyNode()
    testScope.advanceUntilIdle()
    val node = viewModel.uiState.first().graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.data is NodeData.Family)
  }

  @Test
  fun addCoatNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addCoatNode()
    testScope.advanceUntilIdle()
    val node = viewModel.uiState.first().graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.data is NodeData.Coat)
  }

  @Test
  fun addPaintNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addPaintNode()
    testScope.advanceUntilIdle()
    val node = viewModel.uiState.first().graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.data is NodeData.Paint)
  }

  @Test
  fun addTipNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addTipNode()
    testScope.advanceUntilIdle()
    val node = viewModel.uiState.first().graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.data is NodeData.Tip)
  }

  @Test
  fun addColorFunctionNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addColorFunctionNode()
    testScope.advanceUntilIdle()
    val node = viewModel.uiState.first().graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.data is NodeData.ColorFunction)
  }

  @Test
  fun addTextureLayerNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addTextureLayerNode()
    testScope.advanceUntilIdle()
    val node = viewModel.uiState.first().graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.data is NodeData.TextureLayer)
  }

  @Test
  fun addBehaviorNode_addsNode() = testScope.runTest {
    val nodeId = viewModel.addBehaviorNode()
    testScope.advanceUntilIdle()
    val node = viewModel.uiState.first().graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.data is NodeData.Behavior)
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
            GraphNode(id = node1, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())),
            GraphNode(id = node2, data = NodeData.Coat()),
          ),
        edges = listOf(edge),
      )
    )

    testScope.advanceUntilIdle()

    viewModel.onEdgeClick(edge)
    assertEquals(edge, viewModel.uiState.first().selectedEdge)

    viewModel.deleteEdge(edge)
    testScope.advanceUntilIdle()

    val state = viewModel.uiState.first()
    assertNull(state.selectedEdge)
    assertFalse(state.graph.edges.contains(edge))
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
            GraphNode(id = node1, data = NodeData.Tip(ProtoBrushTip.getDefaultInstance())),
            GraphNode(id = node2, data = NodeData.Coat()),
            GraphNode(id = node3, data = NodeData.Coat(paintPortIds = listOf("color"))),
          ),
        edges = listOf(oldEdge),
      )
    )

    testScope.advanceUntilIdle()

    viewModel.detachEdge(oldEdge)
    assertEquals(oldEdge, viewModel.uiState.first().detachedEdge)

    viewModel.finalizeEdgeEdit(oldEdge, node1, node3, "color")
    testScope.advanceUntilIdle()

    val state = viewModel.uiState.first()
    assertNull(state.detachedEdge)
    assertTrue(
      state.graph.edges.any {
        it.fromNodeId == node1 && it.toNodeId == node3 && it.toPortId == "color"
      }
    )
  }

  @Test
  fun detachEdge_updatesState() = testScope.runTest {
    val edge = GraphEdge(fromNodeId = "node1", toNodeId = "node2", toPortId = "tip")

    viewModel.detachEdge(edge)

    val state = viewModel.uiState.first()
    assertEquals(edge, state.detachedEdge)
  }

  @Test
  fun addNodeAndConnect_addsNodeAndEdge() = testScope.runTest {
    val nodeData = NodeData.Tip(ProtoBrushTip.getDefaultInstance())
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
    assertTrue(state.graph.nodes.any { it.id == newNodeId })
    assertTrue(
      state.graph.edges.any {
        it.fromNodeId == newNodeId && it.toNodeId == targetNodeId && it.toPortId == targetPortId
      }
    )
  }

  @Test
  fun clearStrokes_clearsList() = testScope.runTest {
    viewModel.strokeList.add(
      Stroke(Brush(StockBrushes.marker(), 1f, 1f), ImmutableStrokeInputBatch.EMPTY)
    )
    assertFalse(viewModel.strokeList.isEmpty())

    viewModel.clearStrokes()
    assertTrue(viewModel.strokeList.isEmpty())
  }

  @Test
  fun getBrushColor_returnsColor() = testScope.runTest {
    val color = Color.Green
    viewModel.updateTestBrushColor(color)

    testScope.advanceUntilIdle()

    assertEquals(color, viewModel.getBrushColor())
  }

  @Test
  fun updateAllTextureIds_updatesState() = testScope.runTest {
    viewModel.updateAllTextureIds()

    val state = viewModel.uiState.first()
    assertEquals(mockTextureStore.getAllIds(), state.allTextureIds)
  }
}
