package com.rebufo.game

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.rebufo.engine.Action
import com.rebufo.engine.Bot
import com.rebufo.engine.BotLevel
import com.rebufo.engine.Championship
import com.rebufo.engine.Circuits
import com.rebufo.engine.Compound
import com.rebufo.engine.GameConfig
import com.rebufo.engine.GameEngine
import com.rebufo.engine.GameState
import com.rebufo.engine.GridMode
import com.rebufo.engine.Phase
import com.rebufo.engine.PlayerSetup
import com.rebufo.game.ui.GameContent
import com.rebufo.game.ui.RaceExtras
import com.rebufo.game.ui.RaceRed
import com.rebufo.game.ui.RebufoTheme
import com.rebufo.game.ui.TrackGeo
import com.rebufo.game.ui.renderBoard
import org.junit.Rule
import org.junit.Test

/**
 * Material gráfico para la ficha de Google Play, a tamaño real:
 * capturas 1920×1080, icono 512×512 y gráfico destacado 1024×500.
 */
class StoreAssetsTest {
    private fun device(w: Int, h: Int, dpi: Density) = DeviceConfig.PIXEL_5.copy(
        screenWidth = minOf(w, h), screenHeight = maxOf(w, h), xdpi = dpi.dpiValue, ydpi = dpi.dpiValue, density = dpi,
        orientation = if (w >= h) ScreenOrientation.LANDSCAPE else ScreenOrientation.PORTRAIT, softButtons = false,
    )

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = device(1920, 1080, Density.XXHIGH), useDeviceResolution = true)

    private fun race(circuit: String, turns: Int): GameState {
        val players = listOf(
            PlayerSetup("Fer", 0, "local", false, Compound.SOFT),
            PlayerSetup("Ana", 5, "bot", true),
            PlayerSetup("Bot 2", 2, "bot", true),
            PlayerSetup("Bot 3", 3, "bot", true),
            PlayerSetup("Bot 4", 4, "bot", true),
        )
        var s = GameEngine.newGame(GameConfig(circuit, 1, GridMode.ORDER), players, 11)
        var n = 0
        while (n < turns || s.currentCar?.id != 0 || s.phase != Phase.GEAR) {
            s = GameEngine.apply(s, Bot.decide(s)!!)
            n++
        }
        return s
    }

    private fun shot(s: GameState, extras: RaceExtras = RaceExtras(assists = true)) = paparazzi.snapshot {
        RebufoTheme { GameContent(s, Mode.LOCAL, { !it.bot }, {}, {}, extras) }
    }

    @Test fun screen1Monaco() {
        val s = race("monaco", 25)
        shot(GameEngine.apply(s, Bot.decide(s)!! as Action.SelectGear))
    }

    @Test fun screen2Silverstone() = shot(race("silverstone", 45))

    @Test fun screen3Jarama() {
        val s = race("jarama", 70)
        shot(GameEngine.apply(s, Bot.decide(s)!! as Action.SelectGear))
    }

    @Test fun screen4Championship() {
        var s = race("madring", 0)
        while (s.phase != Phase.FINISHED) s = GameEngine.apply(s, Bot.decide(s)!!)
        val drivers = s.cars.sortedBy { it.id }.map { PlayerSetup(it.name, it.team, it.owner, it.bot) }
        val ch = Championship(Circuits.ALL.map { it.id }, 1, BotLevel.NORMAL, drivers).record(s)
        shot(s, RaceExtras(championship = ch, onNextGrandPrix = {}))
    }

    @Test fun icon512() {
        paparazzi.unsafeUpdateConfig(deviceConfig = device(512, 512, Density.MEDIUM))
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize()) {
                Image(painterResource(R.drawable.ic_launcher_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                Image(painterResource(R.drawable.ic_launcher_fg), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
        }
    }

    @Test fun featureGraphic() {
        paparazzi.unsafeUpdateConfig(deviceConfig = device(1024, 500, Density.MEDIUM))
        paparazzi.snapshot {
            val t = Circuits.track("monaco")
            val img = renderBoard(t, TrackGeo(t), Circuits.scene("monaco")).image
            Box(Modifier.fillMaxSize().background(Color(0xFF11161B))) {
                Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(
                    Modifier.fillMaxHeight().width(560.dp).background(
                        Brush.horizontalGradient(listOf(Color(0xF011161B), Color(0xC011161B), Color.Transparent)),
                    ),
                )
                Column(Modifier.align(Alignment.CenterStart).padding(start = 48.dp)) {
                    Text("REBUFO", fontSize = 96.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, color = RaceRed)
                    Text("Carreras a dados en circuitos reales", fontSize = 30.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Hasta 4 jugadores · sin internet", fontSize = 24.sp, color = Color(0xFFB0BEC5))
                }
            }
        }
    }
}
