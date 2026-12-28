package com.drivelog.app.format

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** For example ₹120. Paise would only pretend to be exact. */
fun formatRupees(amount: Double): String =
    NumberFormat.getCurrencyInstance(Locale.getDefault()).apply {
        currency = Currency.getInstance("INR")
        minimumFractionDigits = 0
        maximumFractionDigits = 0
    }.format(amount)

/** A number that the user has entered, for example 94.72. */
fun formatAmount(amount: Double): String =
    NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        isGroupingUsed = false
        maximumFractionDigits = 2
    }.format(amount)

/** Null if it is not a number. Takes a comma as well as a point, because keyboards differ. */
fun parseAmount(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
