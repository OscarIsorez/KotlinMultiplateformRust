package com.example.rustengine.controller

import com.example.rustengine.domain.EngineConfigDto
import com.example.rustengine.domain.GameStateDto
import com.example.rustengine.domain.MoveDto
import com.example.rustengine.engine.ChessEngineBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class EngineSearchStatus {
    object Idle : EngineSearchStatus()
    object Searching : EngineSearchStatus()
}

data class ChessUiState(
    val gameState: GameStateDto,
    val legalMoves: List<MoveDto> = emptyList(),
    val selectedSquare: String? = null,
    val searchStatus: EngineSearchStatus = EngineSearchStatus.Idle,
    val moveHistory: List<MoveDto> = emptyList(),
    val pgn: String = "",
    val config: EngineConfigDto = EngineConfigDto(),
    val lastMove: MoveDto? = null
)

class ChessEngineController {
    private val bridge = ChessEngineBridge()
    private val scope = CoroutineScope(Dispatchers.IO)
    private var searchJob: Job? = null

    private val _uiState = MutableStateFlow(
        ChessUiState(
            gameState = bridge.getState(),
            config = bridge.getConfig()
        )
    )
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    fun onSquareTapped(square: String) {
        val current = _uiState.value
        if (current.searchStatus is EngineSearchStatus.Searching) return

        if (current.selectedSquare == null) {
            val movesFromSq = bridge.getLegalMovesFrom(square)
            if (movesFromSq.isNotEmpty()) {
                _uiState.value = current.copy(
                    selectedSquare = square,
                    legalMoves = movesFromSq
                )
            }
        } else {
            val targetMove = current.legalMoves.find { it.toSq == square }
            if (targetMove != null) {
                if (bridge.playMove(targetMove)) {
                    refreshState(lastMove = targetMove)
                }
            } else {
                val newMoves = bridge.getLegalMovesFrom(square)
                _uiState.value = current.copy(
                    selectedSquare = if (newMoves.isNotEmpty()) square else null,
                    legalMoves = newMoves
                )
            }
        }
    }

    fun makeMove(move: MoveDto) {
        if (bridge.playMove(move)) {
            refreshState(lastMove = move)
        }
    }

    fun triggerBotMove() {
        if (_uiState.value.searchStatus is EngineSearchStatus.Searching) return

        searchJob = scope.launch {
            _uiState.value = _uiState.value.copy(searchStatus = EngineSearchStatus.Searching)
            val currentConfig = _uiState.value.config
            val bestMove = bridge.search(currentConfig)
            if (bestMove != null) {
                bridge.playMove(bestMove)
                refreshState(lastMove = bestMove)
            } else {
                refreshState()
            }
        }
    }

    fun stopSearch() {
        bridge.stopSearch()
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(searchStatus = EngineSearchStatus.Idle)
    }

    fun undo() {
        if (bridge.undo()) {
            refreshState()
        }
    }

    fun newGame() {
        bridge.newGame()
        refreshState()
    }

    fun loadFen(fen: String): Boolean {
        val success = bridge.loadFen(fen)
        if (success) {
            refreshState()
        }
        return success
    }

    fun updateConfig(config: EngineConfigDto) {
        bridge.setConfig(config)
        _uiState.value = _uiState.value.copy(config = config)
    }

    private fun refreshState(lastMove: MoveDto? = _uiState.value.lastMove) {
        _uiState.value = ChessUiState(
            gameState = bridge.getState(),
            legalMoves = emptyList(),
            selectedSquare = null,
            searchStatus = EngineSearchStatus.Idle,
            moveHistory = bridge.getHistory(),
            pgn = bridge.getPgn(),
            config = bridge.getConfig(),
            lastMove = lastMove
        )
    }
}
