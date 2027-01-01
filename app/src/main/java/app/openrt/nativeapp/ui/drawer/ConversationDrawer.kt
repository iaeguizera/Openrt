package app.openrt.nativeapp.ui.drawer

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openrt.nativeapp.BuildConfig
import app.openrt.nativeapp.ConversationSummary
import app.openrt.nativeapp.ui.components.DrawerFooterItem
import app.openrt.nativeapp.ui.components.OpenrtLogoMark
import app.openrt.nativeapp.ui.components.OpenrtWordmark
import app.openrt.nativeapp.ui.components.OptionSectionCard
import app.openrt.nativeapp.ui.components.OptionSectionHeader

@Composable
internal fun ConversationDrawerContent(
    conversations: List<ConversationSummary>,
    activeConversationId: String,
    query: String,
    onQueryChange: (String) -> Unit,
    dark: Boolean,
    generating: Boolean,
    pendingRemindersCount: Int = 0,
    errorCount: Int = 0,
    hasApiKey: Boolean = true,
    onNewConversation: () -> Unit,
    onOpenConversation: (ConversationSummary) -> Unit,
    onRequestDelete: (ConversationSummary) -> Unit,
    onTogglePin: ((ConversationSummary) -> Unit)? = null,
    onRenameConversation: ((ConversationSummary, String) -> Unit)? = null,
    onOpenReminders: (() -> Unit)? = null,
    onOpenMemories: (() -> Unit)? = null,
    onExportMarkdown: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenConsole: () -> Unit,
    permanent: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    var renameTarget by remember { mutableStateOf<ConversationSummary?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renomear conversa") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    placeholder = { Text("Novo título") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = renameDraft.trim()
                        if (clean.isNotBlank()) onRenameConversation?.invoke(target, clean)
                        renameTarget = null
                    },
                    enabled = renameDraft.isNotBlank()
                ) { Text("Salvar") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancelar") }
            }
        )
    }

    val pinned = remember(conversations) { conversations.filter { it.pinned } }
    val recent = remember(conversations) { conversations.filterNot { it.pinned } }

    @Composable
    fun ConversationRow(convo: ConversationSummary) {
        val selected = convo.id == activeConversationId
        var menuExpanded by remember { mutableStateOf(false) }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) cs.primaryContainer.copy(alpha = 0.7f) else Color.Transparent)
                .clickable { onOpenConversation(convo) }
                .padding(start = 6.dp, end = 2.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    convo.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) cs.onPrimaryContainer else cs.onSurface
                )
                Text(
                    "${convo.messageCount} ${if (convo.messageCount == 1) "mensagem" else "mensagens"}",
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Opções da conversa",
                        modifier = Modifier.size(17.dp),
                        tint = cs.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (onRenameConversation != null) {
                        DropdownMenuItem(
                            text = { Text("Renomear") },
                            leadingIcon = { Icon(Icons.Default.Edit, null, Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                renameTarget = convo
                                renameDraft = convo.title
                            }
                        )
                    }
                    if (onTogglePin != null) {
                        DropdownMenuItem(
                            text = { Text(if (convo.pinned) "Desafixar" else "Fixar") },
                            leadingIcon = { Icon(Icons.Default.PushPin, null, Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                onTogglePin(convo)
                            }
                        )
                    }
                    HorizontalDivider(color = cs.outlineVariant)
                    DropdownMenuItem(
                        text = { Text("Excluir", color = cs.error) },
                        leadingIcon = {
                            Icon(Icons.Default.DeleteOutline, null, Modifier.size(18.dp), tint = cs.error)
                        },
                        onClick = {
                            menuExpanded = false
                            onRequestDelete(convo)
                        }
                    )
                }
            }
        }
    }

    val drawerBody: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxHeight()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Box(Modifier.padding(horizontal = 6.dp, vertical = 12.dp)) { OpenrtWordmark(fontSize = 32) }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Buscar conversas…", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, "Limpar busca", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
            )

            Spacer(Modifier.height(12.dp))

            // Partitioned conversation history
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (conversations.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surface,
                        border = null,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                if (query.isBlank()) Icons.Default.AutoAwesome else Icons.Default.Search,
                                contentDescription = null,
                                tint = app.openrt.nativeapp.ui.theme.Palette.BabyBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                if (query.isBlank()) "Nenhuma conversa salva ainda." else "Nada encontrado para \"$query\".",
                                color = cs.onSurfaceVariant,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                } else {
                    if (pinned.isNotEmpty()) {
                        OptionSectionHeader(
                            title = "Fixadas",
                            icon = Icons.Default.PushPin,
                            trailing = "${pinned.size}",
                            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                        )
                        pinned.forEach { convo ->
                            ConversationRow(convo)
                            Spacer(Modifier.height(2.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (recent.isNotEmpty()) {
                        OptionSectionHeader(
                            title = if (pinned.isNotEmpty()) "Recentes" else "Conversas",
                            trailing = "${recent.size}",
                            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                        )
                        recent.forEach { convo ->
                            ConversationRow(convo)
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            // Partition 1: Ferramentas
            OptionSectionHeader(title = "Mais", modifier = Modifier.padding(bottom = 4.dp))
            Column {
                if (onOpenReminders != null) {
                    DrawerFooterItem(
                        icon = Icons.Default.NotificationsNone,
                        label = "Lembretes",
                        badge = if (pendingRemindersCount > 0) "$pendingRemindersCount" else null,
                        onClick = onOpenReminders
                    )
                }
                if (onOpenMemories != null) {
                    DrawerFooterItem(
                        icon = Icons.Default.Psychology,
                        label = "Memórias",
                        onClick = onOpenMemories
                    )
                }
                DrawerFooterItem(
                    icon = Icons.Default.IosShare,
                    label = "Exportar conversa (.md)",
                    onClick = onExportMarkdown
                )
            }

            Column {
                DrawerFooterItem(
                    icon = if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                    label = "Aparência",
                    trailingText = if (dark) "Escuro" else "Claro",
                    onClick = onToggleTheme
                )
                DrawerFooterItem(
                    icon = Icons.Default.Terminal,
                    label = "Console",
                    badge = if (errorCount > 0) "$errorCount" else null,
                    badgeAlert = errorCount > 0,
                    onClick = onOpenConsole
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(cs.surfaceVariant)) {
                    Icon(Icons.Default.Settings, "Ajustes", tint = if (hasApiKey) cs.onSurface else cs.error)
                }
                IconButton(onClick = onNewConversation, enabled = !generating, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(cs.onSurface)) {
                    Icon(Icons.Default.Edit, "Nova conversa", tint = cs.surface)
                }
            }
        }
    }

    if (permanent) {
        PermanentDrawerSheet(
            modifier = Modifier.width(308.dp),
            drawerContainerColor = cs.surfaceContainerLow
        ) { drawerBody() }
    } else {
        ModalDrawerSheet(
            modifier = Modifier.width(308.dp),
            drawerContainerColor = cs.surfaceContainerLow
        ) { drawerBody() }
    }
}
