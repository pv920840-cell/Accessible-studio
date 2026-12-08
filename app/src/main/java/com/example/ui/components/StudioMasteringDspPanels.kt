package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.audio.PitchCorrectionScale
import com.example.audio.StudioDspCategory
import com.example.audio.StudioDspChainStep
import com.example.audio.StudioDspConfig
import com.example.audio.StudioDspEffectType
import com.example.audio.StudioMasteringDspEngine
import com.example.ui.theme.LocalHighContrast
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Accessible Studio Mastering & Vocal DSP Rack (20 Processors, Presets & Effect Chains)
 * Supports TalkBack semantics, 48dp+ controls,
 * real-time preview audition, and offline rendering into the workspace Undo stack.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioMasteringDspRackCard(
    sampleRate: Int,
    onApplyDspTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onAuditionDspTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    modifier: Modifier = Modifier,
    focusedEffect: StudioDspEffectType? = null,
    showChainBuilderOnly: Boolean = false,
    externalConfig: StudioDspConfig? = null,
    onExternalConfigChange: ((StudioDspConfig) -> Unit)? = null,
    externalChain: SnapshotStateList<StudioDspChainStep>? = null,
    onAfterApplySingleEffect: (() -> Unit)? = null
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current

    var selectedCategory by remember { mutableStateOf<StudioDspCategory?>(null) }
    var internalSelectedEffect by remember { mutableStateOf(focusedEffect ?: StudioDspEffectType.PARAMETRIC_EQ) }
    LaunchedEffect(focusedEffect) {
        if (focusedEffect != null) {
            internalSelectedEffect = focusedEffect
        }
    }
    val selectedEffect = focusedEffect ?: internalSelectedEffect
    var internalConfig by remember { mutableStateOf(StudioDspConfig()) }
    val dspConfig = externalConfig ?: internalConfig
    fun updateConfig(next: StudioDspConfig) {
        if (onExternalConfigChange != null) {
            onExternalConfigChange(next)
        } else {
            internalConfig = next
        }
    }
    val internalChain = remember {
        mutableStateListOf<StudioDspChainStep>().apply {
            add(StudioDspChainStep("init_eq", StudioDspEffectType.PARAMETRIC_EQ, enabled = true, config = StudioDspConfig()))
            add(StudioDspChainStep("init_comp", StudioDspEffectType.COMPRESSOR, enabled = true, config = StudioDspConfig()))
            add(StudioDspChainStep("init_limit", StudioDspEffectType.MASTERING_LIMITER, enabled = true, config = StudioDspConfig()))
        }
    }
    val effectChain = externalChain ?: internalChain

    val visibleEffects = remember(selectedCategory) {
        if (selectedCategory == null) {
            StudioDspEffectType.entries
        } else {
            StudioDspEffectType.entries.filter { it.category == selectedCategory }
        }
    }

    val cardTag = when {
        focusedEffect != null -> "card_single_fx_dsp_${focusedEffect.id}"
        showChainBuilderOnly -> "card_fx_pro_chains"
        else -> "card_fx_pro_mastering"
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag(cardTag),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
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
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = when {
                                focusedEffect != null -> focusedEffect.titleEn.uppercase()
                                showChainBuilderOnly -> "MASTERING PRESETS & EFFECT CHAIN"
                                else -> "PRO MASTERING & VOCAL DSP (20 TOOLS)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = when {
                                focusedEffect != null -> "${focusedEffect.category.labelEn} • 100% Offline"
                                showChainBuilderOnly -> "Curated Presets • Sequential Effect Chains • 100% Offline"
                                else -> "20 Built-In Processors • Presets • Effect Chains • 100% Offline"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (focusedEffect == null) {
                // Curated Mastering Presets
                Text(
                    text = "Studio Mastering Presets",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioMasteringDspEngine.DEFAULT_PRESETS.forEach { preset ->
                    OutlinedButton(
                        onClick = {
                            effectChain.clear()
                            preset.steps.forEach { step ->
                                effectChain.add(step.copy(id = "${step.id}_${UUID.randomUUID().toString().take(6)}"))
                            }
                            preset.steps.firstOrNull()?.let { first ->
                                internalSelectedEffect = first.effect
                                updateConfig(first.config)
                            }
                            AccessibilityHelper.announceAction(
                                view,
                                "Loaded preset ${preset.nameEn} with ${preset.steps.size} processors"
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_mastering_preset_${preset.id}")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Load preset ${preset.nameEn}. ${preset.description}"
                            },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(preset.nameEn, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            if (focusedEffect == null && !showChainBuilderOnly) {
                HorizontalDivider()

                // Category Filter Chips
                Text(
                    text = "Category Filter",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val allSel = selectedCategory == null
                    FilterChip(
                        selected = allSel,
                        onClick = {
                            selectedCategory = null
                            AccessibilityHelper.announceSelection(view, "Category", "All 20 Processors")
                        },
                        label = { Text("All (20)", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chip_dsp_cat_all")
                            .accessibleChipSemantics("All 20 DSP processors", allSel)
                    )
                    StudioDspCategory.entries.forEach { cat ->
                        val sel = selectedCategory == cat
                        FilterChip(
                            selected = sel,
                            onClick = {
                                selectedCategory = cat
                                if (selectedEffect.category != cat) {
                                    StudioDspEffectType.entries.firstOrNull { it.category == cat }?.let {
                                        internalSelectedEffect = it
                                    }
                                }
                                AccessibilityHelper.announceSelection(view, "Category", cat.labelEn)
                            },
                        label = { Text(cat.labelEn, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chip_dsp_cat_${cat.name.lowercase()}")
                            .accessibleChipSemantics(cat.labelEn, sel),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }

            // 20 Processor Picker Buttons
            Text(
                text = "Select Processor (${visibleEffects.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                visibleEffects.forEach { effect ->
                    val isSel = selectedEffect == effect
                    val tag = "btn_dsp_fx_${effect.id}"
                    if (isSel) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceSelection(view, "Processor", effect.titleEn)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Selected"
                                    contentDescription = "${effect.titleEn}, ${effect.subtitleEn}. Selected."
                                },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(effect.titleEn, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                internalSelectedEffect = effect
                                AccessibilityHelper.announceSelection(view, "Processor", effect.titleEn)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Not selected"
                                    contentDescription = "Select ${effect.titleEn}. ${effect.subtitleEn}"
                                },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(effect.titleEn, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                        }
                    }
                }
            }
            } // end if (focusedEffect == null && !showChainBuilderOnly)
            } // end if (focusedEffect == null)

            if (!showChainBuilderOnly) {
            // Active Processor Parameter Controls
            Surface(
                color = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_dsp_active_params")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedEffect.titleEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.testTag("txt_selected_dsp_title")
                            )
                            Text(
                                text = selectedEffect.subtitleEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (focusedEffect != null) {
                        val presetsList = remember(selectedEffect) {
                            listOf("Default", "Subtle", "Studio Balanced", "Bold Boost")
                        }
                        var activePresetLabel by remember(selectedEffect) { mutableStateOf("Default") }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("row_dsp_single_presets"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Presets (${selectedEffect.titleEn})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                presetsList.forEach { presetLabel ->
                                    val isPresetSel = activePresetLabel == presetLabel
                                    FilterChip(
                                        selected = isPresetSel,
                                        onClick = {
                                            activePresetLabel = presetLabel
                                            updateConfig(presetDspConfigFor(selectedEffect, dspConfig, presetLabel))
                                            AccessibilityHelper.announceSelection(view, "Preset", "$presetLabel for ${selectedEffect.titleEn}")
                                        },
                                        label = { Text(presetLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("chip_dsp_preset_${presetLabel.lowercase().replace(' ', '_')}")
                                            .accessibleChipSemantics("Preset $presetLabel for ${selectedEffect.titleEn}", isPresetSel)
                                    )
                                }
                            }
                        }
                    }

                    DspEffectParameterControls(
                        effect = selectedEffect,
                        config = dspConfig,
                        onConfigChange = { updateConfig(it) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val eff = selectedEffect
                                val cfg = dspConfig
                                AccessibilityHelper.announceAction(view, "Auditioning ${eff.titleEn}")
                                onAuditionDspTransform("Previewing ${eff.titleEn}") { pcm ->
                                    StudioMasteringDspEngine.applySingleEffect(
                                        samples = pcm,
                                        sampleRate = sampleRate,
                                        effect = eff,
                                        config = cfg
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_dsp_preview_single")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Preview ${selectedEffect.titleEn} audio"
                                },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Hearing, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val eff = selectedEffect
                                val cfg = dspConfig
                                AccessibilityHelper.announceAction(view, "Applying ${eff.titleEn}")
                                onApplyDspTransform("Applied ${eff.titleEn}") { pcm ->
                                    StudioMasteringDspEngine.applySingleEffect(
                                        samples = pcm,
                                        sampleRate = sampleRate,
                                        effect = eff,
                                        config = cfg
                                    )
                                }
                                onAfterApplySingleEffect?.invoke()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_dsp_apply_single")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply ${selectedEffect.titleEn} to track"
                                },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Apply Effect", fontWeight = FontWeight.Black)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val newStep = StudioDspChainStep(
                                id = "${selectedEffect.id}_${UUID.randomUUID().toString().take(6)}",
                                effect = selectedEffect,
                                enabled = true,
                                config = dspConfig
                            )
                            effectChain.add(newStep)
                            AccessibilityHelper.announceAction(
                                view,
                                "Added ${selectedEffect.titleEn} to Effect Chain (${effectChain.size} steps)"
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_dsp_add_to_chain")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Add ${selectedEffect.titleEn} with current settings to sequential Effect Chain"
                            },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add to Effect Chain", fontWeight = FontWeight.Bold)
                    }
                }
            }
            } // end if (!showChainBuilderOnly)

            if (focusedEffect == null) {
            HorizontalDivider()

            // Sequential Effect Chain Builder
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Effect Chain (${effectChain.size} Steps)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Black
                )
                if (effectChain.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            effectChain.clear()
                            AccessibilityHelper.announceAction(view, "Cleared effect chain")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_dsp_clear_chain")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Clear all steps from effect chain"
                            }
                    ) {
                        Text("Clear", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (effectChain.isEmpty()) {
                Text(
                    text = "Effect chain is empty. Choose a processor above and tap Add to Effect Chain, or load a Mastering Preset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                effectChain.forEachIndexed { index, step ->
                    Surface(
                        color = if (isHighContrast) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("row_dsp_chain_step_$index")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Switch(
                                checked = step.enabled,
                                onCheckedChange = { checked ->
                                    effectChain[index] = step.copy(enabled = checked)
                                    AccessibilityHelper.announceStateChange(view, step.effect.titleEn, checked)
                                },
                                modifier = Modifier
                                    .testTag("switch_chain_step_$index")
                                    .semantics {
                                        stateDescription = if (step.enabled) "Enabled" else "Bypassed"
                                        contentDescription = "${step.effect.titleEn} step ${index + 1}, ${if (step.enabled) "enabled" else "bypassed"}"
                                    }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${index + 1}. ${step.effect.titleEn}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = step.effect.category.labelEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (index > 0) {
                                IconButton(
                                    onClick = {
                                        val moved = effectChain.removeAt(index)
                                        effectChain.add(index - 1, moved)
                                        AccessibilityHelper.announceAction(view, "Moved ${step.effect.titleEn} up")
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Move ${step.effect.titleEn} earlier in chain"
                                        }
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = null)
                                }
                            }
                            if (index < effectChain.lastIndex) {
                                IconButton(
                                    onClick = {
                                        val moved = effectChain.removeAt(index)
                                        effectChain.add(index + 1, moved)
                                        AccessibilityHelper.announceAction(view, "Moved ${step.effect.titleEn} down")
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Move ${step.effect.titleEn} later in chain"
                                        }
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = null)
                                }
                            }
                            IconButton(
                                onClick = {
                                    effectChain.removeAt(index)
                                    AccessibilityHelper.announceAction(view, "Removed ${step.effect.titleEn} from chain")
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("btn_chain_remove_$index")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Remove ${step.effect.titleEn} from chain"
                                    }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val snapshot = effectChain.toList()
                            AccessibilityHelper.announceAction(view, "Previewing full mastering chain")
                            onAuditionDspTransform("Previewing Effect Chain (${snapshot.count { it.enabled }} active)") { pcm ->
                                StudioMasteringDspEngine.applyEffectChain(pcm, snapshot, sampleRate)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_dsp_preview_chain")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Audition full effect chain preview"
                            },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Hearing, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Preview Chain", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val snapshot = effectChain.toList()
                            val activeCount = snapshot.count { it.enabled }
                            AccessibilityHelper.announceAction(view, "Rendering full effect chain")
                            onApplyDspTransform("Applied Mastering Chain ($activeCount FX)") { pcm ->
                                StudioMasteringDspEngine.applyEffectChain(pcm, snapshot, sampleRate)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_dsp_apply_chain")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Apply full mastering effect chain to audio track"
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Apply Chain (${effectChain.count { it.enabled }})", fontWeight = FontWeight.Black)
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DspEffectParameterControls(
    effect: StudioDspEffectType,
    config: StudioDspConfig,
    onConfigChange: (StudioDspConfig) -> Unit
) {
    when (effect) {
        StudioDspEffectType.PARAMETRIC_EQ -> {
            AccessibleEffectSlider("Low Shelf (100 Hz)", config.paramLowShelfDb, { onConfigChange(config.copy(paramLowShelfDb = it)) }, -12f..12f, 0.5f, "${"%.1f".format(config.paramLowShelfDb)} dB", "Low shelf gain", "slider_dsp_param_low")
            AccessibleEffectSlider("Low-Mid (350 Hz)", config.paramLowMidDb, { onConfigChange(config.copy(paramLowMidDb = it)) }, -12f..12f, 0.5f, "${"%.1f".format(config.paramLowMidDb)} dB", "Low mid gain", "slider_dsp_param_lowmid")
            AccessibleEffectSlider("High-Mid (2.8 kHz)", config.paramHighMidDb, { onConfigChange(config.copy(paramHighMidDb = it)) }, -12f..12f, 0.5f, "${"%.1f".format(config.paramHighMidDb)} dB", "High mid gain", "slider_dsp_param_highmid")
            AccessibleEffectSlider("High Shelf (9 kHz)", config.paramHighShelfDb, { onConfigChange(config.copy(paramHighShelfDb = it)) }, -12f..12f, 0.5f, "${"%.1f".format(config.paramHighShelfDb)} dB", "High shelf air gain", "slider_dsp_param_high")
        }
        StudioDspEffectType.COMPRESSOR -> {
            AccessibleEffectSlider("Threshold", config.compThresholdDb, { onConfigChange(config.copy(compThresholdDb = it)) }, -42f..-2f, 1f, "${config.compThresholdDb.roundToInt()} dB", "Compressor threshold", "slider_dsp_comp_thresh")
            AccessibleEffectSlider("Ratio", config.compRatio, { onConfigChange(config.copy(compRatio = it)) }, 1.5f..12f, 0.5f, "${"%.1f".format(config.compRatio)}:1", "Compressor ratio", "slider_dsp_comp_ratio")
            AccessibleEffectSlider("Makeup Gain", config.compMakeupDb, { onConfigChange(config.copy(compMakeupDb = it)) }, 0f..14f, 0.5f, "+${"%.1f".format(config.compMakeupDb)} dB", "Makeup gain", "slider_dsp_comp_makeup")
        }
        StudioDspEffectType.NOISE_GATE -> {
            AccessibleEffectSlider("Gate Threshold", config.gateThresholdDb, { onConfigChange(config.copy(gateThresholdDb = it)) }, -65f..-12f, 1f, "${config.gateThresholdDb.roundToInt()} dB", "Noise gate threshold", "slider_dsp_gate_thresh")
            AccessibleEffectSlider("Attenuation Range", config.gateRangeDb, { onConfigChange(config.copy(gateRangeDb = it)) }, -60f..-6f, 2f, "${config.gateRangeDb.roundToInt()} dB", "Gate attenuation range", "slider_dsp_gate_range")
        }
        StudioDspEffectType.SPECTRAL_DENOISE -> {
            AccessibleEffectSlider("Noise Threshold", config.spectralThresholdDb, { onConfigChange(config.copy(spectralThresholdDb = it)) }, -60f..-10f, 1f, "${config.spectralThresholdDb.roundToInt()} dB", "Spectral threshold", "slider_dsp_spec_thresh")
            AccessibleEffectSlider("Noise Reduction", config.spectralReductionDb, { onConfigChange(config.copy(spectralReductionDb = it)) }, 2f..28f, 1f, "${config.spectralReductionDb.roundToInt()} dB", "Spectral reduction", "slider_dsp_spec_red")
        }
        StudioDspEffectType.MULTIBAND_COMPRESSOR -> {
            AccessibleEffectSlider("Low Band Threshold", config.mbLowCompDb, { onConfigChange(config.copy(mbLowCompDb = it)) }, -36f..-4f, 1f, "${config.mbLowCompDb.roundToInt()} dB", "Low band threshold", "slider_dsp_mb_low")
            AccessibleEffectSlider("Mid Band Threshold", config.mbMidCompDb, { onConfigChange(config.copy(mbMidCompDb = it)) }, -36f..-4f, 1f, "${config.mbMidCompDb.roundToInt()} dB", "Mid band threshold", "slider_dsp_mb_mid")
            AccessibleEffectSlider("High Band Threshold", config.mbHighCompDb, { onConfigChange(config.copy(mbHighCompDb = it)) }, -36f..-4f, 1f, "${config.mbHighCompDb.roundToInt()} dB", "High band threshold", "slider_dsp_mb_high")
            AccessibleEffectSlider("Band Ratio", config.mbRatio, { onConfigChange(config.copy(mbRatio = it)) }, 1.5f..10f, 0.5f, "${"%.1f".format(config.mbRatio)}:1", "Multiband ratio", "slider_dsp_mb_ratio")
        }
        StudioDspEffectType.MASTERING_LIMITER -> {
            AccessibleEffectSlider("Ceiling", config.limiterCeilingDb, { onConfigChange(config.copy(limiterCeilingDb = it)) }, -6f..-0.1f, 0.1f, "${"%.1f".format(config.limiterCeilingDb)} dBFS", "Limiter ceiling", "slider_dsp_limit_ceiling")
            AccessibleEffectSlider("Release", config.limiterReleaseMs, { onConfigChange(config.copy(limiterReleaseMs = it)) }, 15f..300f, 5f, "${config.limiterReleaseMs.roundToInt()} ms", "Limiter release", "slider_dsp_limit_release")
        }
        StudioDspEffectType.STEREO_DELAY -> {
            AccessibleEffectSlider("Delay Time", config.delayMs.toFloat(), { onConfigChange(config.copy(delayMs = it.toLong())) }, 50f..900f, 10f, "${config.delayMs} ms", "Delay milliseconds", "slider_dsp_delay_ms")
            AccessibleEffectSlider("Feedback", config.delayFeedback, { onConfigChange(config.copy(delayFeedback = it)) }, 0.05f..0.78f, 0.05f, "${(config.delayFeedback * 100).roundToInt()}%", "Delay feedback", "slider_dsp_delay_fb")
            AccessibleEffectSlider("Wet Mix", config.delayMix, { onConfigChange(config.copy(delayMix = it)) }, 0.05f..0.85f, 0.05f, "${(config.delayMix * 100).roundToInt()}%", "Delay mix", "slider_dsp_delay_mix")
        }
        StudioDspEffectType.CONVOLUTION_REVERB -> {
            AccessibleEffectSlider("Room Size (IR)", config.reverbRoomSize, { onConfigChange(config.copy(reverbRoomSize = it)) }, 0.2f..0.95f, 0.05f, "${(config.reverbRoomSize * 100).roundToInt()}%", "Room impulse size", "slider_dsp_rev_size")
            AccessibleEffectSlider("HF Damping", config.reverbDamping, { onConfigChange(config.copy(reverbDamping = it)) }, 0.05f..0.85f, 0.05f, "${(config.reverbDamping * 100).roundToInt()}%", "Damping", "slider_dsp_rev_damp")
            AccessibleEffectSlider("Wet Mix", config.reverbMix, { onConfigChange(config.copy(reverbMix = it)) }, 0.05f..0.80f, 0.05f, "${(config.reverbMix * 100).roundToInt()}%", "Reverb wet mix", "slider_dsp_rev_mix")
        }
        StudioDspEffectType.PITCH_CORRECTION -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PitchCorrectionScale.entries.forEach { scale ->
                    val sel = config.pitchScale == scale
                    FilterChip(
                        selected = sel,
                        onClick = { onConfigChange(config.copy(pitchScale = scale)) },
                        label = { Text(scale.label, fontSize = 12.sp) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            AccessibleEffectSlider("Correction Strength", config.pitchCorrectStrength, { onConfigChange(config.copy(pitchCorrectStrength = it)) }, 0.1f..1.0f, 0.05f, "${(config.pitchCorrectStrength * 100).roundToInt()}%", "Pitch correction amount", "slider_dsp_tune_strength")
        }
        StudioDspEffectType.PITCH_SHIFTER -> {
            AccessibleEffectSlider("Semitones", config.pitchShiftSemitones, { onConfigChange(config.copy(pitchShiftSemitones = it)) }, -12f..12f, 0.5f, "${if (config.pitchShiftSemitones >= 0) "+" else ""}${"%.1f".format(config.pitchShiftSemitones)} st", "Pitch shift semitones", "slider_dsp_pitch_st")
            AccessibleEffectSlider("Wet Mix", config.pitchShiftMix, { onConfigChange(config.copy(pitchShiftMix = it)) }, 0.1f..1.0f, 0.05f, "${(config.pitchShiftMix * 100).roundToInt()}%", "Pitch shift mix", "slider_dsp_pitch_mix")
        }
        StudioDspEffectType.DE_ESSER -> {
            AccessibleEffectSlider("Sibilance Freq", config.deEsserFreqHz, { onConfigChange(config.copy(deEsserFreqHz = it)) }, 4000f..9500f, 250f, "${config.deEsserFreqHz.roundToInt()} Hz", "De-esser center frequency", "slider_dsp_deess_freq")
            AccessibleEffectSlider("Threshold", config.deEsserThresholdDb, { onConfigChange(config.copy(deEsserThresholdDb = it)) }, -38f..-6f, 1f, "${config.deEsserThresholdDb.roundToInt()} dB", "De-esser threshold", "slider_dsp_deess_thresh")
            AccessibleEffectSlider("Max Attenuation", config.deEsserReductionDb, { onConfigChange(config.copy(deEsserReductionDb = it)) }, 2f..16f, 1f, "-${config.deEsserReductionDb.roundToInt()} dB", "De-esser reduction", "slider_dsp_deess_red")
        }
        StudioDspEffectType.MULTIBAND_EQ -> {
            val labels = listOf("40 Hz", "100 Hz", "250 Hz", "630 Hz", "1.6 kHz", "4 kHz", "8 kHz", "14 kHz")
            labels.forEachIndexed { idx, lbl ->
                val valDb = config.eq8BandsDb.getOrElse(idx) { 0f }
                AccessibleEffectSlider(
                    title = lbl,
                    value = valDb,
                    onValueChange = { next ->
                        val mutable = config.eq8BandsDb.toMutableList()
                        while (mutable.size < 8) mutable.add(0f)
                        mutable[idx] = next
                        onConfigChange(config.copy(eq8BandsDb = mutable))
                    },
                    valueRange = -12f..12f,
                    step = 0.5f,
                    displayValue = "${if (valDb >= 0) "+" else ""}${"%.1f".format(valDb)} dB",
                    spokenDescription = "$lbl band ${"%.1f".format(valDb)} decibels",
                    testTag = "slider_dsp_eq8_$idx"
                )
            }
        }
        StudioDspEffectType.DYNAMIC_EQ -> {
            AccessibleEffectSlider("Target Frequency", config.dynamicEqFreqHz, { onConfigChange(config.copy(dynamicEqFreqHz = it)) }, 200f..10000f, 100f, "${config.dynamicEqFreqHz.roundToInt()} Hz", "Dynamic EQ frequency", "slider_dsp_dyneq_freq")
            AccessibleEffectSlider("Threshold", config.dynamicEqThresholdDb, { onConfigChange(config.copy(dynamicEqThresholdDb = it)) }, -40f..-6f, 1f, "${config.dynamicEqThresholdDb.roundToInt()} dB", "Dynamic EQ threshold", "slider_dsp_dyneq_thresh")
            AccessibleEffectSlider("Dynamic Range", config.dynamicEqRangeDb, { onConfigChange(config.copy(dynamicEqRangeDb = it)) }, -10f..10f, 0.5f, "${"%.1f".format(config.dynamicEqRangeDb)} dB", "Dynamic EQ gain range", "slider_dsp_dyneq_range")
        }
        StudioDspEffectType.STEREO_IMAGER -> {
            AccessibleEffectSlider("Stereo Width", config.stereoWidth, { onConfigChange(config.copy(stereoWidth = it)) }, 0f..2.0f, 0.05f, "${(config.stereoWidth * 100).roundToInt()}%", "Stereo width percent", "slider_dsp_img_width")
            AccessibleEffectSlider("Bass Mono Cutoff", config.stereoLowMonoHz, { onConfigChange(config.copy(stereoLowMonoHz = it)) }, 60f..350f, 10f, "${config.stereoLowMonoHz.roundToInt()} Hz", "Bass mono focus frequency", "slider_dsp_img_mono")
        }
        StudioDspEffectType.ANALOG_SATURATION -> {
            AccessibleEffectSlider("Tape Drive", config.saturationDrive, { onConfigChange(config.copy(saturationDrive = it)) }, 1.0f..6.0f, 0.25f, "${"%.2f".format(config.saturationDrive)}x", "Saturation drive", "slider_dsp_sat_drive")
            AccessibleEffectSlider("Warmth Bias", config.saturationWarmth, { onConfigChange(config.copy(saturationWarmth = it)) }, 0f..1f, 0.05f, "${(config.saturationWarmth * 100).roundToInt()}%", "Warmth tone", "slider_dsp_sat_warmth")
            AccessibleEffectSlider("Wet Mix", config.saturationMix, { onConfigChange(config.copy(saturationMix = it)) }, 0.1f..1f, 0.05f, "${(config.saturationMix * 100).roundToInt()}%", "Saturation mix", "slider_dsp_sat_mix")
        }
        StudioDspEffectType.VOCAL_HARMONIZER -> {
            AccessibleEffectSlider("Voice 1 Interval", config.harmonyInterval1Semis, { onConfigChange(config.copy(harmonyInterval1Semis = it)) }, -12f..12f, 1f, "${if (config.harmonyInterval1Semis >= 0) "+" else ""}${config.harmonyInterval1Semis.roundToInt()} st", "Harmony voice 1", "slider_dsp_harm_1")
            AccessibleEffectSlider("Voice 2 Interval", config.harmonyInterval2Semis, { onConfigChange(config.copy(harmonyInterval2Semis = it)) }, -12f..12f, 1f, "${if (config.harmonyInterval2Semis >= 0) "+" else ""}${config.harmonyInterval2Semis.roundToInt()} st", "Harmony voice 2", "slider_dsp_harm_2")
            AccessibleEffectSlider("Harmony Blend", config.harmonyMix, { onConfigChange(config.copy(harmonyMix = it)) }, 0.1f..0.85f, 0.05f, "${(config.harmonyMix * 100).roundToInt()}%", "Harmony mix", "slider_dsp_harm_mix")
        }
        StudioDspEffectType.VOCAL_DOUBLER -> {
            AccessibleEffectSlider("Detune Spread", config.doublerDetuneCents, { onConfigChange(config.copy(doublerDetuneCents = it)) }, 4f..40f, 2f, "±${config.doublerDetuneCents.roundToInt()} cents", "Doubler detune", "slider_dsp_dbl_detune")
            AccessibleEffectSlider("Double Delay", config.doublerDelayMs, { onConfigChange(config.copy(doublerDelayMs = it)) }, 8f..40f, 1f, "${config.doublerDelayMs.roundToInt()} ms", "Doubler delay", "slider_dsp_dbl_delay")
            AccessibleEffectSlider("Double Mix", config.doublerMix, { onConfigChange(config.copy(doublerMix = it)) }, 0.1f..0.8f, 0.05f, "${(config.doublerMix * 100).roundToInt()}%", "Doubler mix", "slider_dsp_dbl_mix")
        }
        StudioDspEffectType.HARMONIC_EXCITER -> {
            AccessibleEffectSlider("Crossover Freq", config.exciterCrossoverHz, { onConfigChange(config.copy(exciterCrossoverHz = it)) }, 1800f..7500f, 200f, "${config.exciterCrossoverHz.roundToInt()} Hz", "Exciter crossover", "slider_dsp_exc_freq")
            AccessibleEffectSlider("Sparkle Mix", config.exciterMix, { onConfigChange(config.copy(exciterMix = it)) }, 0.05f..0.75f, 0.05f, "${(config.exciterMix * 100).roundToInt()}%", "Exciter mix", "slider_dsp_exc_mix")
        }
        StudioDspEffectType.TRANSIENT_SHAPER -> {
            AccessibleEffectSlider("Attack Punch", config.transientAttack, { onConfigChange(config.copy(transientAttack = it)) }, -0.9f..0.9f, 0.05f, "${(config.transientAttack * 100).roundToInt()}%", "Attack punch", "slider_dsp_trans_att")
            AccessibleEffectSlider("Sustain Tail", config.transientSustain, { onConfigChange(config.copy(transientSustain = it)) }, -0.9f..0.9f, 0.05f, "${(config.transientSustain * 100).roundToInt()}%", "Sustain tail", "slider_dsp_trans_sus")
        }
        StudioDspEffectType.MASTERING_MAXIMIZER -> {
            AccessibleEffectSlider("Loudness Push", config.maximizerPushDb, { onConfigChange(config.copy(maximizerPushDb = it)) }, 0f..12f, 0.5f, "+${"%.1f".format(config.maximizerPushDb)} dB", "Loudness push", "slider_dsp_max_push")
            AccessibleEffectSlider("True Ceiling", config.maximizerCeilingDb, { onConfigChange(config.copy(maximizerCeilingDb = it)) }, -3.0f..-0.1f, 0.1f, "${"%.1f".format(config.maximizerCeilingDb)} dBFS", "Maximizer ceiling", "slider_dsp_max_ceil")
        }
    }
}

private fun presetDspConfigFor(
    effect: StudioDspEffectType,
    base: StudioDspConfig,
    presetLabel: String
): StudioDspConfig {
    if (presetLabel == "Default") return StudioDspConfig()
    val scale = when (presetLabel) {
        "Subtle" -> 0.55f
        "Bold Boost" -> 1.45f
        else -> 1.0f // Studio Balanced
    }
    return when (effect) {
        StudioDspEffectType.PARAMETRIC_EQ -> base.copy(
            paramLowShelfDb = (2.0f * scale).coerceIn(-12f, 12f),
            paramLowMidDb = (-1.5f * scale).coerceIn(-12f, 12f),
            paramHighMidDb = (2.5f * scale).coerceIn(-12f, 12f),
            paramHighShelfDb = (3.0f * scale).coerceIn(-12f, 12f)
        )
        StudioDspEffectType.COMPRESSOR -> base.copy(
            compThresholdDb = when (presetLabel) {
                "Subtle" -> -14f
                "Bold Boost" -> -24f
                else -> -18f
            },
            compRatio = (3.2f * scale).coerceIn(1.5f, 12f),
            compMakeupDb = (3.0f * scale).coerceIn(0f, 14f)
        )
        StudioDspEffectType.NOISE_GATE -> base.copy(
            gateThresholdDb = when (presetLabel) {
                "Subtle" -> -48f
                "Bold Boost" -> -30f
                else -> -38f
            },
            gateRangeDb = (-36f * scale).coerceIn(-60f, -6f)
        )
        StudioDspEffectType.SPECTRAL_DENOISE -> base.copy(
            spectralThresholdDb = when (presetLabel) {
                "Subtle" -> -36f
                "Bold Boost" -> -22f
                else -> -28f
            },
            spectralReductionDb = (12f * scale).coerceIn(2f, 28f)
        )
        StudioDspEffectType.MULTIBAND_COMPRESSOR -> base.copy(
            mbLowCompDb = when (presetLabel) { "Subtle" -> -14f; "Bold Boost" -> -24f; else -> -18f },
            mbMidCompDb = when (presetLabel) { "Subtle" -> -12f; "Bold Boost" -> -22f; else -> -16f },
            mbHighCompDb = when (presetLabel) { "Subtle" -> -14f; "Bold Boost" -> -24f; else -> -18f },
            mbRatio = (3.0f * scale).coerceIn(1.5f, 10f)
        )
        StudioDspEffectType.MASTERING_LIMITER -> base.copy(
            limiterCeilingDb = when (presetLabel) { "Subtle" -> -1.5f; "Bold Boost" -> -0.3f; else -> -0.8f },
            limiterReleaseMs = when (presetLabel) { "Subtle" -> 140f; "Bold Boost" -> 50f; else -> 85f }
        )
        StudioDspEffectType.STEREO_DELAY -> base.copy(
            delayMs = when (presetLabel) { "Subtle" -> 180L; "Bold Boost" -> 360L; else -> 260L },
            delayFeedback = (0.30f * scale).coerceIn(0.05f, 0.78f),
            delayMix = (0.28f * scale).coerceIn(0.05f, 0.85f)
        )
        StudioDspEffectType.CONVOLUTION_REVERB -> base.copy(
            reverbRoomSize = (0.50f * scale).coerceIn(0.2f, 0.95f),
            reverbDamping = 0.35f,
            reverbMix = (0.28f * scale).coerceIn(0.05f, 0.80f)
        )
        StudioDspEffectType.PITCH_CORRECTION -> base.copy(
            pitchCorrectStrength = (0.55f * scale).coerceIn(0.1f, 1.0f)
        )
        StudioDspEffectType.PITCH_SHIFTER -> base.copy(
            pitchShiftSemitones = when (presetLabel) { "Subtle" -> 1f; "Bold Boost" -> 5f; else -> 2f },
            pitchShiftMix = (0.65f * scale).coerceIn(0.1f, 1.0f)
        )
        StudioDspEffectType.DE_ESSER -> base.copy(
            deEsserFreqHz = 6200f,
            deEsserThresholdDb = when (presetLabel) { "Subtle" -> -20f; "Bold Boost" -> -28f; else -> -24f },
            deEsserReductionDb = (6f * scale).coerceIn(2f, 16f)
        )
        StudioDspEffectType.MULTIBAND_EQ -> base.copy(
            eq8BandsDb = listOf(2f, 1.5f, 0f, -1f, 1.5f, 2.5f, 2f, 1.5f).map { (it * scale).coerceIn(-12f, 12f) }
        )
        StudioDspEffectType.DYNAMIC_EQ -> base.copy(
            dynamicEqFreqHz = 2800f,
            dynamicEqThresholdDb = when (presetLabel) { "Subtle" -> -18f; "Bold Boost" -> -28f; else -> -22f },
            dynamicEqRangeDb = (-4.0f * scale).coerceIn(-10f, 10f)
        )
        StudioDspEffectType.STEREO_IMAGER -> base.copy(
            stereoWidth = (1.15f * scale).coerceIn(0f, 2.0f),
            stereoLowMonoHz = 120f
        )
        StudioDspEffectType.ANALOG_SATURATION -> base.copy(
            saturationDrive = (2.2f * scale).coerceIn(1.0f, 6.0f),
            saturationWarmth = (0.45f * scale).coerceIn(0f, 1f),
            saturationMix = (0.40f * scale).coerceIn(0.1f, 1f)
        )
        StudioDspEffectType.VOCAL_HARMONIZER -> base.copy(
            harmonyInterval1Semis = 4f,
            harmonyInterval2Semis = 7f,
            harmonyMix = (0.35f * scale).coerceIn(0.1f, 0.85f)
        )
        StudioDspEffectType.VOCAL_DOUBLER -> base.copy(
            doublerDetuneCents = (14f * scale).coerceIn(4f, 40f),
            doublerDelayMs = 18f,
            doublerMix = (0.35f * scale).coerceIn(0.1f, 0.8f)
        )
        StudioDspEffectType.HARMONIC_EXCITER -> base.copy(
            exciterCrossoverHz = 3600f,
            exciterMix = (0.30f * scale).coerceIn(0.05f, 0.75f)
        )
        StudioDspEffectType.TRANSIENT_SHAPER -> base.copy(
            transientAttack = (0.30f * scale).coerceIn(-0.9f, 0.9f),
            transientSustain = (0.15f * scale).coerceIn(-0.9f, 0.9f)
        )
        StudioDspEffectType.MASTERING_MAXIMIZER -> base.copy(
            maximizerPushDb = (4.0f * scale).coerceIn(0f, 12f),
            maximizerCeilingDb = when (presetLabel) { "Subtle" -> -1.0f; "Bold Boost" -> -0.2f; else -> -0.5f }
        )
    }
}
