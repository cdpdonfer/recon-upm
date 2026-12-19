package com.rebufo.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Car(
    val id: Int,
    val name: String,
    val team: Int,
    /** Dispositivo que controla el coche ("local", "host", id de endpoint o "bot"). */
    val owner: String,
    val bot: Boolean,
    /** Distancia absoluta recorrida en casillas (negativa en parrilla). */
    val dist: Int,
    val lane: Int,
    val gear: Int = 0,
    val compound: Compound = Compound.MEDIUM,
    val tyres: Int = compound.tyres,
    val brakes: Int = Rules.BRAKES,
    val gearbox: Int = Rules.GEARBOX,
    val engine: Int = Rules.ENGINE,
    val body: Int = Rules.BODY,
    val battery: Int = Rules.BATTERY_START,
    /** Curva en la que terminó su último turno (-1 si ninguna) y paradas hechas en ella. */
    val cornerId: Int = -1,
    val stops: Int = 0,
    val inPit: Boolean = false,
    val pitRequested: Boolean = false,
    val pitCompound: Compound? = null,
    val pitStops: Int = 0,
    val finished: Boolean = false,
    val place: Int = 0,
    val dnf: Boolean = false,
    val turns: Int = 0,
) {
    val active: Boolean get() = !finished && !dnf
}

@Serializable
enum class Phase { GEAR, MOVE, SLIPSTREAM, FINISHED }

@Serializable
enum class GridMode { RANDOM, QUALIFYING, ORDER }

@Serializable
data class MoveOption(
    val dist: Int,
    val lanes: List<Int>,
    val length: Int,
    val brakeCost: Int,
    val bodyCost: Int,
    val tyreCost: Int,
    val spin: Boolean,
    val pit: Boolean = false,
)

@Serializable
data class PlayerSetup(
    val name: String,
    val team: Int,
    val owner: String,
    val bot: Boolean = false,
    val compound: Compound = Compound.MEDIUM,
)

@Serializable
enum class BotLevel(val label: String) { EASY("Fácil"), NORMAL("Normal"), HARD("Difícil") }

@Serializable
data class GameConfig(
    val circuitId: String,
    val laps: Int,
    val gridMode: GridMode = GridMode.QUALIFYING,
    val botLevel: BotLevel = BotLevel.NORMAL,
)

@Serializable
data class GameState(
    val config: GameConfig,
    val cars: List<Car>,
    val order: List<Int>,
    val turnIdx: Int = 0,
    val round: Int = 1,
    val phase: Phase = Phase.GEAR,
    val lastRoll: Int = 0,
    val lastRollGear: Int = 0,
    val moveTotal: Int = 0,
    val options: List<MoveOption> = emptyList(),
    val log: List<String> = emptyList(),
    val seed: Long,
    val rngCounter: Int = 0,
    val version: Int = 0,
) {
    val currentCarId: Int? get() = if (phase == Phase.FINISHED) null else order.getOrNull(turnIdx)
    val currentCar: Car? get() = currentCarId?.let { id -> cars.first { it.id == id } }
    fun car(id: Int): Car = cars.first { it.id == id }

    /** Clasificación actual: llegados por puesto, luego en pista por distancia, luego abandonos. */
    fun standings(): List<Car> =
        cars.filter { it.finished }.sortedBy { it.place } +
            cars.filter { it.active }.sortedByDescending { it.dist } +
            cars.filter { it.dnf }
}

@Serializable
sealed class Action {
    abstract val carId: Int

    @Serializable
    @SerialName("gear")
    data class SelectGear(
        override val carId: Int,
        val gear: Int,
        val ers: Boolean = false,
        val pit: Boolean = false,
        val pitCompound: Compound? = null,
    ) : Action()

    @Serializable
    @SerialName("move")
    data class Move(override val carId: Int, val option: Int, val lane: Int) : Action()

    @Serializable
    @SerialName("skip")
    data class SkipSlipstream(override val carId: Int) : Action()
}

val GameJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "t"
}
