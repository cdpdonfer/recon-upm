package com.rebufo.game.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.rebufo.engine.Scene
import com.rebufo.engine.Strip
import com.rebufo.engine.Teams
import com.rebufo.engine.Theme
import com.rebufo.engine.Track
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Geometría precalculada para dibujar un circuito (en unidades del circuito). */
class TrackGeo(val t: Track) {
    val cells: Array<Path> = Array(t.n * Track.LANES) { i ->
        val p = t.cellPolygon(i / Track.LANES, i % Track.LANES)
        Path().apply {
            moveTo(p[0].toFloat(), p[1].toFloat())
            lineTo(p[2].toFloat(), p[3].toFloat())
            lineTo(p[4].toFloat(), p[5].toFloat())
            lineTo(p[6].toFloat(), p[7].toFloat())
            close()
        }
    }
    val centerline = Path().apply {
        moveTo(t.cx[0].toFloat(), t.cy[0].toFloat())
        for (s in 1..t.n) lineTo(t.cx[s].toFloat(), t.cy[s].toFloat())
        close()
    }
}

/** Tablero ya pintado (decorado + pista) y cómo colocarlo en coordenadas del circuito. */
class Board(val image: ImageBitmap, val originX: Float, val originY: Float, val pxPerUnit: Float, val ground: Color)

/**
 * Resolución del tablero según la memoria del móvil: 4096 px ocupa ~30 MB, 2048 px ~8 MB.
 * Así los móviles modestos no se quedan sin memoria y los buenos se ven nítidos con zoom.
 */
object BoardQuality {
    @Volatile var widthPx = 4096
        private set

    fun configure(ctx: android.content.Context) {
        val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        widthPx = when {
            am.isLowRamDevice || am.memoryClass < 160 -> 2048
            am.memoryClass < 256 -> 3072
            else -> 4096
        }
    }
}

/** Pinta una vez el decorado y la pista en una imagen; luego solo se escala al dibujar. */
fun renderBoard(t: Track, geo: TrackGeo, scene: Scene): Board {
    val b = scene.bounds
    val wu = (b[2] - b[0]).toFloat()
    val hu = (b[3] - b[1]).toFloat()
    val s = BoardQuality.widthPx / wu
    val img = ImageBitmap(BoardQuality.widthPx, (hu * s).toInt().coerceAtLeast(1))
    val canvas = Canvas(img)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(img.width.toFloat(), img.height.toFloat())) {
        scale(s, s, Offset.Zero) {
            translate(-b[0].toFloat(), -b[1].toFloat()) {
                drawWorld(t, geo, scene)
            }
        }
    }
    return Board(img, b[0].toFloat(), b[1].toFloat(), s, Color(scene.theme.ground))
}

private val labelPaint = Paint().apply {
    isAntiAlias = true
    textAlign = Paint.Align.CENTER
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
}

