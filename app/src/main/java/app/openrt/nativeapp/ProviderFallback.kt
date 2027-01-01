package app.openrt.nativeapp

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

internal const val OPENROUTER_BASE_URL = "https://openrouter.ai/api/v1"
internal const val GROQ_BASE_URL = "https://api.groq.com/openai/v1"
internal const val CEREBRAS_BASE_URL = "https://api.cerebras.ai/v1"
internal const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/openai"

internal const val DEFAULT_GROQ_MODEL = "openai/gpt-oss-120b"
internal const val DEFAULT_CEREBRAS_MODEL = "gpt-oss-120b"
internal const val DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"

private const val MODEL_CACHE_TTL_MS = 10 * 60 * 1000L
internal const val FAILOVER_BUDGET_PADRAO_MS = 45_000L
internal const val FAILOVER_MAX_RETRIES_TRANSITORIO = 0
internal const val FAILOVER_BACKOFF_BASE_MS = 150L
internal const val FAILOVER_BACKOFF_MAX_MS = 1_000L
internal const val CIRCUIT_BREAKER_LIMITE_FALHAS = 3
internal const val CIRCUIT_BREAKER_COOLDOWN_MS = 60_000L
internal const val AVISO_DEDUP_JANELA_MS = 10_000L

/** First-token deadline: fast mode gets a short window; deliberate reasoning gets more time. */
internal fun firstTokenTimeoutMs(effort: String?): Long = when (effort) {
    "low" -> 12_000L
    "high" -> 35_000L
    else -> 17_000L
}

/** Keeps the chosen primary route, then ranks only backups by their observed latency. */
internal fun ordenarRotasAlternativasPorLatencia(
    rotas: List<ProviderTarget>,
    latenciaMediaMs: (String) -> Long?
): List<ProviderTarget> {
    if (rotas.size < 3) return rotas
    val primaria = rotas.first()
    val alternativas = rotas.drop(1).withIndex().sortedWith(
        compareBy<IndexedValue<ProviderTarget>> { latenciaMediaMs(it.value.label) ?: Long.MAX_VALUE }
            .thenBy { it.index }
    ).map { it.value }
    return listOf(primaria) + alternativas
}

private val NON_CHAT_KEYWORDS = listOf(
    "whisper", "tts", "orpheus", "playai", "guard", "safeguard",
    "moderation", "embed", "rerank", "audio", "transcri",
    "imagen", "veo", "lyria", "aqa", "robotics", "bison", "gecko", "learnlm"
)

private val PREFERRED_MODEL_ORDER = listOf(
    "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite",
    "gemini-3.1-flash-lite", "gemini-2.5-flash-lite",
    "openai/gpt-oss-120b", "gpt-oss-120b", "qwen/qwen3.8-27b", "qwen-3",
    "openai/gpt-oss-20b", "gpt-oss-20b"
)

/** Grupos de modelos equivalentes usados para expandir o fallback dentro/entre provedores. */
internal val GRUPOS_MODELOS_EQUIVALENTES: List<List<String>> = listOf(
    listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite"),
    listOf("openai/gpt-oss-120b", "gpt-oss-120b", "qwen/qwen3.8-27b"),
    listOf("openai/gpt-oss-20b", "gpt-oss-20b"),
    listOf("gpt-4o", "claude-sonnet", "gemini-pro")
)

/** Classificação semântica das falhas para decidir entre retry, troca de modelo, troca de provedor ou abortar. */
internal enum class FailoverErrorKind {
    TRANSITORIO,
    AUTENTICACAO_QUOTA,
    MODELO_INDISPONIVEL,
    PAYLOAD_VALIDACAO,
    FATAL_DESCONHECIDO
}

/** Registro estruturado de cada tentativa executada pelo motor de failover. */
internal data class FailoverTraceEntry(
    val provedor: String,
    val modelo: String,
    val tipoErro: FailoverErrorKind?,
    val duracaoMs: Long,
    val decisao: String,
    val detalhe: String = ""
)

