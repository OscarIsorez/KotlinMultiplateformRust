package com.example.rustengine.engine

import com.example.rustengine.domain.Color
import com.example.rustengine.domain.EngineConfigDto
import com.example.rustengine.domain.GameStateDto
import com.example.rustengine.domain.MoveDto
import com.example.rustengine.domain.Piece
import com.example.rustengine.domain.PieceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

class ChessEngineBridge {
    private var squares = Array<Piece?>(64) { null }
    private var turn = Color.WHITE
    private var whiteKingSide = true
    private var whiteQueenSide = true
    private var blackKingSide = true
    private var blackQueenSide = true
    private var enPassantSq: Int? = null
    private var halfmoveClock = 0
    private var fullmoveNumber = 1

    private val moveHistory = mutableListOf<MoveDto>()
    private val boardHistory = mutableListOf<HistoryEntry>()

    private var config = EngineConfigDto()
    private var stopRequested = false

    private data class HistoryEntry(
        val move: MoveDto,
        val captured: Piece?,
        val wKS: Boolean, val wQS: Boolean, val bKS: Boolean, val bQS: Boolean,
        val epSq: Int?,
        val halfmove: Int
    )

    init {
        newGame()
    }

    fun newGame() {
        loadFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
    }

    fun loadFen(fen: String): Boolean {
        val parts = fen.trim().split("\\s+".toRegex())
        if (parts.isEmpty()) return false

        val ranks = parts[0].split("/")
        if (ranks.size != 8) return false

        val newSquares = Array<Piece?>(64) { null }
        for ((rankIdx, rankStr) in ranks.withIndex()) {
            val rank = 7 - rankIdx
            var file = 0
            for (c in rankStr) {
                if (c.isDigit()) {
                    file += c.digitToInt()
                } else {
                    val piece = Piece.fromChar(c)
                    if (piece != null && file < 8) {
                        newSquares[rank * 8 + file] = piece
                        file++
                    }
                }
            }
        }

        squares = newSquares
        turn = if (parts.getOrNull(1) == "b") Color.BLACK else Color.WHITE

        val castling = parts.getOrNull(2) ?: "-"
        whiteKingSide = castling.contains('K')
        whiteQueenSide = castling.contains('Q')
        blackKingSide = castling.contains('k')
        blackQueenSide = castling.contains('q')

        val epStr = parts.getOrNull(3) ?: "-"
        enPassantSq = if (epStr != "-" && epStr.length == 2) {
            val f = epStr[0] - 'a'
            val r = epStr[1] - '1'
            if (f in 0..7 && r in 0..7) r * 8 + f else null
        } else null

        halfmoveClock = parts.getOrNull(4)?.toIntOrNull() ?: 0
        fullmoveNumber = parts.getOrNull(5)?.toIntOrNull() ?: 1

        moveHistory.clear()
        boardHistory.clear()
        return true
    }

    fun getFen(): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = squares[rank * 8 + file]
                if (p != null) {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(p.fenChar())
                } else {
                    empty++
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }

        sb.append(' ').append(if (turn == Color.WHITE) 'w' else 'b').append(' ')

        val cStr = StringBuilder()
        if (whiteKingSide) cStr.append('K')
        if (whiteQueenSide) cStr.append('Q')
        if (blackKingSide) cStr.append('k')
        if (blackQueenSide) cStr.append('q')
        if (cStr.isEmpty()) cStr.append('-')
        sb.append(cStr).append(' ')

        if (enPassantSq != null) {
            val f = enPassantSq!! % 8
            val r = enPassantSq!! / 8
            sb.append(('a' + f)).append(('1' + r))
        } else {
            sb.append('-')
        }

