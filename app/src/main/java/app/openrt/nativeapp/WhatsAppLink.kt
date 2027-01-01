package app.openrt.nativeapp

import java.net.URLEncoder
import java.text.Normalizer

/** Rascunho para o WhatsApp. Sem `phone`, o usuário escolhe o contato no próprio WhatsApp. */
internal data class WhatsAppDraft(val phone: String?, val text: String, val contact: String? = null) : java.io.Serializable {
    val url: String
        get() = "https://wa.me/${phone.orEmpty()}?text=" +
            URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}

internal const val WHATSAPP_LOG = "whatsapp:"

/** Botão exibido sob a resposta; `change` troca o número salvo do contato. */
data class WhatsAppAction(val label: String, val send: () -> Unit, val change: (() -> Unit)?)

// Sem pontos: evita ler CPF, valores e versões como telefone.
private val PHONE = Regex("(?<![\\w.,])\\+?\\(?\\d[\\d ()\\-]{8,}\\d(?!\\w|[.,]\\d)")
private val QUOTED = Regex("\"[^\"]*\"|“[^”]*”|(?<!\\w)'[^']*'(?!\\w)")
private val MARKS = Regex("\\p{M}+")
private val SPACES = Regex("\\s+")
private val FILLER = Regex("^((para|pra|pro|ao|a|o|meu|minha) )+")

internal fun whatsAppLog(contact: String, message: String) = "$WHATSAPP_LOG${contact.trim()}\u001F$message"

/** "Minha Mãe" e "mae" são o mesmo contato. */
internal fun aliasKey(name: String) = Normalizer.normalize(name.trim().lowercase(), Normalizer.Form.NFD)
    .replace(MARKS, "").replace(SPACES, " ").replace(FILLER, "")

/**
 * Um rascunho por destinatário (vale a última versão). O número nunca vem do modelo:
 * vem das mensagens do usuário (recentes primeiro) ou do que já foi salvo para o nome.
 */
internal fun whatsAppDrafts(toolLogs: List<String>, requests: List<String>, alias: (String) -> String?): List<WhatsAppDraft> {
    val calls = toolLogs.filter { it.startsWith(WHATSAPP_LOG) }.map { it.removePrefix(WHATSAPP_LOG) }
        .associateBy { aliasKey(it.substringBefore('\u001F', "")) }.values
    return calls.map { raw ->
        val contact = raw.substringBefore('\u001F', "").trim().takeIf { c -> c.any { it.isLetter() } }
        val text = raw.substringAfter('\u001F')
        val saved = contact?.let { alias(aliasKey(it)) }
        // Com vários destinatários não dá para saber de quem é um número solto.
        val phone = if (calls.size > 1) saved else {
            requests.getOrNull(0)?.let { phoneIn(it, text) }
                ?: saved
                ?: if (contact == null) requests.getOrNull(1)?.let { phoneIn(it, text) } else null
        }
        WhatsAppDraft(phone, text, contact)
    }
}

/** Ignora trechos entre aspas e números que fazem parte do texto (ex.: chave Pix). */
internal fun phoneIn(request: String, message: String = ""): String? {
    val body = message.filter { it.isDigit() }
    return PHONE.findAll(QUOTED.replace(request, " ")).firstNotNullOfOrNull { match ->
        val d = match.value.filter { it.isDigit() }
        when {
            d in body -> null
            match.value.startsWith("+") -> d.takeIf { it.length in 8..15 }
            // Sem "+": DDD + número do Brasil.
            d.length == 10 || d.length == 11 ->
                "55$d".takeIf { d[0] != '0' && d[1] != '0' && (d.length == 10 || d[2] == '9') }
            d.length in 12..13 && d.startsWith("55") -> d
            else -> null
        }
    }
}

/** Número vindo da agenda, que já é confiável. Sem DDD retorna null. */
internal fun contactNumber(raw: String): String? {
    val d = raw.filter { it.isDigit() }
    if (raw.trim().startsWith("+")) return d.takeIf { it.length in 8..15 }
    val n = d.trimStart('0')
    return when (n.length) {
        10, 11 -> "55$n"
        in 12..15 -> n
        else -> null
    }
}