/** Resultado do motor de failover com trace opcional de observabilidade. */
internal data class FailoverOutcome<T>(
    val resultado: T,
    val trace: List<FailoverTraceEntry> = emptyList()
)

/** Erro lançado quando o orçamento total de tempo do failover é esgotado. */
internal class FailoverBudgetExceededException(
    val tentativas: List<FailoverTraceEntry>,
    mensagem: String
) : IOException(mensagem)

/**
 * Classifica o erro para orientar o failover:
 * - TRANSITORIO: timeout, rede, 429, 5xx -> retry com backoff exponencial + jitter.
 * - AUTENTICACAO_QUOTA: 401, 402, 403 ou quota esgotada -> pula imediatamente para próximo provedor.
 * - MODELO_INDISPONIVEL: 404 ou modelo desativado -> troca para próximo modelo no mesmo provedor.
 * - PAYLOAD_VALIDACAO: 400 genérico, 413, 422 ou contexto excedido -> aborta sem repetir o mesmo payload.
 * - FATAL_DESCONHECIDO: registra e segue para o próximo provedor uma única vez.
 */
internal fun classificarErroFailover(error: Throwable): FailoverErrorKind {
    val http = (error as? HttpStatusException) ?: (error.cause as? HttpStatusException)
    val msg = (http?.message ?: error.message).orEmpty().lowercase()

    if (http != null) {
        return when {
            http.statusCode in listOf(401, 402, 403) -> FailoverErrorKind.AUTENTICACAO_QUOTA
            http.statusCode == 429 -> FailoverErrorKind.TRANSITORIO
            http.statusCode in 500..599 -> FailoverErrorKind.TRANSITORIO
            http.statusCode == 404 -> FailoverErrorKind.MODELO_INDISPONIVEL
            http.statusCode == 400 && (
                "decommissioned" in msg || "model_not_found" in msg ||
                    "does not exist" in msg || "not found" in msg ||
                    "does not support chat" in msg || "model_terms_required" in msg ||
                    "requires terms" in msg || "deprecated" in msg
                ) -> FailoverErrorKind.MODELO_INDISPONIVEL
            http.statusCode in listOf(400, 413, 422) -> FailoverErrorKind.PAYLOAD_VALIDACAO
            else -> FailoverErrorKind.FATAL_DESCONHECIDO
        }
    }

    if ("quota" in msg && ("exceeded" in msg || "esgotada" in msg || "insufficient" in msg)) {
        return FailoverErrorKind.AUTENTICACAO_QUOTA
    }
    if ("invalid api key" in msg || "chave inválida" in msg || "unauthorized" in msg) {
        return FailoverErrorKind.AUTENTICACAO_QUOTA
    }
    if ("context length" in msg || "context_length" in msg || "too many tokens" in msg) {
        return FailoverErrorKind.PAYLOAD_VALIDACAO
    }
    if (error is SocketTimeoutException || error is IOException) {
        return FailoverErrorKind.TRANSITORIO
    }
    return FailoverErrorKind.FATAL_DESCONHECIDO
}

internal fun resumirMotivoErro(error: Throwable, tipo: FailoverErrorKind): String {
    val http = (error as? HttpStatusException) ?: (error.cause as? HttpStatusException)
    if (http != null) {
        return when (http.statusCode) {
            401, 403 -> "autenticação (HTTP ${http.statusCode})"
            402 -> "créditos/quota (HTTP 402)"
            404 -> "modelo não encontrado (HTTP 404)"
            413 -> "payload muito grande (HTTP 413)"
            429 -> "limite de taxa (HTTP 429)"
            in 500..599 -> "erro no servidor (HTTP ${http.statusCode})"
            else -> "HTTP ${http.statusCode}"
        }
    }
    return when {
        error is SocketTimeoutException -> "timeout"
        tipo == FailoverErrorKind.AUTENTICACAO_QUOTA -> "autenticação/quota"
        tipo == FailoverErrorKind.PAYLOAD_VALIDACAO -> "payload inválido"
        tipo == FailoverErrorKind.TRANSITORIO -> "falha temporária de rede"
        else -> (error.message?.lineSequence()?.firstOrNull()?.take(60)).orEmpty().ifBlank { "erro inesperado" }
    }
}

