package au.com.receiptbudget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import au.com.receiptbudget.ReceiptViewModel
import au.com.receiptbudget.data.Receipt
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TreeMap

/** 当月小票记录，按日分组展示，可切换月份。 */
@Composable
fun MonthDetailScreen(vm: ReceiptViewModel, navController: NavController) {
    val receipts by vm.receipts.collectAsState()
    var monthOffset by remember { mutableStateOf(0) }
    var clearDay by remember { mutableStateOf<Long?>(null) }
    var pendingDelete by remember { mutableStateOf<Receipt?>(null) }
    var photoPath by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val cal = Calendar.getInstance().apply { add(Calendar.MONTH, monthOffset) }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1

    val start = (cal.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val end = (cal.clone() as Calendar).apply {
        add(Calendar.MONTH, 1)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val monthly = receipts.filter { it.date >= start && it.date < end }
    val total = monthly.sumOf { it.total }

    val dayFormat = SimpleDateFormat("dd/MM/yyyy EEEE", Locale.getDefault())
    val byDay = TreeMap<Long, MutableList<Receipt>>(compareByDescending { it })
    monthly.forEach { r ->
        val key = dayStart(r.date)
        byDay.getOrPut(key) { mutableListOf() }.add(r)
    }

    if (clearDay != null) {
        val day = clearDay!!
        AlertDialog(
            onDismissRequest = { clearDay = null },
            title = { Text("清空当日数据") },
            text = { Text("确定要删除 ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(day))} 的全部账目吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        vm.deleteReceiptsOfDay(day)
                        clearDay = null
                    }
                }) { Text("确认清空") }
            },
            dismissButton = { TextButton(onClick = { clearDay = null }) { Text("取消") } }
        )
    }

    pendingDelete?.let { receipt ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除账目") },
            text = { Text("确定删除「${receipt.merchant.ifBlank { "未填写商家" }}」这条记录吗？") },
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

    MainScaffold(navController, "$year 年 $month 月 · 小票记录") { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { monthOffset -= 1 }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "上个月")
                }
                Text("$year 年 $month 月", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { monthOffset += 1 }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "下个月")
                }
            }

            Text(
                "合计 $${String.format(Locale.US, "%.2f", total)} · ${monthly.size} 笔",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(12.dp))

            Text("选择其他月份", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-2, -1, 0, 1, 2).forEach { delta ->
                    OutlinedButton(onClick = { monthOffset = delta }) {
                        Text(
                            if (delta == 0) "本月"
                            else if (delta < 0) "${-delta}月前"
                            else "${delta}月后"
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (byDay.isEmpty()) {
                Text("本月暂无小票记录", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(byDay.entries.toList(), key = { it.key }) { entry ->
                        val day = entry.key
                        val list = entry.value
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            dayFormat.format(Date(day)),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            "${list.size} 笔 · $${String.format(Locale.US, "%.2f", list.sumOf { it.total })}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row {
                                        TextButton(onClick = {
                                            navController.navigate("day/$day")
                                        }) { Text("查看") }
                                        TextButton(onClick = { clearDay = day }) { Text("清空") }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    list.forEach { receipt ->
                                        ReceiptRow(
                                            receipt = receipt,
                                            onClick = { navController.navigate("review/${receipt.id}") },
                                            onDelete = { pendingDelete = receipt },
                                            showPhoto = false,
                                            onOpenPhoto = receipt.imagePath?.let { path -> { photoPath = path } }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 某一天的具体明细，支持前后翻日与一键清空。 */
@Composable
fun DayDetailScreen(vm: ReceiptViewModel, navController: NavController, dayMillis: Long) {
    val receipts by vm.receipts.collectAsState()
    var currentDay by remember(dayMillis) { mutableStateOf(dayStart(dayMillis)) }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Receipt?>(null) }
    val scope = rememberCoroutineScope()

    val start = currentDay
    val end = dayEnd(start)
    val list = receipts.filter { it.date >= start && it.date <= end }
    val total = list.sumOf { it.total }
    val dateText = SimpleDateFormat("dd/MM/yyyy EEEE", Locale.getDefault()).format(Date(start))

    fun shiftDay(delta: Int) {
        currentDay = Calendar.getInstance().apply {
            timeInMillis = currentDay
            add(Calendar.DAY_OF_MONTH, delta)
        }.let { dayStart(it.timeInMillis) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空当日数据") },
            text = { Text("确定要删除 $dateText 的全部账目吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { vm.deleteReceiptsOfDay(start) }
                    confirmClear = false
                }) { Text("确认清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }

    pendingDelete?.let { receipt ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除账目") },
            text = { Text("确定删除「${receipt.merchant.ifBlank { "未填写商家" }}」这条记录吗？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { vm.deleteReceipt(receipt) }
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }

    MainScaffold(navController, "当日明细") { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { shiftDay(-1) }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "前一天")
                }
                Text(dateText, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { shiftDay(1) }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "后一天")
                }
            }

            Text(
                "合计 $${String.format(Locale.US, "%.2f", total)} · ${list.size} 笔",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { confirmClear = true }) { Text("清空所选日期数据") }
            Spacer(Modifier.height(8.dp))

            if (list.isEmpty()) {
                Text("当天暂无记录", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(list, key = { it.id }) { receipt ->
                        ReceiptRow(
                            receipt = receipt,
                            onClick = { navController.navigate("review/${receipt.id}") },
                            onDelete = { pendingDelete = receipt },
                            showPhoto = false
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
