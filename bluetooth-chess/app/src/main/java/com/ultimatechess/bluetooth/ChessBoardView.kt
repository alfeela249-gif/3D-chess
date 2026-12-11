package com.ultimatechess.bluetooth

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

class ChessBoardView(context: Context, private val onSquareTap: (Int) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pieces = CharArray(64) { '.' }
    private var whiteAtBottom = true
    private var selected = -1
    private var targets = emptySet<Int>()

    fun update(board: CharArray, whiteBottom: Boolean, selectedSquare: Int, legalTargets: Set<Int>) {
        pieces = board.copyOf()
        whiteAtBottom = whiteBottom
        selected = selectedSquare
        targets = legalTargets
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = min(width.toFloat(), height.toFloat())
        val left = (width - side) / 2f
        val top = (height - side) / 2f
        val frame = side * .055f
        val boardInset = frame * .92f
        val boardSide = side - boardInset * 2f
        val cell = boardSide / 8f
        paint.shader = LinearGradient(left, top, left + side, top + side,
            intArrayOf(Color.rgb(89, 43, 20), Color.rgb(183, 112, 48), Color.rgb(76, 35, 17)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(left, top, left + side, top + side, paint)
        paint.shader = null
        // Layered polished wooden frame with a warm golden inner bevel.
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(left, top, left + side, top + side,
            intArrayOf(Color.rgb(72, 34, 16), Color.rgb(190, 126, 53), Color.rgb(91, 43, 19)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(left + frame*.12f, top + frame*.12f, left + side - frame*.12f, top + side - frame*.12f, paint)
        paint.shader = null
        paint.color = Color.rgb(247, 218, 151)
        canvas.drawRect(left + frame*.48f, top + frame*.48f, left + side-frame*.48f, top + side-frame*.48f, paint)
        paint.color = Color.rgb(91, 48, 24)
        canvas.drawRect(left + boardInset*.78f, top + boardInset*.78f, left + side-boardInset*.78f, top + side-boardInset*.78f, paint)
        for (r in 0..7) for (c in 0..7) {
            val x = left + boardInset + c * cell
            val y = top + boardInset + r * cell
            val s = cell
            val index = if (whiteAtBottom) r * 8 + c else (7-r) * 8 + (7-c)
            val light = ((index / 8) + (index % 8)) % 2 == 0
            val base = if (light) Color.rgb(236, 207, 133) else Color.rgb(137, 66, 31)
            paint.shader = LinearGradient(x, y, x + s, y + s,
                if (light) intArrayOf(Color.rgb(255, 231, 166), base, Color.rgb(204, 163, 91))
                else intArrayOf(Color.rgb(172, 91, 48), base, Color.rgb(99, 43, 22)), null, Shader.TileMode.CLAMP)
            canvas.drawRect(x, y, x + s, y + s, paint)
            paint.shader = null
            // Fine horizontal wood grain.
            paint.color = if (light) 0x18FFFFFF else 0x18702D12
            paint.strokeWidth = 1f
            for (g in 1..5) {
                val gy = y + s * g / 6f
                canvas.drawLine(x + s*.08f, gy, x + s*.92f, gy + (g%2)*1.2f, paint)
            }
            if (index == selected || index in targets) {
                paint.color = if (index == selected) 0x8874B9D1.toInt() else 0x665A9D55
                canvas.drawRect(x, y, x+s, y+s, paint)
            }
            val piece = pieces[index]
            if (piece != '.') drawPiece(canvas, x + s/2f, y + s/2f, s*.78f, piece.isUpperCase(), piece.uppercaseChar())
        }
        paint.color = Color.rgb(255, 225, 157)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(1f, frame * .075f)
        canvas.drawRect(left + boardInset*.62f, top + boardInset*.62f, left + side-boardInset*.62f, top + side-boardInset*.62f, paint)
        paint.color = Color.rgb(79, 37, 18)
        paint.strokeWidth = maxOf(1f, frame * .055f)
        canvas.drawRect(left + frame*.24f, top + frame*.24f, left + side-frame*.24f, top + side-frame*.24f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawPiece(canvas: Canvas, cx: Float, cy: Float, size: Float, ivory: Boolean, type: Char) {
        val dark = if (ivory) Color.rgb(65, 48, 31) else Color.rgb(8, 10, 15)
        val mid = if (ivory) Color.rgb(224, 205, 163) else Color.rgb(40, 43, 52)
        val bright = if (ivory) Color.rgb(255, 246, 216) else Color.rgb(119, 124, 137)
        val unit = size / 100f
        fun p(v: Float) = v * unit
        fun p(v: Int) = v * unit
        paint.color = 0x66000000
        canvas.drawOval(cx-p(36), cy+p(29), cx+p(38), cy+p(43), paint)
        paint.shader = LinearGradient(cx-p(35), cy+p(25), cx+p(35), cy+p(43), intArrayOf(bright, mid, dark), null, Shader.TileMode.CLAMP)
        canvas.drawOval(cx-p(36), cy+p(25), cx+p(36), cy+p(39), paint)
        paint.shader = null
        val body = Path()
        body.moveTo(cx-p(31), cy+p(26)); body.lineTo(cx-p(23), cy+p(17))
        body.lineTo(cx-p(13), cy-p(5)); body.lineTo(cx-p(9), cy-p(18))
        body.lineTo(cx+p(9), cy-p(18)); body.lineTo(cx+p(13), cy-p(5))
        body.lineTo(cx+p(23), cy+p(17)); body.lineTo(cx+p(31), cy+p(26)); body.close()
        paint.shader = LinearGradient(cx-p(25), cy, cx+p(25), cy, intArrayOf(dark, bright, mid, dark), null, Shader.TileMode.CLAMP)
        canvas.drawPath(body, paint)
        paint.shader = null
        paint.color = bright
        paint.strokeWidth = p(2)
        canvas.drawLine(cx-p(22), cy+p(18), cx+p(22), cy+p(18), paint)
        when (type) {
            'P' -> {
                paint.shader = LinearGradient(cx-p(12),cy-p(35),cx+p(12),cy-p(10),intArrayOf(bright,mid,dark),null,Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, cy-p(27), p(12), paint); paint.shader = null
            }
            'R' -> {
                paint.shader = LinearGradient(cx-p(25),cy-p(43),cx+p(25),cy-p(25),intArrayOf(bright,mid,dark),null,Shader.TileMode.CLAMP)
                canvas.drawRect(cx-p(24),cy-p(42),cx+p(24),cy-p(22),paint); paint.shader=null
                for (i in -2..2) if (i%2==0) canvas.drawRect(cx+p(i*9-5),cy-p(48),cx+p(i*9+5),cy-p(37),paint)
            }
            'N' -> {
                val horse=Path().apply {
                    moveTo(cx-p(20),cy-p(20)); lineTo(cx-p(25),cy-p(42)); lineTo(cx-p(8),cy-p(62))
                    lineTo(cx+p(9),cy-p(68)); lineTo(cx+p(25),cy-p(53)); lineTo(cx+p(18),cy-p(32))
                    lineTo(cx+p(27),cy-p(20)); close()
                }
                paint.shader=LinearGradient(cx-p(20),cy-p(55),cx+p(20),cy-p(20),intArrayOf(bright,mid,dark),null,Shader.TileMode.CLAMP)
                canvas.drawPath(horse,paint); paint.shader=null
                paint.color=dark; canvas.drawCircle(cx+p(8),cy-p(51),p(2.8f),paint)
                paint.color=bright; canvas.drawLine(cx-p(12),cy-p(35),cx+p(10),cy-p(38),paint)
            }
            'B' -> {
                paint.shader=LinearGradient(cx-p(15),cy-p(58),cx+p(15),cy-p(15),intArrayOf(bright,mid,dark),null,Shader.TileMode.CLAMP)
                canvas.drawOval(cx-p(15),cy-p(59),cx+p(15),cy-p(13),paint); paint.shader=null
                paint.color=dark; canvas.drawLine(cx-p(6),cy-p(51),cx+p(7),cy-p(30),paint)
                canvas.drawCircle(cx,cy-p(62),p(4),paint)
            }
            'Q' -> {
                canvas.drawCircle(cx,cy-p(52),p(10),paint)
                val crown=Path().apply { moveTo(cx-p(28),cy-p(25)); lineTo(cx-p(23),cy-p(52)); lineTo(cx-p(10),cy-p(39)); lineTo(cx,cy-p(60)); lineTo(cx+p(10),cy-p(39)); lineTo(cx+p(23),cy-p(52)); lineTo(cx+p(28),cy-p(25)); close() }
                paint.shader=LinearGradient(cx-p(20),cy-p(55),cx+p(20),cy-p(25),intArrayOf(bright,mid,dark),null,Shader.TileMode.CLAMP)
                canvas.drawPath(crown,paint); paint.shader=null
            }
            'K' -> {
                paint.shader=LinearGradient(cx-p(18),cy-p(60),cx+p(18),cy-p(18),intArrayOf(bright,mid,dark),null,Shader.TileMode.CLAMP)
                canvas.drawOval(cx-p(18),cy-p(47),cx+p(18),cy-p(12),paint); paint.shader=null
                paint.color=bright; canvas.drawRect(cx-p(3),cy-p(70),cx+p(3),cy-p(45),paint)
                canvas.drawRect(cx-p(12),cy-p(63),cx+p(12),cy-p(57),paint)
            }
        }
        paint.shader = null
        paint.color = if (ivory) 0x99FFFFFF.toInt() else 0x66FFFFFF
        paint.strokeWidth = p(1.8f)
        canvas.drawLine(cx-p(25),cy+p(27),cx-p(12),cy+p(29),paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val side = min(width.toFloat(), height.toFloat())
            val left = (width-side)/2f
            val top = (height-side)/2f
            val frame = side * .055f
            val inset = frame * .92f
            val cell = (side - inset * 2f) / 8f
            val col = ((event.x-left-inset)/cell).toInt()
            val row = ((event.y-top-inset)/cell).toInt()
            if (row in 0..7 && col in 0..7) {
                val index = if (whiteAtBottom) row*8+col else (7-row)*8+(7-col)
                onSquareTap(index)
            }
            performClick()
            return true
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
