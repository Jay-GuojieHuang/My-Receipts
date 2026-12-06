package au.com.receiptbudget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import au.com.receiptbudget.ReceiptViewModel
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(vm: ReceiptViewModel, navController: NavController) {
    val receipts by vm.receipts.collectAsState()

    val monthStart = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val monthTotal = receipts.filter { it.date >= monthStart }.sumOf { it.total }
    val monthCount = receipts.count { it.date >= monthStart }

    MainScaffold(navController, "首页") { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                onClick = { navController.navigate("month") }
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("本月支出（点击查看当月小票）", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "$${String.format(Locale.US, "%.2f", monthTotal)}",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text("$monthCount 笔小票", style = MaterialTheme.typography.bodySmall)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { navController.navigate("capture") },
                    modifier = Modifier.weight(1f).heightIn(min = 72.dp)
                ) {
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                        Text("拍照识别")
                    }
                }
                Button(
                    onClick = {
                        vm.startManualEntry()
                        navController.navigate("review/0")
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 72.dp)
                ) {
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text("手动录入")
                    }
                }
            }

            Text("最近记录", style = MaterialTheme.typography.titleMedium)
            if (receipts.isEmpty()) {
                Text("还没有记录，先扫一张小票吧", style = MaterialTheme.typography.bodyMedium)
            } else {
                receipts.take(5).forEach { receipt ->
                    ReceiptRow(
                        receipt,
                        onClick = { navController.navigate("review/${receipt.id}") },
                        showPhoto = false
                    )
                }
            }
        }
    }
}
