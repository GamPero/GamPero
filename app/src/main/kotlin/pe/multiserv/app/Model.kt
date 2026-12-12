package pe.multiserv.app

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Product(val id: Long, val name: String, val iconKey: String, val sortOrder: Int)

data class Template(
    val id: Long,
    val productId: Long,
    val title: String,
    val body: String,
    val createdAt: Long,
    val updatedAt: Long,
)

data class TemplateImage(val id: Long, val templateId: Long, val filePath: String, val sortOrder: Int)

data class Sale(
    val id: Long,
    val clientName: String,
    val productName: String,
    val durationValue: Int,
    val durationUnit: DurationUnit,
    val startDate: Long,
    val endDate: Long,
    val notes: String,
    val status: String,
    val reminderAt: Long,
    val notifiedAt: Long,
) {
    val finalized get() = status == STATUS_FINALIZADA

    companion object {
        const val STATUS_ACTIVA = "activa"
        const val STATUS_FINALIZADA = "finalizada"
    }
}

data class Renewal(val id: Long, val saleId: Long, val previousEnd: Long, val newEnd: Long, val renewedAt: Long)

enum class DurationUnit(val key: String, val singular: String, val plural: String) {
    HOURS("hours", "hora", "horas"),
    DAYS("days", "día", "días"),
    MONTHS("months", "mes", "meses"),
    YEARS("years", "año", "años");

    fun label(value: Int) = "$value ${if (value == 1) singular else plural}"

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: MONTHS
    }
}

/** Atajos rápidos de duración que se muestran en Añadir venta y Renovar. */
val QUICK_DURATIONS = listOf(
    24 to DurationUnit.HOURS,
    1 to DurationUnit.MONTHS,
    2 to DurationUnit.MONTHS,
    3 to DurationUnit.MONTHS,
    6 to DurationUnit.MONTHS,
    12 to DurationUnit.MONTHS,
    2 to DurationUnit.YEARS,
)

enum class SaleState { ACTIVE, SOON, TODAY, EXPIRED, FINALIZED }

/** Lógica pura de fechas (sin dependencias de Android) para poder probarla en la JVM. */
object Dates {
    val locale: Locale = Locale.forLanguageTag("es-PE")
    private val dateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy", locale)
    private val dateTimeFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", locale)
    private val longFmt = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", locale)

    fun zdt(millis: Long, zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(millis).atZone(zone)

    fun addDuration(start: Long, value: Int, unit: DurationUnit, zone: ZoneId = ZoneId.systemDefault()): Long {
        val z = zdt(start, zone)
        val v = value.toLong()
        val end = when (unit) {
            DurationUnit.HOURS -> z.plusHours(v)
            DurationUnit.DAYS -> z.plusDays(v)
            DurationUnit.MONTHS -> z.plusMonths(v)
            DurationUnit.YEARS -> z.plusYears(v)
        }
        return end.toInstant().toEpochMilli()
    }

    fun short(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String = dateFmt.format(zdt(millis, zone))
    fun shortWithTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String = dateTimeFmt.format(zdt(millis, zone))
    fun long(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String = longFmt.format(zdt(millis, zone))
    fun time(hour: Int, minute: Int): String {
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        return "%d:%02d %s".format(h12, minute, if (hour < 12) "a. m." else "p. m.")
    }

    /** Días de calendario entre hoy y el día de vencimiento (negativo si ya pasó). */
    fun daysLeft(end: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        ChronoUnit.DAYS.between(zdt(now, zone).toLocalDate(), zdt(end, zone).toLocalDate())

    fun state(sale: Sale, now: Long, zone: ZoneId = ZoneId.systemDefault()): SaleState {
        if (sale.finalized) return SaleState.FINALIZED
        if (now >= sale.endDate) return SaleState.EXPIRED
        val d = daysLeft(sale.endDate, now, zone)
        return when {
            d <= 0L -> SaleState.TODAY
            d <= 2L -> SaleState.SOON
            else -> SaleState.ACTIVE
        }
    }

    fun stateLabel(sale: Sale, now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        when (state(sale, now, zone)) {
            SaleState.FINALIZED -> "Finalizada"
            SaleState.EXPIRED -> "Vencida"
            SaleState.TODAY -> "Vence hoy"
            SaleState.SOON -> if (daysLeft(sale.endDate, now, zone) == 1L) "Vence mañana" else "Vence en 2 días"
            SaleState.ACTIVE -> {
                val d = daysLeft(sale.endDate, now, zone)
                "Activa · faltan $d días"
            }
        }

    fun at(date: LocalDate, hour: Int, minute: Int, zone: ZoneId): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
}

/** Cálculo de los momentos de aviso de una venta. */
object ReminderPlan {
    const val SNOOZE_MS = 3L * 60 * 60 * 1000
    private const val MIN_GAP_MS = 2L * 60 * 60 * 1000

    /**
     * Momentos de aviso: 2 días antes a la hora configurada y el día del vencimiento
     * (a la hora configurada, o al vencer si eso ocurre antes de esa hora).
     */
    fun candidates(endDate: Long, hour: Int, minute: Int, zone: ZoneId = ZoneId.systemDefault()): List<Long> {
        val endDay = Dates.zdt(endDate, zone).toLocalDate()
        val twoDaysBefore = Dates.at(endDay.minusDays(2), hour, minute, zone)
        val dayOf = minOf(Dates.at(endDay, hour, minute, zone), endDate)
        return listOf(twoDaysBefore, dayOf).distinct().sorted()
    }

    /** ¿Hay que avisar ya mismo? (al guardar una venta corta o si un aviso quedó atrasado). */
    fun shouldNotifyNow(endDate: Long, notifiedAt: Long, now: Long, hour: Int, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (now >= endDate) return false
        val first = candidates(endDate, hour, minute, zone).first()
        return now >= first && notifiedAt < first
    }

    /** Siguiente aviso programable, o 0 si no queda ninguno. */
    fun next(endDate: Long, notifiedAt: Long, now: Long, hour: Int, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
        candidates(endDate, hour, minute, zone)
            .filter { it > now && it > notifiedAt && (notifiedAt == 0L || it - notifiedAt >= MIN_GAP_MS) }
            .minOrNull() ?: 0L

    /** Desde cuándo contar una renovación: fin actual si sigue vigente; si ya venció, desde ahora. */
    fun defaultRenewStart(endDate: Long, now: Long): Long = if (endDate > now) endDate else now
}

object Vars {
    const val DEFAULT_RENEWAL = "Hola {cliente}, tu {producto} vence el {fecha_fin}. ¿Deseas renovar?"
    const val RENEWAL_TITLE = "Renovación"

    fun fill(text: String, client: String, product: String, endDate: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        text.replace("{cliente}", client)
            .replace("{producto}", product)
            .replace("{fecha_fin}", Dates.long(endDate, zone))

    fun notificationText(sale: Sale, zone: ZoneId = ZoneId.systemDefault()) =
        "${sale.clientName} — ${sale.productName} vence el ${Dates.long(sale.endDate, zone)}. ¿Deseas renovar?"
}
