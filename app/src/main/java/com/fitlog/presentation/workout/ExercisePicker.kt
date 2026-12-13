package com.fitlog.presentation.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitlog.data.local.entity.ExerciseEntity
import com.fitlog.domain.model.BodyParts
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.ChipRow

/**
 * 动作选择器：搜索 + 按身体部位过滤，选中即回调。
 * 训练页和计划编辑页共用，避免两套选择逻辑。
 */
@Composable
fun ExercisePickerDialog(
    onDismiss: () -> Unit,
    onPick: (ExerciseEntity) -> Unit
) {
    val container = appContainer()
    var query by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    val flow = remember(query, body) { container.exercises.search(query, body) }
    val results by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val total by remember { container.exercises.observeTotal() }
        .collectAsStateWithLifecycle(initialValue = 0)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "选择动作",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索动作名称（中/英文）") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                val chips = remember {
                    listOf("" to "全部") + BodyParts.all.map { it to BodyParts.label(it) }
                }
                ChipRow(options = chips, selected = body, onSelect = { body = it })

                Text(
                    if (query.isBlank() && body.isBlank()) {
                        "共 $total 个动作，当前显示 ${results.size} 个（输入关键字搜索全部）"
                    } else {
                        "找到 ${results.size} 个动作（共 $total 个）"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(results, key = { it.id }) { exercise ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPick(exercise)
                                    onDismiss()
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOf(
                                    BodyParts.label(exercise.bodyPart),
                                    exercise.equipment,
                                    exercise.category
                                ).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
