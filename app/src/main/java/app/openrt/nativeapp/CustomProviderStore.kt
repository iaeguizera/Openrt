package app.openrt.nativeapp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

internal data class CustomProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultModel: String
)

/**
 * Valida endpoints OpenAI-compatíveis customizados:
 * - Aceita HTTPS em qualquer host válido.
 * - Aceita HTTP apenas para endereços locais/LAN (Ollama, LM Studio, servidores domésticos).
 */
internal fun isValidCustomBaseUrl(rawUrl: String): Boolean {
    val cleaned = rawUrl.trim().trimEnd('/')
    if (cleaned.isBlank()) return false
    val uri = runCatching { URI(cleaned) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    val host = uri.host?.lowercase() ?: return false
    if (host.isBlank() || uri.userInfo != null || !uri.rawQuery.isNullOrEmpty() || !uri.rawFragment.isNullOrEmpty()) return false
    if (uri.port != -1 && uri.port !in 1..65535) return false
    return when (scheme) {
        "https" -> true
        "http" -> isLocalOrLanHost(host)
        else -> false
    }
}

internal fun isLocalOrLanHost(host: String): Boolean {
    val bare = host.removePrefix("[").removeSuffix("]").lowercase()
    val isIpv6Local = bare.contains(':') && (bare == "::1" || bare.startsWith("fe80:") || bare.startsWith("fc") || bare.startsWith("fd"))
    if (bare == "localhost" || bare == "127.0.0.1" || bare == "10.0.2.2" || bare.endsWith(".local") || isIpv6Local) {
        return true
    }
    val parts = bare.split('.')
    if (parts.size != 4) return false
    val octets = parts.map { it.toIntOrNull() ?: return false }
    if (octets.any { it !in 0..255 }) return false
    val (a, b) = octets[0] to octets[1]
    return a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
}

internal fun serializeCustomProviders(items: List<CustomProvider>): String {
    val arr = JSONArray()
    items.forEach { item ->
        arr.put(
            JSONObject()
                .put("id", item.id)
                .put("name", item.name)
                .put("baseUrl", item.baseUrl)
                .put("defaultModel", item.defaultModel)
        )
    }
    return arr.toString()
}

internal fun deserializeCustomProviders(json: String): List<CustomProvider> {
    val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            val name = obj.optString("name").trim()
            val baseUrl = obj.optString("baseUrl").trim().trimEnd('/')
            val defaultModel = obj.optString("defaultModel").trim()
            if (id.isNotBlank() && name.isNotBlank() && isValidCustomBaseUrl(baseUrl)) {
                add(CustomProvider(id, name, baseUrl, defaultModel))
            }
        }
    }
}

/**
 * Armazena provedores customizados compatíveis com OpenAI (DeepSeek, Mistral, Together, Ollama, LM Studio).
 * As chaves de API ficam cifradas no `ApiKeyVault` sob `custom_key_<id>`.
 */
internal class CustomProviderStore(
    context: Context,
    private val keyVault: ApiKeyVault
) {
    private val prefs = context.applicationContext.getSharedPreferences("openrt_custom_providers", Context.MODE_PRIVATE)

    fun list(): List<CustomProvider> =
        deserializeCustomProviders(prefs.getString("providers_json", "[]").orEmpty())

    fun addOrUpdate(name: String, baseUrl: String, defaultModel: String, apiKey: String, existingId: String? = null): CustomProvider {
        val cleanedUrl = baseUrl.trim().trimEnd('/')
        require(name.isNotBlank()) { "Informe um nome para o provedor." }
        require(isValidCustomBaseUrl(cleanedUrl)) {
            "URL inválida. Use HTTPS ou HTTP apenas para rede local (ex.: http://192.168.1.10:11434/v1)."
        }
        val id = existingId?.trim()?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val entry = CustomProvider(id, name.trim().take(40), cleanedUrl, defaultModel.trim().take(120))
        if (apiKey.isNotBlank()) {
            keyVault.putCustomKey(id, apiKey.trim())
        }
        val updated = list().filterNot { it.id == id } + entry
        prefs.edit().putString("providers_json", serializeCustomProviders(updated)).apply()
        return entry
    }

    fun remove(id: String) {
        val updated = list().filterNot { it.id == id }
        prefs.edit().putString("providers_json", serializeCustomProviders(updated)).apply()
        keyVault.removeCustomKey(id)
    }

    fun getKey(id: String): String = keyVault.getCustomKey(id)

    fun toProviderTarget(item: CustomProvider, effort: String? = null): ProviderTarget =
        ProviderTarget(
            label = "Custom · ${item.name}",
            baseUrl = item.baseUrl,
            key = getKey(item.id).ifBlank { "ollama" },
            model = item.defaultModel.ifBlank { "llama3.2" },
            effort = effort
        )
}
