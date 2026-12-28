package com.drivelog.app.model

import com.drivelog.app.data.db.Trip
import com.drivelog.app.format.formatAmount
import com.drivelog.app.format.formatRupees
import com.drivelog.app.format.parseAmount
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelTest {

    private val oldLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(oldLocale)

    @Test
    fun costFollowsFromDistanceMileageAndPrice() {
        assertEquals(94.72 * 2, FuelRates(kmPerLiter = 15.0, pricePerLiter = 94.72).costOf(30_000.0), 1e-9)
        assertEquals(0.0, FuelRates(15.0, 94.72).costOf(0.0), 0.0)
    }

    @Test
    fun bothValuesMustMakeSense() {
        assertEquals(FuelRates(15.0, 100.0), FuelRates.of(15.0, 100.0))
        for ((mileage, price) in listOf(null to 100.0, 15.0 to null, 0.0 to 100.0, -1.0 to 100.0, 15.0 to Double.NaN)) {
            assertNull(FuelRates.of(mileage, price))
        }
    }

    @Test
    fun amountsAreReadAndWrittenInEveryLocale() {
        for (locale in listOf(Locale.US, Locale.GERMANY, Locale.forLanguageTag("en-IN"))) {
            Locale.setDefault(locale)
            assertEquals(94.72, parseAmount(formatAmount(94.72))!!, 0.0)
            assertEquals(1_234.0, parseAmount(formatAmount(1_234.0))!!, 0.0)
        }
        assertEquals(94.5, parseAmount(" 94,5 ")!!, 0.0)
        for (text in listOf("", "abc", "1.2.3", "NaN", "Infinity")) assertNull(text, parseAmount(text))
    }

    @Test
    fun rupeesHaveTheirSignAndNoPaise() {
        Locale.setDefault(Locale.US)
        assertEquals("₹1,235", formatRupees(1_234.6))
        // Only Android groups the digits as in India, so that is in FuelFormatTest.
    }

    @Test
    fun routeNamesBothPlacesOrTheOneThatIsKnown() {
        val trip = Trip(title = "Trip", startTimeMillis = 0)
        assertNull(trip.route)
        assertEquals("Leme", trip.copy(startPlace = "Leme").route)
        assertEquals("Leme", trip.copy(startPlace = "Leme", endPlace = "Leme").route)
        assertEquals("Leme → Urca", trip.copy(startPlace = "Leme", endPlace = "Urca").route)
    }
}
