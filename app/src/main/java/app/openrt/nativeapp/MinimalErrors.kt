package app.openrt.nativeapp

import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

internal enum class ErrorSeverity { ERROR, WARNING, INFO }

internal data class MinimalError(
    val title: String,
    val hint: String = "",
    val technicalDetail: String = "",
    val canRetry: Boolean = false,
    val severity: ErrorSeverity = ErrorSeverity.ERROR
) {
    /** Compact single-line representation for notifications, toasts, and tight spaces. */
    val compactText: String
        get() = if (hint.isNotBlank()) "$title · $hint" else title
}

private val JSON_BLOB = Regex("""\{[\s\S]*\}""")
private val HTTP_CODE_REGEX = Regex("""\bHTTP\s+(\d{3})\b""", RegexOption.IGNORE_CASE)

/** Extracts a short readable message from a JSON error body when providers return raw JSON. */
internal fun extractProviderErrorHint(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val match = JSON_BLOB.find(trimmed)?.value ?: return null
    return runCatching {
        val obj = JSONObject(match)
        val nested = obj.optJSONObject("error")
        val candidate = nested?.optString("message")?.takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("message").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("detail").takeIf { it.isNotBlank() && it != "null" }
        candidate?.replace(Regex("""\s+"""), " ")?.trim()?.take(140)
    }.getOrNull()
}

/**
 * Converts exceptions and raw provider errors into clean, minimalist user-facing messages.
 * Raw JSON bodies, stack traces, and secrets are stripped from the visible message and stored
 * only (redacted) inside [MinimalError.technicalDetail].
 */
