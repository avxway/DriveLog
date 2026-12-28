package com.drivelog.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.drivelog.app.R
import com.drivelog.app.format.formatAmount
import com.drivelog.app.format.parseAmount
import com.drivelog.app.model.FuelRates
import com.drivelog.app.ui.glass.DialogButton
import com.drivelog.app.ui.glass.GlassDialog

@Composable
fun FuelRow(rates: FuelRates?, onChange: (FuelRates?) -> Unit) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    val detail = if (rates == null) {
        stringResource(R.string.fuel_off)
    } else {
        stringResource(R.string.fuel_rates, formatAmount(rates.kmPerLiter), formatAmount(rates.pricePerLiter))
    }
    SettingAction(R.string.fuel_cost, detail) { isEditing = true }
    if (isEditing) FuelDialog(rates, onChange, onClose = { isEditing = false })
}

@Composable
private fun FuelDialog(rates: FuelRates?, onSave: (FuelRates?) -> Unit, onClose: () -> Unit) {
    var mileage by rememberSaveable { mutableStateOf(rates?.let { formatAmount(it.kmPerLiter) }.orEmpty()) }
    var price by rememberSaveable { mutableStateOf(rates?.let { formatAmount(it.pricePerLiter) }.orEmpty()) }
    val entered = FuelRates.of(parseAmount(mileage), parseAmount(price))
    val isEmpty = mileage.isBlank() && price.isBlank()

    GlassDialog(
        title = stringResource(R.string.fuel_cost),
        onDismiss = onClose,
        confirm = DialogButton(stringResource(R.string.save), isEnabled = entered != null || isEmpty) {
            onSave(entered)
            onClose()
        },
        cancel = DialogButton(stringResource(R.string.cancel), onClick = onClose),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.fuel_body))
            AmountField(R.string.fuel_mileage, mileage) { mileage = it }
            AmountField(R.string.fuel_price, price) { price = it }
        }
    }
}

@Composable
private fun AmountField(@StringRes label: Int, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = value.isNotBlank() && (parseAmount(value) ?: 0.0) <= 0,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(16.dp),
        singleLine = true,
    )
}
