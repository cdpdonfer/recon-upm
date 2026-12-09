package com.rebufo.engine

/**
 * Trazados aproximados de circuitos reales. Las formas están simplificadas para jugar con
 * casillas: no son planos a escala. Para añadir un circuito basta con una lista de puntos
 * (en sentido de carrera, el primero en la recta de meta) y sus curvas.
 */
object Circuits {

    private fun p(x: Int, y: Int) = Pt(x.toDouble(), y.toDouble())

    val MONZA = CircuitDef(
        id = "monza",
        name = "GP de Monza",
        country = "Italia",
        defaultLaps = 2,
        segments = 170,
        description = "El templo de la velocidad: rectas eternas y chicanes que castigan los frenos.",
        points = listOf(
            p(330, 60), p(520, 60), p(690, 60),
            p(745, 62), p(775, 88), p(810, 92), // 3-5 Rettifilo
            p(870, 100), p(930, 145), p(955, 210), // 6-8 Curva Grande
            p(952, 255), p(972, 282), p(955, 312), // 9-11 Roggia
            p(935, 345), p(898, 372), // 12-13 Lesmo 1
            p(850, 382), p(800, 388), // 14-15 Lesmo 2
            p(690, 392), p(560, 388),
            p(475, 383), p(445, 400), p(410, 392), p(385, 372), // 18-21 Ascari
            p(300, 362), p(190, 352),
            p(115, 340), p(68, 300), p(55, 220), p(70, 135), p(115, 80), // 24-28 Parabolica
            p(200, 62),
        ),
        corners = listOf(
            CornerDef("Variante del Rettifilo", 3, 5, 2),
            CornerDef("Curva Grande", 6, 8, 1),
            CornerDef("Variante della Roggia", 9, 11, 2),
            CornerDef("Lesmo 1", 12, 13, 1),
            CornerDef("Lesmo 2", 14, 15, 1),
            CornerDef("Variante Ascari", 18, 21, 2),
            CornerDef("Parabolica", 24, 28, 1),
        ),
    )

    val MONACO = CircuitDef(
        id = "monaco",
        name = "GP de Mónaco",
        country = "Mónaco",
        defaultLaps = 1,
        segments = 150,
        description = "Callejero estrecho y lento: adelantar es casi imposible y cada parada cuenta.",
        points = listOf(
            p(140, 300), p(140, 220),
            p(145, 168), p(162, 140), p(198, 130), // 2-4 Sainte Dévote
            p(330, 108), p(470, 80),
            p(540, 62), p(590, 46), // 7-8 Massenet
            p(632, 42), p(668, 56), // 9-10 Casino
            p(720, 88),
            p(765, 105), p(790, 128), p(792, 160), // 12-14 Mirabeau
            p(800, 192), p(818, 228), p(850, 236), p(866, 206), // 15-18 Horquilla
            p(872, 170), p(905, 156), // 19-20 Mirabeau Bajo
            p(938, 172), p(952, 214), // 21-22 Portier
            p(945, 262), p(900, 320), p(820, 360), p(700, 384), // Túnel
            p(610, 390), p(582, 408), p(548, 402), // 27-29 Nouvelle Chicane
            p(482, 396), p(424, 412), // 30-31 Tabac
            p(382, 428), p(350, 418), p(326, 398), p(296, 394), // 32-35 Piscina
            p(256, 404), p(216, 410), p(186, 396), // 36-38 Rascasse
            p(170, 370), p(150, 345), // 39-40 Noghès
        ),
        corners = listOf(
            CornerDef("Sainte Dévote", 2, 4, 2),
            CornerDef("Massenet", 7, 8, 1),
            CornerDef("Casino", 9, 10, 1),
            CornerDef("Mirabeau", 12, 14, 2),
            CornerDef("Horquilla", 15, 18, 3),
            CornerDef("Mirabeau Bajo", 19, 20, 1),
            CornerDef("Portier", 21, 22, 2),
            CornerDef("Nouvelle Chicane", 27, 29, 2),
            CornerDef("Tabac", 30, 31, 1),
            CornerDef("Piscina", 32, 35, 2),
            CornerDef("Rascasse", 36, 38, 2),
            CornerDef("Anthony Noghès", 39, 40, 1),
        ),
    )

    val SPA = CircuitDef(
        id = "spa",
        name = "GP de Spa",
        country = "Bélgica",
        defaultLaps = 1,
        segments = 190,
        description = "Largo y rápido, con Eau Rouge cuesta arriba y la recta de Kemmel para el rebufo.",
        points = listOf(
            p(150, 330), p(150, 250), p(150, 170),
            p(160, 112), p(195, 86), p(230, 106), // 3-5 La Source
            p(236, 150), p(232, 240),
            p(232, 330), p(240, 372), p(268, 404), p(306, 410), p(340, 392), // 8-12 Eau Rouge
            p(480, 282), p(620, 172),
            p(718, 98), p(758, 72), p(794, 76), p(822, 62), // 16-18 Les Combes
            p(862, 64), p(890, 92), // 19-20 Malmedy
            p(896, 140),
            p(900, 190), p(890, 226), p(860, 232), p(842, 210), // 22-25 Rivage
            p(790, 212), p(730, 230),
            p(682, 256), p(652, 292), p(650, 330), // 28-30 Pouhon
            p(642, 368), p(660, 396), // 31-32 Fagnes
            p(645, 422), p(600, 446), // 33-34 Stavelot
            p(500, 452), p(400, 444), p(320, 448), p(250, 456),
            p(196, 456), p(166, 440), p(160, 410), p(150, 380), // 39-42 Bus Stop
        ),
        corners = listOf(
            CornerDef("La Source", 3, 5, 2),
            CornerDef("Eau Rouge", 8, 12, 1),
            CornerDef("Les Combes", 16, 18, 2),
            CornerDef("Malmedy", 19, 20, 1),
            CornerDef("Rivage", 22, 25, 2),
            CornerDef("Pouhon", 28, 30, 1),
            CornerDef("Fagnes", 31, 32, 1),
            CornerDef("Stavelot", 33, 34, 1),
            CornerDef("Bus Stop", 39, 42, 2),
        ),
    )

    val ALL: List<CircuitDef> = listOf(MONZA, MONACO, SPA)

    private val tracks = HashMap<String, Track>()

    fun byId(id: String): CircuitDef = ALL.first { it.id == id }

    /** Geometría cacheada (construirla cuesta unos milisegundos). */
    fun track(id: String): Track = synchronized(tracks) { tracks.getOrPut(id) { Track(byId(id)) } }
}