internal fun formatMinimalError(rawMessage: String, error: Throwable? = null): MinimalError {
    val raw = rawMessage.ifBlank { error?.message.orEmpty() }.trim()
    val http = (error as? HttpStatusException) ?: (error?.cause as? HttpStatusException)
    val parsedCode = http?.statusCode ?: HTTP_CODE_REGEX.find(raw)?.groupValues?.get(1)?.toIntOrNull()
    val lower = raw.lowercase()
    val redactedRaw = redactSecrets(raw)
    val detail = buildString {
        if (redactedRaw.isNotBlank()) append(redactedRaw.take(400))
        val inner = extractProviderErrorHint(raw)?.let(::redactSecrets)
        if (!inner.isNullOrBlank() && !contains(inner)) {
            if (isNotEmpty()) append(" — ")
            append(inner)
        }
    }

    if (lower.contains("geração interrompida") || lower.contains("resposta interrompida")) {
        return MinimalError(
            title = "Geração interrompida",
            hint = "Texto parcial salvo",
            technicalDetail = "",
            canRetry = false,
            severity = ErrorSeverity.INFO
        )
    }

    if (parsedCode == null && (lower.contains("chave ou número de cartão") || lower.contains("contains a key or card number"))) {
        return MinimalError(
            title = "Conteúdo sensível bloqueado",
            hint = "Remova a chave ou cartão",
            technicalDetail = detail,
            canRetry = false,
            severity = ErrorSeverity.WARNING
        )
    }

    if (parsedCode == null && (lower.contains("não posso ajudar a criar armas") || lower.contains("can't help create weapons"))) {
        return MinimalError(
            title = "Solicitação bloqueada",
            hint = "Conteúdo não permitido",
            technicalDetail = "",
            canRetry = false,
            severity = ErrorSeverity.WARNING
        )
    }

    if (lower.contains("configure ao menos uma chave") || lower.contains("configure ao menos uma api")) {
        return MinimalError(
            title = "Nenhuma chave configurada",
            hint = "Adicione em Ajustes",
            technicalDetail = detail,
            canRetry = false,
            severity = ErrorSeverity.WARNING
        )
    }

    if (lower.contains("provedor personalizado selecionado não existe")) {
        return MinimalError(
            title = "Provedor removido",
            hint = "Escolha outro modelo",
            technicalDetail = detail,
            canRetry = false,
            severity = ErrorSeverity.WARNING
        )
    }

    if (lower.contains("esse tipo de anexo exige")) {
        return MinimalError(
            title = "Anexo incompatível",
            hint = "Use Gemini ou OpenRouter",
            technicalDetail = detail,
            canRetry = false,
            severity = ErrorSeverity.WARNING
        )
    }

    if (lower.contains("tempo limite total do failover")) {
        return MinimalError(
            title = "Tempo esgotado",
            hint = "Nenhum provedor respondeu",
            technicalDetail = detail,
            canRetry = true
        )
    }

    if (error is UnknownHostException || error is ConnectException ||
        lower.contains("unable to resolve host") || lower.contains("failed to connect") ||
        lower.contains("falha de conexão")
    ) {
        return MinimalError(
            title = "Sem conexão",
            hint = "Verifique sua internet",
            technicalDetail = detail,
            canRetry = true
        )
    }

    if (error is SocketTimeoutException || lower.contains("timeout") || lower.contains("nenhum conteúdo recebido")) {
        return MinimalError(
            title = "Tempo esgotado",
            hint = "Servidor demorou a responder",
            technicalDetail = detail,
            canRetry = true
        )
    }

    if (parsedCode != null) {
        return when (parsedCode) {
            401 -> MinimalError("Chave inválida", "Confira em Ajustes", detail, canRetry = false)
            402 -> MinimalError("Sem créditos", "Saldo insuficiente", detail, canRetry = false)
            403 -> MinimalError("Acesso negado", "Permissão recusada", detail, canRetry = false)
            404 -> MinimalError("Modelo indisponível", "Troque o modelo", detail, canRetry = true)
            413 -> MinimalError("Conversa muito longa", "Reduza texto ou anexo", detail, canRetry = false)
            429 -> MinimalError("Limite atingido", "Aguarde alguns instantes", detail, canRetry = true, severity = ErrorSeverity.WARNING)
            400, 422 -> MinimalError("Pedido inválido", "Revise a mensagem", detail, canRetry = false)
            in 500..599 -> MinimalError("Provedor instável", "Tente novamente", detail, canRetry = true)
            else -> MinimalError("Erro $parsedCode", "Falha na resposta", detail, canRetry = true)
        }
    }

    if (lower.contains("limite temporário atingido")) {
        return MinimalError("Limite atingido", "Aguarde alguns instantes", detail, canRetry = true, severity = ErrorSeverity.WARNING)
    }
    if (lower.contains("chave inválida")) {
        return MinimalError("Chave inválida", "Confira em Ajustes", detail, canRetry = false)
    }
    if (lower.contains("crédito insuficiente") || lower.contains("quota")) {
        return MinimalError("Sem créditos", "Saldo insuficiente", detail, canRetry = false)
    }
    if (lower.contains("conexão encerrada antes da conclusão")) {
        return MinimalError("Resposta interrompida", "Conexão perdida", detail, canRetry = true)
    }
    if (lower.contains("url inválida") || lower.contains("somente urls https")) {
        return MinimalError("URL inválida", "Use https:// público", detail, canRetry = false, severity = ErrorSeverity.WARNING)
    }
    if (lower.contains("pesquisa indisponível")) {
        return MinimalError("Busca indisponível", "Tente em instantes", detail, canRetry = true, severity = ErrorSeverity.WARNING)
    }

    // Fallback: strip raw JSON/newlines/technical noise to a single crisp phrase.
    val cleaned = redactedRaw
        .replace(JSON_BLOB, "")
        .lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotBlank() }
        .orEmpty()
        .removePrefix("Erro:")
        .trim()
        .trimEnd('—', '-', ':')
        .trim()
    val safeTitle = if (cleaned.isNotBlank()) cleaned.take(64) else "Falha na operação"
    return MinimalError(
        title = safeTitle,
        hint = if (error is IOException) "Verifique e tente de novo" else "",
        technicalDetail = detail,
        canRetry = true
    )
}
