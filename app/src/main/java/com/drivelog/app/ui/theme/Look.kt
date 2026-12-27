package com.drivelog.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drivelog.app.model.AppTheme

/** How a theme looks: the colors that Material knows, and what else the app draws. */
@Immutable
class Look(
    val colors: ColorScheme,
    /** Dark text on light surfaces. */
    val isLight: Boolean = false,
    /** Behind a page of real glass, so there is something to see through it. Without lights there is no glass. */
    val lights: List<Light> = emptyList(),
    /** Laid over floating things that have no color of their own. */
    val tint: Color = Color.Transparent,
    /** The opaque color of what lies above cards: menus, dialogs, and floating things without glass. */
    val raised: Color,
    /** Cards, which lie flat on the background. */
    val card: Brush,
    /** The thin edge around cards and floating things. */
    val rim: Brush,
    /** Under floating things. Only a light theme needs it to set them apart. */
    val shadow: Dp = 0.dp,
    /** Marks the selected tab. */
    val selected: Color,
    val map: MapLook,
) {
    /** Whether floating things are real glass. */
    val isGlass get() = lights.isNotEmpty()
}

/** A soft light. Its place and radius are parts of the size of the screen. */
@Immutable
class Light(val color: Color, val x: Float, val y: Float, val radius: Float)

/**
 * @param background that of the map style, shown until the map is there.
 * @param names replaces the color of all names on the map, if the style is too dim. The same goes for
 * [mainRoads] and [sideRoads].
 */
@Immutable
class MapLook(
    val styleUrl: String,
    val background: Color,
    val names: Color? = null,
    val mainRoads: Color? = null,
    val sideRoads: Color? = null,
)

fun AppTheme.look(isSystemDark: Boolean): Look = when (this) {
    AppTheme.GLASS -> GlassLook
    AppTheme.SYSTEM -> if (isSystemDark) DarkLook else LightLook
    AppTheme.LIGHT -> LightLook
    AppTheme.DARK -> DarkLook
    AppTheme.AMOLED -> AmoledLook
}

/** High contrast on true black, to keep glare down when driving at night. */
private val BlackColors = darkColorScheme(
    primary = Color(0xFF5CE1A5),
    onPrimary = Color(0xFF00301D),
    primaryContainer = Color(0xFF0B5236),
    onPrimaryContainer = Color(0xFFB4F7D3),
    secondary = Color(0xFFB5CCBF),
    onSecondary = Color(0xFF20352B),
    secondaryContainer = Color(0xFF2A4538),
    onSecondaryContainer = Color(0xFFD9F2E4),
    tertiary = Color(0xFFFFC96B),
    onTertiary = Color(0xFF432C00),
    tertiaryContainer = Color(0xFF604100),
    onTertiaryContainer = Color(0xFFFFE2B3),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5C0006),
    errorContainer = Color(0xFF8C1420),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF26302B),
    onSurfaceVariant = Color(0xFFC9D4CD),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0C110E),
    surfaceContainer = Color(0xFF121815),
    surfaceContainerHigh = Color(0xFF1B231F),
    surfaceContainerHighest = Color(0xFF26302B),
    outline = Color(0xFF8E9C94),
    outlineVariant = Color(0xFF3D4943),
)

private val DarkColors = BlackColors.copy(
    background = Color(0xFF101412),
    surface = Color(0xFF101412),
    surfaceContainerLowest = Color(0xFF0B0F0D),
    surfaceContainerLow = Color(0xFF161B19),
    surfaceContainer = Color(0xFF1C2220),
    surfaceContainerHigh = Color(0xFF262D2A),
    surfaceContainerHighest = Color(0xFF313936),
)

/** Dark accents and near-black text, to stay readable in sunlight. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF006847),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB4F2D3),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF46594F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE8DA),
    onSecondaryContainer = Color(0xFF0E2219),
    tertiary = Color(0xFF835300),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB0),
    onTertiaryContainer = Color(0xFF2A1800),
    error = Color(0xFFB3171E),
    onError = Color.White,
    errorContainer = Color(0xFFFFD5D1),
    onErrorContainer = Color(0xFF690009),
    background = Color(0xFFEFF3F1),
    onBackground = Color(0xFF0F1512),
    surface = Color(0xFFEFF3F1),
    onSurface = Color(0xFF0F1512),
    surfaceVariant = Color(0xFFDCE5E0),
    onSurfaceVariant = Color(0xFF414D47),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7FAF8),
    surfaceContainer = Color(0xFFEAEFEC),
    surfaceContainerHigh = Color(0xFFE4EAE7),
    surfaceContainerHighest = Color(0xFFDEE5E1),
    outline = Color(0xFF6C7A73),
    outlineVariant = Color(0xFFBCC8C2),
)

private val SlateMap =
    MapLook("https://tiles.openfreemap.org/styles/fiord", background = Color(0xFF45516E))
private val BlackMap = MapLook(
    "https://tiles.openfreemap.org/styles/dark",
    background = Color(0xFF0C0C0C),
    names = Color(0xFFB4B4B4),
    mainRoads = Color(0xFF606060),
    sideRoads = Color(0xFF3A3A3A),
)
private val LightMap =
    MapLook("https://tiles.openfreemap.org/styles/positron", background = Color(0xFFF2F3F0))

/** The brightest part of a glass card. */
internal val GlassCardTop = Color.White.copy(alpha = 0.12f)

private val GlassLook = Look(
    colors = BlackColors.copy(error = Color(0xFFFFB4AB)),
    // Any brighter, and text on a card in front of them gets hard to read. LookTest checks it.
    lights = listOf(
        Light(Color(0xFF09463A), x = 0.05f, y = 0.05f, radius = 0.55f),
        Light(Color(0xFF1A3780), x = 1.05f, y = 0.35f, radius = 0.5f),
        Light(Color(0xFF45277A), x = -0.05f, y = 0.72f, radius = 0.45f),
        Light(Color(0xFF08434A), x = 0.9f, y = 1.02f, radius = 0.45f),
    ),
    // Clear, but dark enough for white text on top of whatever is behind it.
    tint = Color(0xFF0A110F).copy(alpha = 0.5f),
    raised = Color(0xFF1A2321),
    card = Brush.verticalGradient(
        listOf(GlassCardTop, Color.White.copy(alpha = 0.06f)),
    ),
    // Light that catches the edge of the glass at two corners.
    rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.42f),
        0.35f to Color.White.copy(alpha = 0.10f),
        0.7f to Color.White.copy(alpha = 0.06f),
        1f to Color.White.copy(alpha = 0.26f),
    ),
    selected = Color.White.copy(alpha = 0.16f),
    map = SlateMap,
)

private val LightLook = Look(
    colors = LightColors,
    isLight = true,
    raised = Color.White,
    card = SolidColor(Color.White),
    rim = SolidColor(Color.Black.copy(alpha = 0.08f)),
    shadow = 6.dp,
    selected = Color(0xFFD3EDE0),
    map = LightMap,
)

private val DarkLook = Look(
    colors = DarkColors,
    raised = DarkColors.surfaceContainerHigh,
    card = SolidColor(DarkColors.surfaceContainer),
    rim = SolidColor(Color.White.copy(alpha = 0.10f)),
    selected = Color.White.copy(alpha = 0.14f),
    map = SlateMap,
)

private val AmoledLook = Look(
    colors = BlackColors,
    raised = BlackColors.surfaceContainerLow,
    card = SolidColor(Color.Black),
    rim = SolidColor(Color.White.copy(alpha = 0.24f)),
    selected = Color.White.copy(alpha = 0.16f),
    map = BlackMap,
)
