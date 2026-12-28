package com.drivelog.app.format

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FuelFormatTest {

    private val oldLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(oldLocale)

    /** Older versions of Android put a space after the sign. */
    private fun withoutSpace(amount: Double) = formatRupees(amount).filterNot { it.isWhitespace() || it == '\u00A0' }

    @Test
    fun rupeesAreGroupedAsUsualInTheCountry() {
        Locale.setDefault(Locale.forLanguageTag("en-IN"))
        assertEquals("₹1,23,457", withoutSpace(123_456.6))
        Locale.setDefault(Locale.US)
        assertEquals("₹123,457", withoutSpace(123_456.6))
    }
}
