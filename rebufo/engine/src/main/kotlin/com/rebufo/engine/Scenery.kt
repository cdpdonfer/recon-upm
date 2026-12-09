package com.rebufo.engine

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Ambientación visual de cada circuito. */
enum class Theme(
    val ground: Long,
    val groundAlt: Long,
    val urban: Boolean,
    val trees: Int,
    val buildings: Int,
) {
    MONACO(0xFFD8CDB8, 0xFFCFC2AA, urban = true, trees = 90, buildings = 260),
    SILVERSTONE(0xFF4F8F3C, 0xFF5A9A45, urban = false, trees = 260, buildings = 18),
    MADRING(0xFFB9BDB5, 0xFF8FA77A, urban = true, trees = 170, buildings = 120),
    JARAMA(0xFFC8A46A, 0xFFBE9A5F, urban = false, trees = 150, buildings = 10),
}

/**
 * Agua definida sobre los puntos del trazado: polígono desde el punto [from] al [to]
 * (siguiendo la pista) y cerrado recto ([toEdge] = null) o prolongado hasta un borde del mapa.
 */
data class WaterDef(val from: Int, val to: Int, val toEdge: Edge? = null)

enum class Edge { TOP, BOTTOM, LEFT, RIGHT }

data class Tree(val x: Double, val y: Double, val r: Double, val kind: Int)
data class Building(val x: Double, val y: Double, val w: Double, val h: Double, val angle: Double, val color: Long, val roof: Long)
data class Boat(val x: Double, val y: Double, val angle: Double, val len: Double)
/** Franja junto a la pista entre los segmentos [from]..[to]; [side] = +1 izquierda, −1 derecha. */
data class Strip(val from: Int, val to: Int, val side: Int)

class Scene(
    val theme: Theme,
    val waters: List<List<Pt>>,
    val boats: List<Boat>,
    val trees: List<Tree>,
    val buildings: List<Building>,
    val stands: List<Strip>,
    val gravel: List<Strip>,
    val pit: Strip,
    /** Límites del dibujo (x0, y0, x1, y1). */
    val bounds: DoubleArray,
)

object Scenery {

