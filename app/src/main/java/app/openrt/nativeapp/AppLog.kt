package app.openrt.nativeapp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal enum class LogLevel { INFO, WARN, ERROR }

internal data class LogEntry(val time: Long, val level: LogLevel, val tag: String, val message: String)

private val SECRETS = Regex(
    "(?i)(bearer\\s+|[?&](?:key|api_key)=)[^\\s&\"']+|\\b(?:sk-|gsk_|csk-|AIza)[A-Za-z0-9_\\-]{8,}"
)

/** Mascara chaves de API antes de qualquer gravação. */
internal fun redactSecrets(text: String): String =
    SECRETS.replace(text) { it.groups[1]?.value.orEmpty() + "***" }

/** Registro local do app: até 1000 entradas, persistido para sobreviver a travamentos. */
internal object AppLog {
    private const val MAX_ENTRIES = 1000
    private const val MAX_FILE_BYTES = 1_000_000L
    private const val MAX_MESSAGE = 4_000
    private const val NEWLINE = '\u0001'

    private val state = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries = state.asStateFlow()
    private val io = Executors.newSingleThreadExecutor { Thread(it, "openrt-log").apply { isDaemon = true } }
    private var file: File? = null

    @Synchronized
    fun init(dir: File) {
        if (file != null) return
        val target = File(dir, "openrt-console.log")
        file = target
        val saved = runCatching { target.readLines().mapNotNull(::decode) }.getOrDefault(emptyList())
        state.value = (saved + state.value).takeLast(MAX_ENTRIES)
    }

    fun i(tag: String, message: String) = add(LogLevel.INFO, tag, message)
    fun w(tag: String, message: String) = add(LogLevel.WARN, tag, message)
    fun e(tag: String, message: String, error: Throwable? = null) = add(
        LogLevel.ERROR, tag,
        if (error == null) message else "$message\n${error.stackTraceToString()}"
    )

    @Synchronized
    private fun add(level: LogLevel, tag: String, message: String) {
        val entry = LogEntry(System.currentTimeMillis(), level, tag, redactSecrets(message).take(MAX_MESSAGE))
        state.value = (state.value + entry).takeLast(MAX_ENTRIES)
        val target = file ?: return
        io.execute {
            runCatching {
                target.appendText(encode(entry))
                if (target.length() > MAX_FILE_BYTES) trim(target)
            }
        }
    }

    @Synchronized
    fun clear() {
        state.value = emptyList()
        val target = file ?: return
        io.execute { runCatching { target.writeText("") } }
    }

    /** Aguarda as gravações pendentes (usado antes de o processo morrer). */
    fun flush() {
        runCatching { io.submit {}.get(2, TimeUnit.SECONDS) }
    }

    private fun trim(target: File) {
        var size = 0L
        val kept = state.value.asReversed().map(::encode)
            .takeWhile { size += it.toByteArray().size; size < MAX_FILE_BYTES / 2 }
        target.writeText(kept.asReversed().joinToString(""))
    }

    private fun encode(e: LogEntry) =
        "${e.time}\t${e.level}\t${e.tag}\t${e.message.replace("\r", "").replace('\n', NEWLINE)}\n"

    private fun decode(line: String): LogEntry? {
        val p = line.split('\t', limit = 4)
        if (p.size < 4) return null
        val time = p[0].toLongOrNull() ?: return null
        val level = LogLevel.values().firstOrNull { it.name == p[1] } ?: return null
        return LogEntry(time, level, p[2], p[3].replace(NEWLINE, '\n'))
    }
}

/** Registra método, host, caminho, status e duração. Nunca cabeçalhos, query ou corpo. */
internal val httpLogger = Interceptor { chain ->
    val request = chain.request()
    val target = "${request.method} ${request.url.host}${request.url.encodedPath}"
    val start = System.nanoTime()
    fun elapsed() = (System.nanoTime() - start) / 1_000_000
    try {
        val response = chain.proceed(request)
        val line = "$target → ${response.code} (${elapsed()} ms)"
        if (response.isSuccessful) AppLog.i("HTTP", line) else AppLog.w("HTTP", line)
        response
    } catch (e: IOException) {
        AppLog.w("HTTP", "$target falhou (${elapsed()} ms): ${e.javaClass.simpleName}: ${e.message}")
        throw e
    }
}
