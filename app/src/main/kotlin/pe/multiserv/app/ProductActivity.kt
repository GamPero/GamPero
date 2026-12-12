package pe.multiserv.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout

/** Mensajes de un producto. */
class ProductActivity : Activity() {
    private lateinit var db: Db
    private var productId = 0L
    private lateinit var root: LinearLayout
    private var query = ""
    private var scrollY = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this)
        productId = intent.getLongExtra("product_id", 0)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Ui.setContent(this, root)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val p = db.product(productId) ?: run { finish(); return }
        root.removeAllViews()
        root.addView(Ui.topBar(this, p.name, Ui.iconButton(this, R.drawable.ic_more, "Opciones del producto") { v ->
            Ui.menu(v, listOf(
                Ui.MenuItem("Renombrar producto", R.drawable.ic_edit) {
                    Ui.prompt(this, "Renombrar producto", "Nombre", p.name) { n -> db.updateProduct(p.id, n, p.iconKey); render() }
                },
                Ui.MenuItem("Cambiar ícono", R.drawable.ic_image) {
                    Dialogs.iconPicker(this, p.iconKey) { k -> db.updateProduct(p.id, p.name, k); render() }
                },
                Ui.MenuItem("Eliminar producto", R.drawable.ic_trash) {
                    Ui.confirm(this, "Eliminar producto", "Se eliminará \"${p.name}\" con todos sus mensajes e imágenes.") {
                        db.deleteProduct(p.id).forEach { Images.delete(this, it) }
                        finish()
                    }
                },
            ))
        }))
        val (sv, col) = Ui.scrollColumn(this)
        root.addView(sv, lp(MATCH, 0, 1f))

        val templates = db.templates(productId)
        if (templates.size > 3 || query.isNotEmpty()) {
            col.addView(Ui.searchField(this, "Buscar mensaje…", query) { q ->
                query = q
                col.findViewWithTag<LinearLayout>("list")?.let { fill(it, p) }
            })
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "list" }
        col.addView(list)
        fill(list, p)

        root.addView(LinearLayout(this).apply {
            setPadding(dp(16), dp(6), dp(16), dp(12))
            addView(Ui.primaryButton(this@ProductActivity, "Nuevo mensaje", R.drawable.ic_plus) {
                startActivity(Intent(this@ProductActivity, TemplateActivity::class.java).putExtra("product_id", productId))
            }, lp())
        })
        sv.post { sv.scrollTo(0, scrollY) }
        sv.viewTreeObserver.addOnScrollChangedListener { scrollY = sv.scrollY }
    }

    private fun fill(list: LinearLayout, p: Product) {
        list.removeAllViews()
        val q = query.trim().lowercase()
        val templates = db.templates(productId).filter { q.isEmpty() || it.title.lowercase().contains(q) }
        if (templates.isEmpty()) {
            list.addView(
                if (q.isEmpty()) Ui.emptyState(this, "Sin mensajes", "Crea un mensaje para ${p.name} y cópialo cuando lo necesites.")
                else Ui.emptyState(this, "Sin resultados", "Ningún mensaje se llama así.")
            )
        }
        templates.forEach { list.addView(templateCard(it, p)) }
    }

    private fun templateCard(t: Template, p: Product) = Ui.card(this).apply {
        val ctx = this@ProductActivity
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.iconCircle(ctx, R.drawable.ic_chat, 40))
            addView(Ui.text(ctx, t.title, 17f, C.CARBON, 600).apply {
                maxLines = 2; ellipsize = TextUtils.TruncateAt.END
            }, lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
            addView(Ui.iconButton(ctx, R.drawable.ic_more, "Opciones de ${t.title}") { v ->
                Ui.menu(v, listOf(
                    Ui.MenuItem("Editar", R.drawable.ic_edit) { openEditor(t) },
                    Ui.MenuItem("Renombrar", R.drawable.ic_edit) {
                        Ui.prompt(ctx, "Renombrar mensaje", "Título", t.title) { n -> db.renameTemplate(t.id, n); render() }
                    },
                    Ui.MenuItem("Copiar", R.drawable.ic_copy) { copy(t) },
                    Ui.MenuItem("Eliminar", R.drawable.ic_trash) {
                        Ui.confirm(ctx, "Eliminar mensaje", "Se eliminará \"${t.title}\" y sus imágenes.") {
                            db.deleteTemplate(t.id).forEach { Images.delete(ctx, it) }
                            render()
                        }
                    },
                ))
            })
        })
        addView(Ui.dotted(ctx))
        addView(Ui.secondary(ctx, t.body.ifBlank { "(Sin texto)" }, 15f).apply {
            maxLines = 4; ellipsize = TextUtils.TruncateAt.END
        })
        val images = db.images(t.id)
        if (images.isNotEmpty()) {
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            images.forEach { img -> row.addView(thumb(img)) }
            addView(HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            }, lp().apply { topMargin = dp(12) })
        }
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(Ui.smallButton(ctx, "Copiar", R.drawable.ic_copy, filled = true) { copy(t) })
        }, lp().apply { topMargin = dp(12) })
        Ui.clickable(this) { openEditor(t) }
    }

    private fun thumb(img: TemplateImage): View {
        val size = dp(64)
        return ImageView(this).apply {
            Images.thumbnail(this@ProductActivity, img.filePath, size)?.let { setImageBitmap(it) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = Ui.shape(this@ProductActivity, Color.TRANSPARENT, null, radiusDp = 14f)
            clipToOutline = true
            foreground = Ui.shape(this@ProductActivity, Color.TRANSPARENT, C.CARBON, 2f, 14f)
            contentDescription = "Imagen del mensaje. Toca para ver opciones"
            layoutParams = LinearLayout.LayoutParams(size, size).apply { rightMargin = dp(8) }
            setOnClickListener { v ->
                Ui.menu(v, listOf(
                    Ui.MenuItem("Copiar imagen", R.drawable.ic_copy) { Images.copyToClipboard(this@ProductActivity, img.filePath) },
                    Ui.MenuItem("Compartir", R.drawable.ic_share) { Images.share(this@ProductActivity, img.filePath) },
                    Ui.MenuItem("Editar mensaje", R.drawable.ic_edit) { db.template(img.templateId)?.let { openEditor(it) } },
                ))
            }
        }
    }

    private fun openEditor(t: Template) {
        startActivity(Intent(this, TemplateActivity::class.java).putExtra("template_id", t.id))
    }

    private fun copy(t: Template) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(t.title, t.body))
        Ui.toast(this, "Copiado")
    }
}
