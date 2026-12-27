package dev.yantra.raidos.data.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Drive REST v3 calls on the hidden app folder.
 *
 * Args:
 *     token: An OAuth access token with the `drive.appdata` scope.
 */
class DriveRest(private val token: String) : Drive {
    override suspend fun list(prefix: String): List<DriveFile> {
        val out = ArrayList<DriveFile>()
        var page: String? = null
        do {
            val q = URLEncoder.encode("name contains '$prefix' and trashed = false", "UTF-8")
            val url = "$API/files?spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files(id,name)&q=$q" +
                (page?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
            val body = JSONObject(call("GET", url).decodeToString())
            val files = body.optJSONArray("files")
            for (i in 0 until (files?.length() ?: 0)) {
                val f = files!!.getJSONObject(i)
                // "contains" matches anywhere in the name; keep true prefixes only.
                if (f.getString("name").startsWith(prefix)) out += DriveFile(f.getString("id"), f.getString("name"))
            }
            page = body.optString("nextPageToken").takeIf { it.isNotEmpty() }
        } while (page != null)
        return out
    }

    override suspend fun download(id: String): ByteArray = call("GET", "$API/files/$id?alt=media")

    override suspend fun upload(name: String, bytes: ByteArray) {
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put("appDataFolder"))
        val boundary = "raidos" + System.nanoTime()
        val body = buildString {
            append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
            append(meta.toString())
            append("\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n")
        }.toByteArray() + bytes + "\r\n--$boundary--\r\n".toByteArray()
        call("POST", "$UPLOAD/files?uploadType=multipart&fields=id", body, "multipart/related; boundary=$boundary")
    }

    private suspend fun call(method: String, url: String, body: ByteArray? = null, type: String? = null): ByteArray =
        withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = TIMEOUT_MS
                c.readTimeout = TIMEOUT_MS
                c.setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", type)
                    c.setFixedLengthStreamingMode(body.size)
                    c.outputStream.use { it.write(body) }
                }
                val code = c.responseCode
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED) throw DriveAuthException()
                if (code !in 200..299) {
                    throw IOException("Drive $method $code: " + c.errorStream?.use { it.readBytes().decodeToString() })
                }
                c.inputStream.use { it.readBytes() }
            } finally {
                c.disconnect()
            }
        }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        const val TIMEOUT_MS = 30_000
    }
}

/** The access token was refused; the rider has to allow Drive again. */
class DriveAuthException : IOException("Drive access was revoked or expired")
