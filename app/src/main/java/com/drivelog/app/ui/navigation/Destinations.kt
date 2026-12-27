package com.drivelog.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.drivelog.app.R

const val TRIP_ID = "tripId"
const val TRIP_ROUTE = "trip/{$TRIP_ID}"
const val ABOUT_ROUTE = "about"
const val LICENSES_ROUTE = "licenses"

fun tripRoute(tripId: Long) = "trip/$tripId"

/** The pages in the navigation bar, in display order. */
enum class Tab(
    val route: String,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    /** The pages that open from this one. */
    val subRoutes: List<String> = emptyList(),
) {
    RECORD("record", R.string.tab_record, R.drawable.ic_record),
    HISTORY("history", R.string.tab_history, R.drawable.ic_history, listOf(TRIP_ROUTE)),
    STATS("stats", R.string.tab_stats, R.drawable.ic_stats),
    SETTINGS(
        "settings",
        R.string.tab_settings,
        R.drawable.ic_settings,
        listOf(ABOUT_ROUTE, LICENSES_ROUTE),
    ),
    ;

    companion object {
        fun of(route: String?): Tab = entries.find { it.route == route || route in it.subRoutes } ?: RECORD
    }
}
