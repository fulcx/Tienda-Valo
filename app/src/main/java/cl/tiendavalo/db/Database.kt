package cl.tiendavalo.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Un día de tienda. La clave es la fecha UTC en que empezó esa tienda (yyyy-MM-dd). */
@Entity(tableName = "store_day")
data class StoreDayEntity(
    @PrimaryKey val date: String,
    val savedAtMillis: Long,
)

@Entity(tableName = "store_offer", primaryKeys = ["date", "position"])
data class StoreOfferEntity(
    val date: String,
    val position: Int,
    val offerId: String,
    val itemId: String,
    val costVp: Int,
)

/** Caché de datos de skins (nombre e imagen) de valorant-api.com. */
@Entity(tableName = "skin")
data class SkinEntity(
    @PrimaryKey val itemId: String,
    val name: String,
    val iconUrl: String?,
)

/** Oferta lista para mostrar: une la oferta con los datos de la skin. */
data class OfferView(
    val position: Int,
    val itemId: String,
    val costVp: Int,
    val name: String?,
    val iconUrl: String?,
)

data class DaySummary(
    val date: String,
    val names: String?,
    val totalVp: Int,
)

@Dao
interface StoreDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDay(day: StoreDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOffers(offers: List<StoreOfferEntity>)

    @Query("DELETE FROM store_offer WHERE date = :date")
    suspend fun deleteOffers(date: String)

    @Transaction
    suspend fun saveDay(day: StoreDayEntity, offers: List<StoreOfferEntity>) {
        insertDay(day)
        deleteOffers(day.date)
        insertOffers(offers)
    }

    @Query("SELECT COUNT(*) FROM store_day WHERE date = :date")
    suspend fun countDay(date: String): Int

    @Query("SELECT date FROM store_day ORDER BY date DESC LIMIT 1")
    suspend fun latestDate(): String?

    @Query(
        """SELECT o.position, o.itemId, o.costVp, s.name, s.iconUrl
           FROM store_offer o LEFT JOIN skin s ON s.itemId = o.itemId
           WHERE o.date = :date ORDER BY o.position"""
    )
    fun observeOffers(date: String): Flow<List<OfferView>>

    @Query(
        """SELECT d.date AS date,
                  GROUP_CONCAT(COALESCE(s.name, '?'), ' · ') AS names,
                  COALESCE(SUM(o.costVp), 0) AS totalVp
           FROM store_day d
           LEFT JOIN store_offer o ON o.date = d.date
           LEFT JOIN skin s ON s.itemId = o.itemId
           GROUP BY d.date ORDER BY d.date DESC"""
    )
    fun observeHistory(): Flow<List<DaySummary>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkin(skin: SkinEntity)

    @Query("SELECT * FROM skin WHERE itemId = :itemId")
    suspend fun skin(itemId: String): SkinEntity?
}

@Database(
    entities = [StoreDayEntity::class, StoreOfferEntity::class, SkinEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun storeDao(): StoreDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "tienda.db")
                .build().also { instance = it }
        }
    }
}
