package com.bastion.kiosk.provision

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyFactory
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Bastion's one paired adb key (006 data-model.md StoredAdbKey, research R3). This reverses 003
 * R6: quiet and restore runs happen unattended, so the key has to outlive the setup screen.
 *
 * The RSA-2048 key is kept as PKCS#8 in `noBackupFilesDir/adb_key.bin`, encrypted with
 * AES-256-GCM under a non-exportable AndroidKeyStore key. The file holds `iv || ciphertext`.
 * Never exported, never backed up.
 */
class StoredAdbKey(context: Context) {
    private val file = File(context.applicationContext.noBackupFilesDir, FILE_NAME)

    fun exists(): Boolean = file.isFile

    /** The stored key with a fresh certificate, or null when there is none or it can't be read. */
    @Synchronized
    fun load(): AdbKeys? = runCatching { readKey()?.let(AdbKeys::fromPrivateKey) }.getOrNull()

    /** The stored key, made and stored first if there is none (setup only). */
    @Synchronized
    fun loadOrCreate(): AdbKeys {
        load()?.let { return it }
        val pair = AdbKeys.generateKeyPair()
        write(pair.private)
        return AdbKeys.fromPrivateKey(pair.private)
    }

    /** Forgets the key: when Bastion gives up device owner (research R2). */
    @Synchronized
    fun delete() {
        file.delete()
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private fun readKey(): PrivateKey? {
        if (!file.isFile) return null
        val bytes = file.readBytes()
        if (bytes.size <= IV_BYTES) return null
        val wrap = keyStore().getKey(ALIAS, null) as? SecretKey ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, wrap, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        }
        val pkcs8 = cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
    }

    private fun write(key: PrivateKey) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrapKey()) }
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unexpected IV size" }
        val sealed = cipher.doFinal(key.encoded)
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeBytes(iv + sealed)
        if (!tmp.renameTo(file)) {
            tmp.delete()
            error("Could not store the adb key")
        }
    }

    private fun wrapKey(): SecretKey {
        (keyStore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private companion object {
        const val FILE_NAME = "adb_key.bin"
        const val ALIAS = "bastion_adb_wrap"
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
