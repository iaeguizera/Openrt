package app.openrt.nativeapp.ui.settings

import androidx.compose.material3.FilledTonalButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openrt.nativeapp.CEREBRAS_BASE_URL
import app.openrt.nativeapp.CustomProvider
import app.openrt.nativeapp.GEMINI_BASE_URL
import app.openrt.nativeapp.GROQ_BASE_URL
import app.openrt.nativeapp.NotificationPrefs
import app.openrt.nativeapp.OPENROUTER_BASE_URL
import app.openrt.nativeapp.OPENRT_SYSTEM_PROMPT
import app.openrt.nativeapp.ProviderCompat
import app.openrt.nativeapp.ProviderHealth
import app.openrt.nativeapp.formatMinimalError
import app.openrt.nativeapp.ui.components.OptionSectionCard
import app.openrt.nativeapp.ui.components.OptionSectionHeader
import app.openrt.nativeapp.ui.components.ProviderKeyRow
import app.openrt.nativeapp.ui.components.SegmentedOptionBar
import kotlinx.coroutines.launch

private enum class SettingsTab(val label: String, val icon: ImageVector) {
    APIS("APIs", Icons.Default.Key),
    NOTIFICATIONS("Avisos", Icons.Default.NotificationsNone),
    GENERAL("Geral", Icons.Default.Tune)
}

