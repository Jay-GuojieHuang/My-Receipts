package au.com.receiptbudget

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import au.com.receiptbudget.data.AppDatabase
import au.com.receiptbudget.data.BackupManager
import au.com.receiptbudget.data.PreferencesRepository
import au.com.receiptbudget.data.Receipt
import au.com.receiptbudget.data.ReceiptRepository
import au.com.receiptbudget.data.ThemeMode
import au.com.receiptbudget.ocr.DraftReceipt
import au.com.receiptbudget.ocr.ReceiptScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReceiptViewModel(
    private val repository: ReceiptRepository,
    private val preferences: PreferencesRepository,
    private val scanner: ReceiptScanner,
    val backupManager: BackupManager
) : ViewModel() {

    val onboardingDone: StateFlow<Boolean> = preferences.onboardingDone.stateIn(
        viewModelScope, SharingStarted.Eagerly, false
    )

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode.stateIn(
        viewModelScope, SharingStarted.Eagerly, ThemeMode.AUTO
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    // Eagerly：ViewModel 存活期间始终观察数据库。
    // 之前用 WhileSubscribed(5_000)，页面切换时上游订阅会断开，
    // 保存后返回首页可能先读到 StateFlow 里的旧缓存值，表现为"本月支出/统计不更新"。
    val receipts: StateFlow<List<Receipt>> = repository.allReceipts.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    private val _draft = MutableStateFlow<DraftReceipt?>(null)
    val draft: StateFlow<DraftReceipt?> = _draft.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun completeOnboarding() {
        viewModelScope.launch { preferences.markOnboardingDone() }
    }

    /** 识别失败时 draft 保持 null，UI 展示手动录入入口。 */
    fun scan(uri: Uri) {
        viewModelScope.launch {
            _isScanning.value = true
            _message.value = null
            val result = scanner.scan(uri)
            _isScanning.value = false
            result.fold(
                onSuccess = { _draft.value = it },
                onFailure = {
                    _draft.value = null
                    _message.value = "识别失败：${it.message ?: "未知错误"}，请手动录入"
                }
            )
        }
    }

    fun startManualEntry() {
        _draft.value = DraftReceipt()
    }

    /** 把图片持久化到应用内部目录，返回绝对路径。供编辑已有账目时附加照片。 */
    fun persistImage(uri: Uri): String = scanner.persistImage(uri)

    /** 手动录入时附加照片：持久化到内部目录并写入当前草稿。 */
    fun attachPhotoToDraft(uri: Uri) {
        runCatching { scanner.persistImage(uri) }.fold(
            onSuccess = { path ->
                val current = _draft.value ?: DraftReceipt()
                _draft.value = current.copy(imagePath = path)
                _message.value = "照片已附加"
            },
            onFailure = { _message.value = "照片保存失败：${it.message ?: "未知错误"}" }
        )
    }

    fun clearDraft() {
        _draft.value = null
    }

    fun consumeMessage() {
        _message.value = null
    }

    suspend fun saveReceipt(receipt: Receipt): Long {
        val id = repository.save(receipt)
        _message.value = if (receipt.id == 0L) "已保存新账目" else "已更新账目"
        return id
    }

    suspend fun deleteReceipt(receipt: Receipt) = repository.delete(receipt)

    /** 清空某一天（开始时间戳所在日）的全部账目。 */
    suspend fun deleteReceiptsOfDay(dayStart: Long) {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = dayStart
            set(java.util.Calendar.HOUR_OF_DAY, 23)
            set(java.util.Calendar.MINUTE, 59)
            set(java.util.Calendar.SECOND, 59)
            set(java.util.Calendar.MILLISECOND, 999)
        }
        repository.deleteRange(dayStart, cal.timeInMillis)
        _message.value = "已清空所选日期数据"
    }

    /** 清空指定时间区间内的全部账目（含端点）。 */
    suspend fun deleteReceiptsInRange(start: Long, end: Long) {
        repository.deleteRange(start, end)
        _message.value = "已清空所选日期数据"
    }

    suspend fun findReceipt(id: Long): Receipt? = repository.find(id)

    override fun onCleared() {
        scanner.close()
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = context.applicationContext
                val database = AppDatabase.get(appContext)
                val repository = ReceiptRepository(database.receiptDao())
                val preferences = PreferencesRepository(appContext)
                val scanner = ReceiptScanner(appContext)
                val backup = BackupManager(repository)
                return ReceiptViewModel(repository, preferences, scanner, backup) as T
            }
        }
    }
}
