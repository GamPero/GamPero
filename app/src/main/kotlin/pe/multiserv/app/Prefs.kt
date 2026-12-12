package pe.multiserv.app

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("multiserv", Context.MODE_PRIVATE)

    var remindersEnabled: Boolean
        get() = sp.getBoolean("reminders_enabled", true)
        set(v) = sp.edit().putBoolean("reminders_enabled", v).apply()

    var reminderHour: Int
        get() = sp.getInt("reminder_hour", 9)
        set(v) = sp.edit().putInt("reminder_hour", v).apply()

    var reminderMinute: Int
        get() = sp.getInt("reminder_minute", 0)
        set(v) = sp.edit().putInt("reminder_minute", v).apply()

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboarding_done", false)
        set(v) = sp.edit().putBoolean("onboarding_done", v).apply()

    fun export(): Map<String, Any> = mapOf(
        "reminders_enabled" to remindersEnabled,
        "reminder_hour" to reminderHour,
        "reminder_minute" to reminderMinute,
    )
}
