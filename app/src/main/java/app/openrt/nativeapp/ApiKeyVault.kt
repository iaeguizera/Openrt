package app.openrt.nativeapp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Small encrypted-at-rest vault for provider credentials, backed by Android Keystore. */
internal class ApiKeyVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("openrt_secure", Context.MODE_PRIVATE)
    private val alias = "openrt.api.keys.v1"

    @Synchronized fun get(name: String): String {
        val encoded = prefs.getString(name, null) ?: return ""
        return try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            require(bytes.size > 12) { "Credencial criptografada inválida" }
            val iv = bytes.copyOfRange(0, 12)
            val ciphertext = bytes.copyOfRange(12, bytes.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            AppLog.e("Cofre", "Falha ao ler chave salva", e)
            ""
        }
    }

    @Synchronized fun put(name: String, value: String) {
        if (value.isBlank()) {
            prefs.edit().remove(name).apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString(name, Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit()) {
            "Não foi possível salvar a chave de API com segurança."
        }
    }

    @Synchronized fun getCustomKey(id: String): String = get("custom_key_${id.trim()}")

    @Synchronized fun putCustomKey(id: String, value: String) = put("custom_key_${id.trim()}", value)

    @Synchronized fun removeCustomKey(id: String) {
        prefs.edit().remove("custom_key_${id.trim()}").apply()
    }

    /** One-time migration from the legacy plaintext preferences. */
    @Synchronized fun migrateLegacy(context: Context) {
        val legacy = context.applicationContext.getSharedPreferences("openrt", Context.MODE_PRIVATE)
        val mapping = listOf("key", "groq_key", "cerebras_key", "gemini_key")
        val editor = legacy.edit()
        mapping.forEach { name ->
            val old = legacy.getString(name, null)
            if (!old.isNullOrBlank() && get(name).isBlank()) {
                val migrated = runCatching { put(name, old) }.isSuccess
                if (migrated) editor.remove(name)
            } else {
                editor.remove(name)
            }
        }
        editor.commit()
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }
}
