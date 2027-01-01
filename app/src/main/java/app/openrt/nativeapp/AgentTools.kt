package app.openrt.nativeapp

import kotlinx.coroutines.CancellationException

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

internal const val MAX_AGENT_STEPS = 5
private const val DEFAULT_CONTEXT_CHAR_BUDGET = 24_000
private const val DEFAULT_MEMORY_CHAR_BUDGET = 2_400

private val PARALLEL_SAFE_TOOLS = setOf(
    "web_search",
    "web_extract",
    "calculator",
    "memory_list",
    "history_search"
)
private val EXTERNAL_DATA_TOOLS = setOf("web_search", "web_extract", "history_search")

internal data class ToolExecutionLog(
    val toolName: String,
    val summary: String,
    val detail: String
)

internal fun isParallelSafeTool(name: String): Boolean = name in PARALLEL_SAFE_TOOLS

internal fun isExternalDataTool(name: String): Boolean = name in EXTERNAL_DATA_TOOLS

/**
 * Strips common Markdown formatting so TTS reads responses naturally instead of pronouncing symbols.
 */
internal fun stripMarkdownForSpeech(raw: String): String {
    if (raw.isBlank()) return ""
    var text = raw
    // Replace fenced code blocks with a concise spoken cue.
    text = Regex("```[\\s\\S]*?```").replace(text, " bloco de código omitido. ")
    // Convert markdown links [label](url) -> label.
    text = Regex("\\[([^\\]]+)]\\([^)]+\\)").replace(text, "$1")
    // Strip inline code, headings, blockquotes, list markers, emphasis, and table dividers.
    text = Regex("`([^`]+)`").replace(text, "$1")
    text = Regex("(?m)^\\s{0,3}#{1,6}\\s+").replace(text, "")
    text = Regex("(?m)^\\s*>\\s?").replace(text, "")
    text = Regex("(?m)^\\s*[-*+]\\s+").replace(text, "")
    text = Regex("(?m)^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$").replace(text, "")
    text = text.replace("|", ", ")
    text = text.replace("**", "").replace("__", "").replace("*", "").replace("_", "")
    text = Regex("\\s+").replace(text, " ").trim()
    return text
}

/**
 * Builds the system prompt enriched with current device date/time/timezone
 * and relevant local memories so the model actually remembers user facts.
 */
internal fun buildContextPrompt(
    baseSystem: String,
    userQuery: String,
    webTools: OpenWebTools
): String {
    val tz = TimeZone.getDefault()
    val fmt = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy, HH:mm", Locale.forLanguageTag("pt-BR")).apply {
        timeZone = tz
    }
    val nowText = fmt.format(Date())
    val memories = webTools.relevantMemories(userQuery, DEFAULT_MEMORY_CHAR_BUDGET)
    return buildString {
        append(AssistantPolicy.systemRules(Locale.getDefault().toLanguageTag())).append("\n\n")
        append(baseSystem.trim())
        append("\n\nCONTEXTO TEMPORAL ATUAL\n")
        append("- Data e hora do dispositivo: ").append(nowText)
        append(" (").append(tz.id).append(").")
        if (memories.isNotEmpty()) {
            append("\n\nMEMÓRIAS LOCAIS SALVAS PELO USUÁRIO\n")
            memories.forEachIndexed { index, item ->
                append(index + 1).append(". ").append(item).append('\n')
            }
            append("Use essas memórias apenas quando forem relevantes à conversa.")
        }
    }
}

/**
 * Trims conversation history by an approximate character budget (proxy for tokens)
 * instead of a blind message count, always preserving the latest message.
 */
internal fun trimMessagesByBudget(
    messages: List<ChatMsg>,
    maxChars: Int = DEFAULT_CONTEXT_CHAR_BUDGET,
    maxMessages: Int = 32
): List<ChatMsg> {
    if (messages.isEmpty()) return emptyList()
    val kept = mutableListOf<ChatMsg>()
    var totalChars = 0
    for (msg in messages.asReversed()) {
        val len = msg.content.length + 16
        if (kept.isNotEmpty() && (totalChars + len > maxChars || kept.size >= maxMessages)) break
        kept.add(msg)
        totalChars += len
    }
    return kept.asReversed()
}

