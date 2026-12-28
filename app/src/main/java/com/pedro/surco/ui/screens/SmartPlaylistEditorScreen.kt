package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.SmartField
import com.pedro.surco.data.SmartOp
import com.pedro.surco.data.SmartPlaylist
import com.pedro.surco.data.SmartPlaylists
import com.pedro.surco.data.SmartRule
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

@Composable
private fun <T> DropPicker(
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Surface2)
                .border(1.dp, Outline, RoundedCornerShape(12.dp))
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label(selected),
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Desplegar", tint = TextSecondary)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = Surface3,
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label(option),
                            color = if (option == selected) Copper else TextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun SmartFieldInput(
    value: String,
    onChange: (String) -> Unit,
    numeric: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it) },
        singleLine = true,
        placeholder = { Text(if (numeric) "Número" else "Texto", color = TextMuted) },
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Copper,
            unfocusedBorderColor = Outline,
            cursorColor = Copper,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = Surface2,
            unfocusedContainerColor = Surface2,
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    )
}

@Composable
fun SmartPlaylistEditorScreen(
    existing: SmartPlaylist?,
    onSave: (name: String, matchAll: Boolean, rules: List<SmartRule>, limit: Int) -> Unit,
    onBack: () -> Unit,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var matchAll by remember(existing?.id) { mutableStateOf(existing?.matchAll ?: true) }
    var rules by remember(existing?.id) { mutableStateOf(existing?.rules?.takeIf { it.isNotEmpty() } ?: listOf(SmartPlaylists.defaultRule())) }
    var limitText by remember(existing?.id) { mutableStateOf((existing?.limit ?: 0).takeIf { it > 0 }?.toString().orEmpty()) }

    val canSave = name.trim().isNotEmpty() && rules.isNotEmpty()

    Column(Modifier.fillMaxSize().imePadding()) {
        SurcoTopBar(
            title = if (existing == null) "Nueva lista inteligente" else "Editar lista inteligente",
            subtitle = "Se actualiza sola según tus reglas",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it },
                label = { Text("Nombre", color = TextSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Copper,
                    unfocusedBorderColor = Outline,
                    cursorColor = Copper,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Overline("Coincidencia")
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SurcoChip("Cumple todas las reglas", selected = matchAll, onClick = { matchAll = true }, modifier = Modifier.weight(1f))
                SurcoChip("Cumple alguna regla", selected = !matchAll, onClick = { matchAll = false }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Overline("Reglas", modifier = Modifier.weight(1f))
                Text(
                    text = "${rules.size} ${if (rules.size == 1) "regla" else "reglas"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                )
            }
            Spacer(Modifier.height(8.dp))
            rules.forEachIndexed { index, rule ->
                SmartRuleCard(
                    index = index,
                    rule = rule,
                    onChange = { updated ->
                        rules = rules.toMutableList().also { it[index] = updated }
                    },
                    onRemove = {
                        rules = rules.filterIndexed { i, _ -> i != index }
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
            if (rules.size < 10) {
                PillButton(
                    text = "Añadir regla",
                    onClick = { rules = rules + SmartPlaylists.defaultRule() },
                    icon = Icons.Rounded.Add,
                    style = com.pedro.surco.ui.components.PillStyle.Tonal,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = "Has llegado al máximo de 10 reglas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
            Spacer(Modifier.height(18.dp))
            Overline("Límite de pistas")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = limitText,
                onValueChange = { input -> limitText = input.filter { it.isDigit() }.take(4) },
                singleLine = true,
                placeholder = { Text("0 o vacío = sin límite", color = TextMuted) },
                supportingText = {
                    Text(
                        text = "Si indicas un número, la lista mostrará como mucho esas pistas (las primeras de la biblioteca que cumplan las reglas).",
                        color = TextMuted,
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Copper,
                    unfocusedBorderColor = Outline,
                    cursorColor = Copper,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            PillButton(
                text = if (existing == null) "Crear lista inteligente" else "Guardar cambios",
                onClick = {
                    val limit = limitText.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    onSave(name, matchAll, rules, limit)
                },
                enabled = canSave,
                icon = Icons.Rounded.Save,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!canSave) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Escribe un nombre y añade al menos una regla para guardar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun SmartRuleCard(
    index: Int,
    rule: SmartRule,
    onChange: (SmartRule) -> Unit,
    onRemove: () -> Unit,
) {
    val field = rule.field
    val operators = remember(field) { SmartPlaylists.operatorsFor(field) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Surface1)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Regla ${index + 1}",
                style = MaterialTheme.typography.labelLarge,
                color = Copper,
                modifier = Modifier.weight(1f),
            )
            SurcoIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Quitar regla",
                onClick = onRemove,
                tint = TextSecondary,
                size = 34.dp,
                iconSize = 18.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropPicker(
                selected = field,
                options = SmartField.entries,
                label = { it.label },
                onSelect = { newField ->
                    if (newField != field) onChange(SmartPlaylists.defaultRule(newField))
                },
                modifier = Modifier.weight(1.1f),
            )
            DropPicker(
                selected = rule.op.takeIf { it in operators } ?: operators.first(),
                options = operators,
                label = { it.label },
                onSelect = { newOp -> onChange(rule.copy(op = newOp)) },
                modifier = Modifier.weight(0.9f),
            )
        }
        Spacer(Modifier.height(8.dp))
        when {
            field.boolean -> {
                val yes = rule.value.trim().lowercase() in setOf("true", "1", "sí", "si", "yes")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SurcoChip("Sí", selected = yes, onClick = { onChange(rule.copy(value = "true")) }, modifier = Modifier.weight(1f))
                    SurcoChip("No", selected = !yes, onClick = { onChange(rule.copy(value = "false")) }, modifier = Modifier.weight(1f))
                }
            }
            else -> SmartFieldInput(
                value = rule.value,
                onChange = { onChange(rule.copy(value = it)) },
                numeric = field.numeric,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = SmartPlaylists.describe(rule).ifBlank { "Completa la regla" },
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
