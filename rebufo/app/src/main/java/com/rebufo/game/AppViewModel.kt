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
import com.rebufo.engine.BotLevel
import com.rebufo.engine.Car
import com.rebufo.engine.Championship
import com.rebufo.engine.GameJson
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
import com.rebufo.game.ui.BoardQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class Screen { MENU, LOCAL_SETUP, HOST_LOBBY, JOIN, GAME, RULES }

/** Mejor resultado del jugador en un circuito. */
data class Record(val best: Int, val wins: Int, val races: Int)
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

    // ---------------- ajustes
    /** Consejos de marcha y destino (recomendado para aprender). */
    var assists by mutableStateOf(prefs.getBoolean("assists", true))
        private set
    /** Bots que juegan más rápido para no esperar. */
    var fastBots by mutableStateOf(prefs.getBoolean("fastBots", false))
        private set
    /** Mostrar el tutorial la primera vez que se corre. */
    var showTutorial by mutableStateOf(!prefs.getBoolean("tutorialSeen", false))
        private set

    fun toggleAssists() { assists = !assists; prefs.edit().putBoolean("assists", assists).apply() }
    fun toggleFastBots() { fastBots = !fastBots; prefs.edit().putBoolean("fastBots", fastBots).apply() }
    fun tutorialDone() { showTutorial = false; prefs.edit().putBoolean("tutorialSeen", true).apply() }
    fun reopenTutorial() { showTutorial = true }

    // ---------------- configuración de carrera (local y anfitrión)
    var circuitId by mutableStateOf(Circuits.ALL.first().id)
    var laps by mutableStateOf(Circuits.ALL.first().defaultLaps)
    var gridMode by mutableStateOf(GridMode.QUALIFYING)
    var botLevel by mutableStateOf(BotLevel.entries.getOrElse(prefs.getInt("botLevel", 1)) { BotLevel.NORMAL })
        private set

    fun changeBotLevel(l: BotLevel) {
        botLevel = l
        prefs.edit().putInt("botLevel", l.ordinal).apply()
    }

    // ---------------- campeonato (en un móvil)
    var championship by mutableStateOf(loadJson<Championship>("championship"))
        private set
    /** La partida local en curso es una carrera del campeonato. */
    var inChampionship by mutableStateOf(prefs.getBoolean("inChampionship", false))
        private set
    /** Partida local guardada para poder continuarla si Android cierra la app. */
    var savedRace by mutableStateOf(loadJson<GameState>("savedRace"))
        private set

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
        BoardQuality.configure(app)
        warmBoard(circuitId)
        viewModelScope.launch {
            _game.collectLatest { s ->
                if (s == null || mode == Mode.CLIENT) return@collectLatest
                if (mode == Mode.LOCAL) persistRace(s)
                if (s.phase == Phase.FINISHED) { onRaceFinished(s); return@collectLatest }
                val car = s.currentCar ?: return@collectLatest
                if (car.bot) {
                    val slow = if (s.phase == Phase.GEAR) 700L else 1000L
                    delay(if (fastBots) slow / 3 else slow)
                    Bot.decide(s)?.let { applyAuthoritative(it) }
                }
            }
        }
    }

    private inline fun <reified T> loadJson(key: String): T? =
        prefs.getString(key, null)?.let { runCatching { GameJson.decodeFromString(kotlinx.serialization.serializer<T>(), it) }.getOrNull() }

    private inline fun <reified T> saveJson(key: String, value: T?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, GameJson.encodeToString(kotlinx.serialization.serializer<T>(), value)) }.apply()
    }

    private fun persistRace(s: GameState) {
        val keep = if (s.phase == Phase.FINISHED) null else s
        savedRace = keep
        saveJson("savedRace", keep)
    }

    /** Continúa la partida local que quedó a medias. */
    fun resumeRace() {
        val s = savedRace ?: return
        mode = Mode.LOCAL
        myOwner = "local"
        circuitId = s.config.circuitId
        warmBoard(s.config.circuitId)
        _game.value = s
        screen = Screen.GAME
    }

    fun discardSavedRace() {
        savedRace = null
        saveJson<GameState>("savedRace", null)
        if (inChampionship) markChampionshipRace(false)
    }

    private fun markChampionshipRace(v: Boolean) {
        inChampionship = v
        prefs.edit().putBoolean("inChampionship", v).apply()
    }

    // ================================================================ récords

    private var recordedSeed: Long? = null

    fun record(circuit: String): Record? {
        val races = prefs.getInt("races_$circuit", 0)
        if (races == 0) return null
        return Record(prefs.getInt("best_$circuit", 0), prefs.getInt("wins_$circuit", 0), races)
    }

    /** Guarda el resultado del jugador de este móvil y suma puntos de campeonato (una sola vez por carrera). */
    private fun onRaceFinished(s: GameState) {
        if (recordedSeed == s.seed) return
        recordedSeed = s.seed
        val me = s.cars.firstOrNull { !it.bot && (it.owner == myOwner || (mode == Mode.LOCAL && it.owner == "local")) }
        if (me != null) {
            val id = s.config.circuitId
            val place = if (me.finished) me.place else 0
            val best = prefs.getInt("best_$id", 0)
            prefs.edit()
                .putInt("races_$id", prefs.getInt("races_$id", 0) + 1)
                .putInt("wins_$id", prefs.getInt("wins_$id", 0) + if (place == 1) 1 else 0)
                .putInt("best_$id", if (place > 0 && (best == 0 || place < best)) place else best)
                .apply()
        }
        if (mode == Mode.LOCAL && inChampionship) {
            championship?.let { ch ->
                val next = ch.record(s)
                championship = next
                saveJson("championship", next)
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

    /** La pantalla de configuración local está preparando un campeonato. */
    var setupChampionship by mutableStateOf(false)
        private set

    fun openLocalSetup(championship: Boolean = false) {
        setupChampionship = championship
        mode = Mode.LOCAL
        if (seats.isNotEmpty() && !seats[0].bot) seats[0] = seats[0].copy(name = profile.name)
        screen = Screen.LOCAL_SETUP
    }

    private fun seatPlayers() = seats.map {
        PlayerSetup(it.name.ifBlank { "Piloto" }, it.team, if (it.bot) "bot" else "local", it.bot, it.compound)
    }

    fun startLocal() {
        mode = Mode.LOCAL
        myOwner = "local"
        markChampionshipRace(false)
        _game.value = GameEngine.newGame(GameConfig(circuitId, laps, gridMode, botLevel), seatPlayers())
        screen = Screen.GAME
    }

    /** Misma carrera otra vez (mismo circuito, pilotos y ajustes). */
    fun rematch() {
        val s = _game.value ?: return
        if (mode != Mode.LOCAL || inChampionship) return
        val players = s.cars.sortedBy { it.id }.map { PlayerSetup(it.name, it.team, it.owner, it.bot, it.compound) }
        _game.value = GameEngine.newGame(s.config, players)
    }

    // ================================================================ campeonato

    /** Empieza un campeonato nuevo con los pilotos de la pantalla de partida en este móvil. */
    fun startChampionship() {
        val ch = Championship(Circuits.ALL.map { it.id }, laps, botLevel, seatPlayers())
        championship = ch
        saveJson("championship", ch)
        nextGrandPrix()
    }

    /** Corre el siguiente Gran Premio del campeonato guardado. */
    fun nextGrandPrix() {
        val ch = championship ?: return
        val id = ch.nextCircuit ?: return
        mode = Mode.LOCAL
        myOwner = "local"
        markChampionshipRace(true)
        circuitId = id
        warmBoard(id)
        _game.value = GameEngine.newGame(GameConfig(id, ch.laps, GridMode.QUALIFYING, ch.botLevel), ch.drivers)
        screen = Screen.GAME
    }

    fun abandonChampionship() {
        championship = null
        saveJson<Championship>("championship", null)
        markChampionshipRace(false)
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
        val s = GameEngine.newGame(GameConfig(circuitId, laps, gridMode, botLevel), lobbyPlayers())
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
