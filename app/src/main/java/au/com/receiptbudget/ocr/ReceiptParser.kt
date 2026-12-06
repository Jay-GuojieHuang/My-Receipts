package au.com.receiptbudget.ocr

import au.com.receiptbudget.data.ReceiptItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * OCR 草稿。确认页只展示五个字段：商家、归类、日期时间、总价、备注。
 * 备注默认填入识别出的商品明细；总价单独做关键词提取与交叉校验。
 */
data class DraftReceipt(
    val merchant: String = "",
    val date: Long = System.currentTimeMillis(),
    val total: Double = 0.0,
    val receiptNumber: String = "",
    val items: List<ReceiptItem> = emptyList(),
    val rawText: String = "",
    /** 识别出的明细文本，默认填入备注，用户可编辑。 */
    val detailNote: String = "",
    /** 总价来源行，例如 "TOTAL INCL GST"，用于向用户说明取值依据。 */
    val totalSource: String = "",
    /** 总价置信度：高 / 中 / 低。 */
    val totalConfidence: String = "",
    /** 图片持久化后的内部路径，用于关联到账目记录。 */
    val imagePath: String? = null,
    val warnings: List<String> = emptyList()
)

/**
 * 澳洲小票规则解析：AUD 金额、dd/mm/yyyy 日期、GST、ABN、常见本地商家关键词。
 * 总价是核心字段，按 TOTAL 关键词优先提取并做交叉校验。
 * 所有结果都需用户确认后入库。
 */
object ReceiptParser {
    private val AMOUNT_REGEX = Regex("""(?:\d{1,3}(?:,\d{3})+|\d+)\.\d{2}""")

