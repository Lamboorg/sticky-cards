package com.lamboorg.stickycards.writing

import kotlin.math.hypot

/** A point in KanjiVG space (0..109). */
data class Pt(val x: Float, val y: Float)

/** Turns KanjiVG stroke paths ("M15.1,31c1.2,0.3 ...") into polylines. */
object SvgPath {
    private val token = Regex("[MmLlHhVvCcSsQqTtZz]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?")

    fun points(d: String, steps: Int = 10): List<Pt> {
        val toks = token.findAll(d).map { it.value }.toList()
        val out = ArrayList<Pt>()
        var i = 0
        var cmd = 'M'
        var x = 0f
        var y = 0f
        var sx = 0f
        var sy = 0f
        var cx = 0f
        var cy = 0f
        var lastCubic = false
        var lastQuad = false
        fun has(n: Int) = i + n <= toks.size && (0 until n).all { k -> !toks[i + k][0].isLetter() }
        fun num(): Float = toks[i++].toFloat()

        while (i < toks.size) {
            val t = toks[i]
            if (t[0].isLetter()) {
                cmd = t[0]
                i++
                if (cmd == 'Z' || cmd == 'z') {
                    x = sx; y = sy
                    out += Pt(x, y)
                    lastCubic = false; lastQuad = false
                }
                continue
            }
            val rel = cmd.isLowerCase()
            when (cmd.uppercaseChar()) {
                'M' -> {
                    if (!has(2)) break
                    var nx = num(); var ny = num()
                    if (rel) { nx += x; ny += y }
                    x = nx; y = ny; sx = x; sy = y
                    out += Pt(x, y)
                    cmd = if (rel) 'l' else 'L'
                    lastCubic = false; lastQuad = false
                }
                'L' -> {
                    if (!has(2)) break
                    var nx = num(); var ny = num()
                    if (rel) { nx += x; ny += y }
                    line(out, x, y, nx, ny)
                    x = nx; y = ny
                    lastCubic = false; lastQuad = false
                }
                'H' -> {
                    if (!has(1)) break
                    var nx = num()
                    if (rel) nx += x
                    line(out, x, y, nx, y)
                    x = nx
                    lastCubic = false; lastQuad = false
                }
                'V' -> {
                    if (!has(1)) break
                    var ny = num()
                    if (rel) ny += y
                    line(out, x, y, x, ny)
                    y = ny
                    lastCubic = false; lastQuad = false
                }
                'C' -> {
                    if (!has(6)) break
                    var x1 = num(); var y1 = num(); var x2 = num(); var y2 = num(); var ex = num(); var ey = num()
                    if (rel) { x1 += x; y1 += y; x2 += x; y2 += y; ex += x; ey += y }
                    cubic(out, x, y, x1, y1, x2, y2, ex, ey, steps)
                    cx = x2; cy = y2; x = ex; y = ey
                    lastCubic = true; lastQuad = false
                }
                'S' -> {
                    if (!has(4)) break
                    val x1 = if (lastCubic) 2 * x - cx else x
                    val y1 = if (lastCubic) 2 * y - cy else y
                    var x2 = num(); var y2 = num(); var ex = num(); var ey = num()
                    if (rel) { x2 += x; y2 += y; ex += x; ey += y }
                    cubic(out, x, y, x1, y1, x2, y2, ex, ey, steps)
                    cx = x2; cy = y2; x = ex; y = ey
                    lastCubic = true; lastQuad = false
                }
                'Q' -> {
                    if (!has(4)) break
                    var qx = num(); var qy = num(); var ex = num(); var ey = num()
                    if (rel) { qx += x; qy += y; ex += x; ey += y }
                    quad(out, x, y, qx, qy, ex, ey, steps)
                    cx = qx; cy = qy; x = ex; y = ey
                    lastQuad = true; lastCubic = false
                }
                'T' -> {
                    if (!has(2)) break
                    val qx = if (lastQuad) 2 * x - cx else x
                    val qy = if (lastQuad) 2 * y - cy else y
                    var ex = num(); var ey = num()
                    if (rel) { ex += x; ey += y }
                    quad(out, x, y, qx, qy, ex, ey, steps)
                    cx = qx; cy = qy; x = ex; y = ey
                    lastQuad = true; lastCubic = false
                }
                else -> i++
            }
        }
        return out
    }

