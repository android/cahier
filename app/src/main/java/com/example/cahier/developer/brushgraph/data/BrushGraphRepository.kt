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

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushFamily.InputModel.SlidingWindowModel
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import com.example.cahier.R
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrushDao
import com.example.cahier.core.data.CustomBrushEntity
import com.example.cahier.core.data.DraftBrushDao
import com.example.cahier.core.data.DraftBrushEntity
import com.example.cahier.core.data.TextureIds
import com.example.cahier.core.di.ApplicationScope
import com.example.cahier.core.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface BrushGraphRepository {
  val graph: StateFlow<BrushGraph>
  val graphIssues: StateFlow<List<GraphValidationException>>

  fun setGraph(newGraph: BrushGraph)

  fun setTargetVersion(version: Version)

  fun getBrushFamily(): BrushFamily?

  fun reorganize(): BrushFamily?

  fun postDebug(displayText: DisplayText)

  fun validate(): Boolean

  fun clearIssues()

  /**
   * Loads the draft into the graph. The draft is the brush that was in the editor last. It has the
   * ID and the name of that brush. Returns false if there is no draft or it cannot be loaded. The
   * editor then keeps the brush that it has, and the draft stays as it is.
   */
  suspend fun loadDraft(): Boolean

  /**
   * Replaces the brush in the editor with the brush in the file at [uriString]. That brush was
   * never saved, so it gets a new ID. Its name is the name of the file without the extension.
   * Returns false if that fails.
   */
  suspend fun importBrushFromUri(uriString: String): Boolean

  /**
   * Opens [family] in the editor. Saves it as the draft and loads it into the graph. Returns false
   * if that fails.
   *
   * @param id The ID of the brush. Pass the ID of a user brush to edit that user brush: saving the
   *   brush then replaces it. Leave it out for a brush that was never saved.
   * @param name The name of the brush. Leave it out for a brush that was never saved.
   */
  suspend fun openBrush(
    family: BrushFamily,
    id: String = UUID.randomUUID().toString(),
    name: String = "",
  ): Boolean

  /** Loads [family] into the graph. The brush in the editor keeps its ID and its name. */
  fun loadBrushFamily(family: BrushFamily): Boolean

  /**
   * Saves the brush in the editor as a user brush, and gives it the name [name]. The user brush has
   * the ID of the brush in the editor. It replaces the user brush with that ID, if any. Returns
   * false if the brush cannot be saved, for example because the graph has an error.
   */
  suspend fun saveBrush(name: String): Boolean

  /**
   * Saves the brush in the editor as a new user brush with the name [name]. From then on the editor
   * edits that new brush. The user brush that was in the editor keeps what was last saved to it.
   * Returns false if the brush cannot be saved, for example because the graph has an error.
   */
  suspend fun saveBrushAs(name: String): Boolean

  fun createDefaultGraph(): BrushGraph

  fun addNode(data: NodeData): String

  fun updateNodeData(nodeId: String, newData: NodeData)

  /**
   * Stores the texture [textureId] under the name [newName] too, and makes every Texture Layer node
   * that uses [textureId] use that copy instead, including disabled and unconnected nodes. Returns
   * the ID of the copy, or null if no texture is stored under [textureId] or [newName] is not a
   * name that [TextureIds.nameFromUserInput] returns.
   *
   * If the same texture is already stored under [newName], that texture is used as the copy.
   */
  fun copyTextureAs(textureId: String, newName: String): String?

  fun setNodeDisabled(nodeId: String, isDisabled: Boolean)

  fun deleteNode(nodeId: String): Set<String>

  fun deleteSelectedNodes(selectedNodeIds: Set<String>): Set<String>

  fun duplicateSelectedNodes(selectedNodeIds: Set<String>): Map<String, String>

  fun addEdge(fromNodeId: String, toNodeId: String, initialToPortId: String)

  fun setEdgeDisabled(edge: GraphEdge, isDisabled: Boolean): GraphEdge

  fun deleteEdge(edge: GraphEdge): Set<String>

  fun addNodeBetween(edge: GraphEdge): String?

  fun reorderPorts(nodeId: String, fromIndex: Int, toIndex: Int)
}