    fun build(t: Track): Scene {
        val def = t.def
        val theme = def.theme
        val rnd = Random(def.id.hashCode().toLong() * 31 + 7)
        val w = t.laneWidth
        val half = w * 1.5
        val b = t.bounds().let { doubleArrayOf(it[0] - w * 6, it[1] - w * 6, it[2] + w * 6, it[3] + w * 6) }

        // --------------------------------------------------- agua
        val waters = def.waters.map { wd -> waterPolygon(t, wd, b) }

        // --------------------------------------------------- boxes: lado interior de la recta de meta
        val pitLen = max(8, t.n / 14)
        val pitSide = listOf(1, -1).maxBy { side -> clearance(t, Math.floorMod(-pitLen / 2, t.n), pitLen / 2, side, half + w * 3.8) }
        val pit = Strip(Math.floorMod(-pitLen / 2, t.n), pitLen / 2, pitSide)

        // --------------------------------------------------- gradas
        val stands = ArrayList<Strip>()
        stands += Strip(Math.floorMod(-pitLen / 2, t.n), pitLen / 2, -pitSide)
        t.corners.sortedByDescending { it.stops * 100 + it.length(t.n) }.take(4).forEach { c ->
            val side = -turnSide(t, c)
            stands += Strip(c.start, c.end, side)
        }

        // --------------------------------------------------- grava en el exterior de las curvas lentas
        val gravel = if (theme.urban) emptyList() else t.corners.filter { it.stops >= 2 || it.length(t.n) >= 6 }
            .map { Strip(it.start, (it.end + 2) % t.n, -turnSide(t, it)) }

        // --------------------------------------------------- muestreo de la línea central para distancias
        val samples = (0..t.n).map { Pt(t.cx[it], t.cy[it]) }
        fun trackDist(x: Double, y: Double): Double {
            var best = Double.MAX_VALUE
            for (i in 0 until t.n) best = min(best, segDist(x, y, samples[i], samples[i + 1]))
            return best
        }
        fun inWater(x: Double, y: Double) = waters.any { pointInPolygon(x, y, it) }
        fun nearStrip(x: Double, y: Double, strips: List<Strip>, reach: Double): Boolean = strips.any { s ->
            var seg = s.from
            var hit = false
            while (true) {
                val ox = t.cx[seg] + t.nx[seg] * s.side * (half + reach / 2)
                val oy = t.cy[seg] + t.ny[seg] * s.side * (half + reach / 2)
                if (hypot(x - ox, y - oy) < reach) { hit = true; break }
                if (seg == s.to) break
                seg = (seg + 1) % t.n
            }
            hit
        }

        // --------------------------------------------------- barcos
        val boats = ArrayList<Boat>()
        for (poly in waters) {
            val minX = max(poly.minOf { it.x }, b[0]); val maxX = min(poly.maxOf { it.x }, b[2])
            val minY = max(poly.minOf { it.y }, b[1]); val maxY = min(poly.maxOf { it.y }, b[3])
            if (minX >= maxX || minY >= maxY) continue
            val target = ((maxX - minX) * (maxY - minY) / (w * w * 22)).toInt().coerceIn(6, 120)
            var placed = 0
            var tries = 0
            while (placed < target && tries < target * 40) {
                tries++
                val x = rnd.nextDouble(minX, maxX)
                val y = rnd.nextDouble(minY, maxY)
                if (!pointInPolygon(x, y, poly) || trackDist(x, y) < half + w * 2.2) continue
                if (boats.any { hypot(it.x - x, it.y - y) < w * 1.7 }) continue
                // Los yates se amarran cerca del muelle: más densidad junto a la pista.
                if (trackDist(x, y) > w * 14 && rnd.nextInt(3) != 0) continue
                boats += Boat(x, y, rnd.nextDouble(-0.35, 0.35) + if (rnd.nextBoolean()) 0.0 else Math.PI, w * rnd.nextDouble(0.9, 2.0))
                placed++
            }
        }

        val reserved = stands + listOf(pit)

        // --------------------------------------------------- edificios
        val buildings = ArrayList<Building>()
        val palette = when (theme) {
            Theme.MONACO -> listOf(0xFFF3E3C3, 0xFFEBD2A8, 0xFFF6EEE0, 0xFFE8C9A0, 0xFFF1D9B5)
            Theme.MADRING -> listOf(0xFFDADDE0, 0xFFC5CBD3, 0xFFE9E4DA, 0xFFB0BEC5)
            else -> listOf(0xFFE0E0E0, 0xFFD7CCC8)
        }
        val roofs = when (theme) {
            Theme.MONACO -> listOf(0xFFC0643C, 0xFFB5552F, 0xFF9E9E9E, 0xFFD07A4E)
            Theme.MADRING -> listOf(0xFF78909C, 0xFF90A4AE, 0xFF607D8B)
            else -> listOf(0xFF8D6E63, 0xFF757575)
        }
        var tries = 0
        while (buildings.size < theme.buildings && tries < theme.buildings * 40) {
            tries++
            val x = rnd.nextDouble(b[0], b[2])
            val y = rnd.nextDouble(b[1], b[3])
            val bw = w * rnd.nextDouble(1.6, if (theme == Theme.MADRING) 6.0 else 3.6)
            val bh = w * rnd.nextDouble(1.4, 3.0)
            val r = hypot(bw, bh) / 2
            if (trackDist(x, y) < half + w * 1.4 + r) continue
            if (inWater(x, y) || nearStrip(x, y, reserved, w * 3.5 + r)) continue
            if (buildings.any { hypot(it.x - x, it.y - y) < (hypot(it.w, it.h) / 2 + r) * 0.85 }) continue
            // Orientación según la pista más cercana, como una calle.
            val ang = nearestHeading(t, x, y) + if (rnd.nextInt(4) == 0) Math.PI / 2 else 0.0
            buildings += Building(x, y, bw, bh, ang, palette.random(rnd), roofs.random(rnd))
        }

        // --------------------------------------------------- árboles
        val trees = ArrayList<Tree>()
        tries = 0
        while (trees.size < theme.trees && tries < theme.trees * 40) {
            tries++
            // Agrupados en bosquecillos.
            val (x, y) = if (trees.isNotEmpty() && rnd.nextInt(3) != 0) {
                val p = trees.random(rnd)
                Pair(p.x + rnd.nextDouble(-w * 2.5, w * 2.5), p.y + rnd.nextDouble(-w * 2.5, w * 2.5))
            } else Pair(rnd.nextDouble(b[0], b[2]), rnd.nextDouble(b[1], b[3]))
            if (x < b[0] || x > b[2] || y < b[1] || y > b[3]) continue
            val r = w * rnd.nextDouble(0.55, 1.1)
            if (trackDist(x, y) < half + w * 1.2 + r) continue
            if (inWater(x, y) || nearStrip(x, y, reserved, w * 3.5)) continue
            if (buildings.any { hypot(it.x - x, it.y - y) < hypot(it.w, it.h) / 2 + r }) continue
            if (trees.any { hypot(it.x - x, it.y - y) < (it.r + r) * 0.8 }) continue
            val kind = when (theme) {
                Theme.MONACO -> if (rnd.nextInt(3) == 0) 1 else 0 // 1 = palmera
                Theme.JARAMA -> if (rnd.nextInt(2) == 0) 2 else 0 // 2 = matorral
                else -> 0
            }
            trees += Tree(x, y, r, kind)
        }

        return Scene(theme, waters, boats, trees, buildings, stands, gravel, pit, b)
    }

    // ------------------------------------------------------------------ utilidades

