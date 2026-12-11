package com.ultimatechess.bluetooth

/**
 * Small self-contained chess rules core.
 * Coordinates: row 0 is rank 8, column 0 is file a.
 * Piece codes: uppercase = White, lowercase = Black.
 */
data class ChessMove(val from: Int, val to: Int, val promotion: Char? = null)

class ChessGame {
    val board: CharArray = CharArray(64) { '.' }
    var whiteToMove = true
        private set
    var lastMove: ChessMove? = null
        private set
    private var wk = true; private var wq = true
    private var bk = true; private var bq = true
    private var enPassant = -1

    init { reset() }

    fun reset() {
        ".".repeat(64).forEachIndexed { i, _ -> board[i] = '.' }
        val back = "rnbqkbnr"
        for (c in 0..7) {
            board[c] = back[c]
            board[8 + c] = 'p'
            board[48 + c] = 'P'
            board[56 + c] = back[c].uppercaseChar()
        }
        whiteToMove = true; wk = true; wq = true; bk = true; bq = true
        enPassant = -1; lastMove = null
    }

    fun legalMoves(from: Int): List<ChessMove> {
        if (from !in 0..63 || board[from] == '.') return emptyList()
        val piece = board[from]
        if (piece.isUpperCase() != whiteToMove) return emptyList()
        return pseudoMoves(from).filter { move ->
            val snapshot = snapshot()
            applyUnchecked(move)
            val safe = !isInCheck(piece.isUpperCase())
            restore(snapshot)
            safe
        }
    }

    fun play(move: ChessMove): Boolean {
        if (isCheckmate() || isStalemate()) return false
        if (move !in legalMoves(move.from)) return false
        applyUnchecked(move)
        whiteToMove = !whiteToMove
        lastMove = move
        return true
    }

    fun allLegalMoves(white: Boolean = whiteToMove): List<ChessMove> {
        val old = whiteToMove
        whiteToMove = white
        val result = (0..63).flatMap { legalMoves(it) }
        whiteToMove = old
        return result
    }

    fun isCheckmate(): Boolean = isInCheck(whiteToMove) && allLegalMoves().isEmpty()
    fun isStalemate(): Boolean = !isInCheck(whiteToMove) && allLegalMoves().isEmpty()
    fun isInCheck(white: Boolean): Boolean {
        val king = if (white) 'K' else 'k'
        val at = board.indexOf(king)
        return at < 0 || isSquareAttacked(at, !white)
    }

    fun serialize(): String = buildString {
        append(if (whiteToMove) 'w' else 'b'); append('|')
        append(if (wk) 'K' else '-'); append(if (wq) 'Q' else '-')
        append(if (bk) 'k' else '-'); append(if (bq) 'q' else '-')
        append('|'); append(if (enPassant >= 0) enPassant else -1); append('|')
        append(String(board))
    }

    fun load(position: String): Boolean = try {
        val p = position.split('|')
        require(p.size == 4 && p[3].length == 64)
        whiteToMove = p[0] == "w"
        wk = p[1][0] == 'K'; wq = p[1][1] == 'Q'
        bk = p[1][2] == 'k'; bq = p[1][3] == 'q'
        enPassant = p[2].toInt()
        p[3].forEachIndexed { i, ch -> board[i] = ch }
        true
    } catch (_: Exception) { false }

    private data class Snapshot(val b: CharArray, val turn: Boolean, val wk: Boolean, val wq: Boolean, val bk: Boolean, val bq: Boolean, val ep: Int)
    private fun snapshot() = Snapshot(board.copyOf(), whiteToMove, wk, wq, bk, bq, enPassant)
    private fun restore(s: Snapshot) {
        s.b.copyInto(board); whiteToMove=s.turn; wk=s.wk; wq=s.wq; bk=s.bk; bq=s.bq; enPassant=s.ep
    }
    private fun inside(r: Int, c: Int) = r in 0..7 && c in 0..7
    private fun own(ch: Char, white: Boolean) = ch != '.' && ch.isUpperCase() == white
    private fun enemy(ch: Char, white: Boolean) = ch != '.' && ch.isUpperCase() != white

