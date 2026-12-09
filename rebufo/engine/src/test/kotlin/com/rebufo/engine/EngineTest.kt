package com.rebufo.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class EngineTest {

    private fun players(n: Int) = (0 until n).map {
        PlayerSetup("Bot ${it + 1}", it, "bot", bot = true, compound = Compound.entries[it % 3])
    }

    private fun runRace(circuit: String, laps: Int, seed: Long, n: Int = 4): GameState {
        var s = GameEngine.newGame(GameConfig(circuit, laps), players(n), seed)
        var steps = 0
        while (s.phase != Phase.FINISHED) {
            val a = Bot.decide(s)!!
            s = GameEngine.apply(s, a)
            steps++
            check(steps < 5000) { "Carrera sin fin en $circuit seed=$seed" }
        }
        return s
    }

    @Test
    fun botsFinishEveryCircuit() {
        for (c in Circuits.ALL) {
            var dnf = 0
            var turns = 0
            var spins = 0
            val races = 30
            for (seed in 1L..races) {
                val s = runRace(c.id, c.defaultLaps, seed)
                dnf += s.cars.count { it.dnf }
                turns += s.cars.filter { it.finished }.maxOfOrNull { it.turns } ?: 0
                spins += s.log.count { it.contains("TROMPO") }
                assertTrue(s.cars.all { it.finished || it.dnf })
            }
            println("${c.id}: turnos medios=${turns / races}, abandonos=$dnf/${races * 4}, trompos(últimos 60 log)=$spins")
            assertTrue(dnf < races * 4 / 3, "Demasiados abandonos en ${c.id}: $dnf")
        }
    }

    @Test
    fun cornersDoNotOverlapAndFitStops() {
        for (c in Circuits.ALL) {
            val t = Circuits.track(c.id)
            val seen = HashSet<Int>()
            for (corner in t.corners) {
                assertTrue(corner.length(t.n) >= corner.stops * 2, "${corner.name} demasiado corta")
                var s = corner.start
                while (true) {
                    assertTrue(seen.add(s), "Curvas solapadas en ${c.id} (${corner.name}, casilla $s)")
                    if (s == corner.end) break
                    s = (s + 1) % t.n
                }
            }
            assertEquals(null, t.cornerAt(0), "La meta de ${c.id} no debe estar en curva")
        }
    }

    @Test
    fun stateSerializesAndFitsInOnePayload() {
        var s = GameEngine.newGame(GameConfig("monaco", 1), players(4), 42)
        repeat(40) { if (s.phase != Phase.FINISHED) s = GameEngine.apply(s, Bot.decide(s)!!) }
        val bytes = NetMessage.encode(NetMessage.State(s))
        assertTrue(bytes.size < 32 * 1024, "Estado de ${bytes.size} bytes")
        val back = NetMessage.decode(bytes) as NetMessage.State
        assertEquals(s, back.state)
        val act = NetMessage.decode(NetMessage.encode(NetMessage.Act(Action.Move(1, 2, 0))))
        assertEquals(NetMessage.Act(Action.Move(1, 2, 0)), act)
    }

    @Test
    fun cannotSkipTwoGearsUpOrActOutOfTurn() {
        val s = GameEngine.newGame(GameConfig("silverstone", 1, GridMode.ORDER), players(2), 1)
        val cur = s.currentCar!!
        assertFailsWith<IllegalActionException> { GameEngine.apply(s, Action.SelectGear(cur.id, 2)) }
        val other = s.cars.first { it.id != cur.id }
        assertFailsWith<IllegalActionException> { GameEngine.apply(s, Action.SelectGear(other.id, 1)) }
    }

    @Test
    fun downshiftCostsGearbox() {
        val s0 = GameEngine.newGame(GameConfig("silverstone", 1, GridMode.ORDER), players(1), 1)
        val car = s0.cars[0].copy(gear = 5, dist = 20)
        val s = s0.copy(cars = listOf(car))
        val s2 = GameEngine.apply(s, Action.SelectGear(car.id, 2))
        val c2 = s2.car(car.id)
        assertEquals(Rules.GEARBOX - 1, c2.gearbox)
        assertEquals(Rules.BRAKES - 1, c2.brakes)
    }

    @Test
    fun leavingCornerWithoutStopsCostsTyresOrSpins() {
        val t = Circuits.track("monaco")
        val corner = t.corners.first { it.stops == 3 }
        val before = corner.start - 1
        val car = Car(0, "A", 0, "x", false, dist = before, lane = 1, gear = 3, tyres = 5)
        // Atravesar la curva entera sin parar: falta 3 paradas → trompo seguro.
        val len = corner.length(t.n) + 2
        val (_, spin) = GameEngine.cornerPenalty(t, car, len)
        assertTrue(spin != null)
        // Con 2 de 3 paradas hechas y saliendo 1 casilla: 1 neumático.
        val inCorner = car.copy(dist = corner.end, cornerId = corner.id, stops = 2)
        val (cost, spin2) = GameEngine.cornerPenalty(t, inCorner, 1)
        assertEquals(1, cost)
        assertEquals(null, spin2)
    }

    @Test
    fun pitStopRefreshesTyres() {
        val s0 = GameEngine.newGame(GameConfig("silverstone", 2, GridMode.ORDER), players(1), 3)
        val t = Circuits.track("silverstone")
        val car = s0.cars[0].copy(gear = 3, dist = t.n - 3, tyres = 0)
        var s = s0.copy(cars = listOf(car))
        s = GameEngine.apply(s, Action.SelectGear(0, 3, pit = true, pitCompound = Compound.SOFT))
        assertTrue(s.options.single().pit)
        s = GameEngine.apply(s, Action.Move(0, 0, 2))
        val c = s.car(0)
        assertTrue(c.inPit)
        assertEquals(Compound.SOFT.tyres, c.tyres)
        val choices = GameEngine.gearChoices(s, c).filter { it.allowed }.map { it.gear }
        assertTrue(choices.all { it <= Rules.PIT_EXIT_MAX_GEAR })
    }
}
