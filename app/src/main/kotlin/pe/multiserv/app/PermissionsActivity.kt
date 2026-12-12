package pe.multiserv.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

/** Pantalla explicativa para permitir notificaciones, alarmas exactas y batería sin restricciones. */
class PermissionsActivity : Activity() {
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val (sv, c) = Ui.scrollColumn(this)
        col = c
        root.addView(sv, lp(MATCH, 0, 1f))
        root.addView(LinearLayout(this).apply {
            setPadding(dp(16), dp(6), dp(16), dp(12))
            addView(Ui.primaryButton(this@PermissionsActivity, "Continuar") {
                Prefs(this@PermissionsActivity).onboardingDone = true
                Reminders.rescheduleAll(this@PermissionsActivity)
                finish()
            }, lp())
        })
        Ui.setContent(this, root)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        col.removeAllViews()
        col.addView(ImageView(this).apply {
            setImageResource(R.drawable.ilustracion)
            adjustViewBounds = true
            contentDescription = null
            background = Ui.shape(this@PermissionsActivity, C.CREMA, null, radiusDp = 28f)
            clipToOutline = true
        }, lp().apply { topMargin = dp(12) })
        col.addView(Ui.text(this, "Para avisarte a tiempo", 24f, C.CARBON, 600).margins(4, 16, 4, 6))
        col.addView(Ui.secondary(this,
            "MultiServ te avisa 2 días antes de que venza la membresía de cada cliente, y el mismo día. " +
                "Todo funciona sin internet y tus datos se quedan en tu teléfono.", 15f).margins(4, 0, 4, 12))

        step(R.drawable.ic_bell, "Notificaciones",
            "Para mostrarte el aviso con los botones Renovar, Copiar mensaje y Más tarde.",
            Reminders.notificationsAllowed(this), "Permitir") {
            if (Build.VERSION.SDK_INT >= 33 && shouldAskRuntime()) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
            } else {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        step(R.drawable.ic_clock, "Alarmas exactas",
            "Para que el aviso llegue a la hora exacta (9:00 a. m. por defecto) y no horas después.",
            Reminders.canExact(this), "Permitir") {
            if (Build.VERSION.SDK_INT >= 31) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
        step(R.drawable.ic_battery, "Batería sin restricciones",
            "Algunos teléfonos cierran las apps en segundo plano para ahorrar batería y los avisos no llegan. " +
                "Sin restricciones, MultiServ puede avisarte aunque no la abras en días. Casi no gasta batería.",
            Reminders.batteryUnrestricted(this), "Configurar") { requestBattery() }
    }

    private var asked = false
    private fun shouldAskRuntime(): Boolean {
        // Si el usuario ya rechazó dos veces, Android no vuelve a mostrar el diálogo: se abren los ajustes.
        val first = !asked
        asked = true
        return first || shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    @SuppressLint("BatteryLife")
    private fun requestBattery() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        runCatching { startActivity(direct) }.onFailure {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun step(icon: Int, title: String, body: String, done: Boolean, action: String, f: () -> Unit) {
        col.addView(Ui.card(this).apply {
            addView(LinearLayout(this@PermissionsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Ui.iconCircle(this@PermissionsActivity, icon, 44))
                addView(Ui.text(this@PermissionsActivity, title, 17f, C.CARBON, 600), lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
                if (done) addView(LinearLayout(this@PermissionsActivity).apply {
                    gravity = Gravity.CENTER
                    background = Ui.shape(this@PermissionsActivity, C.CARBON, null, radiusDp = 100f)
                    addView(Ui.icon(this@PermissionsActivity, R.drawable.ic_check, 18, C.CREMA))
                    contentDescription = "Listo"
                }, LinearLayout.LayoutParams(dp(32), dp(32)))
            })
            addView(Ui.secondary(this@PermissionsActivity, body, 14.5f).margins(0, 10, 0, 0))
            if (!done) addView(LinearLayout(this@PermissionsActivity).apply {
                gravity = Gravity.END
                addView(Ui.smallButton(this@PermissionsActivity, action, null, filled = true) { f() })
            }, lp().apply { topMargin = dp(10) })
        })
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }
}
