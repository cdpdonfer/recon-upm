package com.rebufo.engine

import kotlinx.serialization.Serializable

/** Reglas propias de REBUFO. Todos los números del reglamento viven aquí. */
object Rules {
    const val MAX_GEAR = 6

    /** Rango del dado de cada marcha (índice = marcha). */
    private val GEAR_MIN = intArrayOf(0, 1, 2, 4, 6, 10, 15)
    private val GEAR_MAX = intArrayOf(0, 2, 4, 7, 11, 16, 22)

    fun minRoll(gear: Int) = GEAR_MIN[gear]
    fun maxRoll(gear: Int) = GEAR_MAX[gear]

    const val BRAKES = 4
    const val GEARBOX = 3
    const val ENGINE = 3
    const val BODY = 3
    const val BATTERY_START = 2
    const val BATTERY_MAX = 3
    const val ERS_BONUS = 2
    const val SLIPSTREAM_CELLS = 3
    const val SLIPSTREAM_MIN_GEAR = 4
    const val PIT_EXIT_MAX_GEAR = 2

    /** Coste de reducir [drop] marchas de golpe. */
    data class ShiftCost(val gearbox: Int, val brakes: Int, val engine: Int)

    fun downshiftCost(drop: Int): ShiftCost = when {
        drop <= 1 -> ShiftCost(0, 0, 0)
        drop == 2 -> ShiftCost(1, 0, 0)
        drop == 3 -> ShiftCost(1, 1, 0)
        else -> ShiftCost(1, 1, 1)
    }
}

@Serializable
enum class Compound(val label: String, val tyres: Int, val rollBonus: Int) {
    SOFT("Blando", 3, 1),
    MEDIUM("Medio", 5, 0),
    HARD("Duro", 7, 0);
}

/** Escuderías ficticias (nombres editables por el jugador). */
object Teams {
    data class Team(val name: String, val color: Long, val accent: Long)

    val ALL = listOf(
        Team("Rosso Corsa", 0xFFD32F2F, 0xFFFFEB3B),
        Team("Flecha Plata", 0xFF90A4AE, 0xFF00BFA5),
        Team("Toro Azul", 0xFF1A237E, 0xFFFFC107),
        Team("Papaya", 0xFFFF8F00, 0xFF212121),
        Team("Verde Bosque", 0xFF1B5E20, 0xFFCDDC39),
        Team("Rosa Alpina", 0xFFEC407A, 0xFF1E88E5),
        Team("Blanco Polar", 0xFFF5F5F5, 0xFFE53935),
        Team("Negro Noche", 0xFF263238, 0xFFFFD600),
    )
}
