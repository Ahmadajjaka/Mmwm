package com.example.ui.theme

import android.icu.util.Calendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import androidx.compose.runtime.Immutable

enum class SeasonalOccasion {
    NONE,
    RAMADAN,
    EID_AL_FITR,
    EID_AL_ADHA
}

@Immutable
data class SeasonalThemeSpec(
    val occasion: SeasonalOccasion = SeasonalOccasion.NONE,
    val badgeTextAr: String = "",
    val greetingTextAr: String = "",
    val hijriYear: Int = 0,
    val hijriMonth: Int = 0,
    val hijriDay: Int = 0
) {
    val isSeasonalActive: Boolean
        get() = occasion != SeasonalOccasion.NONE

    companion object {
        val None = SeasonalThemeSpec()
    }
}

object SeasonalThemeResolver {

    fun resolveCurrent(
        timeMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): SeasonalThemeSpec {
        val cal = IslamicCalendar(ULocale.ENGLISH).apply {
            calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            this.timeZone = timeZone
            this.timeInMillis = timeMillis
        }

        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val day = cal.get(Calendar.DAY_OF_MONTH)

        return when {
            month == IslamicCalendar.RAMADAN && day in 1..30 -> SeasonalThemeSpec(
                occasion = SeasonalOccasion.RAMADAN,
                badgeTextAr = "رمضان كريم",
                greetingTextAr = "رمضان كريم • تقبل الله طاعاتكم",
                hijriYear = year,
                hijriMonth = month,
                hijriDay = day
            )
            month == IslamicCalendar.SHAWWAL && day in 1..4 -> SeasonalThemeSpec(
                occasion = SeasonalOccasion.EID_AL_FITR,
                badgeTextAr = "عيد فطر مبارك",
                greetingTextAr = "عيد فطر مبارك • كل عام وأنتم بخير",
                hijriYear = year,
                hijriMonth = month,
                hijriDay = day
            )
            month == IslamicCalendar.DHU_AL_HIJJAH && day in 10..13 -> SeasonalThemeSpec(
                occasion = SeasonalOccasion.EID_AL_ADHA,
                badgeTextAr = "عيد أضحى مبارك",
                greetingTextAr = "عيد أضحى مبارك • كل عام وأنتم بخير",
                hijriYear = year,
                hijriMonth = month,
                hijriDay = day
            )
            else -> SeasonalThemeSpec(
                occasion = SeasonalOccasion.NONE,
                hijriYear = year,
                hijriMonth = month,
                hijriDay = day
            )
        }
    }

    fun findEpochForHijriDate(
        hijriYear: Int,
        hijriMonth: Int,
        hijriDay: Int,
        hourOfDay: Int = 12,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = IslamicCalendar(ULocale.ENGLISH).apply {
            calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            this.timeZone = timeZone
            set(Calendar.YEAR, hijriYear)
            set(Calendar.MONTH, hijriMonth)
            set(Calendar.DAY_OF_MONTH, hijriDay)
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun millisUntilNextMidnight(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Long {
        val cal = java.util.Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 2)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return (cal.timeInMillis - nowMillis).coerceAtLeast(1_000L)
    }
}
