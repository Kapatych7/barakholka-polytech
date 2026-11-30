package ru.mospolytech.barakholka.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Session(val userId: Int, val token: String)

class SessionStore(context: Context) {
    private val settings = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val active = MutableStateFlow(restore())
    val session = active.asStateFlow()

    @Synchronized
    fun save(auth: AuthResult) {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val payload = JSONObject().put("id", auth.user.id).put("token", auth.accessToken)
        val persisted = encode(cipher.iv) + ":" + encode(cipher.doFinal(payload.toString().toByteArray()))
        settings.edit().putString("encrypted", persisted).apply()
        active.value = Session(auth.user.id, auth.accessToken)
    }

    @Synchronized
    fun clear() {
        settings.edit().remove("encrypted").apply()
        active.value = null
    }

    @Synchronized
    fun invalidate(token: String) {
        if (active.value?.token == token) clear()
    }

    private fun restore(): Session? = runCatching {
        val encrypted = settings.getString("encrypted", null) ?: return null
        val (iv, data) = encrypted.split(':', limit = 2)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        val payload = JSONObject(String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP))))
        Session(payload.getInt("id"), payload.getString("token"))
    }.getOrElse {
        settings.edit().remove("encrypted").apply()
        null
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val parameters = KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(parameters)
            generateKey()
        }
    }

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private companion object {
        const val KEY_ALIAS = "barakholka_session"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}
