package com.rebufo.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Estado de la sala antes de empezar (lo emite el anfitrión). */
@Serializable
data class LobbyState(
    val players: List<PlayerSetup>,
    val circuitId: String,
    val laps: Int,
    val gridMode: GridMode,
)

/** Mensajes entre móviles. El anfitrión es la autoridad: los invitados solo envían intenciones. */
@Serializable
sealed class NetMessage {
    /** Invitado → anfitrión al conectar. */
    @Serializable
    @SerialName("hello")
    data class Hello(val name: String, val team: Int, val compound: Compound, val protocol: Int = PROTOCOL) : NetMessage()

    /** Anfitrión → invitado: su identificador de dispositivo. */
    @Serializable
    @SerialName("welcome")
    data class Welcome(val owner: String) : NetMessage()

    @Serializable
    @SerialName("lobby")
    data class Lobby(val lobby: LobbyState) : NetMessage()

    @Serializable
    @SerialName("state")
    data class State(val state: GameState) : NetMessage()

    /** Invitado → anfitrión. */
    @Serializable
    @SerialName("action")
    data class Act(val action: Action) : NetMessage()

    /** Invitado → anfitrión: cambio de su escudería o compuesto en la sala. */
    @Serializable
    @SerialName("setup")
    data class Setup(val team: Int, val compound: Compound) : NetMessage()

    @Serializable
    @SerialName("error")
    data class Error(val message: String) : NetMessage()

    companion object {
        const val PROTOCOL = 1
        fun encode(m: NetMessage): ByteArray = GameJson.encodeToString(serializer(), m).toByteArray()
        fun decode(b: ByteArray): NetMessage = GameJson.decodeFromString(serializer(), b.decodeToString())
    }
}
