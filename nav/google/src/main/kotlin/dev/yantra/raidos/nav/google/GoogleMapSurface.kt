package dev.yantra.raidos.nav.google

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.libraries.navigation.NavigationView
import dev.yantra.raidos.core.map.MapContent
import dev.yantra.raidos.core.map.MapSurface

/** Google's navigation map: route, traffic, its own turn header and the rider's position. */
internal object GoogleMapSurface : MapSurface {
    // shortcut: draws no MapContent (parked bike, ride tracks); add markers through getMapAsync if Home needs them.
    @Composable
    override fun Map(content: MapContent, modifier: Modifier) {
        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val view = remember { NavigationView(context).apply { onCreate(null) } }
        DisposableEffect(lifecycle, view) {
            var state = Lifecycle.State.CREATED
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> view.onStart()
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    Lifecycle.Event.ON_STOP -> view.onStop()
                    else -> {}
                }
                state = event.targetState
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                // The view must walk down the lifecycle itself when it leaves the screen first.
                if (state.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
                if (state.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
                view.onDestroy()
            }
        }
        AndroidView(factory = { view }, modifier = modifier)
    }
}
