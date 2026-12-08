package cl.tiendavalo.riot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** Moneda VP (Valorant Points). */
const val VP_CURRENCY_ID = "85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741"

data class Tokens(val accessToken: String, val idToken: String, val expiresIn: Long)

data class Offer(val offerId: String, val itemId: String, val costVp: Int)

data class Storefront(val offers: List<Offer>, val remainingSeconds: Long)

internal val json = Json { ignoreUnknownKeys = true }

/** Lee access_token, id_token y expires_in del fragmento de la URL de redirección de Riot. */
fun parseTokens(url: String): Tokens? {
    val fragment = url.substringAfter('#', missingDelimiterValue = "")
    if (fragment.isEmpty()) return null
    val params = fragment.split('&').mapNotNull {
        val i = it.indexOf('=')
        if (i <= 0) null else it.substring(0, i) to it.substring(i + 1)
    }.toMap()
    val access = params["access_token"] ?: return null
    val id = params["id_token"] ?: return null
    val expires = params["expires_in"]?.toLongOrNull() ?: 3600L
    return Tokens(access, id, expires)
}

/** Región (affinity) → shard del servidor de la tienda. Latinoamérica y Brasil usan el de Norteamérica. */
fun shardFor(region: String): String = when (region.lowercase()) {
    "latam", "br", "na" -> "na"
    "pbe" -> "pbe"
    else -> region.lowercase()
}

/** Lee la respuesta de /store/v3/storefront. */
fun parseStorefront(body: String): Storefront {
    val root = json.parseToJsonElement(body).jsonObject
    val panel = root["SkinsPanelLayout"]!!.jsonObject
    val offers = panel["SingleItemStoreOffers"]!!.jsonArray.map { el ->
        val o = el.jsonObject
        val cost = o["Cost"]?.jsonObject?.get(VP_CURRENCY_ID)?.jsonPrimitive?.int ?: 0
        val item = o["Rewards"]?.jsonArray?.firstOrNull()?.jsonObject?.get("ItemID")?.jsonPrimitive?.content
            ?: o["OfferID"]!!.jsonPrimitive.content
        Offer(
            offerId = o["OfferID"]!!.jsonPrimitive.content,
            itemId = item,
            costVp = cost,
        )
    }
    val remaining = panel["SingleItemOffersRemainingDurationInSeconds"]?.jsonPrimitive?.long ?: 0L
    // Sin duración no se puede saber de qué día es la tienda: mejor fallar que sobrescribir otro día.
    require(remaining > 0) { "La tienda no trae la duración restante" }
    return Storefront(offers, remaining)
}
