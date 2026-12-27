package com.drivelog.app.ui.trip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.drivelog.app.R
import com.drivelog.app.data.db.Trip
import com.drivelog.app.ui.glass.DialogButton
import com.drivelog.app.ui.glass.GlassDialog

@Composable
fun EditTripDialog(
    trip: Trip,
    onSave: (title: String, tag: String, notes: String) -> Unit,
    onClose: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(trip.title) }
    var tag by rememberSaveable { mutableStateOf(trip.tag.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(trip.notes.orEmpty()) }
    val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    val fieldShape = RoundedCornerShape(16.dp)

    GlassDialog(
        title = stringResource(R.string.edit_trip),
        onDismiss = onClose,
        confirm = DialogButton(stringResource(R.string.save), isEnabled = title.isNotBlank()) {
            onSave(title, tag, notes)
            onClose()
        },
        cancel = DialogButton(stringResource(R.string.cancel), onClick = onClose),
    ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.trip_title)) },
                    keyboardOptions = sentences,
                    shape = fieldShape,
                    singleLine = true,
                )
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text(stringResource(R.string.trip_tag)) },
                    keyboardOptions = sentences,
                    shape = fieldShape,
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    stringArrayResource(R.array.tag_suggestions).forEach { suggestion ->
                        val isSelected = tag.trim() == suggestion
                        FilterChip(
                            selected = isSelected,
                            onClick = { tag = if (isSelected) "" else suggestion },
                            label = { Text(suggestion) },
                            shape = CircleShape,
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.trip_notes)) },
                    keyboardOptions = sentences,
                    shape = fieldShape,
                    minLines = 2,
                )
            }
    }
}
