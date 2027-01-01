package app.openrt.nativeapp.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openrt.nativeapp.LocalReminder
import app.openrt.nativeapp.formatRelativeTime
import app.openrt.nativeapp.formatReminderTimestamp
import app.openrt.nativeapp.ui.components.OptionSectionCard
import app.openrt.nativeapp.ui.components.SegmentedOptionBar
import java.util.Calendar

private enum class ReminderFilter(val label: String) {
    PENDING("Pendentes"),
    DONE("Concluídos"),
    ALL("Todos")
}

@Composable
internal fun RemindersSheetContent(
    reminders: List<LocalReminder>,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onSchedule: (text: String, triggerAtMs: Long) -> Unit,
    onDelete: (id: Long) -> Unit,
    onClearDone: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }
    var selectedPresetMinutes by remember { mutableStateOf(15L) }
    var errorHint by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ReminderFilter.PENDING) }

    val pendingCount = remember(reminders) { reminders.count { !it.done } }
    val doneCount = remember(reminders) { reminders.count { it.done } }
    val filtered = remember(reminders, filter) {
        when (filter) {
            ReminderFilter.PENDING -> reminders.filterNot { it.done }
            ReminderFilter.DONE -> reminders.filter { it.done }
            ReminderFilter.ALL -> reminders
        }
    }

    fun tomorrowAt9(): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Lembretes", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                Text(
                    "$pendingCount pendente(s) · $doneCount concluído(s)",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant
                )
            }
            if (doneCount > 0) {
                TextButton(onClick = onClearDone) {
                    Text("Limpar feitos", fontSize = 12.sp)
                }
            }
        }

        if (!hasNotificationPermission) {
            OptionSectionCard(containerColor = cs.primaryContainer.copy(alpha = 0.55f)) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.NotificationsOff, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Permita notificações para receber alertas.", fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRequestPermission) { Text("Ativar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        // Quick schedule card
        OptionSectionCard(containerColor = cs.surfaceContainerLow) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1L to "1 min", 5L to "5 min", 15L to "15 min", 30L to "30 min", 60L to "1 h", -1L to "Amanhã 9h").forEach { (mins, label) ->
                        FilterChip(
                            selected = selectedPresetMinutes == mins,
                            onClick = { selectedPresetMinutes = mins },
                            label = { Text(label, fontSize = 12.sp) }, border = null, colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; errorHint = "" },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Ex.: Revisar código…", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
                    )
                    Button(
                        onClick = {
                            val clean = text.trim()
                            if (clean.isBlank()) {
                                errorHint = "Escreva o que lembrar."
                                return@Button
                            }
                            val targetAt = if (selectedPresetMinutes == -1L) tomorrowAt9()
                            else System.currentTimeMillis() + selectedPresetMinutes * 60_000L
                            onSchedule(clean, targetAt)
                            text = ""
                            errorHint = ""
                            filter = ReminderFilter.PENDING
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AddAlert, "Agendar", Modifier.size(18.dp))
                    }
                }
                if (errorHint.isNotBlank()) {
                    Text(errorHint, fontSize = 11.5.sp, color = cs.error)
                } else {
                    Text(
                        "No chat: /remind 15m texto ou /remind 18:30 texto",
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        // Partitioned status filter bar
        SegmentedOptionBar(
            options = ReminderFilter.values().toList(),
            selected = filter,
            onSelect = { filter = it },
            label = { it.label },
            badge = { tab ->
                when (tab) {
                    ReminderFilter.PENDING -> if (pendingCount > 0) "$pendingCount" else null
                    ReminderFilter.DONE -> if (doneCount > 0) "$doneCount" else null
                    ReminderFilter.ALL -> if (reminders.isNotEmpty()) "${reminders.size}" else null
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            if (filter == ReminderFilter.DONE) Icons.Default.CheckCircleOutline else Icons.Default.NotificationsNone,
                            null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            when (filter) {
                                ReminderFilter.PENDING -> "Nenhum lembrete pendente."
                                ReminderFilter.DONE -> "Nenhum lembrete concluído."
                                ReminderFilter.ALL -> "Nenhum lembrete agendado."
                            },
                            fontSize = 13.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (item.done) cs.surfaceContainerLow else cs.surface,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (item.done) cs.surfaceVariant else cs.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (item.done) Icons.Default.CheckCircleOutline else Icons.Default.NotificationsActive,
                                        null,
                                        tint = if (item.done) cs.onSurfaceVariant else cs.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.text,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (item.done) cs.onSurfaceVariant else cs.onSurface,
                                    textDecoration = if (item.done) TextDecoration.LineThrough else null
                                )
                                Text(
                                    if (item.done) "Concluído · ${formatReminderTimestamp(item.triggerAtMs)}"
                                    else "${formatReminderTimestamp(item.triggerAtMs)} · ${formatRelativeTime(item.triggerAtMs)}",
                                    fontSize = 11.sp,
                                    color = if (item.done) cs.onSurfaceVariant else cs.primary
                                )
                            }
                            IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.DeleteOutline, "Remover", Modifier.size(17.dp), tint = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
