package dev.yantra.raidos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.yantra.raidos.core.designsystem.RaidOsTheme
import dev.yantra.raidos.service.ride.RideService

/** Single activity; every screen is a Compose destination in [RaidOsNavHost]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RideService.connect(this) // auto-connect on launch; a no-op until the bike is paired
        setContent {
            RaidOsTheme { RaidOsNavHost() }
        }
    }
}
