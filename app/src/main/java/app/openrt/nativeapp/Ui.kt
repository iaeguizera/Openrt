package app.openrt.nativeapp

import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import app.openrt.nativeapp.ui.theme.Palette
import app.openrt.nativeapp.ui.ChatViewModel
import app.openrt.nativeapp.ui.chat.AssistantMessageBubble
import app.openrt.nativeapp.ui.chat.ChatEmptyState
import app.openrt.nativeapp.ui.chat.UserMessageBubble
import app.openrt.nativeapp.ui.components.Answer
import app.openrt.nativeapp.ui.components.MinimalErrorBanner
import app.openrt.nativeapp.ui.components.ModelRow
import app.openrt.nativeapp.ui.components.OpenrtLogoMark
import app.openrt.nativeapp.ui.components.OpenrtWordmark
import app.openrt.nativeapp.ui.components.OptionSectionCard
import app.openrt.nativeapp.ui.components.OptionSectionHeader
import app.openrt.nativeapp.ui.components.SectionLabel
import app.openrt.nativeapp.ui.components.SegmentedOptionBar
import app.openrt.nativeapp.ui.drawer.ConversationDrawerContent
import app.openrt.nativeapp.ui.settings.SettingsPayload
import app.openrt.nativeapp.ui.settings.ConsoleScreen
import app.openrt.nativeapp.ui.settings.MemoriesSheetContent
import app.openrt.nativeapp.ui.settings.RemindersSheetContent
import app.openrt.nativeapp.ui.settings.SettingsSheetContent
import app.openrt.nativeapp.ui.theme.AppTypography
import app.openrt.nativeapp.ui.theme.openrtColorScheme
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

import androidx.compose.ui.graphics.lerp
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

