package com.drivelog.app.ui.glass

import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.drivelog.app.ui.theme.LocalLook

/** A button of a [GlassDialog]. */
class DialogButton(val label: String, val isEnabled: Boolean = true, val onClick: () -> Unit)

/** Asks for a decision. [confirm] stands out, in red if it [isDestructive]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: DialogButton,
    cancel: DialogButton,
    isDestructive: Boolean = false,
    content: @Composable () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        val view = LocalView.current
        // A dialog is a window of its own, so only Android itself can blur what is behind it.
        val look = LocalLook.current
        val isBlurred = remember(view, look) { look.isGlass && view.blurBehindDialog() }
        val shape = RoundedCornerShape(32.dp)
        Column(
            modifier = Modifier
                .raisedGlass(shape, alpha = if (isBlurred) 0.72f else 1f)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() }
            val colors = MaterialTheme.colorScheme
            val confirmButton = @Composable { modifier: Modifier ->
                if (isDestructive) {
                    CapsuleButton(confirm, colors.errorContainer, colors.onErrorContainer, modifier)
                } else {
                    CapsuleButton(confirm, colors.primary, colors.onPrimary, modifier)
                }
            }
            val cancelButton = @Composable { modifier: Modifier ->
                CapsuleButton(cancel, colors.onSurface.copy(alpha = 0.14f), colors.onSurface, modifier)
            }
            // Large text does not fit side by side.
            if (LocalDensity.current.fontScale > 1.3f) {
                confirmButton(Modifier)
                cancelButton(Modifier)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    cancelButton(Modifier.weight(1f))
                    confirmButton(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CapsuleButton(
    button: DialogButton,
    color: Color,
    contentColor: Color,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .alpha(if (button.isEnabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(color)
            .clickable(enabled = button.isEnabled, role = Role.Button, onClick = button.onClick)
            .heightIn(min = 48.dp)
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = button.label,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** Returns false if this phone cannot blur or has it switched off, for example to save battery. */
private fun View.blurBehindDialog(): Boolean {
    val window = (parent as? DialogWindowProvider)?.window ?: return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    window.attributes = window.attributes.apply {
        blurBehindRadius = (24 * resources.displayMetrics.density).toInt()
    }
    window.setDimAmount(0.4f)
    return window.windowManager.isCrossWindowBlurEnabled
}

@Composable
fun GlassMenu(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    items: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = LocalLook.current.raised,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
        content = items,
    )
}
