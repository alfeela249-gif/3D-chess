package com.ultimatechess.bluetooth

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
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
    private var localWhite = true
    private var bluetoothLink: BluetoothLink? = null
    private var pendingBluetoothAction = ""

    private val glyphs = mapOf(
        'K' to "♔", 'Q' to "♕", 'R' to "♖", 'B' to "♗", 'N' to "♘", 'P' to "♙",
        'k' to "♚", 'q' to "♛", 'r' to "♜", 'b' to "♝", 'n' to "♞", 'p' to "♟"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderHome()
    }

    private fun adapter(): BluetoothAdapter? {
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        return manager.adapter
    }

    private fun bluetoothPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun hasBluetoothPermissions() = bluetoothPermissions().all {
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestBluetooth(action: String) {
        pendingBluetoothAction = action
        if (Build.VERSION.SDK_INT >= 23 && !hasBluetoothPermissions()) {
            requestPermissions(bluetoothPermissions(), 701)
        } else startBluetoothAction(action)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 701) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED })
                startBluetoothAction(pendingBluetoothAction)
            else status.text = "يجب السماح بصلاحيات Bluetooth للمتابعة"
        }
    }

    private fun startBluetoothAction(action: String) {
        val a = adapter()
        if (a == null) { status.text = "هذا الهاتف لا يدعم Bluetooth"; return }
        if (!a.isEnabled) { status.text = "فعّل Bluetooth من إعدادات الهاتف ثم حاول مرة أخرى"; return }
        if (action == "host") {
            localWhite = true
            game.reset()
            showBoard()
            bluetoothLink = BluetoothLink(a, ::onBluetoothMessage) { message -> runOnUiThread { status.text = message } }
            bluetoothLink?.host()
        } else {
            val paired = try { a.bondedDevices.toList() } catch (_: SecurityException) { emptyList() }
            if (paired.isEmpty()) {
                status.text = "لا توجد أجهزة مقترنة. اقترن بالهاتف الآخر من إعدادات Bluetooth أولاً."
                return
            }
            val names = paired.map { "${it.name ?: "هاتف"} — ${it.address}" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("اختر الهاتف الآخر")
                .setItems(names) { _, which ->
                    localWhite = false
                    game.reset()
                    showBoard()
                    bluetoothLink = BluetoothLink(a, ::onBluetoothMessage) { message -> runOnUiThread { status.text = message } }
                    try { bluetoothLink?.connect(paired[which]) }
                    catch (_: SecurityException) { status.text = "تعذر الوصول إلى جهاز Bluetooth" }
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }
    }

    private fun onBluetoothMessage(message: String) {
        if (message.startsWith("STATE|")) {
            val state = message.removePrefix("STATE|")
            runOnUiThread {
                if (game.load(state)) {
                    selected = -1
                    targets = emptyList()
                    drawBoard()
                }
            }
        }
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
        root.addView(menuButton("لعب محلي على الهاتف") { localWhite = true; game.reset(); showBoard() })
        root.addView(menuButton("إنشاء مباراة Bluetooth") { requestBluetooth("host") })
        root.addView(menuButton("الانضمام لمباراة Bluetooth") { requestBluetooth("join") })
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
        root.addView(menuButton("إعادة المباراة") {
            game.reset(); selected = -1; targets = emptyList(); drawBoard()
            bluetoothLink?.send("STATE|" + game.serialize())
        })
        root.addView(menuButton("القائمة الرئيسية") { bluetoothLink?.close(); bluetoothLink = null; renderHome() })
        setContentView(root)
        drawBoard()
    }

    private fun drawBoard() {
        boardView.removeAllViews()
        val legalTargets = targets.map { it.to }.toSet()
        for (screenRow in 0..7) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (screenCol in 0..7) {
                val index = if (localWhite) screenRow * 8 + screenCol else (7-screenRow) * 8 + (7-screenCol)
                val piece = game.board[index]
                val square = Button(this).apply {
                    text = glyphs[piece] ?: ""
                    textSize = 28f
                    setPadding(0, 0, 0, 0)
                    isAllCaps = false
                    val light = (index / 8 + index % 8) % 2 == 0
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
        if (bluetoothLink != null) status.append(" • Bluetooth")
    }

    private fun onSquare(index: Int) {
        if (bluetoothLink != null && game.whiteToMove != localWhite) return
        if (selected >= 0) {
            val move = targets.firstOrNull { it.to == index }
            if (move != null && game.play(move)) {
                selected = -1
                targets = emptyList()
                bluetoothLink?.send("STATE|" + game.serialize())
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

    override fun onDestroy() {
        bluetoothLink?.close()
        super.onDestroy()
    }
}
