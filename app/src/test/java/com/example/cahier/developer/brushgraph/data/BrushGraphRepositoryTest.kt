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

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction.HueOffset
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.test.core.app.ApplicationProvider
import com.example.cahier.R
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.FakeDraftBrushDao
import com.example.cahier.core.data.TextureIds
import com.example.cahier.developer.brushdesigner.data.FakeCustomBrushDao
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class BrushGraphRepositoryTest {

  private val testDispatcher = StandardTestDispatcher()
  private val testScope = TestScope(testDispatcher)

  private lateinit var textureStore: CahierTextureBitmapStore
  private lateinit var repository: DefaultBrushGraphRepository
  private lateinit var repoScope: CoroutineScope

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    val context = ApplicationProvider.getApplicationContext<Context>()
    textureStore = CahierTextureBitmapStore(context)
    repoScope = CoroutineScope(testDispatcher + Job())
    repository =
      DefaultBrushGraphRepository(
        FakeDraftBrushDao(),
        FakeCustomBrushDao(),
        textureStore,
        repoScope,
        context,
        ioDispatcher = testDispatcher,
      )
  }

  @After
  fun tearDown() {
    repoScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun initialState_isDefaultGraph() = testScope.runTest {
    val graph = repository.graph.first()
    assertThat(graph).isNotNull()
    assertThat(graph.nodes.any { it.data is NodeData.Family }).isTrue()
  }

  @Test
  fun addNode_updatesGraph() = testScope.runTest {
    val initialNodeCount = repository.graph.first().nodes.size

    val nodeData = NodeData.Tip(BrushTip())
    val nodeId = repository.addNode(nodeData)

    val updatedGraph = repository.graph.first()
    assertThat(updatedGraph.nodes).hasSize(initialNodeCount + 1)
    assertThat(updatedGraph.nodes.map { it.id }).contains(nodeId)
  }

  @Test
  fun deleteNode_updatesGraph() = testScope.runTest {
    val initialNodeCount = repository.graph.first().nodes.size

    val nodeData = NodeData.Tip(BrushTip())
    val nodeId = repository.addNode(nodeData)

    val graphAfterAdd = repository.graph.first()
    assertThat(graphAfterAdd.nodes).hasSize(initialNodeCount + 1)
    assertThat(graphAfterAdd.nodes.map { it.id }).contains(nodeId)

    repository.deleteNode(nodeId)

    val graphAfterDelete = repository.graph.first()
    assertThat(graphAfterDelete.nodes).hasSize(initialNodeCount)
    assertThat(graphAfterDelete.nodes.map { it.id }).doesNotContain(nodeId)
  }

  @Test
  fun validate_detectsWarnings() = testScope.runTest {
    val behaviorNode =
      NodeData.Behavior(
        node = BehaviorNodeDefaults.defaultBehaviorNode(BinaryOpNode::class),
        inputPortIds = listOf("input1", "input2"),
      )
    repository.addNode(behaviorNode)

    // Orphaned nodes result in warnings, not errors, so the graph is still technically valid.
    assertThat(repository.validate()).isTrue()

    val issues = repository.graphIssues.first()
    assertThat(issues.map { it.severity }).contains(ValidationSeverity.WARNING)
  }

  @Test
  fun validate_detectsErrors() = testScope.runTest {
    val coatId = repository.graph.first().nodes.find { it.data is NodeData.Coat }
    repository.deleteNode(assertNotNull(coatId?.id))

    // No coat on the family is an error
    assertThat(repository.validate()).isFalse()

    val issues = repository.graphIssues.first()
    assertThat(issues.map { it.severity }).contains(ValidationSeverity.ERROR)
  }

  @Test
  fun setGraph_updatesGraph() = testScope.runTest {
    val newGraph = BrushGraph(nodes = listOf(GraphNode(id = "node1", data = NodeData.Family())))
    repository.setGraph(newGraph)
    assertThat(repository.graph.first()).isEqualTo(newGraph)
  }

  @Test
  fun postDebug_addsIssue() = testScope.runTest {
    assertThat(repository.graphIssues.first()).isEmpty()

    val text = DisplayText.Literal("debug message")
    repository.postDebug(text)

    val issues = repository.graphIssues.first()
    assertThat(issues.any { it.displayMessage == text && it.severity == ValidationSeverity.DEBUG })
      .isTrue()
  }

  @Test
  fun clearIssues_removesIssues() = testScope.runTest {
    repository.postDebug(DisplayText.Literal("debug"))
    assertThat(repository.graphIssues.first()).isNotEmpty()

    repository.clearIssues()
    assertThat(repository.graphIssues.first()).isEmpty()
  }

  @Test
  fun addEdge_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(BrushTip()))
    val node2 = repository.addNode(NodeData.Coat())

    repository.addEdge(node1, node2, "tip")

    val graph = repository.graph.first()
    assertThat(
        graph.edges.any { it.fromNodeId == node1 && it.toNodeId == node2 && it.toPortId == "tip" }
      )
      .isTrue()
  }

  @Test
  fun deleteEdge_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(BrushTip()))
    val node2 = repository.addNode(NodeData.Coat())
    repository.addEdge(node1, node2, "tip")

    val edge =
      assertNotNull(
        repository.graph.first().edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }
      )

    assertThat(repository.graph.first().edges).contains(edge)

    repository.deleteEdge(edge)

    val graph = repository.graph.first()
    assertThat(graph.edges).doesNotContain(edge)
  }

  @Test
  fun setEdgeDisabled_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(BrushTip()))
    val node2 = repository.addNode(NodeData.Coat())
    repository.addEdge(node1, node2, "tip")

    val edge =
      assertNotNull(
        repository.graph.first().edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }
      )
    repository.setEdgeDisabled(edge, true)

    val graph = repository.graph.first()
    val updatedEdge = graph.edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }
    assertThat(updatedEdge?.isDisabled).isTrue()
  }

  @Test
  fun updateNodeData_updatesGraph() = testScope.runTest {
    val nodeData = NodeData.Tip(BrushTip())
    val nodeId = repository.addNode(nodeData)

    val newData = NodeData.Tip(BrushTip(scaleX = 0.5f))
    repository.updateNodeData(nodeId, newData)

    val graph = repository.graph.first()
    val node = assertNotNull(graph.nodes.find { it.id == nodeId })
    assertThat(node.data).isEqualTo(newData)
  }

  @Test
  fun setNodeDisabled_updatesGraph() = testScope.runTest {
    val nodeData = NodeData.Tip(BrushTip())
    val nodeId = repository.addNode(nodeData)

    repository.setNodeDisabled(nodeId, true)

    val graph = repository.graph.first()
    val node = assertNotNull(graph.nodes.find { it.id == nodeId })
    assertThat(node.isDisabled).isTrue()
  }

  @Test
  fun deleteSelectedNodes_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(BrushTip()))
    val node2 = repository.addNode(NodeData.Coat())

    val initialCount = repository.graph.first().nodes.size

    repository.deleteSelectedNodes(setOf(node1, node2))

    val graph = repository.graph.first()
    assertThat(graph.nodes).hasSize(initialCount - 2)
    assertThat(graph.nodes.map { it.id }).containsNoneOf(node1, node2)
  }

  @Test
  fun duplicateSelectedNodes_updatesGraph() = testScope.runTest {
    val node1 = repository.addNode(NodeData.Tip(BrushTip()))

    val initialCount = repository.graph.first().nodes.size

    val idMap = repository.duplicateSelectedNodes(setOf(node1))

    val graph = repository.graph.first()
    assertThat(graph.nodes).hasSize(initialCount + 1)
    assertThat(idMap).containsKey(node1)
    val duplicatedId = assertNotNull(idMap[node1])
    assertThat(graph.nodes.map { it.id }).contains(duplicatedId)
  }

  @Test
  fun addNodeBetween_updatesGraph() = testScope.runTest {
    val behavior1 = NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(SourceNode::class))
    val behavior2 =
      NodeData.Behavior(
        BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class),
        inputPortIds = listOf("input1"),
      )
    val node1 = repository.addNode(behavior1)
    val node2 = repository.addNode(behavior2)
    repository.addEdge(node1, node2, "input1")

    val edge =
      assertNotNull(
        repository.graph.first().edges.find { it.fromNodeId == node1 && it.toNodeId == node2 }
      )
    val newNodeId = repository.addNodeBetween(edge)

    assertThat(newNodeId).isNotNull()
    val graph = repository.graph.first()

    val edge1 = graph.edges.find { it.fromNodeId == node1 && it.toNodeId == newNodeId }
    val edge2 = graph.edges.find { it.fromNodeId == newNodeId && it.toNodeId == node2 }
    assertThat(edge1).isNotNull()
    assertThat(edge2).isNotNull()
    assertThat(graph.edges).doesNotContain(edge)
  }

  @Test
  fun reorderPorts_updatesGraph() = testScope.runTest {
    val familyNode =
      assertNotNull(repository.graph.first().nodes.find { it.data is NodeData.Family })

    val coat1 = repository.addNode(NodeData.Coat())
    val coat2 = repository.addNode(NodeData.Coat())

    repository.addEdge(coat1, familyNode.id, "add_coat")
    repository.addEdge(coat2, familyNode.id, "add_coat")

    val updatedFamilyNode =
      assertNotNull(repository.graph.first().nodes.find { it.id == familyNode.id })
    val updatedData = updatedFamilyNode.data as NodeData.Family
    val portIds = updatedData.coatPortIds
    assertThat(portIds).hasSize(3)

    repository.reorderPorts(familyNode.id, 0, 1)

    val reorderedFamilyNode =
      assertNotNull(repository.graph.first().nodes.find { it.id == familyNode.id })
    val reorderedData = reorderedFamilyNode.data as NodeData.Family
    assertThat(reorderedData.coatPortIds[0]).isEqualTo(portIds[1])
    assertThat(reorderedData.coatPortIds[1]).isEqualTo(portIds[0])
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun setTargetVersion_updatesGraphAndValidates() = testScope.runTest {
    val paintNode = assertNotNull(repository.graph.first().nodes.find { it.data is NodeData.Paint })
    val hueOffsetId = repository.addNode(NodeData.ColorFunction(HueOffset(30f)))
    repository.addEdge(hueOffsetId, paintNode.id, "add_color")

    assertThat(repository.graph.first().targetVersion).isEqualTo(Version.DEVELOPMENT)
    assertThat(repository.validate()).isTrue()

    repository.setTargetVersion(Version.V1)
    assertThat(repository.graph.first().targetVersion).isEqualTo(Version.V1)
    assertThat(
        repository.graphIssues.first().any {
          it.nodeId == hueOffsetId && it.severity == ValidationSeverity.ERROR
        }
      )
      .isTrue()

    repository.setTargetVersion(Version.V2)
    assertThat(repository.graph.first().targetVersion).isEqualTo(Version.V2)
    assertThat(
        repository.graphIssues.first().any {
          it.nodeId == hueOffsetId && it.severity == ValidationSeverity.ERROR
        }
      )
      .isFalse()
  }

  @Test
  fun reorganize_preservesTargetVersion() = testScope.runTest {
    repository.setTargetVersion(Version.V1)
    assertThat(repository.reorganize()).isNotNull()
    assertThat(repository.graph.first().targetVersion).isEqualTo(Version.V1)
  }

  @Test
  fun loadBrushFamily_layerUsesTextureThatIsNotStored_reportsWarningOnLayer() = testScope.runTest {
    repository.loadBrushFamily(
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(TilingTexture(clientTextureId = "unknown-texture", sizeX = 1f, sizeY = 4f))
          )
      )
    )

    val layerNodeId = repository.graph.value.nodes.single { it.data is NodeData.TextureLayer }.id
    val expectedWarning =
      GraphValidationException(
        displayMessage =
          DisplayText.Resource(R.string.bg_warn_texture_not_loaded, listOf("unknown-texture")),
        nodeId = layerNodeId,
        severity = ValidationSeverity.WARNING,
      )
    assertThat(repository.graphIssues.value).contains(expectedWarning)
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

    val copyId = assertNotNull(repository.copyTextureAs(pencilId, "my-pencil"))

    assertThat(TextureIds.withoutHash(copyId)).isEqualTo("my-pencil")
    assertThat(assertNotNull(textureStore[copyId]).sameAs(assertNotNull(textureStore[pencilId])))
      .isTrue()
    assertThat(
        repository.graph.value.nodes.mapNotNull {
          (it.data as? NodeData.TextureLayer)?.layer?.clientTextureId
        }
      )
      .isEqualTo(listOf(copyId, copyId))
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
      DisplayText.Resource(
        R.string.bg_err_texture_name_conflict,
        listOf("pencil", DisplayText.Resource(R.string.bg_copy_texture_as)),
      )
    assertThat(repository.graphIssues.value.map { it.displayMessage }).contains(conflictMessage)

    val copyId = repository.copyTextureAs(otherPencilId, "my-pencil")

    assertThat(repository.graphIssues.value.map { it.displayMessage })
      .doesNotContain(conflictMessage)
    assertThat(
        BrushFamilyConverter.convert(repository.graph.value)
          .coats[0]
          .paintPreferences[0]
          .textureLayers
          .map { it.clientTextureId }
      )
      .isEqualTo(listOf(builtInPencilId, copyId))
  }

  @Test
  fun copyTextureAs_oneOfTwoSameNamedTextures_encodedBrushKeepsBothTextures() = testScope.runTest {
    val magenta =
      Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
    val builtInPencilId = textureStore.builtInTextureId("pencil")
    val otherPencilId = textureStore.loadTexture("pencil", magenta)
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

    repository.copyTextureAs(otherPencilId, "my-pencil")

    val encoded =
      ByteArrayOutputStream()
        .also { BrushFamilyConverter.convert(repository.graph.value).encode(it, textureStore) }
        .toByteArray()
    val receiverStore =
      CahierTextureBitmapStore(ApplicationProvider.getApplicationContext<Context>())
    val decoded =
      ByteArrayInputStream(encoded).use {
        BrushFamily.decode(it, Version.DEVELOPMENT, receiverStore.decodeCallback)
      }
    val decodedTextureIds =
      decoded.coats[0].paintPreferences[0].textureLayers.map { it.clientTextureId }
    assertThat(decodedTextureIds.map(TextureIds::withoutHash))
      .isEqualTo(listOf("pencil", "my-pencil"))
    assertThat(
        assertNotNull(receiverStore[decodedTextureIds[0]])
          .sameAs(assertNotNull(textureStore[builtInPencilId]))
      )
      .isTrue()
    assertThat(assertNotNull(receiverStore[decodedTextureIds[1]]).sameAs(magenta)).isTrue()
  }

  @Test
  fun copyTextureAs_disabledLayerUsesTexture_makesLayerUseCopy() = testScope.runTest {
    val pencilId = textureStore.builtInTextureId("pencil")
    repository.loadBrushFamily(
      BrushFamily(
        paint =
          BrushPaint(
            textureLayers =
              listOf(TilingTexture(clientTextureId = pencilId, sizeX = 1f, sizeY = 4f))
          )
      )
    )
    val layerNodeId = repository.graph.value.nodes.single { it.data is NodeData.TextureLayer }.id
    repository.setNodeDisabled(layerNodeId, true)

    val copyId = repository.copyTextureAs(pencilId, "my-pencil")

    val layerNode = repository.graph.value.nodes.single { it.id == layerNodeId }
    assertThat(assertIs<NodeData.TextureLayer>(layerNode.data).layer.clientTextureId)
      .isEqualTo(copyId)
  }

  @Test
  fun copyTextureAs_unconnectedLayerUsesTexture_makesLayerUseCopy() = testScope.runTest {
    val pencilId = textureStore.builtInTextureId("pencil")
    val layerNodeId =
      repository.addNode(
        NodeData.TextureLayer(TilingTexture(clientTextureId = pencilId, sizeX = 1f, sizeY = 4f))
      )

    val copyId = repository.copyTextureAs(pencilId, "my-pencil")

    val layerNode = repository.graph.value.nodes.single { it.id == layerNodeId }
    assertThat(assertIs<NodeData.TextureLayer>(layerNode.data).layer.clientTextureId)
      .isEqualTo(copyId)
  }

  @Test
  fun copyTextureAs_sameTextureAlreadyStoredUnderNewName_returnsExistingIdAndAddsNoTexture() =
    testScope.runTest {
      val pencilId = textureStore.builtInTextureId("pencil")
      val existingId = textureStore.loadTexture("my-pencil", assertNotNull(textureStore[pencilId]))
      val textureIdsBefore = textureStore.getAllIds()

      val copyId = repository.copyTextureAs(pencilId, "my-pencil")

      assertThat(copyId).isEqualTo(existingId)
      assertThat(textureStore.getAllIds()).isEqualTo(textureIdsBefore)
    }

  @Test
  fun copyTextureAs_newNameIsCurrentName_returnsSameIdAndAddsNoTexture() = testScope.runTest {
    val pencilId = textureStore.builtInTextureId("pencil")
    val textureIdsBefore = textureStore.getAllIds()

    val copyId = repository.copyTextureAs(pencilId, "pencil")

    assertThat(copyId).isEqualTo(pencilId)
    assertThat(textureStore.getAllIds()).isEqualTo(textureIdsBefore)
  }

  @Test
  fun copyTextureAs_newNameContainsReservedMarker_returnsNull() = testScope.runTest {
    val pencilId = textureStore.builtInTextureId("pencil")

    assertThat(repository.copyTextureAs(pencilId, "my-pencil__CAHIER_TUID__0123456789abcdef"))
      .isNull()
  }

  @Test
  fun copyTextureAs_noTextureWithThatId_returnsNull() = testScope.runTest {
    assertThat(repository.copyTextureAs("unknown__CAHIER_TUID__0123456789abcdef", "my-pencil"))
      .isNull()
  }

  @Test
  fun copyTextureAs_blankNewName_returnsNull() = testScope.runTest {
    val pencilId = textureStore.builtInTextureId("pencil")

    assertThat(repository.copyTextureAs(pencilId, " ")).isNull()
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

    assertThat(
        repository.graph.value.nodes.mapNotNull {
          (it.data as? NodeData.TextureLayer)?.layer?.clientTextureId
        }
      )
      .isEqualTo(listOf(heartId))
  }

  @Test
  fun importBrushFromUri_contentUri_sanitizesAndCapsDisplayNameWithoutExtension() =
    testScope.runTest {
      val sanitizedUri = Uri.parse("content://com.example.external.provider/1")
      registerProvider(sanitizedUri) {
        MatrixCursor(arrayOf("ignored", OpenableColumns.DISPLAY_NAME)).apply {
          addRow(listOf("x", "../../my.cool\u202E\nbrush.brushfamily"))
        }
      }
      assertThat(repository.importBrushFromUri(sanitizedUri.toString())).isTrue()
      assertThat(repository.graph.first().brushName).isEqualTo("my.coolbrush")

      val oversizedUri = Uri.parse("content://com.example.external.long/1")
      registerProvider(oversizedUri) {
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
          addRow(listOf("a".repeat(500) + ".brushfamily"))
        }
      }
      assertThat(repository.importBrushFromUri(oversizedUri.toString())).isTrue()
      assertThat(repository.graph.first().brushName).hasLength(100)
    }

  @Test
  fun importBrushFromUri_contentUriFromOwnPackage_doesNotQueryDisplayName() = testScope.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var queried = false
    val uri = Uri.parse("content://${context.packageName}.internal/1")
    registerProvider(uri, packageName = context.packageName) {
      queried = true
      MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
        addRow(listOf("Secret.brushfamily"))
      }
    }

    val result = repository.importBrushFromUri(uri.toString())

    assertThat(result).isTrue()
    assertThat(queried).isFalse()
    assertThat(repository.graph.first().brushName).isEmpty()
  }

  @Test
  fun importBrushFromUri_contentUriQueryThrows_importsWithEmptyName() = testScope.runTest {
    val uri = Uri.parse("content://com.example.external.throwing/1")
    registerProvider(uri) { throw SecurityException("denied") }

    val result = repository.importBrushFromUri(uri.toString())

    assertThat(result).isTrue()
    assertThat(repository.graph.first().brushName).isEmpty()
  }

  private fun registerProvider(
    uri: Uri,
    packageName: String = "com.example.external",
    cursorFactory: () -> Cursor?,
  ) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val authority = assertNotNull(uri.authority)
    val bytes = ByteArrayOutputStream().also { StockBrushes.marker().encode(it, textureStore) }
    val providerInfo =
      ProviderInfo().apply {
        this.authority = authority
        this.packageName = packageName
        this.name = TestBrushContentProvider::class.java.name
      }
    shadowOf(context.packageManager).addOrUpdateProvider(providerInfo)
    shadowOf(context.contentResolver)
      .registerInputStream(uri, ByteArrayInputStream(bytes.toByteArray()))
    ShadowContentResolver.registerProviderInternal(
      authority,
      TestBrushContentProvider(cursorFactory),
    )
  }

  private class TestBrushContentProvider(private val cursorFactory: () -> Cursor? = { null }) :
    ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
    ): Cursor? = cursorFactory()

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
      uri: Uri,
      values: ContentValues?,
      selection: String?,
      selectionArgs: Array<out String>?,
    ): Int = 0
  }
}
