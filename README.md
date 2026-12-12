# MultiServ

App Android para vendedores de suscripciones digitales (ChatGPT, Claude, Spotify, Netflix…). Funciona 100 % sin internet.

- **Mensajes:** mensajes predeterminados por producto, con imágenes, listos para copiar y pegar en WhatsApp. Variables `{cliente}`, `{producto}` y `{fecha_fin}`.
- **Ventas:** registro de ventas con aviso **2 días antes** del vencimiento (y el mismo día) a las 9:00 a. m., con acciones *Renovar*, *Copiar mensaje* y *Más tarde* desde la notificación.
- **Respaldo:** exportar e importar un `.zip` con la base de datos, las imágenes y los ajustes.

## Instalar

1. Descarga [`MultiServ.apk`](MultiServ.apk) en tu Android.
2. Ábrelo. Si Android lo bloquea, toca **Configuración** y activa **Permitir de esta fuente** (instalar apps desconocidas) para tu navegador o administrador de archivos.
3. Toca **Instalar**. La primera vez, la app te pide permitir notificaciones, alarmas exactas y batería sin restricciones.

## Compilar

No usa Gradle ni librerías de Google (AndroidX): solo el SDK de Android y Kotlin, compilados con `build.sh` (aapt2 → kotlinc → R8 → zipalign → apksigner).

Requisitos: JDK 17+, Android SDK con `platforms;android-35` y `build-tools` 35 o superior, y `kotlinc` 2.x.

```bash
ANDROID_HOME=~/android-sdk KOTLINC=~/kotlinc/bin/kotlinc ./build.sh   # genera MultiServ.apk
KOTLINC=~/kotlinc/bin/kotlinc ./test.sh                                # pruebas de fechas y recordatorios
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk` y se copia a `MultiServ.apk`. Se firma con la clave de depuración `keystore/debug.keystore` (contraseña `android`). Esa clave debe ser siempre la misma para poder instalar actualizaciones encima.

## Estructura

| Archivo | Contenido |
|---|---|
| `Model.kt` | Modelo de datos, fechas, estados y plan de recordatorios (lógica pura, con pruebas) |
| `Db.kt` | SQLite: productos, mensajes, imágenes, ventas, renovaciones |
| `Reminders.kt` | AlarmManager exacto, notificaciones, receptores de arranque y cambio de hora, job diario de respaldo |
| `Images.kt` | Imágenes en `filesDir/images`, proveedor de contenido para copiar y compartir |
| `Backup.kt` | Exportar e importar la copia `.zip` |
| `Ui.kt`, `Widgets.kt` | Estilo MultiServ: tarjetas, píldoras, chips, divisores punteados, menús, diálogos |
| `*Activity.kt` | Pantallas |

`brand/` guarda los recursos de marca originales y `CLAUDE.md` la especificación.
