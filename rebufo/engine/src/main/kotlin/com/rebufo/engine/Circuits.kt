package com.rebufo.engine

/**
 * Catálogo de circuitos. Los trazados vienen de geometría real (ver [RealCircuits]); las
 * curvas, sus paradas y la ambientación se ajustan a mano para el juego.
 */
object Circuits {

    val ALL: List<CircuitDef> = listOf(
        RealCircuits.MONACO,
        RealCircuits.MADRING,
        RealCircuits.SILVERSTONE,
        RealCircuits.JARAMA,
    )

    private val tracks = HashMap<String, Track>()
    private val scenes = HashMap<String, Scene>()

    fun byId(id: String): CircuitDef = ALL.first { it.id == id }

    /** Geometría cacheada (construirla cuesta unos milisegundos). */
    fun track(id: String): Track = synchronized(tracks) { tracks.getOrPut(id) { Track(byId(id)) } }

    /** Decorado cacheado (determinista para cada circuito). */
    fun scene(id: String): Scene = synchronized(scenes) { scenes.getOrPut(id) { Scenery.build(track(id)) } }
}
