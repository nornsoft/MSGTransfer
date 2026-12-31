package com.example.msgtransfer.update

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import com.example.msgtransfer.data.api.HttpBotApi
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Checks whether a newer version has been published. Never downloads or installs an APK.
 * Requests carry no token and no user data.
 */
class UpdateClient(private val context: Context) {

    val installedVersionName: String
        get() = packageInfo().versionName.orEmpty()

    /**
     * Returns a newer release, or null if the app is up to date.
     * Blocks: call it on an IO dispatcher.
     */
    @Throws(IOException::class)
    fun findUpdate(): UpdateManifest? {
        val signature = get("$MANIFEST_URL.sig")
        val bytes = get(MANIFEST_URL)
        val manifest = UpdateManifest.parseSigned(bytes, signature, UpdateKey.value)
            ?: throw IOException("Invalid manifest")
        return manifest.takeIf {
            it.versionCode > PackageInfoCompat.getLongVersionCode(packageInfo())
        }
    }

    private fun get(url: String): ByteArray {
        val connection = (URL(url).openConnection() as HttpsURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            useCaches = false
            instanceFollowRedirects = false
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            return connection.inputStream.use(::readSmall)
        } finally {
            connection.disconnect()
        }
    }

    private fun readSmall(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) return out.toByteArray()
            out.write(buffer, 0, read)
            if (out.size() > MAX_MANIFEST_BYTES) throw IOException("Response is too large")
        }
    }

    private fun packageInfo() = context.packageManager.getPackageInfo(context.packageName, 0)

    private companion object {
        const val MANIFEST_URL = HttpBotApi.BASE_URL + "/version/manifest.json"
        const val TIMEOUT_MS = 30_000
        const val MAX_MANIFEST_BYTES = 64 * 1024
    }
}
