package dev.yantra.raidos.nav.osm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.yantra.raidos.core.designsystem.LocalRaidPalette
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface
import dev.yantra.raidos.core.model.LatLng
import kotlinx.coroutines.CompletableDeferred
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng as MlLatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

// OpenFreeMap: OSM vector tiles with no API key or usage limit; attribution is shown on the map.
private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"
private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/positron"
private const val ROUTES = "raidos-routes"
private const val MARKERS = "raidos-markers"
private const val PADDING_PX = 120
private val INDIA = MlLatLng(22.0, 79.0)

/** The OSM map, drawn with MapLibre. */
object OsmMapSurface : MapSurface {
    @Composable
    override fun Map(content: MapContent, modifier: Modifier) {
        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val palette = LocalRaidPalette.current
        val style = remember(palette) { CompletableDeferred<Style>() }
        val view =
            remember(palette) {
                MapLibre.getInstance(context.applicationContext)
                MapView(context).apply {
                    onCreate(null)
                    getMapAsync { map ->
                        map.uiSettings.isRotateGesturesEnabled = false
                        map.setStyle(Style.Builder().fromUri(if (palette.dark) STYLE_DARK else STYLE_LIGHT)) { s ->
                            s.addSource(GeoJsonSource(ROUTES))
                            s.addSource(GeoJsonSource(MARKERS))
                            s.addLayer(
                                LineLayer(ROUTES, ROUTES).withProperties(
                                    PropertyFactory.lineColor(palette.accent.toArgb()),
                                    PropertyFactory.lineWidth(4f),
                                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                                ),
                            )
                            s.addLayer(
                                CircleLayer(MARKERS, MARKERS).withProperties(
                                    PropertyFactory.circleColor(palette.secondary.toArgb()),
                                    PropertyFactory.circleRadius(8f),
                                    PropertyFactory.circleStrokeColor(palette.surface.toArgb()),
                                    PropertyFactory.circleStrokeWidth(2f),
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
        LaunchedEffect(content, style) {
            val s = style.await()
            s.getSourceAs<GeoJsonSource>(ROUTES)?.setGeoJson(
                FeatureCollection.fromFeatures(
                    content.routes.filter {
                        it.size >= 2
                    }.map { r -> Feature.fromGeometry(LineString.fromLngLats(r.map(::point))) },
                ),
            )
            s.getSourceAs<GeoJsonSource>(MARKERS)?.setGeoJson(
                FeatureCollection.fromFeatures(content.markers.map { Feature.fromGeometry(point(it)) }),
            )
            view.getMapAsync { map -> map.moveCamera(camera(content)) }
        }
        key(view) { AndroidView(factory = { view }, modifier = modifier) }
    }
}

private fun point(p: LatLng) = Point.fromLngLat(p.lng, p.lat)

private fun camera(content: MapContent) = (content.routes.flatten() + content.markers).let { all ->
    when {
        all.isEmpty() -> CameraUpdateFactory.newLatLngZoom(INDIA, 3.5)

        all.distinct().size == 1 -> CameraUpdateFactory.newLatLngZoom(MlLatLng(all[0].lat, all[0].lng), 16.0)

        else -> CameraUpdateFactory.newLatLngBounds(
            LatLngBounds.Builder().includes(all.map { MlLatLng(it.lat, it.lng) }).build(),
            PADDING_PX,
        )
    }
}
