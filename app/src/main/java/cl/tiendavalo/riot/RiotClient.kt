package cl.tiendavalo.riot

import android.util.Base64
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** La sesión de Riot caducó: hay que volver a iniciar sesión en la app. */
class SessionExpiredException : Exception("La sesión de Riot caducó")

/**
 * Habla con la API interna (no oficial) de Riot. Solo lectura: obtiene la tienda diaria.
 * Flujo: cookies → access/id token → entitlements → PUUID → región → tienda.
 */
class RiotClient(
    private val vault: CookieVault,
    private val http: OkHttpClient = defaultHttp,
) {

    suspend fun fetchStorefront(): Storefront = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val tokens = reauth()
        val entitlements = entitlementsToken(tokens.accessToken)
        val puuid = vault.puuid ?: userPuuid(tokens.accessToken).also { vault.puuid = it }
        val shard = vault.shard ?: shardFor(region(tokens)).also { vault.shard = it }
        val version = clientVersion()

        val req = Request.Builder()
            .url("https://pd.$shard.a.pvp.net/store/v3/storefront/$puuid")
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("X-Riot-Entitlements-JWT", entitlements)
            .header("X-Riot-ClientVersion", version)
            .header("X-Riot-ClientPlatform", CLIENT_PLATFORM)
            .post(EMPTY_JSON)
            .build()
        http.newCall(req).execute().use { r ->
            if (r.code == 400 || r.code == 401 || r.code == 403) throw SessionExpiredException()
            parseStorefront(r.bodyOrThrow())
        }
    }

    /** Usa las cookies guardadas para pedir tokens nuevos sin contraseña. */
    private fun reauth(): Tokens {
        val cookies = vault.load() ?: throw SessionExpiredException()
        val req = Request.Builder()
            .url(LOGIN_URL)
            .header("Cookie", cookies)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        http.newBuilder().followRedirects(false).followSslRedirects(false).build()
            .newCall(req).execute().use { r ->
                val location = r.header("Location").orEmpty()
                // Solo un redirect sin token (vuelve al login) significa sesión caducada.
                // Cualquier otra respuesta (403 de Cloudflare, 429, 5xx) es un problema temporal.
                if (r.code !in 300..399) throw IOException("Riot respondió HTTP ${r.code} al renovar la sesión")
                val tokens = parseTokens(location) ?: throw SessionExpiredException()
                // Riot rota algunas cookies (por ejemplo ssid): guardamos la versión nueva.
                val updated = mergeCookies(cookies, r.headers("Set-Cookie"))
                if (updated != cookies) vault.save(updated)
                return tokens
            }
    }

    private fun entitlementsToken(access: String): String {
        val req = Request.Builder()
            .url("https://entitlements.auth.riotgames.com/api/token/v1")
            .header("Authorization", "Bearer $access")
            .post(EMPTY_JSON)
            .build()
        return http.newCall(req).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw SessionExpiredException()
            json.parseToJsonElement(r.bodyOrThrow()).jsonObject["entitlements_token"]!!.jsonPrimitive.content
        }
    }

    private fun userPuuid(access: String): String {
        val req = Request.Builder()
            .url("https://auth.riotgames.com/userinfo")
            .header("Authorization", "Bearer $access")
            .get()
            .build()
        return http.newCall(req).execute().use { r ->
            json.parseToJsonElement(r.bodyOrThrow()).jsonObject["sub"]!!.jsonPrimitive.content
        }
    }

    private fun region(tokens: Tokens): String {
        val body = """{"id_token":"${tokens.idToken}"}""".toRequestBody(JSON)
        val req = Request.Builder()
            .url("https://riot-geo.pas.si.riotgames.com/pas/v1/product/valorant")
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .put(body)
            .build()
        return http.newCall(req).execute().use { r ->
            val root = json.parseToJsonElement(r.bodyOrThrow()).jsonObject
            root["affinities"]!!.jsonObject["live"]!!.jsonPrimitive.content
        }
    }

    private fun clientVersion(): String {
        val req = Request.Builder().url("https://valorant-api.com/v1/version").get().build()
        return runCatching {
            http.newCall(req).execute().use { r ->
                json.parseToJsonElement(r.bodyOrThrow()).jsonObject["data"]!!
                    .jsonObject["riotClientVersion"]!!.jsonPrimitive.content
            }
        }.getOrDefault(FALLBACK_VERSION)
    }

    private fun Response.bodyOrThrow(): String {
        val text = body?.string().orEmpty()
        if (!isSuccessful) throw IOException("HTTP $code en ${request.url.encodedPath}")
        return text
    }

    companion object {
        const val LOGIN_URL = "https://auth.riotgames.com/authorize" +
            "?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in" +
            "&client_id=play-valorant-web-prod&response_type=token%20id_token&nonce=1&scope=account%20openid"

        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
        private const val FALLBACK_VERSION = "release-11.11-shipping-6-3556814"
        private val JSON = "application/json".toMediaType()
        private val EMPTY_JSON = "{}".toRequestBody(JSON)

        private val CLIENT_PLATFORM: String = Base64.encodeToString(
            """{"platformType":"PC","platformOS":"Windows","platformOSVersion":"10.0.19042.1.256.64bit","platformChipset":"Unknown"}"""
                .toByteArray(),
            Base64.NO_WRAP,
        )

        private val defaultHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}

/** Mezcla una cabecera Cookie ("a=1; b=2") con cabeceras Set-Cookie nuevas. */
fun mergeCookies(current: String, setCookies: List<String>): String {
    val map = LinkedHashMap<String, String>()
    current.split(';').map { it.trim() }.filter { '=' in it }.forEach {
        map[it.substringBefore('=')] = it.substringAfter('=')
    }
    setCookies.forEach { header ->
        val pair = header.substringBefore(';').trim()
        if ('=' in pair) {
            val name = pair.substringBefore('=')
            val value = pair.substringAfter('=')
            if (value.isEmpty()) map.remove(name) else map[name] = value
        }
    }
    return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
}
