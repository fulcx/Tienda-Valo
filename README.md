# Tienda Valo

App Android para ver la tienda diaria de Valorant y guardar un historial de tiendas anteriores.

> App no oficial. Riot Games no la respalda ni patrocina. Usa la API interna del juego, que Riot puede cambiar sin aviso.

## Qué hace
- **Hoy:** Las 4 skins de tu tienda, con imagen, nombre, precio en VP y el tiempo que falta para el cambio.
- **Historial:** Cada día se guarda solo (cerca de las 21:15 en Chile, después del cambio de tienda). Toca un día para ver esa tienda.
- **Notificación:** Te avisa cuando hay tienda nueva y cuando tienes que volver a iniciar sesión.

## Privacidad
- Inicias sesión en la página oficial de Riot. La app no ve ni guarda tu contraseña.
- Solo guarda la sesión, cifrada con el Keystore de Android, y el historial, todo en tu teléfono.
- Solo se conecta a servidores de Riot y a valorant-api.com (nombres e imágenes de skins).

## Instalar
1. Descarga `TiendaValo.apk` desde la sección **Releases** del repositorio (versión `latest`).
2. Ábrelo en el teléfono. Android pedirá permitir "instalar apps desconocidas" para esa app (Chrome, WhatsApp, Archivos). Acéptalo.
3. Abre Tienda Valo, inicia sesión y permite las notificaciones.

Para pasársela a un amigo, envíale el mismo archivo APK. Cada uno entra con su propia cuenta.

## Compilar
Cada `push` a `main` compila el APK en GitHub Actions y lo publica en Releases.
En local: abre la carpeta en Android Studio y presiona ▶, o ejecuta `gradlew assembleDebug`.

### Firma
El APK de Releases se firma con la clave guardada en los secretos del repo (`KEYSTORE_B64`, `KEYSTORE_PASSWORD`).
Siempre se debe usar la misma clave: si cambia, Android no deja actualizar la app sin desinstalarla.
Guarda una copia de `release.jks` y su contraseña fuera del repo.

## Si deja de funcionar
Lo más probable es que Riot haya cambiado algo en su login o en la tienda. Los endpoints están en
`app/src/main/java/cl/tiendavalo/riot/RiotClient.kt`.
