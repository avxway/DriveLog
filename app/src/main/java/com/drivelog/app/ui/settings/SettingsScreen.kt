package com.drivelog.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drivelog.app.R
import com.drivelog.app.model.AppTheme
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.ui.glass.GlassPage
import com.drivelog.app.ui.glass.GlassSwitch
import com.drivelog.app.ui.glass.flatGlass

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    settings: SettingsState,
    contentPadding: PaddingValues,
    onOpenAbout: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    GlassPage(R.string.tab_settings, contentPadding) {
        Section(R.string.settings_theme, Modifier.selectableGroup()) {
            AppTheme.entries.forEach { theme ->
                if (theme.ordinal > 0) Divider()
                ThemeOption(theme, settings.theme, viewModel::setTheme)
            }
        }
        Section(R.string.settings_units, Modifier.selectableGroup()) {
            UnitOption(UnitSystem.METRIC, settings.unitSystem, viewModel::setUnitSystem)
            Divider()
            UnitOption(UnitSystem.IMPERIAL, settings.unitSystem, viewModel::setUnitSystem)
        }
        Section(R.string.settings_display) {
            SettingRow(
                title = R.string.keep_screen_on,
                detail = R.string.keep_screen_on_detail,
                modifier = Modifier.toggleable(
                    value = settings.keepScreenOn,
                    role = Role.Switch,
                    onValueChange = viewModel::setKeepScreenOn,
                ),
            ) { GlassSwitch(settings.keepScreenOn) }
        }
        Section(R.string.settings_trips) {
            FuelRow(settings.fuelRates, viewModel::setFuelRates)
            Divider()
            SettingRow(
                title = R.string.show_places,
                detail = R.string.show_places_detail,
                modifier = Modifier.toggleable(
                    value = settings.showPlaces,
                    role = Role.Switch,
                    onValueChange = viewModel::setShowPlaces,
                ),
            ) { GlassSwitch(settings.showPlaces) }
        }
        Section(R.string.settings_car) { CarRows(settings.car, viewModel.carControl, viewModel::setCar) }
        Section(R.string.settings_backup) {
            BackupRows(viewModel)
            Divider()
            AutoBackupRow(settings.autoBackup, settings.lastBackup, viewModel::setAutoBackup)
        }
        Section(R.string.settings_about) {
            SettingAction(R.string.about, R.string.about_detail, onClick = onOpenAbout)
            Divider()
            SettingAction(R.string.licenses, R.string.licenses_detail, onClick = onOpenLicenses)
        }
    }
}

@Composable
private fun ThemeOption(theme: AppTheme, selected: AppTheme, onSelect: (AppTheme) -> Unit) {
    val (title, detail) = when (theme) {
        AppTheme.GLASS -> R.string.theme_glass to R.string.theme_glass_detail
        AppTheme.SYSTEM -> R.string.theme_system to R.string.theme_system_detail
        AppTheme.LIGHT -> R.string.theme_light to R.string.theme_light_detail
        AppTheme.DARK -> R.string.theme_dark to R.string.theme_dark_detail
        AppTheme.AMOLED -> R.string.theme_amoled to R.string.theme_amoled_detail
    }
    Option(title, detail, isSelected = theme == selected, onSelect = { onSelect(theme) })
}

@Composable
private fun UnitOption(unitSystem: UnitSystem, selected: UnitSystem, onSelect: (UnitSystem) -> Unit) {
    val (title, detail) = when (unitSystem) {
        UnitSystem.METRIC -> R.string.units_metric to R.string.units_metric_detail
        UnitSystem.IMPERIAL -> R.string.units_imperial to R.string.units_imperial_detail
    }
    Option(title, detail, isSelected = unitSystem == selected, onSelect = { onSelect(unitSystem) })
}

@Composable
private fun Option(
    @StringRes title: Int,
    @StringRes detail: Int,
    isSelected: Boolean,
    onSelect: () -> Unit,
) {
    SettingRow(
        title = title,
        detail = detail,
        modifier = Modifier.selectable(
            selected = isSelected,
            role = Role.RadioButton,
            onClick = onSelect,
        ),
    ) { if (isSelected) SelectedMark() }
}

@Composable
fun SelectedMark() {
    Icon(
        painter = painterResource(R.drawable.ic_check),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun SettingAction(
    @StringRes title: Int,
    @StringRes detail: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = SettingAction(title, stringResource(detail), enabled, onClick)

@Composable
fun SettingAction(
    @StringRes title: Int,
    detail: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    SettingRow(
        title = title,
        detail = detail,
        modifier = Modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
    )
}

@Composable
fun SettingRow(
    @StringRes title: Int,
    @StringRes detail: Int,
    modifier: Modifier = Modifier,
    state: @Composable () -> Unit = {},
) = SettingRow(title, stringResource(detail), modifier, state)

/** The whole row is the touch target, through [modifier]. */
@Composable
fun SettingRow(
    @StringRes title: Int,
    detail: String,
    modifier: Modifier = Modifier,
    state: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state()
    }
}

@Composable
private fun Section(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    rows: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = 20.dp)
                .semantics { heading() },
        )
        Column(modifier.fillMaxWidth().flatGlass(), content = rows)
    }
}

@Composable
fun Divider() {
    Spacer(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
    )
}
