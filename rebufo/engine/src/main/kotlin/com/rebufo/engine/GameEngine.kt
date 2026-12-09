package com.rebufo.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class IllegalActionException(msg: String) : Exception(msg)

data class GearChoice(
    val gear: Int,
    val allowed: Boolean,
    val cost: Rules.ShiftCost,
    val reason: String? = null,
)

/**
 * Motor de reglas puro: no guarda estado, solo transforma [GameState].
 * El anfitrión es el único que lo ejecuta; el resto de móviles solo pintan el estado recibido.
 */
object GameEngine {

    fun track(state: GameState): Track = Circuits.track(state.config.circuitId)

    // ---------------------------------------------------------------- creación

    fun newGame(config: GameConfig, players: List<PlayerSetup>, seed: Long = Random.nextLong()): GameState {
        require(players.isNotEmpty() && players.size <= 8) { "Entre 1 y 8 coches" }
        val track = Circuits.track(config.circuitId)
        val rnd = Random(seed)
        val log = ArrayList<String>()
        val gridOrder: List<Int> = when (config.gridMode) {
            GridMode.ORDER -> players.indices.toList()
            GridMode.RANDOM -> players.indices.shuffled(rnd)
            GridMode.QUALIFYING -> {
                val times = players.indices.associateWith { 900 + rnd.nextInt(0, 600) }
                log += "Clasificación:"
                val sorted = players.indices.sortedBy { times[it] }
                sorted.forEachIndexed { pos, i ->
                    val ms = 78_000 + times[i]!! * 2
                    log += "  P${pos + 1} ${players[i].name}  ${formatLap(ms)}"
                }
                sorted
            }
        }
        val cars = gridOrder.mapIndexed { pos, i ->
            val p = players[i]
            val dist = -1 - pos
            val corner = track.cornerAt(dist)
            Car(
                id = i, name = p.name, team = p.team, owner = p.owner, bot = p.bot,
                dist = dist, lane = if (pos % 2 == 0) 0 else 2,
                compound = p.compound, tyres = p.compound.tyres,
                cornerId = corner?.id ?: -1, stops = corner?.stops ?: 0,
            )
        }.sortedBy { it.id }
        log += "¡Semáforo verde en ${track.def.name}! ${config.laps} vuelta(s)."
        val st = GameState(config = config, cars = cars, order = emptyList(), log = log, seed = seed)
        return st.copy(order = computeOrder(st))
    }

    private fun formatLap(ms: Int): String {
        val m = ms / 60000
        val s = (ms / 1000) % 60
        val r = ms % 1000
        return "%d:%02d.%03d".format(m, s, r)
    }

    private fun computeOrder(state: GameState): List<Int> =
        state.cars.filter { it.active }
            .sortedWith(compareByDescending<Car> { it.dist }.thenBy { it.lane })
            .map { it.id }

    // ---------------------------------------------------------------- marchas

    fun gearChoices(state: GameState, car: Car): List<GearChoice> {
        val list = rawGearChoices(car)
        if (list.any { it.allowed }) return list
        // Sin ninguna opción legal (coche muy dañado): se permite reducir una marcha gratis.
        val fallback = max(1, car.gear - 1)
        return list.map { if (it.gear == fallback) it.copy(allowed = true, cost = Rules.ShiftCost(0, 0, 0), reason = null) else it }
    }

    private fun rawGearChoices(car: Car): List<GearChoice> = (1..Rules.MAX_GEAR).map { g ->
        val drop = car.gear - g
        val cost = Rules.downshiftCost(drop)
        val reason = when {
            car.gear == 0 && g != 1 -> "Se sale en 1ª"
            g > car.gear + 1 -> "Solo se sube una marcha por turno"
            car.engine <= 0 && g > 4 && g > car.gear -> "Motor dañado: no sube de 4ª"
            car.inPit && g > Rules.PIT_EXIT_MAX_GEAR -> "Salida de boxes: máximo ${Rules.PIT_EXIT_MAX_GEAR}ª"
            cost.gearbox > car.gearbox -> "Caja de cambios sin puntos"
            cost.brakes > car.brakes -> "Sin frenos para esa reducción"
            cost.engine > car.engine -> "Sin motor para esa reducción"
            else -> null
        }
        GearChoice(g, reason == null, cost, reason)
    }

