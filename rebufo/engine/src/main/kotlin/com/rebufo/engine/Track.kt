package com.rebufo.engine

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Punto de control del trazado (coordenadas libres; el render las escala). */
data class Pt(val x: Double, val y: Double)

/**
 * Definición de una curva sobre los puntos de control: desde el punto [from] hasta el [to]
 * (índices de [CircuitDef.points]) con [stops] paradas obligatorias.
 */
data class CornerDef(val name: String, val from: Int, val to: Int, val stops: Int)

data class CircuitDef(
    val id: String,
    val name: String,
    val country: String,
    val defaultLaps: Int,
    /** Número de casillas (segmentos) por vuelta. */
    val segments: Int,
    /** Trazado cerrado en sentido de carrera. El punto 0 está en la recta de meta. */
    val points: List<Pt>,
    val corners: List<CornerDef>,
    val description: String = "",
    val theme: Theme = Theme.SILVERSTONE,
    val waters: List<WaterDef> = emptyList(),
)

data class Corner(val id: Int, val name: String, val start: Int, val end: Int, val stops: Int) {
    /** Número de casillas de la curva (contando el paso por la meta). */
    fun length(n: Int): Int = Math.floorMod(end - start, n) + 1
    fun contains(seg: Int, n: Int): Boolean = Math.floorMod(seg - start, n) <= Math.floorMod(end - start, n)
}

/**
 * Geometría discreta de un circuito: [segments] segmentos por vuelta y [LANES] carriles.
 * Es determinista: cada móvil la reconstruye a partir del id del circuito.
 */
class Track(val def: CircuitDef) {
    val n: Int = def.segments
    val cx = DoubleArray(n + 1)
    val cy = DoubleArray(n + 1)
    /** Normal unitaria (hacia la izquierda del sentido de marcha) en cada borde de segmento. */
    val nx = DoubleArray(n + 1)
    val ny = DoubleArray(n + 1)
    val segLength: Double
    val laneWidth: Double
    val corners: List<Corner>
    private val cornerBySeg: IntArray

    init {
        val pts = def.points
        val m = pts.size
        // Muestreo denso de un Catmull-Rom cerrado.
        val per = 40
        val sx = ArrayList<Double>(m * per + 1)
        val sy = ArrayList<Double>(m * per + 1)
        val ctrlSample = IntArray(m)
        for (i in 0 until m) {
            val p0 = pts[Math.floorMod(i - 1, m)]
            val p1 = pts[i]
            val p2 = pts[(i + 1) % m]
            val p3 = pts[(i + 2) % m]
            ctrlSample[i] = sx.size
            for (k in 0 until per) {
                val t = k.toDouble() / per
                sx += catmull(p0.x, p1.x, p2.x, p3.x, t)
                sy += catmull(p0.y, p1.y, p2.y, p3.y, t)
            }
        }
        sx += sx[0]; sy += sy[0]
        val cum = DoubleArray(sx.size)
        for (i in 1 until sx.size) cum[i] = cum[i - 1] + hypot(sx[i] - sx[i - 1], sy[i] - sy[i - 1])
        val total = cum.last()
        segLength = total / n
        laneWidth = segLength * 0.62

        // Remuestreo a n segmentos de igual longitud.
        var j = 0
        for (s in 0..n) {
            val target = total * s / n
            while (j < cum.size - 2 && cum[j + 1] < target) j++
            val span = cum[j + 1] - cum[j]
            val f = if (span <= 1e-9) 0.0 else (target - cum[j]) / span
            cx[s] = sx[j] + (sx[j + 1] - sx[j]) * f
            cy[s] = sy[j] + (sy[j + 1] - sy[j]) * f
        }
        for (s in 0..n) {
            val a = Math.floorMod(s - 1, n)
            val b = (s + 1) % n
            val dx = cx[b] - cx[a]
            val dy = cy[b] - cy[a]
            val len = hypot(dx, dy).coerceAtLeast(1e-9)
            // Con y hacia abajo (pantalla), la izquierda del sentido de marcha es (dy, -dx).
            nx[s] = dy / len
            ny[s] = -dx / len
        }

        fun segOfCtrl(i: Int): Int = Math.floorMod((cum[ctrlSample[i]] / total * n).roundToInt(), n)

        // Rango inicial de cada curva y, después, ampliación solo hacia casillas libres para que
        // quepan sus paradas (2 casillas por parada). Si no cabe, se reducen las paradas.
        val ranges = def.corners.map { c -> intArrayOf(segOfCtrl(c.from), segOfCtrl(c.to)) }
        val owner = IntArray(n) { -1 }
        ranges.forEachIndexed { idx, r ->
            var s = r[0]
            while (true) {
                if (owner[s] == -1) owner[s] = idx
                if (s == r[1]) break
                s = (s + 1) % n
            }
        }
        // Recorta solapes iniciales: cada casilla es de la primera curva que la reclamó.
        ranges.forEachIndexed { idx, r ->
            while (owner[r[0]] != idx && r[0] != r[1]) r[0] = (r[0] + 1) % n
            while (owner[r[1]] != idx && r[0] != r[1]) r[1] = Math.floorMod(r[1] - 1, n)
            if (owner[r[0]] != idx) owner[r[0]] = idx
        }
        fun freeFor(seg: Int, idx: Int): Boolean {
            if (owner[seg] != -1 && owner[seg] != idx) return false
            // Deja al menos una casilla recta entre curvas distintas.
            val prev = owner[Math.floorMod(seg - 1, n)]
            val next = owner[(seg + 1) % n]
            return (prev == -1 || prev == idx) && (next == -1 || next == idx) && seg != 0
        }
        val built = arrayOfNulls<Corner>(def.corners.size)
        // Primero las curvas con más paradas: son las que más espacio necesitan.
        def.corners.indices.sortedByDescending { def.corners[it].stops }.forEach { idx ->
            val c = def.corners[idx]
            val r = ranges[idx]
            val minLen = c.stops * 2
            var len = Math.floorMod(r[1] - r[0], n) + 1
            var grew = true
            while (len < minLen && grew) {
                grew = false
                val after = (r[1] + 1) % n
                val before = Math.floorMod(r[0] - 1, n)
                if (len % 2 == 0 && freeFor(after, idx)) { r[1] = after; owner[after] = idx; len++; grew = true }
                else if (freeFor(before, idx)) { r[0] = before; owner[before] = idx; len++; grew = true }
                else if (freeFor(after, idx)) { r[1] = after; owner[after] = idx; len++; grew = true }
            }
            val stops = c.stops.coerceAtMost(max(1, len / 2))
            built[idx] = Corner(idx, c.name, r[0], r[1], stops)
        }
        corners = built.map { it!! }
        cornerBySeg = IntArray(n) { -1 }
        for (c in corners) {
            var s = c.start
            while (true) {
                cornerBySeg[s] = c.id
                if (s == c.end) break
                s = (s + 1) % n
            }
        }
    }

