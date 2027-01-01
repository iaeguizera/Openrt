package app.openrt.nativeapp.ui.chat

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import app.openrt.nativeapp.R
import app.openrt.nativeapp.WhatsAppAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openrt.nativeapp.ChatMsg
import app.openrt.nativeapp.ui.components.Answer
import app.openrt.nativeapp.ui.components.OpenrtLogoMark
import app.openrt.nativeapp.ui.components.OpenrtWordmark
import app.openrt.nativeapp.ui.components.ToolLogsBanner
import app.openrt.nativeapp.ui.theme.Serif

private data class QuickSuggestion(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val prefill: String
)

@Composable
internal fun ChatEmptyState(
    modelLabel: String,
    enableTools: Boolean,
    onOpenModels: () -> Unit,
    onQuickPrompt: (String) -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val suggestions = listOf(
        QuickSuggestion(Icons.Default.Summarize, "Resumir", "Tópicos diretos", "Resuma em tópicos objetivos: "),
        QuickSuggestion(Icons.Default.Code, "Revisar código", "Bugs e melhorias", "Encontre bugs e melhorias neste código:\n"),
        QuickSuggestion(Icons.Default.Public, "Pesquisar web", "Com fontes citadas", "/search "),
        QuickSuggestion(Icons.Default.NotificationsActive, "Criar lembrete", "Alerta no horário", "/remind 15m ")
    )

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 120.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OpenrtLogoMark(size = 56.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            "Como posso ajudar hoje?",
            fontFamily = Serif,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            color = cs.onBackground
        )
        Spacer(Modifier.height(14.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = cs.surfaceVariant.copy(alpha = 0.85f),
            border = null,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onOpenModels)
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(cs.primary))
                Text(
                    "$modelLabel · ${if (enableTools) "Agente" else "Chat"}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.forEach { item ->
                androidx.compose.material3.AssistChip(onClick = { onQuickPrompt(item.prefill) }, label = { Text(item.title) }, shape = RoundedCornerShape(50), border = null, colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant))
            }
        }
    }
}

@Composable
internal fun UserMessageBubble(
    msg: ChatMsg,
    dark: Boolean,
    onCopy: (String) -> Unit,
    onEdit: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp),
            shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
            color = cs.primaryContainer,
            border = null
        ) {
            Text(
                msg.content,
                Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                fontSize = 16.sp,
                lineHeight = 24.sp,
                color = cs.onPrimaryContainer
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onCopy(msg.content) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.ContentCopy, "Copiar", Modifier.size(14.dp), tint = cs.onSurfaceVariant)
            }
            IconButton(onClick = { onEdit(msg.content) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, "Editar e reenviar", Modifier.size(14.dp), tint = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun AssistantMessageBubble(
    msg: ChatMsg,
    isSpeaking: Boolean,
    canRegenerate: Boolean,
    onCopy: (String) -> Unit,
    onToggleSpeak: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
    whatsApp: List<WhatsAppAction> = emptyList()
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val logs = msg.toolLogs.filterNot { it.startsWith("whatsapp:") }
        if (logs.isNotEmpty()) {
            ToolLogsBanner(logs)
        }
        Answer(msg.content, onCopy)
        whatsApp.forEach { action ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = action.send,
                    modifier = Modifier.weight(1f, fill = false),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A7F45), contentColor = Color.White)
                ) {
                    Icon(painterResource(R.drawable.ic_whatsapp), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(action.label, fontWeight = FontWeight.SemiBold)
                }
                action.change?.let { TextButton(onClick = it) { Text("Trocar") } }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(onClick = { onCopy(msg.content) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ContentCopy, "Copiar", Modifier.size(15.dp), tint = cs.onSurfaceVariant)
            }
            IconButton(onClick = onToggleSpeak, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (isSpeaking) Icons.Default.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                    if (isSpeaking) "Parar leitura" else "Ouvir",
                    Modifier.size(17.dp),
                    tint = if (isSpeaking) cs.primary else cs.onSurfaceVariant
                )
            }
            IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Share, "Compartilhar", Modifier.size(15.dp), tint = cs.onSurfaceVariant)
            }
            if (canRegenerate) {
                IconButton(onClick = onRegenerate, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Refresh, "Regenerar", Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                }
            }
        }
    }
}