private fun DrawScope.drawWorld(t: Track, geo: TrackGeo, scene: Scene) {
    val w = t.laneWidth.toFloat()
    val half = w * 1.5f
    val b = scene.bounds
    val rnd = Random(t.def.id.hashCode())
    val theme = scene.theme

    // ---------------------------------------------------------------- suelo
    drawRect(Color(theme.ground), Offset(b[0].toFloat(), b[1].toFloat()), Size((b[2] - b[0]).toFloat(), (b[3] - b[1]).toFloat()))
    when (theme) {
        Theme.SILVERSTONE, Theme.JARAMA -> {
            // Franjas de césped segado / tierra arada.
            val step = w * 4f
            var x = b[0].toFloat() - (b[3] - b[1]).toFloat()
            var i = 0
            while (x < b[2]) {
                if (i % 2 == 0) {
                    val p = Path().apply {
                        moveTo(x, b[1].toFloat()); lineTo(x + step, b[1].toFloat())
                        lineTo(x + step + (b[3] - b[1]).toFloat(), b[3].toFloat()); lineTo(x + (b[3] - b[1]).toFloat(), b[3].toFloat()); close()
                    }
                    drawPath(p, Color(theme.groundAlt).copy(alpha = 0.55f))
                }
                x += step; i++
            }
        }
        Theme.MADRING, Theme.MONACO -> {
            // Parques y plazas.
            repeat(if (theme == Theme.MADRING) 26 else 10) {
                val cx = rnd.nextDouble(b[0], b[2]).toFloat()
                val cy = rnd.nextDouble(b[1], b[3]).toFloat()
                drawCircle(Color(theme.groundAlt).copy(alpha = 0.7f), w * rnd.nextDouble(3.0, 9.0).toFloat(), Offset(cx, cy))
            }
        }
    }

    // ---------------------------------------------------------------- agua
    for (poly in scene.waters) {
        val p = Path().apply {
            moveTo(poly[0].x.toFloat(), poly[0].y.toFloat())
            for (q in poly.drop(1)) lineTo(q.x.toFloat(), q.y.toFloat())
            close()
        }
        drawPath(p, Color(0xFF1F78B4))
        drawPath(p, Color(0xFF64B5F6), style = Stroke(width = w * 0.5f, join = StrokeJoin.Round))
        drawPath(p, Color(0xFFBDB5A6), style = Stroke(width = w * 0.35f, join = StrokeJoin.Round))
        // Olas
        val minX = poly.minOf { it.x }.coerceAtLeast(b[0]); val maxX = poly.maxOf { it.x }.coerceAtMost(b[2])
        val minY = poly.minOf { it.y }.coerceAtLeast(b[1]); val maxY = poly.maxOf { it.y }.coerceAtMost(b[3])
        if (minX < maxX && minY < maxY) repeat(160) {
            val x = rnd.nextDouble(minX, maxX)
            val y = rnd.nextDouble(minY, maxY)
            if (com.rebufo.engine.Scenery.pointInPolygon(x, y, poly)) {
                drawLine(Color(0x55FFFFFF), Offset(x.toFloat(), y.toFloat()), Offset(x.toFloat() + w * 0.9f, y.toFloat()), w * 0.12f, StrokeCap.Round)
            }
        }
    }
    for (boat in scene.boats) drawBoat(boat.x.toFloat(), boat.y.toFloat(), boat.angle.toFloat(), boat.len.toFloat(), w)

    // ---------------------------------------------------------------- arcén / acera
    if (theme.urban) {
        drawPath(geo.centerline, Color(0xFFBDB5A6), style = Stroke(width = w * 5.6f, join = StrokeJoin.Round))
        drawPath(geo.centerline, Color(0xFF8D8A84), style = Stroke(width = w * 4.1f, join = StrokeJoin.Round))
    } else {
        drawPath(geo.centerline, Color(0xFF7D8287), style = Stroke(width = w * 4.6f, join = StrokeJoin.Round))
    }

    // ---------------------------------------------------------------- grava
    for (g in scene.gravel) {
        val p = stripPath(t, g, half + w * 0.35f, half + w * 3.0f)
        drawPath(p, Color(0xFFE5D2A0))
        drawPath(p, Color(0xFFCDB781), style = Stroke(width = w * 0.08f))
    }

    // ---------------------------------------------------------------- boxes
    val pit = scene.pit
    drawPath(stripPath(t, pit, half + w * 0.5f, half + w * 2.1f), Color(0xFF5A6068))
    drawPath(stripPath(t, pit, half + w * 0.25f, half + w * 0.45f), Color(0xFFECEFF1))
    run {
        var seg = pit.from
        var i = 0
        while (true) {
            val col = Color(Teams.ALL[i % Teams.ALL.size].color)
            val garage = stripPath(t, Strip(seg, seg, pit.side), half + w * 2.2f, half + w * 3.8f)
            drawPath(garage, col)
            drawPath(garage, Color(0xFF263238), style = Stroke(width = w * 0.1f))
            if (seg == pit.to) break
            seg = (seg + 1) % t.n
            i++
        }
    }

    // ---------------------------------------------------------------- gradas con público
    scene.stands.forEachIndexed { idx, st ->
        val inner = if (idx == 0) half + w * 4.2f else half + w * 3.3f
        val outer = inner + w * 2.6f
        drawPath(stripPath(t, st, inner, outer), Color(0xFF78909C))
        val crowd = listOf(0xFFE53935, 0xFFFFEB3B, 0xFF1E88E5, 0xFFFFFFFF, 0xFFFF7043, 0xFF43A047, 0xFF8E24AA, 0xFF212121)
        var seg = st.from
        while (true) {
            for (k in 0 until 9) {
                val f = rnd.nextFloat()
                val off = inner + w * 0.3f + rnd.nextFloat() * (outer - inner - w * 0.6f)
                val x = t.cx[seg] + (t.cx[seg + 1] - t.cx[seg]) * f + t.nx[seg] * st.side * off
                val y = t.cy[seg] + (t.cy[seg + 1] - t.cy[seg]) * f + t.ny[seg] * st.side * off
                drawCircle(Color(crowd[rnd.nextInt(crowd.size)]), w * 0.17f, Offset(x.toFloat(), y.toFloat()))
            }
            if (seg == st.to) break
            seg = (seg + 1) % t.n
        }
        drawPath(stripPath(t, st, outer, outer + w * 0.5f), Color(0xFFCFD8DC))
    }

    // ---------------------------------------------------------------- edificios
    for (bd in scene.buildings) {
        val cx = bd.x.toFloat(); val cy = bd.y.toFloat()
        val bw = bd.w.toFloat(); val bh = bd.h.toFloat()
        rotateRad(bd.angle.toFloat(), Offset(cx, cy)) {
            drawRect(Color(0x44000000), Offset(cx - bw / 2 + w * 0.35f, cy - bh / 2 + w * 0.35f), Size(bw, bh))
            drawRect(Color(bd.color), Offset(cx - bw / 2, cy - bh / 2), Size(bw, bh))
            drawRect(Color(bd.roof), Offset(cx - bw / 2 + w * 0.25f, cy - bh / 2 + w * 0.25f), Size(bw - w * 0.5f, bh - w * 0.5f))
            drawLine(Color(0x33000000), Offset(cx - bw / 2 + w * 0.25f, cy), Offset(cx + bw / 2 - w * 0.25f, cy), w * 0.08f)
        }
    }

    // ---------------------------------------------------------------- árboles
    for (tr in scene.trees) {
        val c = Offset(tr.x.toFloat(), tr.y.toFloat())
        val r = tr.r.toFloat()
        when (tr.kind) {
            1 -> { // palmera
                drawCircle(Color(0x33000000), r * 0.9f, c + Offset(r * 0.3f, r * 0.3f))
                for (k in 0 until 7) {
                    val a = k * 2 * PI.toFloat() / 7
                    drawLine(Color(0xFF2E7D32), c, c + Offset(cos(a) * r, sin(a) * r), r * 0.32f, StrokeCap.Round)
                }
                drawCircle(Color(0xFF6D4C41), r * 0.2f, c)
            }
            2 -> { // matorral
                drawCircle(Color(0xFF7C8B4A), r * 0.7f, c)
                drawCircle(Color(0xFF94A35D), r * 0.35f, c - Offset(r * 0.2f, r * 0.2f))
            }
            else -> {
                drawCircle(Color(0x40000000), r, c + Offset(r * 0.35f, r * 0.35f))
                drawCircle(Color(if (theme == Theme.JARAMA) 0xFF6B7F3A else 0xFF2E6B2F), r, c)
                drawCircle(Color(if (theme == Theme.JARAMA) 0xFF889C50 else 0xFF43A047), r * 0.55f, c - Offset(r * 0.25f, r * 0.25f))
            }
        }
    }

    // ---------------------------------------------------------------- pista
    drawPath(geo.centerline, Color(0xFF2B2F33), style = Stroke(width = w * 3.5f, join = StrokeJoin.Round))
    drawPath(geo.centerline, Color(0xFFDADDE0), style = Stroke(width = w * 3.1f, join = StrokeJoin.Round))
    val cell = Color(0xFFD5D8DB)
    val cellCorner = Color(0xFFE9E1DB)
    for (seg in 0 until t.n) {
        val corner = t.cornerAt(seg) != null
        for (l in 0 until Track.LANES) {
            val p = geo.cells[seg * Track.LANES + l]
            drawPath(p, if (corner) cellCorner else cell)
            drawPath(p, Color(0xFF30353A), style = Stroke(width = w * 0.07f))
            // Flecha de sentido, como en los tableros.
            val (x, y) = t.cellCenter(seg, l)
            val a = t.heading(seg).toFloat()
            rotateRad(a, Offset(x.toFloat(), y.toFloat())) {
                val ax = x.toFloat(); val ay = y.toFloat()
                val len = min(w, t.segLength.toFloat()) * 0.32f
                drawLine(Color(0x66263238), Offset(ax - len, ay), Offset(ax + len, ay), w * 0.07f, StrokeCap.Round)
                drawLine(Color(0x66263238), Offset(ax + len, ay), Offset(ax + len * 0.4f, ay - len * 0.55f), w * 0.07f, StrokeCap.Round)
                drawLine(Color(0x66263238), Offset(ax + len, ay), Offset(ax + len * 0.4f, ay + len * 0.55f), w * 0.07f, StrokeCap.Round)
            }
        }
    }
    // Bordillos rojo/blanco
    val edge = half + w * 0.2f
    for (c in t.corners) {
        var seg = c.start
        while (true) {
            for (side in listOf(1f, -1f)) {
                val col = if (seg % 2 == 0) Color(0xFFD32F2F) else Color.White
                drawLine(
                    col,
                    Offset(t.cx[seg].toFloat() + t.nx[seg].toFloat() * edge * side, t.cy[seg].toFloat() + t.ny[seg].toFloat() * edge * side),
                    Offset(t.cx[seg + 1].toFloat() + t.nx[seg + 1].toFloat() * edge * side, t.cy[seg + 1].toFloat() + t.ny[seg + 1].toFloat() * edge * side),
                    w * 0.4f,
                )
            }
            if (seg == c.end) break
            seg = (seg + 1) % t.n
        }
        // Líneas rojas de entrada y salida de la zona de curva.
        for (at in listOf(c.start, (c.end + 1) % t.n)) {
            drawLine(
                Color(0xFFE53935),
                Offset(t.cx[at].toFloat() + t.nx[at].toFloat() * half, t.cy[at].toFloat() + t.ny[at].toFloat() * half),
                Offset(t.cx[at].toFloat() - t.nx[at].toFloat() * half, t.cy[at].toFloat() - t.ny[at].toFloat() * half),
                w * 0.16f,
            )
        }
    }
    drawStartLine(t, w)
    // Casillas de parrilla
    for (pos in 0 until 6) {
        val dist = -1 - pos
        val lane = if (pos % 2 == 0) 0 else 2
        val (x, y) = t.cellCenter(dist, lane)
        val a = t.heading(dist).toFloat()
        rotateRad(a, Offset(x.toFloat(), y.toFloat())) {
            val fx = x.toFloat(); val fy = y.toFloat()
            val l = t.segLength.toFloat() * 0.4f
            val hw = w * 0.4f
            drawLine(Color.White, Offset(fx + l, fy - hw), Offset(fx + l, fy + hw), w * 0.1f)
            drawLine(Color.White, Offset(fx + l, fy - hw), Offset(fx + l * 0.4f, fy - hw), w * 0.1f)
            drawLine(Color.White, Offset(fx + l, fy + hw), Offset(fx + l * 0.4f, fy + hw), w * 0.1f)
        }
        labelPaint.color = Color(0xCCFFFFFF).toArgb()
        labelPaint.textSize = w * 0.5f
    }

    // ---------------------------------------------------------------- placas de curva
    for (c in t.corners) drawCornerPlaque(t, c, w)
}

