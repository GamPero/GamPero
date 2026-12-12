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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

class MainActivity : Activity() {
    private lateinit var db: Db
    private lateinit var content: FrameLayout
    private lateinit var bottomBar: LinearLayout
    private var tab = "mensajes"
    private var msgQuery = ""
    private var saleQuery = ""
    private var saleFilter = "todas"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this)
        tab = savedInstanceState?.getString("tab") ?: intent.getStringExtra(Reminders.EXTRA_TAB) ?: "mensajes"

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(header())
        content = FrameLayout(this)
        root.addView(content, lp(MATCH, 0, 1f))
        bottomBar = LinearLayout(this)
        root.addView(bottomBar)
        Ui.setContent(this, root)

        if (!Prefs(this).onboardingDone) {
            startActivity(Intent(this, PermissionsActivity::class.java))
        }
        handleIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", tab)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(Reminders.EXTRA_TAB)?.let { tab = it }
        handleIntent(intent)
        render()
    }

    private fun handleIntent(i: Intent) {
        val renewId = i.getLongExtra(Reminders.EXTRA_RENEW, -1)
        if (renewId > 0) {
            i.removeExtra(Reminders.EXTRA_RENEW)
            tab = "ventas"
            content.post { Dialogs.renew(this, renewId) { render() } }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        renderBottomBar()
        content.removeAllViews()
        content.addView(if (tab == "ventas") salesTab() else messagesTab())
    }

    // ---------- Encabezado ----------

    private fun header() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(10), dp(6), dp(6))
        addView(ImageView(this@MainActivity).apply {
            setImageResource(R.drawable.isotipo)
            contentDescription = "MultiServ"
        }, LinearLayout.LayoutParams(dp(34), dp(33)))
        addView(Ui.text(this@MainActivity, "MultiServ", 23f, C.CARBON, 400).apply {
            letterSpacing = 0.06f
        }, lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
        addView(Ui.iconButton(this@MainActivity, R.drawable.ic_gear, "Ajustes") {
            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
        })
    }

    // ---------- Barra inferior ----------

    private fun renderBottomBar() {
        bottomBar.removeAllViews()
        bottomBar.orientation = LinearLayout.HORIZONTAL
        bottomBar.gravity = Gravity.CENTER_VERTICAL
        bottomBar.background = Ui.shape(this, C.SUPERFICIE, C.CARBON, 2.5f, 100f)
        bottomBar.setPadding(dp(8), dp(6), dp(8), dp(6))
        bottomBar.layoutParams = lp().apply { setMargins(dp(16), dp(4), dp(16), dp(10)) }
        bottomBar.addView(tabButton("Mensajes", R.drawable.ic_chat, tab == "mensajes") { tab = "mensajes"; render() }, lp(0, WRAP, 1f))
        bottomBar.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(52)
            minimumWidth = dp(76)
            background = Ui.ripple(this@MainActivity, Ui.shape(this@MainActivity, C.CARBON, C.CARBON, 2f, 100f), 100f)
            contentDescription = "Añadir venta"
            isClickable = true
            addView(Ui.icon(this@MainActivity, R.drawable.ic_plus, 26, C.CREMA))
            setOnClickListener { startActivity(Intent(this@MainActivity, SaleActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(76), dp(52)).apply { leftMargin = dp(8); rightMargin = dp(8) })
        bottomBar.addView(tabButton("Ventas", R.drawable.ic_receipt, tab == "ventas") { tab = "ventas"; render() }, lp(0, WRAP, 1f))
    }

    private fun tabButton(label: String, icon: Int, selected: Boolean, f: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = dp(52)
        background = Ui.ripple(this@MainActivity,
            if (selected) Ui.shape(this@MainActivity, C.ARENA, null, radiusDp = 100f) else null, 100f)
        isClickable = true
        contentDescription = label
        isSelected = selected
        addView(Ui.icon(this@MainActivity, icon, 22).margins(0, 0, 8, 0))
        addView(Ui.text(this@MainActivity, label, 15f, C.CARBON, if (selected) 600 else 400))
        setOnClickListener { f() }
    }

    // ---------- Pestaña Mensajes ----------

    private var msgScroll = 0

    private fun messagesTab(): View {
        val (sv, col) = Ui.scrollColumn(this)
        val hero = heroCard()
        hero.visibility = if (msgQuery.isBlank()) View.VISIBLE else View.GONE
        col.addView(hero)
        col.addView(Ui.searchField(this, "Buscar mensaje por nombre…", msgQuery) { q ->
            msgQuery = q
            hero.visibility = if (q.isBlank()) View.VISIBLE else View.GONE
            val list = col.findViewWithTag<LinearLayout>("msg_list") ?: return@searchField
            fillMessages(list)
        }.margins(0, 4, 0, 12))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "msg_list" }
        col.addView(list)
        fillMessages(list)
        sv.post { sv.scrollTo(0, msgScroll) }
        sv.viewTreeObserver.addOnScrollChangedListener { msgScroll = sv.scrollY }
        return sv
    }

    private fun heroCard() = Ui.card(this, 0).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val texts = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(4), dp(16))
            addView(Ui.text(this@MainActivity, "Mensajes listos", 19f, C.CARBON, 600))
            addView(Ui.secondary(this@MainActivity, "Elige un producto, copia el mensaje y pégalo en WhatsApp.", 14f).margins(0, 4, 0, 0))
        }
        addView(texts, lp(0, WRAP, 1f))
        addView(ImageView(this@MainActivity).apply {
            setImageResource(R.drawable.personaje)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = null
            background = Ui.shape(this@MainActivity, Color.TRANSPARENT, null, radiusDp = 26f)
            clipToOutline = true
        }, LinearLayout.LayoutParams(dp(112), dp(124)).apply { setMargins(0, dp(3), dp(3), dp(3)) })
    }

    private fun fillMessages(list: LinearLayout) {
        list.removeAllViews()
        // Ocultar o mostrar la tarjeta de bienvenida según la búsqueda.
        if (msgQuery.isNotBlank()) {
            val results = db.searchTemplates(msgQuery)
            val products = db.products().associateBy { it.id }
            if (results.isEmpty()) {
                list.addView(Ui.emptyState(this, "Sin resultados", "No hay mensajes con el nombre \"${msgQuery.trim()}\"."))
            }
            results.forEach { t -> list.addView(templateResultCard(t, products[t.productId])) }
            return
        }
        val counts = db.templateCounts()
        val products = db.products()
        if (products.isEmpty()) {
            list.addView(Ui.emptyState(this, "Aún no hay productos", "Añade tu primer producto para guardar sus mensajes."))
        }
        products.forEach { p -> list.addView(productCard(p, counts[p.id] ?: 0)) }
        list.addView(Ui.secondaryButton(this, "Añadir producto", R.drawable.ic_plus) {
            Ui.prompt(this, "Nuevo producto", "Nombre del producto", "", "Añadir") { name ->
                db.addProduct(name, Icons.guess(name))
                render()
            }
        }.margins(0, 4, 0, 0))
    }

    private fun productCard(p: Product, count: Int) = Ui.card(this, 12).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(4), dp(12))
        addView(Ui.iconCircle(this@MainActivity, Icons.of(p.iconKey)))
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(Ui.text(this@MainActivity, p.name, 17f, C.CARBON, 600))
            addView(Ui.secondary(this@MainActivity, if (count == 1) "1 mensaje" else "$count mensajes"))
        }, lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
        addView(Ui.iconButton(this@MainActivity, R.drawable.ic_more, "Más opciones de ${p.name}") { v ->
            Ui.menu(v, listOf(
                Ui.MenuItem("Renombrar", R.drawable.ic_edit) {
                    Ui.prompt(this@MainActivity, "Renombrar producto", "Nombre", p.name) { n ->
                        db.updateProduct(p.id, n, p.iconKey); render()
                    }
                },
                Ui.MenuItem("Cambiar ícono", R.drawable.ic_image) {
                    Dialogs.iconPicker(this@MainActivity, p.iconKey) { k -> db.updateProduct(p.id, p.name, k); render() }
                },
                Ui.MenuItem("Eliminar", R.drawable.ic_trash) {
                    Ui.confirm(this@MainActivity, "Eliminar producto",
                        "Se eliminará \"${p.name}\" con sus $count mensajes e imágenes. Las ventas registradas no se borran.") {
                        db.deleteProduct(p.id).forEach { Images.delete(this@MainActivity, it) }
                        render()
                    }
                },
            ))
        })
        Ui.clickable(this) {
            startActivity(Intent(this@MainActivity, ProductActivity::class.java).putExtra("product_id", p.id))
        }
    }

    private fun templateResultCard(t: Template, p: Product?) = Ui.card(this).apply {
        val top = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.iconCircle(this@MainActivity, Icons.of(p?.iconKey ?: ""), 40))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(Ui.text(this@MainActivity, t.title, 16f, C.CARBON, 600))
                addView(Ui.secondary(this@MainActivity, p?.name ?: "", 13f))
            }, lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
            addView(Ui.smallButton(this@MainActivity, "Copiar", R.drawable.ic_copy) {
                copyText(t.body)
            })
        }
        addView(top)
        addView(Ui.dotted(this@MainActivity))
        addView(Ui.secondary(this@MainActivity, t.body).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        Ui.clickable(this) {
            startActivity(Intent(this@MainActivity, TemplateActivity::class.java).putExtra("template_id", t.id))
        }
    }

    private fun copyText(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mensaje", text))
        Ui.toast(this, "Copiado")
    }

    // ---------- Pestaña Ventas ----------

    private var saleScroll = 0

    private fun salesTab(): View {
        val (sv, col) = Ui.scrollColumn(this)
        col.addView(Ui.searchField(this, "Buscar cliente…", saleQuery) { q ->
            saleQuery = q
            col.findViewWithTag<LinearLayout>("sale_list")?.let { fillSales(it) }
        }.margins(0, 4, 0, 10))
        val (chipScroll, chips) = Ui.chipRow(this)
        col.addView(chipScroll, lp().apply { bottomMargin = dp(14) })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "sale_list" }
        fun renderChips() {
            chips.removeAllViews()
            listOf("todas" to "Todas", "por_vencer" to "Por vencer", "activas" to "Activas", "vencidas" to "Vencidas").forEach { (k, l) ->
                chips.addView(Ui.chip(this, l, saleFilter == k) {
                    saleFilter = k; renderChips(); fillSales(list)
                })
            }
        }
        renderChips()
        col.addView(list)
        fillSales(list)
        sv.post { sv.scrollTo(0, saleScroll) }
        sv.viewTreeObserver.addOnScrollChangedListener { saleScroll = sv.scrollY }
        return sv
    }

    private fun fillSales(list: LinearLayout) {
        list.removeAllViews()
        val now = System.currentTimeMillis()
        val all = db.sales()
        val q = saleQuery.trim().lowercase()
        val filtered = all.filter { s ->
            val st = Dates.state(s, now)
            val matchQ = q.isEmpty() || s.clientName.lowercase().contains(q)
            val matchF = when (saleFilter) {
                "por_vencer" -> st == SaleState.SOON || st == SaleState.TODAY
                "activas" -> st == SaleState.ACTIVE || st == SaleState.SOON || st == SaleState.TODAY
                "vencidas" -> st == SaleState.EXPIRED
                else -> true
            }
            matchQ && matchF
        }.sortedWith(compareBy<Sale> { if (it.finalized) 1 else 0 }.thenBy { it.endDate })

        if (all.isEmpty()) {
            list.addView(Ui.emptyState(this, "Aún no hay ventas", "Toca el botón + para registrar tu primera venta. Te aviso 2 días antes de que venza."))
            return
        }
        if (filtered.isEmpty()) {
            list.addView(Ui.emptyState(this, "Nada por aquí", "No hay ventas que coincidan con el filtro o la búsqueda."))
            return
        }
        val icons = db.products().associate { it.name.trim().lowercase() to it.iconKey }
        filtered.forEach { s ->
            val card = saleCard(s, now, icons)
            list.addView(SwipeRow(this, card,
                "Renovar", R.drawable.ic_refresh, { Dialogs.renew(this, s.id) { render() } },
                "Copiar mensaje", R.drawable.ic_copy, { copyRenewal(s) }))
        }
        list.addView(Ui.secondary(this, "Desliza una venta a la derecha para renovar o a la izquierda para copiar el mensaje.", 13f)
            .apply { gravity = Gravity.CENTER }.margins(8, 4, 8, 8))
    }

    private fun copyRenewal(s: Sale) {
        Reminders.copyRenewal(this, s)
        Ui.toast(this, "Mensaje de renovación copiado")
    }

    private fun saleCard(s: Sale, now: Long, icons: Map<String, String>) = Ui.card(this).apply {
        val iconKey = icons[s.productName.trim().lowercase()] ?: Icons.guess(s.productName)
        val top = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.iconCircle(this@MainActivity, Icons.of(iconKey), 44))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(Ui.text(this@MainActivity, s.clientName, 17f, C.CARBON, 600).apply {
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                })
                addView(Ui.secondary(this@MainActivity, "${s.productName} · ${s.durationUnit.label(s.durationValue)}"))
            }, lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
            addView(Ui.iconButton(this@MainActivity, R.drawable.ic_more, "Opciones de la venta de ${s.clientName}") { v ->
                Ui.menu(v, listOf(
                    Ui.MenuItem("Renovar", R.drawable.ic_refresh) { Dialogs.renew(this@MainActivity, s.id) { render() } },
                    Ui.MenuItem("Copiar mensaje de renovación", R.drawable.ic_copy) { copyRenewal(s) },
                    Ui.MenuItem("Editar", R.drawable.ic_edit) {
                        startActivity(Intent(this@MainActivity, SaleActivity::class.java).putExtra("sale_id", s.id))
                    },
                    Ui.MenuItem("Historial", R.drawable.ic_clock) { Dialogs.history(this@MainActivity, s) },
                    Ui.MenuItem("Eliminar", R.drawable.ic_trash) {
                        Ui.confirm(this@MainActivity, "Eliminar venta", "Se eliminará la venta de ${s.clientName} (${s.productName}) y su recordatorio.") {
                            Reminders.cancel(this@MainActivity, s.id)
                            Reminders.dismissNotification(this@MainActivity, s.id)
                            db.deleteSale(s.id)
                            render()
                        }
                    },
                ))
            })
        }
        addView(top)
        addView(Ui.dotted(this@MainActivity))
        val withTime = s.durationUnit == DurationUnit.HOURS
        addView(infoRow("Inicio", if (withTime) Dates.shortWithTime(s.startDate) else Dates.short(s.startDate)))
        addView(infoRow("Fin", if (withTime) Dates.shortWithTime(s.endDate) else Dates.short(s.endDate)))
        if (s.notes.isNotBlank()) {
            addView(Ui.secondary(this@MainActivity, s.notes, 14f).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }.margins(0, 6, 0, 0))
        }
        addView(Ui.statusChip(this@MainActivity, Dates.stateLabel(s, now), Dates.state(s, now)).margins(0, 10, 0, 0))
        Ui.clickable(this) {
            startActivity(Intent(this@MainActivity, SaleActivity::class.java).putExtra("sale_id", s.id))
        }
    }

    private fun infoRow(label: String, value: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(2), 0, dp(2))
        addView(Ui.secondary(this@MainActivity, label, 14f), LinearLayout.LayoutParams(dp(64), WRAP))
        addView(Ui.text(this@MainActivity, value, 15f, C.CARBON, 500))
    }
}
