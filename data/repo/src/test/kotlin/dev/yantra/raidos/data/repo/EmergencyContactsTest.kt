package dev.yantra.raidos.data.repo

import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmergencyContactsTest {
    private val data = DataLayer(ApplicationProvider.getApplicationContext())

    @Test
    fun `contacts keep their order and names, and bare numbers keep known names`() = runBlocking {
        data.setEmergencyContacts(listOf("Asha" to "+91 98765 43210", "" to "9123456789", "Dup" to "9123456789"))
        assertEquals(
            listOf("Asha" to "+919876543210", "9123456789" to "9123456789"),
            data.emergencyContacts().map { it.name to it.phone },
        )

        data.setEmergencyPhones(listOf("9123456789", "+919876543210"))
        assertEquals(
            listOf("9123456789" to "9123456789", "Asha" to "+919876543210"),
            data.emergencyContacts().map { it.name to it.phone },
        )
        assertEquals(listOf("9123456789", "+919876543210"), data.emergencyPhones())
    }
}
