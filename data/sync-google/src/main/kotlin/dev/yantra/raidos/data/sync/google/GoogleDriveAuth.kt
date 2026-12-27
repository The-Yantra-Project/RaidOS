package dev.yantra.raidos.data.sync.google

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import dev.yantra.raidos.data.sync.DriveAccess
import dev.yantra.raidos.data.sync.DriveAuthorizer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Asks Google Play services for access to the hidden Drive app folder only. Loaded by class name. */
class GoogleDriveAuth : DriveAuthorizer {
    override suspend fun access(context: Context): DriveAccess {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(APPDATA))).build()
        return try {
            toAccess(Identity.getAuthorizationClient(context).authorize(request).await())
        } catch (e: ApiException) {
            denied(e)
        }
    }

    override fun fromResult(context: Context, data: Intent?): DriveAccess = try {
        toAccess(Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data))
    } catch (e: ApiException) {
        denied(e)
    }

    private fun toAccess(r: AuthorizationResult): DriveAccess = when {
        r.hasResolution() -> DriveAccess.NeedsRider(r.pendingIntent!!)
        r.accessToken != null -> DriveAccess.Granted(r.accessToken!!)
        else -> DriveAccess.Denied("Google gave no token")
    }

    private fun denied(e: ApiException) = DriveAccess.Denied(
        when (e.statusCode) {
            CommonStatusCodes.CANCELED -> null

            CommonStatusCodes.DEVELOPER_ERROR ->
                "Google does not know this app (error 10). Add its Android OAuth client in Google Cloud."

            else -> "Google refused access: ${CommonStatusCodes.getStatusCodeString(e.statusCode)} (${e.statusCode})"
        },
    )

    private companion object {
        const val APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
}