@Singleton
@OptIn(FlowPreview::class)
class DefaultBrushGraphRepository
@Inject
constructor(
  private val draftBrushDao: DraftBrushDao,
  private val customBrushDao: CustomBrushDao,
  val textureStore: CahierTextureBitmapStore,
  @ApplicationScope private val scope: CoroutineScope,
  @ApplicationContext private val context: Context,
  @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BrushGraphRepository {

  private val _graph = MutableStateFlow(createDefaultGraph())
  override val graph: StateFlow<BrushGraph> = _graph.asStateFlow()

  /**
   * Held while the draft is read, saved or replaced. Without it, a save of the graph that is under
   * way could write the old brush over a draft that has just replaced it.
   */
  private val draftMutex = Mutex()

  /**
   * The ID of the draft that holds the brush in the editor. It is the ID of that brush: the brush
   * is saved as the user brush with this ID. It changes when another brush replaces the brush in
   * the editor. Only read and written while [draftMutex] is held.
   */
  private var draftId = UUID.randomUUID().toString()

  /**
   * The latest `last_selected` timestamp assigned by this repository. Kept strictly increasing
   * while [draftMutex] is held so rapid opens or clock adjustments cannot tie or invert order.
   */
  private var lastSelectedMillis = 0L

  init {
    scope.launch {
      combine(graph, textureStore.generation) { g: BrushGraph, _: Int -> g }
        .drop(1)
        .debounce(1000)
        .collect { graph ->
          try {
            val family = BrushFamilyConverter.convert(graph)
            val baos = ByteArrayOutputStream()
            family.encode(baos, textureStore)
            draftMutex.withLock {
              // If the graph changed while it was encoded, these bytes are out of date and may even
              // be of another brush. The graph is saved again a moment after that change.
              if (graph == _graph.value) {
                draftBrushDao.saveDraft(draftOf(draftId, graph.brushName, baos.toByteArray()))
              }
            }
          } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("DefaultBrushGraphRepository", "Failed to auto-save brush", e)
          }
        }
    }
  }

  private var _lastValidBrushFamily: BrushFamily? = null
  private val _graphIssues = MutableStateFlow<List<GraphValidationException>>(emptyList())
  override val graphIssues: StateFlow<List<GraphValidationException>> = _graphIssues.asStateFlow()

  override fun setGraph(newGraph: BrushGraph) {
    _graph.update { newGraph }
  }

  override fun setTargetVersion(version: Version) {
    _graph.update { it.copy(targetVersion = version) }
    validate()
  }

  override fun postDebug(displayText: DisplayText) {
    val newIssue =
      GraphValidationException(displayMessage = displayText, severity = ValidationSeverity.DEBUG)
    _graphIssues.update {
      (it + newIssue).distinctBy { issue ->
        Triple(issue.displayMessage, issue.nodeId, issue.severity)
      }
    }
  }

  override fun validate(): Boolean {
    val issues =
      GraphValidator.validateAll(_graph.value) { textureStore[it] != null }.toMutableList()

    val errorNodeIds =
      issues.filter { it.severity == ValidationSeverity.ERROR }.mapNotNull { it.nodeId }.toSet()
    val warningNodeIds =
      issues.filter { it.severity == ValidationSeverity.WARNING }.mapNotNull { it.nodeId }.toSet()

    _graph.update { currentGraph ->
      currentGraph.copy(
        nodes =
          currentGraph.nodes.map {
            it.copy(
              hasError = it.id in errorNodeIds,
              hasWarning = it.id in warningNodeIds && it.id !in errorNodeIds,
            )
          }
      )
    }

    _graphIssues.update { issues }
    return issues.none { it.severity == ValidationSeverity.ERROR }
  }

  override fun clearIssues() {
    _graphIssues.value = emptyList()
  }

  override suspend fun loadDraft(): Boolean =
    withContext(ioDispatcher) {
      draftMutex.withLock {
        val draft = draftBrushDao.getLastSelectedDraft() ?: return@withLock false
        lastSelectedMillis = maxOf(lastSelectedMillis, draft.lastSelectedMillis)
        val isLoaded =
          try {
            val family =
              BrushFamily.decode(
                ByteArrayInputStream(draft.brushBytes),
                maxVersion = Version.DEVELOPMENT,
                getClientTextureId = textureStore.decodeCallback,
              )
            loadBrush(family, draft.name)
          } catch (e: Exception) {
            Log.e("DefaultBrushGraphRepository", "Failed to decode the draft", e)
            false
          }
        // The editor takes the ID of the draft only if it has the brush of the draft. The ID is
        // also the ID of a user brush. With it, saving the brush that the editor has instead would
        // replace that user brush.
        if (isLoaded) {
          draftId = draft.id
        }
        isLoaded
      }
    }

  override suspend fun importBrushFromUri(uriString: String): Boolean {
    return withContext(ioDispatcher) {
      try {
        val uri = uriString.toUri()
        val inputStream = context.contentResolver.openInputStream(uri)
        val maxBytes = 10 * 1024 * 1024 // 10 MB limit
        val bytes =
          inputStream?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var totalRead = 0
            var exceeded = false
            while (true) {
              val bytesRead = input.read(buffer)
              if (bytesRead == -1) break
              totalRead += bytesRead
              if (totalRead > maxBytes) {
                exceeded = true
                break
              }
              output.write(buffer, 0, bytesRead)
            }
            if (exceeded) null else output.toByteArray()
          } ?: return@withContext false

        val bais = ByteArrayInputStream(bytes)
        val family =
          try {
            BrushFamily.decode(
              bais,
              maxVersion = Version.DEVELOPMENT,
              getClientTextureId = textureStore.decodeCallback,
            )
          } catch (e: Exception) {
            Log.e(
              "DefaultBrushGraphRepository",
              "Invalid BrushFamily file format from URI: $uriString",
              e,
            )
            return@withContext false
          }

        replaceDraft(family, bytes, UUID.randomUUID().toString(), fileNameWithoutExtension(uri))
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.e("DefaultBrushGraphRepository", "Failed to import brush from URI: $uriString", e)
        false
      }
    }
  }

  /**
   * Returns a sanitized name for the file at [uri] without its extension. Returns an empty string
   * if the name is not known.
   */
  private fun fileNameWithoutExtension(uri: Uri): String {
    val fileName =
      when (uri.scheme) {
        ContentResolver.SCHEME_CONTENT -> queryDisplayName(uri)
        ContentResolver.SCHEME_FILE -> uri.lastPathSegment
        else -> null
      }
    val leaf = fileName?.substringAfterLast('/')?.substringAfterLast('\\') ?: return ""
    return leaf
      .substringBeforeLast('.')
      .filter { !it.isISOControl() && Character.getType(it) != Character.FORMAT.toInt() }
      .trim()
      .take(MAX_IMPORTED_BRUSH_NAME_LENGTH)
  }

  /** Returns the name that the provider of the `content:` URI [uri] shows for it, if any. */
  private fun queryDisplayName(uri: Uri): String? {
    return try {
      val cursor =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      cursor?.use {
        if (!it.moveToFirst()) return@use null
        val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0) it.getString(index) else null
      }
    } catch (e: Exception) {
      // Catches any exception on purpose. A brush can be imported without the name of its file.
      Log.w("DefaultBrushGraphRepository", "Failed to get the name of the imported file", e)
      null
    }
  }

  override suspend fun openBrush(family: BrushFamily, id: String, name: String): Boolean =
    withContext(ioDispatcher) {
      try {
        val baos = ByteArrayOutputStream()
        family.encode(baos, textureStore)
        replaceDraft(family, baos.toByteArray(), id, name)
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.e("DefaultBrushGraphRepository", "Failed to open the brush in the editor", e)
        false
      }
    }

  /**
   * Replaces the brush in the editor with [family], whose encoded form is [brushBytes]. Makes it
   * the only draft, with the ID [id] and the name [name], and loads it into the graph. Returns
   * false if the brush cannot be loaded.
   */
  private suspend fun replaceDraft(
    family: BrushFamily,
    brushBytes: ByteArray,
    id: String,
    name: String,
  ): Boolean = draftMutex.withLock {
    val newGraph = convertToGraph(family, name) ?: return@withLock false
    for (existing in draftBrushDao.getDrafts()) {
      draftBrushDao.deleteDraft(existing.id)
    }
    draftBrushDao.saveDraft(draftOf(id, name, brushBytes))
    draftId = id
    applyLoadedBrush(newGraph, family)
    true
  }

  /**
   * Returns a draft with [id] and [name] that holds [brushBytes] and was shown in the editor just
   * now.
   */
  private fun draftOf(id: String, name: String, brushBytes: ByteArray) =
    DraftBrushEntity(
      id = id,
      name = name,
      brushBytes = brushBytes,
      position = 0,
      lastSelectedMillis = nextLastSelectedMillis(),
    )

  /** Returns a strictly increasing timestamp for `last_selected`. Call only under [draftMutex]. */
  private fun nextLastSelectedMillis(): Long {
    val next = maxOf(System.currentTimeMillis(), lastSelectedMillis + 1)
    lastSelectedMillis = next
    return next
  }

  override suspend fun saveBrush(name: String): Boolean = saveUserBrush(name, isNewBrush = false)

  override suspend fun saveBrushAs(name: String): Boolean = saveUserBrush(name, isNewBrush = true)

  /**
   * Saves the brush in the editor as a user brush, and gives it the name [name]. If [isNewBrush] is
   * true, the brush in the editor first gets a new ID, so that a user brush is added. Otherwise the
   * user brush with the ID of the brush in the editor is replaced or added. Returns false if the
   * brush cannot be saved.
   */
  private suspend fun saveUserBrush(name: String, isNewBrush: Boolean): Boolean =
    withContext(ioDispatcher) {
      try {
        // A save that has started runs to its end, also if the caller is cancelled because the
        // editor is closed. Otherwise the user brush could be saved without its draft.
        withContext(NonCancellable) {
          draftMutex.withLock {
            // The graph is encoded while the mutex is held, so that the brush and draftId cannot be
            // of two different brushes.
            val baos = ByteArrayOutputStream()
            BrushFamilyConverter.convert(_graph.value).encode(baos, textureStore)
            val brushBytes = baos.toByteArray()
            val id = if (isNewBrush) UUID.randomUUID().toString() else draftId
            customBrushDao.saveCustomBrush(
              CustomBrushEntity(name = name, brushBytes = brushBytes, id = id)
            )
            // The draft is saved at once, so that it has the name and the brush that were saved
            // also if the app stops before the graph is saved the next time.
            val draft = draftOf(id, name, brushBytes)
            if (isNewBrush) {
              for (existing in draftBrushDao.getDrafts()) {
                draftBrushDao.deleteDraft(existing.id)
              }
              draftBrushDao.saveDraft(draft)
              draftId = id
            } else {
              draftBrushDao.saveDraft(draft)
            }
            _graph.update { it.withBrushName(name) }
          }
        }
        postDebug(DisplayText.Resource(R.string.bg_msg_brush_saved))
        true
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.e("DefaultBrushGraphRepository", "Failed to save the brush", e)
        val reason =
          if (e is GraphValidationException) e.displayMessage
          else e.message ?: e.javaClass.simpleName
        postDebug(DisplayText.Resource(R.string.bg_err_save, listOf(reason)))
        false
      }
    }

  override fun getBrushFamily(): BrushFamily? {
    if (!validate()) return _lastValidBrushFamily
    return try {
      val family = BrushFamilyConverter.convert(_graph.value)
      _lastValidBrushFamily = family
      family
    } catch (e: Exception) {
      val internalError =
        GraphValidationException(
          displayMessage =
            DisplayText.Resource(
              R.string.bg_err_internal_conversion,
              listOf(e.message ?: e.javaClass.simpleName),
            )
        )
      _graphIssues.update { currentIssues ->
        (currentIssues + internalError).distinctBy { issue ->
          Triple(issue.displayMessage, issue.nodeId, issue.severity)
        }
      }
      _lastValidBrushFamily
    }
  }

  override fun addNode(data: NodeData): String {
    val newNode = GraphNode(id = UUID.randomUUID().toString(), data = data)
    _graph.update { it.copy(nodes = it.nodes + newNode) }
    validate()
    return newNode.id
  }

  override fun addEdge(fromNodeId: String, toNodeId: String, initialToPortId: String) {
    var toPortId = initialToPortId
    if (fromNodeId == toNodeId) return

    _graph.update { currentGraph ->
      val nodesById = currentGraph.nodes.associateBy { it.id }
      val fromNode = nodesById[fromNodeId] ?: return@update currentGraph
      val toNode = nodesById[toNodeId] ?: return@update currentGraph
      val existingEdge =
        currentGraph.edges.find { it.toNodeId == toNodeId && it.toPortId == toPortId }
      if (existingEdge != null) {
        if (existingEdge.fromNodeId != fromNodeId) return@update currentGraph
        if (!existingEdge.isDisabled) return@update currentGraph
      }
      var newGraph = currentGraph
      val toData = toNode.data
      val toPort = toNode.getVisiblePorts(currentGraph).find { it.id == toPortId }
      when (toPort) {
        is Port.AddTexture -> {
          val newPortId = UUID.randomUUID().toString()
          val newData =
            (toData as NodeData.Paint).copy(texturePortIds = toData.texturePortIds + newPortId)
          newGraph =
            newGraph.copy(
              nodes = newGraph.nodes.map { if (it.id == toNodeId) it.copy(data = newData) else it }
            )
          toPortId = newPortId
        }

        is Port.AddColor -> {
          val newPortId = UUID.randomUUID().toString()
          val newData =
            (toData as NodeData.Paint).copy(colorPortIds = toData.colorPortIds + newPortId)
          newGraph =
            newGraph.copy(
              nodes = newGraph.nodes.map { if (it.id == toNodeId) it.copy(data = newData) else it }
            )
          toPortId = newPortId
        }

        is Port.AddPaint -> {
          val newPortId = UUID.randomUUID().toString()
          val newData =
            (toData as NodeData.Coat).copy(paintPortIds = toData.paintPortIds + newPortId)
          newGraph =
            newGraph.copy(
              nodes = newGraph.nodes.map { if (it.id == toNodeId) it.copy(data = newData) else it }
            )
          toPortId = newPortId
        }

        is Port.AddCoat -> {
          val newPortId = UUID.randomUUID().toString()
          val newData =
            (toData as NodeData.Family).copy(coatPortIds = toData.coatPortIds + newPortId)
          newGraph =
            newGraph.copy(
              nodes = newGraph.nodes.map { if (it.id == toNodeId) it.copy(data = newData) else it }
            )
          toPortId = newPortId
        }

        is Port.AddBehavior -> {
          val newPortId = UUID.randomUUID().toString()
          val newData =
            (toData as NodeData.Tip).copy(behaviorPortIds = toData.behaviorPortIds + newPortId)
          newGraph =
            newGraph.copy(
              nodes = newGraph.nodes.map { if (it.id == toNodeId) it.copy(data = newData) else it }
            )
          toPortId = newPortId
        }

        is Port.AddInput -> {
          val data = toData as NodeData.Behavior
          if (data.node is PolarTargetNode) {
            val newPortId1 = UUID.randomUUID().toString()
            val newPortId2 = UUID.randomUUID().toString()
            val newData =
              data.copy(inputPortIds = data.inputPortIds + listOf(newPortId1, newPortId2))
            newGraph =
              newGraph.copy(
                nodes =
                  newGraph.nodes.map { if (it.id == toNodeId) it.copy(data = newData) else it }
              )
            toPortId = newPortId1
          } else {
            val newPortId = UUID.randomUUID().toString()
            val newData = data.copy(inputPortIds = data.inputPortIds + newPortId)
            newGraph =
              newGraph.copy(
                nodes =
                  newGraph.nodes.map { if (it.id == toNodeId) it.copy(data = newData) else it }
              )
            toPortId = newPortId
          }
        }

        else -> {}
      }
      if (!fromNode.data.hasOutput()) return@update currentGraph
      val newEdge = GraphEdge(fromNodeId = fromNodeId, toNodeId = toNodeId, toPortId = toPortId)
      newGraph.copy(edges = newGraph.edges + newEdge)
    }
    validate()
  }

  override fun setEdgeDisabled(edge: GraphEdge, isDisabled: Boolean): GraphEdge {
    val updatedEdge = edge.copy(isDisabled = isDisabled)
    _graph.update { currentGraph ->
      currentGraph.copy(
        edges =
          currentGraph.edges.map {
            if (
              it.fromNodeId == edge.fromNodeId &&
                it.toNodeId == edge.toNodeId &&
                it.toPortId == edge.toPortId
            )
              updatedEdge
            else it
          }
      )
    }
    validate()
    return updatedEdge
  }

  override fun deleteEdge(edge: GraphEdge): Set<String> {
    var modifiedNodeIds = emptySet<String>()
    _graph.update { currentGraph ->
      val (newGraph, ids) = calculateDeleteEdge(currentGraph, edge)
      modifiedNodeIds = ids
      newGraph
    }
    validate()
    return modifiedNodeIds
  }

  private fun calculateDeleteEdge(
    currentGraph: BrushGraph,
    edge: GraphEdge,
  ): Pair<BrushGraph, Set<String>> {
    val modifiedNodeIds = mutableSetOf<String>()
    val toNode = currentGraph.nodes.find { it.id == edge.toNodeId }
    val toData = toNode?.data

    if (toData != null) {
      val filteredEdges =
        currentGraph.edges.filter {
          !(it.fromNodeId == edge.fromNodeId &&
            it.toNodeId == edge.toNodeId &&
            it.toPortId == edge.toPortId)
        }
      val remainingEdges = filteredEdges.filter { it.toNodeId == edge.toNodeId }

      var newGraph = currentGraph.copy(edges = filteredEdges)

      when (toData) {
        is NodeData.Coat -> {
          if (edge.toPortId in toData.paintPortIds) {
            val newData = toData.copy(paintPortIds = toData.paintPortIds - edge.toPortId)
            newGraph =
              newGraph.copy(
                nodes =
                  newGraph.nodes.map { if (it.id == edge.toNodeId) it.copy(data = newData) else it }
              )
            modifiedNodeIds.add(edge.toNodeId)
          }
        }

        is NodeData.Behavior -> {
          when (toData.node) {
            is PolarTargetNode -> {
              val chunkedIds = toData.inputPortIds.chunked(2)
              val pair = chunkedIds.find { edge.toPortId in it }
              if (pair != null && pair.size == 2) {
                val hasAngle = remainingEdges.any { it.toPortId == pair[0] }
                val hasMag = remainingEdges.any { it.toPortId == pair[1] }
                if (!hasAngle && !hasMag) {
                  val newData = toData.copy(inputPortIds = toData.inputPortIds - pair.toSet())
                  newGraph =
                    newGraph.copy(
                      nodes =
                        newGraph.nodes.map {
                          if (it.id == edge.toNodeId) it.copy(data = newData) else it
                        }
                    )
                  modifiedNodeIds.add(edge.toNodeId)
                }
              }
            }
            is InterpolationNode -> {
              // Do nothing to inputPortIds for fixed schema nodes!
            }
            else -> {
              if (edge.toPortId in toData.inputPortIds) {
                val newData = toData.copy(inputPortIds = toData.inputPortIds - edge.toPortId)
                newGraph =
                  newGraph.copy(
                    nodes =
                      newGraph.nodes.map {
                        if (it.id == edge.toNodeId) it.copy(data = newData) else it
                      }
                  )
                modifiedNodeIds.add(edge.toNodeId)
              }
            }
          }
        }

        is NodeData.Tip -> {
          if (edge.toPortId in toData.behaviorPortIds) {
            val newData = toData.copy(behaviorPortIds = toData.behaviorPortIds - edge.toPortId)
            newGraph =
              newGraph.copy(
                nodes =
                  newGraph.nodes.map { if (it.id == edge.toNodeId) it.copy(data = newData) else it }
              )
            modifiedNodeIds.add(edge.toNodeId)
          }
        }

        is NodeData.Family -> {
          if (edge.toPortId in toData.coatPortIds) {
            val newData = toData.copy(coatPortIds = toData.coatPortIds - edge.toPortId)
            newGraph =
              newGraph.copy(
                nodes =
                  newGraph.nodes.map { if (it.id == edge.toNodeId) it.copy(data = newData) else it }
              )
            modifiedNodeIds.add(edge.toNodeId)
          }
        }

        is NodeData.Paint -> {
          when (edge.toPortId) {
            in toData.texturePortIds -> {
              val newData = toData.copy(texturePortIds = toData.texturePortIds - edge.toPortId)
              newGraph =
                newGraph.copy(
                  nodes =
                    newGraph.nodes.map {
                      if (it.id == edge.toNodeId) it.copy(data = newData) else it
                    }
                )
              modifiedNodeIds.add(edge.toNodeId)
            }
            in toData.colorPortIds -> {
              val newData = toData.copy(colorPortIds = toData.colorPortIds - edge.toPortId)
              newGraph =
                newGraph.copy(
                  nodes =
                    newGraph.nodes.map {
                      if (it.id == edge.toNodeId) it.copy(data = newData) else it
                    }
                )
              modifiedNodeIds.add(edge.toNodeId)
            }
          }
        }

        else -> {}
      }
      return Pair(newGraph, modifiedNodeIds)
    }
    return Pair(currentGraph, emptySet())
  }

  override fun deleteSelectedNodes(selectedNodeIds: Set<String>): Set<String> {
    val modifiedNodeIds = mutableSetOf<String>()
    _graph.update { currentGraph ->
      var g = currentGraph
      val edgesLeavingSelectedSet =
        g.edges.filter { edge ->
          edge.fromNodeId in selectedNodeIds && edge.toNodeId !in selectedNodeIds
        }

      for (edge in edgesLeavingSelectedSet) {
        val (newG, ids) = calculateDeleteEdge(g, edge)
        g = newG
        modifiedNodeIds.addAll(ids)
      }

      g.copy(
        edges = g.edges.filterNot { edge -> edge.toNodeId in selectedNodeIds },
        nodes = g.nodes.filterNot { node -> node.id in selectedNodeIds },
      )
    }
    validate()
    return modifiedNodeIds + selectedNodeIds
  }

  override fun updateNodeData(nodeId: String, newData: NodeData) {
    _graph.update { currentGraph ->
      val oldNode = currentGraph.nodes.find { it.id == nodeId }
      val oldData = oldNode?.data

      val (finalNewData, finalEdges) =
        preserveEdgesOnTypeChange(nodeId, oldData, newData, currentGraph.edges)

      var newGraph =
        currentGraph.copy(
          nodes =
            currentGraph.nodes.map { if (it.id == nodeId) it.copy(data = finalNewData) else it },
          edges = finalEdges,
        )

      if (oldData != null) {
        val updatedNode = newGraph.nodes.find { it.id == nodeId }
        val visiblePortIds = updatedNode?.getVisiblePorts(newGraph)?.map { it.id } ?: emptyList()

        newGraph =
          newGraph.copy(
            edges =
              newGraph.edges.filter { edge ->
                if (edge.toNodeId == nodeId) {
                  edge.toPortId in visiblePortIds
                } else {
                  true
                }
              }
          )
      }
      newGraph
    }
    validate()
  }

  override fun copyTextureAs(textureId: String, newName: String): String? {
    if (TextureIds.nameFromUserInput(newName) != newName) {
      return null
    }
    val copyId = textureStore.copyTexture(textureId, newName) ?: return null
    _graph.update { currentGraph ->
      currentGraph.copy(
        nodes =
          currentGraph.nodes.map { node ->
            val newLayer =
              (node.data as? NodeData.TextureLayer)
                ?.layer
                ?.takeIf { it.clientTextureId == textureId }
                ?.withClientTextureId(copyId)
            if (newLayer != null) node.copy(data = NodeData.TextureLayer(newLayer)) else node
          }
      )
    }
    validate()
    return copyId
  }

  override fun setNodeDisabled(nodeId: String, isDisabled: Boolean) {
    _graph.update { currentGraph ->
      currentGraph.copy(
        nodes =
          currentGraph.nodes.map { if (it.id == nodeId) it.copy(isDisabled = isDisabled) else it }
      )
    }
    validate()
  }

  override fun reorderPorts(nodeId: String, fromIndex: Int, toIndex: Int) {
    val node = _graph.value.nodes.find { it.id == nodeId } ?: return
    val data = node.data

    when (data) {
      is NodeData.Family -> {
        val newList = data.coatPortIds.toMutableList()
        val item = newList.removeAt(fromIndex)
        newList.add(toIndex, item)
        updateNodeData(nodeId, data.copy(coatPortIds = newList))
      }

      is NodeData.Behavior -> {
        if (data.node is PolarTargetNode) {
          val setSize = 2
          val fromSet = fromIndex / setSize
          val toSet = toIndex / setSize
          if (fromSet == toSet) return

          val newList = data.inputPortIds.toMutableList()
          val requiredSize = maxOf(fromSet * 2 + 2, toSet * 2 + 2)
          while (newList.size < requiredSize) {
            newList.add("invalid_port_${newList.size}")
          }

          val temp0 = newList[fromSet * 2]
          val temp1 = newList[fromSet * 2 + 1]
          newList[fromSet * 2] = newList[toSet * 2]
          newList[fromSet * 2 + 1] = newList[toSet * 2 + 1]
          newList[toSet * 2] = temp0
          newList[toSet * 2 + 1] = temp1

          updateNodeData(nodeId, data.copy(inputPortIds = newList))
        } else {
          val newList = data.inputPortIds.toMutableList()
          if (fromIndex in newList.indices && toIndex in newList.indices) {
            val item = newList.removeAt(fromIndex)
            newList.add(toIndex, item)
            updateNodeData(nodeId, data.copy(inputPortIds = newList))
          }
        }
      }

      is NodeData.Paint -> {
        val T = data.texturePortIds.size

        val isFromTexture = fromIndex in 0 until T
        val isToTexture = toIndex in 0 until T
        val isFromColor = fromIndex in (T + 1) until (T + 1 + data.colorPortIds.size)
        val isToColor = toIndex in (T + 1) until (T + 1 + data.colorPortIds.size)

        when {
          isFromTexture && isToTexture -> {
            val newList = data.texturePortIds.toMutableList()
            val item = newList.removeAt(fromIndex)
            newList.add(toIndex, item)
            updateNodeData(nodeId, data.copy(texturePortIds = newList))
          }
          isFromColor && isToColor -> {
            val fromColorIndex = fromIndex - (T + 1)
            val toColorIndex = toIndex - (T + 1)
            val newList = data.colorPortIds.toMutableList()
            val item = newList.removeAt(fromColorIndex)
            newList.add(toColorIndex, item)
            updateNodeData(nodeId, data.copy(colorPortIds = newList))
          }
        }
      }

      is NodeData.Tip -> {
        val newList = data.behaviorPortIds.toMutableList()
        val item = newList.removeAt(fromIndex)
        newList.add(toIndex, item)
        updateNodeData(nodeId, data.copy(behaviorPortIds = newList))
      }

      is NodeData.Coat -> {
        val newList = data.paintPortIds.toMutableList()
        val item = newList.removeAt(fromIndex - 1) // Tip is at index 0
        newList.add(toIndex - 1, item)
        updateNodeData(nodeId, data.copy(paintPortIds = newList))
      }

      else -> {}
    }
  }

  override fun addNodeBetween(edge: GraphEdge): String? {
    var newNodeId: String? = null
    _graph.update { currentGraph ->
      val fromNode =
        currentGraph.nodes.find { it.id == edge.fromNodeId } ?: return@update currentGraph
      val toNode = currentGraph.nodes.find { it.id == edge.toNodeId } ?: return@update currentGraph

      if (fromNode.data !is NodeData.Behavior || toNode.data !is NodeData.Behavior) {
        return@update currentGraph // Only for behavior nodes!
      }

      val id = UUID.randomUUID().toString()
      newNodeId = id
      val newPortId = UUID.randomUUID().toString()
      val newNode =
        GraphNode(
          id = id,
          data =
            NodeData.Behavior(
              node =
                ResponseNode(
                  responseCurve = Predefined.LINEAR,
                  input = BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
                ),
              inputPortIds = listOf(newPortId),
            ),
        )

      val edge1 = GraphEdge(fromNodeId = edge.fromNodeId, toNodeId = id, toPortId = newPortId)
      val edge2 = GraphEdge(fromNodeId = id, toNodeId = edge.toNodeId, toPortId = edge.toPortId)

      val newEdges = currentGraph.edges.filter { it != edge } + edge1 + edge2
      val newNodes = currentGraph.nodes + newNode

      currentGraph.copy(nodes = newNodes, edges = newEdges)
    }
    validate()
    return newNodeId
  }

  override fun reorganize(): BrushFamily? {
    var family: BrushFamily? = null
    var success = false
    _graph.update { currentGraph ->
      val clearedNodes = currentGraph.nodes.map { it.copy(hasError = false) }
      val g = currentGraph.copy(nodes = clearedNodes)

      try {
        val f = BrushFamilyConverter.convert(g)
        family = f
        success = true
        BrushGraphConverter.fromBrushFamily(f)
          .copy(targetVersion = currentGraph.targetVersion)
          .withBrushName(currentGraph.brushName)
      } catch (e: Exception) {
        success = false
        g
      }
    }
    validate()
    if (success) {
      postDebug(DisplayText.Resource(R.string.bg_msg_graph_reorganized_success))
    } else {
      postDebug(DisplayText.Resource(R.string.bg_err_reorganization_failed))
    }
    return family
  }

  override fun loadBrushFamily(family: BrushFamily): Boolean =
    loadBrush(family, _graph.value.brushName)

  /**
   * Loads [family] into the graph, and makes [name] the name of the brush. Returns false and keeps
   * the graph as it is if [family] cannot be loaded.
   */
  private fun loadBrush(family: BrushFamily, name: String): Boolean {
    val newGraph = convertToGraph(family, name) ?: return false
    applyLoadedBrush(newGraph, family)
    return true
  }

  private fun convertToGraph(family: BrushFamily, name: String): BrushGraph? {
    return try {
      BrushGraphConverter.fromBrushFamily(family).withBrushName(name)
    } catch (e: Exception) {
      Log.e("BrushGraph", "Failed to load brush", e)
      postDebug(DisplayText.Resource(R.string.bg_err_load_brush_failed))
      null
    }
  }

  private fun applyLoadedBrush(newGraph: BrushGraph, family: BrushFamily) {
    _graph.update { newGraph }
    validate()
    postDebug(DisplayText.Resource(R.string.bg_msg_brush_loaded_success))
    _lastValidBrushFamily = family
  }

  override fun duplicateSelectedNodes(selectedNodeIds: Set<String>): Map<String, String> {
    var idMap = emptyMap<String, String>()
    _graph.update { currentGraph ->
      val nodesToDuplicate = currentGraph.nodes.filter { it.id in selectedNodeIds }
      idMap = nodesToDuplicate.associate { it.id to UUID.randomUUID().toString() }

      val newNodes = nodesToDuplicate.map { node -> node.copy(id = idMap.getValue(node.id)) }

      val edgesToDuplicate =
        currentGraph.edges.filter { edge ->
          edge.fromNodeId in selectedNodeIds && edge.toNodeId in selectedNodeIds
        }

      val newEdges = edgesToDuplicate.map { edge ->
        edge.copy(
          fromNodeId = idMap.getValue(edge.fromNodeId),
          toNodeId = idMap.getValue(edge.toNodeId),
        )
      }

      currentGraph.copy(
        nodes = currentGraph.nodes + newNodes,
        edges = currentGraph.edges + newEdges,
      )
    }
    validate()
    return idMap
  }

  override fun deleteNode(nodeId: String): Set<String> {
    val modifiedNodeIds = mutableSetOf<String>()
    val node = _graph.value.nodes.find { it.id == nodeId } ?: return modifiedNodeIds
    if (node.data is NodeData.Family) {
      postDebug(DisplayText.Resource(R.string.bg_err_cannot_delete_family_node))
      return modifiedNodeIds
    }

    _graph.update { currentGraph ->
      val edgesToRemove =
        currentGraph.edges.filter { it.fromNodeId == nodeId || it.toNodeId == nodeId }

      // Remove edges going into the node being deleted.
      var newGraph = currentGraph.copy(edges = currentGraph.edges.filter { it.toNodeId != nodeId })

      // Delete edges leaving the node being deleted via calculateDeleteEdge to trigger proper port
      // removal in target nodes.
      val edgesFromNode = edgesToRemove.filter { it.fromNodeId == nodeId }
      for (edge in edgesFromNode) {
        val (newG, ids) = calculateDeleteEdge(newGraph, edge)
        newGraph = newG
        modifiedNodeIds.addAll(ids)
      }

      // Finally remove the node itself.
      newGraph.copy(nodes = newGraph.nodes.filter { it.id != nodeId })
    }

    validate()
    modifiedNodeIds.add(nodeId)
    return modifiedNodeIds
  }

  override fun createDefaultGraph(): BrushGraph {
    val defaultTip = BrushTip()
    val defaultPaint = BrushPaint()
    val defaultCoat = BrushCoat(tip = defaultTip, paintPreferences = listOf(defaultPaint))
    val defaultFamily =
      BrushFamily(
        coats = listOf(defaultCoat),
        inputModel = SlidingWindowModel(windowDurationMillis = 20L, upsamplingFrequencyHz = 200),
      )
    return BrushGraphConverter.fromBrushFamily(defaultFamily)
  }

  companion object {
    private const val MAX_IMPORTED_BRUSH_NAME_LENGTH = 100
  }
}
