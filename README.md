# Registro del Dispositivo — app Android

App mínima, sin internet y sin dependencias raras, para registrar
el estado general del dispositivo: intents, dispositivo, red y logs.
Solo diagnóstico, en tu propio teléfono. Sin root, sin explotación,
sin deauth, sin rogue AP, sin MITM y sin payloads.

## Qué registra

**Intents** — cada vez que eliges esta app como destino en Compartir
o Abrir con, guarda y muestra: fecha y hora, acción (`ACTION_VIEW`,
`ACTION_SEND`, etc.), URI de datos, esquema, tipo MIME, categorías,
flags, paquete que llama / referrer, todos los extras con su tipo y
valor, y `ClipData` si viene. Se guarda en `intent-log.txt` y se
puede compartir, copiar, reenviar o borrar.

**Dispositivo** — modelo, fabricante, marca, dispositivo, producto,
versión de Android y SDK, RAM total y disponible, almacenamiento
interno total y libre, batería (nivel, estado, tipo de carga y
temperatura si el sistema la reporta).

**Red** — transporte activo (WiFi, móvil, Ethernet, VPN), si la red
tiene internet y está validada, y si hay WiFi conectada: SSID, BSSID,
IP, RSSI, velocidad de enlace y frecuencia.

**Logcat propio** — las últimas 150 líneas de `logcat` filtradas por
el PID de la propia app (`logcat -d --pid <pid>`). Sin `READ_LOGS`
y sin root.

**Exportar todo** — un botón junta dispositivo + red + intents +
logcat en un solo texto con fecha, lo guarda en `device-log.txt`
y lo comparte.

## Qué NO registra

- Los intents explícitos dirigidos a otra app concreta.
- Las llamadas internas de Termux:API. Esas no pasan por el
  selector de Android, van directas a `com.termux.api`, así que
  ninguna app de este tipo las ve. Esta app no arregla el escaneo
  WiFi de Termux: para eso siguen teniendo que ser Termux y
  Termux:API los dos de F-Droid, con la misma firma.
- Logs de otras apps: sin ADB o root, Android no los entrega.
  `logcat -d` sin permisos solo muestra los logs del propio PID.
- Sin el permiso de ubicación, Android no revela el SSID de la
  WiFi. La app lo pide al actualizar la sección Red; sin él,
  muestra el resto de la red pero no el SSID.

## Permisos

Solo lectura / diagnóstico: `ACCESS_WIFI_STATE`,
`ACCESS_NETWORK_STATE`, `ACCESS_FINE_LOCATION` (solo para el SSID)
y `QUERY_ALL_PACKAGES` (para listar actividades que coinciden).
Nada de internet, nada de cuentas, nada en segundo plano.

## Cómo compilarla

El build oficial es GitHub Actions (`.github/workflows/android.yml`):
cada push a `main` compila el APK debug con JDK 17 y Gradle 8.5,
y lo sube como artifact. Cada tag `v*` crea además un Release
con el APK.

En local, con Android Studio:

1. Abre Android Studio > Open > esta carpeta.
2. Deja que sincronice Gradle (necesita internet la primera vez).
3. Conecta el teléfono por USB con depuración USB, o usa
   Build > Build App Bundle(s) / APK(s) > Build APK(s).
4. Instala el APK en el teléfono.

Requisitos: Android Studio Hedgehog o más reciente, JDK 17,
Android SDK 34. `minSdk 24` (Android 7.0), `targetSdk 34`,
AGP 8.5.2, Kotlin 1.9.24, Gradle 8.5.

## Cómo usarla

1. Ábrela: verás Dispositivo, Red y Logcat, con botones para
   actualizar y para exportar todo.
2. En cualquier app, usa Compartir o abre un archivo / enlace
   con "Abrir con" y elige **Registro del Dispositivo**.
3. Verás el detalle completo del intent y quedará guardado
   en el historial.
4. **Exportar todo** junta las cuatro secciones en un solo
   archivo que puedes compartir.

## Archivos

- `app/src/main/AndroidManifest.xml` — activity, intent-filters y permisos
- `app/src/main/java/com/frijol/intentlog/MainActivity.kt` — toda la lógica
- `app/src/main/res/layout/activity_main.xml` — pantalla
- `app/build.gradle.kts`, `build.gradle.kts`, `settings.gradle.kts`
- `.github/workflows/android.yml` — build en Actions
