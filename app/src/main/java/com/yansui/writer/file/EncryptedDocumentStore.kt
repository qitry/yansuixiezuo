package com.yansui.writer.file

import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * In-place, password-protected document format.
 *
 * The original file name and extension stay in place, so a file manager still shows a `.md` file,
 * but its bytes are a small header plus AES-GCM ciphertext. The app recognises the magic and asks
 * for the password before decoding.
 *
 * A random data key encrypts the document. That key is wrapped twice: once with a key derived from
 * the user's password and once with a key derived from the device's emergency recovery code. The
 * recovery copy is what makes a forgotten password recoverable without storing the password.
 */
class EncryptedDocumentException : Exception("document is encrypted")

object EncryptedDocumentStore {

    private val MAGIC = byteArrayOf(
        'Y'.code.toByte(),
        'S'.code.toByte(),
        'E'.code.toByte(),
        'C'.code.toByte(),
        '1'.code.toByte(),
        0,
    )

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    fun encrypt(plain: ByteArray, password: String, recoveryCode: String): ByteArray {
        require(password.isNotBlank()) { "password must not be blank" }
        require(recoveryCode.isNotBlank()) { "recovery code must not be blank" }
        val random = SecureRandom()
        val passwordSalt = randomBytes(random, SALT_BYTES)
        val recoverySalt = randomBytes(random, SALT_BYTES)
        val passwordNonce = randomBytes(random, NONCE_BYTES)
        val recoveryNonce = randomBytes(random, NONCE_BYTES)
        val dataNonce = randomBytes(random, NONCE_BYTES)
        val dataKey = randomBytes(random, KEY_BYTES)
        val passwordKey = derive(password, passwordSalt)
        val recoveryKey = derive(recoveryCode, recoverySalt)
        val wrappedPassword = wrap(dataKey, passwordKey, passwordNonce)
        val wrappedRecovery = wrap(dataKey, recoveryKey, recoveryNonce)
        val ciphertext = aes(Cipher.ENCRYPT_MODE, dataKey, dataNonce).doFinal(plain)
        return ByteBuffer.allocate(
            MAGIC.size + SALT_BYTES + SALT_BYTES + NONCE_BYTES + NONCE_BYTES + NONCE_BYTES +
                WRAPPED_KEY_BYTES + WRAPPED_KEY_BYTES + ciphertext.size
        ).apply {
            put(MAGIC)
            put(passwordSalt)
            put(recoverySalt)
            put(passwordNonce)
            put(wrappedPassword)
            put(recoveryNonce)
            put(wrappedRecovery)
            put(dataNonce)
            put(ciphertext)
        }.array()
    }

    /** Returns null for a wrong password, a wrong recovery code, or a malformed file. */
    fun decrypt(
        bytes: ByteArray,
        password: String? = null,
        recoveryCode: String? = null,
    ): ByteArray? {
        if (!isEncrypted(bytes)) return null
        return runCatching {
            val buffer = ByteBuffer.wrap(bytes, MAGIC.size, bytes.size - MAGIC.size)
            val passwordSalt = ByteArray(SALT_BYTES).also(buffer::get)
            val recoverySalt = ByteArray(SALT_BYTES).also(buffer::get)
            val passwordNonce = ByteArray(NONCE_BYTES).also(buffer::get)
            val wrappedPassword = ByteArray(WRAPPED_KEY_BYTES).also(buffer::get)
            val recoveryNonce = ByteArray(NONCE_BYTES).also(buffer::get)
            val wrappedRecovery = ByteArray(WRAPPED_KEY_BYTES).also(buffer::get)
            val dataNonce = ByteArray(NONCE_BYTES).also(buffer::get)
            val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)

            val dataKey = password?.takeIf { it.isNotBlank() }?.let {
                unwrap(wrappedPassword, derive(it, passwordSalt), passwordNonce)
            } ?: recoveryCode?.takeIf { it.isNotBlank() }?.let {
                unwrap(wrappedRecovery, derive(it, recoverySalt), recoveryNonce)
            } ?: return@runCatching null

            aes(Cipher.DECRYPT_MODE, dataKey, dataNonce).doFinal(ciphertext)
        }.getOrNull()
    }

    fun newRecoveryCode(): String =
        UUID.randomUUID().toString().replace("-", "")

    private fun derive(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, ITERATIONS, KEY_BITS)
        // SHA-1 is the PBKDF2 PRF every supported Android version has. The file format has no
        // algorithm marker, so this must not vary by device.
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            .generateSecret(spec)
            .encoded
    }

    private fun wrap(key: ByteArray, kek: ByteArray, nonce: ByteArray): ByteArray =
        aes(Cipher.ENCRYPT_MODE, kek, nonce).doFinal(key)

    private fun unwrap(wrapped: ByteArray, kek: ByteArray, nonce: ByteArray): ByteArray =
        aes(Cipher.DECRYPT_MODE, kek, nonce).doFinal(wrapped)

    private fun aes(mode: Int, key: ByteArray, nonce: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        }

    private fun randomBytes(random: SecureRandom, count: Int): ByteArray =
        ByteArray(count).also(random::nextBytes)

    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BYTES = 32
    private const val TAG_BITS = 128
    private const val WRAPPED_KEY_BYTES = KEY_BYTES + TAG_BITS / 8
    private const val KEY_BITS = KEY_BYTES * 8
    private const val ITERATIONS = 120_000
}
