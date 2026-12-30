package com.example.msgtransfer.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.msgtransfer.data.api.HttpBotApi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * Downloads updates from the project server. Requests carry no token and no user data.
 * The network methods block: call them on an IO dispatcher.
 */
class UpdateClient(private val context: Context) {

    private val directory = File(context.cacheDir, "updates")

    val installedVersionName: String
        get() = packageInfo().versionName.orEmpty()

    /** Returns a newer release, or null if the app is up to date. */
    @Throws(IOException::class)
    fun findUpdate(): UpdateManifest? {
        val signature = get(MANIFEST_URL + ".sig", ::readSmall)
        val bytes = get(MANIFEST_URL, ::readSmall)
        val manifest = UpdateManifest.parseSigned(bytes, signature, UpdateKey.value, URL_PREFIX)
            ?: throw IOException("Invalid manifest")
        if (manifest.versionCode > PackageInfoCompat.getLongVersionCode(packageInfo())) {
            return manifest
        }
        // Also removes the APK of an update that has already been installed.
        directory.deleteRecursively()
        return null
    }

    /** Returns the APK only if its size and hash match the signed manifest. */
    @Throws(IOException::class)
    fun download(manifest: UpdateManifest, onProgress: (Int) -> Unit): File {
        directory.deleteRecursively()
        if (!directory.mkdirs()) throw IOException("No storage")
        val file = File(directory, "update.apk")
        var complete = false
        try {
            get(manifest.downloadUrl) { saveVerified(it, file, manifest, onProgress) }
            complete = true
        } finally {
            if (!complete) file.delete()
        }
        return file
    }

    /** Opens the system installer, which asks the user to confirm. */
    fun installIntent(apk: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(
            FileProvider.getUriForFile(context, "${context.packageName}.updates", apk),
            "application/vnd.android.package-archive",
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private fun saveVerified(
        input: InputStream,
        file: File,
        manifest: UpdateManifest,
        onProgress: (Int) -> Unit,
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        file.outputStream().use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > manifest.size) throw IOException("Unexpected size")
                digest.update(buffer, 0, read)
                output.write(buffer, 0, read)
                onProgress((total * 100 / manifest.size).toInt())
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (total != manifest.size || hash != manifest.sha256) throw IOException("Corrupted file")
    }

    private fun <T> get(url: String, read: (InputStream) -> T): T {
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
            return connection.inputStream.use(read)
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
        const val URL_PREFIX = HttpBotApi.BASE_URL + "/version/"
        const val MANIFEST_URL = URL_PREFIX + "manifest.json"
        const val TIMEOUT_MS = 30_000
        const val MAX_MANIFEST_BYTES = 64 * 1024
    }
}
