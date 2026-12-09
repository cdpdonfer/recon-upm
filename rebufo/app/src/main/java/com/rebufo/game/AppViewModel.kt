package com.rebufo.game

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rebufo.engine.Action
import com.rebufo.engine.Bot
import com.rebufo.engine.Car
import com.rebufo.engine.Circuits
import com.rebufo.engine.Compound
import com.rebufo.engine.GameConfig
import com.rebufo.engine.GameEngine
import com.rebufo.engine.GameState
import com.rebufo.engine.GridMode
import com.rebufo.engine.IllegalActionException
import com.rebufo.engine.LobbyState
import com.rebufo.engine.NetMessage
import com.rebufo.engine.Phase
import com.rebufo.engine.PlayerSetup
import com.rebufo.engine.Teams
import com.rebufo.game.net.NearbyLink
import com.rebufo.game.ui.BoardCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class Screen { MENU, LOCAL_SETUP, HOST_LOBBY, JOIN, GAME, RULES }
enum class Mode { LOCAL, HOST, CLIENT }

data class Profile(val name: String, val team: Int, val compound: Compound)

/** Fila editable de la pantalla de partida en un solo móvil. */
data class SeatSetup(val name: String, val team: Int, val bot: Boolean, val compound: Compound)

class AppViewModel(app: Application) : AndroidViewModel(app), NearbyLink.Listener {

    private val prefs = app.getSharedPreferences("rebufo", 0)

    var screen by mutableStateOf(Screen.MENU)
        private set
    var mode by mutableStateOf(Mode.LOCAL)
        private set
    var profile by mutableStateOf(
        Profile(
            prefs.getString("name", null) ?: "Piloto",
            prefs.getInt("team", 0).coerceIn(0, Teams.ALL.lastIndex),
            Compound.entries.getOrElse(prefs.getInt("compound", 1)) { Compound.MEDIUM },
        ),
    )
        private set

    /** Mensaje para mostrar en un diálogo (errores de red, acciones rechazadas…). */
    var notice by mutableStateOf<String?>(null)

    private val _game = MutableStateFlow<GameState?>(null)
    val game: StateFlow<GameState?> = _game

    /** Identificador de este móvil en la partida ("local", "host" o el id que asigna el anfitrión). */
    var myOwner by mutableStateOf("local")
        private set

    // ---------------- configuración de carrera (local y anfitrión)
    var circuitId by mutableStateOf(Circuits.ALL.first().id)
    var laps by mutableStateOf(Circuits.ALL.first().defaultLaps)
    var gridMode by mutableStateOf(GridMode.QUALIFYING)

    // ---------------- partida en un móvil
    val seats = mutableStateListOf(
        SeatSetup(profile.name, profile.team, false, profile.compound),
        SeatSetup("Bot 1", (profile.team + 1) % Teams.ALL.size, true, Compound.MEDIUM),
    )

    // ---------------- anfitrión
    val remotes = mutableStateListOf<Pair<String, PlayerSetup>>()
    var botCount by mutableStateOf(1)

    // ---------------- invitado
    var hostEndpoint by mutableStateOf<String?>(null)
        private set
    var connecting by mutableStateOf<String?>(null)
        private set
    var clientLobby by mutableStateOf<LobbyState?>(null)
        private set

    private val link: NearbyLink by lazy { NearbyLink(app).also { it.listener = this } }
    val foundRooms get() = link.found

    init {
        warmBoard(circuitId)
        viewModelScope.launch {
            _game.collectLatest { s ->
                if (s == null || mode == Mode.CLIENT) return@collectLatest
                val car = s.currentCar ?: return@collectLatest
                if (car.bot) {
                    delay(if (s.phase == Phase.GEAR) 700 else 900)
                    Bot.decide(s)?.let { applyAuthoritative(it) }
                }
            }
        }
    }

    // ================================================================ navegación

    fun go(target: Screen) {
        screen = target
    }

    fun updateProfile(p: Profile) {
        profile = p
        prefs.edit().putString("name", p.name).putInt("team", p.team).putInt("compound", p.compound.ordinal).apply()
        if (mode == Mode.CLIENT) hostEndpoint?.let { link.send(it, NetMessage.Setup(p.team, p.compound)) }
        if (mode == Mode.HOST) broadcastLobby()
    }

    /** Pinta el tablero en segundo plano para que la carrera empiece sin esperas. */
    private fun warmBoard(id: String) {
        viewModelScope.launch(Dispatchers.Default) { runCatching { BoardCache.get(id) } }
    }

