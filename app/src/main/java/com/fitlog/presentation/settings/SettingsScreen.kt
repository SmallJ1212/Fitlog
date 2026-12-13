package com.fitlog.presentation.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitlog.AppContainer
import com.fitlog.data.prefs.AppSettings
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.ChipRow
import com.fitlog.ui.components.NumberStepper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val container: AppContainer,
    private val context: Context
) : androidx.lifecycle.ViewModel() {

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init {
        viewModelScope.launch {
            container.settings.settings.collect { _settings.value = it }
        }
    }

    fun setTheme(mode: String) = viewModelScope.launch { container.settings.setThemeMode(mode) }

    fun setPlate(kg: Double) = viewModelScope.launch {
        container.settings.setPlateKg(kg.coerceIn(0.5, 30.0))
    }

    fun setRest(seconds: Int) = viewModelScope.launch { container.settings.setRestSeconds(seconds) }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            runCatching {
                val json = container.exporter.exportJson()
                val stream = context.contentResolver.openOutputStream(uri) ?: error("无法写入文件")
                stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                _message.value = "已导出备份文件，换设备时在新手机上用「导入」选择它即可"
            }.onFailure {
                _message.value = "导出失败：${it.message}"
            }
            _busy.value = false
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            runCatching {
                val text = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: error("无法读取文件")
                container.importer.importJson(text, container.settings.settings.first().plateKg)
            }.onSuccess { result ->
                _message.value = buildString {
                    append("导入完成：计划 ")
                    append(result.plans)
                    append(" 个，训练 ")
                    append(result.sessions)
                    append(" 次（")
                    append(result.sets)
                    append(" 组），有氧 ")
                    append(result.cardio)
                    append(" 条")
                    if (result.customExercises > 0) append("，新建自定义动作 ${result.customExercises} 个")
                }
            }.onFailure {
                _message.value = "导入失败：${it.message}"
            }
            _busy.value = false
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val container = appContainer()
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel(factory = VmFactory { SettingsViewModel(container, context) })
    val settings by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.exportTo(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.importFrom(uri) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
            Text("设置", style = MaterialTheme.typography.titleLarge)
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                Text(
                    "主题",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(6.dp))
                ChipRow(
                    options = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"),
                    selected = settings.themeMode,
                    onSelect = { vm.setTheme(it) }
                )
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "配重块重量",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "插销式器械一个配重块折算多少 kg。商用器械主流是 5 kg/片，"
                        + "进口或家用器械常见 10 lb（约 4.5 kg）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("每块 kg", modifier = Modifier.weight(1f))
                    NumberStepper(
                        value = if (settings.plateKg == settings.plateKg.toInt().toDouble()) {
                            settings.plateKg.toInt().toString()
                        } else {
                            settings.plateKg.toString()
                        },
                        onValueChange = { text -> text.toDoubleOrNull()?.let { vm.setPlate(it) } },
                        step = 0.5,
                        decimals = true
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                Text(
                    "默认组间休息",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(6.dp))
                ChipRow(
                    options = listOf("60" to "60 秒", "90" to "90 秒", "120" to "120 秒", "180" to "3 分钟"),
                    selected = settings.restSeconds.toString(),
                    onSelect = { vm.setRest(it.toIntOrNull() ?: 90) }
                )
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "数据与备份",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "数据只存在这台手机上。换手机时先「导出备份」，再在新手机上「导入备份」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            exportLauncher.launch("fitlog-backup-${java.time.LocalDate.now()}.json")
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) { Text(if (busy) "处理中…" else "导出备份") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) { Text("导入备份") }
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "关于 FitLog",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text("版本 0.6.0（本地离线版）", style = MaterialTheme.typography.bodySmall)
                Text(
                    "数据模型与训练统计口径借鉴 openGym（AGPL-3.0）；动作文本来自 openGym 动作库，"
                        + "其中部分动作文本来自 ExerciseDB（MIT）。不含 openGym 的动作图片/动画。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (container.aiCoach.available) "AI 教练：已接入" else "AI 教练：预留接口（未接入）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    message?.let {
        AlertDialog(
            onDismissRequest = { vm.clearMessage() },
            title = { Text("提示") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { vm.clearMessage() }) { Text("好") } }
        )
    }
}
