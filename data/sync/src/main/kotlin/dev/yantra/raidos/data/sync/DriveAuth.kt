package dev.yantra.raidos.data.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** A Drive token, a screen the rider must see first (account pick, consent), or a refusal. */
sealed interface DriveAccess {
    data class Granted(val token: String) : DriveAccess

    data class NeedsRider(val intent: PendingIntent) : DriveAccess

    /** Access was not given; [reason] is null when the rider simply backed out. */
    data class Denied(val reason: String?) : DriveAccess
}

/** Gets Drive tokens for the hidden app folder. Only the full APK has one: it needs Google Play services. */
interface DriveAuthorizer {
    /**
     * Gets a token; silent once the rider has allowed access, so it also works in the background.
     *
     * Raises:
     *     Exception: Play services could not be reached.
     */
    suspend fun access(context: Context): DriveAccess

    /** Reads what the screen from [DriveAccess.NeedsRider] returned. */
    fun fromResult(context: Context, data: Intent?): DriveAccess
}

/** Finds the [DriveAuthorizer] this APK was built with. */
object DriveAuth {
    private const val IMPL = "dev.yantra.raidos.data.sync.google.GoogleDriveAuth"

    /** The authorizer, or null in the free APK. */
    val authorizer: DriveAuthorizer? by lazy {
        runCatching { Class.forName(IMPL).getDeclaredConstructor().newInstance() as DriveAuthorizer }.getOrNull()
    }
}
