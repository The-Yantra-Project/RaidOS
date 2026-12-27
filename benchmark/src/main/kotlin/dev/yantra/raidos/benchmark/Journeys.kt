package dev.yantra.raidos.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until

const val PACKAGE = "io.github.the_yantra_project.raidos"
private const val WAIT_MS = 5_000L

/** Opens each bottom tab once, the screens a rider sees on most launches. Inactive tabs are found by their label. */
fun MacrobenchmarkScope.visitTabs() {
    for (tab in listOf("Ride", "History", "Garage", "Settings", "Home")) {
        device.wait(Until.findObject(By.desc(tab)), WAIT_MS)?.click()
        device.waitForIdle()
    }
}
