# App Android MultiServ — instrucciones para Claude Code

Construye una app Android nativa llamada **MultiServ** y genera el `.apk` instalable (debug firmado). Todo el texto de la app va en **español (Perú)**. Funciona 100 % sin internet.

## Objetivo

Herramienta personal para un vendedor de suscripciones digitales (ChatGPT, Claude, Spotify, Netflix, etc.). Tiene dos funciones:

1. Guardar **mensajes predeterminados por producto** (con imágenes) para copiarlos rápido y pegarlos en WhatsApp.
2. Registrar **ventas** y **avisar 2 días antes** de que venza la membresía de cada cliente, con opción de renovar.

## Stack

- Kotlin, Jetpack Compose (Material 3, tema propio), minSdk 26, targetSdk 35.
- Room para la base de datos. DataStore para ajustes.
- AlarmManager (alarmas exactas) para recordatorios, con WorkManager como respaldo diario. Reprogramar en `BOOT_COMPLETED`.
- Imágenes: guardarlas copiadas en el almacenamiento interno de la app (`filesDir/images/`). Compartir con `FileProvider`.
- Selector de fotos con `PickVisualMedia` (no pedir permisos de galería).
- Sin Firebase, sin analítica, sin cuentas.

## Estilo MultiServ (obligatorio)

Estilo minimalista, de línea, cálido y amigable. Tipografía **Outfit** (incluir los .ttf en `res/font`; si no puedes descargarlos, usa Google Fonts descargables o la sans-serif geométrica más cercana).

| Uso | Color |
|---|---|
| Fondo de pantallas | Crema `#F3E2D0` |
| Superficie de tarjetas | `#F8EDE0` |
| Trazo, texto y botones principales | Carbón `#222222` |
| Texto secundario | `#5B4A3B` |
| Acento / chips / íconos en círculo | Arena `#EBCFB0` |
| Divisores punteados | `#D9B896` |
| Alerta (vence pronto) | Carbón sobre arena, nunca rojo saturado |

Reglas:
- Tarjetas con borde carbón de 2–3 dp y esquinas de 24–32 dp. Sin sombras ni degradados.
- Íconos de línea, trazo uniforme redondeado (Material Symbols "Outlined", peso 400, o SVG propios). Sin emojis.
- Los íconos de cada tarjeta van dentro de un círculo arena.
- Divisores entre filas con línea punteada.
- Botón principal: carbón con texto crema, forma de píldora. Botón secundario: borde carbón, fondo transparente.
- Contraste de texto mínimo 4.5:1. Áreas táctiles de al menos 48 dp.
- Los recursos de marca están en la carpeta `assets/`: `isotipo.png` (logo MS transparente), `ilustracion.jpg` (personaje, úsalo en la pantalla de inicio y en estados vacíos), `logo.jpg` (logo completo, referencia), y `guia_de_estilo.md`. Genera el ícono de la app (adaptive icon) con el isotipo sobre fondo crema.

## Navegación

Barra inferior con 2 pestañas: **Mensajes** y **Ventas**. Al centro, un botón **+** (píldora carbón) que abre **Añadir venta**. Encabezado con isotipo + "MultiServ".

## Pestaña Mensajes

Estructura: **Producto → Mensajes**.

- Lista de productos en tarjetas con ícono en círculo arena. Precargar estos productos (editables, se pueden añadir, renombrar y eliminar): ChatGPT, Claude, Spotify, Apple Music, Netflix, Disney+, Prime Video, YouTube Premium, HBO Max, Crunchyroll, Canva, Guía streaming, Recargas de videojuegos.
- Al entrar a un producto se ven sus **mensajes**: tarjeta con título (nombre del mensaje), vista previa del texto y miniaturas de imágenes.
- Botón **+ Nuevo mensaje** dentro del producto.
- Cada mensaje permite: **Editar** (texto), **Renombrar** (título), **Copiar** (texto al portapapeles, con aviso "Copiado") y **Eliminar** (con confirmación). Deja un botón visible de **Copiar** en la tarjeta y el resto en el menú de tres puntos (⋮).
- **Imágenes por mensaje:** se pueden añadir varias desde la galería. Cada imagen tiene su menú de tres puntos con: **Copiar imagen** (al portapapeles como URI con `FileProvider` para que se pueda pegar en WhatsApp), **Cambiar imagen** (reemplaza por otra de la galería), **Compartir** y **Eliminar**.
- Soporta variables en el texto: `{cliente}`, `{producto}`, `{fecha_fin}`. Al copiar desde una venta, se reemplazan por los datos reales. Si se copia desde la pestaña Mensajes, se dejan tal cual.
- Precargar un mensaje de ejemplo "Renovación" por producto: "Hola {cliente}, tu {producto} vence el {fecha_fin}. ¿Deseas renovar?"
- Buscador por nombre de mensaje.

