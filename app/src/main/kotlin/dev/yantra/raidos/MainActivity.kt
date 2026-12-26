package dev.yantra.raidos

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.google.android.play.core.splitcompat.SplitCompat
import dev.yantra.raidos.bridge.actions.AppFeature
import dev.yantra.raidos.bridge.sos.SosActivity
import dev.yantra.raidos.core.designsystem.AppearancePrefs
import dev.yantra.raidos.core.designsystem.RaidOsTheme
import dev.yantra.raidos.core.designsystem.isDark
import dev.yantra.raidos.service.ride.RideService

/** Single activity; every screen is a Compose destination in [RaidOsNavHost]. */
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        SplitCompat.installActivity(this) // resources of the Google provider module
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RideService.connect(this) // auto-connect on launch; a no-op until the bike is paired
        if (savedInstanceState == null) open(intent)
        setContent {
            val appearance by AppearancePrefs.state()
            val dark = isDark(appearance)
            // Status bar icons follow the app's own mode, which can differ from the phone's.
            LaunchedEffect(dark) {
                val bars = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            RaidOsTheme(dark) { RaidOsNavHost(feature.value) { feature.value = null } }
        }
    }

    private val feature = mutableStateOf<AppFeature?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    // SOS skips the app's screens, so its countdown starts at once even before setup is done.
    private fun open(intent: Intent?) {
        when (val f = AppFeature.from(intent)) {
            null -> Unit
            AppFeature.Sos -> SosActivity.start(this)
            else -> feature.value = f
        }
    }
}
