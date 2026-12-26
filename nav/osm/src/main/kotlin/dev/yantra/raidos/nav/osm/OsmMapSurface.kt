package dev.yantra.raidos.nav.osm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.yantra.raidos.core.designsystem.LocalRaidPalette
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.CompletableDeferred
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng as MlLatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

// OpenFreeMap: OSM vector tiles with no API key or usage limit; attribution is shown on the map.
// Fiord and Liberty draw roads and labels with far more contrast than the muted Dark and Positron.
private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/fiord"
private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val ROUTES = "raidos-routes"
private const val ROUTE_CASING = "raidos-route-casing"
private const val MARKERS = "raidos-markers"
private const val PADDING_PX = 120

// Home's search bar and chips, and Ride's turn card, sit over the top of the map.
private const val TOP_PADDING_PX = 420
private val INDIA = MlLatLng(22.0, 79.0)

/** The OSM map, drawn with MapLibre. */
object OsmMapSurface : MapSurface {
    @Composable
    override fun Map(content: MapContent, modifier: Modifier) {
        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val palette = LocalRaidPalette.current
        val style = remember(palette) { CompletableDeferred<Style>() }
        // The camera follows content until the rider zooms or pans; recentre hands it back.
        val auto = remember { mutableStateOf(true) }
        var recentred by remember { mutableIntStateOf(0) }
        var northUp by remember { mutableStateOf(false) }
        var followZoom by remember { mutableDoubleStateOf(FOLLOW_ZOOM) }
        val view =
            remember(palette) {
                MapLibre.getInstance(context.applicationContext)
                MapView(context).apply {
                    onCreate(null)
                    getMapAsync { map ->
                        map.uiSettings.isRotateGesturesEnabled = false
                        map.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) auto.value = false
                        }
                        map.setStyle(Style.Builder().fromUri(if (palette.dark) STYLE_DARK else STYLE_LIGHT)) { s ->
                            s.addSource(GeoJsonSource(ROUTES))
                            s.addSource(GeoJsonSource(MARKERS))
                            s.addImage(ICON_ME, symbol(context, palette.accent.toArgb(), ARROW, solid = true))
                            s.addImage(ICON_ME_STILL, symbol(context, palette.accent.toArgb(), DOT, solid = true))
                            s.addImage(ICON_BIKE, symbol(context, palette.secondary.toArgb(), BIKE, solid = false))
                            s.addLayer(
                                LineLayer(ROUTE_CASING, ROUTES).withProperties(
                                    PropertyFactory.lineColor(palette.surface.toArgb()),
                                    PropertyFactory.lineWidth(8f),
                                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                                ),
                            )
                            s.addLayer(
                                LineLayer(ROUTES, ROUTES).withProperties(
                                    PropertyFactory.lineColor(palette.accent.toArgb()),
                                    PropertyFactory.lineWidth(5f),
                                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                                ),
                            )
                            s.addLayer(
                                SymbolLayer(MARKERS, MARKERS).withProperties(
                                    PropertyFactory.iconImage(Expression.get(KIND)),
                                    PropertyFactory.iconRotate(Expression.get(BEARING)),
                                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                                    PropertyFactory.iconAllowOverlap(true),
                                    PropertyFactory.iconIgnorePlacement(true),
                                ),
                            )
                            style.complete(s)
                        }
                    }
                }
            }
        DisposableEffect(lifecycle, view) {
            val observer =
                LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> view.onStart()
                        Lifecycle.Event.ON_RESUME -> view.onResume()
                        Lifecycle.Event.ON_PAUSE -> view.onPause()
                        Lifecycle.Event.ON_STOP -> view.onStop()
                        else -> Unit
                    }
                }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                view.onStop()
                view.onDestroy()
            }
        }
        LaunchedEffect(content, style, auto.value, recentred, northUp, followZoom) {
            val s = style.await()
            // The view may already be destroyed when this resumes after leaving the screen.
            if (!s.isFullyLoaded) return@LaunchedEffect
            s.getSourceAs<GeoJsonSource>(ROUTES)?.setGeoJson(
                FeatureCollection.fromFeatures(
                    content.routes.filter {
                        it.size >= 2
                    }.map { r -> Feature.fromGeometry(LineString.fromLngLats(r.map(::point))) },
                ),
            )
            s.getSourceAs<GeoJsonSource>(MARKERS)?.setGeoJson(
                FeatureCollection.fromFeatures(symbols(content)),
            )
            if (auto.value) view.getMapAsync { map -> map.moveCamera(camera(content, northUp, followZoom)) }
        }
        val following = auto.value && content.followMe && content.me != null
        Box(modifier) {
            key(view) { AndroidView(factory = { view }, modifier = Modifier.fillMaxSize()) }
            MapControls(
                northUp = northUp,
                onZoom = { step ->
                    if (following) {
                        followZoom = (followZoom + step).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    } else {
                        auto.value = false
                        view.getMapAsync { it.animateCamera(CameraUpdateFactory.zoomBy(step)) }
                    }
                },
                onRecentre = {
                    auto.value = true
                    recentred++
                },
                onNorth = {
                    northUp = !northUp
                    if (!following) view.getMapAsync { it.animateCamera(CameraUpdateFactory.bearingTo(0.0)) }
                },
                // Bottom-right keeps clear of the overlays screens put at the top, such as search and the turn banner.
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            )
        }
    }
}

