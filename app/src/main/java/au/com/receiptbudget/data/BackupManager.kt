package au.com.receiptbudget.data

import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class BackupData(
    val version: Int = 1,
    val exportedAt: String = "",
    val receipts: List<Receipt> = emptyList()
)

class BackupManager(private val repository: ReceiptRepository) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun exportJson(): String {
        val receipts = repository.allReceipts.first()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        return json.encodeToString(BackupData(receipts = receipts, exportedAt = stamp))
    }

    /** 返回成功导入的条数；逐条 upsert，按 id 去重覆盖。 */
    suspend fun importJson(content: String): Result<Int> = runCatching {
        val backup = json.decodeFromString<BackupData>(content)
        backup.receipts.forEach { repository.save(it) }
        backup.receipts.size
    }

    suspend fun exportCsv(): String {
        val receipts = repository.allReceipts.first()
        val header = "id,merchant,date,total,category,note,receiptNumber,items"
        val rows = receipts.map { r ->
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(r.date))
            val items = r.items.joinToString("; ") { "${it.name} x${it.quantity} @${it.price}" }
            listOf(r.id, r.merchant, date, r.total, r.category, r.note, r.receiptNumber, items)
                .joinToString(",") { csvEscape(it.toString()) }
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    private fun csvEscape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
}