internal data class SettingsPayload(
    val openRouterKey: String,
    val groqKey: String,
    val cerebrasKey: String,
    val geminiKey: String,
    val enableTools: Boolean,
    val systemPrompt: String,
    val privacy: Boolean,
    val dynamicColor: Boolean,
    val notifications: NotificationPrefs = NotificationPrefs()
)

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = cs.onSurface)
            Text(subtitle, fontSize = 11.5.sp, lineHeight = 15.sp, color = cs.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
internal fun SettingsSheetContent(
    initial: SettingsPayload,
    supportsDynamicColor: Boolean,
    hasNotificationPermission: Boolean = false,
    onRequestNotificationPermission: (() -> Unit)? = null,
    onOpenSystemNotifications: (() -> Unit)? = null,
    onSendTestNotification: (() -> Unit)? = null,
    providerHealth: List<ProviderHealth> = emptyList(),
    onClearLimits: (() -> Unit)? = null,
    customProviders: List<CustomProvider> = emptyList(),
    onAddCustomProvider: ((name: String, baseUrl: String, defaultModel: String, apiKey: String) -> String?)? = null,
    onRemoveCustomProvider: ((id: String) -> Unit)? = null,
    onOpenReminders: (() -> Unit)? = null,
    onOpenMemories: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onSave: (SettingsPayload) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(SettingsTab.APIS) }
    var draftKey by remember { mutableStateOf(initial.openRouterKey) }
    var draftGroqKey by remember { mutableStateOf(initial.groqKey) }
    var draftCerebrasKey by remember { mutableStateOf(initial.cerebrasKey) }
    var draftGeminiKey by remember { mutableStateOf(initial.geminiKey) }
    var draftEnableTools by remember { mutableStateOf(initial.enableTools) }
    var draftSystem by remember { mutableStateOf(initial.systemPrompt) }
    var draftPrivacy by remember { mutableStateOf(initial.privacy) }
    var draftDynamicColor by remember { mutableStateOf(initial.dynamicColor) }
    var draftNotif by remember { mutableStateOf(initial.notifications) }
    var testStatus by remember { mutableStateOf("") }
    var testIsError by remember { mutableStateOf(false) }
    var showAddCustom by remember { mutableStateOf(false) }
    var cpName by remember { mutableStateOf("") }
    var cpUrl by remember { mutableStateOf("") }
    var cpModel by remember { mutableStateOf("") }
    var cpKey by remember { mutableStateOf("") }
    var cpError by remember { mutableStateOf<String?>(null) }

    val hasChanges = draftKey.trim() != initial.openRouterKey ||
        draftGroqKey.trim() != initial.groqKey ||
        draftCerebrasKey.trim() != initial.cerebrasKey ||
        draftGeminiKey.trim() != initial.geminiKey ||
        draftEnableTools != initial.enableTools ||
        draftSystem != initial.systemPrompt ||
        draftPrivacy != initial.privacy ||
        draftDynamicColor != initial.dynamicColor ||
        draftNotif != initial.notifications

    fun testProvider(label: String, url: String, apiKey: String) {
        scope.launch {
            testIsError = false
            testStatus = "Testando $label…"
            val res = ProviderCompat.testConnection(label, url, apiKey)
            res.onSuccess {
                testIsError = false
                testStatus = "$label · conexão OK"
            }.onFailure { err ->
                testIsError = true
                testStatus = "$label · ${formatMinimalError(err.message.orEmpty(), err).compactText}"
            }
        }
    }

    Column(
        Modifier
            .fillMaxHeight(0.9f)
            .imePadding()
    ) {
        // Sticky Header + Partitioned Tab Switcher
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ajustes", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                    if (hasChanges) {
                        Text(
                            "Alterações não salvas",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.primary
                        )
                    } else {
                        Text(
                            "Chaves, notificações e preferências",
                            fontSize = 11.5.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, "Fechar")
                    }
                }
            }

            SegmentedOptionBar(
                options = SettingsTab.values().toList(),
                selected = activeTab,
                onSelect = { activeTab = it },
                label = { it.label },
                icon = { it.icon },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = cs.outlineVariant)

        // Scrollable Content per Partition
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AnimatedContent(targetState = activeTab, label = "settingsTab") { tab ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (tab) {
                        SettingsTab.APIS -> {
                            OptionSectionHeader(title = "Chaves de API", icon = Icons.Default.Key)
                            OptionSectionCard {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    ProviderKeyRow("Gemini", draftGeminiKey, { draftGeminiKey = it }) {
                                        testProvider("Gemini", GEMINI_BASE_URL, draftGeminiKey)
                                    }
                                    HorizontalDivider(color = cs.outlineVariant)
                                    ProviderKeyRow("OpenRouter", draftKey, { draftKey = it }) {
                                        testProvider("OpenRouter", OPENROUTER_BASE_URL, draftKey)
                                    }
                                    HorizontalDivider(color = cs.outlineVariant)
                                    ProviderKeyRow("Groq", draftGroqKey, { draftGroqKey = it }) {
                                        testProvider("Groq", GROQ_BASE_URL, draftGroqKey)
                                    }
                                    HorizontalDivider(color = cs.outlineVariant)
                                    ProviderKeyRow("Cerebras", draftCerebrasKey, { draftCerebrasKey = it }) {
                                        testProvider("Cerebras", CEREBRAS_BASE_URL, draftCerebrasKey)
                                    }
                                }
                            }

                            AnimatedVisibility(visible = testStatus.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (testIsError) cs.error.copy(alpha = 0.08f) else cs.primary.copy(alpha = 0.08f),
                                    border = null
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            if (testIsError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                            null,
                                            tint = if (testIsError) cs.error else cs.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            testStatus,
                                            fontSize = 12.sp,
                                            color = cs.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            if (providerHealth.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OptionSectionHeader(
                                        title = "Diagnóstico",
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (onClearLimits != null) {
                                        TextButton(onClick = onClearLimits) {
                                            Text("Limpar pausas", fontSize = 12.sp)
                                        }
                                    }
                                }
                                OptionSectionCard {
                                    providerHealth.forEachIndexed { idx, item ->
                                        val coolSec = item.remainingCooldownMs / 1000L
                                        val dotColor = when {
                                            coolSec > 0 -> cs.error
                                            item.lastLatencyMs != null -> cs.primary
                                            else -> cs.outline
                                        }
                                        val statusText = when {
                                            coolSec > 0 -> "Pausa (${coolSec}s)"
                                            item.lastLatencyMs != null -> "${item.lastLatencyMs} ms"
                                            else -> "Pronto"
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(item.provider, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                                item.lastError?.let {
                                                    Text(
                                                        formatMinimalError(it).compactText,
                                                        fontSize = 11.sp,
                                                        color = cs.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Text(
                                                statusText,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (coolSec > 0) cs.error else cs.onSurfaceVariant
                                            )
                                        }
                                        if (idx < providerHealth.lastIndex) {
                                            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                        }
                                    }
                                }
                            }

                            if (onAddCustomProvider != null) {
                                OptionSectionHeader(
                                    title = "Provedores customizados",
                                    trailing = if (customProviders.isNotEmpty()) "${customProviders.size}" else null
                                )
                                OptionSectionCard {
                                    customProviders.forEach { cp ->
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(cp.name, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                                Text(
                                                    "${cp.baseUrl} · ${cp.defaultModel}",
                                                    fontSize = 11.sp,
                                                    color = cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (onRemoveCustomProvider != null) {
                                                IconButton(onClick = { onRemoveCustomProvider(cp.id) }) {
                                                    Icon(Icons.Default.DeleteOutline, "Remover", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                                                }
                                            }
                                        }
                                        HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showAddCustom = !showAddCustom }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Add, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Adicionar OpenAI / Ollama local",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = cs.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            if (showAddCustom) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            null,
                                            tint = cs.onSurfaceVariant
                                        )
                                    }
                                    AnimatedVisibility(visible = showAddCustom) {
                                        Column(
                                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(cpName, { cpName = it }, Modifier.fillMaxWidth(), label = { Text("Nome (ex.: Ollama)") }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors())
                                            OutlinedTextField(cpUrl, { cpUrl = it }, Modifier.fillMaxWidth(), label = { Text("URL base (HTTPS ou LAN)") }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors())
                                            OutlinedTextField(cpModel, { cpModel = it }, Modifier.fillMaxWidth(), label = { Text("Modelo padrão") }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors())
                                            OutlinedTextField(cpKey, { cpKey = it }, Modifier.fillMaxWidth(), label = { Text("Chave de API (opcional local)") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true, shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors())
                                            cpError?.let {
                                                Text(formatMinimalError(it).compactText, fontSize = 11.5.sp, color = cs.error)
                                            }
                                            Button(
                                                onClick = {
                                                    val err = onAddCustomProvider(cpName, cpUrl, cpModel, cpKey)
                                                    cpError = err
                                                    if (err == null) {
                                                        cpName = ""; cpUrl = ""; cpModel = ""; cpKey = ""
                                                        showAddCustom = false
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            ) { Text("Adicionar provedor") }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsTab.NOTIFICATIONS -> {
                            // Permission status banner card
                            OptionSectionCard(
                                containerColor = if (hasNotificationPermission) cs.surface else cs.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (hasNotificationPermission) cs.primary.copy(alpha = 0.12f) else cs.primary.copy(alpha = 0.2f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                if (hasNotificationPermission) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                                null,
                                                tint = cs.primary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (hasNotificationPermission) "Notificações autorizadas" else "Permissão pendente",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            if (hasNotificationPermission) "Alertas ativos neste aparelho." else "Autorize para receber respostas e lembretes.",
                                            fontSize = 11.5.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    if (!hasNotificationPermission && onRequestNotificationPermission != null) {
                                        TextButton(onClick = onRequestNotificationPermission) {
                                            Text("Ativar", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            OptionSectionHeader(title = "Alertas", icon = Icons.Default.NotificationsNone)
                            OptionSectionCard {
                                SettingsSwitchRow(
                                    title = "Ativar notificações",
                                    subtitle = "Liga ou silencia todos os avisos do Prismind.",
                                    checked = draftNotif.enabled,
                                    onCheckedChange = { enabled ->
                                        draftNotif = draftNotif.copy(enabled = enabled)
                                        if (enabled && !hasNotificationPermission) onRequestNotificationPermission?.invoke()
                                    }
                                )
                                if (draftNotif.enabled) {
                                    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                    SettingsSwitchRow(
                                        title = "Respostas em segundo plano",
                                        subtitle = "Avisa quando terminar com o app minimizado.",
                                        checked = draftNotif.notifyResponses,
                                        onCheckedChange = { draftNotif = draftNotif.copy(notifyResponses = it) }
                                    )
                                    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                    SettingsSwitchRow(
                                        title = "Limites liberados",
                                        subtitle = "Avisa quando um provedor sair de pausa.",
                                        checked = draftNotif.notifyLimits,
                                        onCheckedChange = { draftNotif = draftNotif.copy(notifyLimits = it) }
                                    )
                                    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                    SettingsSwitchRow(
                                        title = "Lembretes agendados",
                                        subtitle = "Dispara alertas criados em Lembretes ou /remind.",
                                        checked = draftNotif.notifyReminders,
                                        onCheckedChange = { draftNotif = draftNotif.copy(notifyReminders = it) }
                                    )
                                    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                    SettingsSwitchRow(
                                        title = "Prévia do texto",
                                        subtitle = "Oculte para mais privacidade na tela bloqueada.",
                                        checked = draftNotif.showPreview,
                                        onCheckedChange = { draftNotif = draftNotif.copy(showPreview = it) }
                                    )
                                }
                            }

                            OptionSectionHeader(title = "Atalhos e testes")
                            OptionSectionCard {
                                if (onOpenReminders != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onOpenReminders)
                                            .padding(horizontal = 14.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.NotificationsActive, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text("Gerenciar lembretes", fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Icon(Icons.Default.ChevronRight, null, tint = cs.onSurfaceVariant)
                                    }
                                    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                }
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (onSendTestNotification != null) {
                                        FilledTonalButton(
                                            onClick = onSendTestNotification,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Enviar teste", fontSize = 12.sp) }
                                    }
                                    if (onOpenSystemNotifications != null) {
                                        FilledTonalButton(
                                            onClick = onOpenSystemNotifications,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Canais Android", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }

                        SettingsTab.GENERAL -> {
                            OptionSectionHeader(title = "Aparência e comportamento", icon = Icons.Default.Tune)
                            OptionSectionCard {
                                SettingsSwitchRow(
                                    title = "Material You",
                                    subtitle = if (supportsDynamicColor) "Usa as cores do papel de parede." else "Requer Android 12 ou superior.",
                                    checked = draftDynamicColor,
                                    onCheckedChange = { draftDynamicColor = it },
                                    enabled = supportsDynamicColor
                                )
                                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                SettingsSwitchRow(
                                    title = "Ferramentas autônomas",
                                    subtitle = "Busca web, extração, calculadora, memória e histórico.",
                                    checked = draftEnableTools,
                                    onCheckedChange = { draftEnableTools = it }
                                )
                                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                SettingsSwitchRow(
                                    title = "Não coletar dados (OpenRouter)",
                                    subtitle = "Aplica-se somente à OpenRouter.",
                                    checked = draftPrivacy,
                                    onCheckedChange = { draftPrivacy = it }
                                )
                            }

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                OptionSectionHeader(
                                    title = "Instrução do sistema",
                                    trailing = "${draftSystem.length} chars",
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { draftSystem = OPENRT_SYSTEM_PROMPT }) {
                                    Text("Padrão", fontSize = 12.sp)
                                }
                            }
                            OptionSectionCard {
                                OutlinedTextField(
                                    value = draftSystem,
                                    onValueChange = { draftSystem = it },
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    placeholder = { Text("Instrução do sistema") },
                                    minLines = 4,
                                    maxLines = 8,
                                    shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
                                )
                            }

                            OptionSectionHeader(title = "Seus dados e backup")
                            OptionSectionCard {
                                if (onOpenMemories != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onOpenMemories)
                                            .padding(horizontal = 14.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Psychology, null, tint = cs.primary, modifier = Modifier.size(19.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text("Gerenciar memórias por categoria", fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Icon(Icons.Default.ChevronRight, null, tint = cs.onSurfaceVariant)
                                    }
                                    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = cs.outlineVariant)
                                }
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        "Backup v2 com SHA-256 e senha opcional. Chaves de API nunca são incluídas.",
                                        fontSize = 12.sp,
                                        color = cs.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = onBackup,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Fazer backup", fontSize = 12.5.sp) }
                                        FilledTonalButton(
                                            onClick = onRestore,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Restaurar", fontSize = 12.5.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky Save Bar
        HorizontalDivider(color = cs.outlineVariant)
        Surface(color = cs.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        onSave(
                            SettingsPayload(
                                openRouterKey = draftKey.trim(),
                                groqKey = draftGroqKey.trim(),
                                cerebrasKey = draftCerebrasKey.trim(),
                                geminiKey = draftGeminiKey.trim(),
                                enableTools = draftEnableTools,
                                systemPrompt = draftSystem,
                                privacy = draftPrivacy,
                                dynamicColor = draftDynamicColor,
                                notifications = draftNotif
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        if (hasChanges) "Salvar alterações" else "Salvar e fechar",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    )
                }
            }
        }
    }
}
