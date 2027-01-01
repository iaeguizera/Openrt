package app.openrt.nativeapp.ui.components

import androidx.compose.material3.FilledTonalButton
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openrt.nativeapp.MarkdownText
import app.openrt.nativeapp.R
import app.openrt.nativeapp.ui.theme.Serif

/**
 * Reusable partitioned card container used across Settings, Drawer, and Sheets
 * so related options are visually grouped and effortless to scan.
 */
@Composable
internal fun OptionSectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

/**
 * Compact uppercase section label with optional leading icon and trailing text/badge.
 */
@Composable
internal fun OptionSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: String? = null
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = cs.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = title.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = cs.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = cs.primary
            )
        }
    }
}

/**
 * Smooth segmented capsule switcher for partitioned options bars and sheet tabs.
 */
@Composable
internal fun <T> SegmentedOptionBar(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    icon: ((T) -> ImageVector)? = null,
    badge: ((T) -> String?)? = null,
    compact: Boolean = false,
    fillEqual: Boolean = true
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = cs.surfaceVariant.copy(alpha = 0.85f),
        border = null
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val bgColor by animateColorAsState(
                    if (isSelected) cs.surface else Color.Transparent,
                    label = "segBg"
                )
                val fgColor by animateColorAsState(
                    if (isSelected) cs.primary else cs.onSurfaceVariant,
                    label = "segFg"
                )
                val borderStroke = if (isSelected) BorderStroke(0.6.dp, cs.outlineVariant.copy(alpha = 0.8f)) else null
                Surface(
                    shape = RoundedCornerShape(50),
                    color = bgColor,
                    border = null,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                    modifier = (if (fillEqual) Modifier.weight(1f) else Modifier)
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(option) }
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (compact) 7.dp else 10.dp,
                            vertical = if (compact) 6.dp else 8.dp
                        ),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (icon != null) {
                            Icon(
                                icon(option),
                                contentDescription = null,
                                tint = fgColor,
                                modifier = Modifier.size(if (compact) 13.dp else 15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = label(option),
                            fontSize = if (compact) 11.5.sp else 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val b = badge?.invoke(option)
                        if (!b.isNullOrBlank()) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = b,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) cs.primary else cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProviderKeyRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    onTest: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var reveal by remember { mutableStateOf(false) }
    val configured = value.isNotBlank()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (configured) cs.primary else cs.outlineVariant)
            )
            Text(
                label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (configured) "Configurada" else "Vazia",
                fontSize = 11.sp,
                color = if (configured) cs.primary else cs.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Cole a chave aqui…", fontSize = 13.sp) },
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    if (value.isNotEmpty()) {
                        IconButton(onClick = { reveal = !reveal }) {
                            Icon(
                                if (reveal) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                if (reveal) "Ocultar chave" else "Mostrar chave",
                                modifier = Modifier.size(18.dp),
                                tint = cs.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp), colors = app.openrt.nativeapp.ui.theme.borderlessFieldColors()
            )
            FilledTonalButton(
                onClick = onTest,
                enabled = configured,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Testar", fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun DrawerFooterItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    badge: String? = null,
    badgeAlert: Boolean = false,
    trailingText: String? = null
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = cs.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                trailingText,
                fontSize = 11.5.sp,
                color = cs.onSurfaceVariant
            )
        }
        if (!badge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (badgeAlert) cs.error.copy(alpha = 0.14f) else cs.primary.copy(alpha = 0.14f)
            ) {
                Text(
                    badge,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (badgeAlert) cs.error else cs.primary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun ToolLogsBanner(logs: List<String>) {
    var expanded by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "toolChevron")
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.secondaryContainer,
        border = null,
        modifier = Modifier
            .animateContentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
    ) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Build, null, Modifier.size(13.dp), tint = cs.primary)
                Spacer(Modifier.width(6.dp))
                val hasResponseMetadata = logs.any { it.startsWith("Modelo utilizado:") }
                val hasToolActivity = logs.any {
                    !it.startsWith("Modelo utilizado:") &&
                        !it.startsWith("Rota informada pelo provedor:") &&
                        !it.startsWith("Modo Pensamento:") &&
                        !it.startsWith("Fallback automático:")
                }
                Text(
                    when {
                        hasResponseMetadata && hasToolActivity -> "Atividade e detalhes"
                        hasResponseMetadata -> "Detalhes da resposta"
                        else -> "${logs.size} ação(ões) do agente"
                    },
                    fontSize = 12.sp,
                    color = cs.onSurface,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Ocultar detalhes" else "Ver detalhes",
                    modifier = Modifier.size(16.dp).rotate(chevronRotation),
                    tint = cs.onSurfaceVariant
                )
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    logs.forEach { entry ->
                        Text(
                            "• $entry",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModelRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) cs.primaryContainer.copy(alpha = 0.72f) else cs.surface,
        border = null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    detail,
                    color = cs.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(cs.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Check,
                        "Selecionado",
                        tint = cs.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun Answer(text: String, copy: (String) -> Unit) {
    MarkdownText(text = text, onCopyCode = copy)
}

@Composable
internal fun OpenrtLogoMark(size: Dp) {
    Image(
        painter = painterResource(R.drawable.prismind_logo),
        contentDescription = null,
        modifier = Modifier.size(size)
    )
}

@Composable
internal fun OpenrtWordmark(fontSize: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenrtLogoMark(size = (fontSize + 10).dp)
        WordmarkText(fontSize)
    }
}

@Composable
private fun WordmarkText(fontSize: Int) {
    val cs = MaterialTheme.colorScheme
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = cs.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)) {
                append("Prismind")
            }
            withStyle(SpanStyle(color = cs.primary, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp)) {
                append("")
            }
        },
        fontSize = fontSize.sp
    )
}

@Composable
internal fun SectionLabel(text: String) {
    OptionSectionHeader(
        title = text,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}
