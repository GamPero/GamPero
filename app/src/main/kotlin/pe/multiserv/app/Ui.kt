package pe.multiserv.app

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView

object C {
    val CREMA = Color.parseColor("#F3E2D0")
    val SUPERFICIE = Color.parseColor("#F8EDE0")
    val CARBON = Color.parseColor("#222222")
    val SECUNDARIO = Color.parseColor("#5B4A3B")
    val ARENA = Color.parseColor("#EBCFB0")
    val PUNTEADO = Color.parseColor("#D9B896")
    val RIPPLE = Color.parseColor("#22222222")
}

fun Context.dp(v: Number): Int = TypedValue.applyDimension(
    TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
).toInt()

fun View.dp(v: Number) = context.dp(v)

fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, weight: Float = 0f) =
    LinearLayout.LayoutParams(w, h, weight)

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun <T : View> T.margins(l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): T {
    val p = layoutParams as? ViewGroup.MarginLayoutParams ?: lp()
    p.setMargins(dp(l), dp(t), dp(r), dp(b))
    layoutParams = p
    return this
}

fun <T : View> T.pad(h: Int, v: Int = h): T {
    setPadding(dp(h), dp(v), dp(h), dp(v)); return this
}

fun <T : View> T.onClick(f: (View) -> Unit): T {
    setOnClickListener { f(it) }; return this
}

object Fonts {
    private var cache: Array<Typeface>? = null
    private fun load(ctx: Context): Array<Typeface> = cache ?: arrayOf(
        ctx.resources.getFont(R.font.outfit_regular),
        ctx.resources.getFont(R.font.outfit_medium),
        ctx.resources.getFont(R.font.outfit_semibold),
    ).also { cache = it }

    fun regular(ctx: Context) = load(ctx)[0]
    fun medium(ctx: Context) = load(ctx)[1]
    fun semibold(ctx: Context) = load(ctx)[2]
}

/** Línea punteada (divisor) dibujada con puntos redondos. */
class DottedLine(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.PUNTEADO }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(6))
    }

    override fun onDraw(canvas: Canvas) {
        val r = dp(1.6f).toFloat()
        val gap = dp(7).toFloat()
        var x = r
        val y = height / 2f
        while (x < width - r) {
            canvas.drawCircle(x, y, r, paint); x += gap
        }
    }
}

