package com.rebufo.game.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rebufo.engine.BotLevel
import com.rebufo.engine.Championship
import com.rebufo.engine.Circuits
import com.rebufo.engine.Compound
import com.rebufo.engine.GridMode
import com.rebufo.engine.PlayerSetup
import com.rebufo.engine.Teams
import com.rebufo.game.AppViewModel
import com.rebufo.game.Profile
import com.rebufo.game.Screen

// ====================================================================== permisos

private fun nearbyPermissions(): Array<String> {
    val list = mutableListOf<String>()
    // Desde Android 13 el Wi-Fi cercano ya no necesita ubicación (el manifiesto la limita a ≤ 12).
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
        list += Manifest.permission.ACCESS_FINE_LOCATION
        list += Manifest.permission.ACCESS_COARSE_LOCATION
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        list += Manifest.permission.BLUETOOTH_SCAN
        list += Manifest.permission.BLUETOOTH_ADVERTISE
        list += Manifest.permission.BLUETOOTH_CONNECT
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) list += Manifest.permission.NEARBY_WIFI_DEVICES
    return list.toTypedArray()
}

/** Devuelve una función que pide los permisos de conexión cercana y ejecuta [onGranted] si se conceden. */
@Composable
private fun rememberNearbyGate(vm: AppViewModel, onGranted: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val required = nearbyPermissions().filter { it != Manifest.permission.ACCESS_COARSE_LOCATION }
        if (required.all { res[it] == true || ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }) {
            onGranted()
        } else {
            vm.notice = "Sin permisos de dispositivos cercanos no se pueden conectar los móviles. " +
                "Actívalos en Ajustes > Aplicaciones > Rebufo > Permisos."
        }
    }
    return {
        val perms = nearbyPermissions()
        if (perms.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }) onGranted()
        else launcher.launch(perms)
    }
}

// ====================================================================== menú

@Composable
fun MenuScreen(vm: AppViewModel) {
    val host = rememberNearbyGate(vm) { vm.openHost() }
    val join = rememberNearbyGate(vm) { vm.openJoin() }
    val saved = vm.savedRace
    val ch = vm.championship?.takeIf { !it.finished }
    Row(
        Modifier.fillMaxSize().background(Asphalt).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("REBUFO", fontSize = 52.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, color = RaceRed)
            Text("Carreras a dados en circuitos reales · sin internet", color = Color(0xFFB0BEC5))
            Spacer(Modifier.height(12.dp))
            ProfileEditor(vm.profile, onChange = vm::updateProfile)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(vm.assists, vm::toggleAssists, { Text("Consejos ★", fontSize = 12.sp) })
                FilterChip(vm.fastBots, vm::toggleFastBots, { Text("Bots rápidos", fontSize = 12.sp) })
                TextButton(onClick = vm::reopenTutorial) { Text("Tutorial", fontSize = 12.sp) }
            }
        }
        Spacer(Modifier.width(24.dp))
        Column(Modifier.width(300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (saved != null) {
                val c = Circuits.byId(saved.config.circuitId)
                BigButton("Continuar carrera", "${c.name} · ronda ${saved.round}", color = Ok) { vm.resumeRace() }
            }
            BigButton("Carrera rápida", "Contra bots o pasándoos el móvil") { vm.openLocalSetup() }
            BigButton(
                if (ch != null) "Seguir campeonato" else "Campeonato",
                if (ch != null) "GP ${ch.round + 1} de ${ch.circuits.size}: ${Circuits.byId(ch.nextCircuit!!).name}"
                else "${Circuits.ALL.size} Grandes Premios con puntos",
            ) { if (ch != null) vm.nextGrandPrix() else vm.openLocalSetup(championship = true) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { BigButton("Crear sala", "Anfitrión", compact = true) { host() } }
                Box(Modifier.weight(1f)) { BigButton("Unirse", "Sala cercana", compact = true) { join() } }
            }
            OutlinedButton(onClick = { vm.go(Screen.RULES) }, modifier = Modifier.fillMaxWidth()) { Text("Reglas") }
        }
    }

}

@Composable
private fun BigButton(
    title: String,
    subtitle: String,
    color: Color = RaceRed,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(if (compact) 56.dp else 60.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = if (compact) 15.sp else 17.sp, maxLines = 1)
            Text(subtitle, fontSize = 12.sp, color = Color(0xFFFFEBEE), maxLines = 1)
        }
    }
}