private fun DrawScope.drawStartLine(t: Track, w: Float) {
    val sq = Track.LANES * 2
    for (k in 0 until sq) {
        val o1 = (w * 1.5f) - k * (w * 3f / sq)
        val o2 = o1 - w * 3f / sq
        for (row in 0..1) {
            val f1 = row * 0.5f
            val f2 = f1 + 0.5f
            val x0 = t.cx[0].toFloat(); val y0 = t.cy[0].toFloat()
            val x1 = t.cx[1].toFloat(); val y1 = t.cy[1].toFloat()
            val nx = t.nx[0].toFloat(); val ny = t.ny[0].toFloat()
            val ax = x0 + (x1 - x0) * f1; val ay = y0 + (y1 - y0) * f1
            val bx = x0 + (x1 - x0) * f2; val by = y0 + (y1 - y0) * f2
            val path = Path().apply {
                moveTo(ax + nx * o1, ay + ny * o1)
                lineTo(bx + nx * o1, by + ny * o1)
                lineTo(bx + nx * o2, by + ny * o2)
                lineTo(ax + nx * o2, ay + ny * o2)
                close()
            }
            drawPath(path, if ((k + row) % 2 == 0) Color.Black else Color.White)
        }
    }
}

private fun DrawScope.drawCornerPlaque(t: Track, c: com.rebufo.engine.Corner, w: Float) {
    val spot = com.rebufo.engine.Scenery.plaqueSpot(t, c)
    val x = spot.x.toFloat()
    val y = spot.y.toFloat()
    labelPaint.textSize = w * 0.78f
    val textW = labelPaint.measureText(c.name)
    val h = w * 1.5f
    val total = h + textW + w * 0.8f
    val left = x - total / 2
    val col = when (c.stops) { 1 -> Color(0xFFFFC107); 2 -> Color(0xFFFF7A00); else -> Color(0xFFE53935) }
    drawRoundRect(Color(0x66000000), Offset(left + w * 0.15f, y - h / 2 + w * 0.15f), Size(total, h), CornerRadius(h / 2))
    drawRoundRect(Color(0xFF1C2229), Offset(left, y - h / 2), Size(total, h), CornerRadius(h / 2))
    drawRoundRect(Color.White, Offset(left, y - h / 2), Size(total, h), CornerRadius(h / 2), style = Stroke(width = w * 0.08f))
    drawCircle(col, h * 0.42f, Offset(left + h / 2, y))
    labelPaint.color = Color.Black.toArgb()
    labelPaint.textSize = h * 0.62f
    drawContext.canvas.nativeCanvas.drawText("${c.stops}", left + h / 2, y + h * 0.22f, labelPaint)
    labelPaint.color = Color.White.toArgb()
    labelPaint.textSize = w * 0.78f
    drawContext.canvas.nativeCanvas.drawText(c.name, left + h + textW / 2 + w * 0.2f, y + w * 0.28f, labelPaint)
}

