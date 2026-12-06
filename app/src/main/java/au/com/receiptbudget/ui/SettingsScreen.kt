package au.com.receiptbudget.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import au.com.receiptbudget.ReceiptViewModel
import au.com.receiptbudget.data.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(vm: ReceiptViewModel, navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    val currentTheme by vm.themeMode.collectAsState()

    val cameraGranted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = vm.backupManager.exportJson()
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray())
                }
                status = "JSON 备份已导出"
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = vm.backupManager.exportCsv()
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray())
                }
                status = "CSV 已导出"
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() }
                if (content != null) {
                    vm.backupManager.importJson(content).fold(
                        onSuccess = { status = "已导入 $it 条记录" },
                        onFailure = { status = "导入失败：${it.message}" }
                    )
                }
            }
        }
    }

    MainScaffold(navController, "设置") { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("主题设置", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = currentTheme == mode,
                        onClick = { vm.setThemeMode(mode) },
                        label = { Text(
                            when (mode) {
                                ThemeMode.LIGHT -> "白色"
                                ThemeMode.DARK -> "暗黑色"
                                ThemeMode.AUTO -> "自动跟随系统"
                            }
                        ) }
                    )
                }
            }

            Text("数据备份与导出", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { exportJsonLauncher.launch("receipt-backup.json") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text("导出 JSON 备份") }

            OutlinedButton(
                onClick = { exportCsvLauncher.launch("receipts.csv") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text("导出 CSV") }

            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text("导入 JSON 备份") }

            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodyMedium)
            }

            Text("权限状态", style = MaterialTheme.typography.titleMedium)
            Text("相机：${if (cameraGranted) "已授权" else "未授权（拍照不可用）"}")
            Text("相册：使用系统 Photo Picker，无需存储权限")

            Text(
                "隐私说明：识别在本机完成，图片不上传；账目数据仅保存在本机数据库。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