@Composable
fun ProfileEditor(p: Profile, onChange: (Profile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = p.name,
            onValueChange = { onChange(p.copy(name = it.take(14))) },
            label = { Text("Tu nombre") },
            singleLine = true,
            modifier = Modifier.width(260.dp),
        )
        TeamPicker(p.team) { onChange(p.copy(team = it)) }
        CompoundPicker(p.compound) { onChange(p.copy(compound = it)) }
    }
}

@Composable
fun TeamPicker(selected: Int, onSelect: (Int) -> Unit) {
    Column {
        Text("Escudería: ${Teams.ALL[selected].name}", fontSize = 13.sp, color = Color(0xFFB0BEC5))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            Teams.ALL.forEachIndexed { i, _ -> TeamDot(i, i == selected, Modifier.clickable { onSelect(i) }) }
        }
    }
}

@Composable
fun TeamDot(team: Int, selected: Boolean, modifier: Modifier = Modifier, size: Int = 28) {
    Box(
        modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(teamColor(team))
            .border(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color(0x66FFFFFF), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size((size / 3).dp).clip(CircleShape).background(teamAccent(team)))
    }
}

@Composable
fun CompoundPicker(selected: Compound, onSelect: (Compound) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Neumático:", fontSize = 13.sp, color = Color(0xFFB0BEC5))
        Compound.entries.forEach { c ->
            FilterChip(
                selected = c == selected,
                onClick = { onSelect(c) },
                label = { Text(compoundLabel(c), fontSize = 12.sp) },
            )
        }
    }
}

fun compoundLabel(c: Compound) = when (c) {
    Compound.SOFT -> "Blando (3, +1)"
    Compound.MEDIUM -> "Medio (5)"
    Compound.HARD -> "Duro (7)"
}

fun compoundColor(c: Compound) = when (c) {
    Compound.SOFT -> Color(0xFFE53935)
    Compound.MEDIUM -> Color(0xFFFFD600)
    Compound.HARD -> Color(0xFFECEFF1)
}

// ====================================================================== configuración común

@Composable
fun RaceConfig(vm: AppViewModel, editable: Boolean = true, showCircuits: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showCircuits) Text("Circuito", fontWeight = FontWeight.Bold)
        if (showCircuits) Circuits.ALL.forEach { c ->
            val sel = c.id == vm.circuitId
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) PanelHigh else Panel)
                    .border(if (sel) 2.dp else 0.dp, if (sel) RaceRed else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable(enabled = editable) { vm.selectCircuit(c.id) }
                    .padding(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${c.name} · ${c.country}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    vm.record(c.id)?.let { r ->
                        Text(
                            (if (r.best > 0) "Mejor P${r.best}" else "Sin terminar") + if (r.wins > 0) " · ${r.wins}🏆" else "",
                            fontSize = 11.sp, color = Warn,
                        )
                    }
                }
                Text("${c.segments} casillas · ${c.corners.size} curvas — ${c.description}", fontSize = 12.sp, color = Color(0xFFB0BEC5))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Vueltas", fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.changeLaps(vm.laps - 1) }, enabled = editable) { Text("−", fontSize = 20.sp) }
            Text("${vm.laps}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.changeLaps(vm.laps + 1) }, enabled = editable) { Text("+", fontSize = 20.sp) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Bots", fontWeight = FontWeight.Bold)
            BotLevel.entries.forEach { l ->
                FilterChip(vm.botLevel == l, { vm.changeBotLevel(l) }, { Text(l.label) }, enabled = editable)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Parrilla", fontWeight = FontWeight.Bold)
            FilterChip(vm.gridMode == GridMode.QUALIFYING, { vm.changeGrid(GridMode.QUALIFYING) }, { Text("Clasificación") }, enabled = editable)
            FilterChip(vm.gridMode == GridMode.RANDOM, { vm.changeGrid(GridMode.RANDOM) }, { Text("Al azar") }, enabled = editable)
        }
    }
}

@Composable
private fun SetupScaffold(title: String, onBack: () -> Unit, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Asphalt).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Volver") }
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { left() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { right() }
        }
    }
}

// ====================================================================== partida en un móvil

