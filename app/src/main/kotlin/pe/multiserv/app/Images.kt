package pe.multiserv.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.util.UUID

/** Imágenes guardadas en filesDir/images; en la base se guarda la ruta relativa "images/xxx.jpg". */
object Images {
    const val AUTHORITY = "pe.multiserv.app.images"
    const val DIR = "images"

    fun dir(ctx: Context) = File(ctx.filesDir, DIR).apply { mkdirs() }

    fun file(ctx: Context, relPath: String) = File(ctx.filesDir, relPath)

    fun uri(relPath: String): Uri = Uri.parse("content://$AUTHORITY/$relPath")

    /** Copia la imagen elegida al almacenamiento interno de la app y devuelve la ruta relativa. */
    fun import(ctx: Context, source: Uri): String? = runCatching {
        val mime = ctx.contentResolver.getType(source) ?: "image/jpeg"
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            ?.takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif") } ?: "jpg"
        val name = "${UUID.randomUUID()}.$ext"
        val out = File(dir(ctx), name)
        ctx.contentResolver.openInputStream(source)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
        "$DIR/$name"
    }.getOrNull()

    fun delete(ctx: Context, relPath: String) {
        val f = file(ctx, relPath)
        if (f.canonicalPath.startsWith(dir(ctx).canonicalPath)) f.delete()
    }

    /** Miniatura reducida para listas (evita cargar fotos enormes en memoria). */
    fun thumbnail(ctx: Context, relPath: String, sizePx: Int): Bitmap? = runCatching {
        val f = file(ctx, relPath)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    fun mime(relPath: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(relPath.substringAfterLast('.', "jpg").lowercase()) ?: "image/jpeg"

    /** Copia la imagen al portapapeles como URI de contenido (se puede pegar en WhatsApp). */
    fun copyToClipboard(act: Activity, relPath: String) {
        val cm = act.getSystemService(ClipboardManager::class.java)
        val uri = uri(relPath)
        val clip = ClipData("Imagen MultiServ", arrayOf(mime(relPath)), ClipData.Item(uri))
        cm.setPrimaryClip(clip)
        Ui.toast(act, "Imagen copiada")
    }

    fun share(act: Activity, relPath: String) {
        val uri = uri(relPath)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime(relPath)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        act.startActivity(Intent.createChooser(send, "Compartir imagen"))
    }

    /** Selector de fotos del sistema (sin pedir permisos de galería). */
    fun pickIntent(multiple: Boolean): Intent {
        val photoPicker = Build.VERSION.SDK_INT >= 33 ||
            (Build.VERSION.SDK_INT >= 30 && android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2)
        return if (photoPicker) {
            Intent(MediaStore.ACTION_PICK_IMAGES).apply {
                type = "image/*"
                if (multiple) putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 20)
            }
        } else {
            Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
            }
        }
    }

    fun pickedUris(data: Intent?): List<Uri> {
        if (data == null) return emptyList()
        val clip = data.clipData
        if (clip != null && clip.itemCount > 0) return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        return listOfNotNull(data.data)
    }
}

/** Proveedor de archivos propio (equivalente a FileProvider) para compartir y copiar imágenes. */
class ImageProvider : ContentProvider() {
    override fun onCreate() = true

    private fun fileFor(uri: Uri): File {
        val ctx = context!!
        val rel = uri.path?.trimStart('/') ?: throw SecurityException("Ruta inválida")
        val f = File(ctx.filesDir, rel).canonicalFile
        val base = Images.dir(ctx).canonicalFile
        if (!f.path.startsWith(base.path + File.separator)) throw SecurityException("Ruta no permitida")
        return f
    }

    override fun getType(uri: Uri): String = Images.mime(uri.lastPathSegment ?: "")

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(fileFor(uri), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val f = fileFor(uri)
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val row = cols.map {
            when (it) {
                OpenableColumns.DISPLAY_NAME -> f.name
                OpenableColumns.SIZE -> f.length()
                MediaStore.MediaColumns.MIME_TYPE -> Images.mime(f.name)
                else -> null
            }
        }
        return MatrixCursor(cols, 1).apply { addRow(row) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}

object Icons {
    /** Íconos de línea disponibles para los productos. */
    val all = linkedMapOf(
        "ai" to R.drawable.ic_ai,
        "spark" to R.drawable.ic_spark,
        "headphones" to R.drawable.ic_headphones,
        "music" to R.drawable.ic_music,
        "video" to R.drawable.ic_video,
        "star" to R.drawable.ic_star,
        "box" to R.drawable.ic_box,
        "play" to R.drawable.ic_play,
        "tv" to R.drawable.ic_tv,
        "layers" to R.drawable.ic_layers,
        "brush" to R.drawable.ic_brush,
        "book" to R.drawable.ic_book,
        "game" to R.drawable.ic_game,
        "cloud" to R.drawable.ic_cloud,
        "cart" to R.drawable.ic_cart,
        "chat" to R.drawable.ic_chat,
    )

    fun of(key: String) = all[key] ?: R.drawable.ic_cart

    /** Ícono sugerido según el nombre de un producto nuevo. */
    fun guess(name: String): String {
        val n = name.lowercase()
        return when {
            "gpt" in n || "gemini" in n || "copilot" in n || "ia" == n -> "ai"
            "claude" in n -> "spark"
            "spotify" in n || "deezer" in n -> "headphones"
            "music" in n || "música" in n -> "music"
            "youtube" in n -> "play"
            "disney" in n || "star" in n -> "star"
            "prime" in n || "amazon" in n -> "box"
            "hbo" in n || "max" in n || "tv" in n || "iptv" in n -> "tv"
            "netflix" in n || "video" in n || "vix" in n || "paramount" in n -> "video"
            "canva" in n || "adobe" in n || "capcut" in n -> "brush"
            "juego" in n || "game" in n || "free fire" in n || "recarga" in n -> "game"
            "guía" in n || "guia" in n || "curso" in n -> "book"
            "drive" in n || "icloud" in n || "nube" in n -> "cloud"
            else -> "cart"
        }
    }
}
