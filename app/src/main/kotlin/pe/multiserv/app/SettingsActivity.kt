package pe.multiserv.app

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class SettingsActivity : Activity() {
    private lateinit var col: LinearLayout
    private lateinit var prefs: Prefs

    companion object {
        private const val REQ_EXPORT = 10
        private const val REQ_IMPORT = 11
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Ui.topBar(this, "Ajustes"))
        val (sv, c) = Ui.scrollColumn(this)
        col = c
        root.addView(sv, lp(MATCH, 0, 1f))
        Ui.setContent(this, root)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun row(icon: Int, title: String, subtitle: String, trailing: android.view.View? = null, onClick: (() -> Unit)? = null) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(0, dp(6), 0, dp(6))
            addView(Ui.iconCircle(this@SettingsActivity, icon, 42))
            addView(LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(Ui.text(this@SettingsActivity, title, 16f, C.CARBON, 500))
                addView(Ui.secondary(this@SettingsActivity, subtitle, 13.5f))
            }, lp(0, WRAP, 1f).apply { leftMargin = dp(14); rightMargin = dp(8) })
            if (trailing != null) addView(trailing)
            if (onClick != null) {
                background = Ui.ripple(this@SettingsActivity, null, 18f)
                isClickable = true
                setOnClickListener { onClick() }
            }
        }

    private fun render() {
        col.removeAllViews()

        // ---- Recordatorios ----
        col.addView(Ui.sectionTitle(this, "Recordatorios"))
        col.addView(Ui.card(this).apply {
            val sw = Switch(this@SettingsActivity).apply {
                isChecked = prefs.remindersEnabled
                contentDescription = "Activar recordatorios"
                setOnCheckedChangeListener { _, on ->
                    prefs.remindersEnabled = on
                    Thread { Reminders.rescheduleAll(this@SettingsActivity) }.start()
                    render()
                }
            }
            addView(row(R.drawable.ic_bell, "Avisos de vencimiento",
                if (prefs.remindersEnabled) "Activados: 2 días antes y el día que vence" else "Desactivados", sw))
            addView(Ui.dotted(this@SettingsActivity))
            addView(row(R.drawable.ic_clock, "Hora del aviso", Dates.time(prefs.reminderHour, prefs.reminderMinute),
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) {
                TimePickerDialog(this@SettingsActivity, { _, h, m ->
                    prefs.reminderHour = h; prefs.reminderMinute = m
                    Db.get(this@SettingsActivity).sales().forEach { Db.get(this@SettingsActivity).setReminder(it.id, 0) }
                    Thread { Reminders.rescheduleAll(this@SettingsActivity) }.start()
                    render()
                }, prefs.reminderHour, prefs.reminderMinute, false).show()
            })
        })

        // ---- Permisos ----
        col.addView(Ui.sectionTitle(this, "Permisos"))
        col.addView(Ui.card(this).apply {
            val ok = "Listo"
            addView(row(R.drawable.ic_bell, "Notificaciones",
                if (Reminders.notificationsAllowed(this@SettingsActivity)) ok else "Pendiente: toca para permitir",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) { openPermissions() })
            addView(Ui.dotted(this@SettingsActivity))
            addView(row(R.drawable.ic_clock, "Alarmas exactas",
                if (Reminders.canExact(this@SettingsActivity)) ok else "Pendiente: toca para permitir",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) { openPermissions() })
            addView(Ui.dotted(this@SettingsActivity))
            addView(row(R.drawable.ic_battery, "Batería sin restricciones",
                if (Reminders.batteryUnrestricted(this@SettingsActivity)) ok else "Recomendado: toca para configurar",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) { openPermissions() })
        })

        // ---- Respaldo ----
        col.addView(Ui.sectionTitle(this, "Copia de seguridad"))
        col.addView(Ui.card(this).apply {
            addView(Ui.secondary(this@SettingsActivity,
                "Guarda un .zip con tus productos, mensajes, imágenes y ventas. Úsalo para pasar tus datos a otro teléfono.", 14f)
                .margins(0, 0, 0, 6))
            addView(row(R.drawable.ic_download, "Exportar copia de seguridad", "Crea un archivo .zip",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) {
                val name = "MultiServ-copia-${LocalDate.now().format(DateTimeFormatter.ISO_DATE)}.zip"
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "application/zip"; putExtra(Intent.EXTRA_TITLE, name)
                }, REQ_EXPORT)
            })
            addView(Ui.dotted(this@SettingsActivity))
            addView(row(R.drawable.ic_upload, "Importar copia", "Reemplaza los datos actuales",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) {
                Ui.confirm(this@SettingsActivity, "Importar copia",
                    "Los datos actuales se reemplazarán por los de la copia. ¿Continuar?", "Elegir archivo") {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                    }, REQ_IMPORT)
                }
            })
        })

        // ---- Depuración ----
        col.addView(Ui.sectionTitle(this, "Modo de prueba"))
        col.addView(Ui.card(this).apply {
            addView(Ui.secondary(this@SettingsActivity,
                "Para comprobar que los avisos llegan sin esperar días.", 14f).margins(0, 0, 0, 6))
            addView(row(R.drawable.ic_bug, "Aviso de prueba en 1 minuto", "Elige una venta y recibe su aviso en 60 segundos",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) { testReminder(false) })
            addView(Ui.dotted(this@SettingsActivity))
            addView(row(R.drawable.ic_bell, "Mostrar aviso ahora", "Muestra la notificación de una venta al instante",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) { testReminder(true) })
            addView(Ui.dotted(this@SettingsActivity))
            addView(row(R.drawable.ic_user, "Crear venta de prueba", "Cliente de prueba que vence en 2 días (aviso inmediato)",
                Ui.icon(this@SettingsActivity, R.drawable.ic_chevron, 20)) { createDemoSale() })
        })

        col.addView(Ui.secondary(this, "MultiServ ${versionName()} · funciona sin internet", 13f).apply { gravity = Gravity.CENTER }
            .margins(0, 18, 0, 0))
    }

    private fun versionName() = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: ""

    private fun openPermissions() = startActivity(Intent(this, PermissionsActivity::class.java))

    private fun testReminder(now: Boolean) {
        val sales = Db.get(this).sales().filter { !it.finalized }
        if (sales.isEmpty()) {
            Ui.toast(this, "Primero registra una venta o crea la venta de prueba"); return
        }
        if (!Reminders.notificationsAllowed(this)) {
            Ui.toast(this, "Permite las notificaciones primero"); openPermissions(); return
        }
        Ui.dialog(this, "Elige una venta") { c, d ->
            sales.forEachIndexed { i, s ->
                if (i > 0) c.addView(Ui.dotted(this))
                c.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    minimumHeight = dp(52)
                    gravity = Gravity.CENTER_VERTICAL
                    background = Ui.ripple(this@SettingsActivity, null, 14f)
                    isClickable = true
                    addView(Ui.text(this@SettingsActivity, s.clientName, 16f, C.CARBON, 500))
                    addView(Ui.secondary(this@SettingsActivity, "${s.productName} · vence ${Dates.short(s.endDate)}", 13f))
                    setOnClickListener {
                        d.dismiss()
                        if (now) {
                            Reminders.notify(this@SettingsActivity, s)
                        } else {
                            Reminders.testInOneMinute(this@SettingsActivity, s.id)
                            Ui.toast(this@SettingsActivity, "Aviso programado en 1 minuto")
                        }
                    }
                })
            }
            c.addView(Ui.buttonRow(this, Ui.secondaryButton(this, "Cancelar") { d.dismiss() }))
        }
    }

    private fun createDemoSale() {
        val now = System.currentTimeMillis()
        val id = Db.get(this).insertSale(Sale(0, "Cliente de prueba", "Netflix", 2, DurationUnit.DAYS, now,
            Dates.addDuration(now, 2, DurationUnit.DAYS), "Venta creada desde el modo de prueba", Sale.STATUS_ACTIVA, 0, 0))
        Reminders.schedule(this, id)
        Ui.toast(this, "Venta de prueba creada")
    }

    @Deprecated("API clásica del framework (sin AndroidX)")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        Thread {
            val msg = try {
                when (requestCode) {
                    REQ_EXPORT -> { Backup.export(this, uri); "Copia exportada" }
                    REQ_IMPORT -> if (Backup.import(this, uri)) "Copia importada" else "El archivo no es una copia de MultiServ"
                    else -> null
                }
            } catch (e: Exception) {
                "No se pudo completar: ${e.message ?: "error desconocido"}"
            }
            runOnUiThread {
                if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                render()
            }
        }.start()
    }
}
