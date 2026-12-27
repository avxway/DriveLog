package com.drivelog.app.format

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** For example Thursday, January 15, 2026. */
fun formatDay(day: LocalDate): String =
    day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))

/** For example Jan 15. */
fun formatShortDay(day: LocalDate): String = day.format(shortPattern("MMMd"))

/** For example Jan. */
fun formatShortMonth(day: LocalDate): String = day.format(shortPattern("LLL"))

private fun shortPattern(skeleton: String): DateTimeFormatter {
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}

/** Time of day, in the 12 or 24-hour style set on the phone. */
@Composable
fun formatTime(millis: Long): String =
    DateUtils.formatDateTime(LocalContext.current, millis, DateUtils.FORMAT_SHOW_TIME)
