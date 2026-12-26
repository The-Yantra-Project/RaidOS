package dev.yantra.raidos

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import com.google.android.play.core.splitcompat.SplitCompat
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
            RaidOsTheme(dark) { RaidOsNavHost() }
        }
    }
}