    private fun waterPolygon(t: Track, wd: WaterDef, b: DoubleArray): List<Pt> {
        val pts = t.def.points
        val m = pts.size
        val poly = ArrayList<Pt>()
        var i = wd.from
        while (true) {
            poly += pts[i]
            if (i == wd.to) break
            i = (i + 1) % m
        }
        when (wd.toEdge) {
            null -> Unit
            Edge.BOTTOM -> { poly += Pt(poly.last().x, b[3] + 50); poly += Pt(poly.first().x, b[3] + 50) }
            Edge.TOP -> { poly += Pt(poly.last().x, b[1] - 50); poly += Pt(poly.first().x, b[1] - 50) }
            Edge.LEFT -> { poly += Pt(b[0] - 50, poly.last().y); poly += Pt(b[0] - 50, poly.first().y) }
            Edge.RIGHT -> { poly += Pt(b[2] + 50, poly.last().y); poly += Pt(b[2] + 50, poly.first().y) }
        }
        return poly
    }

    /** Distancia mínima desde una banda lateral (a [off] del eje) a cualquier otro tramo de pista. */
    fun clearance(t: Track, from: Int, to: Int, side: Int, off: Double): Double {
        var best = Double.MAX_VALUE
        var seg = from
        while (true) {
            val x = t.cx[seg] + t.nx[seg] * side * off
            val y = t.cy[seg] + t.ny[seg] * side * off
            for (i in 0 until t.n) {
                val near = Math.floorMod(i - seg, t.n).let { min(it, t.n - it) } < 6
                if (!near) best = min(best, hypot(t.cx[i] - x, t.cy[i] - y))
            }
            if (seg == to) break
            seg = (seg + 1) % t.n
        }
        return best
    }

    /** Punto libre para la placa de una curva: el más alejado de la pista entre varios candidatos. */
    fun plaqueSpot(t: Track, c: Corner): Pt {
        val outer = -turnSide(t, c)
        var best = Pt(0.0, 0.0)
        var bestScore = -1.0
        val len = Math.floorMod(c.end - c.start, t.n)
        for (f in listOf(0.5, 0.3, 0.7, 0.0, 1.0)) {
            val seg = (c.start + (len * f).toInt()) % t.n
            for (side in listOf(outer, -outer)) for (k in listOf(3.6, 4.6, 5.8)) {
                val off = t.laneWidth * k * side
                val x = t.cx[seg] + t.nx[seg] * off
                val y = t.cy[seg] + t.ny[seg] * off
                var d = Double.MAX_VALUE
                for (i in 0 until t.n) d = min(d, hypot(t.cx[i] - x, t.cy[i] - y))
                // Preferencia: exterior y cerca de la curva.
                val score = min(d, t.laneWidth * 3.2) - (if (side != outer) t.laneWidth * 0.3 else 0.0) - k * 0.05
                if (score > bestScore) { bestScore = score; best = Pt(x, y) }
            }
        }
        return best
    }

    /** +1 si el lado izquierdo (normal) apunta hacia el interior del circuito, −1 si no. */
    fun insideSide(t: Track, seg: Int): Int {
        val poly = (0 until t.n).map { Pt(t.cx[it], t.cy[it]) }
        val px = t.cx[seg] + t.nx[seg] * t.laneWidth * 4
        val py = t.cy[seg] + t.ny[seg] * t.laneWidth * 4
        return if (pointInPolygon(px, py, poly)) 1 else -1
    }

    /** Lado hacia el que gira la curva: +1 izquierda (normal), −1 derecha. */
    fun turnSide(t: Track, c: Corner): Int {
        var total = 0.0
        var s = c.start
        while (s != c.end) {
            val h1 = atan2(t.cy[s + 1] - t.cy[s], t.cx[s + 1] - t.cx[s])
            val s2 = (s + 1) % t.n
            val h2 = atan2(t.cy[s2 + 1] - t.cy[s2], t.cx[s2 + 1] - t.cx[s2])
            var d = h2 - h1
            while (d > Math.PI) d -= 2 * Math.PI
            while (d < -Math.PI) d += 2 * Math.PI
            total += d
            s = s2
        }
        // En pantalla (y hacia abajo) un ángulo creciente es giro a la derecha.
        return if (total > 0) -1 else 1
    }

    private fun nearestHeading(t: Track, x: Double, y: Double): Double {
        var best = Double.MAX_VALUE
        var h = 0.0
        for (i in 0 until t.n) {
            val d = hypot(t.cx[i] - x, t.cy[i] - y)
            if (d < best) { best = d; h = atan2(t.cy[i + 1] - t.cy[i], t.cx[i + 1] - t.cx[i]) }
        }
        return h
    }

    private fun segDist(x: Double, y: Double, a: Pt, b: Pt): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val l2 = dx * dx + dy * dy
        val f = if (l2 < 1e-9) 0.0 else (((x - a.x) * dx + (y - a.y) * dy) / l2).coerceIn(0.0, 1.0)
        return hypot(x - (a.x + dx * f), y - (a.y + dy * f))
    }

    fun pointInPolygon(x: Double, y: Double, poly: List<Pt>): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val pi = poly[i]
            val pj = poly[j]
            if ((pi.y > y) != (pj.y > y) && x < (pj.x - pi.x) * (y - pi.y) / (pj.y - pi.y) + pi.x) inside = !inside
            j = i
        }
        return inside
    }

}
