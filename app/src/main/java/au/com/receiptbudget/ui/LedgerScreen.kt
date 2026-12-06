package au.com.receiptbudget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import au.com.receiptbudget.ReceiptViewModel
import au.com.receiptbudget.data.Receipt
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(vm: ReceiptViewModel, navController: NavController) {
    val receipts by vm.receipts.collectAsState()
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    var startDay by remember { mutableStateOf<Long?>(null) }
    var endDay by remember { mutableStateOf<Long?>(null) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var photoPath by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Receipt?>(null) }
    var confirmClearRange by remember { mutableStateOf(false) }

    val dayFormatter = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    // 所选日期范围（用于一键清空，端点对齐到整天）
    val clearStart: Long? = startDay?.let { dayStart(it) }
    val clearEnd: Long? = endDay?.let { dayEnd(it) }
    val clearCount = receipts.count { r ->
        (clearStart == null || r.date >= clearStart) &&
            (clearEnd == null || r.date <= clearEnd)
    }
    val clearRangeLabel = when {
        startDay != null && endDay != null ->
            "${dayFormatter.format(Date(clearStart!!))} 至 ${dayFormatter.format(Date(clearEnd!!))}"
        startDay != null -> dayFormatter.format(Date(clearStart!!))
        endDay != null -> dayFormatter.format(Date(clearEnd!!))
        else -> "全部日期"
    }

    val categories = listOf("All") + receipts.map { it.category }.distinct().sorted()
    val filtered = receipts.filter { r ->
        val inCategory = selectedCategory == "All" || r.category == selectedCategory
        val inDate = (startDay == null || r.date >= startDay!!) &&
            (endDay == null || r.date <= dayEnd(endDay!!))
        val inQuery = query.isBlank() ||
            r.merchant.contains(query, ignoreCase = true) ||
            r.note.contains(query, ignoreCase = true) ||
            r.receiptNumber.contains(query, ignoreCase = true)
        inCategory && inDate && inQuery
    }

    if (pickingStart || pickingEnd) {
        val isStart = pickingStart
        val state = rememberDatePickerState(
            initialSelectedDateMillis = if (isStart) startDay else endDay
        )
        DatePickerDialog(
            onDismissRequest = { pickingStart = false; pickingEnd = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.selectedDateMillis?.let { dayStart(it) }
                    if (isStart) startDay = picked else endDay = picked
                    pickingStart = false
                    pickingEnd = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = false; pickingEnd = false }) { Text("取消") }
            }
        ) { DatePicker(state = state) }
    }

    if (confirmClearRange) {
        AlertDialog(
            onDismissRequest = { confirmClearRange = false },
            title = { Text("清空所选日期数据") },
            text = { Text("确定要删除 [$clearRangeLabel] 的全部 $clearCount 条账目吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        vm.deleteReceiptsInRange(
                            start = clearStart ?: 0L,
                            end = clearEnd ?: Long.MAX_VALUE
                        )
                        confirmClearRange = false
                        startDay = null
                        endDay = null
                    }
                }) { Text("确认清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClearRange = false }) { Text("取消") } }
        )
    }

    pendingDelete?.let { receipt ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除账目") },
            text = { Text("确定删除「${receipt.merchant.ifBlank { "未填写商家" }}」这条记录吗？删除后不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { vm.deleteReceipt(receipt) }
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }

    if (photoPath != null) {
        ReceiptPhotoViewer(photoPath) { photoPath = null }
    }

    MainScaffold(navController, "账目") { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索商家、备注") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                OutlinedButton(onClick = { pickingStart = true }, modifier = Modifier.weight(1f)) {
                    Text(startDay?.let { dayFormatter.format(Date(it)) } ?: "开始日期")
                }
                OutlinedButton(onClick = { pickingEnd = true }, modifier = Modifier.weight(1f)) {
                    Text(endDay?.let { dayFormatter.format(Date(it)) } ?: "结束日期")
                }
            }
            if (startDay != null || endDay != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    TextButton(onClick = { startDay = null; endDay = null }) {
                        Text("清除日期筛选")
                    }
                    TextButton(onClick = { confirmClearRange = true }) {
                        Text("清空所选日期数据（$clearCount 条）")
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                items(categories) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category) }
                    )
                }
            }

            Text(
                "共 ${filtered.size} 条匹配的账目",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (filtered.isEmpty()) {
                Text("没有符合条件的账目", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered, key = { it.id }) { receipt ->
                        ReceiptRow(
                            receipt = receipt,
                            onClick = { navController.navigate("review/${receipt.id}") },
                            onDelete = { pendingDelete = receipt },
                            onOpenPhoto = receipt.imagePath?.let { path -> { photoPath = path } }
                        )
                    }
                }
            }
        }
    }
}

/** 取某天 00:00:00.000 的时间戳。 */
private fun dayStart(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** 取某天 23:59:59.999 的时间戳。 */
private fun dayEnd(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReceiptRow(
    receipt: Receipt,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    showPhoto: Boolean = true,
    onOpenPhoto: (() -> Unit)? = null
) {
    val dateLabel = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(receipt.date))
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showPhoto && receipt.imagePath != null) {
                ReceiptThumbnail(
                    receipt.imagePath,
                    modifier = Modifier.clickable(enabled = onOpenPhoto != null) { onOpenPhoto?.invoke() }
                )
                Spacer(Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(receipt.merchant.ifBlank { "未填写商家" }, style = MaterialTheme.typography.titleMedium)
                Text(
                    "$dateLabel · ${receipt.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("$${String.format(Locale.US, "%.2f", receipt.total)}", style = MaterialTheme.typography.titleMedium)
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "删除")
                }
            }
        }
    }
}
