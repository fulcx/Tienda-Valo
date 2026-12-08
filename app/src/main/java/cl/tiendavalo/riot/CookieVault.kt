package cl.tiendavalo.riot

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Guarda las cookies de sesión de auth.riotgames.com cifradas con una clave del Android Keystore.
 * Nunca se guarda la contraseña: la app no la ve.
 * También guarda datos no secretos de la cuenta (PUUID, shard) para no pedirlos cada vez.
 */
class CookieVault(context: Context) {
    private val prefs = context.getSharedPreferences("sesion", Context.MODE_PRIVATE)

    fun save(cookies: String) {
        prefs.edit().putString(KEY_COOKIES, encrypt(cookies)).apply()
    }

    fun load(): String? = prefs.getString(KEY_COOKIES, null)?.let {
        runCatching { decrypt(it) }.getOrNull()
    }

    fun hasSession(): Boolean = prefs.contains(KEY_COOKIES)

    var puuid: String?
        get() = prefs.getString(KEY_PUUID, null)
        set(v) = prefs.edit().putString(KEY_PUUID, v).apply()

    var shard: String?
        get() = prefs.getString(KEY_SHARD, null)
        set(v) = prefs.edit().putString(KEY_SHARD, v).apply()

    var sessionExpiredNotified: Boolean
        get() = prefs.getBoolean(KEY_EXPIRED_NOTIFIED, false)
        set(v) = prefs.edit().putBoolean(KEY_EXPIRED_NOTIFIED, v).apply()

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(data, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val data = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = data.copyOfRange(0, 12)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data.copyOfRange(12, data.size)), Charsets.UTF_8)
    }

    private companion object {
        const val ALIAS = "tiendavalo_sesion"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_COOKIES = "cookies"
        const val KEY_PUUID = "puuid"
        const val KEY_SHARD = "shard"
        const val KEY_EXPIRED_NOTIFIED = "expirada_notificada"
    }
}
