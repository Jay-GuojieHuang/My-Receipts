package au.com.receiptbudget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import au.com.receiptbudget.ReceiptViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TreeMap

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(vm: ReceiptViewModel, navController: NavController) {
    val receipts by vm.receipts.collectAsState()
    var monthOffset by remember { mutableStateOf(0) }
    var showDatePicker by remember { mutableStateOf(false) }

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

    val dayFormat = SimpleDateFormat("dd", Locale.getDefault())
    val byDay = TreeMap<String, Pair<Long, Double>>()
    monthly.forEach { r ->
        val key = dayFormat.format(Date(r.date))
        val prev = byDay[key]
        byDay[key] = Pair(dayStartOfStat(r.date), (prev?.second ?: 0.0) + r.total)
    }

    val byCategory = monthly
        .groupBy { it.category }
        .mapValues { entry -> entry.value.sumOf { it.total } }
        .toList()
        .sortedByDescending { it.second }

    val barColor = MaterialTheme.colorScheme.primary

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = start)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val target = Calendar.getInstance().apply { timeInMillis = millis }
                        val now = Calendar.getInstance()
                        monthOffset = (target.get(Calendar.YEAR) - now.get(Calendar.YEAR)) * 12 +
                            (target.get(Calendar.MONTH) - now.get(Calendar.MONTH))
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } }
        ) { DatePicker(state = state) }
    }

    MainScaffold(navController, "统计") { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = { monthOffset -= 1 }) { Text("上月") }
                Text("$year 年 $month 月", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { monthOffset += 1 }) { Text("下月") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                    Text("选择月份")
                }
                OutlinedButton(onClick = { monthOffset = 0 }, modifier = Modifier.weight(1f)) {
                    Text("回到本月")
                }
            }

            Text("本月合计：$${String.format(Locale.US, "%.2f", total)}", style = MaterialTheme.typography.headlineSmall)
            Text("${monthly.size} 笔记录", style = MaterialTheme.typography.bodySmall)

            Text("每日支出（点击柱条查看当天明细）", style = MaterialTheme.typography.titleMedium)
            if (byDay.isEmpty()) {
                Text("本月暂无数据", style = MaterialTheme.typography.bodyMedium)
            } else {
                val max = (byDay.values.maxOf { it.second }).coerceAtLeast(1.0)
                Row(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    byDay.entries.forEach { entry ->
                        val (dayMillis, amount) = entry.value
                        val barHeight = (amount / max * 160).toFloat().coerceAtLeast(4f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { navController.navigate("day/$dayMillis") },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                "$${String.format(Locale.US, "%.0f", amount)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(barHeight.dp)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(barColor)
                            )
                            Text(entry.key, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Text("分类占比", style = MaterialTheme.typography.titleMedium)
            byCategory.forEach { (category, amount) ->
                Column {
                    Text("$category  $${String.format(Locale.US, "%.2f", amount)}")
                    LinearProgressIndicator(
                        progress = { if (total > 0) (amount / total).toFloat() else 0f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

private fun dayStartOfStat(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis
