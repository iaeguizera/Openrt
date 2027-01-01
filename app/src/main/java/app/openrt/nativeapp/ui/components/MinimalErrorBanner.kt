package app.openrt.nativeapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openrt.nativeapp.ErrorSeverity
import app.openrt.nativeapp.MinimalError

/**
 * Minimalist single-row status/error banner:
 * - Soft translucent tint with a hairline border (never loud full-saturation red blocks).
 * - Concise title + short hint; technical details remain hidden unless tapped.
 */
@Composable
internal fun MinimalErrorBanner(
    error: MinimalError,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onOpenConsole: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    var showDetails by remember(error) { mutableStateOf(false) }

    val accent = when (error.severity) {
        ErrorSeverity.ERROR -> cs.error
        ErrorSeverity.WARNING -> cs.primary
        ErrorSeverity.INFO -> cs.onSurfaceVariant
    }
    val container = when (error.severity) {
        ErrorSeverity.ERROR -> cs.error.copy(alpha = 0.08f)
        ErrorSeverity.WARNING -> cs.primary.copy(alpha = 0.08f)
        ErrorSeverity.INFO -> cs.surfaceVariant.copy(alpha = 0.50f)
    }
    val border = null
    val icon = when (error.severity) {
        ErrorSeverity.ERROR -> Icons.Default.ErrorOutline
        ErrorSeverity.WARNING -> Icons.Default.WarningAmber
        ErrorSeverity.INFO -> Icons.Default.Info
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = null,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(Modifier.padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.padding(5.dp)
                    )
                }
                Spacer(Modifier.width(9.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(enabled = error.technicalDetail.isNotBlank()) { showDetails = !showDetails }
                        .padding(vertical = 2.dp)
                ) {
                    Text(
                        text = error.title,
                        color = cs.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (error.hint.isNotBlank()) {
                        Text(
                            text = error.hint,
                            color = cs.onSurfaceVariant,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (canRetry && error.canRetry) {
                    IconButton(onClick = onRetry, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Refresh, "Tentar de novo", tint = accent, modifier = Modifier.size(17.dp))
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, "Fechar", tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
            AnimatedVisibility(visible = showDetails && error.technicalDetail.isNotBlank(), enter = fadeIn(), exit = fadeOut()) {
                Column(
                    Modifier.padding(top = 6.dp, end = 8.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        error.technicalDetail,
                        color = cs.onSurfaceVariant,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 14.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (onOpenConsole != null) {
                        Text(
                            "Ver console",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clickable { onOpenConsole() }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
