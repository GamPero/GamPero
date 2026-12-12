package pe.multiserv.app

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import java.util.concurrent.TimeUnit

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Reminders.createChannel(this)
        Reminders.scheduleDailyJob(this)
    }
}

object Reminders {
    const val CHANNEL = "vencimientos"
    const val EXTRA_SALE = "sale_id"
    const val EXTRA_RENEW = "renew_sale_id"
    const val EXTRA_TAB = "tab"
    const val ACTION_FIRE = "pe.multiserv.app.FIRE"
    const val ACTION_COPY = "pe.multiserv.app.COPY"
    const val ACTION_SNOOZE = "pe.multiserv.app.SNOOZE"
    private const val DAILY_JOB_ID = 4201

    fun createChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Vencimientos", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Avisos 2 días antes y el día en que vence la membresía de un cliente"
                enableVibration(true)
            }
        )
    }

    fun scheduleDailyJob(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(DAILY_JOB_ID) != null) return
        js.schedule(
            JobInfo.Builder(DAILY_JOB_ID, ComponentName(ctx, DailyJobService::class.java))
                .setPeriodic(TimeUnit.HOURS.toMillis(24), TimeUnit.HOURS.toMillis(4))
                .setPersisted(true)
                .build()
        )
    }

    fun canExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    fun notificationsAllowed(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val perm = Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return perm && nm.areNotificationsEnabled()
    }

    fun batteryUnrestricted(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    private fun alarmIntent(ctx: Context, saleId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, saleId.toInt(),
            Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_SALE, saleId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun setAlarm(ctx: Context, saleId: Long, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(ctx, saleId)
        if (canExact(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(ctx: Context, saleId: Long) {
        ctx.getSystemService(AlarmManager::class.java).cancel(alarmIntent(ctx, saleId))
        Db.get(ctx).setReminder(saleId, 0)
    }

    fun dismissNotification(ctx: Context, saleId: Long) {
        ctx.getSystemService(NotificationManager::class.java).cancel(saleId.toInt())
    }

    /**
     * Programa (o reprograma) el aviso de una venta. Si ya estamos dentro de los 2 días previos
     * y aún no se avisó, notifica de inmediato.
     */
    fun schedule(ctx: Context, saleId: Long, notifyIfDue: Boolean = true) {
        val db = Db.get(ctx)
        var sale = db.sale(saleId) ?: return
        val prefs = Prefs(ctx)
        if (sale.finalized || !prefs.remindersEnabled) {
            cancel(ctx, saleId); return
        }
        val now = System.currentTimeMillis()
        val h = prefs.reminderHour
        val m = prefs.reminderMinute
        if (notifyIfDue && ReminderPlan.shouldNotifyNow(sale.endDate, sale.notifiedAt, now, h, m) && notify(ctx, sale)) {
            db.setNotified(sale.id, now)
            sale = sale.copy(notifiedAt = now)
        }
        // Un "Más tarde" pendiente se respeta.
        val snoozed = sale.reminderAt > now && sale.reminderAt !in ReminderPlan.candidates(sale.endDate, h, m)
        val next = if (snoozed) sale.reminderAt else ReminderPlan.next(sale.endDate, sale.notifiedAt, now, h, m)
        if (next > 0) {
            setAlarm(ctx, sale.id, next)
            db.setReminder(sale.id, next)
        } else {
            cancel(ctx, sale.id)
        }
    }

    /** Reprograma todo (arranque, cambio de hora o zona horaria, importar copia, ajustes). */
    fun rescheduleAll(ctx: Context) {
        val db = Db.get(ctx)
        val enabled = Prefs(ctx).remindersEnabled
        val now = System.currentTimeMillis()
        for (s in db.sales()) {
            if (!enabled || s.finalized || s.endDate <= now) {
                ctx.getSystemService(AlarmManager::class.java).cancel(alarmIntent(ctx, s.id))
                if (s.reminderAt != 0L) db.setReminder(s.id, 0)
                continue
            }
            // Si un aviso programado se perdió (teléfono apagado), se avisa ahora.
            if (s.reminderAt in 1..now && s.reminderAt > s.notifiedAt && notify(ctx, s)) {
                db.setNotified(s.id, now); db.setReminder(s.id, 0)
            }
            schedule(ctx, s.id)
        }
    }

    /** Llega la alarma de una venta. */
    fun fire(ctx: Context, saleId: Long) {
        val db = Db.get(ctx)
        val sale = db.sale(saleId) ?: return
        if (sale.finalized || !Prefs(ctx).remindersEnabled) return
        val now = System.currentTimeMillis()
        db.setReminder(sale.id, 0)
        if (now >= sale.endDate) return
        // Si las notificaciones están bloqueadas, el aviso no se da por hecho.
        if (notify(ctx, sale)) db.setNotified(sale.id, now)
        schedule(ctx, sale.id, notifyIfDue = false)
    }

    fun snooze(ctx: Context, saleId: Long) {
        val at = System.currentTimeMillis() + ReminderPlan.SNOOZE_MS
        setAlarm(ctx, saleId, at)
        Db.get(ctx).setReminder(saleId, at)
        dismissNotification(ctx, saleId)
    }

    /** Aviso de prueba en 1 minuto (modo depuración). */
    fun testInOneMinute(ctx: Context, saleId: Long) {
        val at = System.currentTimeMillis() + 60_000
        setAlarm(ctx, saleId, at)
        Db.get(ctx).setReminder(saleId, at)
    }

    fun renewalMessage(ctx: Context, sale: Sale): String {
        val body = Db.get(ctx).renewalTemplate(sale.productName)?.body ?: Vars.DEFAULT_RENEWAL
        return Vars.fill(body, sale.clientName, sale.productName, sale.endDate)
    }

    fun copyRenewal(ctx: Context, sale: Sale) {
        ctx.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Mensaje de renovación", renewalMessage(ctx, sale)))
    }

    /** Muestra el aviso; devuelve false si las notificaciones están bloqueadas. */
    fun notify(ctx: Context, sale: Sale): Boolean {
        if (!notificationsAllowed(ctx)) return false
        val id = sale.id.toInt()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(
            ctx, id * 10 + 1,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_TAB, "ventas").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            flags
        )
        val renew = PendingIntent.getActivity(
            ctx, id * 10 + 2,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_RENEW, sale.id).putExtra(EXTRA_TAB, "ventas")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            flags
        )
        val copy = PendingIntent.getBroadcast(
            ctx, id * 10 + 3,
            Intent(ctx, ActionReceiver::class.java).setAction(ACTION_COPY).putExtra(EXTRA_SALE, sale.id), flags
        )
        val later = PendingIntent.getBroadcast(
            ctx, id * 10 + 4,
            Intent(ctx, ActionReceiver::class.java).setAction(ACTION_SNOOZE).putExtra(EXTRA_SALE, sale.id), flags
        )
        val today = Dates.daysLeft(sale.endDate, System.currentTimeMillis()) <= 0
        val text = Vars.notificationText(sale)
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(C.CARBON)
            .setContentTitle(if (today) "Vence hoy" else "Vence pronto")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Renovar", renew).build())
            .addAction(Notification.Action.Builder(null, "Copiar mensaje", copy).build())
            .addAction(Notification.Action.Builder(null, "Más tarde", later).build())
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
        return true
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(Reminders.EXTRA_SALE, -1)
        if (id > 0) Reminders.fire(ctx, id)
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(Reminders.EXTRA_SALE, -1)
        val sale = Db.get(ctx).sale(id) ?: return
        when (intent.action) {
            Reminders.ACTION_COPY -> {
                Reminders.copyRenewal(ctx, sale)
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, "Mensaje copiado", Toast.LENGTH_SHORT).show()
                Reminders.dismissNotification(ctx, id)
            }
            Reminders.ACTION_SNOOZE -> {
                Reminders.snooze(ctx, id)
                Toast.makeText(ctx, "Te aviso en 3 horas", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                Reminders.createChannel(ctx)
                Reminders.scheduleDailyJob(ctx)
                if (intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED) {
                    // Los momentos de aviso cambian con la hora o la zona: se recalculan desde cero.
                    val db = Db.get(ctx)
                    db.sales().forEach { if (it.reminderAt != 0L) db.setReminder(it.id, 0) }
                }
                Reminders.rescheduleAll(ctx)
            } finally {
                pending.finish()
            }
        }.start()
    }
}

/** Respaldo diario: si alguna alarma se perdió, avisa y vuelve a programar. */
class DailyJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            try {
                Reminders.rescheduleAll(this)
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