    private fun pseudoMoves(from: Int): List<ChessMove> {
        val p = board[from]; val white = p.isUpperCase()
        val r = from / 8; val c = from % 8
        val out = mutableListOf<ChessMove>()
        fun add(rr: Int, cc: Int) {
            if (!inside(rr, cc)) return
            val to = rr * 8 + cc
            if (!own(board[to], white) && board[to].lowercaseChar() != 'k') {
                if (p.lowercaseChar() == 'p' && (rr == 0 || rr == 7))
                    out.add(ChessMove(from, to, if (white) 'Q' else 'q'))
                else out.add(ChessMove(from, to))
            }
        }
        when (p.lowercaseChar()) {
            'p' -> {
                val d = if (white) -1 else 1
                val start = if (white) 6 else 1
                if (inside(r+d,c) && board[(r+d)*8+c] == '.') {
                    add(r+d,c)
                    if (r == start && board[(r+2*d)*8+c] == '.') add(r+2*d,c)
                }
                for (dc in listOf(-1,1)) if (inside(r+d,c+dc)) {
                    val to=(r+d)*8+c+dc
                    if ((enemy(board[to],white) && board[to].lowercaseChar() != 'k') || to == enPassant) out.add(ChessMove(from,to))
                }
            }
            'n' -> for ((dr,dc) in listOf(-2 to -1,-2 to 1,-1 to -2,-1 to 2,1 to -2,1 to 2,2 to -1,2 to 1)) add(r+dr,c+dc)
            'b','r','q' -> {
                val dirs = mutableListOf<Pair<Int,Int>>()
                if (p.lowercaseChar() in listOf('b','q')) dirs.addAll(listOf(-1 to -1,-1 to 1,1 to -1,1 to 1))
                if (p.lowercaseChar() in listOf('r','q')) dirs.addAll(listOf(-1 to 0,1 to 0,0 to -1,0 to 1))
                for ((dr,dc) in dirs) {
                    var rr=r+dr; var cc=c+dc
                    while (inside(rr,cc)) {
                        val to=rr*8+cc
                        if (own(board[to],white)) break
                        if (board[to].lowercaseChar() != 'k') out.add(ChessMove(from,to))
                        if (board[to] != '.') break
                        rr+=dr; cc+=dc
                    }
                }
            }
            'k' -> {
                for (dr in -1..1) for (dc in -1..1) if (dr != 0 || dc != 0) add(r+dr,c+dc)
                if (white && from == 60 && !isSquareAttacked(60,false)) {
                    if (wk && board[61]=='.' && board[62]=='.' && board[63]=='R' && !isSquareAttacked(61,false) && !isSquareAttacked(62,false)) out.add(ChessMove(60,62))
                    if (wq && board[59]=='.' && board[58]=='.' && board[57]=='.' && board[56]=='R' && !isSquareAttacked(59,false) && !isSquareAttacked(58,false)) out.add(ChessMove(60,58))
                }
                if (!white && from == 4 && !isSquareAttacked(4,true)) {
                    if (bk && board[5]=='.' && board[6]=='.' && board[7]=='r' && !isSquareAttacked(5,true) && !isSquareAttacked(6,true)) out.add(ChessMove(4,6))
                    if (bq && board[3]=='.' && board[2]=='.' && board[1]=='.' && board[0]=='r' && !isSquareAttacked(3,true) && !isSquareAttacked(2,true)) out.add(ChessMove(4,2))
                }
            }
        }
        return out
    }

    private fun isSquareAttacked(square: Int, byWhite: Boolean): Boolean {
        val tr=square/8; val tc=square%8
        for (i in 0..63) {
            val p=board[i]; if (p=='.' || p.isUpperCase()!=byWhite) continue
            val r=i/8; val c=i%8; val dr=tr-r; val dc=tc-c
            when (p.lowercaseChar()) {
                'p' -> if (dr == (if (byWhite) -1 else 1) && kotlin.math.abs(dc)==1) return true
                'n' -> if ((kotlin.math.abs(dr)==2 && kotlin.math.abs(dc)==1)||(kotlin.math.abs(dr)==1 && kotlin.math.abs(dc)==2)) return true
                'k' -> if (kotlin.math.max(kotlin.math.abs(dr),kotlin.math.abs(dc))==1) return true
                'b','r','q' -> {
                    val diagonal=kotlin.math.abs(dr)==kotlin.math.abs(dc) && dr!=0
                    val straight=(dr==0) xor (dc==0)
                    val matches = when(p.lowercaseChar()) { 'b' -> diagonal; 'r' -> straight; else -> diagonal || straight }
                    if (matches) {
                        val sr=dr.compareTo(0); val sc=dc.compareTo(0)
                        var rr=r+sr; var cc=c+sc; var clear=true
                        while (rr!=tr || cc!=tc) { if (board[rr*8+cc]!='.') { clear=false; break }; rr+=sr; cc+=sc }
                        if (clear) return true
                    }
                }
            }
        }
        return false
    }

    private fun applyUnchecked(m: ChessMove) {
        val p=board[m.from]; val target=board[m.to]
        if (p=='K') { wk=false; wq=false }; if (p=='k') { bk=false; bq=false }
        if (m.from==63 || m.to==63) wk=false
        if (m.from==56 || m.to==56) wq=false
        if (m.from==7 || m.to==7) bk=false
        if (m.from==0 || m.to==0) bq=false
        if (p.lowercaseChar()=='p' && m.to==enPassant && target=='.') board[if (p.isUpperCase()) m.to+8 else m.to-8]='.'
        board[m.to]=m.promotion ?: p; board[m.from]='.'
        if (p=='K' && m.from==60 && m.to==62) { board[61]=board[63]; board[63]='.' }
        if (p=='K' && m.from==60 && m.to==58) { board[59]=board[56]; board[56]='.' }
        if (p=='k' && m.from==4 && m.to==6) { board[5]=board[7]; board[7]='.' }
        if (p=='k' && m.from==4 && m.to==2) { board[3]=board[0]; board[0]='.' }
        enPassant=if (p.lowercaseChar()=='p' && kotlin.math.abs(m.to-m.from)==16) (m.to+m.from)/2 else -1
    }
}
