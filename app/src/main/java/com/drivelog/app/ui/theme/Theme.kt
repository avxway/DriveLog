package com.drivelog.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalLook = staticCompositionLocalOf<Look> { error("Not inside of DriveLogTheme") }

@Composable
fun DriveLogTheme(look: Look, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = look.colors) {
        CompositionLocalProvider(
            LocalLook provides look,
            LocalContentColor provides look.colors.onBackground,
            content = content,
        )
    }
}
