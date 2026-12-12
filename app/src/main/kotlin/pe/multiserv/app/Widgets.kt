package pe.multiserv.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs

/** Selector de duración: número + unidad, con atajos rápidos. */
class DurationPicker(
    ctx: Context,
    initialValue: Int,
    initialUnit: DurationUnit,
    private val onChange: (Int, DurationUnit) -> Unit,
) : LinearLayout(ctx) {
    var value = initialValue; private set
    var unit = initialUnit; private set

    private val numberInput = Ui.input(ctx, "Cantidad", initialValue.toString(), numeric = true)
    private val unitRow: LinearLayout
    private val quickRow: LinearLayout
    private var updating = false

    init {
        orientation = VERTICAL
        val top = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(numberInput, lp(dp(84), WRAP).apply { rightMargin = dp(10) })
        val (unitScroll, ur) = Ui.chipRow(ctx)
        unitRow = ur
        top.addView(unitScroll, lp(0, WRAP, 1f))
        addView(top)
        addView(Ui.secondary(ctx, "Atajos rápidos", 13f).margins(4, 12, 4, 6))
        val (quickScroll, qr) = Ui.chipRow(ctx)
        quickRow = qr
        addView(quickScroll)
        numberInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (updating) return
                val v = s?.toString()?.toIntOrNull() ?: 0
                value = v
                renderChips(); onChange(value, unit)
            }
        })
        renderChips()
    }

    fun isValid() = value in 1..9999

    fun set(v: Int, u: DurationUnit) {
        value = v; unit = u
        updating = true
        numberInput.setText(v.toString())
        numberInput.setSelection(numberInput.text.length)
        updating = false
        renderChips(); onChange(value, unit)
    }

    private fun renderChips() {
        unitRow.removeAllViews()
        DurationUnit.entries.forEach { u ->
            unitRow.addView(Ui.chip(context, u.plural.replaceFirstChar { it.uppercase() }, u == unit) {
                unit = u; renderChips(); onChange(value, unit)
            })
        }
        quickRow.removeAllViews()
        QUICK_DURATIONS.forEach { (v, u) ->
            quickRow.addView(Ui.chip(context, u.label(v), v == value && u == unit) { set(v, u) })
        }
    }
}

/**
 * Fila deslizable: deslizar a la derecha ejecuta [onRight] (Renovar) y a la izquierda [onLeft]
 * (Copiar mensaje). Los toques normales siguen llegando a la tarjeta.
 */
@SuppressLint("ViewConstructor")
class SwipeRow(
    ctx: Context,
    content: View,
    rightLabel: String, rightIcon: Int, private val onRight: () -> Unit,
    leftLabel: String, leftIcon: Int, private val onLeft: () -> Unit,
) : FrameLayout(ctx) {
    private val fg = content
    private val hintRight: View
    private val hintLeft: View
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    init {
        layoutParams = lp().apply { bottomMargin = dp(12) }
        (content.layoutParams as? MarginLayoutParams)?.bottomMargin = 0
        hintRight = hint(rightLabel, rightIcon, Gravity.START or Gravity.CENTER_VERTICAL)
        hintLeft = hint(leftLabel, leftIcon, Gravity.END or Gravity.CENTER_VERTICAL)
        addView(hintRight, LayoutParams(MATCH, MATCH))
        addView(hintLeft, LayoutParams(MATCH, MATCH))
        addView(fg, LayoutParams(MATCH, WRAP))
    }

    private fun hint(label: String, icon: Int, g: Int) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = g
        setPadding(dp(24), 0, dp(24), 0)
        background = Ui.shape(context, C.ARENA, C.CARBON, 2.5f, 28f)
        addView(Ui.icon(context, icon, 22).margins(0, 0, 8, 0))
        addView(Ui.text(context, label, 15f, C.CARBON, 600))
        alpha = 0f
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; dragging = false }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX
                val dy = e.y - downY
                if (abs(dx) > slop * 1.5f && abs(dx) > abs(dy) * 1.5f) {
                    dragging = true
                    parent.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val threshold = width * 0.3f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX
                if (!dragging && abs(dx) > slop) { dragging = true; parent.requestDisallowInterceptTouchEvent(true) }
                if (dragging) {
                    fg.translationX = dx
                    hintRight.alpha = if (dx > 0) (dx / threshold).coerceAtMost(1f) else 0f
                    hintLeft.alpha = if (dx < 0) (-dx / threshold).coerceAtMost(1f) else 0f
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = fg.translationX
                fg.animate().translationX(0f).setDuration(180).start()
                hintRight.animate().alpha(0f).setDuration(180).start()
                hintLeft.animate().alpha(0f).setDuration(180).start()
                if (e.actionMasked == MotionEvent.ACTION_UP && dragging) {
                    if (dx > threshold) onRight() else if (dx < -threshold) onLeft()
                }
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(e)
    }
}

