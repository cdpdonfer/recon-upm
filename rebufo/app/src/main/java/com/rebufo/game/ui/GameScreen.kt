package com.rebufo.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rebufo.engine.Action
import com.rebufo.engine.Car
import com.rebufo.engine.Circuits
import com.rebufo.engine.Compound
import com.rebufo.engine.GameEngine
import com.rebufo.engine.GameState
import com.rebufo.engine.MoveOption
import com.rebufo.engine.Phase
import com.rebufo.engine.Rules
import com.rebufo.game.AppViewModel
import com.rebufo.game.Mode

@Composable
fun GameScreen(vm: AppViewModel) {
    val state by vm.game.collectAsState()
    val s = state ?: run {
        Box(Modifier.fillMaxSize().background(Asphalt), contentAlignment = Alignment.Center) { Text("Esperando la parrilla…") }
        return
    }
    GameContent(s, vm.mode, vm::isMine, vm::submit, vm::leaveToMenu)
}

@Composable
fun GameContent(
    s: GameState,
    mode: Mode,
    isMine: (Car) -> Boolean,
    submit: (Action) -> Unit,
    onLeave: () -> Unit,
) {
    val current = s.currentCar
    val mine = current != null && isMine(current)
    var confirmExit by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxSize().background(Asphalt)) {
        TrackView(
            state = s,
            interactive = mine,
            onPick = { opt, lane -> current?.let { submit(Action.Move(it.id, opt, lane)) } },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        Column(
            Modifier.width(320.dp).fillMaxHeight().background(Panel).verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Header(s, onExit = { confirmExit = true })
            if (current != null) {
                CarCard(s, current, highlight = true)
                when {
                    !mine -> WaitingPanel(s, current, mode)
                    s.phase == Phase.GEAR -> GearPanel(s, current, submit)
                    else -> MovePanel(s, current, submit)
                }
            }
            Standings(s)
            LogPanel(s)
        }
    }

    if (s.phase == Phase.FINISHED) ResultsDialog(s, onLeave)
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            confirmButton = { TextButton(onClick = { confirmExit = false; onLeave() }) { Text("Abandonar") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Seguir corriendo") } },
            text = {
                Text(
                    if (mode == Mode.HOST) "Eres el anfitrión: si sales, la carrera termina para todos."
                    else "¿Salir de la carrera?",
                )
            },
        )
    }
}

@Composable
private fun Header(s: GameState, onExit: () -> Unit) {
    val t = Circuits.track(s.config.circuitId)
    val leader = s.standings().firstOrNull()
    val lap = leader?.let { (t.lapOf(it.dist) + 1).coerceIn(1, s.config.laps) } ?: 1
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t.def.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Vuelta $lap/${s.config.laps} · Ronda ${s.round}", fontSize = 12.sp, color = Color(0xFF90A4AE))
        }
        TextButton(onClick = onExit) { Text("Salir") }
    }
}