    fun selectCircuit(id: String) {
        circuitId = id
        warmBoard(id)
        laps = Circuits.byId(id).defaultLaps
        if (mode == Mode.HOST) broadcastLobby()
    }

    fun changeLaps(v: Int) {
        laps = v.coerceIn(1, 5)
        if (mode == Mode.HOST) broadcastLobby()
    }

    fun changeGrid(g: GridMode) {
        gridMode = g
        if (mode == Mode.HOST) broadcastLobby()
    }

    fun leaveToMenu() {
        if (mode != Mode.LOCAL) link.stopAll()
        _game.value = null
        remotes.clear()
        hostEndpoint = null
        connecting = null
        clientLobby = null
        mode = Mode.LOCAL
        myOwner = "local"
        screen = Screen.MENU
    }

    // ================================================================ partida local

    fun openLocalSetup() {
        mode = Mode.LOCAL
        if (seats.isNotEmpty() && !seats[0].bot) seats[0] = seats[0].copy(name = profile.name)
        screen = Screen.LOCAL_SETUP
    }

    fun startLocal() {
        mode = Mode.LOCAL
        myOwner = "local"
        val players = seats.map {
            PlayerSetup(it.name.ifBlank { "Piloto" }, it.team, if (it.bot) "bot" else "local", it.bot, it.compound)
        }
        _game.value = GameEngine.newGame(GameConfig(circuitId, laps, gridMode), players)
        screen = Screen.GAME
    }

    // ================================================================ anfitrión

    fun openHost() {
        mode = Mode.HOST
        myOwner = "host"
        remotes.clear()
        link.startHosting("Sala de ${profile.name}")
        screen = Screen.HOST_LOBBY
    }

    private fun lobbyPlayers(): List<PlayerSetup> {
        val humans = listOf(PlayerSetup(profile.name, profile.team, "host", false, profile.compound)) +
            remotes.map { it.second }
        val used = humans.map { it.team }.toMutableSet()
        val bots = (1..botCount).map { i ->
            val team = (0 until Teams.ALL.size).firstOrNull { it !in used } ?: (i % Teams.ALL.size)
            used += team
            PlayerSetup("Bot $i", team, "bot", true, Compound.MEDIUM)
        }
        return humans + bots
    }

    fun changeBots(v: Int) {
        botCount = v.coerceIn(0, MAX_CARS - 1 - remotes.size)
        broadcastLobby()
    }

    private fun broadcastLobby() {
        if (mode != Mode.HOST) return
        botCount = botCount.coerceIn(0, MAX_CARS - 1 - remotes.size)
        link.broadcast(NetMessage.Lobby(LobbyState(lobbyPlayers(), circuitId, laps, gridMode)))
    }

    fun lobbyPreview(): List<PlayerSetup> = lobbyPlayers()

    fun startHostedGame() {
        link.stopHosting()
        val s = GameEngine.newGame(GameConfig(circuitId, laps, gridMode), lobbyPlayers())
        _game.value = s
        link.broadcast(NetMessage.State(s))
        screen = Screen.GAME
    }

    // ================================================================ invitado

    fun openJoin() {
        mode = Mode.CLIENT
        hostEndpoint = null
        clientLobby = null
        connecting = null
        link.startDiscovery()
        screen = Screen.JOIN
    }

    fun joinRoom(endpointId: String) {
        connecting = endpointId
        link.connect(endpointId, profile.name)
    }

    // ================================================================ acciones de juego

    fun isMine(car: Car): Boolean = !car.bot && (mode == Mode.LOCAL || car.owner == myOwner)

    fun submit(action: Action) {
        if (mode == Mode.CLIENT) {
            hostEndpoint?.let { link.send(it, NetMessage.Act(action)) }
        } else {
            applyAuthoritative(action)
        }
    }

    private fun applyAuthoritative(action: Action) {
        val s = _game.value ?: return
        try {
            val next = GameEngine.apply(s, action)
            _game.value = next
            if (mode == Mode.HOST) link.broadcast(NetMessage.State(next))
        } catch (e: IllegalActionException) {
            notice = e.message
        }
    }

    // ================================================================ red