    fun seg(dist: Int): Int = Math.floorMod(dist, n)
    fun lapOf(dist: Int): Int = Math.floorDiv(dist, n)
    fun cornerAt(dist: Int): Corner? = cornerBySeg[seg(dist)].let { if (it < 0) null else corners[it] }

    /** Centro de la casilla (dist, lane) en coordenadas del circuito. */
    fun cellCenter(dist: Int, lane: Int): Pair<Double, Double> {
        val s = seg(dist)
        val off = laneOffset(lane) + laneWidth / 2
        val mx = (cx[s] + cx[s + 1]) / 2
        val my = (cy[s] + cy[s + 1]) / 2
        val mnx = (nx[s] + nx[s + 1]) / 2
        val mny = (ny[s] + ny[s + 1]) / 2
        return Pair(mx + mnx * off, my + mny * off)
    }

    /** Cuatro esquinas de la casilla (para dibujarla). */
    fun cellPolygon(dist: Int, lane: Int): DoubleArray {
        val s = seg(dist)
        val o1 = laneOffset(lane)
        val o2 = o1 + laneWidth
        return doubleArrayOf(
            cx[s] + nx[s] * o1, cy[s] + ny[s] * o1,
            cx[s + 1] + nx[s + 1] * o1, cy[s + 1] + ny[s + 1] * o1,
            cx[s + 1] + nx[s + 1] * o2, cy[s + 1] + ny[s + 1] * o2,
            cx[s] + nx[s] * o2, cy[s] + ny[s] * o2,
        )
    }

    /** Ángulo (radianes, pantalla) del sentido de marcha en el segmento. */
    fun heading(dist: Int): Double {
        val s = seg(dist)
        return kotlin.math.atan2(cy[s + 1] - cy[s], cx[s + 1] - cx[s])
    }

    /** Desplazamiento lateral del borde izquierdo del carril (0 = izquierda). */
    fun laneOffset(lane: Int): Double = laneWidth * (LANES / 2.0 - lane) - laneWidth

    /** Distancia (en casillas) desde [dist] hasta la entrada de la siguiente curva. */
    fun distanceToNextCorner(dist: Int): Pair<Int, Corner>? {
        for (k in 1..n) {
            val c = cornerAt(dist + k)
            if (c != null && c != cornerAt(dist + k - 1)) return Pair(k, c)
        }
        return null
    }

    fun bounds(): DoubleArray {
        val pad = laneWidth * 3
        return doubleArrayOf(
            cx.min() - pad, cy.min() - pad, cx.max() + pad, cy.max() + pad,
        )
    }

    companion object {
        const val LANES = 3
        private fun catmull(p0: Double, p1: Double, p2: Double, p3: Double, t: Double): Double {
            val t2 = t * t
            val t3 = t2 * t
            return 0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3)
        }
    }
}