    private val DATE_PATTERNS = listOf(
        "dd MMM yyyy" to Regex("""\b\d{1,2}\s*[-/ ]\s*[A-Za-z]{3}\s*[-/ ]\s*\d{4}\b"""),
        "yyyy-MM-dd" to Regex("""\b\d{4}-\d{2}-\d{2}\b"""),
        "dd/MM/yyyy" to Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{4}\b"""),
        "dd/MM/yy" to Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2}\b""")
    )

    /** 强合计关键词：含税/应付/已付，优先级最高。 */
    private val STRONG_TOTAL_LABELS = listOf(
        "grand total" to "GRAND TOTAL",
        "total incl" to "TOTAL INCL GST",
        "total inc " to "TOTAL INCL GST",
        "total payable" to "TOTAL PAYABLE",
        "amount due" to "AMOUNT DUE",
        "amount paid" to "AMOUNT PAID",
        "card total" to "CARD TOTAL",
        "eftpos total" to "EFTPOS TOTAL"
    )

    private val ITEM_EXCLUSIONS = listOf(
        "total", "subtotal", "gst", "cash", "change", "balance", "amount",
        "eftpos", "visa", "mastercard", "card", "rounding", "tax invoice",
        "abn", "thank", "supermarket", "receipt"
    )

    private val MERCHANT_EXCLUSIONS = listOf(
        "tax invoice", "receipt", "abn", "gst", "tel", "phone", "www", "http",
        "thank you", "customer"
    )

    private val NOTE_NOISE = listOf(
        "gst", "abn", "total", "subtotal", "cash", "change", "eftpos",
        "visa", "mastercard", "card", "tel", "phone", "www", "http",
        "thank", "receipt", "invoice", "date", "time", "tax", "rounding"
    )

    fun parse(text: String, imagePath: String? = null): DraftReceipt {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val warnings = mutableListOf<String>()

        val merchant = extractMerchant(lines)
        val date = extractDateWithTime(text)
        val items = extractItems(lines)
        val totalAnalysis = analyzeTotal(lines, items, warnings)
        val receiptNumber = extractReceiptNumber(text)
        val detailNote = buildDetailNote(lines, items)

        if (merchant.isEmpty()) warnings += "未识别到商家名称，请手动填写"
        if (totalAnalysis.value <= 0.0) warnings += "未识别到总金额，请手动填写并核对"
        if (date == null) warnings += "未识别到消费日期，请确认"

        return DraftReceipt(
            merchant = merchant,
            date = date ?: System.currentTimeMillis(),
            total = totalAnalysis.value,
            receiptNumber = receiptNumber,
            items = items,
            rawText = text,
            detailNote = detailNote,
            totalSource = totalAnalysis.source,
            totalConfidence = totalAnalysis.confidence,
            imagePath = imagePath,
            warnings = warnings
        )
    }

    private data class TotalAnalysis(
        val value: Double,
        val source: String,
        val confidence: String
    )

    private data class Candidate(
        val value: Double,
        val source: String,
        val strong: Boolean,
        val order: Int
    )

    /**
     * 总价提取策略：
     * 1. 扫描所有含 TOTAL 的行（排除 Subtotal），优先 TOTAL INCL / GRAND TOTAL / AMOUNT DUE 等强关键词；
     * 2. 金额取关键词之后的数字，同一行无金额时取下一行金额（跨行小票）；
     * 3. 同级候选取最后出现的一条（澳洲小票最终合计通常在底部）；
     * 4. 未找到 TOTAL 时回退取最大金额，并标记低置信度；
     * 5. 与明细合计交叉校验，偏差过大时给出警告。
     */
    private fun analyzeTotal(
        lines: List<String>,
        items: List<ReceiptItem>,
        warnings: MutableList<String>
    ): TotalAnalysis {
        val candidates = mutableListOf<Candidate>()
        var strongFound = false

        lines.forEachIndexed { index, line ->
            val label = totalLabel(line) ?: return@forEachIndexed
            val strong = label != "TOTAL"
            if (strong) strongFound = true
            var amount = amountAfterKeyword(line)
            if (amount == null && index + 1 < lines.size) {
                amount = AMOUNT_REGEX.find(lines[index + 1])
                    ?.value?.replace(",", "")?.toDoubleOrNull()
            }
            if (amount != null && amount > 0) {
                candidates += Candidate(amount, label, strong, index)
            }
        }

        val chosen: Candidate? = when {
            strongFound -> candidates.filter { it.strong }.lastOrNull()
            else -> candidates.lastOrNull()
        }

        val value: Double
        val source: String
        val confidence: String

        if (chosen != null) {
            value = chosen.value
            source = chosen.source
            confidence = if (strongFound) "高" else "中"
            if (candidates.size > 1) {
                val other = candidates.filter { it !== chosen }.map { it.value }
                if (other.any { kotlin.math.abs(it - value) > 0.01 }) {
                    warnings += "检测到多个合计行，已采用「$source」AUD ${"%.2f".format(Locale.US, value)}，请核对"
                }
            }
        } else {
            // 兜底：取所有金额中最大的一条，排除明显不属于合计的行。
            val fallback = lines.filterNot { line ->
                val lower = line.lowercase()
                lower.contains("gst") || lower.contains("change") ||
                    lower.contains("cash") || lower.contains("subtotal")
            }.flatMap { line ->
                AMOUNT_REGEX.findAll(line).mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
            }.filter { it > 0 }.maxOrNull() ?: 0.0
            value = fallback
            source = "未找到 TOTAL 行，取最大金额"
            confidence = if (fallback > 0) "低" else "无"
            if (fallback > 0) warnings += "未找到 TOTAL 行，暂取最大金额，请务必核对"
        }

        if (value > 1_000_000) {
            warnings += "识别金额异常（AUD ${"%.2f".format(Locale.US, value)}），请手动核对"
        }

        if (value > 0 && items.isNotEmpty()) {
            val sum = items.sumOf { it.price * it.quantity }
            if (sum > 0 && (value < sum * 0.9 || value > sum * 1.5)) {
                warnings += "总价与明细合计（AUD ${"%.2f".format(Locale.US, sum)}）不一致，请核对"
            }
        }

        return TotalAnalysis(value, source, confidence)
    }

    private fun totalLabel(line: String): String? {
        val lower = line.lowercase()
        if (lower.contains("subtotal") || lower.contains("sub-total") || lower.contains("sub total")) return null
        STRONG_TOTAL_LABELS.forEach { (keyword, label) ->
            if (lower.contains(keyword)) return label
        }
        val trimmed = lower.trim()
        if (trimmed == "total" || trimmed.startsWith("total ") ||
            trimmed.startsWith("total:") || trimmed.startsWith("total\t")
        ) return "TOTAL"
        return null
    }

    private fun amountAfterKeyword(line: String): Double? {
        val lower = line.lowercase()
        val idx = lower.indexOf("total")
        val searchArea = if (idx >= 0) line.substring(idx + 5) else line
        return AMOUNT_REGEX.find(searchArea)
            ?.value?.replace(",", "")?.toDoubleOrNull()
    }

    private fun extractMerchant(lines: List<String>): String = lines.take(6)
        .firstOrNull { line ->
            val lower = line.lowercase()
            line.length in 3..60 &&
                line.any { it.isLetter() } &&
                MERCHANT_EXCLUSIONS.none { lower.contains(it) } &&
                !AMOUNT_REGEX.containsMatchIn(line) &&
                !line.matches(Regex("""[\d\s\-/().]+"""))
        }?.trim() ?: ""

    private fun extractDateWithTime(text: String): Long? {
        val millis = extractDate(text) ?: return null
        val time = extractTime(text) ?: return millis
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, time.first)
            set(Calendar.MINUTE, time.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun extractDate(text: String): Long? {
        DATE_PATTERNS.forEach { (pattern, regex) ->
            val match = regex.find(text) ?: return@forEach
            val format = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
            runCatching { format.parse(match.value)?.time }.getOrNull()?.let { return it }
        }
        return null
    }

    /** 提取 24 小时制（14:32）或 12 小时制（2:32 PM）时间。 */
    private fun extractTime(text: String): Pair<Int, Int>? {
        Regex("""\b(2[0-3]|[01]?\d)[:.]([0-5]\d)\b""").find(text)?.let { m ->
            return m.groupValues[1].toInt() to m.groupValues[2].toInt()
        }
        Regex("""\b(1[0-2]|0?[1-9])[:.]([0-5]\d)\s*([AaPp][Mm])\b""").find(text)?.let { m ->
            var hour = m.groupValues[1].toInt()
            if (m.groupValues[3].startsWith("p", ignoreCase = true) && hour < 12) hour += 12
            if (m.groupValues[3].startsWith("a", ignoreCase = true) && hour == 12) hour = 0
            return hour to m.groupValues[2].toInt()
        }
        return null
    }

    private fun extractReceiptNumber(text: String): String {
        val regex = Regex(
            """(?:receipt|invoice|transaction|txn)\s*(?:no|number|#)?\s*[:#]?\s*([A-Z0-9][A-Z0-9\-/]{3,30})""",
            RegexOption.IGNORE_CASE
        )
        return regex.find(text)?.groupValues?.get(1)?.trim().orEmpty()
    }

    private fun extractItems(lines: List<String>): List<ReceiptItem> {
        val result = mutableListOf<ReceiptItem>()
        lines.forEach { line ->
            val lower = line.lowercase()
            if (ITEM_EXCLUSIONS.any { lower.contains(it) }) return@forEach

            val amount = AMOUNT_REGEX.findAll(line).lastOrNull() ?: return@forEach
            val name = line.substring(0, amount.range.first)
                .replace(Regex("""^\d+\s*[x@]\s*"""), "")
                .trim(' ', '-', '.', ':', ';')
            if (name.isBlank() || name.length > 40) return@forEach

            val price = amount.value.replace(",", "").toDoubleOrNull() ?: return@forEach
            val qty = Regex("""^(\d+(?:\.\d+)?)\s*[x@]""")
                .find(line.trim())?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
            result += ReceiptItem(name, qty, price)
        }
        return result
    }

    /** 备注默认内容：优先格式化识别出的商品明细，否则保留疑似明细的原文行。 */
    private fun buildDetailNote(lines: List<String>, items: List<ReceiptItem>): String {
        if (items.isNotEmpty()) {
            return items.joinToString("\n") { item ->
                val name = item.name.ifBlank { "商品" }
                val qty = if (item.quantity == 1.0) "" else " x${item.quantity}"
                "$name$qty  AUD ${"%.2f".format(Locale.US, item.price)}"
            }
        }
        return lines.filter { line ->
            val lower = line.lowercase()
            NOTE_NOISE.none { lower.contains(it) } &&
                AMOUNT_REGEX.containsMatchIn(line) && line.length <= 60
        }.takeLast(20).joinToString("\n")
    }
}
