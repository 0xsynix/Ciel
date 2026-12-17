package app.ciel.haze.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import app.ciel.haze.ui.icons.Icon
import app.ciel.haze.ui.player.ThinSlider

private val appleBlue: Color
    @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color(0xFF007AFF) else Color(0xFF0A84FF)

/** A translucent navigation bar. The title appears when the large title scrolls away. */
@Composable
fun AppleNavBar(title: String, collapsed: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().sheetGlass(androidx.compose.foundation.shape.RoundedCornerShape(0.dp))) {
        Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
            if (collapsed) Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(MaterialTheme.colorScheme.outlineVariant))
    }
}

/** A capsule button with a spring press and optional prominent fill. */
@Composable
fun AppleButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    prominent: Boolean = true,
    destructive: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(), label = "buttonPress")
    val haptics = LocalHapticFeedback.current
    val color = if (destructive) MaterialTheme.colorScheme.error else appleBlue
    Box(
        modifier.scale(scale).clip(CircleShape)
            .background(if (prominent) color.copy(alpha = if (enabled) 1f else 0.35f) else color.copy(alpha = 0.12f))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .heightIn(min = 44.dp).padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (prominent) Color.White else color.copy(alpha = if (enabled) 1f else 0.4f),
            fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun AppleIconButton(icon: ImageVector, description: String, onClick: () -> Unit, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
            onClick = onClick,
        ).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint)
    }
}

/** A themed Apple Music-style slider with a larger touch target than its track. */
@Composable
fun AppleSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    ThinSlider(
        value = value.coerceIn(0f, 1f),
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        idleHeight = 4.dp,
        activeHeight = 8.dp,
        activeColor = appleBlue,
        inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
        markerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
    )
}

data class AppleSheetAction(val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/** An action sheet with a separate Cancel button. */
@Composable
fun AppleActionSheet(actions: List<AppleSheetAction>, cancelLabel: String, onDismiss: () -> Unit) {
    GlassSheet(onDismissRequest = onDismiss) { dismiss ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            actions.forEachIndexed { index, action ->
                if (index > 0) Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                    ) { dismiss(); action.onClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(action.label, color = if (action.destructive) MaterialTheme.colorScheme.error else appleBlue, fontSize = 17.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            AppleButton(cancelLabel, dismiss, Modifier.fillMaxWidth(), prominent = false)
        }
    }
}
