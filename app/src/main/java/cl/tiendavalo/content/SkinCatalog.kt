package cl.tiendavalo.content

import cl.tiendavalo.db.SkinEntity
import cl.tiendavalo.db.StoreDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Nombre e imagen de cada skin, desde valorant-api.com (gratis, sin login).
 * Se guarda en Room para no volver a pedirlo.
 */
class SkinCatalog(private val dao: StoreDao) {

    /** Se asegura de que la skin esté en caché. Si valorant-api falla, no guarda nada y se reintenta otro día. */
    suspend fun ensure(itemId: String) = withContext(Dispatchers.IO) {
        if (dao.skin(itemId) != null) return@withContext
        val data = fetch(itemId) ?: return@withContext
        val name = data["displayName"]?.jsonPrimitive?.contentOrNull ?: return@withContext
        val icon = data["displayIcon"]?.jsonPrimitive?.contentOrNull
        dao.insertSkin(SkinEntity(itemId, name, icon))
    }

    private fun fetch(itemId: String): JsonObject? = runCatching {
        val req = Request.Builder()
            .url("https://valorant-api.com/v1/weapons/skinlevels/$itemId?language=es-MX")
            .get()
            .build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            json.parseToJsonElement(r.body!!.string()).jsonObject["data"]?.jsonObject
        }
    }.getOrNull()

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
