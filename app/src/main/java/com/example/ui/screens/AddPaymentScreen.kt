package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.util.FormatUtils
import com.example.ui.MainViewModel
import com.example.ui.components.CategoryPill
import com.example.ui.components.DatePickerField
import com.example.ui.components.LedgerCard
import com.example.ui.components.PlateBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.VehiclePhotoThumb
import com.example.ui.components.categoryIcon
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddPaymentScreen(
    viewModel: MainViewModel,
    onSavedNavigateHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val pending by viewModel.pendingPayment.collectAsStateWithLifecycle()

    var selectedVehicle by remember { mutableStateOf<VehicleRecord?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var manualPlate by remember { mutableStateOf("") }
    var manualCategory by remember { mutableStateOf(VehicleCategory.BUS) }
    var parcelsText by remember { mutableStateOf("0") }
    var cashText by remember { mutableStateOf("") }
    var paymentDate by remember { mutableStateOf(FormatUtils.todayIso()) }
    var paymentTime by remember { mutableStateOf(FormatUtils.nowTime()) }
    var notes by remember { mutableStateOf("") }
    var activeVisitId by remember { mutableStateOf<String?>(null) }
    var activePhotoPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pending) {
        pending?.let { ctx ->
            selectedVehicle = ctx.vehicle
            manualPlate = ctx.vehicle.registrationNumber
            manualCategory = ctx.vehicle.category
            paymentDate = ctx.date
            paymentTime = ctx.time
            activeVisitId = ctx.visitId
            activePhotoPath = ctx.photoPath
        }
    }

    val matchingVehicles = remember(vehicles, searchQuery) {
        val q = searchQuery.trim().uppercase()
        if (q.isEmpty()) vehicles.take(6)
        else vehicles.filter {
            it.registrationNumber.contains(q) || it.category.label.uppercase().contains(q)
        }.take(8)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Vehicle Selection Card
        item {
            LedgerCard {
                SectionHeader(
                    title = "Select Vehicle",
                    subtitle = "Choose a registered vehicle or enter a plate number directly",
                )
                Spacer(Modifier.height(12.dp))

                if (selectedVehicle != null) {
                    val v = selectedVehicle!!
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            VehiclePhotoThumb(
                                photoPath = activePhotoPath ?: v.photoPath,
                                category = v.category,
                                size = 56.dp,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PlateBadge(plateNumber = v.registrationNumber)
                                CategoryPill(category = v.category)
                            }
                            IconButton(
                                onClick = {
                                    selectedVehicle = null
                                    activeVisitId = null
                                    activePhotoPath = null
                                    viewModel.clearPendingPayment()
                                }
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Change vehicle")
                            }
                        }
                    }
                } else {
                    if (vehicles.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search saved vehicle number...") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            matchingVehicles.forEach { v ->
                                Surface(
                                    onClick = {
                                        selectedVehicle = v
                                        manualPlate = v.registrationNumber
                                        manualCategory = v.category
                                        activePhotoPath = v.photoPath
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        VehiclePhotoThumb(photoPath = v.photoPath, category = v.category, size = 40.dp)
                                        Text(
                                            text = v.registrationNumber,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            modifier = Modifier.weight(1f),
                                        )
                                        CategoryPill(category = v.category)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    Text(
                        text = if (vehicles.isEmpty()) "Enter vehicle details:" else "Or enter a new vehicle directly:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = manualPlate,
                        onValueChange = { manualPlate = it.uppercase() },
                        label = { Text("Vehicle Registration Number *") },
                        placeholder = { Text("e.g. ABC-1234") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VehicleCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = manualCategory == cat,
                                onClick = { manualCategory = cat },
                                leadingIcon = {
                                    Icon(categoryIcon(cat), contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(cat.shortLabel) },
                            )
                        }
                    }
                }
            }
        }

        // Parcel & Cash Payment Form
        item {
            LedgerCard {
                SectionHeader(
                    title = "Parcels & Cash Payment",
                    subtitle = "Multiple visits never overwrite previous records",
                )
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = parcelsText,
                        onValueChange = { parcelsText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Parcels Given *") },
                        leadingIcon = { Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("parcels_input"),
                    )
                    OutlinedTextField(
                        value = cashText,
                        onValueChange = { cashText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Cash Paid (LKR) *") },
                        placeholder = { Text("2000") },
                        leadingIcon = { Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("cash_lkr_input"),
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Quick cash presets (LKR)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(500, 1000, 1500, 2000, 2500, 5000).forEach { preset ->
                        FilterChip(
                            selected = cashText.replace(",", "") == preset.toString(),
                            onClick = { cashText = preset.toString() },
                            label = {
                                Text(
                                    text = "Rs. ${FormatUtils.formatInt(preset)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                )
                            },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1.3f)) {
                        DatePickerField(
                            label = "Payment Date",
                            isoDate = paymentDate,
                            onDateSelected = { paymentDate = it },
                        )
                    }
                    OutlinedTextField(
                        value = paymentTime,
                        onValueChange = { paymentTime = it },
                        label = { Text("Time (HH:mm)") },
                        leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Additional Notes") },
                    placeholder = { Text("Driver remarks, special parcel items...") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Save Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        viewModel.savePayment(
                            vehicle = selectedVehicle,
                            manualPlate = manualPlate,
                            manualCategory = manualCategory,
                            visitId = activeVisitId,
                            parcelsText = parcelsText,
                            cashText = cashText,
                            paymentDate = paymentDate,
                            paymentTime = paymentTime,
                            notes = notes,
                            overridePhotoPath = activePhotoPath,
                        ) {
                            parcelsText = "0"
                            cashText = ""
                            notes = ""
                            selectedVehicle = null
                            manualPlate = ""
                            activeVisitId = null
                            activePhotoPath = null
                            onSavedNavigateHome()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_payment_record_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("SAVE RECORD")
                }

                if (selectedVehicle != null || manualPlate.isNotBlank() || cashText.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            selectedVehicle = null
                            manualPlate = ""
                            parcelsText = "0"
                            cashText = ""
                            notes = ""
                            paymentDate = FormatUtils.todayIso()
                            paymentTime = FormatUtils.nowTime()
                            activeVisitId = null
                            activePhotoPath = null
                            viewModel.clearPendingPayment()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("Clear Form")
                    }
                }
            }
        }
    }
}
