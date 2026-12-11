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

package com.example.cahier.developer.brushgraph.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.Version
import androidx.ink.storage.BrushFamilyDecodeCallback
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import com.example.cahier.R
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.TextureIds
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import ink.proto.BrushBehavior as ProtoBrushBehavior
import ink.proto.BrushBehaviorKt
import ink.proto.BrushTip as ProtoBrushTip
import ink.proto.brushTip
import java.io.ByteArrayInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class BrushGraphRepositoryTest {

  @get:Rule val tempFolder = TemporaryFolder()

  private val testDispatcher = StandardTestDispatcher()
  private val testScope = TestScope(testDispatcher)

  private lateinit var fakeDao: FakeCustomBrushDao
  private lateinit var textureStore: CahierTextureBitmapStore
  private lateinit var repository: DefaultBrushGraphRepository
  private lateinit var repoScope: CoroutineScope

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    fakeDao = FakeCustomBrushDao()
    val context = ApplicationProvider.getApplicationContext<Context>()
    textureStore = CahierTextureBitmapStore(context)
    repoScope = CoroutineScope(testDispatcher + Job())
    repository = DefaultBrushGraphRepository(fakeDao, textureStore, repoScope, context)
  }

  @After
  fun tearDown() {
    repoScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun initialState_isDefaultGraph() = testScope.runTest {
    val graph = repository.graph.first()
    assertNotNull(graph)
    assertTrue(graph.nodes.any { it.data is NodeData.Family })
  }

  @Test
  fun addNode_updatesGraph() = testScope.runTest {
    val initialNodeCount = repository.graph.first().nodes.size

    val nodeData = NodeData.Tip(ProtoBrushTip.getDefaultInstance())
    val nodeId = repository.addNode(nodeData)

    val updatedGraph = repository.graph.first()
    assertEquals(initialNodeCount + 1, updatedGraph.nodes.size)
    assertTrue(updatedGraph.nodes.any { it.id == nodeId })
  }

  @Test
  fun deleteNode_updatesGraph() = testScope.runTest {
    val initialNodeCount = repository.graph.first().nodes.size

    val nodeData = NodeData.Tip(ProtoBrushTip.getDefaultInstance())
    val nodeId = repository.addNode(nodeData)

    val graphAfterAdd = repository.graph.first()
    assertEquals(initialNodeCount + 1, graphAfterAdd.nodes.size)
    assertTrue(graphAfterAdd.nodes.any { it.id == nodeId })

    repository.deleteNode(nodeId)

    val graphAfterDelete = repository.graph.first()
    assertEquals(initialNodeCount, graphAfterDelete.nodes.size)
    assertFalse(graphAfterDelete.nodes.any { it.id == nodeId })
  }

  @Test
  fun validate_detectsWarnings() = testScope.runTest {
    val behaviorNode =
      NodeData.Behavior(
        node =
          BrushBehaviorKt.node {
            binaryOpNode = ProtoBrushBehavior.BinaryOpNode.getDefaultInstance()
          },
        inputPortIds = listOf("input1", "input2"),
      )
    repository.addNode(behaviorNode)

    // Orphaned nodes result in warnings, not errors, so the graph is still technically valid.
    assertTrue(repository.validate())

    val issues = repository.graphIssues.first()
    assertTrue(issues.any { it.severity == ValidationSeverity.WARNING })
  }

  @Test
  fun validate_detectsErrors() = testScope.runTest {
    val coatId = repository.graph.first().nodes.find { it.data is NodeData.Coat }
    repository.deleteNode(coatId?.id!!)

    // No coat on the family is an error
    assertFalse(repository.validate())

    val issues = repository.graphIssues.first()
    assertTrue(issues.any { it.severity == ValidationSeverity.ERROR })
  }

  @Test
  fun setGraph_updatesGraph() = testScope.runTest {
    val newGraph = BrushGraph(nodes = listOf(GraphNode(id = "node1", data = NodeData.Family())))
    repository.setGraph(newGraph)
    assertEquals(newGraph, repository.graph.first())
  }

  @Test
  fun clearGraph_resetsToDefault() = testScope.runTest {
    assertTrue(repository.graph.first().nodes.size > 1)

    val newGraph = BrushGraph(nodes = listOf(GraphNode(id = "node1", data = NodeData.Family())))
    repository.setGraph(newGraph)

    assertEquals(repository.graph.first().nodes.size, 1)

    repository.clearGraph()

    val graph = repository.graph.first()
    assertTrue(graph.nodes.size > 1)
  }

  @Test
  fun postDebug_addsIssue() = testScope.runTest {
    assertTrue(repository.graphIssues.first().isEmpty())

    val text = DisplayText.Literal("debug message")
    repository.postDebug(text)

    val issues = repository.graphIssues.first()
    assertTrue(issues.any { it.displayMessage == text && it.severity == ValidationSeverity.DEBUG })
  }

  @Test
  fun postWarning_addsWarningIssue() = testScope.runTest {
    assertTrue(repository.graphIssues.first().isEmpty())

    val text = DisplayText.Literal("warning message")
    repository.postWarning(text)

    val issues = repository.graphIssues.first()
    assertTrue(
      issues.any { it.displayMessage == text && it.severity == ValidationSeverity.WARNING }
    )
  }

  @Test
  fun clearIssues_removesIssues() = testScope.runTest {
    repository.postDebug(DisplayText.Literal("debug"))
    assertTrue(repository.graphIssues.first().isNotEmpty())

    repository.clearIssues()
    assertTrue(repository.graphIssues.first().isEmpty())
  }

  @Test
  fun addEdge_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(ProtoBrushTip.getDefaultInstance()))
    val node2 = repository.addNode(NodeData.Coat())

    repository.addEdge(node1, node2, "tip")

    val graph = repository.graph.first()
    assertTrue(
      graph.edges.any { it.fromNodeId == node1 && it.toNodeId == node2 && it.toPortId == "tip" }
    )
  }

  @Test
  fun deleteEdge_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(ProtoBrushTip.getDefaultInstance()))
    val node2 = repository.addNode(NodeData.Coat())
    repository.addEdge(node1, node2, "tip")

    val edge =
      repository.graph.first().edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }!!

    assertTrue(edge in repository.graph.first().edges)

    repository.deleteEdge(edge)

    val graph = repository.graph.first()
    assertFalse(edge in graph.edges)
  }

  @Test
  fun setEdgeDisabled_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(ProtoBrushTip.getDefaultInstance()))
    val node2 = repository.addNode(NodeData.Coat())
    repository.addEdge(node1, node2, "tip")

    val edge =
      repository.graph.first().edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }!!
    repository.setEdgeDisabled(edge, true)

    val graph = repository.graph.first()
    val updatedEdge = graph.edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }
    assertTrue(updatedEdge?.isDisabled == true)
  }

  @Test
  fun updateNodeData_updatesGraph() = testScope.runTest {
    val nodeData = NodeData.Tip(ProtoBrushTip.getDefaultInstance())
    val nodeId = repository.addNode(nodeData)

    val newData = NodeData.Tip(brushTip { behaviors += ProtoBrushBehavior.getDefaultInstance() })
    repository.updateNodeData(nodeId, newData)

    val graph = repository.graph.first()
    val node = graph.nodes.find { it.id == nodeId }!!
    assertEquals(newData, node.data)
  }

  @Test
  fun setNodeDisabled_updatesGraph() = testScope.runTest {
    val nodeData = NodeData.Tip(ProtoBrushTip.getDefaultInstance())
    val nodeId = repository.addNode(nodeData)

    repository.setNodeDisabled(nodeId, true)

    val graph = repository.graph.first()
    val node = graph.nodes.find { it.id == nodeId }!!
    assertTrue(node.isDisabled)
  }

  @Test
  fun deleteSelectedNodes_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(ProtoBrushTip.getDefaultInstance()))
    val node2 = repository.addNode(NodeData.Coat())

    val initialCount = repository.graph.first().nodes.size

    repository.deleteSelectedNodes(setOf(node1, node2))

    val graph = repository.graph.first()
    assertEquals(initialCount - 2, graph.nodes.size)
    assertFalse(graph.nodes.any { it.id == node1 || it.id == node2 })
  }

  @Test
  fun duplicateSelectedNodes_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(ProtoBrushTip.getDefaultInstance()))

    val initialCount = repository.graph.first().nodes.size

    val idMap = repository.duplicateSelectedNodes(setOf(node1))

    val graph = repository.graph.first()
    assertEquals(initialCount + 1, graph.nodes.size)
    assertTrue(node1 in idMap)
    val duplicatedId = idMap[node1]!!
    assertTrue(graph.nodes.any { it.id == duplicatedId })
  }

  @Test
  fun addNodeBetween_updatesGraph() = testScope.runTest {
    val behavior1 = NodeData.Behavior(ProtoBrushBehavior.Node.getDefaultInstance())
    val behavior2 =
      NodeData.Behavior(
        ProtoBrushBehavior.Node.getDefaultInstance(),
        inputPortIds = listOf("input1"),
      )
    val node1 = repository.addNode(behavior1)
    val node2 = repository.addNode(behavior2)
    repository.addEdge(node1, node2, "input1")

    val edge =
      repository.graph.first().edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }!!
    val newNodeId = repository.addNodeBetween(edge)

    assertNotNull(newNodeId)
    val graph = repository.graph.first()

    val edge1 = graph.edges.find { it.fromNodeId == node1 && it.toNodeId == newNodeId }
    val edge2 = graph.edges.find { it.fromNodeId == newNodeId && it.toNodeId == node2 }
    assertNotNull(edge1)
    assertNotNull(edge2)
    assertFalse(edge in graph.edges)
  }

  @Test
  fun reorderPorts_updatesGraph() = testScope.runTest {
    val familyNode = repository.graph.first().nodes.find { it.data is NodeData.Family }!!

    val coat1 = repository.addNode(NodeData.Coat())
    val coat2 = repository.addNode(NodeData.Coat())

    repository.addEdge(coat1, familyNode.id, "add_coat")
    repository.addEdge(coat2, familyNode.id, "add_coat")

    val updatedFamilyNode = repository.graph.first().nodes.find { it.id == familyNode.id }!!
    val updatedData = updatedFamilyNode.data as NodeData.Family
    val portIds = updatedData.coatPortIds
    assertEquals(3, portIds.size)

    repository.reorderPorts(familyNode.id, 0, 1)

    val reorderedFamilyNode = repository.graph.first().nodes.find { it.id == familyNode.id }!!
    val reorderedData = reorderedFamilyNode.data as NodeData.Family
    assertEquals(portIds[1], reorderedData.coatPortIds[0])
    assertEquals(portIds[0], reorderedData.coatPortIds[1])
  }

  @Test
  fun importBrushFromUri_brushWithStoredTexture_autosavesTextureNameWithoutHash() =
    testScope.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val senderStore = CahierTextureBitmapStore(context)
      val brushFamily =
        BrushFamily(
          paint =
            BrushPaint(
              textureLayers =
                listOf(
                  TilingTexture(
                    clientTextureId = senderStore.builtInTextureId("pencil"),
                    sizeX = 1f,
                    sizeY = 4f,
                  )
                )
            )
        )
      val brushFile = tempFolder.newFile("brush.brushfamily")
      brushFile.outputStream().use { brushFamily.encode(it, senderStore) }

      val imported = repository.importBrushFromUri(Uri.fromFile(brushFile).toString())

      assertTrue(imported)
      val autosaved = fakeDao.getAutoSaveBrush().first()!!
      val autosavedTextureIds = mutableListOf<String>()
      ByteArrayInputStream(autosaved.brushBytes).use {
        val unused =
          BrushFamily.decode(
            it,
            maxVersion = Version.DEVELOPMENT,
            getClientTextureId =
              BrushFamilyDecodeCallback { id, _ ->
                autosavedTextureIds.add(id)
                id
              },
          )
      }
      assertEquals(listOf("pencil"), autosavedTextureIds)
    }

  @Test
  fun importBrushFromUri_bitmaplessTextureMatchingSeveralStoredTextures_postsAmbiguityWarning() =
    testScope.runTest {
      textureStore.loadTexture(
        "pencil",
        Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) },
      )
      val brushFamily =
        BrushFamily(
          paint =
            BrushPaint(
              textureLayers =
                listOf(TilingTexture(clientTextureId = "pencil", sizeX = 1f, sizeY = 4f))
            )
        )
      val brushFile = tempFolder.newFile("brush.brushfamily")
      // Encoding without a texture store writes the texture reference without a bitmap.
      brushFile.outputStream().use { brushFamily.encode(it) }

      val imported = repository.importBrushFromUri(Uri.fromFile(brushFile).toString())

      assertTrue(imported)
      val expectedMessage =
        DisplayText.Resource(
          R.string.bg_warn_ambiguous_texture_resolved,
          listOf(
            "pencil",
            TextureIds.displayName(
              textureStore.builtInTextureId("pencil"),
              textureStore.getAllIds(),
            ),
          ),
        )
      val warnings =
        repository.graphIssues.value.filter { it.severity == ValidationSeverity.WARNING }
      assertEquals(listOf(expectedMessage), warnings.map { it.displayMessage })
    }

  @Test
  fun copyTextureAs_textureUsedByLayers_storesCopyAndMakesEveryLayerUseIt() = testScope.runTest {
    val pencilId = textureStore.builtInTextureId("pencil")
    repository.loadBrushFamily(
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(
                TilingTexture(clientTextureId = pencilId, sizeX = 1f, sizeY = 4f),
                TilingTexture(clientTextureId = pencilId, sizeX = 2f, sizeY = 4f),
              )
          )
      )
    )

    val copyId = repository.copyTextureAs(pencilId, "my-pencil")

    assertEquals("my-pencil", TextureIds.withoutHash(copyId))
    assertTrue(textureStore[copyId]!!.sameAs(textureStore[pencilId]!!))
    assertEquals(
      listOf(copyId, copyId),
      repository.graph.value.nodes.mapNotNull {
        (it.data as? NodeData.TextureLayer)?.layer?.clientTextureId
      },
    )
  }

  @Test
  fun copyTextureAs_oneOfTwoSameNamedTextures_clearsTextureNameConflict() = testScope.runTest {
    val builtInPencilId = textureStore.builtInTextureId("pencil")
    val otherPencilId =
      textureStore.loadTexture(
        "pencil",
        Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) },
      )
    repository.loadBrushFamily(
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(
                TilingTexture(clientTextureId = builtInPencilId, sizeX = 1f, sizeY = 4f),
                TilingTexture(clientTextureId = otherPencilId, sizeX = 1f, sizeY = 4f),
              )
          )
      )
    )
    val conflictMessage =
      DisplayText.Resource(R.string.bg_err_texture_name_conflict, listOf("pencil"))
    assertTrue(repository.graphIssues.value.any { it.displayMessage == conflictMessage })

    val copyId = repository.copyTextureAs(otherPencilId, "my-pencil")

    assertFalse(repository.graphIssues.value.any { it.displayMessage == conflictMessage })
    assertEquals(
      listOf(builtInPencilId, copyId),
      BrushFamilyConverter.convertIntoProto(repository.graph.value)
        .getCoats(0)
        .getPaintPreferences(0)
        .textureLayersList
        .map { it.clientTextureId },
    )
  }

  @Test
  fun copyTextureAs_layerUsesAnotherTexture_leavesLayerUnchanged() = testScope.runTest {
    val pencilId = textureStore.builtInTextureId("pencil")
    val heartId = textureStore.builtInTextureId("emoji-heart")
    repository.loadBrushFamily(
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers = listOf(TilingTexture(clientTextureId = heartId, sizeX = 1f, sizeY = 4f))
          )
      )
    )

    repository.copyTextureAs(pencilId, "my-pencil")

    assertEquals(
      listOf(heartId),
      repository.graph.value.nodes.mapNotNull {
        (it.data as? NodeData.TextureLayer)?.layer?.clientTextureId
      },
    )
  }
}
