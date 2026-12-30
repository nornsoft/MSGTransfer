package com.example.msgtransfer.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

class UpdateManifestTest {

    private val keys = newKeys()

    @Test
    fun `valid signed manifest is parsed`() {
        val manifest = parse(json())
        assertEquals(UpdateManifest(2, "1.0.2", PREFIX + "app.apk", 100, HASH), manifest)
    }

    @Test
    fun `changed content is rejected`() {
        val signature = sign(json().toByteArray())
        val changed = json(versionCode = "3").toByteArray()
        assertNull(UpdateManifest.parseSigned(changed, signature, keys.public, PREFIX))
    }

    @Test
    fun `signature of another key is rejected`() {
        val bytes = json().toByteArray()
        assertNull(UpdateManifest.parseSigned(bytes, sign(bytes), newKeys().public, PREFIX))
    }

    @Test
    fun `malformed signature is rejected`() {
        val bytes = json().toByteArray()
        assertNull(UpdateManifest.parseSigned(bytes, ByteArray(0), keys.public, PREFIX))
        assertNull(UpdateManifest.parseSigned(bytes, ByteArray(71), keys.public, PREFIX))
    }

    @Test
    fun `signed manifest with invalid fields is rejected`() {
        assertNull(parse(json(versionCode = "0")))
        assertNull(parse(json(url = "http://example.com/version/app.apk")))
        assertNull(parse(json(url = "https://example.com.evil.test/version/app.apk")))
        assertNull(parse(json(size = "0")))
        assertNull(parse(json(size = "999999999999")))
        assertNull(parse(json(sha256 = "abc")))
        assertNull(parse("{}"))
        assertNull(parse("not json"))
    }

    /** Catches a mismatch between the embedded key and the key used to sign releases. */
    @Test
    fun `local release manifest matches the embedded key`() {
        val manifest = File("../version/manifest.json")
        val signature = File("../version/manifest.json.sig")
        assumeTrue(manifest.exists() && signature.exists())
        assertNotNull(
            UpdateManifest.parseSigned(
                manifest.readBytes(),
                signature.readBytes(),
                UpdateKey.value,
                "https://superbot.filesdriver.ru/version/",
            )
        )
    }

    private fun parse(text: String): UpdateManifest? {
        val bytes = text.toByteArray()
        return UpdateManifest.parseSigned(bytes, sign(bytes), keys.public, PREFIX)
    }

    private fun sign(bytes: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(keys.private)
        update(bytes)
        sign()
    }

    private fun newKeys(): KeyPair = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    private fun json(
        versionCode: String = "2",
        url: String = PREFIX + "app.apk",
        size: String = "100",
        sha256: String = HASH,
    ) = """{"version_code":$versionCode,"version_name":"1.0.2","download_url":"$url",""" +
        """"size":$size,"sha256":"$sha256"}"""

    private companion object {
        const val PREFIX = "https://example.com/version/"
        val HASH = "a".repeat(64)
    }
}
