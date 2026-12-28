package com.drivelog.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.drivelog.app.car.CarControl
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.data.transfer.AutoBackups
import com.drivelog.app.data.transfer.FileTransfer
import com.drivelog.app.data.transfer.InvalidBackupException
import com.drivelog.app.data.transfer.RestoreResult
import com.drivelog.app.model.AppTheme
import com.drivelog.app.model.AutoBackup
import com.drivelog.app.model.BackupResult
import com.drivelog.app.model.Car
import com.drivelog.app.model.FuelRates
import com.drivelog.app.model.UnitSystem
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsState(
    val theme: AppTheme,
    val unitSystem: UnitSystem,
    val keepScreenOn: Boolean,
    /** Null if fuel costs are off. */
    val fuelRates: FuelRates?,
    val showPlaces: Boolean,
    /** Null if trips only start by hand. */
    val car: Car?,
    /** Null if automatic backups are off. */
    val autoBackup: AutoBackup?,
    val lastBackup: BackupResult?,
)

/** How a backup or restore went. */
sealed interface BackupMessage {
    data class Saved(val trips: Int) : BackupMessage
    data class Restored(val result: RestoreResult) : BackupMessage
    data object NotSaved : BackupMessage
    data object NotABackup : BackupMessage
    data object NotRestored : BackupMessage
    data object NoFolderAccess : BackupMessage
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val fileTransfer: FileTransfer,
    private val autoBackups: AutoBackups,
    val carControl: CarControl,
) : ViewModel() {

    /** Null until the saved settings have been read. */
    val settings: StateFlow<SettingsState?> =
        combine(
            combine(settingsRepository.theme, settingsRepository.unitSystem, ::Pair),
            combine(settingsRepository.keepScreenOn, settingsRepository.showPlaces, ::Pair),
            combine(settingsRepository.fuelRates, settingsRepository.car, ::Pair),
            combine(settingsRepository.autoBackup, settingsRepository.lastBackup, ::Pair),
        ) { (theme, unitSystem), (keepScreenOn, showPlaces), (fuelRates, car), (autoBackup, lastBackup) ->
            SettingsState(theme, unitSystem, keepScreenOn, fuelRates, showPlaces, car, autoBackup, lastBackup)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { settingsRepository.setTheme(theme) }
    }

    fun setUnitSystem(unitSystem: UnitSystem) {
        viewModelScope.launch { settingsRepository.setUnitSystem(unitSystem) }
    }

    fun setKeepScreenOn(keepScreenOn: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(keepScreenOn) }
    }

    fun setFuelRates(rates: FuelRates?) {
        viewModelScope.launch { settingsRepository.setFuelRates(rates) }
    }

    fun setShowPlaces(showPlaces: Boolean) {
        viewModelScope.launch { settingsRepository.setShowPlaces(showPlaces) }
    }

    fun setCar(car: Car?) {
        viewModelScope.launch { carControl.choose(car) }
    }

    fun setAutoBackup(backup: AutoBackup?) {
        viewModelScope.launch {
            if (!autoBackups.set(backup)) messageChannel.send(BackupMessage.NoFolderAccess)
        }
    }

    private val _isTransferring = MutableStateFlow(false)

    /** True while a backup is being written or read. */
    val isTransferring: StateFlow<Boolean> = _isTransferring.asStateFlow()

    private val messageChannel = Channel<BackupMessage>(Channel.UNLIMITED)
    val messages: Flow<BackupMessage> = messageChannel.receiveAsFlow()

    fun backUp(target: Uri) = transfer {
        fileTransfer.backUp(target).fold(
            onSuccess = BackupMessage::Saved,
            onFailure = { BackupMessage.NotSaved },
        )
    }

    fun restore(source: Uri) = transfer {
        fileTransfer.restore(source).fold(
            onSuccess = BackupMessage::Restored,
            onFailure = {
                if (it is InvalidBackupException) BackupMessage.NotABackup else BackupMessage.NotRestored
            },
        )
    }

    private fun transfer(block: suspend () -> BackupMessage) {
        viewModelScope.launch {
            _isTransferring.value = true
            messageChannel.send(block())
            _isTransferring.value = false
        }
    }

    companion object {
        fun factory(
            settingsRepository: SettingsRepository,
            fileTransfer: FileTransfer,
            autoBackups: AutoBackups,
            carControl: CarControl,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(settingsRepository, fileTransfer, autoBackups, carControl) }
        }
    }
}
