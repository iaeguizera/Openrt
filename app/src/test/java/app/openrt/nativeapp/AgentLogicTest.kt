package app.openrt.nativeapp

import okhttp3.Headers
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class AgentLogicTest {

    @Test
    fun backupRead_isLimitedAndReadsTheWholeStream() {
        val payload = "openrt-backup".toByteArray(Charsets.UTF_8)
        val restored = readBackupBytes(ByteArrayInputStream(payload), maxBytes = payload.size.toLong())
        assertEquals("openrt-backup", String(restored, Charsets.UTF_8))

        val tooLarge = ByteArrayInputStream(ByteArray(9))
        assertTrue(runCatching { readBackupBytes(tooLarge, maxBytes = 8L) }.isFailure)
    }

    @Test
    fun safeCalculator_supportsMultiArgFunctionsAndDecimalComma() {
        assertEquals(1.0, SafeCalculator.evaluate("min(1, 2)"), 1e-9)
        assertEquals(2.0, SafeCalculator.evaluate("max(1, 2)"), 1e-9)
        assertEquals(3.5, SafeCalculator.evaluate("max(1.5, 3.5)"), 1e-9)
        assertEquals(1.0, SafeCalculator.evaluate("min(1, (2,5 + 0,5))"), 1e-9)
        assertEquals(1.5, SafeCalculator.evaluate("sqrt(2,25)"), 1e-9)
        assertEquals(2.5, SafeCalculator.evaluate("1,25 * 2"), 1e-9)
        assertEquals(14.0, SafeCalculator.evaluate("(100 * 0.02) + sqrt(144)"), 1e-9)
        assertEquals(-4.0, SafeCalculator.evaluate("-2^2"), 1e-9)
        assertEquals(4.0, SafeCalculator.evaluate("(-2)^2"), 1e-9)
        assertEquals(0.125, SafeCalculator.evaluate("2^-3"), 1e-9)
        assertEquals(512.0, SafeCalculator.evaluate("2^3^2"), 1e-9)
    }

    @Test
    fun requiresUserConfirmation_protectsMemoryForgetAndExternalMemorySave() {
        val forgetAll = ToolCallRequest("1", "memory_forget", """{"query":"all"}""")
        assertNotNull(requiresUserConfirmation(forgetAll, usedExternalDataInTurn = false))

        val saveDirect = ToolCallRequest("2", "memory_save", """{"note":"Prefiro tema escuro"}""")
        assertNull(requiresUserConfirmation(saveDirect, usedExternalDataInTurn = false))
        assertNotNull(requiresUserConfirmation(saveDirect, usedExternalDataInTurn = true))
    }

    @Test
    fun stripMarkdownForSpeech_cleansCodeLinksAndFormatting() {
        val input = """
            ## Título
            Veja [Prismind](https://example.com) com **negrito** e `código`.
            ```kotlin
            println("oi")
            ```
        """.trimIndent()
        val spoken = stripMarkdownForSpeech(input)
        assertFalse(spoken.contains("**"))
        assertFalse(spoken.contains("```"))
        assertFalse(spoken.contains("https://example.com"))
        assertTrue(spoken.contains("Prismind"))
        assertTrue(spoken.contains("bloco de código omitido"))
    }

    @Test
    fun unwrapDuckDuckGoUrl_decodesUddgParameter() {
        val raw = "//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fdocs%3Fa%3D1&rut=abc"
        assertEquals("https://example.com/docs?a=1", unwrapDuckDuckGoUrl(raw))
        assertEquals("https://kotlinlang.org", unwrapDuckDuckGoUrl("https://kotlinlang.org"))
    }

    @Test
    fun toolIncompatibilityError_doesNotMatchGeneric422OrUnrelatedText() {
        val generic422 = HttpStatusException(422, "Groq: HTTP 422 — invalid temperature value")
        assertFalse(ProviderCompat.isToolIncompatibilityError(generic422))

        val toolFail = HttpStatusException(400, "Groq: HTTP 400 — tool_use_failed")
        assertTrue(ProviderCompat.isToolIncompatibilityError(toolFail))
    }

    @Test
    fun textAttachmentDetection_acceptsTextMimeAndKnownSourceExtensions() {
        assertTrue(isTextAttachment("notes.bin", "text/plain"))
        assertTrue(isTextAttachment("README.MD", "application/octet-stream"))
        assertTrue(isTextAttachment("data.json", "application/json"))
        assertFalse(isTextAttachment("payload.exe", "application/octet-stream"))
        assertFalse(isTextAttachment("photo.jpg", "image/jpeg"))
    }

    @Test
    fun textAttachmentDetection_isCaseInsensitiveForExtensions() {
        assertTrue(isTextAttachment("Source.KT", "application/octet-stream"))
        assertTrue(isTextAttachment("DATA.CSV", "application/octet-stream"))
    }

    @Test
    fun escapeLikePattern_treatsSqlWildcardsAsLiteralText() {
        assertEquals("100!%!_!!", escapeLikePattern("100%_!"))
        assertEquals("a!_b", escapeLikePattern("a_b"))
        assertEquals("a!!b", escapeLikePattern("a!b"))
    }

    @Test
    fun sseMetadata_readsModelAndExplicitProviderName() {
        val parsed = mergeSseMetadata(
            JSONObject("""{"model":"openai/gpt-4.1-mini","provider_name":"Example GPU"}"""),
            SseMetadata()
        )
        assertEquals("openai/gpt-4.1-mini", parsed.model)
        assertEquals("Example GPU", parsed.upstreamProvider)
    }

    @Test
    fun sseMetadata_doesNotTreatProviderObjectAsProviderName() {
        val parsed = mergeSseMetadata(
            JSONObject("""{"model":"vendor/model-x","provider":{"name":"hidden"}}"""),
            SseMetadata(model = "previous/model", upstreamProvider = "Known route")
        )
        assertEquals("vendor/model-x", parsed.model)
        assertEquals("Known route", parsed.upstreamProvider)
    }

    @Test
    fun sseMetadata_keepsEarlierFieldsWhenLaterChunkOmitsThem() {
        val first = mergeSseMetadata(
            JSONObject("""{"model":"provider/model-y","provider_name":"Route Y"}"""),
            SseMetadata()
        )
        val second = mergeSseMetadata(JSONObject("""{"choices":[]}"""), first)
        assertEquals(first, second)
    }

    @Test
    fun trimMessagesByBudget_alwaysPreservesLatestMessage() {
        val msgs = listOf(
            ChatMsg("user", "a".repeat(200)),
            ChatMsg("assistant", "b".repeat(200)),
            ChatMsg("user", "ultima")
        )
        val trimmed = trimMessagesByBudget(msgs, maxChars = 100)
        assertEquals(1, trimmed.size)
        assertEquals("ultima", trimmed.first().content)
    }

    @Test
    fun buildChatRequest_stripsOpenRouterFieldsForGroqAndCerebras() {
        val conversation = JSONArray().put(
            JSONObject().put("role", "user").put("content", "olá")
        )
        val groqTarget = ProviderTarget("Groq", GROQ_BASE_URL, "gsk_test", DEFAULT_GROQ_MODEL, effort = "high")
        val groqReq = ProviderCompat.buildChatRequest(groqTarget, conversation, privacy = true, tools = null)
        assertNull(groqReq.header("X-Title"))
        val groqBody = Buffer().also { groqReq.body!!.writeTo(it) }.readUtf8()
        val groqJson = JSONObject(groqBody)
        assertFalse(groqJson.has("provider"))
        assertFalse(groqJson.has("models"))
        assertEquals("high", groqJson.optString("reasoning_effort"))

        val cerebrasTarget = ProviderTarget("Cerebras", CEREBRAS_BASE_URL, "csk_test", DEFAULT_CEREBRAS_MODEL)
        val cerebrasReq = ProviderCompat.buildChatRequest(cerebrasTarget, conversation, privacy = true, tools = null)
        assertNull(cerebrasReq.header("X-Title"))
        val cerebrasJson = JSONObject(Buffer().also { cerebrasReq.body!!.writeTo(it) }.readUtf8())
        assertFalse(cerebrasJson.has("provider"))
        assertFalse(cerebrasJson.has("models"))

        val orTarget = ProviderTarget("OpenRouter", OPENROUTER_BASE_URL, "sk_test", "vendor/model:free", effort = "low")
        val orReq = ProviderCompat.buildChatRequest(orTarget, conversation, privacy = true, tools = null)
        assertNotNull(orReq.header("X-Title"))
        val orJson = JSONObject(Buffer().also { orReq.body!!.writeTo(it) }.readUtf8())
        assertTrue(orJson.has("provider"))
        assertTrue(orJson.has("models"))
        assertEquals("deny", orJson.getJSONObject("provider").optString("data_collection"))
    }

    @Test
    fun modelSwitchAndFallbackClassifiers_handleHttpStatusesCorrectly() {
        assertTrue(ProviderCompat.isModelSwitchEligible(HttpStatusException(404, "not found")))
        assertTrue(ProviderCompat.isModelSwitchEligible(HttpStatusException(413, "payload too large")))
        assertTrue(ProviderCompat.isModelSwitchEligible(HttpStatusException(429, "rate limit")))
        assertTrue(ProviderCompat.isModelSwitchEligible(HttpStatusException(503, "unavailable")))
        assertTrue(ProviderCompat.isModelSwitchEligible(HttpStatusException(400, "model decommissioned")))
        assertFalse(ProviderCompat.isModelSwitchEligible(HttpStatusException(401, "invalid key")))
        assertFalse(ProviderCompat.isModelSwitchEligible(HttpStatusException(403, "forbidden")))

        assertTrue(isFallbackEligible(IOException("timeout")))
        assertTrue(isFallbackEligible(IllegalStateException("stream error")))
        assertTrue(isFallbackEligible(RuntimeException(HttpStatusException(502, "bad gateway"))))
        assertFalse(isFallbackEligible(IllegalArgumentException("bad input")))
    }

    @Test
    fun retryAfterMs_parsesHeaderEpochAndBodyDelay() {
        val headerWait = retryAfterMs(Headers.headersOf("retry-after", "12"), "")
        assertEquals(12_000L, headerWait)

        val futureEpoch = System.currentTimeMillis() + 30_000L
        val epochWait = retryAfterMs(Headers.headersOf("x-ratelimit-reset", futureEpoch.toString()), "")
        assertNotNull(epochWait)
        assertTrue(epochWait!! in 20_000L..35_000L)

        val bodyWait = retryAfterMs(Headers.headersOf(), "Please retry in 1m30s.")
        assertEquals(90_000L, bodyWait)

        val perDayWait = retryAfterMs(Headers.headersOf(), "Quota exceeded PerDay")
        assertNotNull(perDayWait)
        assertTrue(perDayWait!! > 0L)
    }

    @Test
    fun sanitizeFtsQuery_quotesTokensAndDropsShortOrUnsafeChars() {
        assertEquals("\"kotlin\"* \"compose\"*", sanitizeFtsQuery("kotlin! AND \"compose\" a"))
        assertEquals("", sanitizeFtsQuery("*** --- !"))
    }

    @Test
    fun backupManager_verifiesV2IntegritySupportsV1AndEncryptsRoundTrip() {
        val convos = JSONArray().put(
            JSONObject()
                .put("id", "c1")
                .put("title", "Teste")
                .put("updatedAt", 1_700_000_000_000L)
                .put("pinned", 1)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "oi")))
        )
        val memories = JSONArray().put("Prefere Kotlin")
        val v2 = BackupManager.buildEnvelope(convos, memories, exportedAt = 123L)
        val parsed = BackupManager.parseAndVerify(v2)
        assertEquals(1, parsed.getJSONArray("conversations").length())
        assertEquals(1, parsed.getJSONArray("memories").length())

        val encrypted = BackupManager.encrypt(v2, "senha-forte-123")
        val parsedEncrypted = BackupManager.parseAndVerify(encrypted, passphrase = "senha-forte-123")
        assertEquals("c1", parsedEncrypted.getJSONArray("conversations").getJSONObject(0).getString("id"))

        val tampered = JSONObject(v2).put("sha256", "0".repeat(64)).toString()
        val failed = runCatching { BackupManager.parseAndVerify(tampered) }.isFailure
        assertTrue(failed)

        val v1 = JSONObject()
            .put("format", "openrt-backup")
            .put("version", 1)
            .put("conversations", convos)
            .put("memories", memories)
            .toString()
        assertEquals(1, BackupManager.parseAndVerify(v1).getJSONArray("conversations").length())
    }

    @Test
    fun customProviderUrlValidation_allowsHttpsAndLanHttpOnly() {
        assertTrue(isValidCustomBaseUrl("https://api.deepseek.com/v1"))
        assertTrue(isValidCustomBaseUrl("http://localhost:11434/v1"))
        assertTrue(isValidCustomBaseUrl("http://127.0.0.1:1234/v1"))
        assertTrue(isValidCustomBaseUrl("http://192.168.1.50:11434/v1"))
        assertTrue(isValidCustomBaseUrl("http://10.0.2.2:11434/v1"))
        assertTrue(isValidCustomBaseUrl("http://ollama.local:11434/v1"))
        assertFalse(isValidCustomBaseUrl("http://api.example.com/v1"))
        assertFalse(isValidCustomBaseUrl("ftp://192.168.1.50/v1"))
        assertFalse(isValidCustomBaseUrl("https://user:pass@api.example.com/v1"))
        assertFalse(isValidCustomBaseUrl(""))
    }

    @Test
    fun customProviderSerialization_roundTripsValidEntriesOnly() {
        val items = listOf(
            CustomProvider("1", "Ollama", "http://192.168.1.10:11434/v1", "llama3.2"),
            CustomProvider("2", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat")
        )
        val decoded = deserializeCustomProviders(serializeCustomProviders(items))
        assertEquals(2, decoded.size)
        assertEquals("Ollama", decoded[0].name)
        assertEquals("deepseek-chat", decoded[1].defaultModel)
    }

    @Test
    fun resolveAttachmentForTarget_reportsDroppedImagesOnTextOnlyProviders() {
        val image = "foto.png" to "data:image/png;base64,iVBORw0KGgo="
        val text = "nota.md" to "data:text/markdown;base64,b2k="
        val groq = ProviderTarget("Groq", GROQ_BASE_URL, "k", DEFAULT_GROQ_MODEL)
        val gemini = ProviderTarget("Gemini", GEMINI_BASE_URL, "k", DEFAULT_GEMINI_MODEL)
        val openRouter = ProviderTarget("OpenRouter", OPENROUTER_BASE_URL, "k", AUTO)

        assertTrue(resolveAttachmentForTarget(groq, null) is AttachmentResolution.None)
        assertTrue(resolveAttachmentForTarget(groq, text) is AttachmentResolution.Supported)
        assertTrue(resolveAttachmentForTarget(gemini, image) is AttachmentResolution.Supported)
        assertTrue(resolveAttachmentForTarget(openRouter, image) is AttachmentResolution.Supported)

        val dropped = resolveAttachmentForTarget(groq, image)
        assertTrue(dropped is AttachmentResolution.DroppedUnsupported)
        assertTrue((dropped as AttachmentResolution.DroppedUnsupported).reason.contains("foto.png"))
    }

    @Test
    fun auditRegressions_backupV2RequiresSha_ipv6Loopback_andRetryAfterUnits() {
        val convos = JSONArray().put(
            JSONObject().put("id", "x").put("title", "T").put("updatedAt", 1L).put("messages", JSONArray())
        )
        val v2 = JSONObject(BackupManager.buildEnvelope(convos, JSONArray()))
        v2.remove("sha256")
        assertTrue(runCatching { BackupManager.parseAndVerify(v2.toString()) }.isFailure)

        assertTrue(isValidCustomBaseUrl("http://[::1]:11434/v1"))
        assertFalse(isValidCustomBaseUrl("https://api.example.com:99999/v1"))
        assertFalse(isValidCustomBaseUrl("https://api.example.com/v1?debug=1"))

        assertEquals(10_000L, retryAfterMs(Headers.headersOf(), "Please retry in 10S."))
        val futureSec = (System.currentTimeMillis() / 1000L) + 45L
        val secWait = retryAfterMs(Headers.headersOf("x-ratelimit-reset", futureSec.toString()), "")
        assertNotNull(secWait)
        assertTrue(secWait!! in 35_000L..50_000L)
    }

    @Test
    fun failover_erroTransitorioFazRetryERespeitaRetryAfter() = kotlinx.coroutines.runBlocking {
        val esperas = mutableListOf<Long>()
        var tentativas = 0
        val rota = ProviderTarget("Groq", GROQ_BASE_URL, "k", DEFAULT_GROQ_MODEL)
        val outcome = executarComFailover(
            circuitBreaker = ProviderCircuitBreaker(),
            rotas = listOf(rota),
            maxRetriesTransitorio = 2,
            aguardarMs = { esperas += it },
            executar = {
                tentativas++
                if (tentativas < 2) throw HttpStatusException(429, "rate limit", retryAfterMs = 1_500L)
                "ok"
            }
        )
        assertEquals("ok", outcome.resultado)
        assertEquals(2, tentativas)
        assertEquals(listOf(1_500L), esperas)
        assertEquals(2, outcome.trace.size)
        assertEquals(FailoverErrorKind.TRANSITORIO, outcome.trace[0].tipoErro)
    }

    @Test
    fun failover_fastModeAdvancesImmediatelyAfterTransientFailure() = kotlinx.coroutines.runBlocking {
        val called = mutableListOf<String>()
        val waits = mutableListOf<Long>()
        val outcome = executarComFailover(
            rotas = listOf(
                ProviderTarget("Groq", GROQ_BASE_URL, "g", DEFAULT_GROQ_MODEL),
                ProviderTarget("Cerebras", CEREBRAS_BASE_URL, "c", DEFAULT_CEREBRAS_MODEL)
            ),
            maxRetriesTransitorio = 0,
            circuitBreaker = ProviderCircuitBreaker(),
            aguardarMs = { waits += it },
            executar = { target ->
                called += target.label
                if (target.label == "Groq") throw java.net.SocketTimeoutException("no first token")
                "ok"
            }
        )
        assertEquals("ok", outcome.resultado)
        assertEquals(listOf("Groq", "Cerebras"), called)
        assertTrue(waits.isEmpty())
        assertEquals("avancar_imediatamente", outcome.trace.first().decisao)
    }

    @Test
    fun failover_erroAuthPulaProvedorSemRetry() = kotlinx.coroutines.runBlocking {
        val chamados = mutableListOf<String>()
        val rotas = listOf(
            ProviderTarget("Groq", GROQ_BASE_URL, "k1", DEFAULT_GROQ_MODEL),
            ProviderTarget("Gemini", GEMINI_BASE_URL, "k2", DEFAULT_GEMINI_MODEL)
        )
        val outcome = executarComFailover(
            circuitBreaker = ProviderCircuitBreaker(),
            rotas = rotas,
            aguardarMs = { },
            executar = { target ->
                chamados += target.label
                if (target.label == "Groq") throw HttpStatusException(401, "invalid key")
                "resposta-gemini"
            }
        )
        assertEquals("resposta-gemini", outcome.resultado)
        assertEquals(listOf("Groq", "Gemini"), chamados)
        assertEquals("pular_provedor", outcome.trace.first().decisao)
    }

    @Test
    fun failover_budgetEsgotadoAbortaComTraceAgregado() = kotlinx.coroutines.runBlocking {
        var agora = 0L
        val rotas = listOf(
            ProviderTarget("Groq", GROQ_BASE_URL, "k1", DEFAULT_GROQ_MODEL),
            ProviderTarget("Cerebras", CEREBRAS_BASE_URL, "k2", DEFAULT_CEREBRAS_MODEL)
        )
        val erro = runCatching {
            executarComFailover(
                circuitBreaker = ProviderCircuitBreaker(),
                rotas = rotas,
                budgetMs = 1_000L,
                relogioMs = { agora },
                aguardarMs = { agora += it },
                executar = {
                    agora += 600L
                    throw HttpStatusException(503, "indisponível")
                }
            )
        }.exceptionOrNull()
        assertTrue(erro is FailoverBudgetExceededException)
        assertTrue((erro as FailoverBudgetExceededException).tentativas.isNotEmpty())
    }

    @Test
    fun failover_circuitBreakerAbreEFechaAposCooldown() {
        var agora = 10_000L
        val cb = ProviderCircuitBreaker(limiteFalhas = 2, cooldownMs = 30_000L, relogioMs = { agora })
        assertFalse(cb.estaAberto("Groq"))
        assertFalse(cb.registrarFalha("Groq"))
        assertTrue(cb.registrarFalha("Groq"))
        assertTrue(cb.estaAberto("Groq"))

        val ordenadas = cb.ordenarPorSaude(
            listOf(
                ProviderTarget("Groq", GROQ_BASE_URL, "k1", DEFAULT_GROQ_MODEL),
                ProviderTarget("Gemini", GEMINI_BASE_URL, "k2", DEFAULT_GEMINI_MODEL)
            )
        )
        assertEquals("Gemini", ordenadas.first().label)

        agora += 31_000L
        assertFalse(cb.estaAberto("Groq"))
        cb.registrarSucesso("Groq")
        assertFalse(cb.estaAberto("Groq"))
    }

    @Test
    fun failover_avisoNaoBloqueanteEDeduplicado() = kotlinx.coroutines.runBlocking {
        var agora = 0L
        val avisos = mutableListOf<String>()
        val dedup = DeduplicadorAvisos(janelaMs = 10_000L, relogioMs = { agora })
        var tentativas = 0
        val outcome = executarComFailover(
            circuitBreaker = ProviderCircuitBreaker(),
            rotas = listOf(ProviderTarget("Groq", GROQ_BASE_URL, "k1", DEFAULT_GROQ_MODEL)),
            maxRetriesTransitorio = 2,
            deduplicador = dedup,
            relogioMs = { agora },
            aguardarMs = { },
            onAviso = {
                avisos += it
                throw RuntimeException("falha no callback não pode bloquear")
            },
            executar = {
                tentativas++
                if (tentativas < 3) throw HttpStatusException(503, "erro temporário")
                "recuperado"
            }
        )
        assertEquals("recuperado", outcome.resultado)
        assertEquals(1, avisos.size)
        assertTrue(avisos.first().startsWith("Reconectando ·"))
    }

    @Test
    fun routeRanking_preservesChosenPrimaryAndRanksOnlyFallbacksByObservedLatency() {
        val routes = listOf(
            ProviderTarget("OpenRouter", OPENROUTER_BASE_URL, "key", AUTO),
            ProviderTarget("Groq", GROQ_BASE_URL, "g", DEFAULT_GROQ_MODEL),
            ProviderTarget("Gemini", GEMINI_BASE_URL, "m", DEFAULT_GEMINI_MODEL),
            ProviderTarget("Cerebras", CEREBRAS_BASE_URL, "c", DEFAULT_CEREBRAS_MODEL)
        )
        val ordered = ordenarRotasAlternativasPorLatencia(routes) { provider ->
            mapOf("Groq" to 900L, "Gemini" to 1_600L, "Cerebras" to 420L)[provider]
        }
        assertEquals("OpenRouter", ordered.first().label)
        assertEquals(listOf("OpenRouter", "Cerebras", "Groq", "Gemini"), ordered.map { it.label })
    }

    @Test
    fun firstTokenDeadline_adaptsToRequestedReasoningLevel() {
        assertEquals(12_000L, firstTokenTimeoutMs("low"))
        assertEquals(17_000L, firstTokenTimeoutMs(null))
        assertEquals(35_000L, firstTokenTimeoutMs("high"))
    }

    @Test
    fun customProvider_rejeitaHttpPublicoComPrefixoFcOuFd() {
        assertFalse(isValidCustomBaseUrl("http://fc-example.com/v1"))
        assertFalse(isValidCustomBaseUrl("http://fd-api.org/v1"))
        assertTrue(isValidCustomBaseUrl("http://[fd00::1]:11434/v1"))
        assertTrue(isValidCustomBaseUrl("http://[::1]:11434/v1"))
        assertTrue(isValidCustomBaseUrl("https://fc-example.com/v1"))
    }

    @Test
    fun failover_expandeEquivalentesAPartirDoModeloResolvido() = kotlinx.coroutines.runBlocking {
        val modelosTentados = mutableListOf<String>()
        val outcome = executarComFailover(
            circuitBreaker = ProviderCircuitBreaker(),
            rotas = listOf(ProviderTarget("Groq", GROQ_BASE_URL, "k1", "")),
            resolverModelos = { listOf("openai/gpt-oss-120b") },
            aguardarMs = { },
            executar = { target ->
                modelosTentados += target.model
                if (target.model == "openai/gpt-oss-120b") throw HttpStatusException(404, "model not found")
                "ok-${target.model}"
            }
        )
        assertTrue(modelosTentados.size >= 2)
        assertEquals("openai/gpt-oss-120b", modelosTentados.first())
        assertTrue(outcome.resultado.startsWith("ok-"))
    }
}
