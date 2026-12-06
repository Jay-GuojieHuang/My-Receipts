package au.com.receiptbudget.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ReceiptItem(
    val name: String = "",
    val quantity: Double = 1.0,
    val price: Double = 0.0
)

@Serializable
@Entity(tableName = "receipts")
data class Receipt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchant: String = "",
    val date: Long = System.currentTimeMillis(),
    val total: Double = 0.0,
    val category: String = "Other",
    val note: String = "",
    val receiptNumber: String = "",
    val items: List<ReceiptItem> = emptyList(),
    val imagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromItems(items: List<ReceiptItem>): String = json.encodeToString(items)

    @TypeConverter
    fun toItems(value: String): List<ReceiptItem> =
        runCatching { json.decodeFromString<List<ReceiptItem>>(value) }.getOrDefault(emptyList())
}

@Dao
interface ReceiptDao {
    @Query("SELECT * FROM receipts ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<Receipt>>

    @Query("SELECT * FROM receipts WHERE date >= :start AND date < :end ORDER BY date DESC")
    fun observeRange(start: Long, end: Long): Flow<List<Receipt>>

    @Query("SELECT * FROM receipts WHERE id = :id")
    suspend fun findById(id: Long): Receipt?

    @Insert
    suspend fun insert(receipt: Receipt): Long

    /** 导入专用：主键冲突时覆盖，不冲突时按原 id 插入。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(receipt: Receipt)

    @Update
    suspend fun update(receipt: Receipt)

    @Delete
    suspend fun delete(receipt: Receipt)

    @Query("DELETE FROM receipts WHERE date >= :start AND date <= :end")
    suspend fun deleteRange(start: Long, end: Long)
}

@Database(entities = [Receipt::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "receipt_budget.db"
            ).build().also { instance = it }
        }
    }
}

class ReceiptRepository(private val dao: ReceiptDao) {
    val allReceipts: Flow<List<Receipt>> = dao.observeAll()

    fun receiptsBetween(start: Long, end: Long): Flow<List<Receipt>> =
        dao.observeRange(start, end)

    suspend fun find(id: Long): Receipt? = dao.findById(id)

    /** id 为 0 时插入，否则更新。 */
    suspend fun save(receipt: Receipt): Long = if (receipt.id == 0L) {
        dao.insert(receipt)
    } else {
        dao.update(receipt)
        receipt.id
    }

    suspend fun delete(receipt: Receipt) = dao.delete(receipt)

    /** 导入备份专用：按原 id 覆盖或插入，确保新设备上备份记录可见。 */
    suspend fun importReceipts(receipts: List<Receipt>) {
        receipts.forEach { dao.upsert(it) }
    }

    /** 删除指定时间区间（含端点）内的所有账目。 */
    suspend fun deleteRange(start: Long, end: Long) = dao.deleteRange(start, end)
}
