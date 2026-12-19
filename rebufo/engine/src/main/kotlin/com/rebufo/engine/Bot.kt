package com.rebufo.engine

import kotlin.math.max
import kotlin.math.min

/** Piloto automático: elige marcha por valor esperado y destino por puntuación. */
object Bot {

    fun decide(state: GameState): Action? {
        val car = state.currentCar ?: return null
        return when (state.phase) {
            Phase.GEAR -> chooseGear(state, car, state.config.botLevel)
            Phase.MOVE, Phase.SLIPSTREAM -> chooseMove(state, car, state.config.botLevel)
            Phase.FINISHED -> null
        }
    }

    /** Marcha que elegiría el mejor bot: se usa como consejo para los humanos. */
    fun recommendGear(state: GameState, car: Car): Int = rankGears(state, car).firstOrNull()?.first?.gear ?: 1

    /** Índice del destino que recomienda el bot en la fase de movimiento. */
    fun recommendMove(state: GameState, car: Car): Int =
        state.options.indices.maxByOrNull { score(state, car, state.options[it]) } ?: 0

    /** Azar reproducible para que los bots fallen distinto en cada turno sin romper el determinismo. */
    private fun rng(state: GameState) = kotlin.random.Random(state.seed xor (state.version * 2654435761L) xor 0x5EED)

    private fun chooseGear(state: GameState, car: Car, level: BotLevel): Action {
        val ranked = rankGears(state, car)
        if (ranked.isEmpty()) return Action.SelectGear(car.id, 1)
        val r = rng(state)
        val pick = when (level) {
            BotLevel.HARD -> ranked[0]
            // Normal: a veces se conforma con la segunda mejor opción.
            BotLevel.NORMAL -> if (ranked.size > 1 && r.nextDouble() < 0.2) ranked[1] else ranked[0]
            // Fácil: arriesga más y se equivoca a menudo.
            BotLevel.EASY -> ranked[min(ranked.size - 1, if (r.nextDouble() < 0.45) r.nextInt(1, 4) else 0)]
        }
        return pick.first
    }

    private fun rankGears(state: GameState, car: Car): List<Pair<Action.SelectGear, Double>> {
        val out = ArrayList<Pair<Action.SelectGear, Double>>()
        val t = GameEngine.track(state)
        val wantPit = car.tyres <= 1 && GameEngine.canPit(state, car)
        for (choice in GameEngine.gearChoices(state, car).filter { it.allowed }) {
            for (ers in listOf(false, true)) {
                if (ers && (car.battery <= 0 || t.cornerAt(car.dist + 1) != null)) continue
                val c = car.copy(
                    gear = choice.gear,
                    gearbox = car.gearbox - choice.cost.gearbox,
                    brakes = car.brakes - choice.cost.brakes,
                    engine = car.engine - choice.cost.engine,
                    battery = if (ers) car.battery - 1 else car.battery,
                    pitRequested = wantPit,
                )
                val cost = choice.cost.gearbox * 4.0 + choice.cost.brakes * 1.5 + choice.cost.engine * 5.0 +
                    (if (ers) 1.5 else 0.0)
                var sum = 0.0
                val lo = Rules.minRoll(choice.gear)
                val hi = Rules.maxRoll(choice.gear)
                for (face in lo..hi) {
                    val total = face + c.compound.rollBonus + if (ers) Rules.ERS_BONUS else 0
                    val opts = GameEngine.computeOptions(state, c, total, freeShort = false)
                    sum += opts.maxOf { score(state, c, it) }
                }
                val s = sum / (hi - lo + 1) - cost
                out += Action.SelectGear(car.id, choice.gear, ers, pit = wantPit, pitCompound = Compound.MEDIUM) to s
            }
        }
        // Una entrada por marcha (la mejor variante con o sin ERS), de mejor a peor.
        return out.sortedByDescending { it.second }.distinctBy { it.first.gear }
    }

    private fun chooseMove(state: GameState, car: Car, level: BotLevel): Action {
        val ranked = state.options.indices.sortedByDescending { score(state, car, state.options[it]) }
        val r = rng(state)
        val idx = when {
            ranked.isEmpty() -> 0
            level == BotLevel.EASY && ranked.size > 1 && r.nextDouble() < 0.3 -> ranked[1]
            else -> ranked[0]
        }
        val opt = state.options[idx]
        val lane = opt.lanes.minByOrNull { kotlin.math.abs(it - 1) } ?: opt.lanes.first()
        return Action.Move(car.id, idx, lane)
    }

    fun score(state: GameState, car: Car, o: MoveOption): Double {
        if (o.pit) return 6.0 + o.length
        val gearAfter = if (o.spin) 1 else car.gear
        val after = car.copy(
            dist = o.dist,
            tyres = car.tyres - if (o.spin) 0 else o.tyreCost,
            brakes = car.brakes - o.brakeCost,
        )
        return o.length - o.tyreCost * 2.5 - o.brakeCost * 1.2 - o.bodyCost * 8 - (if (o.spin) 30.0 else 0.0) -
            danger(state, after, gearAfter, o)
    }

    /** Penaliza quedarse a una velocidad con la que no se puede parar en la próxima curva. */
    private fun danger(state: GameState, car: Car, gear: Int, o: MoveOption): Double {
        val t = GameEngine.track(state)
        val minNext = Rules.minRoll(max(1, gear - 1))
        val here = t.cornerAt(car.dist)
        val stopsLeft: Int
        val room: Int
        if (here != null) {
            val made = if (o.length > 0 && t.cornerAt(car.dist - o.length)?.id == here.id) car.stops + 1 else 1
            stopsLeft = here.stops - made
            room = Math.floorMod(here.end - t.seg(car.dist), t.n)
        } else {
            val (k, corner) = t.distanceToNextCorner(car.dist) ?: return 0.0
            stopsLeft = corner.stops
            room = k + corner.length(t.n) - 1
        }
        if (stopsLeft <= 0) return 0.0
        val excess = minNext - room - car.brakes
        return if (excess > 0) excess * 2.0 * stopsLeft else if (minNext > room) (minNext - room) * 0.6 else 0.0
    }
}
