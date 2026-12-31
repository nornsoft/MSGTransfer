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
        assertEquals(UpdateManifest(2, "1.0.2"), manifest)
    }

    @Test
    fun `changed content is rejected`() {
        val signature = sign(json().toByteArray())
        val changed = json(versionCode = "3").toByteArray()
        assertNull(UpdateManifest.parseSigned(changed, signature, keys.public))
    }

    @Test
    fun `signature of another key is rejected`() {
        val bytes = json().toByteArray()
        assertNull(UpdateManifest.parseSigned(bytes, sign(bytes), newKeys().public))
    }

    @Test
    fun `malformed signature is rejected`() {
        val bytes = json().toByteArray()
        assertNull(UpdateManifest.parseSigned(bytes, ByteArray(0), keys.public))
        assertNull(UpdateManifest.parseSigned(bytes, ByteArray(71), keys.public))
    }

    @Test
    fun `signed manifest with invalid fields is rejected`() {
        assertNull(parse(json(versionCode = "0")))
        assertNull(parse(json(versionName = " ")))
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
            )
        )
    }

    private fun parse(text: String): UpdateManifest? {
        val bytes = text.toByteArray()
        return UpdateManifest.parseSigned(bytes, sign(bytes), keys.public)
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

    private fun json(versionCode: String = "2", versionName: String = "1.0.2") =
        """{"version_code":$versionCode,"version_name":"$versionName","size":100}"""
}