@Composable
private fun MapControls(
    northUp: Boolean,
    onZoom: (Double) -> Unit,
    onRecentre: () -> Unit,
    onNorth: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MapButton(RaidIcons.Plus, "Zoom in") { onZoom(1.0) }
        MapButton(RaidIcons.Minus, "Zoom out") { onZoom(-1.0) }
        MapButton(RaidIcons.Target, "Recentre", onClick = onRecentre)
        MapButton(RaidIcons.Compass, if (northUp) "Heading up" else "North up", active = northUp, onClick = onNorth)
    }
}

@Composable
private fun MapButton(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(44.dp)
            .clip(shape)
            .background(if (active) RaidColors.Accent else RaidColors.Surface)
            .border(1.dp, RaidColors.Outline, shape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (active) RaidColors.OnAccent else RaidColors.Text, modifier = Modifier.size(22.dp))
    }
}

private fun point(p: LatLng) = Point.fromLngLat(p.lng, p.lat)

private fun camera(content: MapContent, northUp: Boolean, followZoom: Double) = content.me?.takeIf {
    content.followMe
}?.let { me ->
    CameraUpdateFactory.newCameraPosition(
        CameraPosition.Builder()
            .target(MlLatLng(me.lat, me.lng))
            .zoom(followZoom)
            .bearing(if (northUp) 0.0 else content.meBearingDeg?.toDouble() ?: 0.0)
            .tilt(FOLLOW_TILT)
            .build(),
    )
} ?: (content.routes.flatten() + listOfNotNull(content.me, content.bike)).let { all ->
    when {
        all.isEmpty() -> CameraUpdateFactory.newLatLngZoom(INDIA, 3.5)

        all.distinct().size == 1 -> CameraUpdateFactory.newLatLngZoom(MlLatLng(all[0].lat, all[0].lng), 16.0)

        else -> CameraUpdateFactory.newLatLngBounds(
            LatLngBounds.Builder().includes(all.map { MlLatLng(it.lat, it.lng) }).build(),
            PADDING_PX,
            TOP_PADDING_PX,
            PADDING_PX,
            PADDING_PX,
        )
    }
}

private const val FOLLOW_ZOOM = 16.5
private const val MIN_ZOOM = 3.0
private const val MAX_ZOOM = 19.0
private const val FOLLOW_TILT = 45.0
private const val KIND = "kind"
private const val BEARING = "bearing"
private const val ICON_ME = "raidos-me"
private const val ICON_ME_STILL = "raidos-me-still"
private const val ICON_BIKE = "raidos-bike"
private const val ICON_DP = 34
private const val ARROW = "M12 3l7 18-7-4-7 4z"
private const val DOT = "M7 12a5 5 0 1 0 10 0a5 5 0 1 0 -10 0"
private const val WHEELS = "M3 17a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M15 17a3 3 0 1 0 6 0a3 3 0 1 0 -6 0"
private const val BIKE = "${WHEELS}M6 17l4-7h5l3 7M10 10L8 7H6M14 7h3"

private fun symbols(content: MapContent): List<Feature> = listOfNotNull(
    content.bike?.let { Feature.fromGeometry(point(it)).apply { addStringProperty(KIND, ICON_BIKE) } },
    content.me?.let {
        Feature.fromGeometry(point(it)).apply {
            addStringProperty(KIND, if (content.meBearingDeg == null) ICON_ME_STILL else ICON_ME)
            addNumberProperty(BEARING, content.meBearingDeg ?: 0f)
        }
    },
)

/** A round map symbol: a white ring, a coloured disc, and a white glyph drawn from 24-unit path data. */
private fun symbol(context: Context, fill: Int, glyph: String, solid: Boolean): Bitmap {
    val px = (ICON_DP * context.resources.displayMetrics.density).toInt()
    val bitmap = createBitmap(px, px)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    canvas.drawCircle(px / 2f, px / 2f, px / 2f, paint)
    paint.color = fill
    canvas.drawCircle(px / 2f, px / 2f, px / 2f - px * 0.09f, paint)
    paint.color = Color.WHITE
    paint.style = if (solid) Paint.Style.FILL else Paint.Style.STROKE
    paint.strokeWidth = 2.2f
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    canvas.translate(px * 0.2f, px * 0.2f)
    canvas.scale(px * 0.6f / 24f, px * 0.6f / 24f)
    canvas.drawPath(PathParser.createPathFromPathData(glyph), paint)
    return bitmap
}
