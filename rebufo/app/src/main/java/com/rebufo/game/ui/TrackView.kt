package com.rebufo.game.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rebufo.engine.Circuits
import com.rebufo.engine.GameState
import com.rebufo.engine.Phase
import com.rebufo.engine.Track
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@Composable
fun TrackView(
    state: GameState,
    interactive: Boolean,
    onPick: (option: Int, lane: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = remember(state.config.circuitId) { Circuits.track(state.config.circuitId) }
    val (geo, board) = remember(track) { BoardCache.get(track.def.id) }
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var follow by remember { mutableStateOf(true) }
    var manualCx by remember { mutableFloatStateOf(0f) }
    var manualCy by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(0f) } // píxeles por unidad del circuito

    val b = remember(track) { track.bounds() }
    val bw = (b[2] - b[0]).toFloat()
    val bh = (b[3] - b[1]).toFloat()
    val fit = if (size.width == 0) 1f else min(size.width / bw, size.height / bh)
    val followZoom = with(density) { 24.dp.toPx() } / track.segLength.toFloat()
    if (zoom == 0f && size.width > 0) zoom = followZoom

    val focusCar = state.currentCar ?: state.standings().firstOrNull()
    val focus = focusCar?.let { track.cellCenter(it.dist + if (state.phase == Phase.GEAR) 5 else 6, it.lane) }
    val targetCx = if (follow && focus != null) focus.first.toFloat() else manualCx
    val targetCy = if (follow && focus != null) focus.second.toFloat() else manualCy
    val targetScale = if (follow) max(zoom, fit) else zoom
    val camXAnim = remember { Animatable(0f) }
    val camYAnim = remember { Animatable(0f) }
    val scaleAnim = remember { Animatable(1f) }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(targetCx, targetCy, targetScale, size) {
        if (size.width == 0) return@LaunchedEffect
        if (!placed || !follow) {
            camXAnim.snapTo(targetCx); camYAnim.snapTo(targetCy); scaleAnim.snapTo(targetScale)
            placed = true
        } else {
            launch { camXAnim.animateTo(targetCx, tween(550)) }
            launch { camYAnim.animateTo(targetCy, tween(550)) }
            launch { scaleAnim.animateTo(targetScale, tween(350)) }
        }
    }
    val camX = camXAnim.value
    val camY = camYAnim.value
    val scale = scaleAnim.value

    // Al llegar mi turno, la cámara vuelve a seguir a mi coche.
    LaunchedEffect(state.currentCarId, interactive) {
        if (interactive) {
            follow = true
            if (zoom < followZoom * 0.8f) zoom = followZoom
        }
    }
    val fitNow by rememberUpdatedState(fit)
    val followZoomNow by rememberUpdatedState(followZoom)

    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.35f, 0.85f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "p",
    )

    // Posición visual de cada coche: se desliza casilla a casilla en vez de saltar.
    val carAnims = remember(state.seed) {
        state.cars.associate { it.id to (Animatable(it.dist.toFloat()) to Animatable(it.lane.toFloat())) }
    }
    LaunchedEffect(state.version, state.seed) {
        for (car in state.cars) {
            val (ad, al) = carAnims[car.id] ?: continue
            val delta = car.dist - ad.targetValue
            if (car.inPit || delta < 0f || delta > 40f) {
                ad.snapTo(car.dist.toFloat()); al.snapTo(car.lane.toFloat())
            } else if (delta > 0f || al.targetValue != car.lane.toFloat()) {
                val ms = (110 * delta).toInt().coerceIn(200, 1100)
                launch { ad.animateTo(car.dist.toFloat(), tween(ms)) }
                launch { al.animateTo(car.lane.toFloat(), tween(ms)) }
            }
        }
    }
    val visual: (Int) -> Pair<Float, Float>? = { id -> carAnims[id]?.let { it.first.value to it.second.value } }

    val currentState by rememberUpdatedState(state)
    val currentInteractive by rememberUpdatedState(interactive)

    fun toWorld(p: Offset): Offset = Offset(
        (p.x - size.width / 2f) / scaleAnim.value + camXAnim.value,
        (p.y - size.height / 2f) / scaleAnim.value + camYAnim.value,
    )

    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Box(modifier.background(board.ground)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { size = it }
                .pointerInput(track) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        if (follow) {
                            manualCx = camXAnim.value; manualCy = camYAnim.value; zoom = scaleAnim.value
                            follow = false
                        }
                        val before = toWorld(centroid)
                        zoom = (zoom * gestureZoom).coerceIn(fitNow * 0.8f, followZoomNow * 3f)
                        val after = Offset(
                            (centroid.x - size.width / 2f) / zoom + manualCx,
                            (centroid.y - size.height / 2f) / zoom + manualCy,
                        )
                        manualCx += before.x - after.x - pan.x / zoom
                        manualCy += before.y - after.y - pan.y / zoom
                    }
                }
                .pointerInput(track) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (follow) {
                                follow = false
                                manualCx = ((b[0] + b[2]) / 2).toFloat(); manualCy = ((b[1] + b[3]) / 2).toFloat(); zoom = fitNow
                            } else {
                                follow = true; zoom = followZoomNow
                            }
                        },
                        onTap = { p ->
                            val s = currentState
                            if (!currentInteractive || (s.phase != Phase.MOVE && s.phase != Phase.SLIPSTREAM)) return@detectTapGestures
                            val w = toWorld(p)
                            var best: Pair<Int, Int>? = null
                            var bestD = track.laneWidth * 1.6
                            s.options.forEachIndexed { i, o ->
                                for (l in o.lanes) {
                                    val (x, y) = track.cellCenter(o.dist, l)
                                    val d = hypot(x - w.x, y - w.y)
                                    if (d < bestD) { bestD = d; best = i to l }
                                }
                            }
                            best?.let { (i, l) -> onPick(i, l) }
                        },
                    )
                },
        ) {
            withTransform({
                translate(size.width / 2f, size.height / 2f)
                scale(scale, scale, Offset.Zero)
                translate(-camX, -camY)
            }) {
                translate(board.originX, board.originY) {
                    scale(1f / board.pxPerUnit, 1f / board.pxPerUnit, Offset.Zero) {
                        drawImage(board.image, filterQuality = FilterQuality.High)
                    }
                }
                drawOptions(state, track, geo, pulse, interactive)
                drawCars(state, track, textPaint, pulse, visual)
            }
        }
        Column(Modifier.align(Alignment.TopStart).padding(6.dp)) {
            TextButton(
                onClick = {
                    if (follow) {
                        follow = false
                        manualCx = ((b[0] + b[2]) / 2).toFloat(); manualCy = ((b[1] + b[3]) / 2).toFloat(); zoom = fit
                    } else {
                        follow = true; zoom = followZoom
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xAA000000)),
            ) { Text(if (follow) "Ver circuito" else "Seguir coche", fontSize = 12.sp, color = Color.White) }
        }
    }
}

