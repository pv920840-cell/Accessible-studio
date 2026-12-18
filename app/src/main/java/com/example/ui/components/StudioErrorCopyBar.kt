package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.util.StudioErrorReport
import kotlinx.coroutines.delay

/**
 * The one Copy Error surface. Every failure the app reports goes through StudioErrorReport, and
 * this bar follows the newest one, so no screen can report a failure without offering the button.
 */
@Composable
fun StudioErrorCopyBar(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    var failure by remember { mutableStateOf(StudioErrorReport.lastFailure) }
    var seen by remember { mutableStateOf(StudioErrorReport.revision) }
    var dismissed by remember { mutableStateOf<Long>(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            val revision = StudioErrorReport.revision
            if (revision != seen) {
                seen = revision
                failure = StudioErrorReport.lastFailure
            }
            delay(400L)
        }
    }

    val current = failure ?: return
    if (dismissed == current.at) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("bar_copy_error"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = current.spoken,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = current.spoken }
            )
            Button(
                onClick = {
                    val copied = StudioErrorReport.copy(context, current)
                    AccessibilityHelper.announceAction(
                        view,
                        if (copied) {
                            "Error copied. Paste it into a message to send it."
                        } else {
                            "The error could not be copied. Please try again."
                        }
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_copy_error")
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            "Copy Error, copies the whole report so it can be pasted into a message"
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Copy Error", fontWeight = FontWeight.Black)
            }
            OutlinedButton(
                onClick = {
                    dismissed = current.at
                    AccessibilityHelper.announceAction(view, "Error bar closed")
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_copy_error_dismiss")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Close the error bar"
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * A Copy Error button for a screen or dialog that already shows its own failure text.
 */
@Composable
fun CopyErrorButton(
    modifier: Modifier = Modifier,
    failure: StudioErrorReport.Failure? = null,
    label: String = "Copy Error"
) {
    val context = LocalContext.current
    val view = LocalView.current
    val target = failure ?: StudioErrorReport.lastFailure
    Button(
        onClick = {
            val copied = StudioErrorReport.copy(context, target)
            AccessibilityHelper.announceAction(
                view,
                if (copied) {
                    "Error copied. Paste it into a message to send it."
                } else {
                    "The error could not be copied. Please try again."
                }
            )
        },
        enabled = target != null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("btn_copy_error_inline")
            .semantics {
                role = Role.Button
                contentDescription =
                    "$label, copies the whole report so it can be pasted into a message"
            },
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(label, fontWeight = FontWeight.Black)
    }
}
