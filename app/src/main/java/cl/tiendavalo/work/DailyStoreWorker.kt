package cl.tiendavalo.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import cl.tiendavalo.MainActivity
import cl.tiendavalo.R
import cl.tiendavalo.data.RefreshResult
import cl.tiendavalo.data.StoreRepository
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Revisa la tienda una vez al día, poco después de que cambia (00:00 UTC). */
class DailyStoreWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = StoreRepository(applicationContext)
        if (!repo.vault.hasSession()) return Result.success()

        val result = when (val r = repo.refresh()) {
            is RefreshResult.Ok -> {
                if (r.isNew) {
                    val names = repo.observeOffers(r.date.toString()).first()
                        .joinToString(" · ") { it.name ?: "Skin" }
                    Notifications.show(applicationContext, ID_STORE, "Tu tienda de hoy", names)
                }
                Result.success()
            }
            RefreshResult.SessionExpired -> {
                if (!repo.vault.sessionExpiredNotified) {
                    Notifications.show(
                        applicationContext, ID_SESSION,
                        "Vuelve a iniciar sesión",
                        "Tu sesión de Riot caducó. Abre la app para seguir guardando tu tienda.",
                    )
                    repo.vault.sessionExpiredNotified = true
                }
                Result.success()
            }
            is RefreshResult.Failed -> if (runAttemptCount < 3) return Result.retry() else Result.success()
        }
        // Al terminar (no al reintentar), dejar programada la revisión de mañana.
        schedule(applicationContext, afterRun = true)
        return result
    }

    companion object {
        private const val WORK_NAME = "tienda_diaria_v2"
        /** Nombre del trabajo periódico de la primera versión, que ya no se usa. */
        private const val OLD_WORK_NAME = "tienda_diaria"
        private const val ID_STORE = 1
        private const val ID_SESSION = 2

        /**
         * Programa la próxima revisión para las 00:15 UTC siguientes (21:15 en Chile en verano).
         * Se usa trabajo de una sola vez encadenado, porque un trabajo periódico de 24 h se va atrasando
         * y terminaría saltándose días.
         * - Al abrir la app o iniciar sesión: KEEP (no toca una revisión ya programada).
         * - Al terminar una revisión: APPEND_OR_REPLACE (la siguiente queda en cola detrás de la actual).
         */
        fun schedule(context: Context, afterRun: Boolean = false) {
            val now = ZonedDateTime.now(ZoneOffset.UTC)
            var next = now.toLocalDate().atTime(0, 15).atZone(ZoneOffset.UTC)
            if (!next.isAfter(now.plusMinutes(5))) next = next.plusDays(1)
            val delay = Duration.between(now, next).toMinutes()

            val request = OneTimeWorkRequestBuilder<DailyStoreWorker>()
                .setInitialDelay(delay, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).cancelUniqueWork(OLD_WORK_NAME)
            val policy = if (afterRun) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}

object Notifications {
    private const val CHANNEL = "tienda"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Tienda diaria", NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun show(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val intent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
}