private fun DrawScope.drawOptions(state: GameState, t: Track, geo: TrackGeo, pulse: Float, interactive: Boolean) {
    if (state.phase != Phase.MOVE && state.phase != Phase.SLIPSTREAM) return
    val alpha = if (interactive) pulse else 0.35f
    state.options.forEach { o ->
        val base = when {
            o.pit -> PitBlue
            o.spin -> Bad
            o.tyreCost > 0 || o.bodyCost > 0 -> Color(0xFFFF7043)
            o.brakeCost > 0 -> Warn
            else -> Ok
        }
        for (l in o.lanes) {
            val p = geo.cells[t.seg(o.dist) * Track.LANES + l]
            drawPath(p, base.copy(alpha = alpha))
            drawPath(p, base, style = Stroke(width = t.laneWidth.toFloat() * 0.12f))
        }
    }
}

/** Centro de un coche en una posición intermedia (distancia y carril fraccionarios). */
private fun visualCenter(t: Track, d: Float, l: Float): Pair<Double, Double> {
    fun at(di: Int, lane: Float): Pair<Double, Double> {
        val lo = kotlin.math.floor(lane).toInt().coerceIn(0, Track.LANES - 1)
        val hi = kotlin.math.ceil(lane).toInt().coerceIn(0, Track.LANES - 1)
        val f = (lane - lo).toDouble()
        val a = t.cellCenter(di, lo)
        val b = t.cellCenter(di, hi)
        return Pair(a.first + (b.first - a.first) * f, a.second + (b.second - a.second) * f)
    }
    val d0 = kotlin.math.floor(d).toInt()
    val f = (d - d0).toDouble()
    val a = at(d0, l)
    if (f < 1e-3) return a
    val b = at(d0 + 1, l)
    return Pair(a.first + (b.first - a.first) * f, a.second + (b.second - a.second) * f)
}