@Composable
fun LocalSetupScreen(vm: AppViewModel) {
    val champ = vm.setupChampionship
    SetupScaffold(if (champ) "Nuevo campeonato" else "Carrera rápida", { vm.go(Screen.MENU) }, left = {
        Text("Pilotos (${vm.seats.size}/${AppViewModel.MAX_CARS})", fontWeight = FontWeight.Bold)
        vm.seats.forEachIndexed { i, seat ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(Panel).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamDot(seat.team, true, Modifier.clickable { vm.seats[i] = seat.copy(team = (seat.team + 1) % Teams.ALL.size) })
                    OutlinedTextField(
                        value = seat.name,
                        onValueChange = { vm.seats[i] = seat.copy(name = it.take(14)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(seat.bot, { vm.seats[i] = seat.copy(bot = !seat.bot) }, { Text(if (seat.bot) "Bot" else "Humano") })
                    if (vm.seats.size > 1) TextButton(onClick = { vm.seats.removeAt(i) }) { Text("✕") }
                }
                CompoundPicker(seat.compound) { vm.seats[i] = seat.copy(compound = it) }
            }
        }
        if (vm.seats.size < AppViewModel.MAX_CARS) {
            OutlinedButton(onClick = {
                val used = vm.seats.map { it.team }.toSet()
                val team = (0 until Teams.ALL.size).firstOrNull { it !in used } ?: 0
                val humans = vm.seats.count { !it.bot }
                val bot = humans >= AppViewModel.MAX_HUMANS
                vm.seats += com.rebufo.game.SeatSetup(if (bot) "Bot ${vm.seats.size}" else "Piloto ${vm.seats.size + 1}", team, bot, Compound.MEDIUM)
            }) { Text("+ Añadir piloto") }
        }
        Text("Toca el color para cambiar de escudería.", fontSize = 12.sp, color = Color(0xFF90A4AE))
    }, right = {
        if (champ) {
            Text("Calendario", fontWeight = FontWeight.Bold)
            Circuits.ALL.forEachIndexed { i, c ->
                Text("GP ${i + 1} · ${c.name} (${c.country})", fontSize = 13.sp, color = Color(0xFFB0BEC5))
            }
            Text(
                "Puntos: ${Championship.POINTS.take(6).joinToString("-")} para los 6 primeros.",
                fontSize = 12.sp, color = Color(0xFF90A4AE), modifier = Modifier.padding(vertical = 6.dp),
            )
        }
        RaceConfig(vm, showCircuits = !champ)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { if (champ) vm.startChampionship() else vm.startLocal() },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            enabled = vm.seats.count { !it.bot } in 1..AppViewModel.MAX_HUMANS,
        ) { Text(if (champ) "Empezar campeonato" else "¡A la parrilla!", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    })
}

// ====================================================================== anfitrión

@Composable
fun HostLobbyScreen(vm: AppViewModel) {
    SetupScaffold("Sala de ${vm.profile.name}", { vm.leaveToMenu() }, left = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Esperando jugadores cercanos… (Bluetooth y Wi-Fi activados)", fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        PlayerList(vm.lobbyPreview())
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bots", fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.changeBots(vm.botCount - 1) }) { Text("−", fontSize = 20.sp) }
            Text("${vm.botCount}", fontSize = 20.sp)
            TextButton(onClick = { vm.changeBots(vm.botCount + 1) }) { Text("+", fontSize = 20.sp) }
        }
        Spacer(Modifier.height(8.dp))
        ProfileEditor(vm.profile, vm::updateProfile)
    }, right = {
        RaceConfig(vm)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { vm.startHostedGame() },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Empezar carrera (${vm.lobbyPreview().size} coches)", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    })
}

@Composable
private fun PlayerList(players: List<PlayerSetup>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        players.forEach { p ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Panel).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TeamDot(p.team, false, size = 22)
                Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        p.bot -> "Bot"
                        p.owner == "host" -> "Anfitrión"
                        else -> "Invitado"
                    },
                    fontSize = 12.sp, color = Color(0xFF90A4AE),
                )
                Box(Modifier.size(12.dp).clip(CircleShape).background(compoundColor(p.compound)))
            }
        }
    }
}

// ====================================================================== invitado