object Dialogs {
    /** Diálogo de renovación: nueva duración y desde cuándo contar. */
    fun renew(act: Activity, saleId: Long, onDone: () -> Unit) {
        val db = Db.get(act)
        val sale = db.sale(saleId) ?: return
        val now = System.currentTimeMillis()
        var from = ReminderPlan.defaultRenewStart(sale.endDate, now)
        Ui.dialog(act, "Renovar") { col, d ->
            col.addView(Ui.text(act, sale.clientName, 17f, C.CARBON, 600))
            col.addView(Ui.secondary(act, "${sale.productName} · vence el ${Dates.long(sale.endDate)}"))
            col.addView(Ui.label(act, "Nueva duración"))
            val result = Ui.text(act, "", 16f, C.CARBON, 500)
            lateinit var picker: DurationPicker
            fun refresh() {
                result.text = if (picker.isValid())
                    "Nuevo vencimiento: ${Dates.long(Dates.addDuration(from, picker.value, picker.unit))}"
                else "Escribe una duración válida"
            }
            picker = DurationPicker(act, sale.durationValue, sale.durationUnit) { _, _ -> refresh() }
            col.addView(picker)
            col.addView(Ui.label(act, "Contar desde"))
            val (scroll, row) = Ui.chipRow(act)
            fun renderFrom() {
                row.removeAllViews()
                if (sale.endDate > now) {
                    row.addView(Ui.chip(act, "Fin actual · ${Dates.short(sale.endDate)}", from == sale.endDate) {
                        from = sale.endDate; renderFrom(); refresh()
                    })
                }
                row.addView(Ui.chip(act, "Hoy", from != sale.endDate) { from = now; renderFrom(); refresh() })
            }
            renderFrom()
            col.addView(scroll)
            col.addView(Ui.dotted(act))
            col.addView(result)
            refresh()
            col.addView(Ui.buttonRow(act,
                Ui.secondaryButton(act, "No renueva") {
                    d.dismiss()
                    Ui.confirm(act, "No renueva", "La venta de ${sale.clientName} pasará a \"Finalizada\" y no volverá a avisar.", "Confirmar") {
                        db.updateSale(sale.copy(status = Sale.STATUS_FINALIZADA, reminderAt = 0))
                        Reminders.cancel(act, sale.id)
                        Reminders.dismissNotification(act, sale.id)
                        Ui.toast(act, "Venta finalizada")
                        onDone()
                    }
                },
                Ui.primaryButton(act, "Renovar", R.drawable.ic_refresh) {
                    if (!picker.isValid()) return@primaryButton
                    Reminders.cancel(act, sale.id)
                    db.renew(sale, picker.value, picker.unit, from)
                    Reminders.dismissNotification(act, sale.id)
                    Reminders.schedule(act, sale.id)
                    d.dismiss()
                    Ui.toast(act, "Renovada hasta el ${Dates.short(Dates.addDuration(from, picker.value, picker.unit))}")
                    onDone()
                }))
        }
    }

    fun history(act: Activity, sale: Sale) {
        val list = Db.get(act).renewals(sale.id)
        Ui.dialog(act, "Historial de renovaciones") { col, d ->
            col.addView(Ui.secondary(act, "${sale.clientName} · ${sale.productName}"))
            if (list.isEmpty()) {
                col.addView(Ui.text(act, "Aún no hay renovaciones.", 15f).margins(0, 12, 0, 0))
            }
            list.forEachIndexed { i, r ->
                if (i > 0) col.addView(Ui.dotted(act)) else col.addView(Ui.dotted(act))
                col.addView(Ui.text(act, "Renovada el ${Dates.short(r.renewedAt)}", 15f, C.CARBON, 500))
                col.addView(Ui.secondary(act, "Vencía ${Dates.short(r.previousEnd)} → ahora ${Dates.short(r.newEnd)}"))
            }
            col.addView(Ui.buttonRow(act, Ui.primaryButton(act, "Cerrar") { d.dismiss() }))
        }
    }

    /** Selector de ícono para un producto. */
    fun iconPicker(act: Activity, current: String, onPick: (String) -> Unit) {
        Ui.dialog(act, "Elegir ícono") { col, d ->
            var row: LinearLayout? = null
            Icons.all.entries.forEachIndexed { i, (key, res) ->
                if (i % 4 == 0) {
                    row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                    col.addView(row, lp().apply { topMargin = act.dp(8) })
                }
                val cell = LinearLayout(act).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    val circle = Ui.iconCircle(act, res, 52)
                    if (key == current) circle.background = Ui.shape(act, C.ARENA, C.CARBON, 2.5f, 100f)
                    addView(circle)
                    contentDescription = key
                    Ui.clickable(this, 100f) { d.dismiss(); onPick(key) }
                }
                row!!.addView(cell, LinearLayout.LayoutParams(0, WRAP, 1f))
            }
            col.addView(Ui.buttonRow(act, Ui.secondaryButton(act, "Cancelar") { d.dismiss() }))
        }
    }
}