/** Calcula backoff exponencial com jitter respeitando `Retry-After` quando informado. */
internal fun calcularBackoffMs(
    tentativa: Int,
    retryAfterMs: Long? = null,
    baseMs: Long = FAILOVER_BACKOFF_BASE_MS,
    maxMs: Long = FAILOVER_BACKOFF_MAX_MS,
    jitterMs: Long = Random.nextLong(0L, 250L)
): Long {
    if (retryAfterMs != null && retryAfterMs > 0L) {
        return min(retryAfterMs, maxMs * 2)
    }
    val exp = (baseMs * 2.0.pow((tentativa - 1).coerceAtLeast(0))).toLong()
    return min(exp, maxMs) + jitterMs.coerceAtLeast(0L)
}

/** Retorna modelos equivalentes para fallback no mesmo grupo sem duplicar o modelo original. */
internal fun expandirModelosEquivalentes(modelo: String): List<String> {
    val limpo = modelo.trim()
    if (limpo.isBlank()) return emptyList()
    val grupo = GRUPOS_MODELOS_EQUIVALENTES.firstOrNull { g ->
        g.any { it.equals(limpo, ignoreCase = true) || limpo.contains(it, ignoreCase = true) }
    } ?: return emptyList()
    return grupo.filterNot { it.equals(limpo, ignoreCase = true) }
}

/**
 * Circuit breaker em memória por provedor:
 * - Após `limiteFalhas` falhas consecutivas, entra em cooldown por `cooldownMs`.
 * - Enquanto aberto, provedores saudáveis têm prioridade na fila.
 * - Após o cooldown, permite tentativa semi-aberta; sucesso fecha e zera falhas.
 */
internal class ProviderCircuitBreaker(
    private val limiteFalhas: Int = CIRCUIT_BREAKER_LIMITE_FALHAS,
    private val cooldownMs: Long = CIRCUIT_BREAKER_COOLDOWN_MS,
    private val relogioMs: () -> Long = System::currentTimeMillis
) {
    private data class Estado(var falhas: Int = 0, var abertoAteMs: Long = 0L)
    private val estados = ConcurrentHashMap<String, Estado>()

    fun estaAberto(provedor: String): Boolean {
        val st = estados[provedor] ?: return false
        return st.abertoAteMs > relogioMs()
    }

    fun registrarSucesso(provedor: String) {
        estados.remove(provedor)
    }

    fun resetAll() {
        estados.clear()
    }

    fun registrarFalha(provedor: String, cooldownOverrideMs: Long? = null): Boolean {
        val st = estados.computeIfAbsent(provedor) { Estado() }
        synchronized(st) {
            st.falhas++
            val abrir = st.falhas >= limiteFalhas || (cooldownOverrideMs != null && cooldownOverrideMs > 0L)
            if (abrir) {
                val pausa = (cooldownOverrideMs ?: cooldownMs).coerceAtLeast(1_000L)
                st.abertoAteMs = relogioMs() + pausa
            }
            return abrir
        }
    }

    fun ordenarPorSaude(rotas: List<ProviderTarget>): List<ProviderTarget> =
        rotas.sortedBy { if (estaAberto(it.label)) 1 else 0 }
}

