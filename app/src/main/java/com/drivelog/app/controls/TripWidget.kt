package com.drivelog.app.controls

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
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
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.runComposition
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class TripWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TripWidget()

    /** Not left to Glance, for the reason given at [TripWidget.follow]. */
    @SuppressLint("MissingSuperCall")
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val container = (context.applicationContext as DriveLogApplication).container
        // Android may freeze the app as soon as the broadcast is over.
        val pendingResult: PendingResult? = goAsync()
        container.applicationScope.launch {
            withTimeoutOrNull(DRAW_TIMEOUT_MILLIS) { TripWidget.redraw() }
            pendingResult?.finish()
        }
    }

    private companion object {
        const val DRAW_TIMEOUT_MILLIS = 8_000L
    }
}

/** The home screen widget: Start, or the running trip with Pause and Stop. */
class TripWidget : GlanceAppWidget() {

    /** All it shows comes from the recorder and the settings, so nothing has to be saved for each widget. */
    override val stateDefinition = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as DriveLogApplication).container
        val states = container.widgetStates.distinctUntilChanged(WidgetState::looksLike)
        val current = states.first()
        provideContent {
            val state by remember { states }.collectAsState(current)
            WidgetContent(state)
        }
    }

    companion object {
        /** Goes up whenever the widgets have to be drawn from scratch, such as when one is added. */
        private val requested = MutableStateFlow(0)
        private val drawn = MutableStateFlow(-1)

        /** Returns once the widgets are drawn. */
        suspend fun redraw() {
            val request = requested.updateAndGet { it + 1 }
            drawn.first { it >= request }
        }

        /**
         * Keeps every widget the same as the app. Runs for as long as the app does.
         *
         * Glance itself would draw in a background job, which some phones hold back. The widget then stays as it
         * is, or never gets past its placeholder. So the drawing happens right here.
         */
        suspend fun follow(context: Context, container: AppContainer) {
            val manager = AppWidgetManager.getInstance(context)
            requested.collectLatest { request ->
                val ids = manager.getAppWidgetIds(ComponentName(context, TripWidgetReceiver::class.java))
                if (ids.isEmpty()) drawn.value = request
                coroutineScope {
                    ids.forEach { id ->
                        launch { keepDrawing(context, container, manager, id) { drawn.value = request } }
                    }
                }
            }
        }

        private suspend fun keepDrawing(
            context: Context,
            container: AppContainer,
            manager: AppWidgetManager,
            id: Int,
            onDrawn: () -> Unit,
        ) {
            while (true) {
                try {
                    draw(context, container, manager, id, onDrawn)
                } catch (e: Exception) {
                    // Also a CancellationException, if Glance gave up rather than this coroutine.
                    currentCoroutineContext().ensureActive()
                    // A home screen that misbehaves must never end a recording.
                    Log.w("TripWidget", "Could not draw the widget", e)
                }
                // Not at once, or a lasting problem would keep the phone busy.
                container.widgetStates.drop(1).first()
            }
        }

        @OptIn(ExperimentalGlanceApi::class)
        private suspend fun draw(
            context: Context,
            container: AppContainer,
            manager: AppWidgetManager,
            id: Int,
            onDrawn: () -> Unit,
        ) {
            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(id)
            val drawings = TripWidget().runComposition(context, glanceId).flowOn(Dispatchers.Main)
            val numbers = container.widgetStates.map { it.trip?.numbers }.distinctUntilChanged()
            var shown: RemoteViews? = null
            combine(drawings, numbers, ::Pair).collect { (drawing, latest) ->
                if (drawing !== shown) manager.updateAppWidget(id, drawing)
                shown = drawing
                // Changes just these texts. Drawing everything replaces the buttons, and a finger that is on one
                // at that moment misses it.
                if (latest != null) {
                    val change = RemoteViews(context.packageName, drawing.layoutId)
                    change.setNumbers(context, latest)
                    manager.partiallyUpdateAppWidget(id, change)
                }
                onDrawn()
            }
        }
    }
}

private fun RemoteViews.setNumbers(context: Context, numbers: WidgetNumbers) {
    val speed = numbers.speed?.let { it + " " + context.getString(numbers.speedUnit) }
    setTextViewText(R.id.widget_speed, speed.orEmpty())
    setTextViewText(R.id.widget_distance, numbers.distance + " " + context.getString(numbers.distanceUnit))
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
        // On its own it would take the whole row.
        Column { AndroidRemoteViews(numbers(context, trip, palette)) }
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

/** Speed and distance. */
private fun numbers(context: Context, trip: WidgetTrip, palette: Palette): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_numbers)
    trip.numbers?.let { views.setNumbers(context, it) }
    palette.fixed { it.text }?.let {
        views.setTextColor(R.id.widget_speed, it.toArgb())
        views.setTextColor(R.id.widget_distance, it.toArgb())
    }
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
