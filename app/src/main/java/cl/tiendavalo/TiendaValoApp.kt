package cl.tiendavalo

import android.app.Application
import cl.tiendavalo.work.Notifications

class TiendaValoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannel(this)
    }
}
