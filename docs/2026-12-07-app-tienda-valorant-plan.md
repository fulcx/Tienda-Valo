# App Tienda Valorant: plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** App Android que muestra la tienda diaria de Valorant del usuario y guarda un historial local por día.

**Architecture:** Una sola app (módulo `app`). Capa `riot` (login por WebView, tokens, tienda), capa `content` (datos de skins de valorant-api.com), capa `db` (Room), un `StoreRepository` que une todo, un `DailyStoreWorker` de WorkManager y cuatro pantallas Compose.

**Tech Stack:** Kotlin 2.0.21, AGP 8.7.3, Jetpack Compose (BOM 2024.12.01), Room 2.6.1 + KSP, WorkManager 2.10.0, OkHttp 4.12.0, kotlinx.serialization 1.7.3, Coil 2.7.0, Navigation Compose 2.8.5. compileSdk 35, minSdk 26.

**Spec:** `docs/2026-12-07-app-tienda-valorant-design.md`

## Global Constraints
- Paquete: `cl.tiendavalo`. Nombre visible: "Tienda Valo". Interfaz en español.
- Nunca se pide ni se guarda la contraseña. Solo se guardan cookies de sesión de `auth.riotgames.com`, cifradas con Android Keystore.
- Solo se habla con `*.riotgames.com`, `*.a.pvp.net` y `valorant-api.com`.
- No hay compilador en el entorno de Claude: los tests y la compilación se verifican en Android Studio del usuario (`gradlew test`, `gradlew assembleDebug`).

## Endpoints (API interna no oficial, verificar si fallan)
- Login WebView: `https://auth.riotgames.com/authorize?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in&client_id=play-valorant-web-prod&response_type=token%20id_token&nonce=1&scope=account%20openid`. Al redirigir a `playvalorant.com/opt_in#access_token=…&id_token=…&expires_in=…` se capturan tokens y cookies.
- Reautenticación: mismo URL con las cookies guardadas, sin seguir redirecciones. El header `Location` trae los tokens. Si no los trae, la sesión caducó.
- Entitlements: `POST https://entitlements.auth.riotgames.com/api/token/v1` (body `{}`) → `entitlements_token`.
- PUUID: `GET https://auth.riotgames.com/userinfo` → `sub`.
- Región: `PUT https://riot-geo.pas.si.riotgames.com/pas/v1/product/valorant` body `{"id_token": …}` → `affinities.live`.
- Versión cliente: `GET https://valorant-api.com/v1/version` → `data.riotClientVersion`.
- Tienda: `POST https://pd.{shard}.a.pvp.net/store/v3/storefront/{puuid}` body `{}`, headers `Authorization: Bearer`, `X-Riot-Entitlements-JWT`, `X-Riot-ClientVersion`, `X-Riot-ClientPlatform` (base64 del JSON de plataforma PC estándar). Usar `SkinsPanelLayout.SingleItemStoreOffers[].{OfferID, Cost["85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741"], Rewards[0].ItemID}` y `SingleItemOffersRemainingDurationInSeconds`.
- Skin: `GET https://valorant-api.com/v1/weapons/skinlevels/{itemId}?language=es-MX` → `displayName`, `displayIcon`. Si falla, buscar en `/v1/weapons/skins` el skin cuyo `levels[0].uuid` coincide, para obtener el `contentTierUuid`.

## Review Focus
1. Sesión caducada durante la revisión en segundo plano: el worker no debe fallar en bucle, debe marcar "sesión caducada" y notificar una vez.
2. Abrir la app dos veces el mismo día: no se duplica el día en el historial (clave = fecha de la tienda en UTC).
3. Sin internet: la pantalla de hoy muestra la última tienda guardada y un aviso, no un error vacío.
4. Región latam o br: se mapea al shard `na`.
5. Skin sin datos en valorant-api (skin nueva): se muestra el ItemID con imagen genérica, no se cae.

---

