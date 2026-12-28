package com.drivelog.app.controls

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.drivelog.app.AppContainer
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.MainActivity
import com.drivelog.app.R
import com.drivelog.app.format.formatDuration
import com.drivelog.app.model.AppTheme
import com.drivelog.app.ui.theme.Look
import com.drivelog.app.ui.theme.look
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

class TripWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TripWidget()
}

/** The home screen widget: Start, or the running trip with Pause and Stop. */
class TripWidget : GlanceAppWidget() {

    /** All it shows comes from the recorder and the settings, so nothing has to be saved for each widget. */
    override val stateDefinition = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as DriveLogApplication).container
        val states = container.widgetStates
        val current = states.first()
        provideContent {
            val state by remember { states }.collectAsState(current)
            WidgetContent(state)
        }
    }

    companion object {
        /** Keeps every widget the same as the app. Runs for as long as the app does. */
        suspend fun follow(context: Context, container: AppContainer) {
            container.widgetStates.collect {
                try {
                    TripWidget().updateAll(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A home screen that misbehaves must never end a recording.
                    Log.w("TripWidget", "Could not update the widget", e)
                }
            }
        }
    }
}

/** The colors of a theme on the home screen, where Android can neither blur nor draw brushes. */
class WidgetColors(look: Look) {
    val surface: Color = (look.card as? SolidColor)?.value ?: look.raised
    /** Glass lets a little of the wallpaper through. */
    val surfaceAlpha: Float = if (look.isGlass) 0.88f else 1f
    val rim: Color = ((look.rim as? SolidColor)?.value ?: Color.White.copy(alpha = 0.26f)).compositeOver(surface)
    val text: Color = look.colors.onSurface
    val quietText: Color = look.colors.onSurfaceVariant
    val accent: Color = look.colors.primary
    val onAccent: Color = look.colors.onPrimary
    val stop: Color = look.colors.errorContainer
    val onStop: Color = look.colors.onErrorContainer
    val pause: Color = text.copy(alpha = 0.14f).compositeOver(surface)
}

/** One color for light and one for dark mode. They differ only in the System theme. */
private class Palette(theme: AppTheme) {
    private val light = WidgetColors(theme.look(isSystemDark = false))
    private val dark = WidgetColors(theme.look(isSystemDark = true))
    val surfaceAlpha = light.surfaceAlpha

    fun color(pick: (WidgetColors) -> Color): ColorProvider = ColorProvider(day = pick(light), night = pick(dark))

    /** Null if it depends on light or dark mode. */
    fun fixed(pick: (WidgetColors) -> Color): Color? = pick(light).takeIf { it == pick(dark) }
}

@Composable
private fun WidgetContent(state: WidgetState) {
    val context = LocalContext.current
    val palette = remember(state.theme) { Palette(state.theme) }
    val openApp = actionStartActivity(
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )
    Box(GlanceModifier.fillMaxSize().clickable(openApp)) {
        Image(
            provider = ImageProvider(R.drawable.widget_surface),
            contentDescription = null,
            alpha = palette.surfaceAlpha,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(palette.color { it.surface }),
        )
        Image(
            provider = ImageProvider(R.drawable.widget_rim),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(palette.color { it.rim }),
        )
        Column(GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
            val top = GlanceModifier.fillMaxWidth().defaultWeight()
            if (state.trip == null) Ready(palette, top) else Trip(state.trip, palette, top)
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth()) { Buttons(state.trip, palette, GlanceModifier.defaultWeight()) }
        }
    }
}

@Composable
private fun Ready(palette: Palette, modifier: GlanceModifier) {
    val context = LocalContext.current
    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = context.getString(R.string.app_name),
            maxLines = 1,
            style = TextStyle(palette.color { it.text }, 18.sp, FontWeight.Bold),
        )
        Text(
            text = context.getString(R.string.ready_to_record),
            maxLines = 1,
            style = TextStyle(palette.color { it.quietText }, 13.sp),
        )
    }
}

@Composable
private fun Trip(trip: WidgetTrip, palette: Palette, modifier: GlanceModifier) {
    val context = LocalContext.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(
                text = context.getString(trip.status),
                maxLines = 1,
                style = TextStyle(palette.color { if (trip.isPaused) it.quietText else it.accent }, 13.sp),
            )
            AndroidRemoteViews(timer(context, trip, palette))
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = trip.distance + " " + context.getString(trip.distanceUnit),
            maxLines = 1,
            style = TextStyle(palette.color { it.text }, 20.sp, FontWeight.Bold),
        )
    }
}

/** Counts by itself on the home screen, so the app does not have to redraw the widget every second. */
private fun timer(context: Context, trip: WidgetTrip, palette: Palette): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_timer)
    if (trip.pausedAtMillis == null) {
        views.setChronometer(R.id.widget_timer, trip.timerBase, null, true)
    } else {
        val base = SystemClock.elapsedRealtime() - trip.pausedAtMillis
        views.setChronometer(R.id.widget_timer, base, null, false)
        views.setTextViewText(R.id.widget_timer, formatDuration(trip.pausedAtMillis))
    }
    // The layout itself has colors that follow the phone.
    palette.fixed { it.text }?.let { views.setTextColor(R.id.widget_timer, it.toArgb()) }
    return views
}

@Composable
private fun Buttons(trip: WidgetTrip?, palette: Palette, modifier: GlanceModifier) {
    val context = LocalContext.current
    if (trip == null) {
        Button(
            R.string.start,
            R.drawable.ic_play,
            palette.color { it.accent },
            palette.color { it.onAccent },
            actionStartActivity(TripActionActivity.start(context)),
            modifier,
        )
        return
    }
    if (trip.isPaused) {
        Button(
            R.string.resume,
            R.drawable.ic_play,
            palette.color { it.accent },
            palette.color { it.onAccent },
            actionStartActivity(TripActionActivity.resume(context)),
            modifier,
        )
    } else {
        Button(
            R.string.pause,
            R.drawable.ic_pause,
            palette.color { it.pause },
            palette.color { it.text },
            actionSendBroadcast(TripActionReceiver.pause(context)),
            modifier,
        )
    }
    Spacer(GlanceModifier.width(8.dp))
    Button(
        R.string.stop,
        R.drawable.ic_stop,
        palette.color { it.stop },
        palette.color { it.onStop },
        actionSendBroadcast(TripActionReceiver.stop(context)),
        modifier,
    )
}

@Composable
private fun Button(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    color: ColorProvider,
    contentColor: ColorProvider,
    onClick: Action,
    modifier: GlanceModifier,
) {
    val text = LocalContext.current.getString(label)
    Row(
        modifier = modifier
            .height(48.dp)
            .background(ImageProvider(R.drawable.widget_button), colorFilter = ColorFilter.tint(color))
            .clickable(onClick)
            .semantics { contentDescription = text },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            modifier = GlanceModifier.size(22.dp),
            colorFilter = ColorFilter.tint(contentColor),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(text, maxLines = 1, style = TextStyle(contentColor, 15.sp, FontWeight.Medium))
    }
}
