package com.example.msgtransfer.update

import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import kotlin.io.encoding.Base64

/** Description of the latest release, published as `version/manifest.json`. */
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val downloadUrl: String,
    val size: Long,
    val sha256: String,
) {
    companion object {
        private const val MAX_APK_BYTES = 200L * 1024 * 1024
        private val SHA256_HEX = Regex("[0-9a-f]{64}")

        /**
         * Returns the manifest only if [signature] matches the exact [bytes] and every field is
         * valid. [urlPrefix] limits where the APK may be downloaded from.
         */
        fun parseSigned(
            bytes: ByteArray,
            signature: ByteArray,
            key: PublicKey,
            urlPrefix: String,
        ): UpdateManifest? {
            if (!isSignatureValid(bytes, signature, key)) return null
            return try {
                val json = JSONObject(String(bytes, Charsets.UTF_8))
                UpdateManifest(
                    versionCode = json.getLong("version_code"),
                    versionName = json.getString("version_name"),
                    downloadUrl = json.getString("download_url"),
                    size = json.getLong("size"),
                    sha256 = json.getString("sha256").lowercase(),
                ).takeIf {
                    it.versionCode > 0 &&
                        it.versionName.isNotBlank() &&
                        it.downloadUrl.startsWith(urlPrefix) &&
                        it.size in 1..MAX_APK_BYTES &&
                        SHA256_HEX.matches(it.sha256)
                }
            } catch (e: JSONException) {
                null
            }
        }

        private fun isSignatureValid(
            bytes: ByteArray,
            signature: ByteArray,
            key: PublicKey,
        ): Boolean = try {
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(bytes)
                verify(signature)
            }
        } catch (e: GeneralSecurityException) {
            false
        }
    }
}

/** Public half of the manifest signing key. The private key never leaves the release machine. */
object UpdateKey {
    private const val PUBLIC_KEY =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEILe74zHZF95jdpDijLH2lE5ddJQu" +
            "2CALFzQF/JTgPN1QVXkDOvS7nrejIOricItfkVFYexQ4KyCRszFMku9oqQ=="

    val value: PublicKey by lazy {
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(PUBLIC_KEY)))
    }
}