    fun canPit(state: GameState, car: Car): Boolean {
        val t = track(state)
        val nextLine = (t.lapOf(car.dist) + 1) * t.n
        return !car.inPit && t.lapOf(nextLine) < state.config.laps
    }

    // ---------------------------------------------------------------- acciones

    fun apply(state: GameState, action: Action): GameState {
        val car = state.currentCar ?: throw IllegalActionException("La carrera ha terminado")
        if (action.carId != car.id) throw IllegalActionException("No es el turno de ese coche")
        val next = when (action) {
            is Action.SelectGear -> selectGear(state, car, action)
            is Action.Move -> move(state, car, action)
            is Action.SkipSlipstream -> {
                if (state.phase != Phase.SLIPSTREAM) throw IllegalActionException("No hay rebufo")
                endTurn(state.copy(log = state.log + "${car.name} renuncia al rebufo."))
            }
        }
        return next.copy(version = state.version + 1, log = next.log.takeLast(60))
    }

    private fun selectGear(state: GameState, car: Car, a: Action.SelectGear): GameState {
        if (state.phase != Phase.GEAR) throw IllegalActionException("No toca elegir marcha")
        val choice = gearChoices(state, car).getOrNull(a.gear - 1)
            ?: throw IllegalActionException("Marcha inválida")
        if (!choice.allowed) throw IllegalActionException(choice.reason ?: "Marcha no permitida")
        if (a.ers && car.battery <= 0) throw IllegalActionException("Batería vacía")
        if (a.pit && !canPit(state, car)) throw IllegalActionException("No se puede entrar a boxes")

        val log = ArrayList<String>()
        var c = car.copy(
            gear = a.gear,
            gearbox = car.gearbox - choice.cost.gearbox,
            brakes = car.brakes - choice.cost.brakes,
            engine = car.engine - choice.cost.engine,
            turns = car.turns + 1,
            pitRequested = a.pit,
            pitCompound = if (a.pit) (a.pitCompound ?: car.compound) else null,
        )
        if (choice.cost.gearbox > 0) log += "${c.name} reduce ${car.gear - a.gear} marchas de golpe (−caja" +
            (if (choice.cost.brakes > 0) ", −freno" else "") + (if (choice.cost.engine > 0) ", −motor" else "") + ")."

        val rnd = Random(state.seed + state.rngCounter * 7919L)
        val face = rnd.nextInt(Rules.minRoll(a.gear), Rules.maxRoll(a.gear) + 1)
        if (a.gear >= 5 && face == Rules.maxRoll(a.gear) && c.engine > 0) {
            c = c.copy(engine = c.engine - 1)
            log += "¡${c.name} lleva el motor al límite! (−1 motor)"
        }
        var total = face + c.compound.rollBonus
        if (a.ers) {
            c = c.copy(battery = c.battery - 1)
            total += Rules.ERS_BONUS
        }
        log += "${c.name} en ${a.gear}ª saca $face" +
            (if (c.compound.rollBonus > 0) " +${c.compound.rollBonus} blando" else "") +
            (if (a.ers) " +${Rules.ERS_BONUS} ERS" else "") + " → $total casillas."

        val cars = state.cars.map { if (it.id == c.id) c else it }
        val s2 = state.copy(cars = cars, rngCounter = state.rngCounter + 1)
        val options = if (c.pitRequested) pitOption(s2, c, total) ?: computeOptions(s2, c, total, freeShort = false)
        else computeOptions(s2, c, total, freeShort = false)
        return s2.copy(
            phase = Phase.MOVE, lastRoll = face, lastRollGear = a.gear, moveTotal = total,
            options = options, log = state.log + log,
        )
    }