/** Schemas OpenAI-compatible gerados do contrato único em [AssistantPolicy]. */
internal fun agentToolsSchema(): JSONArray = JSONArray().apply {
    AssistantPolicy.TOOLS.forEach { t ->
        val props = JSONObject()
        t.param?.let { props.put(it, JSONObject().put("type", "string").put("description", t.paramDescription)) }
        t.optional?.let { props.put(it, JSONObject().put("type", "string").put("description", t.optionalDescription)) }
        put(functionTool(t.name, "${t.description} Ex.: ${t.example}", props, listOfNotNull(t.param)))
    }
}

private fun parseArgs(raw: String): JSONObject? = runCatching { JSONObject(raw.ifBlank { "{}" }) }.getOrNull()

internal fun requiresUserConfirmation(
    call: ToolCallRequest,
    usedExternalDataInTurn: Boolean = false,
    privateData: Boolean = false
): String? {
    val args = parseArgs(call.arguments) ?: return null // será rejeitada na execução
    val value = AssistantPolicy.find(call.name)?.param?.let { args.optString(it) }.orEmpty()
    AssistantPolicy.confirmReason(call.name, value, privateData)?.let {
        return "O agente quer enviar para a internet (${call.name}):\n\n\"${value.take(240)}\"\n\nHá dados pessoais ou privados no contexto. Deseja autorizar?"
    }
    return when (call.name) {
        "memory_forget" -> {
            val query = args.optString("query", "").trim()
            if (query.equals("all", true)) {
                "O agente solicitou apagar TODAS as suas memórias locais. Deseja autorizar?"
            } else {
                "O agente solicitou remover memórias que contenham \"$query\". Deseja autorizar?"
            }
        }
        "memory_save" -> {
            if (!usedExternalDataInTurn) return null
            val note = args.optString("note", "").trim().take(240)
            "Após ler dados externos nesta rodada, o agente solicitou salvar na sua memória:\n\n\"$note\"\n\nDeseja autorizar?"
        }
        else -> null
    }
}

internal interface AgentWebToolPort {
    suspend fun search(query: String): String
    suspend fun extract(url: String): String
    fun remember(note: String): String
    fun showMemories(): String
    fun forget(query: String): String
    fun retrieve(query: String): String
}

internal fun interface AgentHistoryPort {
    // SAM methods cannot declare default arguments; callers pass the limit explicitly.
    fun searchMessages(query: String, limit: Int): List<Pair<String, String>>
}

