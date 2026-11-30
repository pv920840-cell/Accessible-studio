package com.example.accessibility

import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/**
 * Standardized Jetpack Compose AccessibilityHelper modifiers so TalkBack consistently
 * exposes control roles, active states, merged descriptions, and 48dp minimum touch targets.
 */
fun Modifier.accessibleButtonSemantics(
    description: String,
    state: String? = null,
    mergeDescendants: Boolean = true
): Modifier = this.semantics(mergeDescendants = mergeDescendants) {
    role = Role.Button
    contentDescription = description
    if (!state.isNullOrBlank()) {
        stateDescription = state
    }
}

fun Modifier.accessibleSwitchSemantics(
    label: String,
    checked: Boolean,
    summary: String = "",
    mergeDescendants: Boolean = true
): Modifier = this.semantics(mergeDescendants = mergeDescendants) {
    role = Role.Switch
    stateDescription = if (checked) "On" else "Off"
    contentDescription = if (summary.isNotBlank()) "$label, $summary" else label
}

@Composable
fun Modifier.accessibleToggleRow(
    view: View? = LocalView.current,
    label: String,
    checked: Boolean,
    summary: String = "",
    description: String = summary,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit
): Modifier {
    val resolvedSummary = description.ifBlank { summary }
    return this
        .heightIn(min = 48.dp)
        .clickable(
            enabled = enabled,
            role = Role.Switch,
            onClickLabel = if (checked) "Turn off $label" else "Turn on $label"
        ) {
            val next = !checked
            onToggle(next)
            AccessibilityHelper.announceStateChange(view, label, next)
        }
        .accessibleSwitchSemantics(
            label = label,
            checked = checked,
            summary = resolvedSummary,
            mergeDescendants = false
        )
}

fun Modifier.accessibleChipSemantics(
    description: String,
    selected: Boolean
): Modifier = this
    .heightIn(min = 48.dp)
    .semantics(mergeDescendants = true) {
        stateDescription = if (selected) "Selected" else "Not selected"
        contentDescription = description
    }

@Composable
fun Modifier.accessibleActionCard(
    view: View? = LocalView.current,
    description: String,
    announcement: String = description,
    onClick: () -> Unit
): Modifier = this
    .heightIn(min = 48.dp)
    .clickable(
        role = Role.Button,
        onClickLabel = description
    ) {
        AccessibilityHelper.announceAction(view, view?.context, announcement)
        onClick()
    }
    .semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = description
    }
