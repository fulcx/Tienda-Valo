package cl.tiendavalo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cl.tiendavalo.data.RefreshResult
import cl.tiendavalo.data.StoreRepository
import cl.tiendavalo.db.DaySummary
import cl.tiendavalo.db.OfferView
import cl.tiendavalo.work.DailyStoreWorker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

data class TodayState(
    val loading: Boolean = false,
    /** Fecha (yyyy-MM-dd) de la tienda que se muestra. Null si todavía no hay ninguna guardada. */
    val shownDate: String? = null,
    /** Cuándo termina la tienda mostrada, si se obtuvo en línea. */
    val endsAt: Instant? = null,
    /** Aviso para el usuario (sin conexión, etc.). */
    val notice: String? = null,
    val sessionExpired: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StoreViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = StoreRepository(app)

    private val _loggedIn = MutableStateFlow(repo.vault.hasSession())
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    private val _today = MutableStateFlow(TodayState())
    val today: StateFlow<TodayState> = _today.asStateFlow()

    val todayOffers: StateFlow<List<OfferView>> = _today
        .map { it.shownDate }
        .distinctUntilChanged()
        .flatMapLatest { d -> d?.let { repo.observeOffers(it) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<DaySummary>> = repo.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun offersFor(date: String): Flow<List<OfferView>> = repo.observeOffers(date)

    init {
        if (_loggedIn.value) {
            DailyStoreWorker.schedule(app)
            refresh()
        }
    }

    fun onLoggedIn(cookies: String) {
        // Puede ser otra cuenta: olvidar PUUID y servidor de la sesión anterior.
        repo.vault.puuid = null
        repo.vault.shard = null
        repo.vault.save(cookies)
        repo.vault.sessionExpiredNotified = false
        _loggedIn.value = true
        DailyStoreWorker.schedule(getApplication())
        refresh()
    }

    fun refresh() {
        if (_today.value.loading) return
        _today.value = _today.value.copy(loading = true, notice = null)
        viewModelScope.launch {
            // Mientras carga, mostrar la última tienda guardada para no dejar la pantalla vacía.
            if (_today.value.shownDate == null) {
                _today.value = _today.value.copy(shownDate = repo.latestDate())
            }
            val result = repo.refresh()
            val latest = repo.latestDate()
            _today.value = when (result) {
                is RefreshResult.Ok -> TodayState(shownDate = result.date.toString(), endsAt = result.endsAt)
                RefreshResult.SessionExpired -> TodayState(
                    shownDate = latest,
                    notice = "Tu sesión caducó. Inicia sesión de nuevo.",
                    sessionExpired = true,
                )
                is RefreshResult.Failed -> TodayState(
                    shownDate = latest,
                    notice = result.message + if (latest != null) ". Mostrando la última tienda guardada." else ".",
                )
            }
        }
    }

    fun relogin() {
        _loggedIn.value = false
    }

    fun logout() {
        repo.logout()
        DailyStoreWorker.cancel(getApplication())
        _today.value = TodayState()
        _loggedIn.value = false
    }
}