/** Deduplica avisos idênticos consecutivos dentro de uma janela curta para evitar spam na UI. */
internal class DeduplicadorAvisos(
    private val janelaMs: Long = AVISO_DEDUP_JANELA_MS,
    private val relogioMs: () -> Long = System::currentTimeMillis
) {
    private var ultimoTexto: String? = null
    private var ultimoInstanteMs: Long = 0L

    @Synchronized
    fun deveEmitir(texto: String): Boolean {
        val agora = relogioMs()
        if (texto == ultimoTexto && (agora - ultimoInstanteMs) < janelaMs) {
            return false
        }
        ultimoTexto = texto
        ultimoInstanteMs = agora
        return true
    }
}

/**
 * Motor sequencial de failover inteligente:
 * - Classifica erros (transitório, auth/quota, modelo indisponível, payload, fatal).
 * - Faz retry com backoff exponencial + jitter (respeitando `Retry-After`) para transitórios.
 * - Pula imediatamente para o próximo provedor em erros de autenticação/quota.
 * - Aborta com erro claro em erros de payload/validação (sem repetir payload inválido).
 * - Respeita orçamento total de tempo (`budgetMs`) e circuit breaker por provedor.
 * - Emite avisos curtos e deduplicados de forma não-bloqueante.
 * - Registra trace estruturado de cada tentativa.
 */
