package com.rebufo.engine

import kotlinx.serialization.Serializable

/** Campeonato: varios Grandes Premios seguidos con los mismos pilotos y puntos acumulados. */
@Serializable
data class Championship(
    val circuits: List<String>,
    val laps: Int,
    val botLevel: BotLevel,
    /** Pilotos del campeonato en el orden de inscripción. */
    val drivers: List<PlayerSetup>,
    val points: List<Int> = List(drivers.size) { 0 },
    val wins: List<Int> = List(drivers.size) { 0 },
    /** Resultados por GP: para cada carrera, el puesto de cada piloto (0 = abandono). */
    val results: List<List<Int>> = emptyList(),
) {
    val round: Int get() = results.size
    val finished: Boolean get() = results.size >= circuits.size
    val nextCircuit: String? get() = circuits.getOrNull(results.size)

    /** Puntos que da cada puesto (P1…P6). */
    companion object {
        val POINTS = intArrayOf(25, 18, 15, 12, 10, 8, 6, 4)
        fun pointsFor(place: Int): Int = if (place in 1..POINTS.size) POINTS[place - 1] else 0
    }

    /** Suma el resultado de una carrera terminada. Los coches tienen el mismo id que el índice del piloto. */
    fun record(race: GameState): Championship {
        val places = drivers.indices.map { i ->
            val car = race.cars.firstOrNull { it.id == i }
            if (car == null || !car.finished) 0 else car.place
        }
        return copy(
            points = points.mapIndexed { i, p -> p + pointsFor(places[i]) },
            wins = wins.mapIndexed { i, w -> w + if (places[i] == 1) 1 else 0 },
            results = results + listOf(places),
        )
    }

    /** Clasificación: índices de piloto ordenados por puntos, victorias y mejor último resultado. */
    fun table(): List<Int> = drivers.indices.sortedWith(
        compareByDescending<Int> { points[it] }.thenByDescending { wins[it] }.thenBy { i ->
            results.lastOrNull()?.get(i)?.takeIf { it > 0 } ?: 99
        },
    )
}