    private fun line(out: MutableList<Pt>, x0: Float, y0: Float, x1: Float, y1: Float) {
        if (out.isEmpty()) out += Pt(x0, y0)
        out += Pt(x1, y1)
    }

    private fun cubic(
        out: MutableList<Pt>, x0: Float, y0: Float, x1: Float, y1: Float,
        x2: Float, y2: Float, x3: Float, y3: Float, steps: Int,
    ) {
        if (out.isEmpty()) out += Pt(x0, y0)
        for (s in 1..steps) {
            val t = s.toFloat() / steps
            val u = 1 - t
            val px = u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3
            val py = u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3
            out += Pt(px, py)
        }
    }

    private fun quad(out: MutableList<Pt>, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, steps: Int) {
        if (out.isEmpty()) out += Pt(x0, y0)
        for (s in 1..steps) {
            val t = s.toFloat() / steps
            val u = 1 - t
            out += Pt(u * u * x0 + 2 * u * t * x1 + t * t * x2, u * u * y0 + 2 * u * t * y1 + t * t * y2)
        }
    }
}

/** Decides whether a hand-drawn stroke matches the expected KanjiVG stroke. */
object StrokeMatch {
    data class Tol(val mean: Float, val ends: Float)

    /** 手書きの時の正確さ: 0 低い, 1 普通, 2 高い */
    fun tol(accuracy: Int) = when (accuracy) {
        0 -> Tol(20f, 30f)
        1 -> Tol(15f, 22f)
        else -> Tol(11f, 16f)
    }

    fun dist(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

    fun length(p: List<Pt>): Float {
        var l = 0f
        for (i in 1 until p.size) l += dist(p[i - 1], p[i])
        return l
    }

    fun resample(p: List<Pt>, n: Int): List<Pt> {
        if (p.isEmpty()) return emptyList()
        if (p.size == 1) return List(n) { p[0] }
        val total = length(p)
        if (total <= 0f) return List(n) { p[0] }
        val step = total / (n - 1)
        val out = ArrayList<Pt>(n)
        out += p[0]
        var acc = 0f
        var prev = p[0]
        var i = 1
        while (i < p.size && out.size < n) {
            val cur = p[i]
            val d = dist(prev, cur)
            if (d > 0f && acc + d >= step) {
                val t = (step - acc) / d
                val q = Pt(prev.x + t * (cur.x - prev.x), prev.y + t * (cur.y - prev.y))
                out += q
                prev = q
                acc = 0f
            } else {
                acc += d
                prev = cur
                i++
            }
        }
        while (out.size < n) out += p.last()
        return out
    }

    fun matches(user: List<Pt>, target: List<Pt>, accuracy: Int): Boolean {
        if (target.isEmpty() || user.isEmpty()) return false
        val t = tol(accuracy)
        val lt = length(target)
        val lu = length(user)
        if (lu < 3f) {
            // a tap only counts for tiny dot strokes
            return lt < 14f && dist(user.first(), target.first()) < t.ends
        }
        val n = 24
        val a = resample(user, n)
        val b = resample(target, n)
        if (dist(a.first(), b.first()) > t.ends) return false
        if (dist(a.last(), b.last()) > t.ends) return false
        var sum = 0f
        for (k in 0 until n) sum += dist(a[k], b[k])
        if (sum / n > t.mean) return false
        if (lt > 15f) {
            val dx1 = a.last().x - a.first().x
            val dy1 = a.last().y - a.first().y
            val dx2 = b.last().x - b.first().x
            val dy2 = b.last().y - b.first().y
            if (dx1 * dx2 + dy1 * dy2 <= 0f) return false
        }
        // much too long (scribbles) or far too short is wrong even if the ends land
        if (lu > lt * 2.2f + t.ends || lu < lt * 0.35f - 4f) return false
        return true
    }
}