internal suspend fun <T> executarComFailover(
    rotas: List<ProviderTarget>,
    budgetMs: Long = FAILOVER_BUDGET_PADRAO_MS,
    maxRetriesTransitorio: Int = FAILOVER_MAX_RETRIES_TRANSITORIO,
    maxModelosPorProvedor: Int = 4,
    circuitBreaker: ProviderCircuitBreaker = ProviderCompat.circuitBreaker,
    deduplicador: DeduplicadorAvisos = DeduplicadorAvisos(),
    relogioMs: () -> Long = System::currentTimeMillis,
    aguardarMs: suspend (Long) -> Unit = { delay(it) },
    onAviso: (String) -> Unit = {},
    resolverModelos: suspend (ProviderTarget) -> List<String> = { listOf(it.model) },
    onSucesso: (ProviderTarget, String) -> Unit = { _, _ -> },
    podeAvancar: () -> Boolean = { true },
    executar: suspend (ProviderTarget) -> T
): FailoverOutcome<T> {
    val trace = mutableListOf<FailoverTraceEntry>()
    val inicioMs = relogioMs()
    val prazoMs = inicioMs + budgetMs.coerceAtLeast(1L)
    val ordenadas = circuitBreaker.ordenarPorSaude(rotas)

    fun emitirAviso(atual: String, proximo: String) {
        // O detalhe técnico permanece no trace; a interface mostra somente o estado essencial.
        val msg = if (atual == proximo) "Reconectando · $proximo" else "Alternando · $proximo"
        if (deduplicador.deveEmitir(msg)) runCatching { onAviso(msg) }
    }

    fun verificarBudget() {
        if (relogioMs() >= prazoMs) {
            val resumo = trace.joinToString("\n") {
                "- ${it.provedor}/${it.modelo} (${it.tipoErro ?: "OK"}, ${it.duracaoMs} ms): ${it.decisao}"
            }
            throw FailoverBudgetExceededException(
                trace.toList(),
                "Tempo limite total do failover esgotado (${budgetMs} ms). Tentativas:\n$resumo"
            )
        }
    }

    var ultimoErro: Throwable? = null

    for ((idxProvedor, baseTarget) in ordenadas.withIndex()) {
        verificarBudget()
        val resolvidos = resolverModelos(baseTarget).filter { it.isNotBlank() }
        val baseParaEquivalentes = baseTarget.model.ifBlank { resolvidos.firstOrNull().orEmpty() }
        val modelosCandidatos = buildList {
            addAll(resolvidos)
            if (!baseTarget.isOpenRouter && baseParaEquivalentes.isNotBlank()) {
                addAll(expandirModelosEquivalentes(baseParaEquivalentes))
            }
        }.distinct().take(maxModelosPorProvedor.coerceAtLeast(1))

        val filaModelos = if (modelosCandidatos.isEmpty()) listOf(baseTarget.model) else modelosCandidatos
        val proximoProvedor = ordenadas.getOrNull(idxProvedor + 1)?.label

        modeloLoop@ for ((idxModelo, modeloAtual) in filaModelos.withIndex()) {
            val target = baseTarget.copy(model = modeloAtual)
            val proximoModelo = filaModelos.getOrNull(idxModelo + 1)
            var retries = 0

            while (true) {
                verificarBudget()
                val inicioTentativa = relogioMs()
                try {
                    val resultado = executar(target)
                    val duracao = (relogioMs() - inicioTentativa).coerceAtLeast(0L)
                    circuitBreaker.registrarSucesso(target.label)
                    trace += FailoverTraceEntry(target.label, modeloAtual, null, duracao, "sucesso")
                    onSucesso(target, modeloAtual)
                    return FailoverOutcome(resultado, trace.toList())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Com resposta parcial já exibida, repetir em outra rota duplicaria texto e ferramentas.
                    if (!podeAvancar()) throw e
                    val duracao = (relogioMs() - inicioTentativa).coerceAtLeast(0L)
                    val tipo = classificarErroFailover(e)
                    val motivo = resumirMotivoErro(e, tipo)
                    val http = (e as? HttpStatusException) ?: (e.cause as? HttpStatusException)
                    ultimoErro = e

                    when (tipo) {
                        FailoverErrorKind.PAYLOAD_VALIDACAO -> {
                            // 413 é um limite de cada provedor: outro pode aceitar o mesmo payload.
                            if (http?.statusCode == 413 && proximoProvedor != null) {
                                trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "pular_provedor", motivo)
                                emitirAviso("${target.label}/$modeloAtual", proximoProvedor)
                                break@modeloLoop
                            }
                            trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "abortar_payload", motivo)
                            throw e
                        }
                        FailoverErrorKind.AUTENTICACAO_QUOTA -> {
                            circuitBreaker.registrarFalha(target.label)
                            trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "pular_provedor", motivo)
                            if (proximoProvedor != null) {
                                emitirAviso("${target.label}/$modeloAtual", proximoProvedor)
                                break@modeloLoop
                            }
                            throw e
                        }
                        FailoverErrorKind.MODELO_INDISPONIVEL -> {
                            ProviderCompat.clearLastWorkingModel(target)
                            trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "trocar_modelo", motivo)
                            val proximoDestino = proximoModelo?.let { "${target.label}/$it" } ?: proximoProvedor
                            if (proximoDestino != null) {
                                emitirAviso("${target.label}/$modeloAtual", proximoDestino)
                            }
                            break
                        }
                        FailoverErrorKind.TRANSITORIO -> {
                            if (retries < maxRetriesTransitorio) {
                                retries++
                                val espera = calcularBackoffMs(retries, retryAfterMs = http?.retryAfterMs)
                                val restante = prazoMs - relogioMs()
                                if (espera >= restante) {
                                    trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "budget_esgotado", motivo)
                                    verificarBudget()
                                }
                                trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "retry_backoff_${espera}ms", motivo)
                                emitirAviso("${target.label}/$modeloAtual", "${target.label}/$modeloAtual")
                                aguardarMs(espera)
                                continue
                            }
                            circuitBreaker.registrarFalha(
                                target.label,
                                cooldownOverrideMs = http?.retryAfterMs ?: 20_000L
                            )
                            trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "avancar_imediatamente", motivo)
                            val proximoDestino = proximoProvedor ?: proximoModelo?.let { "${target.label}/$it" }
                            if (proximoDestino != null) {
                                emitirAviso("${target.label}/$modeloAtual", proximoDestino)
                            }
                            // Modo rápido: troca de provedor; só tenta outro modelo se não houver outro.
                            if (proximoProvedor != null) break@modeloLoop
                            break
                        }
                        FailoverErrorKind.FATAL_DESCONHECIDO -> {
                            circuitBreaker.registrarFalha(target.label)
                            trace += FailoverTraceEntry(target.label, modeloAtual, tipo, duracao, "pular_fatal", motivo)
                            if (proximoProvedor != null) {
                                emitirAviso("${target.label}/$modeloAtual", proximoProvedor)
                                break@modeloLoop
                            }
                            throw e
                        }
                    }
                }
            }
        }
    }

    throw ultimoErro ?: IllegalStateException("Todos os provedores e modelos falharam.")
}