@Composable
fun CarCard(s: GameState, car: Car, highlight: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(PanelHigh)
            .border(if (highlight) 2.dp else 0.dp, if (highlight) teamColor(car.team) else Color.Transparent, RoundedCornerShape(8.dp))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TeamDot(car.team, false, size = 22)
            Column(Modifier.weight(1f)) {
                Text(car.name, fontWeight = FontWeight.Bold)
                Text(
                    "${car.compound.label}${if (car.inPit) " · en boxes" else ""}${if (car.pitRequested) " · entra a boxes" else ""}",
                    fontSize = 11.sp, color = Color(0xFF90A4AE),
                )
            }
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (car.gear == 0) "N" else "${car.gear}", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Warn)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Pips("Neumáticos", car.tyres, car.compound.tyres, compoundColor(car.compound))
                Pips("Frenos", car.brakes, Rules.BRAKES, Color(0xFFFF7043))
                Pips("Caja", car.gearbox, Rules.GEARBOX, Color(0xFFAB47BC))
            }
            Column(Modifier.weight(1f)) {
                Pips("Motor", car.engine, Rules.ENGINE, Color(0xFF26C6DA))
                Pips("Carrocería", car.body, Rules.BODY, Color(0xFF9CCC65))
                Pips("ERS", car.battery, Rules.BATTERY_MAX, Color(0xFF42A5F5))
            }
        }
        val t = Circuits.track(s.config.circuitId)
        val here = t.cornerAt(car.dist)
        val info = if (here != null && car.cornerId == here.id) {
            val left = here.stops - car.stops
            if (left > 0) "En ${here.name}: faltan $left parada(s)" else "En ${here.name}: paradas cumplidas"
        } else {
            t.distanceToNextCorner(car.dist)?.let { (k, c) -> "Próxima: ${c.name} (${c.stops} parada${if (c.stops > 1) "s" else ""}) a $k casillas" }
        }
        info?.let { Text(it, fontSize = 12.sp, color = Warn, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
private fun Pips(label: String, value: Int, max: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
        Text(label, fontSize = 11.sp, modifier = Modifier.width(70.dp), color = Color(0xFFCFD8DC))
        repeat(max) { i ->
            Box(
                Modifier.padding(end = 2.dp).size(width = 10.dp, height = 10.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (i < value) color else Color(0xFF37474F)),
            )
        }
    }
}

@Composable
private fun WaitingPanel(s: GameState, car: Car, mode: Mode) {
    val who = if (car.bot) "${car.name} (bot) está pensando…" else "Turno de ${car.name}"
    val extra = if (mode == Mode.LOCAL && !car.bot) "Pásale el móvil." else ""
    Column {
        Text(who, fontWeight = FontWeight.SemiBold)
        if (extra.isNotEmpty()) Text(extra, fontSize = 12.sp, color = Color(0xFF90A4AE))
        if (s.phase == Phase.MOVE || s.phase == Phase.SLIPSTREAM) {
            Text("Tirada: ${s.moveTotal} casillas", fontSize = 13.sp, color = Warn)
        }
    }
}

@Composable
private fun GearPanel(s: GameState, car: Car, submit: (Action) -> Unit) {
    val choices = GameEngine.gearChoices(s, car)
    var ers by remember(car.id, s.version) { mutableStateOf(false) }
    var pit by remember(car.id, s.version) { mutableStateOf(car.pitRequested) }
    var pitCompound by remember(car.id, s.version) { mutableStateOf(car.pitCompound ?: car.compound) }
    var selected by remember(car.id, s.version) { mutableStateOf<Int?>(null) }
    val canPit = GameEngine.canPit(s, car)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Elige marcha", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            choices.forEach { c ->
                val sel = selected == c.gear
                val costly = c.cost.gearbox + c.cost.brakes + c.cost.engine > 0
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                !c.allowed -> Color(0xFF263238)
                                sel -> RaceRed
                                c.gear == car.gear -> Color(0xFF455A64)
                                else -> Color(0xFF37474F)
                            },
                        )
                        .border(if (costly && c.allowed) 1.dp else 0.dp, if (costly && c.allowed) Warn else Color.Transparent, RoundedCornerShape(6.dp))
                        .clickable(enabled = c.allowed) { selected = c.gear }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("${c.gear}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = if (c.allowed) Color.White else Color(0xFF546E7A))
                    Text("${Rules.minRoll(c.gear)}–${Rules.maxRoll(c.gear)}", fontSize = 10.sp, color = if (c.allowed) Color(0xFFCFD8DC) else Color(0xFF546E7A))
                }
            }
        }
        selected?.let { g ->
            val c = choices[g - 1]
            val parts = buildList {
                if (c.cost.gearbox > 0) add("−${c.cost.gearbox} caja")
                if (c.cost.brakes > 0) add("−${c.cost.brakes} freno")
                if (c.cost.engine > 0) add("−${c.cost.engine} motor")
            }
            if (parts.isNotEmpty()) Text("Reducción brusca: ${parts.joinToString(", ")}", fontSize = 12.sp, color = Warn)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = ers, onClick = { ers = !ers }, enabled = car.battery > 0,
                label = { Text("ERS +${Rules.ERS_BONUS} (${car.battery})", fontSize = 12.sp) },
            )
            FilterChip(
                selected = pit, onClick = { pit = !pit }, enabled = canPit || pit,
                label = { Text("Boxes", fontSize = 12.sp) },
            )
        }
        if (pit) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Montar:", fontSize = 12.sp)
                Compound.entries.forEach { c ->
                    FilterChip(c == pitCompound, { pitCompound = c }, { Text(c.label, fontSize = 11.sp) })
                }
            }
        }
        Button(
            onClick = { selected?.let { submit(Action.SelectGear(car.id, it, ers, pit && canPit, pitCompound)) } },
            enabled = selected != null,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RaceRed),
        ) { Text("🎲  Tirar dado", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun MovePanel(s: GameState, car: Car, submit: (Action) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (s.phase == Phase.SLIPSTREAM) {
            Text("¡Rebufo! Hasta ${Rules.SLIPSTREAM_CELLS} casillas gratis", fontWeight = FontWeight.Bold, color = PitBlue)
        } else {
            DiceBadge(s)
        }
        Text("Toca una casilla iluminada en la pista o elige aquí:", fontSize = 12.sp, color = Color(0xFF90A4AE))
        s.options.forEachIndexed { i, o ->
            val lane = if (car.lane in o.lanes) car.lane else o.lanes.minBy { kotlin.math.abs(it - car.lane) }
            OptionRow(o) { submit(Action.Move(car.id, i, lane)) }
        }
        if (s.phase == Phase.SLIPSTREAM) {
            OutlinedButton(onClick = { submit(Action.SkipSlipstream(car.id)) }, modifier = Modifier.fillMaxWidth()) {
                Text("No usar el rebufo")
            }
        }
    }
}

@Composable
private fun DiceBadge(s: GameState) {
    var shown by remember(s.version) { mutableStateOf(false) }
    LaunchedEffect(s.version) { shown = true }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (shown) "${s.lastRoll}" else "?", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color.Black)
        }
        Column {
            Text("Dado de ${s.lastRollGear}ª", fontSize = 12.sp, color = Color(0xFF90A4AE))
            Text("Avanzas ${s.moveTotal}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OptionRow(o: MoveOption, onClick: () -> Unit) {
    val (color, text) = when {
        o.pit -> PitBlue to "Entrar a boxes (${o.length})"
        o.spin -> Bad to "+${o.length} · TROMPO"
        else -> {
            val costs = buildList {
                if (o.brakeCost > 0) add("−${o.brakeCost} freno")
                if (o.tyreCost > 0) add("−${o.tyreCost} neum.")
                if (o.bodyCost > 0) add("−${o.bodyCost} carrocería")
            }
            val c = when {
                o.tyreCost > 0 || o.bodyCost > 0 -> Color(0xFFFF7043)
                o.brakeCost > 0 -> Warn
                else -> Ok
            }
            c to ("+${o.length}" + if (costs.isEmpty()) " · sin coste" else " · " + costs.joinToString(", "))
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.sp)
    }
}

@Composable
private fun Standings(s: GameState) {
    val t = Circuits.track(s.config.circuitId)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Clasificación", fontWeight = FontWeight.Bold)
        s.standings().forEachIndexed { i, c ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${i + 1}", Modifier.width(18.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                TeamDot(c.team, c.id == s.currentCarId, size = 14)
                Text(c.name, Modifier.weight(1f), fontSize = 13.sp)
                Text(
                    when {
                        c.finished -> "META"
                        c.dnf -> "ABAND."
                        else -> "V${(t.lapOf(c.dist) + 1).coerceAtLeast(1)} · ${c.gear}ª"
                    },
                    fontSize = 11.sp, color = Color(0xFF90A4AE),
                )
            }
        }
    }
}

@Composable
private fun LogPanel(s: GameState) {
    Column {
        Text("Radio de equipo", fontWeight = FontWeight.Bold)
        s.log.takeLast(8).reversed().forEach {
            Text(it, fontSize = 11.sp, color = Color(0xFFB0BEC5))
        }
    }
}

@Composable
private fun ResultsDialog(s: GameState, onExit: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = { TextButton(onClick = onExit) { Text("Volver al menú") } },
        title = { Text("🏁 Resultados · ${Circuits.track(s.config.circuitId).def.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                s.standings().forEachIndexed { i, c ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (c.dnf) "—" else "P${i + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp))
                        TeamDot(c.team, false, size = 18)
                        Text(c.name, Modifier.weight(1f))
                        Text(
                            if (c.dnf) "Abandono" else "${c.turns} turnos · ${c.pitStops} paradas",
                            fontSize = 12.sp, color = Color(0xFF90A4AE),
                        )
                    }
                }
            }
        },
    )
}
