package cl.tiendavalo.data

import android.content.Context
import cl.tiendavalo.content.SkinCatalog
import cl.tiendavalo.db.AppDatabase
import cl.tiendavalo.db.DaySummary
import cl.tiendavalo.db.OfferView
import cl.tiendavalo.db.StoreDayEntity
import cl.tiendavalo.db.StoreOfferEntity
import cl.tiendavalo.riot.CookieVault
import cl.tiendavalo.riot.RiotClient
import cl.tiendavalo.riot.SessionExpiredException
import kotlinx.coroutines.flow.Flow
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Fecha (UTC) de la tienda vigente. La tienda dura 24 h y termina cerca de las 00:00 UTC,
 * así que el mediodía antes del fin cae siempre dentro del día de la tienda.
 */
fun storeDateFor(now: Instant, remainingSeconds: Long): LocalDate =
    now.plusSeconds(remainingSeconds).minusSeconds(12 * 3600).atZone(ZoneOffset.UTC).toLocalDate()

sealed interface RefreshResult {
    /** Tienda guardada. [isNew] es true si ese día no estaba en el historial. */
    data class Ok(val date: LocalDate, val isNew: Boolean, val endsAt: Instant) : RefreshResult
    data object SessionExpired : RefreshResult
    data class Failed(val message: String) : RefreshResult
}

class StoreRepository(context: Context) {
    val vault = CookieVault(context)
    private val dao = AppDatabase.get(context).storeDao()
    private val riot = RiotClient(vault)
    private val skins = SkinCatalog(dao)

    suspend fun refresh(): RefreshResult = try {
        val store = riot.fetchStorefront()
        val now = Instant.now()
        val date = storeDateFor(now, store.remainingSeconds)
        val key = date.toString()
        val isNew = dao.countDay(key) == 0
        store.offers.forEach { skins.ensure(it.itemId) }
        dao.saveDay(
            StoreDayEntity(key, now.toEpochMilli()),
            store.offers.mapIndexed { i, o -> StoreOfferEntity(key, i, o.offerId, o.itemId, o.costVp) },
        )
        vault.sessionExpiredNotified = false
        RefreshResult.Ok(date, isNew, now.plusSeconds(store.remainingSeconds))
    } catch (e: SessionExpiredException) {
        RefreshResult.SessionExpired
    } catch (e: IOException) {
        RefreshResult.Failed("Sin conexión o Riot no respondió")
    } catch (e: Exception) {
        RefreshResult.Failed("Riot cambió algo en su API (${e.javaClass.simpleName})")
    }

    suspend fun latestDate(): String? = dao.latestDate()

    fun observeOffers(date: String): Flow<List<OfferView>> = dao.observeOffers(date)

    fun observeHistory(): Flow<List<DaySummary>> = dao.observeHistory()

    fun logout() = vault.clear()
}
