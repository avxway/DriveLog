package com.drivelog.app.model

/** The looks to choose from in Settings, in the order shown there. */
enum class AppTheme {
    GLASS,

    /** [LIGHT] or [DARK], like the rest of the phone. */
    SYSTEM,
    LIGHT,
    DARK,

    /** Pure black, so an OLED screen leaves most pixels off. */
    AMOLED,
}