    private fun move(state: GameState, car: Car, a: Action.Move): GameState {
        if (state.phase != Phase.MOVE && state.phase != Phase.SLIPSTREAM) throw IllegalActionException("No toca mover")
        val opt = state.options.getOrNull(a.option) ?: throw IllegalActionException("Destino inválido")
        if (a.lane !in opt.lanes) throw IllegalActionException("Carril inválido")
        val t = track(state)
        val log = ArrayList<String>()
        val startCorner = t.cornerAt(car.dist)

        var c = car.copy(
            dist = opt.dist, lane = a.lane,
            brakes = car.brakes - opt.brakeCost,
            body = car.body - opt.bodyCost,
            tyres = if (opt.spin) car.tyres else car.tyres - opt.tyreCost,
            inPit = false,
        )
        if (opt.brakeCost > 0) log += "${c.name} frena ${opt.brakeCost} (−${opt.brakeCost} freno)."
        if (opt.bodyCost > 0) log += "¡${c.name} se encuentra el paso cerrado y toca! (−${opt.bodyCost} carrocería)"
        if (opt.tyreCost > 0 && !opt.spin) log += "${c.name} se pasa de frenada y castiga neumáticos (−${opt.tyreCost})."
        if (opt.spin) {
            c = c.copy(gear = 1, body = c.body - 1)
            log += "¡TROMPO de ${c.name}! Vuelve a 1ª (−1 carrocería)."
        }

        // Paradas en curva.
        val endCorner = t.cornerAt(c.dist)
        c = when {
            endCorner == null -> c.copy(cornerId = -1, stops = 0)
            startCorner?.id == endCorner.id && car.cornerId == endCorner.id && opt.length < t.n / 2 ->
                c.copy(cornerId = endCorner.id, stops = car.stops + 1)
            else -> c.copy(cornerId = endCorner.id, stops = 1)
        }
        if (endCorner != null && !opt.pit) c = c.copy(battery = min(Rules.BATTERY_MAX, c.battery + 1))

        if (opt.pit) {
            val comp = car.pitCompound ?: car.compound
            c = c.copy(
                inPit = true, lane = 2, pitRequested = false, pitCompound = null,
                compound = comp, tyres = comp.tyres, brakes = min(Rules.BRAKES, c.brakes + 1),
                pitStops = c.pitStops + 1, cornerId = -1, stops = 0,
            )
            log += "${c.name} entra a boxes: neumáticos ${comp.label} nuevos y frenos revisados."
        }

        if (c.body <= 0) {
            c = c.copy(dnf = true)
            log += "${c.name} abandona con el coche destrozado."
        }
        if (!c.dnf && c.dist >= state.config.laps * t.n) {
            val place = state.cars.count { it.finished } + 1
            c = c.copy(finished = true, place = place)
            log += if (place == 1) "🏁 ¡${c.name} GANA el ${t.def.name}!" else "🏁 ${c.name} cruza la meta P$place."
        }

        val s2 = state.copy(cars = state.cars.map { if (it.id == c.id) c else it }, log = state.log + log)

        // ¿Rebufo?
        if (state.phase == Phase.MOVE && !opt.spin && !opt.pit && c.active && c.gear >= Rules.SLIPSTREAM_MIN_GEAR &&
            endCorner == null && hasCarAhead(s2, c)
        ) {
            val slip = computeOptions(s2, c, Rules.SLIPSTREAM_CELLS, freeShort = true).filter { it.length > 0 }
            if (slip.isNotEmpty()) {
                return s2.copy(
                    phase = Phase.SLIPSTREAM, options = slip, moveTotal = Rules.SLIPSTREAM_CELLS,
                    log = s2.log + "${c.name} se pega al rebufo: puede avanzar hasta ${Rules.SLIPSTREAM_CELLS} casillas más.",
                )
            }
        }
        return endTurn(s2)
    }

    private fun hasCarAhead(state: GameState, car: Car): Boolean {
        val t = track(state)
        val s = t.seg(car.dist + 1)
        return state.cars.any {
            it.id != car.id && it.active && !it.inPit && t.seg(it.dist) == s && abs(it.lane - car.lane) <= 1
        }
    }

