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
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.rebufo.engine.Circuits
import com.rebufo.game.ui.GameContent
import com.rebufo.game.ui.RaceExtras
import com.rebufo.engine.BotLevel
import com.rebufo.engine.Championship
import com.rebufo.game.ui.TrackGeo
import com.rebufo.game.ui.renderBoard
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

    private fun snap(s: GameState, extras: RaceExtras = RaceExtras()) = paparazzi.snapshot {
        RebufoTheme { GameContent(s, Mode.LOCAL, { !it.bot }, {}, {}, extras) }
    }

    @Test fun gearWithTips() = snap(race("jarama", 20), RaceExtras(assists = true))

    @Test fun moveWithTips() {
        val s = race("silverstone", 30)
        snap(GameEngine.apply(s, Bot.decide(s)!! as Action.SelectGear), RaceExtras(assists = true))
    }

    @Test fun championshipResults() {
        var s = race("monaco", 0)
        while (s.phase != Phase.FINISHED) s = GameEngine.apply(s, Bot.decide(s)!!)
        val drivers = s.cars.sortedBy { it.id }.map { PlayerSetup(it.name, it.team, it.owner, it.bot) }
        val ch = Championship(Circuits.ALL.map { it.id }, 1, BotLevel.NORMAL, drivers).record(s)
        snap(s, RaceExtras(championship = ch, onNextGrandPrix = {}))
    }

    @Test fun monzaGear() = snap(race("silverstone", 60))

    @Test fun monacoMove() {
        val s = race("monaco", 40)
        snap(GameEngine.apply(s, Bot.decide(s)!! as Action.SelectGear))
    }

    @Test fun madringStart() = snap(race("madring", 0))

    private fun board(id: String) = paparazzi.snapshot {
        val t = Circuits.track(id)
        val img = renderBoard(t, TrackGeo(t), Circuits.scene(id)).image
        Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }

    @Test fun boardMonaco() = board("monaco")
    @Test fun boardSilverstone() = board("silverstone")
    @Test fun boardMadring() = board("madring")
    @Test fun boardJarama() = board("jarama")
}
