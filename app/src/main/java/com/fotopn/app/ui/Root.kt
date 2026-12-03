package com.fotopn.app.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun FotoPnRoot(vm: AppViewModel, activity: ComponentActivity) {
    val data by vm.data.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val dark = vm.screen == Screen.CAMERA || vm.viewerId != null

    LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    BackHandler(enabled = vm.viewerId != null || (vm.screen != Screen.HOME && vm.screen != Screen.LOGIN)) {
        vm.back()
    }

    Box(Modifier.fillMaxSize().background(if (dark) C.CameraBg else C.Bg)) {
        if (vm.booting) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("FOTOPN", style = heading(20, letterSpacing = 0.02.em))
            }
        } else {
            when (vm.screen) {
                Screen.LOGIN -> LoginScreen(vm, activity)
                Screen.HOME -> HomeScreen(vm, data, online, activity)
                Screen.CAMERA -> CameraScreen(vm, data)
                Screen.REVIEW -> ReviewScreen(vm, data, online)
                Screen.HISTORY -> HistoryScreen(vm, data, online)
                Screen.DETAIL -> DetailScreen(vm, data, online)
                Screen.SETTINGS -> SettingsScreen(vm, data)
            }
        }

        vm.toast?.let { t ->
            Text(
                t,
                style = body(14.5f),
                color = C.Bg,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
                    .fillMaxWidth()
                    .shadow(12.dp)
                    .background(C.N900)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}
