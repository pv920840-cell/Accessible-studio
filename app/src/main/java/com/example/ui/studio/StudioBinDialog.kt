package com.example.ui.studio

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.StudioBin

/**
 * The bin: what he deleted, waiting to be put back or deleted for good.
 *
 * Every row is a button, every action speaks its result, and nothing leaves the bin without a tap.
 */
@Composable
fun StudioBinDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var items by remember { mutableStateOf(StudioBin.items(context)) }

    fun deletedWords(millis: Long): String = try {
        DateUtils.getRelativeTimeSpanString(
            millis,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS
        ).toString()
    } catch (_: Throwable) {
        "earlier"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dialog_bin"),
        title = { Text("Bin", fontWeight = FontWeight.Black) },
        text = {
            if (items.isEmpty()) {
                Text("The bin is empty. A deleted project or export waits here, so a wrong delete can be put back.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${items.size} ${if (items.size == 1) "item is" else "items are"} waiting. Put one back, or delete it for good.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    items.forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {
                                    contentDescription =
                                        "${item.name}, ${item.kindWords}, deleted ${deletedWords(item.deletedAt)}"
                                },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${item.name} (${item.kindWords})",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Deleted ${deletedWords(item.deletedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val restored = StudioBin.restore(context, item)
                                        items = StudioBin.items(context)
                                        AccessibilityHelper.announceAction(
                                            view,
                                            message = if (restored) {
                                                "${item.name} is back."
                                            } else {
                                                "${item.name} could not be put back."
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_bin_restore_${item.id}")
                                        .semantics(mergeDescendants = true) { role = Role.Button },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Put back", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val purged = StudioBin.purge(context, item)
                                        items = StudioBin.items(context)
                                        AccessibilityHelper.announceAction(
                                            view,
                                            message = if (purged) {
                                                "${item.name} is deleted for good."
                                            } else {
                                                "${item.name} could not be deleted."
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_bin_purge_${item.id}")
                                        .semantics(mergeDescendants = true) { role = Role.Button },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Delete forever", fontWeight = FontWeight.Bold) }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Closed the bin")
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_bin_close")
            ) { Text("Close", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            if (items.isNotEmpty()) {
                TextButton(
                    onClick = {
                        val gone = StudioBin.empty(context)
                        items = StudioBin.items(context)
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (gone == 1) "One item deleted for good. The bin is empty." else "$gone items deleted for good. The bin is empty."
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_bin_empty")
                ) { Text("Empty bin") }
            }
        }
    )
}
