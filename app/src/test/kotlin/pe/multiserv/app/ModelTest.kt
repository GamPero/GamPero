package pe.multiserv.app

import java.time.LocalDateTime
import java.time.ZoneId

/** Pruebas de la lógica pura (fechas, estados, recordatorios, variables). Ejecutar con ./test.sh */
private val zone: ZoneId = ZoneId.of("America/Lima")
private fun t(s: String): Long = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
private fun fmt(m: Long) = Dates.zdt(m, zone).toLocalDateTime().toString()

private var failures = 0
private var passed = 0
private fun check(name: String, actual: Any?, expected: Any?) {
    if (actual == expected) passed++ else { failures++; println("FALLA  $name\n  esperado: $expected\n  obtenido: $actual") }
}

private fun sale(start: Long, end: Long, status: String = Sale.STATUS_ACTIVA) =
    Sale(1, "Ana", "Netflix", 1, DurationUnit.MONTHS, start, end, "", status, 0, 0)

fun main() {
    // Duraciones
    check("1 mes desde 31 ene", fmt(Dates.addDuration(t("2027-01-31T10:00"), 1, DurationUnit.MONTHS, zone)), "2027-02-28T10:00")
    check("24 horas", fmt(Dates.addDuration(t("2026-12-12T15:30"), 24, DurationUnit.HOURS, zone)), "2026-12-13T15:30")
    check("2 años", fmt(Dates.addDuration(t("2026-12-12T15:30"), 2, DurationUnit.YEARS, zone)), "2028-12-12T15:30")
    check("12 meses", fmt(Dates.addDuration(t("2026-12-12T15:30"), 12, DurationUnit.MONTHS, zone)), "2027-12-12T15:30")
    check("etiqueta 1 mes", DurationUnit.MONTHS.label(1), "1 mes")
    check("etiqueta 2 años", DurationUnit.YEARS.label(2), "2 años")

    // Momentos de aviso: 2 días antes a las 9:00 y el día de vencimiento
    val end = t("2026-12-20T18:00")
    check("candidatos", ReminderPlan.candidates(end, 9, 0, zone).map(::fmt), listOf("2026-12-18T09:00", "2026-12-20T09:00"))
    val endEarly = t("2026-12-20T07:00")
    check("vence antes de las 9", ReminderPlan.candidates(endEarly, 9, 0, zone).map(::fmt), listOf("2026-12-18T09:00", "2026-12-20T07:00"))

    // Venta de 1 mes guardada hoy: aviso programado 2 días antes, sin aviso inmediato
    val now = t("2026-12-12T15:00")
    val endMonth = Dates.addDuration(now, 1, DurationUnit.MONTHS, zone)
    check("1 mes: no avisar ya", ReminderPlan.shouldNotifyNow(endMonth, 0, now, 9, 0, zone), false)
    check("1 mes: siguiente aviso", fmt(ReminderPlan.next(endMonth, 0, now, 9, 0, zone)), "2027-01-10T09:00")

    // Venta de 2 días: aviso inmediato al guardar y otra vez el día del vencimiento
    val end2 = Dates.addDuration(now, 2, DurationUnit.DAYS, zone)
    check("2 días: avisar ya", ReminderPlan.shouldNotifyNow(end2, 0, now, 9, 0, zone), true)
    check("2 días: siguiente = día de vencimiento", fmt(ReminderPlan.next(end2, now, now, 9, 0, zone)), "2026-12-14T09:00")

    // Venta de 24 horas
    val end24 = Dates.addDuration(now, 24, DurationUnit.HOURS, zone)
    check("24 h: avisar ya", ReminderPlan.shouldNotifyNow(end24, 0, now, 9, 0, zone), true)
    check("24 h: siguiente aviso mañana 9:00", fmt(ReminderPlan.next(end24, now, now, 9, 0, zone)), "2026-12-13T09:00")

    // Guardada el mismo día de vencimiento a las 8:00 (vence 20:00): aviso ya y no repetir a las 9:00 (menos de 2 h)
    val n8 = t("2026-12-20T08:00")
    check("mismo día: avisar ya", ReminderPlan.shouldNotifyNow(end, 0, n8, 9, 0, zone), true)
    check("mismo día: sin repetir enseguida", ReminderPlan.next(end, n8, n8, 9, 0, zone), 0L)

    // Ya avisado 2 días antes: el siguiente es el día del vencimiento
    val n18 = t("2026-12-18T09:00")
    check("tras aviso 1, siguiente", fmt(ReminderPlan.next(end, n18, n18 + 1000, 9, 0, zone)), "2026-12-20T09:00")
    check("tras aviso 1, no repetir", ReminderPlan.shouldNotifyNow(end, n18, n18 + 1000, 9, 0, zone), false)
    // Vencida: ya no se avisa
    check("vencida: no avisar", ReminderPlan.shouldNotifyNow(end, 0, end + 1, 9, 0, zone), false)
    check("vencida: sin siguiente", ReminderPlan.next(end, 0, end + 1, 9, 0, zone), 0L)
    // Hora configurada distinta
    check("aviso 20:30", fmt(ReminderPlan.next(endMonth, 0, now, 20, 30, zone)), "2027-01-10T20:30")

    // Estados
    val s = sale(t("2026-11-20T10:00"), end)
    check("activa", Dates.stateLabel(s, t("2026-12-12T10:00"), zone), "Activa · faltan 8 días")
    check("en 2 días", Dates.stateLabel(s, t("2026-12-18T10:00"), zone), "Vence en 2 días")
    check("mañana", Dates.stateLabel(s, t("2026-12-19T23:00"), zone), "Vence mañana")
    check("hoy", Dates.stateLabel(s, t("2026-12-20T10:00"), zone), "Vence hoy")
    check("vencida", Dates.stateLabel(s, t("2026-12-20T18:01"), zone), "Vencida")
    check("finalizada", Dates.stateLabel(s.copy(status = Sale.STATUS_FINALIZADA), t("2026-12-12T10:00"), zone), "Finalizada")
    check("estado soon", Dates.state(s, t("2026-12-18T10:00"), zone), SaleState.SOON)

    // Renovación: desde el fin si sigue vigente, si no desde hoy
    check("renovar vigente", ReminderPlan.defaultRenewStart(end, t("2026-12-19T10:00")), end)
    val later = t("2026-12-25T10:00")
    check("renovar vencida", ReminderPlan.defaultRenewStart(end, later), later)

    // Variables
    check("variables", Vars.fill(Vars.DEFAULT_RENEWAL, "Ana", "Netflix", end, zone),
        "Hola Ana, tu Netflix vence el 20 de diciembre de 2026. ¿Deseas renovar?")
    check("texto notificación", Vars.notificationText(s, zone), "Ana — Netflix vence el 20 de diciembre de 2026. ¿Deseas renovar?")
    check("hora", Dates.time(9, 0), "9:00 a. m.")
    check("hora tarde", Dates.time(20, 30), "8:30 p. m.")
    check("mediodía", Dates.time(12, 5), "12:05 p. m.")

    println("$passed pruebas correctas, $failures fallas")
    if (failures > 0) kotlin.system.exitProcess(1)
}