    override fun onConnected(endpointId: String, name: String) {
        when (mode) {
            Mode.HOST -> Unit // espera al Hello
            Mode.CLIENT -> {
                hostEndpoint = endpointId
                connecting = null
                link.stopDiscovery()
                link.send(endpointId, NetMessage.Hello(profile.name, profile.team, profile.compound))
            }
            Mode.LOCAL -> link.disconnect(endpointId)
        }
    }

    override fun onDisconnected(endpointId: String) {
        when (mode) {
            Mode.HOST -> {
                val idx = remotes.indexOfFirst { it.first == endpointId }
                if (idx >= 0) {
                    val name = remotes[idx].second.name
                    remotes.removeAt(idx)
                    val s = _game.value
                    if (s != null) {
                        // Su coche pasa a manos de un bot para que la carrera siga.
                        val cars = s.cars.map { if (it.owner == endpointId) it.copy(bot = true, owner = "bot") else it }
                        val next = s.copy(cars = cars, log = s.log + "$name se ha desconectado: le sustituye un bot.", version = s.version + 1)
                        _game.value = next
                        link.broadcast(NetMessage.State(next))
                    } else {
                        broadcastLobby()
                    }
                }
            }
            Mode.CLIENT -> if (endpointId == hostEndpoint) {
                hostEndpoint = null
                notice = "Se ha perdido la conexión con el anfitrión."
            }
            Mode.LOCAL -> Unit
        }
    }

    override fun onMessage(endpointId: String, message: NetMessage) {
        if (mode == Mode.HOST) handleAsHost(endpointId, message) else if (mode == Mode.CLIENT) handleAsClient(message)
    }

    private fun handleAsHost(endpointId: String, m: NetMessage) {
        when (m) {
            is NetMessage.Hello -> {
                val humans = 1 + remotes.size
                when {
                    m.protocol != NetMessage.PROTOCOL -> reject(endpointId, "Versión del juego distinta: actualizad la app.")
                    _game.value != null -> reject(endpointId, "La carrera ya ha empezado.")
                    humans >= MAX_HUMANS -> reject(endpointId, "La sala está llena ($MAX_HUMANS jugadores).")
                    else -> {
                        remotes.removeAll { it.first == endpointId }
                        remotes += endpointId to PlayerSetup(m.name, m.team, endpointId, false, m.compound)
                        link.send(endpointId, NetMessage.Welcome(endpointId))
                        broadcastLobby()
                    }
                }
            }
            is NetMessage.Setup -> {
                val idx = remotes.indexOfFirst { it.first == endpointId }
                if (idx >= 0 && _game.value == null) {
                    remotes[idx] = endpointId to remotes[idx].second.copy(team = m.team, compound = m.compound)
                    broadcastLobby()
                }
            }
            is NetMessage.Act -> {
                val s = _game.value ?: return
                val car = s.cars.firstOrNull { it.id == m.action.carId }
                if (car == null || car.owner != endpointId) {
                    link.send(endpointId, NetMessage.Error("Ese coche no es tuyo."))
                    return
                }
                try {
                    val next = GameEngine.apply(s, m.action)
                    _game.value = next
                    link.broadcast(NetMessage.State(next))
                } catch (e: IllegalActionException) {
                    link.send(endpointId, NetMessage.Error(e.message ?: "Acción no válida"))
                    link.send(endpointId, NetMessage.State(s))
                }
            }
            else -> Unit
        }
    }

    private fun reject(endpointId: String, why: String) {
        link.send(endpointId, NetMessage.Error(why))
        viewModelScope.launch {
            delay(500)
            link.disconnect(endpointId)
        }
    }

    private fun handleAsClient(m: NetMessage) {
        when (m) {
            is NetMessage.Welcome -> myOwner = m.owner
            is NetMessage.Lobby -> {
                if (clientLobby?.circuitId != m.lobby.circuitId) warmBoard(m.lobby.circuitId)
                clientLobby = m.lobby
            }
            is NetMessage.State -> {
                val cur = _game.value
                if (cur == null || m.state.version >= cur.version || m.state.seed != cur.seed) {
                    _game.value = m.state
                }
                if (screen != Screen.GAME) screen = Screen.GAME
            }
            is NetMessage.Error -> notice = m.message
            else -> Unit
        }
    }

    override fun onError(message: String) {
        connecting = null
        notice = message
    }

    override fun onCleared() {
        if (mode != Mode.LOCAL) link.stopAll()
        super.onCleared()
    }

    companion object {
        const val MAX_HUMANS = 4
        const val MAX_CARS = 6
    }
}
