package com.ultimatechess.bluetooth

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val game = ChessGame()
    private lateinit var status: TextView
    private lateinit var boardView: LinearLayout
    private var selected = -1
    private var targets = emptyList<ChessMove>()

    private val glyphs = mapOf(
        'K' to "♔", 'Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘", 'P' to "♙",
        'k' to "♚", 'q' to "♛", 'r' to "♜", 'b' to "♝", 'n' to "♞", 'p' to "♟"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderHome()
    }

    private fun renderHome() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(18, 28, 18, 28)
            setBackgroundColor(Color.rgb(20, 23, 28))
        }
        val title = TextView(this).apply {
            text = "BLUETOOTH CHESS"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "اختر طريقة اللعب"
            textSize = 18f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        root.addView(title)
        root.addView(status)
        root.addView(menuButton("لعب محلي على الهاتف") { showBoard() })
        root.addView(menuButton("إنشاء مباراة Bluetooth") { status.text = "ميزة الاتصال قيد التجهيز. لم يتم الاتصال بعد." })
        root.addView(menuButton("الانضمام لمباراة Bluetooth") { status.text = "ميزة الاتصال قيد التجهيز. لم يتم الاتصال بعد." })
        setContentView(root)
    }

    private fun menuButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 17f
        setOnClickListener { action() }
    }

    private fun showBoard() {
        selected = -1
        targets = emptyList()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 12, 8, 12)
            setBackgroundColor(Color.rgb(20, 23, 28))
        }
        status = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 12)
        }
        boardView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(status)
        root.addView(boardView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(menuButton("إعادة المباراة") { game.reset(); selected = -1; targets = emptyList(); drawBoard() })
        root.addView(menuButton("القائمة الرئيسية") { renderHome() })
        setContentView(root)
        drawBoard()
    }

    private fun drawBoard() {
        boardView.removeAllViews()
        val legalTargets = targets.map { it.to }.toSet()
        for (r in 0..7) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0..7) {
                val index = r * 8 + c
                val piece = game.board[index]
                val square = Button(this).apply {
                    text = glyphs[piece] ?: ""
                    textSize = 28f
                    setPadding(0, 0, 0, 0)
                    isAllCaps = false
                    val light = (r + c) % 2 == 0
                    setBackgroundColor(when {
                        index == selected -> Color.rgb(220, 180, 65)
                        index in legalTargets -> Color.rgb(115, 155, 105)
                        light -> Color.rgb(232, 220, 195)
                        else -> Color.rgb(105, 125, 135)
                    })
                    setTextColor(if (piece.isUpperCase()) Color.WHITE else Color.BLACK)
                    setOnClickListener { onSquare(index) }
                }
                row.addView(square, LinearLayout.LayoutParams(0, -1, 1f))
            }
            boardView.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        status.text = when {
            game.isCheckmate() -> if (game.whiteToMove) "كش مات — الأسود فاز" else "كش مات — الأبيض فاز"
            game.isStalemate() -> "تعادل — لا توجد نقلات قانونية"
            game.isInCheck(game.whiteToMove) -> if (game.whiteToMove) "دور الأبيض — كش!" else "دور الأسود — كش!"
            else -> if (game.whiteToMove) "دور الأبيض" else "دور الأسود"
        }
    }

    private fun onSquare(index: Int) {
        if (selected >= 0) {
            val move = targets.firstOrNull { it.to == index }
            if (move != null && game.play(move)) {
                selected = -1
                targets = emptyList()
                drawBoard()
                return
            }
        }
        if (game.board[index] != '.' && game.board[index].isUpperCase() == game.whiteToMove) {
            selected = index
            targets = game.legalMoves(index)
        } else {
            selected = -1
            targets = emptyList()
        }
        drawBoard()
    }
}
