package com.example.rustengine.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rustengine.domain.GameStateDto
import com.example.rustengine.domain.MoveDto
import com.example.rustengine.domain.Piece

@Composable
fun ChessboardView(
    gameState: GameStateDto,
    selectedSquare: String?,
    legalMoves: List<MoveDto>,
    lastMove: MoveDto?,
    onSquareTapped: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val boardMap = parseFenToBoard(gameState.fen)

    val lightSquareColor = Color(0xFFEEEED2)
    val darkSquareColor = Color(0xFF769656)
    val selectedColor = Color(0xFFF6F669)
    val lastMoveColor = Color(0xBDBACA2B)
    val checkColor = Color(0xFFFF6B6B)
    val legalDotColor = Color(0x66000000)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Color.Black)
            .padding(4.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (rankIdx in 7 downTo 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    for (fileIdx in 0..7) {
                        val squareStr = "${('a' + fileIdx)}${('1' + rankIdx)}"
                        val isLight = (rankIdx + fileIdx) % 2 != 0

                        val isSelected = selectedSquare == squareStr
                        val isLegalTarget = legalMoves.any { it.toSq == squareStr }
                        val isLastMoveSq = lastMove?.fromSq == squareStr || lastMove?.toSq == squareStr
                        val piece = boardMap[squareStr]

                        val isCheckKing = gameState.isCheck && piece != null &&
                                piece.type == com.example.rustengine.domain.PieceType.KING &&
                                ((piece.color == com.example.rustengine.domain.Color.WHITE && gameState.turnWhite) ||
                                        (piece.color == com.example.rustengine.domain.Color.BLACK && !gameState.turnWhite))

                        val bgColor = when {
                            isCheckKing -> checkColor
                            isSelected -> selectedColor
                            isLastMoveSq -> lastMoveColor
                            isLight -> lightSquareColor
                            else -> darkSquareColor
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(bgColor)
                                .clickable { onSquareTapped(squareStr) },
                            contentAlignment = Alignment.Center
                        ) {
                            // File & Rank labels
                            if (fileIdx == 0) {
                                Text(
                                    text = "${rankIdx + 1}",
                                    color = if (isLight) darkSquareColor else lightSquareColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(2.dp)
                                )
                            }
                            if (rankIdx == 0) {
                                Text(
                                    text = "${('a' + fileIdx)}",
                                    color = if (isLight) darkSquareColor else lightSquareColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                )
                            }

                            // Piece Symbol
                            if (piece != null) {
                                Text(
                                    text = pieceToUnicode(piece),
                                    fontSize = 32.sp,
                                    textAlign = TextAlign.Center
                                )
                            }

                            // Legal move target dot indicator
                            if (isLegalTarget) {
                                Box(
                                    modifier = Modifier
                                        .size(if (piece != null) 32.dp else 14.dp)
                                        .background(legalDotColor, CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun pieceToUnicode(piece: Piece): String {
    return when (piece.color) {
        com.example.rustengine.domain.Color.WHITE -> when (piece.type) {
            com.example.rustengine.domain.PieceType.KING -> "♔"
            com.example.rustengine.domain.PieceType.QUEEN -> "♕"
            com.example.rustengine.domain.PieceType.ROOK -> "♖"
            com.example.rustengine.domain.PieceType.BISHOP -> "♗"
            com.example.rustengine.domain.PieceType.KNIGHT -> "♘"
            com.example.rustengine.domain.PieceType.PAWN -> "♙"
        }
        com.example.rustengine.domain.Color.BLACK -> when (piece.type) {
            com.example.rustengine.domain.PieceType.KING -> "♚"
            com.example.rustengine.domain.PieceType.QUEEN -> "♛"
            com.example.rustengine.domain.PieceType.ROOK -> "♜"
            com.example.rustengine.domain.PieceType.BISHOP -> "♝"
            com.example.rustengine.domain.PieceType.KNIGHT -> "♞"
            com.example.rustengine.domain.PieceType.PAWN -> "♟"
        }
    }
}

private fun parseFenToBoard(fen: String): Map<String, Piece> {
    val map = mutableMapOf<String, Piece>()
    val fenBoard = fen.split(" ").firstOrNull() ?: return map
    val ranks = fenBoard.split("/")
    if (ranks.size != 8) return map

    for ((rankIdx, rankStr) in ranks.withIndex()) {
        val rank = 7 - rankIdx
        var file = 0
        for (c in rankStr) {
            if (c.isDigit()) {
                file += c.digitToInt()
            } else {
                val piece = Piece.fromChar(c)
                if (piece != null && file < 8) {
                    val sq = "${('a' + file)}${('1' + rank)}"
                    map[sq] = piece
                    file++
                }
            }
        }
    }
    return map
}
