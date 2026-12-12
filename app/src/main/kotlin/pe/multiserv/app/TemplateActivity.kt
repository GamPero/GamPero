package pe.multiserv.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

/** Crear o editar un mensaje con sus imágenes. */
class TemplateActivity : Activity() {
    private lateinit var db: Db
    private var templateId = 0L
    private var productId = 0L
    private lateinit var titleInput: EditText
    private lateinit var bodyInput: EditText
    private lateinit var imagesBox: LinearLayout
    private var replacingImageId = 0L
    private var saved = false

    companion object {
        private const val REQ_ADD = 1
        private const val REQ_REPLACE = 2
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this)
        templateId = savedInstanceState?.getLong("template_id") ?: intent.getLongExtra("template_id", 0)
        replacingImageId = savedInstanceState?.getLong("replacing") ?: 0
        val existing = if (templateId > 0) db.template(templateId) else null
        productId = existing?.productId ?: intent.getLongExtra("product_id", 0)
        val product = db.product(productId) ?: run { finish(); return }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Ui.topBar(this, if (existing == null) "Nuevo mensaje" else "Editar mensaje",
            Ui.iconButton(this, R.drawable.ic_copy, "Copiar texto") { copyBody() }))
        val (sv, col) = Ui.scrollColumn(this)
        root.addView(sv, lp(MATCH, 0, 1f))

        col.addView(Ui.secondary(this, product.name, 14f).margins(4, 0, 4, 0))
        col.addView(Ui.label(this, "Nombre del mensaje"))
        titleInput = Ui.input(this, "Ej. Bienvenida, Precios, Renovación", existing?.title ?: "")
        col.addView(titleInput)
        col.addView(Ui.label(this, "Texto"))
        bodyInput = Ui.input(this, "Escribe el mensaje para WhatsApp…", existing?.body ?: "", multiline = true)
        col.addView(bodyInput)
        if (savedInstanceState != null) {
            titleInput.setText(savedInstanceState.getString("title") ?: titleInput.text.toString())
            bodyInput.setText(savedInstanceState.getString("body") ?: bodyInput.text.toString())
        }

        col.addView(Ui.secondary(this, "Variables: se reemplazan al copiar desde una venta", 13f).margins(4, 12, 4, 6))
        val (varScroll, varRow) = Ui.chipRow(this)
        listOf("{cliente}", "{producto}", "{fecha_fin}").forEach { v ->
            varRow.addView(Ui.chip(this, v, false) {
                val start = bodyInput.selectionStart.coerceAtLeast(0)
                val end = bodyInput.selectionEnd.coerceAtLeast(0)
                bodyInput.text.replace(minOf(start, end), maxOf(start, end), v)
                bodyInput.requestFocus()
            })
        }
        col.addView(varScroll)

        col.addView(Ui.sectionTitle(this, "Imágenes"))
        imagesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(imagesBox)
        col.addView(Ui.secondaryButton(this, "Añadir imágenes", R.drawable.ic_image) {
            if (ensureSaved()) startActivityForResult(Images.pickIntent(true), REQ_ADD)
        }.margins(0, 8, 0, 0))
        renderImages()

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(6), dp(16), dp(12))
            addView(Ui.primaryButton(this@TemplateActivity, "Guardar", R.drawable.ic_check) {
                if (ensureSaved()) {
                    saved = true
                    android.widget.Toast.makeText(this@TemplateActivity, "Mensaje guardado", android.widget.Toast.LENGTH_SHORT).show()
                    finish()
                }
            }, lp())
        })
        Ui.setContent(this, root)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("template_id", templateId)
        outState.putLong("replacing", replacingImageId)
        outState.putString("title", titleInput.text.toString())
        outState.putString("body", bodyInput.text.toString())
    }

    /** Guarda automáticamente al salir si es un mensaje ya creado (para no perder cambios). */
    override fun onPause() {
        super.onPause()
        if (!saved && templateId > 0 && ::titleInput.isInitialized) {
            val t = titleInput.text.toString().trim()
            if (t.isNotEmpty()) db.updateTemplate(templateId, t, bodyInput.text.toString())
        }
    }

    /** Crea el mensaje si aún no existe (necesario antes de añadir imágenes) o lo actualiza. */
    private fun ensureSaved(): Boolean {
        var title = titleInput.text.toString().trim()
        val body = bodyInput.text.toString()
        if (title.isEmpty()) {
            if (templateId == 0L && body.isBlank()) {
                titleInput.error = "Escribe un nombre para el mensaje"
                titleInput.requestFocus()
                return false
            }
            title = "Mensaje sin título"
            titleInput.setText(title)
        }
        if (templateId == 0L) {
            templateId = db.addTemplate(productId, title, body)
        } else {
            db.updateTemplate(templateId, title, body)
        }
        return true
    }

    private fun copyBody() {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Mensaje", bodyInput.text.toString()))
        Ui.toast(this, "Copiado")
    }

    private fun renderImages() {
        imagesBox.removeAllViews()
        val images = if (templateId > 0) db.images(templateId) else emptyList()
        if (images.isEmpty()) {
            imagesBox.addView(Ui.secondary(this, "Sin imágenes. Añade capturas, flyers o tablas de precios.", 14f).margins(4, 0, 4, 4))
            return
        }
        // Cuadrícula de 2 columnas
        images.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { row.addView(imageTile(it), LinearLayout.LayoutParams(0, dp(150), 1f).apply { rightMargin = dp(6); leftMargin = dp(6) }) }
            if (pair.size == 1) row.addView(FrameLayout(this), LinearLayout.LayoutParams(0, dp(150), 1f).apply { leftMargin = dp(6); rightMargin = dp(6) })
            imagesBox.addView(row, lp().apply { bottomMargin = dp(12) })
        }
    }

    private fun imageTile(img: TemplateImage) = FrameLayout(this).apply {
        background = Ui.shape(this@TemplateActivity, C.SUPERFICIE, C.CARBON, 2.5f, 22f)
        clipToOutline = true
        addView(ImageView(this@TemplateActivity).apply {
            Images.thumbnail(this@TemplateActivity, img.filePath, dp(200))?.let { setImageBitmap(it) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Imagen del mensaje"
        }, FrameLayout.LayoutParams(MATCH, MATCH))
        foreground = Ui.shape(this@TemplateActivity, Color.TRANSPARENT, C.CARBON, 2.5f, 22f)
        val more = Ui.iconButton(this@TemplateActivity, R.drawable.ic_more, "Opciones de la imagen") { v ->
            Ui.menu(v, listOf(
                Ui.MenuItem("Copiar imagen", R.drawable.ic_copy) { Images.copyToClipboard(this@TemplateActivity, img.filePath) },
                Ui.MenuItem("Cambiar imagen", R.drawable.ic_image) {
                    replacingImageId = img.id
                    startActivityForResult(Images.pickIntent(false), REQ_REPLACE)
                },
                Ui.MenuItem("Compartir", R.drawable.ic_share) { Images.share(this@TemplateActivity, img.filePath) },
                Ui.MenuItem("Eliminar", R.drawable.ic_trash) {
                    Ui.confirm(this@TemplateActivity, "Eliminar imagen", "La imagen se quitará de este mensaje.") {
                        db.deleteImage(img.id)
                        Images.delete(this@TemplateActivity, img.filePath)
                        renderImages()
                    }
                },
            ))
        }
        more.background = Ui.ripple(this@TemplateActivity, Ui.shape(this@TemplateActivity, C.SUPERFICIE, C.CARBON, 2f, 100f), 100f)
        more.setPadding(dp(10), dp(10), dp(10), dp(10))
        addView(more, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.END).apply { setMargins(0, dp(6), dp(6), 0) })
    }

    @Deprecated("Usa la API clásica del framework (sin AndroidX)")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uris = Images.pickedUris(data)
        if (uris.isEmpty()) return
        Thread {
            when (requestCode) {
                REQ_ADD -> uris.forEach { u -> Images.import(this, u)?.let { db.addImage(templateId, it) } }
                REQ_REPLACE -> {
                    val old = db.image(replacingImageId)
                    val path = Images.import(this, uris.first())
                    if (old != null && path != null) {
                        db.replaceImagePath(old.id, path)
                        Images.delete(this, old.filePath)
                    }
                    replacingImageId = 0
                }
            }
            runOnUiThread {
                renderImages()
                Ui.toast(this, if (requestCode == REQ_ADD) "Imágenes añadidas" else "Imagen cambiada")
            }
        }.start()
    }
}
