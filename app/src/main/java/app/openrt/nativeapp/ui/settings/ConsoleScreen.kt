package app.openrt.nativeapp.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.openrt.nativeapp.AppLog
import app.openrt.nativeapp.LogEntry
import app.openrt.nativeapp.LogLevel
import app.openrt.nativeapp.redactSecrets
import app.openrt.nativeapp.ui.components.SegmentedOptionBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ConsoleFilter(val label: String) {
    ALL("Tudo"),
    ERRORS("Erros"),
    WARNINGS("Avisos"),
    SYSTEM("Sistema")
}

private fun format(e: LogEntry): String {
    val time = SimpleDateFormat("dd/MM HH:mm:ss.SSS", Locale.ROOT).format(Date(e.time))
    return "$time [${e.tag}] ${e.message}"
}

/** Logcat do próprio processo (não exige permissão). */
private fun readLogcat(): List<String> = runCatching {
    ProcessBuilder("logcat", "-d", "-v", "time", "-t", "500", "--pid=${Process.myPid()}")
        .redirectErrorStream(true).start()
        .inputStream.bufferedReader().useLines { lines -> lines.map(::redactSecrets).toList() }
}.getOrElse { listOf("Logcat indisponível: ${it.message}") }

@Composable
internal fun ConsoleScreen(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val entries by AppLog.entries.collectAsState()
    var filter by remember { mutableStateOf(ConsoleFilter.ALL) }
    var search by remember { mutableStateOf("") }
    var system by remember { mutableStateOf(emptyList<String>()) }

    LaunchedEffect(filter) {
        if (filter == ConsoleFilter.SYSTEM) system = withContext(Dispatchers.IO) { readLogcat() }
    }

    val errCount = remember(entries) { entries.count { it.level == LogLevel.ERROR } }
    val warnCount = remember(entries) { entries.count { it.level == LogLevel.WARN } }

    // Mais recentes primeiro.
    val lines: List<Pair<LogLevel, String>> = remember(entries, filter, system, search) {
        val base = if (filter == ConsoleFilter.SYSTEM) {
            system.asReversed().map { LogLevel.INFO to it }
        } else {
            entries.asReversed().filter {
                filter == ConsoleFilter.ALL ||
                    (filter == ConsoleFilter.ERRORS && it.level == LogLevel.ERROR) ||
                    (filter == ConsoleFilter.WARNINGS && it.level == LogLevel.WARN)
            }.map { it.level to format(it) }
        }
        val q = search.trim()
        if (q.isBlank()) base else base.filter { it.second.contains(q, ignoreCase = true) }
    }

    // Limite para não estourar o Binder ao copiar/compartilhar.
    fun dump() = lines.joinToString("\n") { "${it.first} ${it.second}" }.take(100_000)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = cs.background, contentColor = cs.onBackground) {
            Column(Modifier.safeDrawingPadding()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar")
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Console", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${lines.size} registro(s)", fontSize = 11.sp, color = cs.onSurfaceVariant)
                    }
                    IconButton(enabled = lines.isNotEmpty(), onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("Prismind Console", dump()))
                        Toast.makeText(context, "Copiado", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Default.ContentCopy, "Copiar") }
                    IconButton(enabled = lines.isNotEmpty(), onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, dump())
                        runCatching { context.startActivity(Intent.createChooser(send, "Compartilhar logs")) }
                            .onFailure { AppLog.e("Console", "Falha ao compartilhar", it) }
                    }) { Icon(Icons.Default.Share, "Compartilhar") }
                    IconButton(enabled = filter != ConsoleFilter.SYSTEM, onClick = { AppLog.clear() }) {
                        Icon(Icons.Default.DeleteOutline, "Limpar")
                    }
                }
                HorizontalDivider(color = cs.outlineVariant)

                // Partitioned filter bar + search
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SegmentedOptionBar(
                        options = ConsoleFilter.values().toList(),
                        selected = filter,
                        onSelect = { filter = it },
                        label = { it.label },
                        badge = { tab ->
                            when (tab) {
                                ConsoleFilter.ERRORS -> if (errCount > 0) "$errCount" else null
                                ConsoleFilter.WARNINGS -> if (warnCount > 0) "$warnCount" else null
                                else -> null
                            }
                        },
                        compact = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Filtrar logs…", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(17.dp)) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Close, "Limpar filtro", Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
                    )
                }

                if (lines.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Terminal, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(30.dp))
                        Text(
                            if (search.isBlank()) "Nenhum registro nesta seção." else "Nenhum log para \"$search\".",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                } else {
                    SelectionContainer(Modifier.weight(1f)) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(lines) { (level, text) ->
                                val tint = when (level) {
                                    LogLevel.ERROR -> cs.error
                                    LogLevel.WARN -> cs.primary
                                    LogLevel.INFO -> cs.onSurfaceVariant
                                }
                                val bg = when (level) {
                                    LogLevel.ERROR -> cs.error.copy(alpha = 0.07f)
                                    LogLevel.WARN -> cs.primary.copy(alpha = 0.06f)
                                    LogLevel.INFO -> cs.surfaceContainerLow
                                }
                                val shortTag = when (level) {
                                    LogLevel.ERROR -> "ERR"
                                    LogLevel.WARN -> "WRN"
                                    LogLevel.INFO -> "INF"
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = bg,
                                    border = null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = tint.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                shortTag,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                color = tint,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = cs.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