## Pestaña Ventas

Lista de ventas ordenada por fecha de vencimiento más próxima. Cada tarjeta muestra: nombre del cliente, producto, duración, fecha de inicio y fin, y un chip con el estado: "Activa · faltan N días", "Vence hoy", "Vence en 2 días" (arena destacado) o "Vencida".

Filtros en chips: Todas, Por vencer (≤ 2 días), Activas, Vencidas. Buscador por cliente.

Acciones por venta (menú ⋮ y deslizar): **Renovar**, **Copiar mensaje de renovación** (usa el mensaje "Renovación" del producto con variables), **Editar**, **Eliminar** (con confirmación).

### Añadir venta (+)

Pantalla o bottom sheet con estos campos:
1. **Nombre del cliente** (texto, obligatorio).
2. **Producto brindado** (selector con los productos de la app, o texto libre).
3. **Duración**: número + unidad (horas, días, meses, años), con atajos rápidos (24 horas, 1 mes, 2 meses, 3 meses, 6 meses, 12 meses, 2 años).
4. **Fecha de inicio** (por defecto hoy; editable).
5. Se calcula y muestra la **fecha de fin** automáticamente.
6. Notas (opcional).

Botón "Guardar venta". Al guardar se programa el recordatorio.

## Recordatorios (función clave)

- Programar una notificación **2 días antes de la fecha de fin**, a las **9:00 a. m. hora local**.
- Si la venta dura 2 días o menos (o ese momento ya pasó), avisar de inmediato al guardar y/o el mismo día a las 9:00 a. m., y de nuevo el día de vencimiento.
- Texto: "{cliente} — {producto} vence el {fecha}. ¿Deseas renovar?"
- La notificación tiene 3 acciones:
  - **Renovar**: abre la app en el diálogo de renovación de esa venta.
  - **Copiar mensaje**: copia el mensaje de renovación ya con los datos del cliente.
  - **Más tarde**: reprograma para unas horas después.
- Renovar: pedir la nueva duración y desde cuándo contar (por defecto, desde la fecha de fin actual si aún está vigente; si ya venció, desde hoy). Al confirmar se actualiza la fecha de fin, se cancela el recordatorio anterior y se programa uno nuevo. Guardar historial de renovaciones por venta.
- Si el vendedor marca "No renueva", la venta pasa a "Finalizada" y no vuelve a avisar.
- Permisos: pedir `POST_NOTIFICATIONS` (Android 13+) con una pantalla explicativa en estilo MultiServ. Usar `USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` (es app de uso personal, no de Play Store). Pedir que la app quede **sin restricciones de batería** y explicar por qué. Declarar `RECEIVE_BOOT_COMPLETED` y reprogramar todo al reiniciar el teléfono, al cambiar la hora o la zona horaria.
- Canal de notificaciones "Vencimientos" con importancia alta.

## Modelo de datos (Room)

- `Product(id, name, iconKey, sortOrder)`
- `Template(id, productId, title, body, createdAt, updatedAt)`
- `TemplateImage(id, templateId, filePath, sortOrder)`
- `Sale(id, clientName, productName, durationValue, durationUnit, startDate, endDate, notes, status, reminderAt)`
- `Renewal(id, saleId, previousEnd, newEnd, renewedAt)`

Guardar fechas como epoch en millis. Usar `java.time`.

## Respaldo

Pantalla de ajustes (ícono de engranaje) con: **Exportar copia de seguridad** (un .zip con la base de datos y las imágenes) e **Importar copia**, para no perder datos al cambiar de teléfono. También un interruptor para activar o desactivar los recordatorios y la hora del aviso.

## Entrega

1. Crea el proyecto Gradle (Kotlin DSL) en la carpeta del proyecto, con `applicationId = "pe.multiserv.app"`.
2. Compila con `./gradlew assembleDebug` y deja el APK en `app/build/outputs/apk/debug/app-debug.apk`. Cópialo también a la raíz como `MultiServ.apk`.
3. Si no hay Android SDK instalado, indícame cómo instalarlo (Android Studio o `cmdline-tools`) y continúa.
4. Prueba en un emulador o dispositivo: crear mensaje, editar, renombrar, copiar, eliminar, añadir imagen, cambiar imagen desde el menú ⋮, copiar imagen y pegarla en otra app; añadir una venta con vencimiento en 2 días y comprobar que llega la notificación y que "Renovar" funciona (para probar, permite un modo de depuración que adelante el reloj o cree un recordatorio en 1 minuto).
5. Explícame al final, en pocas líneas, cómo instalar el APK en mi Android (activar "instalar apps desconocidas").

## Nota para el modelo

Es un proyecto grande y de varios pasos: planifica primero (estructura de módulos, esquema de Room, flujo de alarmas), luego construye por etapas y verifica que compile después de cada una. Usa tu modelo y nivel de razonamiento más altos.