private fun DrawScope.drawBoat(x: Float, y: Float, angle: Float, len: Float, w: Float) {
    rotateRad(angle, Offset(x, y)) {
        val hw = len * 0.22f
        val hull = Path().apply {
            moveTo(x - len / 2, y - hw)
            lineTo(x + len * 0.25f, y - hw)
            lineTo(x + len / 2, y)
            lineTo(x + len * 0.25f, y + hw)
            lineTo(x - len / 2, y + hw)
            close()
        }
        drawPath(hull, Color(0x33000000))
        translate(-w * 0.12f, -w * 0.12f) {
            drawPath(hull, Color.White)
            drawPath(hull, Color(0xFF90A4AE), style = Stroke(width = w * 0.06f))
            drawRect(Color(0xFFB0BEC5), Offset(x - len * 0.25f, y - hw * 0.5f), Size(len * 0.35f, hw))
        }
    }
}

/** Banda paralela a la pista entre las distancias laterales [inner] y [outer]. */
private fun stripPath(t: Track, st: Strip, inner: Float, outer: Float): Path {
    val segs = ArrayList<Int>()
    var s = st.from
    while (true) {
        segs += s
        if (s == st.to) break
        s = (s + 1) % t.n
    }
    segs += (st.to + 1) % t.n
    return Path().apply {
        segs.forEachIndexed { i, seg ->
            val x = (t.cx[seg] + t.nx[seg] * inner * st.side).toFloat()
            val y = (t.cy[seg] + t.ny[seg] * inner * st.side).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        for (seg in segs.reversed()) {
            lineTo((t.cx[seg] + t.nx[seg] * outer * st.side).toFloat(), (t.cy[seg] + t.ny[seg] * outer * st.side).toFloat())
        }
        close()
    }
}

/** Guarda el último tablero pintado (cada uno ocupa ~30 MB, así que solo uno a la vez). */
object BoardCache {
    private var lastId: String? = null
    private var last: Pair<TrackGeo, Board>? = null

    @Synchronized
    fun get(id: String): Pair<TrackGeo, Board> {
        last?.let { if (lastId == id) return it }
        val t = com.rebufo.engine.Circuits.track(id)
        val geo = TrackGeo(t)
        val board = renderBoard(t, geo, com.rebufo.engine.Circuits.scene(id))
        lastId = id
        last = geo to board
        return geo to board
    }
}
