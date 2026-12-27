package com.drivelog.app.ui.trip

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.drivelog.app.R
import com.drivelog.app.data.db.TripPoint
import com.drivelog.app.model.RouteSegment
import com.drivelog.app.model.SpeedBand
import com.drivelog.app.ui.theme.LocalLook
import com.drivelog.app.ui.theme.MapLook
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.toColor
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val COLOR = "color"

/** Green, yellow and red that stay apart for color-blind readers in every theme. */
val SpeedBand.color: Color
    get() = when (this) {
        SpeedBand.SLOW -> Color(0xFF2EB67D)
        SpeedBand.MEDIUM -> Color(0xFFFFD84D)
        SpeedBand.FAST -> Color(0xFFE5383B)
    }

/**
 * The route on a map, colored by speed. [segments] must not be empty. The route is placed below
 * [topPadding], where other things cover the map.
 */
@Composable
fun RouteMap(segments: List<RouteSegment>, topPadding: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    if (remember { context.canDrawMaps() }) {
        InteractiveMap(segments, topPadding, modifier)
    } else {
        Box(modifier.padding(top = topPadding), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.map_unsupported), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun InteractiveMap(segments: List<RouteSegment>, topPadding: Dp, modifier: Modifier) {
    val mapLook = LocalLook.current.map
    val mapView = rememberMapView(mapLook)
    var isMapMissing by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val topPixels = with(LocalDensity.current) { topPadding.roundToPx() }

    LaunchedEffect(mapView, segments) {
        val map = mapView.awaitMap()
        map.setMaxZoomPreference(18.0)
        // Before loading the style, so the world view is never downloaded.
        map.fitRoute(segments, mapView, topPixels)
    }
    LaunchedEffect(mapView, segments, attempt, mapLook) {
        val map = mapView.awaitMap()
        var isLoaded = false
        // Nothing is downloaded while the app is in the background, so try again on return.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (isLoaded) return@repeatOnLifecycle
            val style = Style.Builder().fromUri(mapLook.styleUrl).withRoute(segments)
            // Without a connection the map library waits for one instead of reporting an error. A
            // map seen before in the same style is still loaded from its cache.
            val timeout = if (mapView.context.isOnline()) 10.seconds else 2.seconds
            isLoaded = withTimeoutOrNull(timeout) { map.load(mapView, style, mapLook) } ?: false
            isMapMissing = !isLoaded
            if (!isLoaded) map.setStyle(Style.Builder().fromJson(mapLook.emptyStyle).withRoute(segments))
        }
    }

    // A map view can draw outside of its bounds while the screen changes.
    Box(modifier.clipToBounds()) {
        AndroidView(factory = { mapView })
        Text(
            text = stringResource(if (isMapMissing) R.string.map_unavailable else R.string.map_credit),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.End,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(LocalLook.current.raised.copy(alpha = 0.8f))
                .clickable(enabled = isMapMissing, role = Role.Button) { attempt++ }
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** A map view that follows the lifecycle of the screen. */
@Composable
private fun rememberMapView(look: MapLook): MapView {
    val context = LocalContext.current
    val description = stringResource(R.string.route_map)
    val mapView = remember { createMapView(context, look).apply { contentDescription = description } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    return mapView
}

private fun createMapView(context: Context, look: MapLook): MapView {
    MapLibre.getInstance(context)
    val options = MapLibreMapOptions.createFromAttributes(context)
        // Draws in step with Compose, unlike the default separate surface.
        .textureMode(true)
        .rotateGesturesEnabled(false)
        .tiltGesturesEnabled(false)
        .foregroundLoadColor(look.background.toArgb())
    return MapView(context, options).apply { onCreate(null) }
}

/** Shown when the map cannot be downloaded, so the route is still drawn. */
private val MapLook.emptyStyle: String
    get() = """{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"${background.toHex()}"}}]}"""

/** The map, once it is ready and knows its size. */
private suspend fun MapView.awaitMap(): MapLibreMap = suspendCancellableCoroutine { continuation ->
    getMapAsync { map ->
        doOnLayout { if (continuation.isActive) continuation.resume(map) }
    }
}

/** Returns whether the style could be loaded. */
private suspend fun MapLibreMap.load(mapView: MapView, style: Style.Builder, look: MapLook): Boolean =
    suspendCancellableCoroutine { continuation ->
        mapView.addOnDidFailLoadingMapListener {
            if (continuation.isActive) continuation.resume(false)
        }
        setStyle(style) { loaded ->
            loaded.recolor(look)
            if (continuation.isActive) continuation.resume(true)
        }
    }

private fun Style.recolor(look: MapLook) {
    layers.forEach { layer ->
        when (layer) {
            is SymbolLayer -> look.names?.let {
                layer.setProperties(textColor(it.toHex()), textHaloColor("#000000"))
            }
            is LineLayer -> layer.roadColor(look)?.let { layer.setProperties(lineColor(it.toHex())) }
        }
    }
}

/** Null for lines that keep their color. The names are those of the OpenFreeMap styles. */
private fun LineLayer.roadColor(look: MapLook): Color? = when {
    !id.startsWith("highway_") || id.endsWith("_inner") -> null
    id == "highway_minor" || id == "highway_path" -> look.sideRoads
    else -> look.mainRoads
}

/** The map library crashes without OpenGL ES 3.0, which a few cheap phones with Android 8 lack. */
private fun Context.canDrawMaps(): Boolean =
    getSystemService(ActivityManager::class.java).deviceConfigurationInfo.reqGlEsVersion >= 0x30000

private fun Context.isOnline(): Boolean =
    getSystemService(ConnectivityManager::class.java).activeNetwork != null

private fun MapLibreMap.fitRoute(segments: List<RouteSegment>, view: MapView, coveredAtTop: Int) {
    // In a small window the route would have no room left between full margins.
    val margin = minOf((32 * view.pixelRatio).toInt(), view.width / 6, view.height / 6)
    val top = coveredAtTop.coerceAtMost(view.height / 3)
    val bounds = LatLngBounds.Builder()
        .includes(segments.flatMap { it.points }.map { LatLng(it.latitude, it.longitude) })
        .build()
    moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, margin, top, margin, 2 * margin))
}

private fun Style.Builder.withRoute(segments: List<RouteSegment>): Style.Builder {
    val lines = segments.map { segment ->
        Feature.fromGeometry(LineString.fromLngLats(segment.points.map { it.toMapPoint() })).apply {
            addStringProperty(COLOR, segment.band.color.toHex())
        }
    }
    val start = Feature.fromGeometry(segments.first().points.first().toMapPoint())
    val end = Feature.fromGeometry(segments.last().points.last().toMapPoint())
    val round = arrayOf(
        lineCap(Property.LINE_CAP_ROUND),
        lineJoin(Property.LINE_JOIN_ROUND),
    )
    return this
        .withSource(GeoJsonSource("route", FeatureCollection.fromFeatures(lines)))
        .withSource(GeoJsonSource("start", start))
        .withSource(GeoJsonSource("end", end))
        // A dark outline keeps the colors apart from the roads underneath.
        .withLayer(
            LineLayer("route-outline", "route")
                .withProperties(lineWidth(8f), lineColor("#000000"), *round),
        )
        .withLayer(
            LineLayer("route-line", "route")
                .withProperties(lineWidth(5f), lineColor(toColor(get(COLOR))), *round),
        )
        .withLayer(circle("start", fill = "#000000", stroke = "#FFFFFF"))
        .withLayer(circle("end", fill = "#FFFFFF", stroke = "#000000"))
}

private fun circle(source: String, fill: String, stroke: String) =
    CircleLayer("$source-circle", source).withProperties(
        circleRadius(6f),
        circleColor(fill),
        circleStrokeColor(stroke),
        circleStrokeWidth(2.5f),
    )

private fun TripPoint.toMapPoint(): Point = Point.fromLngLat(longitude, latitude)

@SuppressLint("DefaultLocale")
private fun Color.toHex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)