private fun DrawScope.drawCars(
    state: GameState,
    t: Track,
    paint: Paint,
    pulse: Float,
    visual: (Int) -> Pair<Float, Float>?,
) {
    val w = t.laneWidth.toFloat()
    val len = t.segLength.toFloat() * 0.82f
    val cw = w * 0.62f
    val current = state.currentCarId
    for (car in state.cars) {
        if (car.dnf || car.finished) continue
        val (x0, y0) = if (car.inPit) {
            val (px, py) = t.cellCenter(car.dist, 2)
            val s = t.seg(car.dist)
            Pair(px - t.nx[s] * w * 2.2, py - t.ny[s] * w * 2.2)
        } else {
            visual(car.id)?.let { (vd, vl) -> visualCenter(t, vd, vl) } ?: t.cellCenter(car.dist, car.lane)
        }
        val x = x0.toFloat()
        val y = y0.toFloat()
        val ang = t.heading(if (car.inPit) car.dist else (visual(car.id)?.first?.toInt() ?: car.dist)).toFloat()
        if (car.id == current) {
            drawCircle(Color.White.copy(alpha = pulse * 0.6f), len * 0.85f, Offset(x, y))
        }
        rotateRad(ang, Offset(x, y)) {
            val body = teamColor(car.team)
            val accent = teamAccent(car.team)
            // ruedas
            val wheel = Color(0xFF111111)
            for (dx in listOf(-len * 0.32f, len * 0.3f)) for (dy in listOf(-cw * 0.62f, cw * 0.62f)) {
                drawRect(wheel, Offset(x + dx - len * 0.09f, y + dy - cw * 0.17f), Size(len * 0.18f, cw * 0.34f))
            }
            // alerón trasero y delantero
            drawRect(accent, Offset(x - len * 0.5f, y - cw * 0.55f), Size(len * 0.1f, cw * 1.1f))
            drawRect(body, Offset(x + len * 0.42f, y - cw * 0.6f), Size(len * 0.08f, cw * 1.2f))
            // chasis
            val chassis = Path().apply {
                moveTo(x - len * 0.42f, y - cw * 0.38f)
                lineTo(x + len * 0.1f, y - cw * 0.34f)
                lineTo(x + len * 0.46f, y - cw * 0.12f)
                lineTo(x + len * 0.46f, y + cw * 0.12f)
                lineTo(x + len * 0.1f, y + cw * 0.34f)
                lineTo(x - len * 0.42f, y + cw * 0.38f)
                close()
            }
            drawPath(chassis, body)
            drawPath(chassis, Color.Black, style = Stroke(width = w * 0.05f))
            drawCircle(accent, cw * 0.18f, Offset(x - len * 0.05f, y))
        }
        paint.color = Color.White.toArgb()
        paint.textSize = w * 0.75f
        paint.setShadowLayer(w * 0.15f, 0f, 0f, android.graphics.Color.BLACK)
        drawContext.canvas.nativeCanvas.drawText(carLabel(car.name), x, y - cw * 1.1f, paint)
        paint.clearShadowLayer()
    }
}

/** Etiqueta corta del coche: "Fer" → FER, "Bot 2" → B2, "Ana López" → AL. */
fun carLabel(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(3)
        parts[1].all { it.isDigit() } -> parts[0].take(1) + parts[1].take(2)
        else -> parts[0].take(1) + parts[1].take(1)
    }.uppercase()
}
