package com.example.mediscanai.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.example.mediscanai.core.AppError
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/** AES-256-GCM; output is IV followed by ciphertext and tag. */
internal object AesGcm {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun encrypt(key: SecretKey, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        return cipher.iv + cipher.doFinal(plain)
    }

    fun decrypt(key: SecretKey, data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES))
        return cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES)
    }
}

/**
 * Holds the random keys that protect the database and page images. They are stored only in
 * wrapped form; the wrapping key never leaves the Android Keystore.
 */
@Singleton
class KeyVault @Inject constructor(@param:ApplicationContext private val context: Context) {

    private val keys: ByteArray by lazy(::loadOrCreate)

    /** SQLCipher raw-key syntax. The key is already random, so password stretching isn't needed. */
    fun databaseKey(): ByteArray =
        keys.copyOfRange(0, KEY_BYTES).joinToString("", "x'", "'") { "%02x".format(it) }.toByteArray()

    fun fileKey(): SecretKey = SecretKeySpec(keys, KEY_BYTES, KEY_BYTES, "AES")

    private fun loadOrCreate(): ByteArray {
        val file = AtomicFile(File(context.noBackupFilesDir, "vault.key"))
        return try {
            if (file.baseFile.exists()) {
                AesGcm.decrypt(wrappingKey(), file.readFully())
            } else {
                val fresh = ByteArray(KEY_BYTES * 2).also(SecureRandom()::nextBytes)
                val wrapped = AesGcm.encrypt(wrappingKey(), fresh)
                val out = file.startWrite()
                try {
                    out.write(wrapped)
                    file.finishWrite(out)
                } catch (e: java.io.IOException) {
                    file.failWrite(out)
                    throw e
                }
                fresh
            }
        } catch (e: GeneralSecurityException) {
            throw AppError.Storage(e)
        } catch (e: java.io.IOException) {
            throw AppError.Storage(e)
        }
    }

    private fun wrappingKey(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BYTES * 8)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "mediscan_vault"
        const val KEY_BYTES = 32
    }
}
