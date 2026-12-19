package com.rebufo.game

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.rebufo.game.ui.Asphalt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rebufo.game.ui.GameScreen
import com.rebufo.game.ui.HostLobbyScreen
import com.rebufo.game.ui.JoinScreen
import com.rebufo.game.ui.LocalSetupScreen
import com.rebufo.game.ui.MenuScreen
import com.rebufo.game.ui.RebufoTheme
import com.rebufo.game.ui.RulesScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        setContent {
            RebufoTheme {
                // Pantalla completa de juego: el contenido evita el notch/cámara y el teclado.
                Box(
                    Modifier.fillMaxSize().background(Asphalt)
                        .windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.ime)),
                ) { App() }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** Oculta barra de estado y de navegación; aparecen un momento al deslizar desde el borde. */
    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@androidx.compose.runtime.Composable
private fun App() {
                val vm: AppViewModel = viewModel()
                // En carrera, el botón atrás lo gestiona GameScreen (pide confirmación).
                BackHandler(enabled = vm.screen != Screen.MENU && vm.screen != Screen.GAME) {
                    when (vm.screen) {
                        Screen.RULES, Screen.LOCAL_SETUP -> vm.go(Screen.MENU)
                        else -> vm.leaveToMenu()
                    }
                }
                when (vm.screen) {
                    Screen.MENU -> MenuScreen(vm)
                    Screen.LOCAL_SETUP -> LocalSetupScreen(vm)
                    Screen.HOST_LOBBY -> HostLobbyScreen(vm)
                    Screen.JOIN -> JoinScreen(vm)
                    Screen.GAME -> GameScreen(vm)
                    Screen.RULES -> RulesScreen(vm)
                }
                vm.notice?.let { msg ->
                    AlertDialog(
                        onDismissRequest = { vm.notice = null },
                        confirmButton = { TextButton(onClick = { vm.notice = null }) { Text("Vale") } },
                        text = { Text(msg) },
                    )
                }
}