/** Evita escolher no automático modelos Gemini pagos ou que não são de chat. */
private fun isFreeGeminiChat(id: String) =
    listOf("flash", "gemma", "hydrogen").any { it in id } &&
        listOf("image", "live", "omni", "gemini-2.5-flash-preview").none { it in id } &&
        id != "gemini-2.5-flash"

internal data class ProviderTarget(
    val label: String,
    val baseUrl: String,
    val key: String,
    val model: String,
    val effort: String? = null
) {
    val isOpenRouter: Boolean get() = label == "OpenRouter"
    val chatUrl: String get() = "$baseUrl/chat/completions"
}

/**
 * Shared OpenAI-compatible HTTP helpers with strict Groq/Cerebras compatibility:
 * - Never sends OpenRouter-only fields (`provider`, `models`) or `X-Title` to Groq/Cerebras.
 * - Detects Groq `tool_use_failed`, unsupported `tools`, and decommissioned/unavailable models.
 * - Dynamically discovers and ranks live chat models from `GET /models` with a 10-minute cache.
 */
internal object ProviderCompat {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(httpLogger)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()

    private val modelCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()
    private val lastWorkingModel = ConcurrentHashMap<String, String>()
    internal val circuitBreaker = ProviderCircuitBreaker()

    fun cacheKeyFor(target: ProviderTarget): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(target.key.trim().toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "${target.baseUrl}|$digest"
    }

    fun getLastWorkingModel(target: ProviderTarget): String? = lastWorkingModel[cacheKeyFor(target)]

    fun setLastWorkingModel(target: ProviderTarget, model: String) {
        if (!target.isOpenRouter && model.isNotBlank()) {
            lastWorkingModel[cacheKeyFor(target)] = model
        }
    }

    fun clearLastWorkingModel(target: ProviderTarget) {
        if (!target.isOpenRouter) {
            lastWorkingModel.remove(cacheKeyFor(target))
        }
    }