### Task 1: Proyecto base que compila
**Files:** `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `gradle/wrapper/*`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/cl/tiendavalo/MainActivity.kt`, `ui/theme/Theme.kt`, recursos.
- [ ] Crear el proyecto con las versiones de Tech Stack y permisos `INTERNET`, `POST_NOTIFICATIONS`.
- [ ] `MainActivity` muestra "Tienda Valo".
- [ ] Verificar: `gradlew assembleDebug` → BUILD SUCCESSFUL.

### Task 2: Lógica pura de Riot (con tests)
**Files:** `riot/TokenParser.kt`, `riot/Shards.kt`, `riot/StorefrontParser.kt`, tests en `app/src/test/…`.
**Produces:** `parseTokens(url: String): Tokens?` (`Tokens(accessToken, idToken, expiresIn: Long)`), `shardFor(region: String): String`, `parseStorefront(json: String): Storefront` (`Storefront(offers: List<Offer>, remainingSeconds: Long)`, `Offer(offerId, itemId, costVp: Int)`).
- [ ] Tests: `parseTokens` con URL de fragmento válida devuelve los tres valores y con URL sin token devuelve null. `shardFor("latam") == "na"`, `shardFor("br") == "na"`, `shardFor("eu") == "eu"`, `shardFor("ap") == "ap"`, `shardFor("kr") == "kr"`. `parseStorefront` con un JSON de ejemplo de 4 ofertas devuelve 4 `Offer` con costo VP y segundos restantes.
- [ ] Implementar y verificar con `gradlew test`.

### Task 3: Cliente Riot y sesión cifrada
**Files:** `riot/CookieVault.kt`, `riot/RiotClient.kt`.
**Consumes:** Task 2. **Produces:** `CookieVault.save(cookies: String)`, `load(): String?`, `clear()`. `RiotClient.fetchStorefront(): Result<Storefront>` que hace reauth → entitlements → userinfo → región → tienda. Error tipado `SessionExpired`.
- [ ] Implementar con OkHttp (`followRedirects(false)` para reauth). Cachear PUUID y shard en preferencias.

### Task 4: Datos de skins
**Files:** `content/SkinCatalog.kt`.
**Produces:** `SkinCatalog.get(itemId: String): SkinInfo` (`SkinInfo(name, iconUrl?)`), con caché en Room.
- [ ] Si valorant-api no responde o no conoce la skin, devolver `SkinInfo("Skin desconocida", null)`.

### Task 5: Historial en Room + repositorio (con tests)
**Files:** `db/AppDatabase.kt`, `db/StoreDayEntity.kt`, `db/StoreOfferEntity.kt`, `db/SkinEntity.kt`, `db/StoreDao.kt`, `data/StoreRepository.kt`, test instrumentado o con Robolectric no (YAGNI): test unitario de `storeDateFor(nowUtc, remainingSeconds): LocalDate`.
**Produces:** `StoreRepository.refresh(): RefreshResult` (`Ok(day)`, `SessionExpired`, `Offline(lastDay?)`), `observeHistory(): Flow<List<StoreDaySummary>>`, `observeDay(date: LocalDate): Flow<StoreDayDetail?>`.
- [ ] Clave primaria del día = fecha UTC de inicio de la tienda (`storeDateFor`). Insertar con `REPLACE` para no duplicar.
- [ ] Test: dos llamadas el mismo día producen una sola fila (DAO en memoria) y `storeDateFor` calcula bien cerca de las 00:00 UTC.

### Task 6: Revisión diaria
**Files:** `work/DailyStoreWorker.kt`, `work/Scheduler.kt`, `work/Notifications.kt`.
- [ ] `PeriodicWorkRequest` cada 24 h, con red requerida, programada para ~00:15 UTC (21:15 hora de Chile en verano). `KEEP` para no reprogramar.
- [ ] `SessionExpired` → notificación "Vuelve a iniciar sesión" una vez y `Result.success()`. Sin red → `Result.retry()`.
- [ ] Al guardar tienda nueva → notificación "Tu tienda de hoy" con los nombres.

### Task 7: Pantallas
**Files:** `ui/LoginScreen.kt`, `ui/TodayScreen.kt`, `ui/HistoryScreen.kt`, `ui/DayDetailScreen.kt`, `ui/AppNav.kt`, `ui/StoreViewModel.kt`.
- [ ] Login: WebView con el URL de login. Al detectar `playvalorant.com/opt_in` leer `CookieManager.getCookie("https://auth.riotgames.com")`, guardar en `CookieVault`, navegar a Hoy.
- [ ] Hoy: 4 tarjetas (imagen, nombre, VP), contador al reinicio, botón actualizar, aviso si está sin conexión o la sesión caducó.
- [ ] Historial: lista por fecha (más reciente primero) → Detalle del día con las 4 tarjetas.
- [ ] Menú: cerrar sesión (borra cookies y caché de WebView, conserva historial).
- [ ] Verificar en teléfono: login, ver tienda, historial con un día guardado.

### Task 8: APK para compartir
- [ ] README en español: abrir en Android Studio, compilar, generar APK firmado (Build → Generate Signed APK), instalar en otro teléfono permitiendo "orígenes desconocidos".
