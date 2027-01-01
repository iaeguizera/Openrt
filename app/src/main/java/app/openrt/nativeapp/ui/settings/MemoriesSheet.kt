package app.openrt.nativeapp.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openrt.nativeapp.ui.components.OptionSectionCard
import java.util.Locale

private const val MEMORY_BUDGET_CHARS = 2_400

private fun categoryDisplay(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
    "todas" -> "Todas"
    "geral" -> "Geral"
    "preferencia" -> "Preferência"
    "projeto" -> "Projeto"
    "contato" -> "Contato"
    else -> raw.replaceFirstChar { it.titlecase(Locale.ROOT) }
}

@Composable
internal fun MemoriesSheetContent(
    memories: List<Pair<String, String>>,
    onAdd: (text: String, category: String) -> Unit,
    onDelete: (text: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var selectedCategory by remember { mutableStateOf("todas") }
    var newText by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("geral") }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    pendingDelete?.let { text ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir memória?") },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { onDelete(text); pendingDelete = null }) {
                    Text("Excluir", color = cs.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") } }
        )
    }

    val categories = remember(memories) {
        listOf("todas") + (listOf("geral", "preferencia", "projeto", "contato") + memories.map { it.second }).distinct()
    }
    val filtered = remember(memories, selectedCategory) {
        if (selectedCategory == "todas") memories else memories.filter { it.second.equals(selectedCategory, ignoreCase = true) }
    }
    val totalChars = remember(memories) { memories.sumOf { it.first.length } }
    val progress = (totalChars.toFloat() / MEMORY_BUDGET_CHARS.toFloat()).coerceIn(0f, 1f)
    val barColor = if (progress > 0.85f) cs.error else cs.primary

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("Memórias locais", fontWeight = FontWeight.Bold, fontSize = 21.sp)
            Text(
                "${memories.size} item(ns) salvo(s) no aparelho",
                fontSize = 12.sp,
                color = cs.onSurfaceVariant
            )
        }

        OptionSectionCard(containerColor = cs.surfaceContainerLow) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Orçamento no prompt", fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(
                        "$totalChars / $MEMORY_BUDGET_CHARS",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = barColor
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = barColor,
                    trackColor = cs.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50))
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { cat ->
                val count = if (cat == "todas") memories.size else memories.count { it.second.equals(cat, true) }
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = {
                        selectedCategory = cat
                        if (cat != "todas") newCategory = cat
                    },
                    label = {
                        Text(
                            if (count > 0) "${categoryDisplay(cat)} ($count)" else categoryDisplay(cat),
                            fontSize = 12.sp
                        )
                    }, border = null, colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Nova memória em ${categoryDisplay(newCategory)}…", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
            )
            Button(
                onClick = {
                    val cleaned = newText.trim()
                    if (cleaned.isNotBlank()) {
                        onAdd(cleaned, newCategory)
                        newText = ""
                    }
                },
                enabled = newText.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, "Adicionar", Modifier.size(18.dp))
            }
        }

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
                        Icon(Icons.Default.Psychology, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(26.dp))
                        Text(
                            "Nenhuma memória nesta categoria.",
                            fontSize = 13.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(filtered, key = { idx, item -> "$idx:${item.second}:${item.first}" }) { _, (text, category) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surface,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(start = 13.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text, fontSize = 13.5.sp, color = cs.onSurface)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = cs.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        categoryDisplay(category),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = cs.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            IconButton(onClick = { pendingDelete = text }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.DeleteOutline, "Remover", Modifier.size(17.dp), tint = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