    fun buildChatRequest(
        target: ProviderTarget,
        conversation: JSONArray,
        privacy: Boolean,
        tools: JSONArray?
    ): Request {
        val body = JSONObject()
            .put("model", target.model)
            .put("stream", true)
            .put("messages", conversation)

        if (target.isOpenRouter) {
            if (target.model != AUTO) {
                body.put("models", JSONArray().put(AUTO))
            }
            val provider = JSONObject().put("allow_fallbacks", true)
            if (privacy) provider.put("data_collection", "deny")
            body.put("provider", provider)
        }

        target.effort?.let { effort ->
            val id = target.model.lowercase()
            when {
                target.isOpenRouter -> body.put("reasoning", JSONObject().put("effort", effort))
                target.label == "Gemini" || "gpt-oss" in id -> body.put("reasoning_effort", effort)
                target.label == "Groq" && "qwen" in id && effort == "low" -> body.put("reasoning_effort", "none")
            }
        }

        if (tools != null && tools.length() > 0) {
            body.put("tools", tools)
            body.put("tool_choice", "auto")
        }

        val builder = Request.Builder()
            .url(target.chatUrl)
            .header("Authorization", "Bearer ${target.key.trim()}")
            .header("Content-Type", "application/json")
        if (target.isOpenRouter) {
            builder.header("X-Title", "Prismind ${BuildConfig.VERSION_NAME}")
        }
        return builder
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    fun isToolIncompatibilityError(error: HttpStatusException): Boolean {
        if (error.statusCode !in listOf(400, 404, 422)) return false
        val msg = error.message.orEmpty().lowercase()
        return msg.contains("tool_use_failed") ||
            msg.contains("tool calling is not supported") ||
            msg.contains("does not support tool") ||
            msg.contains("does not support function") ||
            msg.contains("unsupported tool") ||
            msg.contains("tool_choice") ||
            msg.contains("function calling is not supported") ||
            msg.contains("tools are not supported")
    }

    fun isModelSwitchEligible(error: Throwable): Boolean {
        val kind = classificarErroFailover(error)
        return kind == FailoverErrorKind.MODELO_INDISPONIVEL ||
            kind == FailoverErrorKind.TRANSITORIO ||
            ((error as? HttpStatusException) ?: (error.cause as? HttpStatusException))?.statusCode == 413
    }

    /**
     * Fetches active chat-capable models from an OpenAI-compatible provider's `/models` endpoint,
     * filters out audio/moderation/embedding models, and ranks them by preference.
     */
    suspend fun fetchCandidateModels(target: ProviderTarget, forceRefresh: Boolean = false): List<String> =
        withContext(Dispatchers.IO) {
            if (target.isOpenRouter) return@withContext listOf(target.model, AUTO).distinct()
            val cacheKey = cacheKeyFor(target)
            val cached = modelCache[cacheKey]
            val now = System.currentTimeMillis()
            if (!forceRefresh && cached != null && now - cached.first < MODEL_CACHE_TTL_MS) {
                return@withContext cached.second
            }
            val discovered = runCatching {
                val req = Request.Builder()
                    .url("${target.baseUrl}/models")
                    .header("Authorization", "Bearer ${target.key.trim()}")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val data = JSONObject(response.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                    buildList {
                        for (i in 0 until data.length()) {
                            val obj = data.optJSONObject(i) ?: continue
                            val active = if (obj.has("active")) obj.optBoolean("active", true) else true
                            val id = obj.optString("id", "").trim().removePrefix("models/")
                            val lower = id.lowercase()
                            if (active && id.isNotBlank() && NON_CHAT_KEYWORDS.none { lower.contains(it) } &&
                                (target.label != "Gemini" || isFreeGeminiChat(lower))) {
                                add(id)
                            }
                        }
                    }.distinct()
                }
            }.getOrDefault(emptyList())

            val ranked = discovered.sortedWith(
                compareBy<String> { id ->
                    val lower = id.lowercase()
                    val idx = PREFERRED_MODEL_ORDER.indexOfFirst { lower.startsWith(it) || lower.contains(it) }
                    if (idx >= 0) idx else PREFERRED_MODEL_ORDER.size
                }.thenBy { it.lowercase() }
            )
            if (ranked.isNotEmpty()) {
                modelCache[cacheKey] = now to ranked
            }
            ranked
        }

    suspend fun testConnection(label: String, baseUrl: String, key: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(key.isNotBlank()) { "Chave vazia." }
                val req = Request.Builder()
                    .url("$baseUrl/models")
                    .header("Authorization", "Bearer ${key.trim()}")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { response ->
                    when {
                        response.isSuccessful -> "$label: conexão OK (HTTP ${response.code})"
                        response.code == 401 -> error("$label: chave inválida (HTTP 401)")
                        response.code == 403 -> error("$label: acesso negado (HTTP 403)")
                        response.code == 429 -> error("$label: limite atingido (HTTP 429)")
                        else -> error("$label: HTTP ${response.code}")
                    }
                }
            }
        }
}

/**
 * Shared retry/fallback classifier. Inspects both the exception itself and its direct cause
 * so wrapped HttpStatusException errors are classified reliably without string matching.
 */
internal fun isFallbackEligible(error: Throwable): Boolean =
    error is IOException || error.cause is HttpStatusException || error is IllegalStateException