@Composable
fun JoinScreen(vm: AppViewModel) {
    val rooms by vm.foundRooms.collectAsState()
    val lobby = vm.clientLobby
    SetupScaffold("Unirse a una sala", { vm.leaveToMenu() }, left = {
        if (vm.hostEndpoint == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Buscando salas cercanas…", fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            if (rooms.isEmpty()) {
                Text("Pide al anfitrión que pulse «Crear sala». Tened Bluetooth y Wi-Fi encendidos.", fontSize = 13.sp, color = Color(0xFF90A4AE))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(240.dp)) {
                items(rooms.entries.toList(), key = { it.key }) { (id, name) ->
                    Button(
                        onClick = { vm.joinRoom(id) },
                        enabled = vm.connecting == null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (vm.connecting == id) "Conectando a $name…" else name) }
                }
            }
        } else {
            Text("Conectado. Esperando a que el anfitrión empiece…", color = Ok)
            Spacer(Modifier.height(8.dp))
            lobby?.let { PlayerList(it.players) }
        }
    }, right = {
        ProfileEditor(vm.profile, vm::updateProfile)
        Spacer(Modifier.height(12.dp))
        lobby?.let {
            val c = Circuits.byId(it.circuitId)
            Text("Carrera: ${c.name} · ${it.laps} vuelta(s)", fontWeight = FontWeight.Bold)
            Text(c.description, fontSize = 12.sp, color = Color(0xFFB0BEC5))
        }
    })
}

// ====================================================================== reglas

@Composable
fun RulesScreen(vm: AppViewModel) {
    val text = remember { RULES_TEXT }
    Column(Modifier.fillMaxSize().background(Asphalt).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.go(Screen.MENU) }) { Text("‹ Volver") }
            Text("Reglamento", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            text.forEach { (h, body) ->
                Text(h, fontWeight = FontWeight.Bold, color = RaceRed, modifier = Modifier.padding(top = 10.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val RULES_TEXT = listOf(
    "Objetivo" to "Completar las vueltas antes que nadie. Cada turno eliges marcha, tiras su dado y avanzas exactamente esas casillas.",
    "Marchas y dados" to "1ª: 1–2 · 2ª: 2–4 · 3ª: 4–7 · 4ª: 6–11 · 5ª: 10–16 · 6ª: 15–22.\n" +
        "Solo puedes subir una marcha por turno. Bajar una es gratis; bajar 2 cuesta 1 punto de caja; bajar 3 cuesta caja + freno; bajar 4 o más cuesta caja + freno + motor. Siempre se sale en 1ª.",
    "Frenar" to "Puedes avanzar menos de lo que marca el dado gastando 1 punto de freno por casilla. Si un coche te cierra el paso y no tienes frenos suficientes, tocas: −1 carrocería.",
    "Curvas" to "Cada curva tiene un número de paradas: debes terminar tu turno dentro de ella ese número de veces antes de salir. Si sales con paradas pendientes, pierdes neumáticos: casillas que te pasas × paradas que faltan. Si no te llegan los neumáticos: TROMPO (te quedas a la salida, vuelves a 1ª y pierdes 1 de carrocería).",
    "Neumáticos" to "Blando: 3 puntos pero +1 casilla en cada tirada. Medio: 5 puntos. Duro: 7 puntos.",
    "Motor" to "En 5ª o 6ª, sacar el máximo del dado castiga el motor (−1). Sin motor no puedes subir de 4ª.",
    "ERS" to "Gasta 1 de batería para sumar +2 casillas a la tirada. La batería se recarga (+1, máx. 3) cada vez que terminas el turno dentro de una curva.",
    "Rebufo" to "Si acabas en 4ª o más, fuera de curva y justo detrás de otro coche (mismo carril o contiguo), puedes avanzar hasta 3 casillas más gratis.",
    "Boxes" to "Al elegir marcha puedes pedir boxes. Cuando llegues a la meta paras allí: neumáticos nuevos (eliges compuesto) y +1 freno. Al salir, máximo 2ª.",
    "Carrocería" to "3 puntos. Si llega a 0, abandonas.",
    "Orden de turno" to "Cada ronda mueve primero el coche que va delante.",
    "Campeonato" to "Los ${Circuits.ALL.size} circuitos seguidos con los mismos pilotos. Puntos por carrera: 25, 18, 15, 12, 10 y 8. Gana quien más sume; en caso de empate, quien tenga más victorias.",
    "Consejos ★" to "Con los consejos activados, la ★ marca la marcha y el destino que elegiría un bot experto. Desactívalos en el menú cuando ya domines el juego.",
    "Créditos de los trazados" to "Montecarlo, Madrid IFEMA y Silverstone: proyecto f1-circuits © 2019-2025 Tomislav Bacinger (licencia MIT). " +
        "Jarama: © colaboradores de OpenStreetMap (licencia ODbL). Formas reales simplificadas en casillas.",
    "Multijugador" to "Hasta 4 jugadores, cada uno con su móvil y sin internet (Bluetooth/Wi-Fi). Un móvil crea la sala y los demás se unen. El anfitrión puede añadir bots. Si alguien se desconecta, un bot sigue con su coche.",
)