private data class PendingConfirmation(
    val message: String,
    val deferred: CompletableDeferred<Boolean>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenrtApp(chatViewModel: ChatViewModel, onTheme: (Boolean) -> Unit) {
    val uiState by chatViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("openrt", Context.MODE_PRIVATE) }
    val keyVault = remember { ApiKeyVault(context).also { it.migrateLegacy(context) } }
    val api = remember { OpenRouter() }
    val store = remember { ConversationStore(context) }
    val customProviderStore = remember { CustomProviderStore(context, keyVault) }
    var customProviders by remember { mutableStateOf(customProviderStore.list()) }
    var showMemories by remember { mutableStateOf(false) }
    var memoriesList by remember { mutableStateOf(store.listMemoriesWithCategory()) }
    var showReminders by remember { mutableStateOf(false) }
    var remindersList by remember { mutableStateOf(ReminderStore.list(context)) }
    var notifPrefs by remember { mutableStateOf(NotificationHelper.readPrefs(context)) }
    var hasNotifPermission by remember { mutableStateOf(NotificationHelper.hasPermission(context)) }
    var showBackupPassDialog by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    var matchingConvoIds by remember { mutableStateOf<Set<String>?>(null) }
    val webTools = remember { OpenWebTools(context, store) }
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()

    var dark by remember { mutableStateOf(prefs.getBoolean("dark", systemDark)) }
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var dynamicColor by remember { mutableStateOf(prefs.getBoolean("dynamic_color", false)) }
    var key by remember { mutableStateOf(keyVault.get("key")) }
    var groqKey by remember { mutableStateOf(keyVault.get("groq_key")) }
    var cerebrasKey by remember { mutableStateOf(keyVault.get("cerebras_key")) }
    var geminiKey by remember { mutableStateOf(keyVault.get("gemini_key")) }
    var enableTools by remember { mutableStateOf(prefs.getBoolean("enable_tools", true)) }
    var model by remember { mutableStateOf(prefs.getString("model", AUTO) ?: AUTO) }
    var system by remember {
        mutableStateOf(
            if (prefs.getInt("system_prompt_version", 1) < 3) {
                prefs.edit().putString("system", OPENRT_SYSTEM_PROMPT).putInt("system_prompt_version", 3).apply()
                OPENRT_SYSTEM_PROMPT
            } else {
                prefs.getString("system", null)?.replace("- Nome: OpenRT.", "- Nome: Prismind.")?.takeIf { it.isNotBlank() } ?: OPENRT_SYSTEM_PROMPT
            }
        )
    }
    var privacy by remember { mutableStateOf(prefs.getBoolean("privacy", false)) }
    var models by remember { mutableStateOf(listOf<ModelItem>()) }

    var activeConversationId by remember {
        mutableStateOf(prefs.getString("active_conversation_id", null) ?: store.newConversationId())
    }
    var conversations by remember { mutableStateOf(store.listConversations()) }
    var convoQuery by remember { mutableStateOf("") }
    LaunchedEffect(convoQuery, conversations) {
        val q = convoQuery.trim()
        matchingConvoIds = if (q.length < 2) null else withContext(Dispatchers.IO) {
            store.findConversationIdsMatching(q)
        }
    }
    var messages by remember { mutableStateOf(store.loadMessages(activeConversationId)) }
    var pendingConfirm by remember { mutableStateOf<PendingConfirmation?>(null) }
    var deleteCandidate by remember { mutableStateOf<ConversationSummary?>(null) }

    var prompt by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(uiState.sharedText) {
        chatViewModel.consumeSharedText()?.let {
            prompt = if (prompt.isBlank()) it else "$prompt\n$it"
        }
    }
    LaunchedEffect(uiState.pendingOpenReminders) {
        if (chatViewModel.consumeOpenReminders()) {
            remindersList = ReminderStore.list(context)
            showReminders = true
        }
    }
    var live by remember { mutableStateOf("") }
    var toolStatus by remember { mutableStateOf("") }
    var groqModels by remember { mutableStateOf(listOf<String>()) }
    var cerebrasModels by remember { mutableStateOf(listOf<String>()) }
    var geminiModels by remember { mutableStateOf(listOf<String>()) }
    var activeModel by remember { mutableStateOf("") }
    var activeUpstreamProvider by remember { mutableStateOf<String?>(null) }
    var showThinkingInfo by remember { mutableStateOf(false) }
    fun defaultActiveProvider(): String = when {
        model.startsWith("custom:") && customProviders.any { model == "custom:${it.id}" } ->
            customProviders.first { model == "custom:${it.id}" }.let { "Custom · ${it.name}" }
        (model == AUTO_GEMINI || model.startsWith("gemini:")) && geminiKey.isNotBlank() -> "Gemini"
        (model == AUTO_GROQ || model.startsWith("groq:")) && groqKey.isNotBlank() -> "Groq"
        (model == AUTO_CEREBRAS || model.startsWith("cerebras:")) && cerebrasKey.isNotBlank() -> "Cerebras"
        key.isNotBlank() -> "OpenRouter"
        geminiKey.isNotBlank() -> "Gemini"
        groqKey.isNotBlank() -> "Groq"
        cerebrasKey.isNotBlank() -> "Cerebras"
        else -> ""
    }
    var activeProvider by remember { mutableStateOf(defaultActiveProvider()) }
    var failure by remember { mutableStateOf<MinimalError?>(null) }
    var generating by remember { mutableStateOf(false) }
    var generationJob by remember { mutableStateOf<Job?>(null) }
    var generationToken by remember { mutableStateOf(0L) }
    var sessionTextFile by remember { mutableStateOf<Pair<String, String>?>(null) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || NotificationHelper.hasPermission(context)
    }
    fun maybeRequestNotificationPermission() {
        hasNotifPermission = NotificationHelper.hasPermission(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
    var showSettings by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var showConsole by remember { mutableStateOf(false) }
    var showQuickMenu by remember { mutableStateOf(false) }
    val logEntries by AppLog.entries.collectAsState()
    val errorCount = remember(logEntries) { logEntries.count { it.level == LogLevel.ERROR } }
    val hasAnyApiKey = key.isNotBlank() || groqKey.isNotBlank() || cerebrasKey.isNotBlank() || geminiKey.isNotBlank() || customProviders.isNotEmpty()

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val list = rememberLazyListState()
    var follow by remember { mutableStateOf(true) }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged, list.isScrollInProgress) {
        if (dragged) follow = false
        else if (!list.isScrollInProgress && !list.canScrollForward) follow = true
    }
    var ttsReady by remember { mutableStateOf(false) }
    var speakingIndex by remember { mutableStateOf(-1) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val tts = remember {
        TextToSpeech(context.applicationContext) { status ->
            mainHandler.post { ttsReady = status == TextToSpeech.SUCCESS }
        }
    }
    DisposableEffect(Unit) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { mainHandler.post { speakingIndex = -1 } }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { AppLog.w("Voz", "Falha na leitura em voz alta"); mainHandler.post { speakingIndex = -1 } }
        })
        onDispose {
            tts.stop()
            tts.setOnUtteranceProgressListener(null)
            mainHandler.removeCallbacksAndMessages(null)
            tts.shutdown()
        }
    }

    LaunchedEffect(dark) { onTheme(dark) }
    LaunchedEffect(activeConversationId) {
        prefs.edit().putString("active_conversation_id", activeConversationId).apply()
    }
    LaunchedEffect(uiState.pendingConversationId) {
        val requestedId = chatViewModel.consumePendingConversationId() ?: return@LaunchedEffect
        if (!generating && requestedId != activeConversationId) {
            val loaded = withContext(Dispatchers.IO) { store.loadMessages(requestedId) }
            if (loaded.isNotEmpty()) {
                activeConversationId = requestedId
                messages = loaded
                failure = null
                live = ""
                toolStatus = ""
                follow = true
            }
        }
    }
    LaunchedEffect(messages, activeConversationId) {
        if (messages.isNotEmpty()) {
            withContext(Dispatchers.IO) { store.saveConversation(activeConversationId, messages) }
            conversations = withContext(Dispatchers.IO) { store.listConversations() }
        }
    }
    LaunchedEffect(messages.size, live, toolStatus, failure) {
        if (follow && messages.isNotEmpty()) {
            list.scrollToItem((list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0), Int.MAX_VALUE / 2)
        }
    }
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }

    fun toast(t: String) {
        AppLog.i("Aviso", t)
        Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
    }
    fun logFailure(what: String, error: Throwable) = AppLog.e("App", what, error)
    fun copy(t: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("Prismind", t))
        toast("Copiado")
    }
    fun shareText(title: String, body: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Compartilhar"))
        }.onFailure { logFailure("Compartilhar", it); toast("Nenhum app disponível para compartilhar") }
    }
    fun openWhatsApp(draft: WhatsAppDraft) {
        val opened = listOf("com.whatsapp", "com.whatsapp.w4b").any { pkg ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(draft.url)).setPackage(pkg))
            }.onFailure { logFailure("WhatsApp ($pkg)", it) }.isSuccess
        }
        if (!opened) toast("Whatsapp não foi encontrado na sua lista de aplicativos")
    }
    val waAliases = remember { context.getSharedPreferences("wa_contacts", Context.MODE_PRIVATE) }
    var pickedContacts by remember { mutableIntStateOf(0) }
    var pendingWa by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<WhatsAppDraft?>(null) }
    // Seletor do sistema: não exige permissão de contatos.
    val pickContact = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val draft = pendingWa
        pendingWa = null
        val uri = result.data?.data
        if (draft != null && uri != null) {
            val number = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()
            val phone = number?.let(::contactNumber)
            if (phone != null) draft.contact?.let {
                waAliases.edit().putString(aliasKey(it), phone).apply()
                pickedContacts++
            }
            if (phone == null) toast("Não li o número (falta o DDD?). Escolha o contato no WhatsApp.")
            openWhatsApp(draft.copy(phone = phone))
        }
    }
    fun saveAlias(name: String, phone: String) {
        waAliases.edit().putString(aliasKey(name), phone).apply()
        pickedContacts++
    }
    fun pickFor(draft: WhatsAppDraft) {
        pendingWa = draft
        runCatching {
            pickContact.launch(Intent(Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
        }.onFailure { openWhatsApp(draft) }
    }
    fun sendWhatsApp(draft: WhatsAppDraft) {
        val name = draft.contact
        val phone = draft.phone
        if (phone == null && name != null) {
            pickFor(draft)
            return
        }
        if (name != null && phone != null) saveAlias(name, phone)
        openWhatsApp(draft)
    }
    fun draftsAt(idx: Int): List<WhatsAppDraft> {
        pickedContacts // recompõe o botão quando um contato é salvo
        return whatsAppDrafts(
            messages[idx].toolLogs,
            messages.take(idx).filter { it.role == "user" }.takeLast(2).reversed().map { it.content }
        ) { waAliases.getString(it, null) }
    }
    fun whatsAppActions(idx: Int) = draftsAt(idx).map { draft ->
        val name = draft.contact
        val phone = draft.phone
        val label = when {
            name != null && phone != null -> "Enviar para $name (final ${phone.takeLast(4)})"
            name != null -> "Escolher $name na agenda"
            phone != null -> "Enviar para +$phone"
            else -> "Enviar no WhatsApp"
        }
        val change: (() -> Unit)? = if (name != null && phone != null) ({ pickFor(draft) }) else null
        WhatsAppAction(label, { sendWhatsApp(draft) }, change)
    }
    fun exportConversationMarkdown() {
        if (messages.isEmpty()) {
            toast("Não há mensagens para exportar")
            return
        }
        val md = buildString {
            append("# Conversa Prismind\n\n")
            messages.forEach { msg ->
                val who = if (msg.role == "user") "Você" else "Prismind"
                append("## $who\n\n")
                if (msg.toolLogs.any { !it.startsWith(WHATSAPP_LOG) }) {
                    append("_Ações: ${msg.toolLogs.filterNot { it.startsWith(WHATSAPP_LOG) }.joinToString(" · ")}_\n\n")
                }
                append(msg.content.trim()).append("\n\n")
            }
        }
        shareText("Conversa Prismind.md", md)
    }
    fun toggleSpeak(index: Int, text: String) {
        if (!ttsReady) { toast("Voz indisponível neste aparelho"); return }
        if (speakingIndex == index) {
            tts.stop()
            speakingIndex = -1
            return
        }
        val ptBr = Locale.forLanguageTag("pt-BR")
        val langRes = tts.isLanguageAvailable(ptBr)
        tts.language = if (langRes >= TextToSpeech.LANG_AVAILABLE) ptBr else Locale.getDefault()
        speakingIndex = index
        tts.speak(stripMarkdownForSpeech(text).take(3900), TextToSpeech.QUEUE_FLUSH, null, "openrt_$index")
    }
    suspend fun confirmTool(call: ToolCallRequest, message: String): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pendingConfirm = PendingConfirmation(message, deferred)
        return try {
            deferred.await()
        } finally {
            if (pendingConfirm?.deferred === deferred) pendingConfirm = null
        }
    }
    fun startNewConversation() {
        if (generating) { toast("Aguarde a resposta terminar"); return }
        tts.stop()
        if (messages.isNotEmpty()) {
            store.saveConversation(activeConversationId, messages)
            toast("Conversa salva")
        }
        activeConversationId = store.newConversationId()
        messages = emptyList()
        failure = null
        generationToken++
        prompt = ""
        file = null
        sessionTextFile = null
        toolStatus = ""
        live = ""
        conversations = store.listConversations()
    }
    fun openConversation(summary: ConversationSummary) {
        if (generating) { toast("Aguarde a resposta terminar"); return }
        tts.stop()
        generationToken++
        follow = true
        activeConversationId = summary.id
        messages = store.loadMessages(summary.id)
        sessionTextFile = null
        failure = null
        live = ""
        toolStatus = ""
        scope.launch { drawer.close() }
    }

    fun dispatchChat(
        userText: String,
        attached: Pair<String, String>?,
        baseMessages: List<ChatMsg>,
        appendUserMessage: Boolean,
        customSystem: String = system,
        allowTools: Boolean = enableTools,
        backupOnFailure: List<ChatMsg>? = null
    ) {
        val runToken = ++generationToken
        val runConvoId = activeConversationId
        fun isCurrentRun() = generationToken == runToken && activeConversationId == runConvoId
        generationJob = sendMessage(
            text = userText,
            file = attached,
            key = key,
            groqKey = groqKey,
            cerebrasKey = cerebrasKey,
            geminiKey = geminiKey,
            customProviders = customProviders,
            customProviderStore = customProviderStore,
            model = model,
            system = customSystem,
            privacy = privacy,
            enableTools = allowTools,
            api = api,
            webTools = webTools,
            store = store,
            old = baseMessages,
            scope = scope,
            update = { if (isCurrentRun()) messages = it },
            live = { if (isCurrentRun()) live = it },
            toolStatus = { if (isCurrentRun()) toolStatus = it },
            providerStatus = { provider, usedModel, upstream ->
                if (isCurrentRun()) {
                    activeProvider = provider
                    activeModel = usedModel
                    activeUpstreamProvider = upstream
                }
            },
            fail = { err, throwable ->
                if (isCurrentRun()) {
                    if (err.isBlank()) {
                        failure = null
                    } else {
                        if (backupOnFailure != null) messages = backupOnFailure
                        val minimal = formatMinimalError(err, throwable)
                        if (minimal.title == "Limite atingido" && OpenrtLifecycleState.isAppInForeground) maybeRequestNotificationPermission()
                        NotificationHelper.notifyBackgroundError(context, runConvoId, minimal)
                        failure = minimal
                    }
                }
            },
            busy = { if (isCurrentRun()) generating = it },
            onConfirmTool = ::confirmTool,
            onComplete = { provider, content ->
                NotificationHelper.notifyResponseReady(context, runConvoId, provider, content)
            },
            appendUserMessage = appendUserMessage
        )
    }

    fun send() {
        if (generating || (prompt.isBlank() && file == null)) return
        follow = true
        val text = prompt.trim()
        val attached = file
        prompt = ""
        file = null
        fun showToolResult(label: String, result: String) {
            messages = messages + ChatMsg("user", "$label: $text") + ChatMsg("assistant", result)
        }
        when {
            attached == null && (text.equals("/remind", true) || text.startsWith("/remind ", true)) -> {
                val parsed = parseReminderCommand(text.substringAfter("/remind", ""))
                if (parsed == null) {
                    showToolResult(
                        "Lembrete",
                        "Use `/remind 15m Texto`, `/remind 1h30m Texto` ou `/remind 18:30 Texto`."
                    )
                } else {
                    maybeRequestNotificationPermission()
                    runCatching {
                        val item = ReminderStore.schedule(context, parsed.text, parsed.triggerAtMs)
                        remindersList = ReminderStore.list(context)
                        "Lembrete agendado para **${formatReminderTimestamp(item.triggerAtMs)}** (${formatRelativeTime(item.triggerAtMs)}): ${item.text}"
                    }.onSuccess { showToolResult("Lembrete", it) }
                        .onFailure { failure = formatMinimalError(it.message.orEmpty(), it) }
                }
                return
            }
            attached == null && text.startsWith("/remember ", true) -> { showToolResult("Memória", webTools.remember(text.substringAfter(' '))); return }
            attached == null && text.equals("/memory", true) -> { showToolResult("Memória", webTools.showMemories()); return }
            attached == null && (text.equals("/forget", true) || text.startsWith("/forget ", true)) -> { showToolResult("Memória", webTools.forget(text.substringAfter("/forget", ""))); return }
            attached == null && (text.equals("/history", true) || text.startsWith("/history ", true)) -> {
                val query = text.substringAfter("/history", "").trim()
                val dbHits = store.searchMessages(query, limit = 12)
                val legacy = webTools.retrieve(query)
                val combined = buildString {
                    if (dbHits.isNotEmpty()) {
                        append("Conversas salvas para '$query':\n\n")
                        dbHits.forEach { append("- [${it.first}] ${it.second.take(600)}\n") }
                        append('\n')
                    }
                    append(legacy)
                }
                showToolResult("Histórico", combined)
                return
            }
            attached == null && (text.startsWith("/search ", true) || text.startsWith("/extract ", true)) -> {
                val hasChatApi = key.isNotBlank() || groqKey.isNotBlank() || cerebrasKey.isNotBlank() ||
                    geminiKey.isNotBlank() || (model.startsWith("custom:") && customProviders.any { model == "custom:${it.id}" })
                val isSearch = text.startsWith("/search ", true)
                val argument = text.substringAfter(' ').trim()
                val runToken = ++generationToken
                val runConvoId = activeConversationId
                fun isCurrentRun() = generationToken == runToken && activeConversationId == runConvoId
                val baseWithUser = messages + ChatMsg("user", text)
                messages = baseWithUser
                generating = true
                failure = null
                live = ""
                toolStatus = if (isSearch) "Pesquisando: $argument…" else "Extraindo página…"
                generationJob = scope.launch {
                    try {
                        val toolContent = if (isSearch) webTools.search(argument) else webTools.extract(argument)
                        if (!isCurrentRun()) return@launch
                        val logLabel = if (isSearch) "Pesquisou: $argument" else "Extraiu: $argument"
                        if (hasChatApi) {
                            // Keep untrusted web data in the user turn (never in the system prompt).
                            val analysisPrompt = if (isSearch) {
                                "Analise os resultados da pesquisa para \"$argument\", informe limitações e cite os URLs literalmente.\n\n${toolContent.take(10_000)}"
                            } else {
                                "Responda com base no conteúdo extraído de $argument e indique a URL de origem.\n\n${toolContent.take(10_000)}"
                            }
                            val historyForModel = baseWithUser.dropLast(1) + ChatMsg("user", analysisPrompt, listOf(logLabel))
                            val innerJob = sendMessage(
                                text = analysisPrompt,
                                file = null,
                                key = key,
                                groqKey = groqKey,
                                cerebrasKey = cerebrasKey,
                                geminiKey = geminiKey,
                                customProviders = customProviders,
                                customProviderStore = customProviderStore,
                                model = model,
                                system = system,
                                privacy = privacy,
                                enableTools = false,
                                api = api,
                                webTools = webTools,
                                store = store,
                                old = historyForModel,
                                scope = this,
                                update = { updated ->
                                    if (isCurrentRun()) {
                                        // Keep the concise /search or /extract command visible in the UI.
                                        messages = if (updated.size >= baseWithUser.size && updated.getOrNull(baseWithUser.lastIndex)?.role == "user") {
                                            baseWithUser + updated.drop(baseWithUser.size)
                                        } else updated
                                    }
                                },
                                live = { if (isCurrentRun()) live = it },
                                toolStatus = { if (isCurrentRun()) toolStatus = it },
                                providerStatus = { provider, usedModel, upstream ->
                                    if (isCurrentRun()) {
                                        activeProvider = provider
                                        activeModel = usedModel
                                        activeUpstreamProvider = upstream
                                    }
                                },
                                fail = { err, throwable ->
                                    if (isCurrentRun()) {
                                        if (err.isBlank()) {
                                            failure = null
                                        } else {
                                            val minimal = formatMinimalError(err, throwable)
                                            if (minimal.title == "Limite atingido" && OpenrtLifecycleState.isAppInForeground) maybeRequestNotificationPermission()
                                            NotificationHelper.notifyBackgroundError(context, runConvoId, minimal)
                                            failure = minimal
                                        }
                                    }
                                },
                                busy = { if (isCurrentRun()) generating = it },
                                onConfirmTool = ::confirmTool,
                                onComplete = { provider, content ->
                                    NotificationHelper.notifyResponseReady(context, runConvoId, provider, content)
                                },
                                appendUserMessage = false
                            )
                            if (innerJob != null) {
                                innerJob.join()
                            } else if (isCurrentRun()) {
                                // Guard against early validation returns leaving generating stuck true.
                                toolStatus = ""
                                generating = false
                            }
                        } else {
                            messages = baseWithUser + ChatMsg("assistant", toolContent, listOf(logLabel))
                            toolStatus = ""
                            generating = false
                        }
                    } catch (e: CancellationException) {
                        if (isCurrentRun()) {
                            toolStatus = ""
                            generating = false
                        }
                        throw e
                    } catch (e: Exception) {
                        AppLog.e("Web", "Falha na ferramenta web", e)
                        if (isCurrentRun()) {
                            val minimal = formatMinimalError(e.message ?: "Falha na ferramenta web", e)
                            NotificationHelper.notifyBackgroundError(context, runConvoId, minimal)
                            failure = minimal
                            toolStatus = ""
                            generating = false
                        }
                    }
                }
                return
            }
        }
        val selectedCustomProvider = model.startsWith("custom:") && customProviders.any { model == "custom:${it.id}" }
        if (key.isBlank() && groqKey.isBlank() && cerebrasKey.isBlank() && geminiKey.isBlank() && !selectedCustomProvider) {
            prompt = text
            file = attached
            showSettings = true
            toast("Configure ao menos uma API")
            return
        }
        if (attached != null) {
            val mime = attached.second.substringAfter("data:").substringBefore(";")
            sessionTextFile = if (isTextAttachment(attached.first, mime) && attached.second.length <= 36_000) attached else null
        }
        dispatchChat(text, attached, messages, appendUserMessage = true)
    }

    fun regenerateLast() {
        if (generating || messages.isEmpty()) return
        val lastUserIdx = messages.indexOfLast { it.role == "user" }
        if (lastUserIdx < 0) return
        val command = messages[lastUserIdx].content
        if (command.startsWith("/search ", true) || command.startsWith("/extract ", true)) {
            val draft = prompt
            val draftFile = file
            messages = messages.take(lastUserIdx)
            prompt = command
            file = null
            send()
            prompt = draft
            file = draftFile
            return
        }
        val backup = messages
        val trimmed = messages.take(lastUserIdx + 1)
        val lastPrompt = messages[lastUserIdx].content
        if ("[Anexo enviado:" in lastPrompt && sessionTextFile == null) {
            toast("Anexe o arquivo de novo para gerar outra resposta")
            return
        }
        val reused = if ("[Anexo enviado:" in lastPrompt) sessionTextFile else null
        dispatchChat(lastPrompt, reused, trimmed, appendUserMessage = false, backupOnFailure = backup)
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                prompt = if (prompt.isBlank()) spoken else "$prompt $spoken"
            }
        }
    }

    fun launchVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale sua pergunta para o Prismind")
        }
        runCatching { speechLauncher.launch(intent) }
            .onFailure { logFailure("Ditado por voz", it); toast("Reconhecimento de voz indisponível neste aparelho") }
    }

    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val pass = backupPassphrase.takeIf { it.isNotBlank() }
        backupPassphrase = ""
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val data = store.exportBackup(passphrase = pass).toByteArray(Charsets.UTF_8)
                    require(data.size.toLong() <= MAX_BACKUP_FILE_BYTES) {
                        "Backup maior que o limite permitido (${MAX_BACKUP_FILE_BYTES / (1024L * 1024L)} MB)."
                    }
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Não foi possível abrir o destino do backup.")
                    output.use { it.write(data) }
                }
            }.onSuccess { toast(if (pass != null) "Backup cifrado salvo" else "Backup salvo") }
                .onFailure { logFailure("Salvar backup", it); toast(formatMinimalError(it.message.orEmpty(), it).compactText) }
        }
    }
    fun performRestore(jsonText: String, pass: String?) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.importBackup(jsonText, passphrase = pass) }
            }.onSuccess {
                conversations = store.listConversations()
                memoriesList = store.listMemoriesWithCategory()
                pendingRestoreJson = null
                restorePassphrase = ""
                toast("Conversas restauradas: $it")
            }.onFailure { err ->
                logFailure("Restaurar backup", err)
                toast(formatMinimalError(err.message.orEmpty(), err).compactText)
            }
        }
    }
    val backupOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Não foi possível abrir o arquivo de backup.")
                    String(input.use { readBackupBytes(it) }, Charsets.UTF_8)
                }
            }.onSuccess { jsonText ->
                val isEncrypted = runCatching {
                    org.json.JSONObject(jsonText).optString("format") == BackupManager.FORMAT_ENCRYPTED
                }.getOrDefault(false)
                if (isEncrypted) {
                    pendingRestoreJson = jsonText
                    restorePassphrase = ""
                } else {
                    performRestore(jsonText, null)
                }
            }.onFailure { logFailure("Restaurar backup", it); toast(formatMinimalError(it.message.orEmpty(), it).compactText) }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    val maxBytes = 4L * 1024 * 1024
                    var name = "arquivo"
                    var declaredSize = -1L
                    resolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                        null,
                        null,
                        null
                    )?.use { c ->
                        if (c.moveToFirst()) {
                            val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                            val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !c.isNull(sizeIdx)) declaredSize = c.getLong(sizeIdx)
                        }
                    }
                    if (declaredSize > maxBytes) error("Arquivo maior que 4 MB")
                    val bytes = resolver.openInputStream(uri)?.use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > maxBytes) error("Arquivo maior que 4 MB")
                            out.write(buffer, 0, count)
                        }
                        out.toByteArray()
                    } ?: error("Não foi possível abrir o arquivo")
                    val mime = resolver.getType(uri) ?: "application/octet-stream"
                    name to "data:$mime;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                }
            }.onSuccess { file = it }.onFailure { logFailure("Ler anexo", it); toast(formatMinimalError(it.message.orEmpty(), it).compactText) }
        }
    }

    val modelLabel = when {
        model.startsWith("custom:") -> customProviders.firstOrNull { model == "custom:${it.id}" }?.let { "Custom · ${it.name}" } ?: "Provedor personalizado"
        model == AUTO_GEMINI -> "Gemini · Auto"
        model.startsWith("gemini:") -> "Gemini · ${model.removePrefix("gemini:").substringAfter('/')}"
        model == AUTO_GROQ -> "Groq · Auto"
        model.startsWith("groq:") -> "Groq · ${model.removePrefix("groq:").substringAfter('/')}"
        model == AUTO_CEREBRAS -> "Cerebras · Auto"
        model.startsWith("cerebras:") -> "Cerebras · ${model.removePrefix("cerebras:").substringAfter('/')}"
        key.isBlank() && geminiKey.isNotBlank() -> "Gemini · Auto"
        key.isBlank() && groqKey.isNotBlank() -> "Groq · Auto"
        key.isBlank() && cerebrasKey.isNotBlank() -> "Cerebras · Auto"
        model == AUTO -> "Automático"
        else -> model.substringAfter('/').removeSuffix(":free")
    }
    val filteredConversations = remember(conversations, convoQuery, matchingConvoIds) {
        val q = convoQuery.trim()
        if (q.isBlank()) conversations
        else conversations.filter { it.title.contains(q, true) || matchingConvoIds?.contains(it.id) == true }
    }
    val lastAssistantIndex = messages.indexOfLast { it.role == "assistant" }

    val activeColorScheme = openrtColorScheme(dark = dark, dynamicColor = dynamicColor, context = context)
    MaterialTheme(colorScheme = activeColorScheme, typography = AppTypography) {
        val cs = MaterialTheme.colorScheme
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isExpandedScreen = maxWidth >= 840.dp
            val pendingRemindersCount = remember(remindersList) { remindersList.count { !it.done } }
            val drawerSheetContent: @Composable () -> Unit = {
                ConversationDrawerContent(
                    conversations = filteredConversations,
                    activeConversationId = activeConversationId,
                    query = convoQuery,
                    onQueryChange = { convoQuery = it },
                    dark = dark,
                    generating = generating,
                    pendingRemindersCount = pendingRemindersCount,
                    errorCount = errorCount,
                    hasApiKey = hasAnyApiKey,
                    onNewConversation = { startNewConversation(); scope.launch { drawer.close() } },
                    onOpenConversation = { openConversation(it) },
                    onRequestDelete = { convo ->
                        if (generating) { toast("Aguarde a resposta terminar") } else { deleteCandidate = convo }
                    },
                    onTogglePin = { convo ->
                        store.setPinned(convo.id, !convo.pinned)
                        conversations = store.listConversations()
                    },
                    onRenameConversation = { convo, newTitle ->
                        if (store.renameConversation(convo.id, newTitle)) {
                            conversations = store.listConversations()
                            toast("Conversa renomeada")
                        }
                    },
                    onOpenReminders = {
                        remindersList = ReminderStore.list(context)
                        hasNotifPermission = NotificationHelper.hasPermission(context)
                        showReminders = true
                        scope.launch { drawer.close() }
                    },
                    onOpenMemories = {
                        memoriesList = store.listMemoriesWithCategory()
                        showMemories = true
                        scope.launch { drawer.close() }
                    },
                    onExportMarkdown = {
                        exportConversationMarkdown()
                        scope.launch { drawer.close() }
                    },
                    onToggleTheme = {
                        dark = !dark
                        prefs.edit().putBoolean("dark", dark).apply()
                    },
                    onOpenSettings = {
                        hasNotifPermission = NotificationHelper.hasPermission(context)
                        showSettings = true
                        scope.launch { drawer.close() }
                    },
                    onOpenConsole = {
                        showConsole = true
                        scope.launch { drawer.close() }
                    },
                    permanent = isExpandedScreen
                )
            }
            val mainContent: @Composable () -> Unit = {
            Scaffold(
                containerColor = cs.surfaceDim,
                topBar = {
                    Column {
                        CenterAlignedTopAppBar(
                            title = {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = cs.surfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClickLabel = "Trocar modelo", role = Role.Button) { showModels = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (hasAnyApiKey) cs.primary else cs.error.copy(alpha = 0.7f))
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            if (activeProvider.isNotBlank() && activeModel.isNotBlank()) {
                                                "$activeProvider · ${activeModel.substringAfter('/')}"
                                            } else modelLabel,
                                            color = cs.onBackground,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 168.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Icon(
                                            Icons.Default.KeyboardArrowDown,
                                            "Trocar modelo",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            navigationIcon = {
                                if (!isExpandedScreen) {
                                    Box {
                                        IconButton(onClick = { scope.launch { drawer.open() } }, modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(cs.surfaceContainerHigh)) {
                                            Icon(Icons.Default.Menu, "Menu")
                                        }
                                        if (errorCount > 0) {
                                            Box(
                                                Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(top = 11.dp, end = 11.dp)
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(cs.error)
                                            )
                                        }
                                    }
                                }
                            },
                            actions = {
                                Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    FilledIconButton(onClick = { scope.launch { drawer.open() } }, shape = RoundedCornerShape(50, 15, 15, 50), colors = IconButtonDefaults.filledIconButtonColors(containerColor = cs.surfaceContainerHigh, contentColor = cs.onSurface)) {
                                        Icon(Icons.Default.Search, "Buscar conversas")
                                    }
                                    FilledIconButton(enabled = !generating, onClick = { startNewConversation() }, shape = RoundedCornerShape(15, 50, 50, 15), colors = IconButtonDefaults.filledIconButtonColors(containerColor = cs.surfaceContainerHigh, contentColor = cs.onSurface)) {
                                        Icon(Icons.Default.AddComment, "Nova conversa")
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = cs.surfaceDim)
                        )
                    }
                },
                bottomBar = {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(cs.background)
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            // Minimalist docked error banner (always visible without scrolling)
                            AnimatedVisibility(
                                visible = failure != null,
                                enter = fadeIn() + slideInVertically { it / 2 },
                                exit = fadeOut() + slideOutVertically { it / 2 }
                            ) {
                                failure?.let { err ->
                                    Box(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                                        MinimalErrorBanner(
                                            error = err,
                                            canRetry = !generating && messages.lastOrNull()?.role == "user",
                                            onRetry = { failure = null; follow = true; regenerateLast() },
                                            onDismiss = { failure = null },
                                            onOpenConsole = { showConsole = true }
                                        )
                                    }
                                }
                            }

                            var thinkMode by remember { mutableStateOf(Extras.mode) }
                            val webCommands = remember {
                                listOf(
                                    "/search " to "Pesquisar",
                                    "/extract " to "Extrair URL",
                                    "/history " to "Histórico"
                                )
                            }
                            val personalCommands = remember {
                                listOf(
                                    "/remind 15m " to "Lembrete",
                                    "/remember " to "Lembrar",
                                    "/memory" to "Memórias",
                                    "/forget " to "Esquecer"
                                )
                            }
                            val typingSlash = prompt.startsWith("/") && !prompt.contains(" ")
                            val showCommandPanel = showQuickMenu || typingSlash

                            // Partitioned Quick Commands Bar (either toggled via button or triggered by '/')
                            AnimatedVisibility(
                                visible = showCommandPanel,
                                enter = fadeIn() + slideInVertically { it / 3 },
                                exit = fadeOut() + slideOutVertically { it / 3 }
                            ) {
                                val filterText = if (typingSlash) prompt.trim() else ""
                                val webMatches = webCommands.filter {
                                    filterText.isBlank() || it.first.startsWith(filterText, ignoreCase = true)
                                }
                                val personalMatches = personalCommands.filter {
                                    filterText.isBlank() || it.first.startsWith(filterText, ignoreCase = true)
                                }
                                if (webMatches.isNotEmpty() || personalMatches.isNotEmpty()) {
                                    OptionSectionCard(
                                        modifier = Modifier.widthIn(max = 760.dp),
                                        containerColor = cs.surfaceContainerLow
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (webMatches.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        "WEB",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 0.7.sp,
                                                        color = cs.onSurfaceVariant,
                                                        modifier = Modifier.padding(end = 2.dp)
                                                    )
                                                    webMatches.forEach { (cmd, desc) ->
                                                        AssistChip(
                                                            onClick = {
                                                                prompt = cmd
                                                                showQuickMenu = false
                                                            },
                                                            label = { Text("${cmd.trim()} · $desc", fontSize = 11.5.sp) }, border = null, colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                                        )
                                                    }
                                                }
                                            }
                                            if (webMatches.isNotEmpty() && personalMatches.isNotEmpty()) {
                                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.7f))
                                            }
                                            if (personalMatches.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        "PESSOAL",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 0.7.sp,
                                                        color = cs.onSurfaceVariant,
                                                        modifier = Modifier.padding(end = 2.dp)
                                                    )
                                                    personalMatches.forEach { (cmd, desc) ->
                                                        AssistChip(
                                                            onClick = {
                                                                prompt = cmd
                                                                showQuickMenu = false
                                                            },
                                                            label = { Text("${cmd.trim()} · $desc", fontSize = 11.5.sp) }, border = null, colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Surface(
    Modifier.widthIn(max = 760.dp).fillMaxWidth(),
    shape = RoundedCornerShape(32.dp),
    color = cs.surface,
    border = null
) {
    Column(Modifier.padding(8.dp)) {
        AnimatedVisibility(visible = file != null) {
                                        file?.let {
                                            InputChip(
                                                selected = false,
                                                onClick = { file = null },
                                                label = { Text(it.first, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp) },
                                                trailingIcon = { Icon(Icons.Default.Close, "Remover anexo", Modifier.size(16.dp)) },
                                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp), border = null, colors = androidx.compose.material3.InputChipDefaults.inputChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
            var plusMenu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { plusMenu = true }, modifier = Modifier.size(44.dp).clip(CircleShape).background(cs.surfaceVariant)) {
                    Icon(Icons.Default.Add, "Mais opções")
                }
                DropdownMenu(expanded = plusMenu, onDismissRequest = { plusMenu = false }) {
                    DropdownMenuItem(text = { Text("Anexar arquivo") }, onClick = { plusMenu = false; runCatching { picker.launch(arrayOf("*/*")) }.onFailure { toast("Nenhum app disponível para abrir arquivos") } })
                    DropdownMenuItem(text = { Text("Comandos rápidos") }, onClick = { plusMenu = false; showQuickMenu = !showQuickMenu })
                    HorizontalDivider()
                    ThinkMode.values().forEach { m ->
                        DropdownMenuItem(
                            text = { Text(if (m == thinkMode) "✓ ${m.label}" else m.label) },
                            onClick = { plusMenu = false; thinkMode = m; Extras.mode = m }
                        )
                    }
                    DropdownMenuItem(text = { Text("Sobre o modo Pensamento") }, onClick = { plusMenu = false; showThinkingInfo = true })
                }
            }
            BasicTextField(
                                        value = prompt,
                                        onValueChange = { prompt = it },
                                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                                        maxLines = 6,
                                        textStyle = TextStyle(color = cs.onSurface, fontSize = 16.sp, lineHeight = 24.sp),
                                        cursorBrush = SolidColor(cs.primary),
                                        decorationBox = { inner ->
                                            Box {
                                                if (prompt.isEmpty()) Text("Pergunte ou digite / para comandos…", color = cs.onSurfaceVariant, fontSize = 16.sp)
                                                inner()
                                            }
                                        }
                                    )
                                    IconButton(onClick = { launchVoiceInput() }, modifier = Modifier.size(44.dp).clip(CircleShape).background(cs.surfaceVariant)) {
                Icon(Icons.Default.Mic, "Ditado por voz")
            }
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                                            onClick = {
                                                if (generating) {
                                                    generationJob?.cancel()
                                                    toolStatus = ""
                                                    live = ""
                                                    generating = false
                                                    failure = MinimalError(
                                                        title = "Geração interrompida",
                                                        hint = "Texto parcial preservado",
                                                        canRetry = false,
                                                        severity = ErrorSeverity.INFO
                                                    )
                                                } else {
                                                    showQuickMenu = false
                                                    send()
                                                }
                                            },
                                            enabled = generating || prompt.isNotBlank() || file != null,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = Palette.Electric,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            if (generating) Icon(Icons.Default.Stop, "Parar", Modifier.size(18.dp))
                                            else Icon(Icons.Default.ArrowUpward, "Enviar", Modifier.size(18.dp))
                                        }
        }
    }
}
Text(
                                "A IA pode cometer erros. Verifique informações importantes.",
                                color = cs.onSurfaceVariant.copy(alpha = 0.8f),
                                fontSize = 10.5.sp
                            )
                            if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) {
                                Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    listOf(
                                        Triple(Icons.Default.Forum, "Conversa") { showQuickMenu = false },
                                        Triple(Icons.Default.NotificationsNone, "Lembretes") {
                                            remindersList = ReminderStore.list(context)
                                            hasNotifPermission = NotificationHelper.hasPermission(context)
                                            showReminders = true
                                        },
                                        Triple(Icons.Default.Psychology, "Memórias") {
                                            memoriesList = store.listMemoriesWithCategory()
                                            showMemories = true
                                        },
                                        Triple(Icons.Default.Terminal, "Console") { showConsole = true }
                                    ).forEachIndexed { n, (icon, name, open) ->
                                        IconButton(onClick = { open() }, modifier = Modifier.width(64.dp).clip(RoundedCornerShape(50)).background(if (n == 0) cs.surfaceVariant else Color.Transparent)) {
                                            Icon(icon, name, tint = if (n == 0) cs.onSurface else cs.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.fillMaxSize().padding(pad).clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(cs.background), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        Modifier.widthIn(max = 760.dp).fillMaxSize(),
                        state = list,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (messages.isEmpty()) item {
                            ChatEmptyState(
                                modelLabel = modelLabel,
                                enableTools = enableTools,
                                onOpenModels = { showModels = true },
                                onQuickPrompt = { prompt = it }
                            )
                        }
                        itemsIndexed(messages) { idx, msg ->
                            if (msg.role == "user") {
                                UserMessageBubble(
                                    msg = msg,
                                    dark = dark,
                                    onCopy = { copy(it) },
                                    onEdit = { prompt = it }
                                )
                            } else {
                                val whatsApp = whatsAppActions(idx)
                                AssistantMessageBubble(
                                    msg = msg,
                                    isSpeaking = speakingIndex == idx,
                                    canRegenerate = idx == lastAssistantIndex && !generating,
                                    onCopy = { copy(it) },
                                    onToggleSpeak = { toggleSpeak(idx, msg.content) },
                                    onShare = { shareText("Resposta Prismind", msg.content) },
                                    onRegenerate = { regenerateLast() },
                                    whatsApp = whatsApp
                                )
                            }
                        }
                        if (generating) item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (toolStatus.isNotBlank()) {
                                    val routeSwitching = toolStatus.startsWith("Alternando") || toolStatus.startsWith("Reconectando")
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = cs.surfaceVariant.copy(alpha = 0.85f),
                                        border = null
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (routeSwitching) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_route_switch),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = cs.primary
                                                )
                                            } else {
                                                CircularProgressIndicator(
                                                    Modifier.size(12.dp), strokeWidth = 1.6.dp, color = cs.primary
                                                )
                                            }
                                            Spacer(Modifier.width(7.dp))
                                            Text(
                                                toolStatus, fontSize = 11.5.sp, color = cs.onSurfaceVariant,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (live.isBlank() && toolStatus.isBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = cs.surfaceVariant.copy(alpha = 0.7f),
                                        border = null
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.8.dp, color = cs.primary)
                                            Text("Gerando resposta…", fontSize = 12.sp, color = cs.onSurfaceVariant)
                                        }
                                    }
                                } else if (live.isNotBlank()) {
                                    Answer(live) { copy(it) }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }

                    // Floating scroll-to-bottom pill when user scrolls up
                    val showJumpToBottom by remember { derivedStateOf { !follow && list.canScrollForward } }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showJumpToBottom,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = cs.surface,
                            border = null,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    follow = true
                                    scope.launch {
                                        list.animateScrollToItem((list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Ir para o final",
                                    tint = cs.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    "Mais recentes",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = cs.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showThinkingInfo) {
            AlertDialog(
                onDismissRequest = { showThinkingInfo = false },
                title = { Text("Como funciona o modo Pensamento") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("O Prismind envia ao provedor uma preferência de esforço de raciocínio quando o modelo oferece suporte.")
                        Text("• Automático: escolhe nível alto para pedidos mais complexos e baixo para pedidos curtos; em outros casos deixa o padrão do modelo.")
                        Text("• Rápido: solicita esforço baixo.")
                        Text("• Pensamento: solicita esforço alto.")
                        Text("Isso não revela nem armazena o raciocínio interno privado. A interface mostra o nível solicitado e o modelo/provedor reportados, não uma transcrição de pensamentos internos.")
                        if (activeProvider.isNotBlank()) {
                            Text("Última rota: $activeProvider${activeModel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}${activeUpstreamProvider?.let { " (rota upstream: $it)" }.orEmpty()}")
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showThinkingInfo = false }) { Text("Entendi") } }
            )
        }

        pendingConfirm?.let { pending ->
            AlertDialog(
                onDismissRequest = { pending.deferred.complete(false) },
                title = { Text("Confirmar ação do agente") },
                text = { Text(pending.message) },
                confirmButton = {
                    Button(onClick = { pending.deferred.complete(true) }) { Text("Autorizar") }
                },
                dismissButton = {
                    TextButton(onClick = { pending.deferred.complete(false) }) { Text("Cancelar") }
                }
            )
            }
            if (isExpandedScreen) {
                PermanentNavigationDrawer(drawerContent = drawerSheetContent, content = mainContent)
            } else {
                ModalNavigationDrawer(drawerState = drawer, drawerContent = drawerSheetContent, content = mainContent)
            }
        }

        deleteCandidate?.let { convo ->
            AlertDialog(
                onDismissRequest = { deleteCandidate = null },
                title = { Text("Excluir conversa?") },
                text = { Text("Isso removerá \"${convo.title}\" do histórico local.") },
                confirmButton = {
                    Button(onClick = {
                        store.deleteConversation(convo.id)
                        if (convo.id == activeConversationId) {
                            tts.stop()
                            generationToken++
                            generationJob?.cancel()
                            generating = false
                            activeConversationId = store.newConversationId()
                            messages = emptyList()
                            live = ""
                            toolStatus = ""
                            failure = null
                            sessionTextFile = null
                        }
                        conversations = store.listConversations()
                        deleteCandidate = null
                    }) { Text("Excluir") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteCandidate = null }) { Text("Cancelar") }
                }
            )
        }

        if (showBackupPassDialog) {
            AlertDialog(
                onDismissRequest = { showBackupPassDialog = false },
                title = { Text("Salvar backup") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Opcional: defina uma senha para criptografar o backup (AES-256).", fontSize = 13.sp)
                        OutlinedTextField(
                            value = backupPassphrase,
                            onValueChange = { backupPassphrase = it },
                            label = { Text("Senha (opcional)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        showBackupPassDialog = false
                        backupSaver.launch("prismind-agent-backup.json")
                    }) { Text("Continuar") }
                },
                dismissButton = {
                    TextButton(onClick = { showBackupPassDialog = false; backupPassphrase = "" }) { Text("Cancelar") }
                }
            )
        }

        pendingRestoreJson?.let { encryptedJson ->
            AlertDialog(
                onDismissRequest = { pendingRestoreJson = null; restorePassphrase = "" },
                title = { Text("Backup criptografado") },
                text = {
                    OutlinedTextField(
                        value = restorePassphrase,
                        onValueChange = { restorePassphrase = it },
                        label = { Text("Senha do backup") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
                    )
                },
                confirmButton = {
                    Button(
                        enabled = restorePassphrase.isNotBlank(),
                        onClick = { performRestore(encryptedJson, restorePassphrase) }
                    ) { Text("Restaurar") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRestoreJson = null; restorePassphrase = "" }) { Text("Cancelar") }
                }
            )
        }

        if (showModels) ModalBottomSheet(onDismissRequest = { showModels = false }) {
            var query by remember { mutableStateOf("") }
            var selectedTab by remember { mutableStateOf("Todos") }
            var status by remember { mutableStateOf("") }
            var loadErr by remember { mutableStateOf<MinimalError?>(null) }
            LaunchedEffect(key, geminiKey, groqKey, cerebrasKey) {
                status = "Atualizando modelos…"
                loadErr = null
                if (key.isNotBlank() && models.isEmpty()) {
                    runCatching { api.models(key) }
                        .onSuccess { models = it }
                        .onFailure {
                            logFailure("Catálogo de modelos", it)
                            loadErr = formatMinimalError(it.message.orEmpty(), it)
                        }
                }
                if (geminiKey.isNotBlank() && geminiModels.isEmpty()) {
                    geminiModels = ProviderCompat.fetchCandidateModels(
                        ProviderTarget("Gemini", GEMINI_BASE_URL, geminiKey.trim(), "")
                    )
                }
                if (groqKey.isNotBlank() && groqModels.isEmpty()) {
                    groqModels = ProviderCompat.fetchCandidateModels(
                        ProviderTarget("Groq", GROQ_BASE_URL, groqKey.trim(), "")
                    )
                }
                if (cerebrasKey.isNotBlank() && cerebrasModels.isEmpty()) {
                    cerebrasModels = ProviderCompat.fetchCandidateModels(
                        ProviderTarget("Cerebras", CEREBRAS_BASE_URL, cerebrasKey.trim(), "")
                    )
                }
                status = ""
            }
            fun pick(id: String, provider: String) {
                model = id
                activeProvider = provider
                activeModel = ""
                activeUpstreamProvider = null
                prefs.edit().putString("model", id).apply()
                showModels = false
            }
            val tabs = remember(key, geminiKey, groqKey, cerebrasKey, customProviders) {
                buildList {
                    add("Todos")
                    if (key.isNotBlank() || geminiKey.isNotBlank() || groqKey.isNotBlank() || cerebrasKey.isNotBlank()) add("Auto")
                    if (key.isNotBlank()) add("OpenRouter")
                    if (geminiKey.isNotBlank()) add("Gemini")
                    if (groqKey.isNotBlank()) add("Groq")
                    if (cerebrasKey.isNotBlank()) add("Cerebras")
                    if (customProviders.isNotEmpty()) add("Custom")
                }
            }
            val showAuto = (selectedTab == "Todos" || selectedTab == "Auto") &&
                (key.isNotBlank() || geminiKey.isNotBlank() || groqKey.isNotBlank() || cerebrasKey.isNotBlank())
            val showCustom = (selectedTab == "Todos" || selectedTab == "Custom") && customProviders.isNotEmpty()
            val showGemini = (selectedTab == "Todos" || selectedTab == "Gemini") && geminiKey.isNotBlank()
            val showGroq = (selectedTab == "Todos" || selectedTab == "Groq") && groqKey.isNotBlank()
            val showCerebras = (selectedTab == "Todos" || selectedTab == "Cerebras") && cerebrasKey.isNotBlank()
            val showOpenRouter = (selectedTab == "Todos" || selectedTab == "OpenRouter") && key.isNotBlank()

            Column(
                Modifier
                    .fillMaxHeight(.86f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Escolher modelo", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text(
                            if (hasAnyApiKey) "Atual: $modelLabel" else "Configure uma chave para começar",
                            fontSize = 12.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showModels = false }) {
                        Icon(Icons.Default.Close, "Fechar")
                    }
                }
                OutlinedTextField(
                    query, { query = it },
                    Modifier.fillMaxWidth(),
                    placeholder = { Text("Buscar modelo…", fontSize = 13.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, "Limpar busca", Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
                )
                if (tabs.size > 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tabs.forEach { tab ->
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                label = { Text(tab, fontSize = 12.sp) }, border = null, colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                    }
                }
                if (status.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = cs.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(status, fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                }
                loadErr?.let { err ->
                    MinimalErrorBanner(
                        error = err,
                        canRetry = false,
                        onRetry = {},
                        onDismiss = { loadErr = null },
                        onOpenConsole = { showModels = false; showConsole = true }
                    )
                }
                if (!hasAnyApiKey) {
                    OptionSectionCard(containerColor = cs.surfaceContainerLow) {
                        Column(
                            Modifier.padding(20.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Key, null, tint = cs.primary, modifier = Modifier.size(28.dp))
                            Text("Nenhum provedor configurado", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "Adicione uma chave Gemini, OpenRouter, Groq, Cerebras ou provedor local.",
                                fontSize = 12.5.sp,
                                color = cs.onSurfaceVariant
                            )
                            Button(
                                onClick = { showModels = false; showSettings = true },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Configurar em Ajustes") }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (showAuto) {
                            item { SectionLabel("Modo automático") }
                            if (key.isNotBlank()) {
                                item { ModelRow("OpenRouter · Automático", "Melhor modelo gratuito (com failover)", model == AUTO) { pick(AUTO, "OpenRouter") } }
                            }
                            if (geminiKey.isNotBlank()) {
                                item { ModelRow("Gemini · Automático", "Escolhe o melhor modelo ativo no Gemini", model == AUTO_GEMINI) { pick(AUTO_GEMINI, "Gemini") } }
                            }
                            if (groqKey.isNotBlank()) {
                                item { ModelRow("Groq · Automático", "Escolhe o melhor modelo ativo na Groq", model == AUTO_GROQ) { pick(AUTO_GROQ, "Groq") } }
                            }
                            if (cerebrasKey.isNotBlank()) {
                                item { ModelRow("Cerebras · Automático", "Escolhe o melhor modelo ativo na Cerebras", model == AUTO_CEREBRAS) { pick(AUTO_CEREBRAS, "Cerebras") } }
                            }
                        }

                        if (showCustom) {
                            item { SectionLabel("Provedores personalizados") }
                            itemsIndexed(customProviders) { _, cp ->
                                val selectedId = "custom:${cp.id}"
                                val modelName = cp.defaultModel.ifBlank { "llama3.2" }
                                ModelRow(cp.name, "${cp.baseUrl} · $modelName", model == selectedId) {
                                    pick(selectedId, "Custom · ${cp.name}")
                                }
                            }
                        }

                        val filteredGemini = geminiModels.filter { query.isBlank() || it.contains(query, true) }
                        if (showGemini && filteredGemini.isNotEmpty()) {
                            item { SectionLabel("Gemini · ${filteredGemini.size}") }
                            itemsIndexed(filteredGemini) { _, id ->
                                ModelRow(id.substringAfter('/'), "Gemini · $id", model == "gemini:$id") { pick("gemini:$id", "Gemini") }
                            }
                        }

                        val filteredGroq = groqModels.filter { query.isBlank() || it.contains(query, true) }
                        if (showGroq && filteredGroq.isNotEmpty()) {
                            item { SectionLabel("Groq · ${filteredGroq.size}") }
                            itemsIndexed(filteredGroq) { _, id ->
                                ModelRow(id.substringAfter('/'), "Groq · $id", model == "groq:$id") { pick("groq:$id", "Groq") }
                            }
                        }

                        val filteredCerebras = cerebrasModels.filter { query.isBlank() || it.contains(query, true) }
                        if (showCerebras && filteredCerebras.isNotEmpty()) {
                            item { SectionLabel("Cerebras · ${filteredCerebras.size}") }
                            itemsIndexed(filteredCerebras) { _, id ->
                                ModelRow(id.substringAfter('/'), "Cerebras · $id", model == "cerebras:$id") { pick("cerebras:$id", "Cerebras") }
                            }
                        }

                        val filteredOpenRouter = models.filter {
                            it.id != AUTO && (query.isBlank() || it.name.contains(query, true) || it.id.contains(query, true))
                        }
                        if (showOpenRouter && filteredOpenRouter.isNotEmpty()) {
                            item { SectionLabel("OpenRouter gratuitos · ${filteredOpenRouter.size}") }
                            itemsIndexed(filteredOpenRouter) { _, m ->
                                ModelRow(m.name, "Contexto ${m.context} · ${m.modalities}", model == m.id) { pick(m.id, "OpenRouter") }
                            }
                        }
                    }
                }
            }
        }

        if (showConsole) ConsoleScreen(onDismiss = { showConsole = false })

        if (showReminders) ModalBottomSheet(onDismissRequest = { showReminders = false }) {
            RemindersSheetContent(
                reminders = remindersList,
                hasNotificationPermission = hasNotifPermission,
                onRequestPermission = { maybeRequestNotificationPermission() },
                onSchedule = { text, triggerAtMs ->
                    runCatching {
                        ReminderStore.schedule(context, text, triggerAtMs)
                        remindersList = ReminderStore.list(context)
                        if (!hasNotifPermission) maybeRequestNotificationPermission()
                        toast("Lembrete agendado")
                    }.onFailure { toast(formatMinimalError(it.message.orEmpty(), it).compactText) }
                },
                onDelete = { id ->
                    ReminderStore.remove(context, id)
                    remindersList = ReminderStore.list(context)
                },
                onClearDone = {
                    ReminderStore.clearCompleted(context)
                    remindersList = ReminderStore.list(context)
                }
            )
        }

        if (showMemories) ModalBottomSheet(onDismissRequest = { showMemories = false }) {
            MemoriesSheetContent(
                memories = memoriesList,
                onAdd = { text, category ->
                    store.saveMemory(text, category = category)
                    memoriesList = store.listMemoriesWithCategory()
                },
                onDelete = { text ->
                    store.deleteMemory(text)
                    memoriesList = store.listMemoriesWithCategory()
                }
            )
        }
        if (showSettings) ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            val healthLabels = remember(customProviders) {
                listOf("OpenRouter", "Gemini", "Groq", "Cerebras") + customProviders.map { "Custom · ${it.name}" }
            }
            SettingsSheetContent(
                initial = SettingsPayload(
                    openRouterKey = key,
                    groqKey = groqKey,
                    cerebrasKey = cerebrasKey,
                    geminiKey = geminiKey,
                    enableTools = enableTools,
                    systemPrompt = system,
                    privacy = privacy,
                    dynamicColor = dynamicColor,
                    notifications = notifPrefs
                ),
                supportsDynamicColor = supportsDynamicColor,
                hasNotificationPermission = hasNotifPermission,
                onRequestNotificationPermission = { maybeRequestNotificationPermission() },
                onOpenSystemNotifications = { NotificationHelper.openSystemNotificationSettings(context) },
                onSendTestNotification = {
                    val sent = NotificationHelper.sendTestNotification(context)
                    if (!sent) {
                        maybeRequestNotificationPermission()
                        toast("Permita notificações para testar")
                    } else toast("Notificação enviada")
                },
                providerHealth = Extras.healthFor(healthLabels),
                onClearLimits = {
                    Extras.clearAllLimits(healthLabels)
                    toast("Pausas removidas")
                },
                customProviders = customProviders,
                onAddCustomProvider = { name, baseUrl, defaultModel, apiKey ->
                    runCatching {
                        customProviderStore.addOrUpdate(name, baseUrl, defaultModel, apiKey)
                        customProviders = customProviderStore.list()
                    }.exceptionOrNull()?.message
                },
                onRemoveCustomProvider = { id ->
                    customProviderStore.remove(id)
                    customProviders = customProviderStore.list()
                    if (model == "custom:$id") {
                        model = when {
                            key.isNotBlank() -> AUTO
                            geminiKey.isNotBlank() -> AUTO_GEMINI
                            groqKey.isNotBlank() -> AUTO_GROQ
                            cerebrasKey.isNotBlank() -> AUTO_CEREBRAS
                            else -> AUTO
                        }
                        prefs.edit().putString("model", model).apply()
                        activeProvider = defaultActiveProvider()
                        activeModel = ""
                    }
                },
                onOpenReminders = {
                    remindersList = ReminderStore.list(context)
                    hasNotifPermission = NotificationHelper.hasPermission(context)
                    showReminders = true
                },
                onOpenMemories = {
                    memoriesList = store.listMemoriesWithCategory()
                    showMemories = true
                },
                onDismiss = { showSettings = false },
                onBackup = { showBackupPassDialog = true },
                onRestore = { runCatching { backupOpener.launch(arrayOf("*/*")) }.onFailure { toast("Nenhum app disponível para abrir arquivos") } },
                onSave = { payload ->
                    key = payload.openRouterKey
                    groqKey = payload.groqKey
                    cerebrasKey = payload.cerebrasKey
                    geminiKey = payload.geminiKey
                    enableTools = payload.enableTools
                    system = payload.systemPrompt
                    privacy = payload.privacy
                    dynamicColor = payload.dynamicColor
                    notifPrefs = payload.notifications
                    NotificationHelper.writePrefs(context, notifPrefs)
                    activeProvider = defaultActiveProvider()
                    activeModel = ""
                    activeUpstreamProvider = null
                    geminiModels = emptyList()
                    groqModels = emptyList()
                    cerebrasModels = emptyList()
                    val keysSaved = runCatching {
                        keyVault.put("key", key)
                        keyVault.put("groq_key", groqKey)
                        keyVault.put("cerebras_key", cerebrasKey)
                        keyVault.put("gemini_key", geminiKey)
                    }.onFailure { logFailure("Salvar chaves de API", it) }.isSuccess
                    prefs.edit()
                        .remove("key").remove("groq_key").remove("cerebras_key").remove("gemini_key")
                        .remove("groq_model").remove("cerebras_model")
                        .putBoolean("enable_tools", enableTools)
                        .putString("system", system)
                        .putInt("system_prompt_version", 3)
                        .putBoolean("privacy", privacy)
                        .putBoolean("dynamic_color", dynamicColor)
                        .apply()
                    if (keysSaved) showSettings = false
                    else toast("Não foi possível salvar as chaves neste aparelho")
                }
            )
        }
    }
}

