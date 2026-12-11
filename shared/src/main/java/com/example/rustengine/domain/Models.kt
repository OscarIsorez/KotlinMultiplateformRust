package com.example.rustengine.domain

enum class Color {
    WHITE, BLACK;

    fun opposite(): Color = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val symbol: String, val value: Int) {
    PAWN("P", 100),
    KNIGHT("N", 320),
    BISHOP("B", 330),
    ROOK("R", 500),
    QUEEN("Q", 900),
    KING("K", 20000)
}

data class Piece(
    val type: PieceType,
    val color: Color
) {
    fun fenChar(): Char {
        val c = when (type) {
            PieceType.PAWN -> 'p'
            PieceType.KNIGHT -> 'n'
            PieceType.BISHOP -> 'b'
            PieceType.ROOK -> 'r'
            PieceType.QUEEN -> 'q'
            PieceType.KING -> 'k'
        }
        return if (color == Color.WHITE) c.uppercaseChar() else c
    }

    companion object {
        fun fromChar(c: Char): Piece? {
            val color = if (c.isUpperCase()) Color.WHITE else Color.BLACK
            val type = when (c.lowercaseChar()) {
                'p' -> PieceType.PAWN
                'n' -> PieceType.KNIGHT
                'b' -> PieceType.BISHOP
                'r' -> PieceType.ROOK
                'q' -> PieceType.QUEEN
                'k' -> PieceType.KING
                else -> return null
            }
            return Piece(type, color)
        }
    }
}

data class MoveDto(
    val fromSq: String,
    val toSq: String,
    val promotion: String? = null
) {
    fun toAlgebraic(): String {
        val promoStr = promotion?.lowercase() ?: ""
        return "$fromSq$toSq$promoStr"
    }
}

data class GameStateDto(
    val fen: String,
    val isCheck: Boolean,
    val isCheckmate: Boolean,
    val isStalemate: Boolean,
    val turnWhite: Boolean,
    val fullmoveNumber: Int,
    val halfmoveClock: Int
)

data class EngineConfigDto(
    val depth: Int = 6,
    val threads: Int = 4,
    val iaLevel: Int = 6, // V1 to V6
    val durationMs: Long = 3000L
)
