package com.example.chesshelper

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

class BoardReader {
    private val G = 10
    private var templates: Map<Char, FloatArray>? = null

    var top = 0
        private set
    var sq = 0
        private set
    var flipped = false
        private set

    val learned: Boolean get() = templates != null

    private class Cell(val mask: FloatArray, val cover: Float, val lum: Float)

    private fun dist(a: Int, b: Int): Int =
        abs(Color.red(a) - Color.red(b)) +
            abs(Color.green(a) - Color.green(b)) +
            abs(Color.blue(a) - Color.blue(b))

    private fun lum(p: Int): Float =
        0.3f * Color.red(p) + 0.59f * Color.green(p) + 0.11f * Color.blue(p)

    private fun looksLikeRow(b: Bitmap, y: Int): Boolean {
        if (y >= b.height) return false
        val l = FloatArray(8)
        for (c in 0 until 8) {
            val x = c * sq + sq - 12
            if (x >= b.width) return false
            l[c] = lum(b.getPixel(x, y))
            if (l[c] < 110f || l[c] > 240f) return false
        }
        var diff = 0
        for (c in 0 until 7) {
            if (abs(l[c] - l[c + 1]) > 30f) diff++
        }
        return diff >= 5
    }

    fun findBoard(b: Bitmap, w: Int): Boolean {
        sq = w / 8
        val maxY = b.height - 8 * sq
        var y = 0
        while (y <= maxY) {
            if (looksLikeRow(b, y) && looksLikeRow(b, y + sq / 2)) {
                top = y
                return true
            }
            y++
        }
        return false
    }

    private fun read(b: Bitmap, r: Int, c: Int): Cell {
        val x0 = c * sq
        val y0 = top + r * sq
        val bg = b.getPixel(x0 + sq - 10, y0 + 10)
        val ins = sq / 8
        val inner = sq - 2 * ins
        val mask = FloatArray(G * G)
        var total = 0
        var lumSum = 0f
        var lumN = 0
        for (gy in 0 until G) {
            for (gx in 0 until G) {
                var on = 0
                for (j in 0 until 3) {
                    for (i in 0 until 3) {
                        val px = x0 + ins + (gx * 3 + i) * inner / (G * 3)
                        val py = y0 + ins + (gy * 3 + j) * inner / (G * 3)
                        val p = b.getPixel(px, py)
                        if (dist(p, bg) > 60) {
                            on++
                            lumSum += lum(p)
                            lumN++
                        }
                    }
                }
                mask[gy * G + gx] = on / 9f
                total += on
            }
        }
        val cover = total / (G * G * 9f)
        val l = if (lumN > 0) lumSum / lumN else 0f
        return Cell(mask, cover, l)
    }

    fun learn(b: Bitmap): Boolean {
        for (r in 2..5) {
            for (c in 0 until 8) {
                if (read(b, r, c).cover > 0.12f) return false
            }
        }
        val bottom = read(b, 7, 0)
        if (bottom.cover < 0.18f) return false
        flipped = bottom.lum <= 125f
        val start = if (!flipped) {
            arrayOf("rnbqkbnr", "pppppppp", "", "", "", "", "PPPPPPPP", "RNBQKBNR")
        } else {
            arrayOf("RNBKQBNR", "PPPPPPPP", "", "", "", "", "pppppppp", "rnbkqbnr")
        }
        val sum = HashMap<Char, FloatArray>()
        val cnt = HashMap<Char, Int>()
        for (r in listOf(0, 1, 6, 7)) {
            for (c in 0 until 8) {
                val ch = start[r][c].lowercaseChar()
                val cell = read(b, r, c)
                if (cell.cover < 0.18f) return false
                val a = sum.getOrPut(ch) { FloatArray(G * G) }
                for (i in a.indices) a[i] += cell.mask[i]
                cnt[ch] = (cnt[ch] ?: 0) + 1
            }
        }
        val t = HashMap<Char, FloatArray>()
        for ((k, a) in sum) {
            val n = cnt[k] ?: 1
            t[k] = FloatArray(a.size) { a[it] / n }
        }
        templates = t
        return t.size == 6
    }

    fun grid(b: Bitmap): List<String> {
        val t = templates ?: return emptyList()
        val rows = ArrayList<String>()
        for (r in 0 until 8) {
            val sb = StringBuilder()
            for (c in 0 until 8) {
                val cell = read(b, r, c)
                if (cell.cover < 0.18f) {
                    sb.append('.')
                    continue
                }
                var best = Float.MAX_VALUE
                var bt = 'p'
                for ((k, v) in t) {
                    var d = 0f
                    for (i in v.indices) d += abs(v[i] - cell.mask[i])
                    if (d < best) {
                        best = d
                        bt = k
                    }
                }
                sb.append(if (cell.lum > 125f) bt.uppercaseChar() else bt)
            }
            rows.add(sb.toString())
        }
        return rows
    }
}
