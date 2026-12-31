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
import android.text.format.DateFormat
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Color
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction.OpacityMultiplier
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.strokes.Stroke
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cahier.R
import com.example.cahier.core.data.BrushRegistry
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.data.CustomBrush
import com.example.cahier.core.di.IoDispatcher
import com.example.cahier.developer.brushgraph.data.BehaviorNodeDefaults
import com.example.cahier.developer.brushgraph.data.BrushGraphRepository
import com.example.cahier.developer.brushgraph.data.DisplayText
import com.example.cahier.developer.brushgraph.data.GraphEdge
import com.example.cahier.developer.brushgraph.data.GraphPoint
import com.example.cahier.developer.brushgraph.data.GraphValidationException
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.TutorialAction
import com.example.cahier.developer.brushgraph.data.TutorialStep
import com.example.cahier.developer.brushgraph.data.withClientTextureId
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ViewModel to manage the state of the brush graph. */
@HiltViewModel
class BrushGraphViewModel
@Inject
constructor(
  private val brushRegistry: BrushRegistry,
  private val textureStore: CahierTextureBitmapStore,
  private val repository: BrushGraphRepository,
  @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

  /** The brushes that ship with the app. Empty until they have been decoded. */
  val presetBrushes: StateFlow<List<CustomBrush>> =
    flow { emit(brushRegistry.getPresets()) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  private val _uiState = MutableStateFlow(BrushGraphUiState())
  val uiState: StateFlow<BrushGraphUiState> = _uiState.asStateFlow()

  val brush: StateFlow<Brush> =
    uiState
      .map { Triple(it.graph, it.testBrushColor, it.testBrushSize) }
      .distinctUntilChanged()
      .map { (_, testBrushColor, testBrushSize) ->
        val family = repository.getBrushFamily()
        val color = testBrushColor ?: Color.Black
        val size = testBrushSize
        if (family != null) {
          Brush.createWithComposeColor(family, color, size, 0.1f)
        } else {
          Brush.createWithComposeColor(StockBrushes.marker(), color, size, 0.1f)
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue =
          Brush.createWithComposeColor(
            StockBrushes.marker(),
            Color.Black,
            size = 20f,
            epsilon = 0.1f,
          ),
      )

  /** The list of strokes drawn in the preview area. */
  @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
  val strokeList = mutableStateListOf<Stroke>()

  fun updateTestBrushColor(color: Color) {
    _uiState.update { it.copy(testBrushColor = color) }
  }

  fun updateTestBrushSize(size: Float) {
    _uiState.update { it.copy(testBrushSize = size) }
  }

  fun updateAllTextureIds() {
    _uiState.update { state -> state.copy(allTextureIds = textureStore.getAllIds()) }
  }

  fun setTargetVersion(version: Version) {
    repository.setTargetVersion(version)
  }

  private val tutorialManager = TutorialManager(repository)

  // Read-only for UI
  val tutorialStep: TutorialStep?
    get() = tutorialManager.tutorialStep

  @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
  val currentStepIndex: Int
    get() = tutorialManager.currentStepIndex

  @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
  val isTutorialSandboxMode: Boolean
    get() = tutorialManager.isTutorialSandboxMode

  fun startTutorial() {
    tutorialManager.startTutorial()
  }

  fun startTutorialSandbox() {
    val oldBrushFamily = brush.value.family
    // The tutorial builds its brush in place of the brush in the editor, which keeps its name.
    val defaultGraph =
      repository.createDefaultGraph().withBrushName(repository.graph.value.brushName)
    repository.setGraph(defaultGraph)

    tutorialManager.startTutorialSandbox(oldBrushFamily)

    validate()
  }

  fun advanceTutorial(action: TutorialAction = TutorialAction.CLICK_NEXT): Boolean {
    return tutorialManager.advanceTutorial(action)
  }

  fun regressTutorial() {
    tutorialManager.regressTutorial()
  }

  fun endTutorialSandbox(keepChanges: Boolean) {
    val wasInSandbox = isTutorialSandboxMode
    val brushToRestore = tutorialManager.endTutorialSandbox(keepChanges)
    when {
      brushToRestore != null -> loadBrushFamily(brushToRestore)
      wasInSandbox && keepChanges -> {
        // Detach the kept tutorial brush into a new unsaved brush so saving does not overwrite the
        // user brush that was open before the tutorial started.
        val tutorialFamily = brush.value.family
        viewModelScope.launch { repository.openBrush(tutorialFamily) }
      }
    }
  }

  init {
    validate()

    viewModelScope.launch {
      repository.graph.collect { newGraph -> _uiState.update { it.copy(graph = newGraph) } }
    }

    viewModelScope.launch {
      repository.graphIssues.collect { newIssues ->
        _uiState.update { it.copy(graphIssues = newIssues) }
      }
    }

    viewModelScope.launch { textureStore.generation.collect { updateAllTextureIds() } }

    viewModelScope.launch {
      brush.collect { newBrush ->
        if (uiState.value.testAutoUpdateStrokes) {
          for (i in strokeList.indices) {
            strokeList[i] = strokeList[i].copy(brush = newBrush)
          }
        }
      }
    }

    viewModelScope.launch { repository.loadDraft() }
  }

  fun postDebug(displayText: DisplayText) {
    repository.postDebug(displayText)
  }

  /**
   * Opens the brush in the file at [uri] in the editor. That brush was never saved, so saving it
   * adds a user brush. The brush that the editor showed keeps its draft. Reports an error if the
   * file cannot be loaded. The editor then keeps the brush that it shows.
   */
  fun importBrushFromUri(uri: Uri) {
    if (isTutorialSandboxMode) return
    dismissPanes()
    viewModelScope.launch {
      if (!repository.importBrushFromUri(uri.toString())) {
        postDebug(DisplayText.Resource(R.string.bg_err_load_brush))
      }
    }
  }

  fun addNode(data: NodeData): String {
    dismissPanes()
    val newNodeId = repository.addNode(data)
    _uiState.update { it.copy(selectedNodeId = newNodeId) }
    validate()

    when (data) {
      is NodeData.Behavior -> {
        advanceTutorial(TutorialAction.ADD_INPUT_FAB) ||
          advanceTutorial(TutorialAction.ADD_BEHAVIOR)
      }
      is NodeData.ColorFunction -> {
        advanceTutorial(TutorialAction.ADD_COLOR)
      }
      // Other node types do not trigger a tutorial action.
      else -> Unit
    }
    return newNodeId
  }

  fun addFamilyNode(): String {
    return addNode(NodeData.Family())
  }

  fun addCoatNode(): String {
    return addNode(NodeData.Coat())
  }

  fun addPaintNode(): String {
    return addNode(NodeData.Paint(BrushPaint()))
  }

  fun addTipNode(): String {
    return addNode(NodeData.Tip(BrushTip()))
  }

  fun addColorFunctionNode(): String {
    return addNode(NodeData.ColorFunction(OpacityMultiplier(1f)))
  }

  fun addTextureLayerNode(): String {
    return addNode(
      NodeData.TextureLayer(TilingTexture(clientTextureId = "", sizeX = 20f, sizeY = 20f))
    )
  }

  fun addBehaviorNode(): String {
    return addNode(NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(TargetNode::class)))
  }

  fun enterSelectionMode(initialNodeId: String? = null) {
    val node = initialNodeId?.let { id -> uiState.value.graph.nodes.find { it.id == id } }
    if (node?.data is NodeData.Family) return
    _uiState.update { state ->
      state.copy(
        isSelectionMode = true,
        selectedNodeIds = if (initialNodeId != null) setOf(initialNodeId) else emptySet(),
      )
    }
    dismissPanes()

    advanceTutorial(TutorialAction.LONG_PRESS_NODE)
  }

  fun toggleNodeSelection(nodeId: String) {
    val node = uiState.value.graph.nodes.find { it.id == nodeId }
    if (node?.data is NodeData.Family) return
    _uiState.update { state ->
      val newSelected =
        if (nodeId in state.selectedNodeIds) {
          state.selectedNodeIds - nodeId
        } else {
          state.selectedNodeIds + nodeId
        }
      state.copy(selectedNodeIds = newSelected)
    }
    if (uiState.value.selectedNodeIds.isEmpty()) {
      exitSelectionMode()
    }
  }

  fun selectAllNodes() {
    val allNodeIds =
      uiState.value.graph.nodes.filter { it.data !is NodeData.Family }.map { it.id }.toSet()
    _uiState.update { it.copy(selectedNodeIds = allNodeIds) }
  }

  fun exitSelectionMode() {
    _uiState.update { it.copy(isSelectionMode = false) }
    _uiState.update { it.copy(selectedNodeIds = emptySet()) }

    advanceTutorial(TutorialAction.CLICK_DONE)
  }

  fun deleteSelectedNodes() {
    repository.deleteSelectedNodes(uiState.value.selectedNodeIds)

    advanceTutorial(TutorialAction.DELETE_NODE)

    exitSelectionMode()
  }

  fun duplicateSelectedNodes(): Map<String, String> {
    val newNodeIdsMap = repository.duplicateSelectedNodes(uiState.value.selectedNodeIds)

    _uiState.update { it.copy(selectedNodeIds = newNodeIdsMap.values.toSet()) }

    advanceTutorial(TutorialAction.DUPLICATE_NODES)
    return newNodeIdsMap
  }

  fun updateNodeData(nodeId: String, newData: NodeData) {
    repository.updateNodeData(nodeId, newData)

    validate()
  }

  fun setNodeDisabled(nodeId: String, isDisabled: Boolean) {
    repository.setNodeDisabled(nodeId, isDisabled)
    validate()
  }

  fun setEdgeDisabled(edge: GraphEdge, isDisabled: Boolean) {
    _uiState.update { it.copy(selectedEdge = repository.setEdgeDisabled(edge, isDisabled)) }
    validate()
  }

  fun onNodeClick(nodeId: String) {
    _uiState.update { state ->
      state.copy(
        selectedNodeId = if (state.selectedNodeId == nodeId) null else nodeId,
        selectedEdge = null,
        isErrorPaneOpen = false,
      )
    }

    advanceTutorial(TutorialAction.SELECT_NODE)
  }

  private fun checkSelectNodeTrigger(nodeId: String) {
    uiState.value.graph.nodes
      .find { it.id == nodeId }
      ?.let { node ->
        val shouldAdvance =
          when (val data = node.data) {
            is NodeData.Tip -> true
            is NodeData.Behavior ->
              data.node is SourceNode || data.node is BinaryOpNode || data.node is TargetNode
            else -> false
          } || tutorialStep?.getTargetNode(uiState.value.graph)?.id == nodeId
        if (shouldAdvance) {
          advanceTutorial(TutorialAction.SELECT_NODE)
        }
      }
  }

  fun onEdgeClick(edge: GraphEdge) {
    _uiState.update { state ->
      val newEdge =
        if (
          state.selectedEdge?.fromNodeId == edge.fromNodeId &&
            state.selectedEdge.toNodeId == edge.toNodeId &&
            state.selectedEdge.toPortId == edge.toPortId
        ) {
          null
        } else {
          edge
        }
      state.copy(selectedEdge = newEdge, isErrorPaneOpen = false, selectedNodeId = null)
    }

    advanceTutorial(TutorialAction.SELECT_EDGE)
  }

  fun clearSelectedNode() {
    _uiState.update { it.copy(selectedNodeId = null) }

    advanceTutorial(TutorialAction.EXIT_INSPECTOR)
  }

  fun clearSelectedEdge() {
    _uiState.update { it.copy(selectedEdge = null) }
  }

  fun toggleErrorPane() {
    _uiState.update { it.copy(isErrorPaneOpen = !it.isErrorPaneOpen) }
    if (uiState.value.isErrorPaneOpen) {
      _uiState.update { it.copy(selectedNodeId = null) }
      advanceTutorial(TutorialAction.CLICK_NOTIFICATION)
    }
  }

  fun dismissPanes() {
    clearSelectedNode()
    _uiState.update {
      it.copy(selectedEdge = null, isErrorPaneOpen = false, activeEdgeSourceId = null)
    }
  }

  fun onIssueClick(issue: GraphValidationException, isWideScreen: Boolean, density: Float) {
    issue.nodeId?.let { centerNode(it) }

    advanceTutorial(TutorialAction.CLICK_ERROR_LINK)
  }

  fun centerNode(nodeId: String) {
    _uiState.update {
      it.copy(
        selectedNodeId = nodeId,
        selectedEdge = null,
        isErrorPaneOpen = false,
        focusTrigger = it.focusTrigger + 1,
      )
    }
    checkSelectNodeTrigger(nodeId)
  }

  fun togglePreviewExpanded() {
    _uiState.update { it.copy(isPreviewExpanded = !it.isPreviewExpanded) }
  }

  fun toggleCanvasTheme() {
    _uiState.update { it.copy(isDarkCanvas = !it.isDarkCanvas) }
  }

  fun addNodeAndConnect(nodeData: NodeData, targetNodeId: String, targetPortId: String): String {
    val newNodeId = repository.addNode(nodeData)

    addEdge(newNodeId, targetNodeId, targetPortId)

    when (nodeData) {
      is NodeData.Behavior -> {
        advanceTutorial(TutorialAction.ADD_BEHAVIOR)
      }
      is NodeData.ColorFunction -> {
        advanceTutorial(TutorialAction.ADD_COLOR)
      }
      // Other node types do not trigger a tutorial action.
      else -> Unit
    }
    return newNodeId
  }

  /** Adds a new edge between two nodes. */
  fun addEdge(fromNodeId: String, toNodeId: String, initialToPortId: String) {
    repository.addEdge(fromNodeId, toNodeId, initialToPortId)
    validate()

    val fromNode = uiState.value.graph.nodes.find { it.id == fromNodeId } ?: return
    val toNode = uiState.value.graph.nodes.find { it.id == toNodeId } ?: return
    val shouldAdvance =
      when (val fromData = fromNode.data) {
        is NodeData.Behavior ->
          when (val toData = toNode.data) {
            is NodeData.Tip -> true
            is NodeData.Behavior -> fromData.node is SourceNode && toData.node is TargetNode
            else -> false
          }
        is NodeData.Coat -> toNode.data is NodeData.Family
        else -> false
      }
    if (shouldAdvance) {
      advanceTutorial(TutorialAction.CONNECT_NODES)
    }
  }

  /** Finalizes an edge edit by deleting the old edge and adding the new one. */
  fun finalizeEdgeEdit(
    oldEdge: GraphEdge,
    newFromNodeId: String,
    newToNodeId: String,
    newToPortId: String,
  ) {
    if (oldEdge.toNodeId == newToNodeId && oldEdge.toPortId == newToPortId) {
      // Reconnecting to the same port, just re-enable it.
      setEdgeDisabled(oldEdge, false)
      _uiState.update { it.copy(detachedEdge = null) }
      return
    }

    deleteEdge(oldEdge)

    addEdge(newFromNodeId, newToNodeId, newToPortId)
  }

  /** Detaches an edge for editing by marking it as disabled. */
  fun detachEdge(edge: GraphEdge) {
    _uiState.update { state -> state.copy(detachedEdge = edge) }
    repository.setEdgeDisabled(edge, true)
  }

  fun reorderPorts(nodeId: String, fromIndex: Int, toIndex: Int) {
    repository.reorderPorts(nodeId, fromIndex, toIndex)
    advanceTutorial(TutorialAction.SWAP_PORTS)
  }

  fun deleteEdge(edge: GraphEdge) {
    if (uiState.value.selectedEdge == edge) {
      _uiState.update { state -> state.copy(selectedEdge = null) }
    }
    if (uiState.value.detachedEdge == edge) {
      _uiState.update { state -> state.copy(detachedEdge = null) }
    }

    repository.deleteEdge(edge)
  }

  fun addNodeBetween(edge: GraphEdge): String? {
    dismissPanes()
    val newNodeId = repository.addNodeBetween(edge)
    if (newNodeId != null) {
      _uiState.update { it.copy(selectedNodeId = newNodeId) }
    }

    advanceTutorial(TutorialAction.ADD_NODE_BETWEEN)
    return newNodeId
  }

  fun deleteNode(nodeId: String) {
    val node = uiState.value.graph.nodes.find { it.id == nodeId } ?: return
    if (node.data is NodeData.Family) {
      return
    }
    if (uiState.value.selectedNodeId == nodeId) {
      _uiState.update { it.copy(selectedNodeId = null) }
    }

    advanceTutorial(TutorialAction.DELETE_NODE)

    repository.deleteNode(nodeId)
    validate()
  }

  fun validate() {
    repository.validate()
  }

  fun reorganize() {
    dismissPanes()
    repository.reorganize()
  }

  fun clearStrokes() {
    strokeList.clear()
  }

  fun loadBrushFamily(family: BrushFamily) {
    dismissPanes()
    repository.loadBrushFamily(family)
  }

  fun getBrushColor(): Color = brush.value.composeColor

  fun updateZoom(newZoom: Float) {
    _uiState.update { state -> state.copy(zoom = newZoom) }
  }

  fun updateOffset(newOffset: GraphPoint) {
    _uiState.update { state -> state.copy(offset = newOffset) }
  }

  fun toggleTextFieldsLocked() {
    _uiState.update { state -> state.copy(textFieldsLocked = !state.textFieldsLocked) }
  }

  /**
   * Saves the brush in the editor as a user brush, and gives it the name [name]. Saving again
   * replaces that user brush.
   *
   * Returns false and saves nothing if [name] is blank. By default [name] is the name that the
   * brush has, so this returns false for a brush that has no name yet. Then ask for a name and call
   * this again with it.
   *
   * Saves nothing while the tutorial runs, because the tutorial builds its brush in place of the
   * brush in the editor. It returns true then, because a name would not help.
   */
  fun saveBrush(name: String = repository.graph.value.brushName): Boolean {
    if (isTutorialSandboxMode) return true
    if (name.isBlank()) return false
    viewModelScope.launch { repository.saveBrush(name) }
    return true
  }

  /**
   * Saves the brush in the editor as a new user brush with the name [name]. From then on the editor
   * edits that new brush. Does nothing if [name] is blank or the tutorial runs.
   */
  fun saveBrushAs(name: String) {
    if (isTutorialSandboxMode || name.isBlank()) return
    viewModelScope.launch { repository.saveBrushAs(name) }
  }

  /**
   * Returns the name of the file that the brush in the editor is exported to. It is the name of the
   * brush, with `_` in place of each character that cannot be in the name of a file. A brush that
   * has no name gets a name with the current time.
   */
  fun exportFileName(): String {
    val brushName = repository.graph.value.brushName
    val baseName =
      if (brushName.isBlank()) {
        "custom_${DateFormat.format("yyyyMMdd_HHmmss", System.currentTimeMillis())}"
      } else {
        brushName.replace(INVALID_FILE_NAME_CHARS, "_")
      }
    return "$baseName.brushfamily"
  }

  /**
   * Stores [bitmap] as a texture named [name]. If [layerNodeId] is the ID of a Texture Layer node,
   * makes that node use the new texture.
   */
  fun uploadTexture(name: String, bitmap: Bitmap, layerNodeId: String?) {
    viewModelScope.launch {
      val textureId =
        // Hashing the pixels of a large image can be slow.
        withContext(ioDispatcher) {
          try {
            textureStore.loadTexture(name, bitmap)
          } catch (e: IllegalStateException) {
            // Thrown when the pixels cannot be read to hash them: the bitmap is recycled, or it has
            // the HARDWARE config.
            postDebug(
              DisplayText.Resource(
                R.string.bg_err_load_texture_failed_with_msg,
                listOf(e.message ?: e.javaClass.simpleName),
              )
            )
            null
          }
        } ?: return@launch
      val layerNode = repository.graph.value.nodes.find { it.id == layerNodeId }
      val layer = (layerNode?.data as? NodeData.TextureLayer)?.layer ?: return@launch
      val newLayer = layer.withClientTextureId(textureId)
      if (newLayer == null) {
        Log.e("BrushGraphViewModel", "Unsupported TextureLayer type: ${layer::class}")
        return@launch
      }
      updateNodeData(layerNode.id, NodeData.TextureLayer(newLayer))
    }
  }

  /**
   * Stores the texture [textureId] under the name [newName] too, and makes every Texture Layer node
   * that uses [textureId] use that copy instead, including disabled and unconnected nodes.
   */
  fun copyTextureAs(textureId: String, newName: String) {
    if (repository.copyTextureAs(textureId, newName) == null) {
      postDebug(DisplayText.Resource(R.string.bg_err_copy_texture_failed))
    }
  }

  fun setTestAutoUpdateStrokes(value: Boolean) {
    _uiState.update { state -> state.copy(testAutoUpdateStrokes = value) }
  }

  companion object {
    /** The characters that cannot be in the name of a file. */
    private val INVALID_FILE_NAME_CHARS = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
  }
}
