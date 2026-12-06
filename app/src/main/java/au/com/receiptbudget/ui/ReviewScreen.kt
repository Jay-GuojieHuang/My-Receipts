package au.com.receiptbudget.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import au.com.receiptbudget.ReceiptViewModel
import au.com.receiptbudget.data.Receipt
import au.com.receiptbudget.data.ReceiptItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReviewScreen(vm: ReceiptViewModel, navController: NavController, recordId: Long) {
    val draft by vm.draft.collectAsState()
    val isScanning by vm.isScanning.collectAsState()
    val scope = rememberCoroutineScope()

    var merchant by remember { mutableStateOf("") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var totalText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Groceries") }
    var note by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<ReceiptItem>>(emptyList()) }
    var imagePath by remember { mutableStateOf<String?>(null) }

    var showPhotoViewer by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    // 聚焦输入框时自动滚入可视区，解决软键盘遮挡光标的问题。
    val merchantRequester = remember { BringIntoViewRequester() }
    val totalRequester = remember { BringIntoViewRequester() }
    val noteRequester = remember { BringIntoViewRequester() }

    val categories = listOf(
        "Groceries", "Dining", "Transport", "Shopping", "Utilities",
        "Health", "Entertainment", "Other"
    )
    val dateLabel = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(dateMillis))

    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                if (recordId == 0L) {
                    vm.attachPhotoToDraft(uri)
                } else {
                    imagePath = vm.persistImage(uri)
                }
            }.onFailure { saveError = "照片保存失败：${it.message ?: "未知错误"}" }
        }
    }

    LaunchedEffect(recordId, draft) {
        if (recordId != 0L) {
            vm.findReceipt(recordId)?.let { r ->
                merchant = r.merchant
                dateMillis = r.date
                totalText = String.format(Locale.US, "%.2f", r.total)
                category = r.category
                note = r.note
                number = r.receiptNumber
                items = r.items
                imagePath = r.imagePath
            }
        } else if (draft != null) {
            val d = draft!!
            merchant = d.merchant
            dateMillis = d.date
            totalText = if (d.total > 0) String.format(Locale.US, "%.2f", d.total) else ""
            // 备注默认为空；识别出的明细仍保存在数据层，供备份/导出使用。
            note = ""
            number = d.receiptNumber
            items = d.items
            imagePath = d.imagePath
        }
    }

    // 新建/手动录入时附加的照片先落在草稿里，这里同步到界面。
    LaunchedEffect(draft?.imagePath) {
        if (recordId == 0L) draft?.imagePath?.let { imagePath = it }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked ->
                        // 保留原有时间部分，只替换日期。
                        val old = Calendar.getInstance().apply { timeInMillis = dateMillis }
                        val newDate = Calendar.getInstance().apply { timeInMillis = picked }
                        old.set(
                            newDate.get(java.util.Calendar.YEAR),
                            newDate.get(java.util.Calendar.MONTH),
                            newDate.get(java.util.Calendar.DAY_OF_MONTH)
                        )
                        dateMillis = old.timeInMillis
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } }
        ) { DatePicker(state = state) }
    }

    if (showPhotoViewer) {
        ReceiptPhotoViewer(imagePath) { showPhotoViewer = false }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(if (recordId == 0L) "确认识别结果" else "编辑账目") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        // 保存按钮固定在底部：键盘弹出时仍可见可点。
        bottomBar = {
            Surface(tonalElevation = 2.dp) {
                Button(
                    onClick = {
                        val amount = totalText.toDoubleOrNull()
                        if (amount == null || amount <= 0.0) {
                            saveError = "请填写有效的总价金额（必须大于 0）"
                            return@Button
                        }
                        saveError = null
                        val receipt = Receipt(
                            id = recordId,
                            merchant = merchant,
                            date = dateMillis,
                            total = amount,
                            category = category,
                            note = note,
                            receiptNumber = number,
                            items = items,
                            imagePath = imagePath
                        )
                        scope.launch {
                            vm.saveReceipt(receipt)
                            vm.clearDraft()
                            navController.navigate("home") {
                                popUpTo("home") { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 56.dp)
                ) { Text("保存") }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isScanning) {
                Text("正在识别小票…", style = MaterialTheme.typography.bodyMedium)
            }

            // 总价重点校验：来源、置信度、冲突提示一并展示。
            if (recordId == 0L && draft != null) {
                val d = draft!!
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("总价识别校验", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "AUD ${String.format(Locale.US, "%.2f", d.total)}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (d.totalConfidence == "高") MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                        Text("来源：${d.totalSource.ifBlank { "未识别" }}", style = MaterialTheme.typography.bodySmall)
                        Text("置信度：${d.totalConfidence.ifBlank { "无" }}", style = MaterialTheme.typography.bodySmall)
                        d.warnings.filter {
                            it.contains("合计") || it.contains("金额") || it.contains("TOTAL")
                        }.forEach { warning ->
                            Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            "总价是最重要字段，请对照小票核对后再保存。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 小票照片：有则预览并可放大，随时可添加/更换，保存后关联到记录。
            Text("小票照片", style = MaterialTheme.typography.titleMedium)
            if (imagePath != null) {
                ReceiptPhotoPreview(imagePath, onOpen = { showPhotoViewer = true })
                TextButton(onClick = { showPhotoViewer = true }) { Text("查看大图") }
            }
            OutlinedButton(
                onClick = {
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (imagePath == null) "添加小票照片" else "更换照片") }
            if (imagePath != null) {
                TextButton(onClick = { imagePath = null }) { Text("移除照片") }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("商家名称") },
                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(merchantRequester, scope),
                singleLine = true
            )

            Box {
                OutlinedTextField(
                    value = category,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("发票/收据归类") },
                    trailingIcon = {
                        IconButton(onClick = { expanded = true }) {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().clickable { expanded = true }
                )
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    categories.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = { category = option; expanded = false }
                        )
                    }
                }
            }

            OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text("日期时间：$dateLabel")
            }

            OutlinedTextField(
                value = totalText,
                onValueChange = { totalText = it },
                label = { Text("总价（AUD）") },
                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(totalRequester, scope),
                singleLine = true
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("备注") },
                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(noteRequester, scope),
                minLines = 4
            )

            saveError?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            draft?.warnings?.forEach { warning ->
                Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** 聚焦时延迟滚入可视区，避免键盘弹出瞬间位置尚未稳定。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.bringIntoViewOnFocus(
    requester: BringIntoViewRequester,
    scope: CoroutineScope
): Modifier = this
    .bringIntoViewRequester(requester)
    .onFocusEvent { state ->
        if (state.isFocused) {
            scope.launch {
                delay(150)
                requester.bringIntoView()
            }
        }
    }
