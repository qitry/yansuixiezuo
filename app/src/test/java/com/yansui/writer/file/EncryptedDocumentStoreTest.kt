package com.yansui.writer.file

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncryptedDocumentStoreTest {

    @Test
    fun `password round trip keeps the bytes`() {
        val plain = "# 秘密\n\nonly for this device".toByteArray()
        val encrypted = EncryptedDocumentStore.encrypt(plain, "correct horse", "recovery-code")

        assertTrue(EncryptedDocumentStore.isEncrypted(encrypted))
        assertArrayEquals(
            plain,
            EncryptedDocumentStore.decrypt(encrypted, password = "correct horse")!!
        )
    }

    @Test
    fun `recovery code opens a file whose password was forgotten`() {
        val plain = "recoverable".toByteArray()
        val encrypted = EncryptedDocumentStore.encrypt(plain, "forgotten", "emergency-code")

        assertArrayEquals(
            plain,
            EncryptedDocumentStore.decrypt(encrypted, recoveryCode = "emergency-code")!!
        )
    }

    @Test
    fun `a wrong secret does not produce plaintext`() {
        val encrypted = EncryptedDocumentStore.encrypt("secret".toByteArray(), "right", "recovery")

        assertNull(EncryptedDocumentStore.decrypt(encrypted, password = "wrong"))
        assertNull(EncryptedDocumentStore.decrypt(encrypted, recoveryCode = "wrong"))
        assertFalse(EncryptedDocumentStore.isEncrypted("not encrypted".toByteArray()))
    }
}
