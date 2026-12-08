package cl.tiendavalo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import java.time.YearMonth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cl.tiendavalo.db.DaySummary
import cl.tiendavalo.db.OfferView
import cl.tiendavalo.ui.theme.Crema
import cl.tiendavalo.ui.theme.Fondo
import cl.tiendavalo.ui.theme.Gris
import cl.tiendavalo.ui.theme.Rojo
import cl.tiendavalo.ui.theme.Tarjeta
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM yyyy", Locale.forLanguageTag("es-CL"))

fun prettyDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(dateFormat).replaceFirstChar { it.uppercase() }
}.getOrDefault(iso)

@Composable
fun TodayScreen(vm: StoreViewModel) {
    val state by vm.today.collectAsState()
    val offers by vm.todayOffers.collectAsState()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        state.shownDate?.let { prettyDate(it) } ?: "Tienda de hoy",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    state.endsAt?.let { Countdown(it) }
                }
                if (state.loading) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = vm::refresh) { Icon(Icons.Default.Refresh, "Actualizar") }
                }
            }
        }
        state.notice?.let { notice ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Rojo.copy(alpha = 0.15f))) {
                    Column(Modifier.padding(12.dp)) {
                        Text(notice)
                        if (state.sessionExpired) {
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = vm::relogin) { Text("Iniciar sesión") }
                        }
                    }
                }
            }
        }
        if (offers.isEmpty() && !state.loading && state.notice == null) {
            item { Text("Todavía no hay tiendas guardadas.", color = Gris) }
        }
        items(offers, key = { it.position }) { OfferCard(it) }
        if (offers.isNotEmpty()) {
            item {
                Text(
                    "Total: ${offers.sumOf { it.costVp }} VP",
                    color = Gris,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Countdown(endsAt: Instant) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val secs = ((endsAt.toEpochMilli() - now) / 1000).coerceAtLeast(0)
    val text = if (secs == 0L) "La tienda ya cambió: actualiza" else
        "Cambia en %02d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60)
    Text(text, color = Gris, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun OfferCard(offer: OfferView) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Tarjeta),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Box(
                Modifier.fillMaxWidth().height(110.dp).background(Fondo, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (offer.iconUrl != null) {
                    AsyncImage(
                        model = offer.iconUrl,
                        contentDescription = offer.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                    )
                } else {
                    Text("Sin imagen", color = Gris)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    offer.name ?: "Skin desconocida",
                    fontWeight = FontWeight.SemiBold,
                    color = Crema,
                    modifier = Modifier.weight(1f),
                )
                Text("${offer.costVp} VP", color = Rojo, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("es-CL"))
private val weekDays = listOf("L", "M", "M", "J", "V", "S", "D")

@Composable
fun HistoryScreen(vm: StoreViewModel, onOpen: (String) -> Unit) {
    val days by vm.history.collectAsState()
    if (days.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "Aquí aparecerán tus tiendas anteriores. La app guarda una cada día de forma automática.",
                color = Gris,
            )
        }
        return
    }

    val byDate = remember(days) { days.associateBy { LocalDate.parse(it.date) } }
    val firstMonth = remember(days) { YearMonth.from(byDate.keys.min()) }
    val lastMonth = remember(days) { maxOf(YearMonth.from(byDate.keys.max()), YearMonth.now()) }
    // Mes que se está viendo, guardado como texto para sobrevivir a la rotación.
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(byDate.keys.max()).toString()) }
    val month = YearMonth.parse(monthText)
    val monthDays = days.filter { YearMonth.from(LocalDate.parse(it.date)) == month }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            CalendarCard(
                month = month,
                saved = byDate.keys,
                canPrev = month > firstMonth,
                canNext = month < lastMonth,
                onPrev = { monthText = month.minusMonths(1).toString() },
                onNext = { monthText = month.plusMonths(1).toString() },
                onOpen = { onOpen(it.toString()) },
            )
        }
        item {
            Text(
                when (monthDays.size) {
                    0 -> "No hay tiendas guardadas este mes."
                    1 -> "1 tienda guardada este mes"
                    else -> "${monthDays.size} tiendas guardadas este mes"
                },
                color = Gris,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        items(monthDays, key = { it.date }) { DayRow(it) { onOpen(it.date) } }
    }
}

@Composable
private fun CalendarCard(
    month: YearMonth,
    saved: Set<LocalDate>,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpen: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    Card(
        colors = CardDefaults.cardColors(containerColor = Tarjeta),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, enabled = canPrev) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mes anterior")
                }
                Text(
                    month.format(monthFormat).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onNext, enabled = canNext) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mes siguiente")
                }
            }
            Row(Modifier.fillMaxWidth()) {
                weekDays.forEach {
                    Text(
                        it,
                        color = Gris,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                    )
                }
            }
            // Semana de lunes a domingo: espacios vacíos antes del día 1.
            val offset = month.atDay(1).dayOfWeek.value - 1
            val cells = offset + month.lengthOfMonth()
            val rows = (cells + 6) / 7
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val dayNum = r * 7 + c - offset + 1
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                            if (dayNum in 1..month.lengthOfMonth()) {
                                val date = month.atDay(dayNum)
                                DayCell(
                                    day = dayNum,
                                    isSaved = date in saved,
                                    isToday = date == today,
                                    onClick = { onOpen(date) },
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).background(Rojo, CircleShape))
                Text(
                    "  Día con tienda guardada (toca para verla)",
                    color = Gris,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun DayCell(day: Int, isSaved: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val shape = CircleShape
    var mod = Modifier.fillMaxSize()
    mod = when {
        isSaved -> mod.background(Rojo, shape).clickable(onClick = onClick)
        isToday -> mod.border(1.dp, Gris, shape)
        else -> mod
    }
    if (isSaved && isToday) mod = mod.border(2.dp, Crema, shape)
    Box(mod, contentAlignment = Alignment.Center) {
        Text(
            day.toString(),
            color = if (isSaved) Color.White else Gris.copy(alpha = 0.7f),
            fontWeight = if (isSaved) FontWeight.Bold else FontWeight.Normal,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun DayRow(day: DaySummary, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Tarjeta),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(prettyDate(day.date), fontWeight = FontWeight.SemiBold)
            Text(day.names ?: "", color = Gris, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            Text("${day.totalVp} VP en total", color = Rojo, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailScreen(vm: StoreViewModel, date: String, onBack: () -> Unit) {
    val offers by remember(date) { vm.offersFor(date) }.collectAsState(initial = emptyList())
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(prettyDate(date)) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Fondo),
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(offers, key = { it.position }) { OfferCard(it) }
        }
    }
}
