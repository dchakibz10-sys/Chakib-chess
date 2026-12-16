package com.example.chesshelper

import kotlin.math.abs
import kotlin.math.max

class Pos(
    val b: IntArray,
    val side: Int,
    val wk: Boolean,
    val wq: Boolean,
    val bk: Boolean,
    val bq: Boolean,
    val ep: Int
)

class MoveList {
    val a = IntArray(256)
    var n = 0
    fun add(m: Int) {
        a[n] = m
        n++
    }
}

object Engine {
    class Hint(val fr: Int, val fc: Int, val tr: Int, val tc: Int, val name: String)

    private val VAL = intArrayOf(0, 100, 320, 330, 500, 900, 0)
    private val KN_DR = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
    private val KN_DC = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)
    private val KG_DR = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
    private val KG_DC = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
    private val DG_DR = intArrayOf(-1, -1, 1, 1)
    private val DG_DC = intArrayOf(-1, 1, -1, 1)
    private val OR_DR = intArrayOf(-1, 1, 0, 0)
    private val OR_DC = intArrayOf(0, 0, -1, 1)
    private const val MATE = 100000
    private const val INF = 1000000

    private var deadline = 0L
    private var nodes = 0L
    private var stopped = false

    private fun enc(f: Int, t: Int, p: Int): Int = f or (t shl 6) or (p shl 12)

    private fun attacked(b: IntArray, sq: Int, by: Int): Boolean {
        val r = sq / 8
        val c = sq % 8
        val pr = if (by == 1) r + 1 else r - 1
        if (pr in 0..7) {
            if (c - 1 >= 0 && b[pr * 8 + c - 1] == by) return true
            if (c + 1 <= 7 && b[pr * 8 + c + 1] == by) return true
        }
        for (k in 0 until 8) {
            val rr = r + KN_DR[k]
            val cc = c + KN_DC[k]
            if (rr in 0..7 && cc in 0..7 && b[rr * 8 + cc] == by * 2) return true
        }
        for (k in 0 until 8) {
            val rr = r + KG_DR[k]
            val cc = c + KG_DC[k]
            if (rr in 0..7 && cc in 0..7 && b[rr * 8 + cc] == by * 6) return true
        }
        for (k in 0 until 4) {
            var rr = r + DG_DR[k]
            var cc = c + DG_DC[k]
            while (rr in 0..7 && cc in 0..7) {
                val x = b[rr * 8 + cc]
                if (x != 0) {
                    if (x == by * 3 || x == by * 5) return true
                    break
                }
                rr += DG_DR[k]
                cc += DG_DC[k]
            }
        }
        for (k in 0 until 4) {
            var rr = r + OR_DR[k]
            var cc = c + OR_DC[k]
            while (rr in 0..7 && cc in 0..7) {
                val x = b[rr * 8 + cc]
                if (x != 0) {
                    if (x == by * 4 || x == by * 5) return true
                    break
                }
                rr += OR_DR[k]
                cc += OR_DC[k]
            }
        }
        return false
    }

    private fun addPawnMove(ml: MoveList, fr: Int, to: Int, promo: Boolean) {
        if (promo) {
            ml.add(enc(fr, to, 5))
            ml.add(enc(fr, to, 4))
            ml.add(enc(fr, to, 3))
            ml.add(enc(fr, to, 2))
        } else {
            ml.add(enc(fr, to, 0))
        }
    }

    private fun slide(
        b: IntArray, side: Int, sq: Int, r: Int, c: Int,
        drs: IntArray, dcs: IntArray, ml: MoveList
    ) {
        for (k in 0 until 4) {
            var rr = r + drs[k]
            var cc = c + dcs[k]
            while (rr in 0..7 && cc in 0..7) {
                val x = b[rr * 8 + cc]
                if (x == 0) {
                    ml.add(enc(sq, rr * 8 + cc, 0))
                } else {
                    if ((x > 0) != (side == 1)) ml.add(enc(sq, rr * 8 + cc, 0))
                    break
                }
                rr += drs[k]
                cc += dcs[k]
            }
        }
    }

    private fun gen(p: Pos): MoveList {
        val b = p.b
        val side = p.side
        val ml = MoveList()
        for (sq in 0 until 64) {
            val pc = b[sq]
            if (pc == 0) continue
            if ((pc > 0) != (side == 1)) continue
            val t = abs(pc)
            val r = sq / 8
            val c = sq % 8
            if (t == 1) {
                val d = if (side == 1) -1 else 1
                val start = if (side == 1) 6 else 1
                val last = if (side == 1) 0 else 7
                val r1 = r + d
                if (r1 in 0..7) {
                    if (b[r1 * 8 + c] == 0) {
                        addPawnMove(ml, sq, r1 * 8 + c, r1 == last)
                        if (r == start && b[(r + 2 * d) * 8 + c] == 0) {
                            ml.add(enc(sq, (r + 2 * d) * 8 + c, 0))
                        }
                    }
                    for (k in 0 until 2) {
                        val dc = if (k == 0) -1 else 1
                        val c1 = c + dc
                        if (c1 in 0..7) {
                            val to = r1 * 8 + c1
                            if (b[to] != 0 && (b[to] > 0) != (side == 1)) {
                                addPawnMove(ml, sq, to, r1 == last)
                            } else if (b[to] == 0 && to == p.ep) {
                                ml.add(enc(sq, to, 0))
                            }
                        }
                    }
                }
            } else if (t == 2 || t == 6) {
                val drs = if (t == 2) KN_DR else KG_DR
                val dcs = if (t == 2) KN_DC else KG_DC
                for (k in 0 until 8) {
                    val rr = r + drs[k]
                    val cc = c + dcs[k]
                    if (rr in 0..7 && cc in 0..7) {
                        val x = b[rr * 8 + cc]
                        if (x == 0 || (x > 0) != (side == 1)) ml.add(enc(sq, rr * 8 + cc, 0))
                    }
                }
                if (t == 6) {
                    if (side == 1 && sq == 60) {
                        if (p.wk && b[61] == 0 && b[62] == 0 && b[63] == 4 &&
                            !attacked(b, 60, -1) && !attacked(b, 61, -1) && !attacked(b, 62, -1)
                        ) ml.add(enc(60, 62, 0))
                        if (p.wq && b[57] == 0 && b[58] == 0 && b[59] == 0 && b[56] == 4 &&
                            !attacked(b, 60, -1) && !attacked(b, 59, -1) && !attacked(b, 58, -1)
                        ) ml.add(enc(60, 58, 0))
                    }
                    if (side == -1 && sq == 4) {
                        if (p.bk && b[5] == 0 && b[6] == 0 && b[7] == -4 &&
                            !attacked(b, 4, 1) && !attacked(b, 5, 1) && !attacked(b, 6, 1)
                        ) ml.add(enc(4, 6, 0))
                        if (p.bq && b[1] == 0 && b[2] == 0 && b[3] == 0 && b[0] == -4 &&
                            !attacked(b, 4, 1) && !attacked(b, 3, 1) && !attacked(b, 2, 1)
                        ) ml.add(enc(4, 2, 0))
                    }
                }
            } else {
                if (t == 3 || t == 5) slide(b, side, sq, r, c, DG_DR, DG_DC, ml)
                if (t == 4 || t == 5) slide(b, side, sq, r, c, OR_DR, OR_DC, ml)
            }
        }
        return ml
    }

    private fun make(p: Pos, m: Int): Pos {
        val fr = m and 63
        val to = (m shr 6) and 63
        val promo = (m shr 12) and 7
        val b = p.b.copyOf()
        val pc = b[fr]
        val t = abs(pc)
        val side = p.side
        var ep = -1
        if (t == 1 && p.ep >= 0 && to == p.ep && fr % 8 != to % 8 && b[to] == 0) {
            b[to + (if (side == 1) 8 else -8)] = 0
        }
        b[to] = if (promo != 0) side * promo else pc
        b[fr] = 0
        if (t == 1 && abs(to - fr) == 16) ep = (fr + to) / 2
        if (t == 6 && abs(to - fr) == 2) {
            if (to > fr) {
                b[to - 1] = b[to + 1]
                b[to + 1] = 0
            } else {
                b[to + 1] = b[to - 2]
                b[to - 2] = 0
            }
        }
        var wk = p.wk
        var wq = p.wq
        var bk = p.bk
        var bq = p.bq
        if (t == 6) {
            if (side == 1) {
                wk = false
                wq = false
            } else {
                bk = false
                bq = false
            }
        }
        if (fr == 63 || to == 63) wk = false
        if (fr == 56 || to == 56) wq = false
        if (fr == 7 || to == 7) bk = false
        if (fr == 0 || to == 0) bq = false
        return Pos(b, -side, wk, wq, bk, bq, ep)
    }

    private fun inCheck(b: IntArray, side: Int): Boolean {
        var ks = -1
        for (i in 0 until 64) {
            if (b[i] == side * 6) {
                ks = i
                break
            }
        }
        if (ks < 0) return false
        return attacked(b, ks, -side)
    }

    private fun orderKey(b: IntArray, m: Int): Int {
        val fr = m and 63
        val to = (m shr 6) and 63
        val promo = (m shr 12) and 7
        var victim = abs(b[to])
        if (victim == 0 && abs(b[fr]) == 1 && fr % 8 != to % 8) victim = 1
        var sc = 0
        if (victim != 0) sc = VAL[victim] * 10 - abs(b[fr]) + 1000
        if (promo != 0) sc += VAL[promo]
        return sc
    }

    private fun sortMoves(b: IntArray, ml: MoveList) {
        val n = ml.n
        val keys = IntArray(n)
        for (i in 0 until n) keys[i] = orderKey(b, ml.a[i])
        for (i in 1 until n) {
            val km = ml.a[i]
            val kk = keys[i]
            var j = i - 1
            while (j >= 0 && keys[j] < kk) {
                keys[j + 1] = keys[j]
                ml.a[j + 1] = ml.a[j]
                j--
            }
            keys[j + 1] = kk
            ml.a[j + 1] = km
        }
    }

    private fun evaluate(b: IntArray): Int {
        var queens = 0
        for (i in 0 until 64) {
            if (abs(b[i]) == 5) queens++
        }
        var s = 0
        for (sq in 0 until 64) {
            val pc = b[sq]
            if (pc == 0) continue
            val t = abs(pc)
            val white = pc > 0
            val r = sq / 8
            val c = sq % 8
            var v = VAL[t]
            val cd = max(abs(2 * r - 7), abs(2 * c - 7))
            if (t == 1) {
                val adv = if (white) 6 - r else r - 1
                v += adv * 8
                if (adv >= 1 && (c == 3 || c == 4)) v += 12
            } else if (t == 2) {
                v += (7 - cd) * 6
            } else if (t == 3) {
                v += (7 - cd) * 3
            } else if (t == 6) {
                if (queens > 0) {
                    val back = if (white) 7 else 0
                    if (r == back) {
                        v += 15
                        if (c == 1 || c == 2 || c == 6) v += 25
                    } else {
                        v -= 20
                    }
                } else {
                    v += (7 - cd) * 5
                }
            }
            s += if (white) v else -v
        }
        return s
    }

    private fun qsearch(p: Pos, alpha0: Int, beta: Int, qd: Int): Int {
        nodes++
        if ((nodes and 1023L) == 0L && System.currentTimeMillis() > deadline) stopped = true
        if (stopped) return 0
        var alpha = alpha0
        val stand = evaluate(p.b) * p.side
        if (stand >= beta) return stand
        if (stand > alpha) alpha = stand
        if (qd >= 6) return alpha
        val ml = gen(p)
        sortMoves(p.b, ml)
        for (i in 0 until ml.n) {
            val m = ml.a[i]
            if (orderKey(p.b, m) <= 0) break
            val np = make(p, m)
            if (inCheck(np.b, p.side)) continue
            val s = -qsearch(np, -beta, -alpha, qd + 1)
            if (stopped) return 0
            if (s >= beta) return s
            if (s > alpha) alpha = s
        }
        return alpha
    }

    private fun search(p: Pos, depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
        nodes++
        if ((nodes and 1023L) == 0L && System.currentTimeMillis() > deadline) stopped = true
        if (stopped) return 0
        if (depth <= 0) return qsearch(p, alpha0, beta, 0)
        var alpha = alpha0
        val ml = gen(p)
        sortMoves(p.b, ml)
        var legal = 0
        for (i in 0 until ml.n) {
            val np = make(p, ml.a[i])
            if (inCheck(np.b, p.side)) continue
            legal++
            val s = -search(np, depth - 1, -beta, -alpha, ply + 1)
            if (stopped) return 0
            if (s >= beta) return s
            if (s > alpha) alpha = s
        }
        if (legal == 0) {
            return if (inCheck(p.b, p.side)) -MATE + ply else 0
        }
        return alpha
    }

    private fun bestMove(p: Pos, ms: Long): Int {
        deadline = System.currentTimeMillis() + ms
        stopped = false
        nodes = 0L
        val all = gen(p)
        sortMoves(p.b, all)
        val root = ArrayList<Int>()
        for (i in 0 until all.n) {
            val m = all.a[i]
            if (!inCheck(make(p, m).b, p.side)) root.add(m)
        }
        if (root.isEmpty()) return -1
        var best = root[0]
        for (d in 1..6) {
            var alpha = -INF
            var bt = -1
            var bsc = -INF
            for (m in root) {
                val s = -search(make(p, m), d - 1, -INF, -alpha, 1)
                if (stopped) break
                if (s > bsc) {
                    bsc = s
                    bt = m
                }
                if (s > alpha) alpha = s
            }
            if (stopped) break
            best = bt
            root.remove(bt)
            root.add(0, bt)
            if (bsc > MATE - 100) break
        }
        return best
    }

    fun bestFromRows(rows: List<String>, flipped: Boolean, ms: Long): Hint? {
        if (rows.size != 8) return null
        val b = IntArray(64)
        for (sr in 0 until 8) {
            val row = rows[sr]
            if (row.length != 8) return null
            for (sc in 0 until 8) {
                val ch = row[sc]
                if (ch == '.') continue
                val r = if (flipped) 7 - sr else sr
                val c = if (flipped) 7 - sc else sc
                val v = when (ch.lowercaseChar()) {
                    'p' -> 1
                    'n' -> 2
                    'b' -> 3
                    'r' -> 4
                    'q' -> 5
                    'k' -> 6
                    else -> 0
                }
                if (v == 0) continue
                b[r * 8 + c] = if (ch.isUpperCase()) v else -v
            }
        }
        var wks = 0
        var bks = 0
        for (i in 0 until 64) {
            if (b[i] == 6) wks++
            if (b[i] == -6) bks++
        }
        if (wks != 1 || bks != 1) return null
        val side = if (flipped) -1 else 1
        val wk = b[60] == 6 && b[63] == 4
        val wq = b[60] == 6 && b[56] == 4
        val bk = b[4] == -6 && b[7] == -4
        val bq = b[4] == -6 && b[0] == -4
        val p = Pos(b, side, wk, wq, bk, bq, -1)
        val m = bestMove(p, ms)
        if (m < 0) return null
        val fr = m and 63
        val to = (m shr 6) and 63
        val promo = (m shr 12) and 7
        val files = "abcdefgh"
        var name = "${files[fr % 8]}${8 - fr / 8}${files[to % 8]}${8 - to / 8}"
        if (promo != 0) name += "=Q"
        var fRow = fr / 8
        var fCol = fr % 8
        var tRow = to / 8
        var tCol = to % 8
        if (flipped) {
            fRow = 7 - fRow
            fCol = 7 - fCol
            tRow = 7 - tRow
            tCol = 7 - tCol
        }
        return Hint(fRow, fCol, tRow, tCol, name)
    }
}
