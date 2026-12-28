package com.drivelog.app.model

/** The paired Bluetooth device that starts and stops trips. */
data class Car(val address: String, val name: String)

enum class BackupInterval(val days: Long) {
    DAILY(1),
    WEEKLY(7),
}

/** @param folder the address of the folder that the user chose. */
data class AutoBackup(val interval: BackupInterval, val folder: String)

data class BackupResult(val timeMillis: Long, val worked: Boolean)