object Ui {
    fun shape(ctx: Context, fill: Int, stroke: Int? = C.CARBON, strokeDp: Float = 2.5f, radiusDp: Float = 28f) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = ctx.dp(radiusDp).toFloat()
            if (stroke != null) setStroke(ctx.dp(strokeDp), stroke)
        }

    fun ripple(ctx: Context, content: Drawable?, radiusDp: Float = 28f): Drawable =
        RippleDrawable(ColorStateList.valueOf(C.RIPPLE), content, shape(ctx, Color.BLACK, null, radiusDp = radiusDp))

    fun text(ctx: Context, s: CharSequence, size: Float = 15f, color: Int = C.CARBON, weight: Int = 400) =
        TextView(ctx).apply {
            text = s
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            typeface = when {
                weight >= 600 -> Fonts.semibold(ctx)
                weight >= 500 -> Fonts.medium(ctx)
                else -> Fonts.regular(ctx)
            }
            setLineSpacing(0f, 1.12f)
        }

    fun secondary(ctx: Context, s: CharSequence, size: Float = 14f) = text(ctx, s, size, C.SECUNDARIO)

    fun sectionTitle(ctx: Context, s: String) = text(ctx, s, 18f, C.CARBON, 600).margins(4, 20, 4, 10)

    fun card(ctx: Context, padDp: Int = 16): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(ctx, C.SUPERFICIE)
        setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
        layoutParams = lp().apply { bottomMargin = dp(12) }
    }

    /** Hace "clicable" una tarjeta con ripple manteniendo su fondo. */
    fun clickable(v: View, radiusDp: Float = 28f, f: () -> Unit) {
        v.foreground = ripple(v.context, null, radiusDp)
        v.isClickable = true
        v.setOnClickListener { f() }
    }

    fun icon(ctx: Context, res: Int, sizeDp: Int = 24, tint: Int = C.CARBON) = ImageView(ctx).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    /** Ícono dentro de un círculo arena. */
    fun iconCircle(ctx: Context, res: Int, sizeDp: Int = 46) = FrameLayout(ctx).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.ARENA) }
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        addView(ImageView(ctx).apply {
            setImageResource(res)
            imageTintList = ColorStateList.valueOf(C.CARBON)
        }, FrameLayout.LayoutParams(dp(sizeDp * 0.52f), dp(sizeDp * 0.52f), Gravity.CENTER))
    }

    fun iconButton(ctx: Context, res: Int, desc: String, tint: Int = C.CARBON, f: (View) -> Unit) = ImageView(ctx).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        contentDescription = desc
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = RippleDrawable(ColorStateList.valueOf(C.RIPPLE), null, null)
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        setOnClickListener(f)
    }

    private fun pill(ctx: Context, label: String, iconRes: Int?, fill: Int, fg: Int, stroke: Int?, f: (View) -> Unit) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(50)
            setPadding(dp(22), dp(10), dp(22), dp(10))
            background = ripple(ctx, shape(ctx, fill, stroke, 2.5f, 100f), 100f)
            isClickable = true
            contentDescription = label
            if (iconRes != null) addView(icon(ctx, iconRes, 20, fg).margins(0, 0, 8, 0))
            addView(text(ctx, label, 16f, fg, 500))
            setOnClickListener(f)
        }

    fun primaryButton(ctx: Context, label: String, iconRes: Int? = null, f: (View) -> Unit) =
        pill(ctx, label, iconRes, C.CARBON, C.CREMA, C.CARBON, f)

    fun secondaryButton(ctx: Context, label: String, iconRes: Int? = null, f: (View) -> Unit) =
        pill(ctx, label, iconRes, Color.TRANSPARENT, C.CARBON, C.CARBON, f)

    /** Botón pequeño de borde (p. ej. "Copiar" en las tarjetas). */
    fun smallButton(ctx: Context, label: String, iconRes: Int?, filled: Boolean = false, f: (View) -> Unit) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            minimumWidth = dp(48)
            setPadding(dp(16), dp(6), dp(16), dp(6))
            val fg = if (filled) C.CREMA else C.CARBON
            background = ripple(ctx, shape(ctx, if (filled) C.CARBON else Color.TRANSPARENT, C.CARBON, 2f, 100f), 100f)
            isClickable = true
            contentDescription = label
            if (iconRes != null) addView(icon(ctx, iconRes, 18, fg).margins(0, 0, 6, 0))
            addView(text(ctx, label, 14f, fg, 500))
            setOnClickListener(f)
        }

    /** Chip de filtro o atajo. */
    fun chip(ctx: Context, label: String, selected: Boolean, f: (View) -> Unit) = TextView(ctx).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Fonts.medium(ctx)
        gravity = Gravity.CENTER
        minHeight = dp(40)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        setTextColor(if (selected) C.CREMA else C.CARBON)
        background = ripple(ctx, shape(ctx, if (selected) C.CARBON else Color.TRANSPARENT, C.CARBON, 2f, 100f), 100f)
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(8) }
        setOnClickListener(f)
    }

    /** Chip de estado de una venta. */
    fun statusChip(ctx: Context, label: String, state: SaleState) = TextView(ctx).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Fonts.medium(ctx)
        setPadding(dp(12), dp(5), dp(12), dp(5))
        val (fill, fg, stroke) = when (state) {
            SaleState.SOON, SaleState.TODAY -> Triple(C.ARENA, C.CARBON, C.CARBON)
            SaleState.EXPIRED -> Triple(C.CARBON, C.CREMA, C.CARBON)
            SaleState.FINALIZED -> Triple(Color.TRANSPARENT, C.SECUNDARIO, C.SECUNDARIO)
            SaleState.ACTIVE -> Triple(C.ARENA, C.CARBON, null)
        }
        setTextColor(fg)
        background = shape(ctx, fill, stroke, 2f, 100f)
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP)
    }

    fun chipRow(ctx: Context): Pair<HorizontalScrollView, LinearLayout> {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(4), 0, dp(4), 0) }
        val scroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(row)
        }
        return scroll to row
    }

    fun dotted(ctx: Context) = DottedLine(ctx).apply { layoutParams = lp().apply { topMargin = dp(10); bottomMargin = dp(10) } }

    fun input(ctx: Context, hint: String, value: String = "", multiline: Boolean = false, numeric: Boolean = false) =
        EditText(ctx).apply {
            setText(value)
            this.hint = hint
            setTextColor(C.CARBON)
            setHintTextColor(C.SECUNDARIO)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Fonts.regular(ctx)
            background = shape(ctx, C.SUPERFICIE, C.CARBON, 2f, 20f)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            minHeight = dp(52)
            inputType = when {
                numeric -> InputType.TYPE_CLASS_NUMBER
                multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            }
            if (multiline) {
                gravity = Gravity.TOP or Gravity.START
                minLines = 5
                isSingleLine = false
            } else {
                isSingleLine = true
                imeOptions = EditorInfo.IME_ACTION_NEXT
            }
            layoutParams = lp()
        }

    fun label(ctx: Context, s: String) = text(ctx, s, 14f, C.SECUNDARIO, 500).margins(4, 16, 4, 6)

    fun searchField(ctx: Context, hint: String, value: String, onChange: (String) -> Unit): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = shape(ctx, C.SUPERFICIE, C.CARBON, 2f, 100f)
            setPadding(dp(16), 0, dp(8), 0)
            minimumHeight = dp(50)
            addView(icon(ctx, R.drawable.ic_search, 20))
            val et = EditText(ctx).apply {
                setText(value)
                this.hint = hint
                background = null
                setTextColor(C.CARBON)
                setHintTextColor(C.SECUNDARIO)
                typeface = Fonts.regular(ctx)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                isSingleLine = true
                imeOptions = EditorInfo.IME_ACTION_SEARCH
                setPadding(dp(10), dp(10), dp(4), dp(10))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) = onChange(s?.toString() ?: "")
                })
            }
            addView(et, lp(0, WRAP, 1f))
            layoutParams = lp().apply { bottomMargin = dp(12) }
        }

    /** Encabezado de pantalla secundaria: atrás + título + acciones. */
    fun topBar(act: Activity, title: String, vararg actions: View): LinearLayout = LinearLayout(act).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(6), dp(4), dp(6))
        addView(iconButton(act, R.drawable.ic_back, "Atrás") { act.finish() })
        addView(text(act, title, 21f, C.CARBON, 600).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        }, lp(0, WRAP, 1f).apply { leftMargin = dp(4) })
        actions.forEach { addView(it) }
    }

    /** Columna desplazable con padding estándar. */
    fun scrollColumn(ctx: Context): Pair<ScrollView, LinearLayout> {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }
        val sv = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        return sv to col
    }

    /** Estado vacío con el personaje de la marca. */
    fun emptyState(ctx: Context, title: String, body: String): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(24), dp(16), dp(24), dp(24))
        addView(ImageView(ctx).apply {
            setImageResource(R.drawable.personaje)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            contentDescription = null
            background = shape(ctx, Color.TRANSPARENT, null)
            clipToOutline = true
        }, LinearLayout.LayoutParams(dp(180), dp(198)))
        addView(text(ctx, title, 18f, C.CARBON, 600).apply { gravity = Gravity.CENTER }.margins(0, 12, 0, 4))
        addView(secondary(ctx, body, 15f).apply { gravity = Gravity.CENTER })
    }

    /** Aplica el espacio de las barras del sistema y del teclado (edge-to-edge en Android 15). */
    fun applyInsets(root: View) {
        val base = intArrayOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val sys = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(base[0] + sys.left, base[1] + sys.top, base[2] + sys.right, base[3] + maxOf(sys.bottom, ime.bottom))
                WindowInsets.CONSUMED
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    base[0] + insets.systemWindowInsetLeft, base[1] + insets.systemWindowInsetTop,
                    base[2] + insets.systemWindowInsetRight, base[3] + insets.systemWindowInsetBottom
                )
                @Suppress("DEPRECATION")
                insets.consumeSystemWindowInsets()
            }
        }
        root.requestApplyInsets()
    }

    fun setContent(act: Activity, root: View) {
        root.setBackgroundColor(C.CREMA)
        if (Build.VERSION.SDK_INT >= 30) {
            act.window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            root.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        act.setContentView(root)
        applyInsets(root)
    }

    // ---------- Menú de tres puntos ----------

    data class MenuItem(val label: String, val iconRes: Int, val action: () -> Unit)

    fun menu(anchor: View, items: List<MenuItem>) {
        val ctx = anchor.context
        val list = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(ctx, C.SUPERFICIE, C.CARBON, 2.5f, 22f)
            setPadding(0, dp(6), 0, dp(6))
        }
        val popup = PopupWindow(list, ctx.dp(240), WRAP, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 0f
            isOutsideTouchable = true
        }
        items.forEachIndexed { i, item ->
            if (i > 0) list.addView(DottedLine(ctx).apply { layoutParams = lp().apply { leftMargin = dp(16); rightMargin = dp(16) } })
            list.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(48)
                setPadding(dp(16), dp(4), dp(16), dp(4))
                background = RippleDrawable(ColorStateList.valueOf(C.RIPPLE), null, null)
                isClickable = true
                addView(icon(ctx, item.iconRes, 20).margins(0, 0, 12, 0))
                addView(text(ctx, item.label, 15f, C.CARBON, 500))
                setOnClickListener { popup.dismiss(); item.action() }
            })
        }
        popup.showAsDropDown(anchor, -ctx.dp(190), -ctx.dp(8), Gravity.START)
    }

    // ---------- Diálogos ----------

    /** Diálogo con estilo MultiServ; [build] agrega contenido a la columna. */
    fun dialog(ctx: Context, title: String, build: (LinearLayout, Dialog) -> Unit): Dialog {
        val d = Dialog(ctx, R.style.Theme_MultiServ_Sheet)
        val (sv, col) = scrollColumn(ctx)
        col.setPadding(ctx.dp(22), ctx.dp(22), ctx.dp(22), ctx.dp(18))
        sv.background = shape(ctx, C.SUPERFICIE, C.CARBON, 2.5f, 28f)
        col.addView(text(ctx, title, 20f, C.CARBON, 600).margins(0, 0, 0, 8))
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        build(col, d)
        d.setContentView(sv)
        d.window?.setLayout((ctx.resources.displayMetrics.widthPixels * 0.9f).toInt(), WRAP)
        d.show()
        return d
    }

    fun buttonRow(ctx: Context, vararg buttons: View): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END
        layoutParams = lp().apply { topMargin = dp(18) }
        buttons.forEachIndexed { i, b -> addView(b, LinearLayout.LayoutParams(WRAP, WRAP).apply { if (i > 0) leftMargin = dp(10) }) }
    }

    fun confirm(ctx: Context, title: String, message: String, okLabel: String = "Eliminar", onOk: () -> Unit) {
        dialog(ctx, title) { col, d ->
            col.addView(secondary(ctx, message, 15f))
            col.addView(buttonRow(ctx,
                secondaryButton(ctx, "Cancelar") { d.dismiss() },
                primaryButton(ctx, okLabel) { d.dismiss(); onOk() }))
        }
    }

    fun prompt(ctx: Context, title: String, hint: String, initial: String, okLabel: String = "Guardar", onOk: (String) -> Unit) {
        dialog(ctx, title) { col, d ->
            val et = input(ctx, hint, initial)
            et.setSelection(et.text.length)
            col.addView(et)
            col.addView(buttonRow(ctx,
                secondaryButton(ctx, "Cancelar") { d.dismiss() },
                primaryButton(ctx, okLabel) {
                    val v = et.text.toString().trim()
                    if (v.isEmpty()) {
                        et.error = "Escribe un nombre"
                    } else {
                        d.dismiss(); onOk(v)
                    }
                }))
            et.requestFocus()
            d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
    }

    // ---------- Aviso breve ("Copiado") ----------

    fun toast(act: Activity, message: String) {
        val decor = act.window.decorView as? FrameLayout ?: return
        val tv = text(act, message, 15f, C.CREMA, 500).apply {
            background = shape(act, C.CARBON, null, radiusDp = 100f)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            alpha = 0f
            tag = "ms_toast"
        }
        decor.findViewWithTag<View>("ms_toast")?.let { decor.removeView(it) }
        decor.addView(tv, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = act.dp(120)
        })
        tv.animate().alpha(1f).setDuration(150).withEndAction {
            tv.animate().alpha(0f).setStartDelay(1400).setDuration(250).withEndAction { decor.removeView(tv) }
        }
    }
}
