package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.accessibility.AccessibilityHelper

/**
 * Who made every AI model and component in the app, and under what license, opened from
 * Settings > About. The list is [CreditsCatalog], built from the same model list the picker walks,
 * so this screen cannot fall behind the app.
 *
 * TalkBack: one sentence per entry, starting with the developer's name, the same text that is on
 * screen; a real 48 dp button under each entry to its source page, labelled with the site name;
 * headings for the three sections; and nothing that collapses, expands or hides.
 */
@Composable
fun CreditsAndLicensesDialog(
    isHighContrast: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val entryColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant
    val entryBorder = if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp)
                .testTag("dialog_credits_and_licenses"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Credits and licenses",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = CreditsCatalog.countsSentence(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Closed credits and licenses")
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_credits_dialog_close_top")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close credits and licenses"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                Text(
                    text = "Accessible Studio uses these AI models and components. Each one is named with its developer, its license and the page it comes from. Nothing is bundled in the app that is not listed here.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth()
                )

                CreditsSectionHeading("AI models", isHighContrast)
                Text(
                    text = "The app downloads these only when you ask it to separate stems, and the large one first.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Where UVR records no author for a file, the row names UVR's core developers, Anjok07 and aufr33, because UVR's own README says its core developers trained these models.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                CreditsCatalog.MODEL_ENTRIES.forEach { entry ->
                    CreditRow(
                        entry = entry,
                        entryColor = entryColor,
                        entryBorder = entryBorder,
                        onOpenSource = {
                            AccessibilityHelper.announceAction(view, "Opening the source page for " + entry.title)
                            openCreditSource(context, entry.sourceUrl)
                        }
                    )
                }

                CreditsSectionHeading("Components", isHighContrast)
                CreditsCatalog.COMPONENT_ENTRIES.forEach { entry ->
                    CreditRow(
                        entry = entry,
                        entryColor = entryColor,
                        entryBorder = entryBorder,
                        onOpenSource = {
                            AccessibilityHelper.announceAction(view, "Opening the source page for " + entry.title)
                            openCreditSource(context, entry.sourceUrl)
                        }
                    )
                }

                CreditsSectionHeading("Special thanks", isHighContrast)
                CreditsCatalog.SPECIAL_THANKS.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = line }
                    )
                }

                HorizontalDivider()

                Text(
                    text = "The full license texts are in the repository, in THIRD_PARTY_LICENSES.md beside CREDITS.md.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Opening the full license texts on GitHub")
                        openCreditSource(context, CreditsCatalog.REPO_LICENSES_URL)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_credits_open_licenses_file")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Open the full license texts on GitHub"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Full license texts on GitHub", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Closed credits and licenses")
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_credits_dialog_close")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Close credits and licenses"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Close", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun CreditsSectionHeading(title: String, isHighContrast: Boolean) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Black,
        color = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .semantics { heading() }
    )
}

/**
 * One credited model or component: the sentence, then a button to its source page.
 *
 * The sentence is the entry's own [CreditEntry.spokenSummary], shown as the text and set as the
 * content description, so a listener hears exactly what a sighted reader sees.
 */
@Composable
private fun CreditRow(
    entry: CreditEntry,
    entryColor: Color,
    entryBorder: Color,
    onOpenSource: () -> Unit
) {
    val sentence = entry.spokenSummary()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = entryColor),
        border = BorderStroke(1.dp, entryBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = sentence,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = sentence }
            )
            OutlinedButton(
                onClick = onOpenSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_credit_source_" + entry.title)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Open the source page for " + entry.title + ", on " + entry.sourceHost()
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Source: " + entry.sourceHost(), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Open a credit's source page in the browser, and say so plainly when there is no browser. */
private fun openCreditSource(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        Toast.makeText(context, "Unable to open a browser.", Toast.LENGTH_SHORT).show()
    }
}
