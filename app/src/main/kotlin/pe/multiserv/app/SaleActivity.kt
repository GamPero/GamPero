package pe.multiserv.app

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Añadir o editar una venta. */
class SaleActivity : Activity() {
    private val db: Db get() = Db.get(this)
    private var saleId = 0L
    private var existing: Sale? = null
    private lateinit var clientInput: EditText
    private lateinit var productInput: EditText
    private lateinit var notesInput: EditText
    private lateinit var picker: DurationPicker
    private lateinit var startText: TextView
    private lateinit var endText: TextView
    private lateinit var productChips: LinearLayout
    private var start = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        saleId = intent.getLongExtra("sale_id", 0)
        existing = if (saleId > 0) db.sale(saleId) else null
        val s = existing
        start = savedInstanceState?.getLong("start") ?: s?.startDate ?: System.currentTimeMillis()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Ui.topBar(this, if (s == null) "Añadir venta" else "Editar venta"))
        val (sv, col) = Ui.scrollColumn(this)
        root.addView(sv, lp(MATCH, 0, 1f))

        // 1. Cliente
        col.addView(Ui.label(this, "Nombre del cliente *"))
        clientInput = Ui.input(this, "Ej. María López", s?.clientName ?: "")
        col.addView(clientInput)

        // 2. Producto
        col.addView(Ui.label(this, "Producto brindado *"))
        productInput = Ui.input(this, "Elige abajo o escribe uno", s?.productName ?: "")
        col.addView(productInput)
        val (chipScroll, chips) = Ui.chipRow(this)
        productChips = chips
        col.addView(chipScroll, lp().apply { topMargin = dp(10) })
        renderProductChips()
        productInput.addTextChangedListener(SimpleWatcher { renderProductChips() })

        // 3. Duración
        col.addView(Ui.label(this, "Duración"))
        picker = DurationPicker(this, s?.durationValue ?: 1, s?.durationUnit ?: DurationUnit.MONTHS) { _, _ -> refreshEnd() }
        col.addView(picker)

        // 4. Fecha de inicio
        col.addView(Ui.label(this, "Fecha de inicio"))
        val startRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        startText = Ui.text(this, "", 16f, C.CARBON, 500)
        startRow.addView(startText, lp(0, WRAP, 1f).apply { leftMargin = dp(4) })
        startRow.addView(Ui.smallButton(this, "Fecha", R.drawable.ic_calendar) { pickDate() }, LinearLayout.LayoutParams(WRAP, WRAP))
        startRow.addView(Ui.smallButton(this, "Hora", R.drawable.ic_clock) { pickTime() }, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(8) })
        col.addView(startRow)
        val (todayScroll, todayRow) = Ui.chipRow(this)
        todayRow.addView(Ui.chip(this, "Hoy, ahora", false) { start = System.currentTimeMillis(); refreshEnd() })
        col.addView(todayScroll, lp().apply { topMargin = dp(8) })

        // 5. Fecha de fin (calculada)
        val endCard = Ui.card(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.shape(this@SaleActivity, C.ARENA, C.CARBON, 2.5f, 24f)
            addView(Ui.iconCircle(this@SaleActivity, R.drawable.ic_bell, 44).apply {
                background = Ui.shape(this@SaleActivity, C.SUPERFICIE, C.CARBON, 2f, 100f)
            })
            endText = Ui.text(this@SaleActivity, "", 16f, C.CARBON, 500)
            addView(endText, lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
        }
        col.addView(endCard.margins(0, 20, 0, 0))

        // 6. Notas
        col.addView(Ui.label(this, "Notas (opcional)"))
        notesInput = Ui.input(this, "Correo de la cuenta, perfil, método de pago…", s?.notes ?: "", multiline = true).apply { minLines = 3 }
        col.addView(notesInput)

        root.addView(LinearLayout(this).apply {
            setPadding(dp(16), dp(6), dp(16), dp(12))
            addView(Ui.primaryButton(this@SaleActivity, "Guardar venta", R.drawable.ic_check) { save() }, lp())
        })
        Ui.setContent(this, root)
        savedInstanceState?.let { b ->
            clientInput.setText(b.getString("client") ?: "")
            productInput.setText(b.getString("product") ?: "")
            notesInput.setText(b.getString("notes") ?: "")
            picker.set(b.getInt("dur_value", picker.value), DurationUnit.of(b.getString("dur_unit") ?: picker.unit.key))
        }
        refreshEnd()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("start", start)
        outState.putString("client", clientInput.text.toString())
        outState.putString("product", productInput.text.toString())
        outState.putString("notes", notesInput.text.toString())
        outState.putInt("dur_value", picker.value)
        outState.putString("dur_unit", picker.unit.key)
    }

    private fun renderProductChips() {
        val current = productInput.text.toString().trim()
        productChips.removeAllViews()
        db.products().forEach { p ->
            productChips.addView(Ui.chip(this, p.name, p.name.equals(current, ignoreCase = true)) {
                productInput.setText(p.name)
                productInput.setSelection(productInput.text.length)
            })
        }
    }

    private fun endMillis() = Dates.addDuration(start, picker.value, picker.unit)

    private fun refreshEnd() {
        if (!::endText.isInitialized) return
        val hours = picker.unit == DurationUnit.HOURS
        startText.text = if (hours) Dates.shortWithTime(start) else Dates.long(start)
        endText.text = if (!picker.isValid()) "Escribe una duración válida" else {
            val end = endMillis()
            "Vence el ${if (hours) Dates.shortWithTime(end) else Dates.long(end)}\nTe aviso 2 días antes a las ${Dates.time(Prefs(this).reminderHour, Prefs(this).reminderMinute)}"
        }
    }

    private fun pickDate() {
        val z = Dates.zdt(start)
        DatePickerDialog(this, { _, y, m, d ->
            start = z.withYear(y).withMonth(m + 1).withDayOfMonth(d).toInstant().toEpochMilli()
            refreshEnd()
        }, z.year, z.monthValue - 1, z.dayOfMonth).show()
    }

    private fun pickTime() {
        val z = Dates.zdt(start)
        TimePickerDialog(this, { _, h, m ->
            start = z.withHour(h).withMinute(m).withSecond(0).withNano(0).toInstant().toEpochMilli()
            refreshEnd()
        }, z.hour, z.minute, false).show()
    }

    private fun save() {
        val client = clientInput.text.toString().trim()
        val product = productInput.text.toString().trim()
        if (client.isEmpty()) { clientInput.error = "Escribe el nombre del cliente"; clientInput.requestFocus(); return }
        if (product.isEmpty()) { productInput.error = "Elige o escribe un producto"; productInput.requestFocus(); return }
        if (!picker.isValid()) { Ui.toast(this, "Escribe una duración válida"); return }
        val end = endMillis()
        // Se relee de la base para no pisar un aviso ya mostrado o un "Más tarde" pendiente.
        val old = existing?.let { db.sale(it.id) }
        if (existing != null && old == null) { finish(); return }
        if (old == null) {
            val id = db.insertSale(Sale(0, client, product, picker.value, picker.unit, start, end,
                notesInput.text.toString().trim(), Sale.STATUS_ACTIVA, 0, 0))
            Reminders.schedule(this, id)
        } else {
            val endChanged = old.endDate != end
            db.updateSale(old.copy(
                clientName = client, productName = product, durationValue = picker.value, durationUnit = picker.unit,
                startDate = start, endDate = end, notes = notesInput.text.toString().trim(),
                status = if (endChanged && end > System.currentTimeMillis()) Sale.STATUS_ACTIVA else old.status,
                notifiedAt = if (endChanged) 0 else old.notifiedAt,
                reminderAt = if (endChanged) 0 else old.reminderAt,
            ))
            Reminders.schedule(this, old.id)
        }
        android.widget.Toast.makeText(this, "Venta guardada", android.widget.Toast.LENGTH_SHORT).show()
        finish()
    }
}

class SimpleWatcher(private val f: (String) -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun afterTextChanged(s: android.text.Editable?) = f(s?.toString() ?: "")
}
