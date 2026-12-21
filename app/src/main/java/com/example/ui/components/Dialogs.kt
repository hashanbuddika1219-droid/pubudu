package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentRecord
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.util.FormatUtils

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun EditPaymentDialog(
    record: PaymentRecord,
    onSave: (PaymentRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    var parcelsText by remember(record.id) { mutableStateOf(record.parcelsGiven.toString()) }
    var cashText by remember(record.id) {
        mutableStateOf(
            if (record.cashPaidLkr % 1.0 == 0.0) record.cashPaidLkr.toInt().toString()
            else record.cashPaidLkr.toString()
        )
    }
    var date by remember(record.id) { mutableStateOf(record.paymentDate) }
    var time by remember(record.id) { mutableStateOf(record.paymentTime) }
    var notes by remember(record.id) { mutableStateOf(record.notes) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Edit Payment Record", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${record.registrationNumber} • ${record.category.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = parcelsText,
                        onValueChange = { parcelsText = it.filter { c -> c.isDigit() } },
                        label = { Text("Parcels") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = cashText,
                        onValueChange = { cashText = it },
                        label = { Text("Cash (LKR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                    )
                }
                DatePickerField(label = "Payment Date", isoDate = date, onDateSelected = { date = it })
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Time (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parcels = parcelsText.toIntOrNull()
                    val cash = cashText.replace(",", "").toDoubleOrNull()
                    when {
                        parcels == null || parcels < 0 -> error = "Enter valid parcel count (0+)."
                        cash == null || cash <= 0.0 -> error = "Cash amount must be greater than 0."
                        !FormatUtils.isValidTime(time) -> error = "Time must use HH:mm (24-hour)."
                        else -> {
                            onSave(
                                record.copy(
                                    parcelsGiven = parcels,
                                    cashPaidLkr = cash,
                                    paymentDate = date,
                                    paymentTime = time.trim(),
                                    notes = notes.trim(),
                                )
                            )
                        }
                    }
                }
            ) { Text("Save Changes") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditVehicleDialog(
    vehicle: VehicleRecord,
    onSave: (plate: String, category: VehicleCategory, notes: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var plate by remember(vehicle.id) { mutableStateOf(vehicle.registrationNumber) }
    var category by remember(vehicle.id) { mutableStateOf(vehicle.category) }
    var notes by remember(vehicle.id) { mutableStateOf(vehicle.notes) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Vehicle Details", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = it.uppercase() },
                    label = { Text("Registration Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VehicleCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.shortLabel) },
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (FormatUtils.normalizePlate(plate).isEmpty()) {
                        error = "Registration number cannot be empty."
                    } else {
                        onSave(plate, category, notes)
                    }
                }
            ) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
