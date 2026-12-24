package com.example.buzzai

import android.content.SharedPreferences
import java.util.Calendar

/** Günlük üretim hakkı. Gün değiştiyse okurken kendiliğinden yenilenir. */
class CreditManager(private val prefs: SharedPreferences) {

    fun remaining(): Int {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val day = cal.get(Calendar.DAY_OF_YEAR)

        if (prefs.getInt("CREDITS_LAST_YEAR", -1) != year || prefs.getInt("CREDITS_LAST_DAY_OF_YEAR", -1) != day) {
            prefs.edit()
                .putInt("DAILY_CREDITS", DAILY_LIMIT)
                .putInt("CREDITS_LAST_YEAR", year)
                .putInt("CREDITS_LAST_DAY_OF_YEAR", day)
                .apply()
        }
        return prefs.getInt("DAILY_CREDITS", DAILY_LIMIT)
    }

    fun spendOne() {
        prefs.edit().putInt("DAILY_CREDITS", (remaining() - 1).coerceAtLeast(0)).apply()
    }

    companion object {
        const val DAILY_LIMIT = 3
    }
}