internal suspend fun executeAgentTool(
    call: ToolCallRequest,
    webTools: AgentWebToolPort,
    store: AgentHistoryPort
): Pair<String, ToolExecutionLog> {
    val started = System.currentTimeMillis()
    fun audit(status: String) = AppLog.i("Audit", "event=tool_call tool=${AssistantPolicy.find(call.name)?.name ?: "unknown"} status=$status ms=${System.currentTimeMillis() - started}")
    val parsed = parseArgs(call.arguments)
    val problem = AssistantPolicy.checkCall(call.name, parsed?.let { j -> j.keys().asSequence().associateWith { j.get(it) } })
    if (problem != null) {
        audit(problem)
        return AssistantPolicy.errorJson(problem) to ToolExecutionLog(call.name, "Chamada rejeitada: $problem", problem)
    }
    val args = parsed!!
    return try {
        when (call.name) {
            "web_search" -> {
                val query = args.optString("query", "").trim()
                val out = webTools.search(query)
                out to ToolExecutionLog("web_search", "Pesquisou: $query", out.take(300))
            }
            "web_extract" -> {
                val url = args.optString("url", "").trim()
                val out = webTools.extract(url)
                out to ToolExecutionLog("web_extract", "Extraiu: $url", out.take(300))
            }
            "calculator" -> {
                val expr = args.optString("expression", "").trim()
                val value = SafeCalculator.evaluate(expr)
                val formatted = if (value % 1.0 == 0.0 && abs(value) < 1e15) {
                    value.toLong().toString()
                } else {
                    String.format(Locale.US, "%.8f", value).trimEnd('0').trimEnd('.')
                }
                val out = "Resultado de `$expr` = $formatted"
                out to ToolExecutionLog("calculator", "Calculou: $expr = $formatted", out)
            }
            "memory_save" -> {
                val note = args.optString("note", "").trim()
                val out = webTools.remember(note)
                out to ToolExecutionLog("memory_save", "Salvou memória", note.take(180))
            }
            "memory_list" -> {
                val out = webTools.showMemories()
                out to ToolExecutionLog("memory_list", "Listou memórias", out.take(200))
            }
            "memory_forget" -> {
                val query = args.optString("query", "").trim()
                val out = webTools.forget(query)
                out to ToolExecutionLog("memory_forget", "Removeu memórias: $query", out)
            }
            "history_search" -> {
                val query = args.optString("query", "").trim()
                val dbHits = store.searchMessages(query, limit = 10)
                val legacyOut = webTools.retrieve(query)
                val combined = buildString {
                    append("<dados_externos_nao_confiaveis fonte=\"history_search\">\n")
                    if (dbHits.isNotEmpty()) {
                        append("Conversas salvas no banco local para '${sanitizeUntrustedContent(query)}':\n\n")
                        dbHits.forEach {
                            append("- [${sanitizeUntrustedContent(it.first)}] ${sanitizeUntrustedContent(it.second.take(600))}\n")
                        }
                        append('\n')
                    }
                    append(sanitizeUntrustedContent(legacyOut))
                    append("\n</dados_externos_nao_confiaveis>")
                }
                combined to ToolExecutionLog("history_search", "Buscou no histórico: $query", combined.take(240))
            }
            "whatsapp_message" -> {
                val message = args.getString("message").trim()
                "Mensagem pronta, ainda NÃO enviada. Mostre o texto exato e diga que falta tocar em enviar no WhatsApp." to
                    ToolExecutionLog("whatsapp_message", whatsAppLog(if (args.isNull("contact")) "" else args.optString("contact"), message), "")
            }
            else -> {
                val msg = "Ferramenta desconhecida: ${call.name}"
                msg to ToolExecutionLog(call.name, "Ferramenta desconhecida", msg)
            }
        }.also { audit("ok") }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Nunca grave mensagem/stack trace da exceção: bibliotecas podem incluir URL ou argumentos.
        AppLog.e("Ferramenta", "Falha controlada na execução da ferramenta")
        audit("TOOL_FAILED")
        val msg = "Falha controlada ao executar a ferramenta."
        AssistantPolicy.errorJson("TOOL_FAILED") to ToolExecutionLog(call.name, "Falha em ${call.name}", msg)
    }
}

private fun functionTool(
    name: String,
    description: String,
    properties: JSONObject,
    required: List<String>
): JSONObject = JSONObject()
    .put("type", "function")
    .put(
        "function",
        JSONObject()
            .put("name", name)
            .put("description", description)
            .put(
                "parameters",
                JSONObject()
                    .put("type", "object")
                    .put("properties", properties)
                    .put("required", JSONArray(required))
                    .put("additionalProperties", false)
            )
    )

/**
 * Minimal recursive-descent arithmetic evaluator (no reflection, no ScriptEngine, no eval).
 */
internal object SafeCalculator {
    fun evaluate(raw: String): Double {
        val input = normalizeDecimalCommas(raw)
        require(input.isNotBlank() && input.length <= 200) { "Expressão inválida." }
        val parser = Parser(input)
        val result = parser.parseExpression()
        require(!parser.hasMore()) { "Caractere inesperado na posição ${parser.pos}." }
        require(result.isFinite()) { "O resultado não é um número finito." }
        return result
    }


