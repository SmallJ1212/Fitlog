package com.fitlog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitlog.data.prefs.AppSettings
import com.fitlog.navigation.FitLogNavHost
import com.fitlog.ui.theme.FitLogTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as FitLogApp).container
        setContent {
            // 主题来自设置（跟随系统 / 浅色 / 深色），改完立即生效。
            val settings by container.settings.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val darkTheme = when (settings.themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            FitLogTheme(darkTheme = darkTheme) {
                FitLogNavHost()
            }
        }
    }
}