    private fun endTurn(state: GameState): GameState {
        var s = state.copy(options = emptyList(), phase = Phase.GEAR)
        if (s.cars.none { it.active }) {
            return s.copy(phase = Phase.FINISHED, log = s.log + "Carrera terminada.")
        }
        var idx = s.turnIdx + 1
        while (idx < s.order.size && !s.car(s.order[idx]).active) idx++
        if (idx >= s.order.size) {
            s = s.copy(order = computeOrder(s), turnIdx = 0, round = s.round + 1)
        } else {
            s = s.copy(turnIdx = idx)
        }
        return s
    }

    // ---------------------------------------------------------------- movimiento

    private fun occupied(state: GameState, self: Int, t: Track): Set<Long> =
        state.cars.filter { it.id != self && it.active && !it.inPit }
            .map { t.seg(it.dist).toLong() * 8 + it.lane }.toSet()

    /**
     * Calcula los destinos posibles moviendo exactamente [roll] casillas (pudiendo frenar), o
     * entre 1 y [roll] gratis si [freeShort] (rebufo).
     */
    fun computeOptions(state: GameState, car: Car, roll: Int, freeShort: Boolean): List<MoveOption> {
        val t = track(state)
        val occ = occupied(state, car.id, t)
        fun free(d: Int, l: Int) = !occ.contains(t.seg(d).toLong() * 8 + l)

        val reach = ArrayList<List<Int>>()
        reach += listOf(car.lane)
        for (k in 1..roll) {
            val prev = reach[k - 1]
            val next = (0 until Track.LANES).filter { l -> free(car.dist + k, l) && prev.any { abs(it - l) <= 1 } }
            if (next.isEmpty()) break
            reach += next
        }
        val maxL = reach.size - 1
        val minL = if (freeShort) min(1, maxL) else max(0, roll - car.brakes)

        val lengths: List<Int>
        val forced = maxL < minL
        lengths = if (forced) listOf(maxL) else (minL..maxL).toList()

        val out = LinkedHashMap<Int, MoveOption>()
        for (len in lengths.sortedDescending()) {
            val short = roll - len
            val brake = if (freeShort) 0 else min(short, car.brakes)
            val body = if (!freeShort && short > car.brakes) 1 else 0
            val (tyre, spinStep) = cornerPenalty(t, car, len)
            if (spinStep != null) {
                val d = car.dist + spinStep
                if (!out.containsKey(d)) {
                    out[d] = MoveOption(d, reach[spinStep], spinStep, brake, body, tyre, spin = true)
                }
            } else {
                val d = car.dist + len
                out[d] = MoveOption(d, reach[len], len, brake, body, tyre, spin = false)
            }
        }
        return out.values.toList()
    }

    /** Coste en neumáticos de salir de curvas sin las paradas hechas; y casilla del trompo si no alcanza. */
    fun cornerPenalty(t: Track, car: Car, len: Int): Pair<Int, Int?> {
        var cost = 0
        val startCorner = t.cornerAt(car.dist)
        for (k in 1..len) {
            val prev = t.cornerAt(car.dist + k - 1) ?: continue
            val cur = t.cornerAt(car.dist + k)
            if (cur?.id == prev.id) continue
            val startedHere = startCorner?.id == prev.id && car.cornerId == prev.id && (0 until k).all {
                t.cornerAt(car.dist + it)?.id == prev.id
            }
            val made = if (startedHere) car.stops else 0
            val missing = prev.stops - made
            if (missing > 0) {
                val over = len - (k - 1)
                cost += over * missing
                if (cost > car.tyres) return Pair(cost, k)
            }
        }
        return Pair(cost, null)
    }

    private fun pitOption(state: GameState, car: Car, total: Int): List<MoveOption>? {
        val t = track(state)
        val line = (t.lapOf(car.dist) + 1) * t.n
        val len = line - car.dist
        if (len > total || t.lapOf(line) >= state.config.laps) return null
        val (tyre, spinStep) = cornerPenalty(t, car, len)
        if (spinStep != null) return null
        return listOf(MoveOption(line, listOf(2), len, 0, 0, min(tyre, car.tyres), spin = false, pit = true))
    }
}
