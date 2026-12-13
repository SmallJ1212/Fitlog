package com.fitlog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 重量/次数输入：两侧加减 + 中间可编辑。
 * 加号一次 +[step]，重量步长 2.5kg、次数步长 1，符合健身房单手操作习惯。
 */
@Composable
fun NumberStepper(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    step: Double = 1.0,
    decimals: Boolean = false,
    placeholder: String = ""
) {
    fun adjust(delta: Double) {
        val current = value.trim().toDoubleOrNull() ?: 0.0
        val next = (current + delta).coerceAtLeast(0.0)
        val text = if (decimals) {
            val rounded = (next * 10).roundToInt() / 10.0
            if (rounded == rounded.toInt().toDouble()) rounded.toInt().toString() else rounded.toString()
        } else {
            next.roundToInt().toString()
        }
        onValueChange(text)
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        FilledTonalIconButton(onClick = { adjust(-step) }) { Text("−") }
        OutlinedTextField(
            value = value,
            onValueChange = { input ->
                onValueChange(
                    input.filter { it.isDigit() || (decimals && it == '.') }.take(6)
                )
            },
            singleLine = true,
            placeholder = { if (placeholder.isNotEmpty()) Text(placeholder, style = MaterialTheme.typography.bodySmall) },
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number),
            modifier = Modifier
                .width(86.dp)
                .padding(horizontal = 4.dp)
        )
        FilledTonalIconButton(onClick = { adjust(step) }) { Text("+") }
    }
}

@Composable
fun SectionHeader(title: String, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        action?.invoke()
    }
}

@Composable
fun EmptyHint(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String = "删除",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/** 横向滚动的筛选 chips（部位、有氧类型等）。 */
@Composable
fun ChipRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label) ->
            FilterChip(
                selected = selected == key,
                onClick = { onSelect(key) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * 训练页专用紧凑步进器：一行放得下「重量 + 次数」两组输入。
 * 点数字直接弹数字键盘精确输入，点两侧 −/+ 快速微调，兼顾单手与少步骤。
 */
@Composable
fun CompactStepper(
    value: String,
    onValueChange: (String) -> Unit,
    step: Double,
    decimals: Boolean = false,
    onRequestEdit: () -> Unit
) {
    fun adjust(delta: Double) {
        val current = value.trim().toDoubleOrNull() ?: 0.0
        val next = (current + delta).coerceAtLeast(0.0)
        val text = if (decimals) {
            val rounded = (next * 10).roundToInt() / 10.0
            if (rounded == rounded.toInt().toDouble()) rounded.toInt().toString() else rounded.toString()
        } else {
            next.roundToInt().toString()
        }
        onValueChange(text)
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("−") { adjust(-step) }
        Text(
            text = value.ifBlank { "–" },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .width(46.dp)
                .clickable { onRequestEdit() }
                .padding(vertical = 6.dp)
        )
        StepButton("+") { adjust(step) }
    }
}

@Composable
private fun StepButton(symbol: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, style = MaterialTheme.typography.titleMedium)
    }
}

/** 数字精确输入弹窗（重量/次数/时长共用）。 */
@Composable
fun NumberInputDialog(
    title: String,
    initial: String,
    decimals: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    text = input.filter { it.isDigit() || (decimals && it == '.') }.take(7)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number)
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(text.trim())
                onDismiss()
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
