package com.drivelog.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.drivelog.app.controls.WidgetColors
import com.drivelog.app.model.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {

    @Test
    fun systemThemeFollowsThePhone() {
        assertSame(AppTheme.LIGHT.look(isSystemDark = false), AppTheme.SYSTEM.look(isSystemDark = false))
        assertSame(AppTheme.DARK.look(isSystemDark = true), AppTheme.SYSTEM.look(isSystemDark = true))
        assertNotSame(AppTheme.SYSTEM.look(isSystemDark = true), AppTheme.SYSTEM.look(isSystemDark = false))
    }

    @Test
    fun otherThemesIgnoreThePhone() {
        (AppTheme.entries - AppTheme.SYSTEM).forEach {
            assertSame(it.look(isSystemDark = true), it.look(isSystemDark = false))
        }
    }

    @Test
    fun amoledThemeIsPureBlack() {
        val look = AppTheme.AMOLED.look(isSystemDark = true)
        assertEquals(Color.Black, look.colors.background)
        assertEquals(Color.Black, (look.card as SolidColor).value)
    }

    /** 4.5 to 1 is what the accessibility guidelines (WCAG AA) ask for. */
    @Test
    fun textIsReadableInEveryTheme() {
        AppTheme.entries.flatMap { listOf(it.look(true), it.look(false)) }.distinct().forEach { look ->
            val colors = look.colors
            val texts = listOf(
                colors.onSurface,
                colors.onSurfaceVariant,
                colors.primary,
                colors.tertiary,
                colors.error,
            )
            val cards = if (look.isGlass) {
                look.lights.map { GlassCardTop.compositeOver(it.color) }
            } else {
                listOf((look.card as SolidColor).value)
            }
            val raised = if (look.isGlass) GlassCardTop.compositeOver(look.raised) else look.raised
            (cards + colors.background + look.raised + raised).forEach { surface ->
                texts.forEach { assertReadable(it, surface) }
            }
            // A tab in the navigation bar, selected and not.
            val selectedTab = look.selected.compositeOver(look.raised)
            assertReadable(colors.primary, selectedTab)
            assertReadable(colors.onSurface, selectedTab)
            // Start, Stop and Pause, which let a little of what is below through.
            assertReadable(colors.onPrimary, colors.primary.copy(alpha = 0.88f).compositeOver(look.raised))
            assertReadable(
                colors.onErrorContainer,
                colors.errorContainer.copy(alpha = 0.8f).compositeOver(look.raised),
            )
            assertReadable(colors.onSurface, colors.onSurface.copy(alpha = 0.14f).compositeOver(look.raised))
            assertReadable(colors.onPrimary, colors.primary)
            assertReadable(colors.onErrorContainer, colors.errorContainer)
            assertReadable(colors.onSecondaryContainer, colors.secondaryContainer)
        }
    }

    @Test
    fun widgetIsReadableInEveryThemeAndOnAnyWallpaper() {
        AppTheme.entries.flatMap { listOf(it.look(true), it.look(false)) }.distinct().forEach { look ->
            val colors = WidgetColors(look)
            listOf(Color.White, Color.Black).forEach { wallpaper ->
                val surface = colors.surface.copy(alpha = colors.surfaceAlpha).compositeOver(wallpaper)
                listOf(colors.text, colors.quietText, colors.accent).forEach { assertReadable(it, surface) }
            }
            assertReadable(colors.onAccent, colors.accent)
            assertReadable(colors.onStop, colors.stop)
            assertReadable(colors.text, colors.pause)
        }
    }

    private fun assertReadable(text: Color, surface: Color) {
        val (dark, light) = listOf(text.luminance(), surface.luminance()).sorted()
        val contrast = (light + 0.05f) / (dark + 0.05f)
        assertTrue("$text on $surface has only $contrast", contrast >= 4.5f)
    }
}
