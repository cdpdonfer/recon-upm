package com.rebufo.game

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.ScreenOrientation
import com.rebufo.engine.Action
import com.rebufo.engine.Bot
import com.rebufo.engine.Compound
import com.rebufo.engine.GameConfig
import com.rebufo.engine.GameEngine
import com.rebufo.engine.GameState
import com.rebufo.engine.GridMode
import com.rebufo.engine.Phase
import com.rebufo.engine.PlayerSetup
import com.rebufo.game.ui.GameContent
import com.rebufo.game.ui.RebufoTheme
import org.junit.Rule
import org.junit.Test

/** Capturas de las pantallas de carrera para revisarlas sin un móvil. */
class ScreensSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(orientation = ScreenOrientation.LANDSCAPE, softButtons = false),
    )

    private fun race(circuit: String, botTurns: Int): GameState {
        val players = listOf(
            PlayerSetup("Fer", 0, "local", false, Compound.SOFT),
            PlayerSetup("Bot 1", 3, "bot", true),
            PlayerSetup("Bot 2", 2, "bot", true),
            PlayerSetup("Bot 3", 4, "bot", true),
        )
        var s = GameEngine.newGame(GameConfig(circuit, 1, GridMode.ORDER), players, 7)
        var n = 0
        // Avanza con bots (también el humano) hasta tener a "Fer" en turno de elegir marcha.
        while (n < botTurns || s.currentCar?.id != 0 || s.phase != Phase.GEAR) {
            s = GameEngine.apply(s, Bot.decide(s)!!)
            n++
        }
        return s
    }

    private fun snap(s: GameState) = paparazzi.snapshot {
        RebufoTheme { GameContent(s, Mode.LOCAL, { !it.bot }, {}, {}) }
    }

    @Test fun monzaGear() = snap(race("monza", 60))

    @Test fun monacoMove() {
        val s = race("monaco", 40)
        snap(GameEngine.apply(s, Bot.decide(s)!! as Action.SelectGear))
    }

    @Test fun spaStart() = snap(race("spa", 0))
}
