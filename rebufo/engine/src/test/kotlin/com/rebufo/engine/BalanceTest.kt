package com.rebufo.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BalanceTest {

    /** Dos bots difíciles contra dos fáciles: los difíciles deben ganar claramente más. */
    @Test
    fun hardBotsBeatEasyBots() {
        var hardWins = 0
        var races = 0
        for (c in Circuits.ALL) for (seed in 1L..15) {
            // Se simulan dos niveles en la misma carrera alternando el nivel según el coche en turno.
            val players = (0 until 4).map { PlayerSetup("B$it", it, "bot", bot = true) }
            var s = GameEngine.newGame(GameConfig(c.id, c.defaultLaps), players, seed)
            var steps = 0
            while (s.phase != Phase.FINISHED && steps < 5000) {
                val lvl = if (s.currentCarId!! % 2 == 0) BotLevel.HARD else BotLevel.EASY
                val a = Bot.decide(s.copy(config = s.config.copy(botLevel = lvl)))!!
                s = GameEngine.apply(s, a)
                steps++
            }
            val winner = s.cars.firstOrNull { it.place == 1 }
            if (winner != null) { races++; if (winner.id % 2 == 0) hardWins++ }
        }
        println("Victorias de bots difíciles: $hardWins/$races")
        assertTrue(hardWins > races * 0.6, "Los bots difíciles ganan solo $hardWins de $races")
    }

    @Test
    fun championshipPoints() {
        val drivers = (0 until 3).map { PlayerSetup("P$it", it, "local") }
        var ch = Championship(listOf("monaco", "jarama"), 1, BotLevel.NORMAL, drivers)
        val race = GameEngine.newGame(GameConfig("monaco", 1), drivers, 1).let { s ->
            s.copy(cars = s.cars.map {
                when (it.id) {
                    0 -> it.copy(finished = true, place = 2)
                    1 -> it.copy(finished = true, place = 1)
                    else -> it.copy(dnf = true)
                }
            })
        }
        ch = ch.record(race)
        assertEquals(listOf(18, 25, 0), ch.points)
        assertEquals(listOf(1, 0, 2), ch.table())
        assertEquals("jarama", ch.nextCircuit)
        ch = ch.record(race)
        assertTrue(ch.finished)
        assertEquals(listOf(0, 2, 0), ch.wins)
    }
}
