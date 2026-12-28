package com.drivelog.app.model

/** What driving costs, as entered in Settings: kilometers per liter, and rupees per liter. */
data class FuelRates(val kmPerLiter: Double, val pricePerLiter: Double) {

    fun costOf(meters: Double): Double = meters / 1_000 / kmPerLiter * pricePerLiter

    companion object {
        /** Null unless both make sense. */
        fun of(kmPerLiter: Double?, pricePerLiter: Double?): FuelRates? =
            if (kmPerLiter.isUsable() && pricePerLiter.isUsable()) FuelRates(kmPerLiter!!, pricePerLiter!!) else null

        private fun Double?.isUsable() = this != null && isFinite() && this > 0
    }
}