        sb.append(" ").append(halfmoveClock).append(" ").append(fullmoveNumber)
        return sb.toString()
    }

    fun getState(): GameStateDto {
        val inCheck = isInCheck(turn)
        val legalMoves = getLegalMoves()
        val checkmate = inCheck && legalMoves.isEmpty()
        val stalemate = !inCheck && legalMoves.isEmpty()
        return GameStateDto(
            fen = getFen(),
            isCheck = inCheck,
            isCheckmate = checkmate,
            isStalemate = stalemate,
            turnWhite = turn == Color.WHITE,
            fullmoveNumber = fullmoveNumber,
            halfmoveClock = halfmoveClock
        )
    }

    fun getLegalMoves(): List<MoveDto> {
        val pseudo = generatePseudoLegalMoves()
        val legal = mutableListOf<MoveDto>()
        for (m in pseudo) {
            if (makeTempMove(m)) {
                if (!isInCheck(turn.opposite())) {
                    legal.add(m)
                }
                undoTempMove()
            }
        }
        return legal
    }

    fun getLegalMovesFrom(square: String): List<MoveDto> {
        return getLegalMoves().filter { it.fromSq == square }
    }

    fun playMove(move: MoveDto): Boolean {
        val legal = getLegalMoves()
        val matched = legal.find { it.fromSq == move.fromSq && it.toSq == move.toSq && (move.promotion == null || it.promotion.equals(move.promotion, ignoreCase = true)) }
            ?: return false

        return executeMove(matched)
    }

    private fun executeMove(m: MoveDto): Boolean {
        val from = strToSq(m.fromSq) ?: return false
        val to = strToSq(m.toSq) ?: return false

        val p = squares[from] ?: return false
        val captured = squares[to]

        val entry = HistoryEntry(m, captured, whiteKingSide, whiteQueenSide, blackKingSide, blackQueenSide, enPassantSq, halfmoveClock)
        boardHistory.add(entry)
        moveHistory.add(m)

        enPassantSq = null

        if (p.type == PieceType.PAWN || captured != null) {
            halfmoveClock = 0
        } else {
            halfmoveClock++
        }

        squares[from] = null
        val newPiece = if (m.promotion != null) {
            val promoType = when (m.promotion.lowercase()) {
                "q" -> PieceType.QUEEN
                "r" -> PieceType.ROOK
                "b" -> PieceType.BISHOP
                "n" -> PieceType.KNIGHT
                else -> PieceType.QUEEN
            }
            Piece(promoType, p.color)
        } else p

        squares[to] = newPiece

        // En passant capture
        if (p.type == PieceType.PAWN && entry.epSq == to) {
            val epPawnSq = if (p.color == Color.WHITE) to - 8 else to + 8
            squares[epPawnSq] = null
        }

        // Set EP square on double pawn push
        if (p.type == PieceType.PAWN && kotlin.math.abs(to - from) == 16) {
            enPassantSq = if (p.color == Color.WHITE) from + 8 else from - 8
        }

        // Castling
        if (p.type == PieceType.KING) {
            if (from == 4 && to == 6) { squares[7] = null; squares[5] = Piece(PieceType.ROOK, Color.WHITE) }
            if (from == 4 && to == 2) { squares[0] = null; squares[3] = Piece(PieceType.ROOK, Color.WHITE) }
            if (from == 60 && to == 62) { squares[63] = null; squares[61] = Piece(PieceType.ROOK, Color.BLACK) }
            if (from == 60 && to == 58) { squares[56] = null; squares[59] = Piece(PieceType.ROOK, Color.BLACK) }

            if (p.color == Color.WHITE) { whiteKingSide = false; whiteQueenSide = false }
            else { blackKingSide = false; blackQueenSide = false }
        }

        if (from == 0 || to == 0) whiteQueenSide = false
        if (from == 7 || to == 7) whiteKingSide = false
        if (from == 56 || to == 56) blackQueenSide = false
        if (from == 63 || to == 63) blackKingSide = false

        if (turn == Color.BLACK) fullmoveNumber++
        turn = turn.opposite()

        return true
    }

    fun undo(): Boolean {
        if (boardHistory.isEmpty()) return false
        val entry = boardHistory.removeAt(boardHistory.size - 1)
        moveHistory.removeAt(moveHistory.size - 1)

        turn = turn.opposite()
        if (turn == Color.BLACK) fullmoveNumber--

        val m = entry.move
        val from = strToSq(m.fromSq)!!
        val to = strToSq(m.toSq)!!

        val movedPiece = squares[to]
        squares[to] = entry.captured
        val restoredPiece = if (m.promotion != null) Piece(PieceType.PAWN, turn) else movedPiece
        squares[from] = restoredPiece

        // Restore castling rooks
        if (restoredPiece?.type == PieceType.KING) {
            if (from == 4 && to == 6) { squares[5] = null; squares[7] = Piece(PieceType.ROOK, Color.WHITE) }
            if (from == 4 && to == 2) { squares[3] = null; squares[0] = Piece(PieceType.ROOK, Color.WHITE) }
            if (from == 60 && to == 62) { squares[61] = null; squares[63] = Piece(PieceType.ROOK, Color.BLACK) }
            if (from == 60 && to == 58) { squares[59] = null; squares[56] = Piece(PieceType.ROOK, Color.BLACK) }
        }

        // Restore EP pawn
        if (restoredPiece?.type == PieceType.PAWN && entry.epSq == to) {
            val epSq = if (turn == Color.WHITE) to - 8 else to + 8
            squares[epSq] = Piece(PieceType.PAWN, turn.opposite())
            squares[to] = null
        }

        whiteKingSide = entry.wKS
        whiteQueenSide = entry.wQS
        blackKingSide = entry.bKS
        blackQueenSide = entry.bQS
        enPassantSq = entry.epSq
        halfmoveClock = entry.halfmove

        return true
    }

    fun getHistory(): List<MoveDto> = moveHistory.toList()

    fun getPgn(): String {
        val sb = StringBuilder()
        var moveNum = 1
        for (i in moveHistory.indices) {
            if (i % 2 == 0) sb.append("$moveNum. ")
            sb.append(moveHistory[i].toAlgebraic()).append(" ")
            if (i % 2 == 1) moveNum++
        }
        val state = getState()
        if (state.isCheckmate) {
            sb.append(if (state.turnWhite) "0-1" else "1-0")
        } else if (state.isStalemate || state.halfmoveClock >= 100) {
            sb.append("1/2-1/2")
        }
        return sb.toString()
    }

    suspend fun search(configDto: EngineConfigDto): MoveDto? = withContext(Dispatchers.IO) {
        stopRequested = false
        config = configDto

        val legal = getLegalMoves()
        if (legal.isEmpty()) return@withContext null

        var bestMove = legal[0]
        var bestScore = Int.MIN_VALUE

        val depth = config.depth.coerceIn(1, 10)

        for (m in legal) {
            if (stopRequested) break
            if (makeTempMove(m)) {
                val score = -alphaBeta(depth - 1, -Int.MAX_VALUE, -bestScore, config.iaLevel)
                undoTempMove()
                if (score > bestScore) {
                    bestScore = score
                    bestMove = m
                }
            }
        }
        bestMove
    }

    fun stopSearch() {
        stopRequested = true
    }

    fun setConfig(configDto: EngineConfigDto) {
        config = configDto
    }

    fun getConfig(): EngineConfigDto = config

    private fun alphaBeta(depth: Int, alpha: Int, beta: Int, level: Int): Int {
        if (stopRequested) return 0
        if (depth == 0) return evaluate(level)

        var a = alpha
        val moves = getLegalMoves()
        if (moves.isEmpty()) {
            return if (isInCheck(turn)) -100000 + (10 - depth) else 0
        }

        for (m in moves) {
            if (makeTempMove(m)) {
                val score = -alphaBeta(depth - 1, -beta, -a, level)
                undoTempMove()
                if (score >= beta) return beta
                if (score > a) a = score
            }
        }
        return a
    }

    private fun evaluate(level: Int): i32 {
        var score = 0
        for (i in 0..63) {
            val p = squares[i] ?: continue
            val valPiece = when (p.type) {
                PieceType.PAWN -> 100
                PieceType.KNIGHT -> 320
                PieceType.BISHOP -> 330
                PieceType.ROOK -> 500
                PieceType.QUEEN -> 900
                PieceType.KING -> 20000
            }
            if (p.color == Color.WHITE) score += valPiece else score -= valPiece
        }
        return if (turn == Color.WHITE) score else -score
    }

    private fun isInCheck(color: Color): Boolean {
        val kingSq = squares.indexOfFirst { it?.type == PieceType.KING && it.color == color }
        if (kingSq == -1) return false
        return isSquareAttacked(kingSq, color.opposite())
    }

    private fun isSquareAttacked(sq: Int, attacker: Color): Boolean {
        val file = sq % 8
        val rank = sq / 8

        // Pawns
        val pawnDir = if (attacker == Color.WHITE) -1 else 1
        val pRank = rank + pawnDir
        for (df in intArrayOf(-1, 1)) {
            val pf = file + df
            if (pf in 0..7 && pRank in 0..7) {
                val p = squares[pRank * 8 + pf]
                if (p?.color == attacker && p.type == PieceType.PAWN) return true
            }
        }

        // Knights
        val knightOffsets = arrayOf(-17, -15, -10, -6, 6, 10, 15, 17)
        for (off in knightOffsets) {
            val target = sq + off
            if (target in 0..63 && kotlin.math.abs((target % 8) - file) <= 2) {
                val p = squares[target]
                if (p?.color == attacker && p.type == PieceType.KNIGHT) return true
            }
        }

        // Kings
        for (dr in -1..1) {
            for (df in -1..1) {
                if (dr == 0 && df == 0) continue
                val r = rank + dr
                val f = file + df
                if (r in 0..7 && f in 0..7) {
                    val p = squares[r * 8 + f]
                    if (p?.color == attacker && p.type == PieceType.KING) return true
                }
            }
        }

        // Sliding (Rook/Queen)
        val straight = arrayOf(Pair(1,0), Pair(-1,0), Pair(0,1), Pair(0,-1))
        for ((dr, df) in straight) {
            var r = rank + dr
            var f = file + df
            while (r in 0..7 && f in 0..7) {
                val p = squares[r * 8 + f]
                if (p != null) {
                    if (p.color == attacker && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) return true
                    break
                }
                r += dr; f += df
            }
        }

        // Sliding (Bishop/Queen)
        val diag = arrayOf(Pair(1,1), Pair(1,-1), Pair(-1,1), Pair(-1,-1))
        for ((dr, df) in diag) {
            var r = rank + dr
            var f = file + df
            while (r in 0..7 && f in 0..7) {
                val p = squares[r * 8 + f]
                if (p != null) {
                    if (p.color == attacker && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) return true
                    break
                }
                r += dr; f += df
            }
        }

        return false
    }

    private fun generatePseudoLegalMoves(): List<MoveDto> {
        val moves = mutableListOf<MoveDto>()
        for (i in 0..63) {
            val p = squares[i] ?: continue
            if (p.color != turn) continue

            val f = i % 8
            val r = i / 8

            when (p.type) {
                PieceType.PAWN -> {
                    val dir = if (p.color == Color.WHITE) 1 else -1
                    val startR = if (p.color == Color.WHITE) 1 else 6
                    val promoR = if (p.color == Color.WHITE) 7 else 0

                    val fR = r + dir
                    if (fR in 0..7) {
                        val fSq = fR * 8 + f
                        if (squares[fSq] == null) {
                            if (fR == promoR) {
                                arrayOf("q", "r", "b", "n").forEach { moves.add(MoveDto(sqToStr(i), sqToStr(fSq), it)) }
                            } else {
                                moves.add(MoveDto(sqToStr(i), sqToStr(fSq)))
                                if (r == startR && squares[(r + 2 * dir) * 8 + f] == null) {
                                    moves.add(MoveDto(sqToStr(i), sqToStr((r + 2 * dir) * 8 + f)))
                                }
                            }
                        }
                    }

                    for (df in intArrayOf(-1, 1)) {
                        val cF = f + df
                        if (cF in 0..7 && fR in 0..7) {
                            val cSq = fR * 8 + cF
                            val target = squares[cSq]
                            if ((target != null && target.color != p.color) || enPassantSq == cSq) {
                                if (fR == promoR) {
                                    arrayOf("q", "r", "b", "n").forEach { moves.add(MoveDto(sqToStr(i), sqToStr(cSq), it)) }
                                } else {
                                    moves.add(MoveDto(sqToStr(i), sqToStr(cSq)))
                                }
                            }
                        }
                    }
                }
                PieceType.KNIGHT -> {
                    val offsets = arrayOf(-17, -15, -10, -6, 6, 10, 15, 17)
                    for (off in offsets) {
                        val target = i + off
                        if (target in 0..63 && kotlin.math.abs((target % 8) - f) <= 2) {
                            val dest = squares[target]
                            if (dest == null || dest.color != p.color) {
                                moves.add(MoveDto(sqToStr(i), sqToStr(target)))
                            }
                        }
                    }
                }
                PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN -> {
                    val dirs = when (p.type) {
                        PieceType.BISHOP -> arrayOf(Pair(1,1), Pair(1,-1), Pair(-1,1), Pair(-1,-1))
                        PieceType.ROOK -> arrayOf(Pair(1,0), Pair(-1,0), Pair(0,1), Pair(0,-1))
                        else -> arrayOf(Pair(1,0), Pair(-1,0), Pair(0,1), Pair(0,-1), Pair(1,1), Pair(1,-1), Pair(-1,1), Pair(-1,-1))
                    }
                    for ((dr, df) in dirs) {
                        var cr = r + dr
                        var cf = f + df
                        while (cr in 0..7 && cf in 0..7) {
                            val tSq = cr * 8 + cf
                            val dest = squares[tSq]
                            if (dest == null) {
                                moves.add(MoveDto(sqToStr(i), sqToStr(tSq)))
                                cr += dr; cf += df
                            } else {
                                if (dest.color != p.color) {
                                    moves.add(MoveDto(sqToStr(i), sqToStr(tSq)))
                                }
                                break
                            }
                        }
                    }
                }
                PieceType.KING -> {
                    for (dr in -1..1) {
                        for (df in -1..1) {
                            if (dr == 0 && df == 0) continue
                            val kr = r + dr
                            val kf = f + df
                            if (kr in 0..7 && kf in 0..7) {
                                val tSq = kr * 8 + kf
                                val dest = squares[tSq]
                                if (dest == null || dest.color != p.color) {
                                    moves.add(MoveDto(sqToStr(i), sqToStr(tSq)))
                                }
                            }
                        }
                    }

                    // Castling
                    if (!isInCheck(p.color)) {
                        if (p.color == Color.WHITE && i == 4) {
                            if (whiteKingSide && squares[5] == null && squares[6] == null && !isSquareAttacked(5, Color.BLACK) && !isSquareAttacked(6, Color.BLACK)) {
                                moves.add(MoveDto("e1", "g1"))
                            }
                            if (whiteQueenSide && squares[1] == null && squares[2] == null && squares[3] == null && !isSquareAttacked(2, Color.BLACK) && !isSquareAttacked(3, Color.BLACK)) {
                                moves.add(MoveDto("e1", "c1"))
                            }
                        } else if (p.color == Color.BLACK && i == 60) {
                            if (blackKingSide && squares[61] == null && squares[62] == null && !isSquareAttacked(61, Color.WHITE) && !isSquareAttacked(62, Color.WHITE)) {
                                moves.add(MoveDto("e8", "g8"))
                            }
                            if (blackQueenSide && squares[57] == null && squares[58] == null && squares[59] == null && !isSquareAttacked(58, Color.WHITE) && !isSquareAttacked(59, Color.WHITE)) {
                                moves.add(MoveDto("e8", "c8"))
                            }
                        }
                    }
                }
            }
        }
        return moves
    }

    private fun makeTempMove(m: MoveDto): Boolean = executeMove(m)

    private fun undoTempMove(): Boolean = undo()

    private fun sqToStr(sq: Int): String {
        val f = sq % 8
        val r = sq / 8
        return "${('a' + f)}${('1' + r)}"
    }

    private fun strToSq(s: String): Int? {
        if (s.length < 2) return null
        val f = s[0] - 'a'
        val r = s[1] - '1'
        return if (f in 0..7 && r in 0..7) r * 8 + f else null
    }
}
