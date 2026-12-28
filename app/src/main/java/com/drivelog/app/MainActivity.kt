package com.drivelog.app

import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.model.AppTheme
import com.drivelog.app.ui.DriveLogApp
import com.drivelog.app.ui.settings.SettingsViewModel
import com.drivelog.app.ui.theme.DriveLogTheme
import com.drivelog.app.ui.theme.look

class MainActivity : ComponentActivity() {

    private val container get() = (application as DriveLogApplication).container

    private val settingsViewModel: SettingsViewModel by viewModels {
        SettingsViewModel.factory(
            container.settingsRepository,
            container.fileTransfer,
            container.autoBackups,
            container.carControl,
        )
    }

    private var hasContent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val savedSettings by settingsViewModel.settings.collectAsStateWithLifecycle()
            // Nothing is shown until the settings are known, so the wrong theme or units never flash.
            savedSettings?.let { settings ->
                val look = settings.theme.look(isSystemInDarkTheme())
                // After every change of the configuration, such as a resized window, the activity library sets the
                // icons of the very first call again.
                val configuration = LocalConfiguration.current
                DisposableEffect(look, configuration) {
                    setBarIcons(isDark = look.isLight)
                    onDispose {}
                }
                LaunchedEffect(settings.theme) { setSplashScreen(settings.theme) }
                DriveLogTheme(look) { DriveLogApp(container, settingsViewModel, settings) }
                SideEffect { hasContent = true }
            }
        }
        keepSplashScreenUntilContent()
    }

    override fun onStart() {
        super.onStart()
        container.tripTracker.closeInterruptedTrip()
    }

    private fun setBarIcons(isDark: Boolean) {
        val style = if (isDark) {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    /** Android remembers this for the next time the app starts. */
    private fun setSplashScreen(theme: AppTheme) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        splashScreen.setSplashScreenTheme(
            when (theme) {
                AppTheme.LIGHT -> R.style.Theme_DriveLog_Light
                AppTheme.SYSTEM -> R.style.Theme_DriveLog_System
                AppTheme.GLASS, AppTheme.DARK, AppTheme.AMOLED -> Resources.ID_NULL
            },
        )
    }

    private fun keepSplashScreenUntilContent() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (hasContent) content.viewTreeObserver.removeOnPreDrawListener(this)
                    return hasContent
                }
            },
        )
    }
}
