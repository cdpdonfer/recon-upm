package com.rebufo.game

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            RebufoTheme {
                val vm: AppViewModel = viewModel()
                BackHandler(enabled = vm.screen != Screen.MENU) {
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
        }
    }
}