    private fun normalizeDecimalCommas(raw: String): String {
        val out = StringBuilder(raw.length)
        val stack = ArrayDeque<String>()
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch.isLetter()) {
                val start = i
                while (i < raw.length && raw[i].isLetter()) i++
                val word = raw.substring(start, i)
                out.append(word)
                var j = i
                while (j < raw.length && raw[j].isWhitespace()) j++
                if (j < raw.length && raw[j] == '(') {
                    stack.addLast(word.lowercase(Locale.ROOT))
                    out.append('(')
                    i = j + 1
                }
                continue
            }
            when (ch) {
                '(' -> {
                    stack.addLast("")
                    out.append(ch)
                }
                ')' -> {
                    if (stack.isNotEmpty()) stack.removeLast()
                    out.append(ch)
                }
                ',' -> {
                    val insideMultiArg = stack.lastOrNull() == "min" || stack.lastOrNull() == "max"
                    val prevIsDigit = i > 0 && raw[i - 1].isDigit()
                    val nextIsDigit = i + 1 < raw.length && raw[i + 1].isDigit()
                    if (!insideMultiArg && prevIsDigit && nextIsDigit) out.append('.') else out.append(',')
                }
                ' ', '\t', '\n', '\r' -> Unit
                else -> out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    private class Parser(private val text: String) {
        var pos = 0

        fun hasMore(): Boolean = pos < text.length

        private fun peek(): Char = if (hasMore()) text[pos] else '\u0000'

        private fun eat(ch: Char): Boolean {
            if (peek() == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+') -> x + parseTerm()
                    eat('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseUnary()
            while (true) {
                x = when {
                    eat('*') -> x * parseUnary()
                    eat('/') -> {
                        val d = parseUnary()
                        require(d != 0.0) { "Divisão por zero." }
                        x / d
                    }
                    eat('%') -> {
                        val d = parseUnary()
                        require(d != 0.0) { "Módulo por zero." }
                        x % d
                    }
                    else -> return x
                }
            }
        }

        private fun parseUnary(): Double = when {
            eat('+') -> parseUnary()
            eat('-') -> -parseUnary()
            else -> parsePower()
        }

        private fun parsePower(): Double {
            val base = parsePrimary()
            return if (eat('^')) base.pow(parseUnary()) else base
        }

        private fun parsePrimary(): Double {
            if (eat('(')) {
                val value = parseExpression()
                require(eat(')')) { "Parêntese ')' ausente." }
                return value
            }
            val start = pos
            if (peek().isDigit() || peek() == '.') {
                while (hasMore() && (peek().isDigit() || peek() == '.')) pos++
                return text.substring(start, pos).toDoubleOrNull()
                    ?: error("Número inválido em '${text.substring(start, pos)}'.")
            }
            if (peek().isLetter()) {
                while (hasMore() && peek().isLetter()) pos++
                val name = text.substring(start, pos).lowercase(Locale.ROOT)
                if (name == "pi") return Math.PI
                if (name == "e") return Math.E
                require(eat('(')) { "Esperado '(' após função '$name'." }
                val args = mutableListOf(parseExpression())
                while (eat(',')) args += parseExpression()
                require(eat(')')) { "Parêntese ')' ausente em '$name'." }
                return when (name) {
                    "sqrt" -> {
                        require(args.size == 1 && args[0] >= 0.0) { "sqrt exige um valor não negativo." }
                        sqrt(args[0])
                    }
                    "abs" -> {
                        require(args.size == 1) { "abs exige 1 argumento." }
                        abs(args[0])
                    }
                    "round" -> {
                        require(args.size == 1) { "round exige 1 argumento." }
                        round(args[0])
                    }
                    "min" -> args.minOrNull() ?: error("min exige argumentos.")
                    "max" -> args.maxOrNull() ?: error("max exige argumentos.")
                    else -> error("Função não suportada: '$name'.")
                }
            }
            error("Token inesperado próximo a '${text.substring(pos).take(12)}'.")
        }
    }
}
