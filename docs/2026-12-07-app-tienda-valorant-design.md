# App Tienda Valorant (Android): diseño

## Intención
App Android simple para ver la tienda diaria de Valorant sin abrir el juego y guardar un historial de tiendas para revisar días anteriores. Es para el usuario y algunos amigos. Cada uno la instala en su teléfono y entra con su propia cuenta.

## Objetivos
- Ver las 4 skins de la tienda de hoy, con imagen, nombre y precio en VP, y el tiempo que falta para el cambio.
- Guardar automáticamente la tienda de cada día, aunque no se abra la app.
- Ver el historial por fecha y abrir la tienda de cualquier día anterior.
- Compartirla como APK, sin Play Store.

## No objetivos (por ahora)
- iPhone.
- Varias cuentas en el mismo teléfono.
- Mercado nocturno, bundles y accesorios (posible extra más adelante).
- Comprar desde la app.

## Anti-objetivos
- Guardar la contraseña de Riot.
- Enviar datos a cualquier servidor que no sea Riot o valorant-api.com.

## Restricciones
- Riot no tiene API oficial para la tienda: se usa la API interna no oficial, que puede cambiar sin aviso.
- El login se hace en la página real de Riot dentro de un WebView. Se guardan las cookies de sesión para renovar el token. Cuando caducan, se pide iniciar sesión otra vez.

## Enfoques considerados
1. **Kotlin nativo (elegido):** Herramientas oficiales de Android, revisión diaria en segundo plano confiable, APK compartido directo.
2. Flutter: Serviría para iPhone, pero el usuario no lo necesita y el segundo plano es menos confiable.
3. Bot o servidor central: Descartado, porque obligaría a guardar las sesiones de los amigos en un servidor.

## Cómo se construye (decisiones de Claude)
- Kotlin + Jetpack Compose, minSdk 26.
- Login: WebView con la página de autorización de Riot, captura del access_token desde la redirección, cookies guardadas cifradas.
- Datos de skins (nombre, imagen, precio): valorant-api.com, guardados en caché.
- Historial: base de datos local Room (una fila por día con las ofertas).
- Revisión diaria: WorkManager poco después del reinicio de la tienda, con notificación opcional "Tu tienda de hoy".
- Pantallas: Login, Tienda de hoy, Historial, Detalle de un día. Interfaz en español.

## Queda para la implementación
- Endpoints exactos y cabeceras vigentes de la API interna (verificar al planificar).
- Compilación: Android Studio en el PC del usuario o un workflow de GitHub Actions que genere el APK.
