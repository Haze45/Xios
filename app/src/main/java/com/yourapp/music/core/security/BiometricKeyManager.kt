package com.yourapp.music.core.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BiometricKeyManager @Inject constructor() {

    companion object {
        private const val KEY_ALIAS = "xios_biometric_key"
        private const val ANDROID_KEYSTORE =
            "AndroidKeyStore"
        private const val TRANSFORMATION =
            "AES/GCM/NoPadding"
    }

    /**
     * Creates a new biometric-bound key.
     * Call this when the user enables biometric login.
     */
    fun createKey() {
        deleteKey()

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )

        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(
                KeyProperties.ENCRYPTION_PADDING_NONE
            )
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(
                -1
            )
        }

        keyGenerator.init(builder.build())
        keyGenerator.generateKey()
    }

    /**
     * Returns a cipher that requires biometric authentication
     * before its cryptographic operation can be used.
     *
     * Throws if the key is missing or has been invalidated.
     */
    fun createCipher(): Cipher {
        val keyStore =
            KeyStore.getInstance(ANDROID_KEYSTORE).apply {
                load(null)
            }

        val secretKey = keyStore.getKey(
            KEY_ALIAS,
            null
        ) as? SecretKey
            ?: throw IllegalStateException(
                "Biometric security key is missing."
            )

        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, secretKey)
        }
    }

    /**
     * Deletes the biometric key.
     */
    fun deleteKey() {
        val keyStore =
            KeyStore.getInstance(ANDROID_KEYSTORE).apply {
                load(null)
            }

        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }
}