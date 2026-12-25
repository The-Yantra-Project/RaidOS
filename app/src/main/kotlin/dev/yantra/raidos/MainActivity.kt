package dev.yantra.raidos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.yantra.raidos.core.designsystem.RaidOsTheme

/** Single activity; every screen is a Compose destination in [RaidOsNavHost]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            RaidOsTheme { RaidOsNavHost() }
        }
    }
}
