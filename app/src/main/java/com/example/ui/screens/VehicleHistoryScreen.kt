package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.PaymentRecord
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleSummary
import com.example.data.util.FormatUtils
import com.example.ui.MainViewModel
import com.example.ui.components.CategoryPill
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DatePickerField
import com.example.ui.components.EditPaymentDialog
import com.example.ui.components.EditVehicleDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.LedgerCard
import com.example.ui.components.PlateBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.VehiclePhotoThumb
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun VehicleHistoryScreen(
    viewModel: MainViewModel,
    onAddPaymentForVehicle: (VehicleRecord) -> Unit,
    onNavigateToAddVehicle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summaries by viewModel.vehicleSummaries.collectAsStateWithLifecycle()
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<VehicleCategory?>(null) }
    var showDateFilter by remember { mutableStateOf(false) }
    var startDate by remember { mutableStateOf("") }
    var endDate by remember { mutableStateOf("") }
    var selectedVehicleId by remember { mutableStateOf<String?>(null) }

    val selectedSummary = remember(summaries, selectedVehicleId) {
        summaries.firstOrNull { it.vehicle.id == selectedVehicleId }
    }

    if (selectedSummary != null) {
        BackHandler { selectedVehicleId = null }
        VehicleDetailView(
            summary = selectedSummary,
            visits = visits.filter { it.vehicleId == selectedSummary.vehicle.id },
            payments = payments.filter { it.vehicleId == selectedSummary.vehicle.id },
            onBack = { selectedVehicleId = null },
            onAddPayment = { onAddPaymentForVehicle(selectedSummary.vehicle) },
            onUpdateVehicle = { plate, cat, notes ->
                viewModel.updateVehicle(selectedSummary.vehicle.id, plate, cat, notes)
            },
            onDeleteVehicle = {
                viewModel.deleteVehicleAndHistory(selectedSummary.vehicle.id)
                selectedVehicleId = null
            },
            onUpdatePayment = { record -> viewModel.updatePayment(record) },
            onDeletePayment = { id -> viewModel.deletePayment(id) },
            onDeleteVisit = { id -> viewModel.deleteVisit(id) },
            modifier = modifier,
        )
        return
    }

    val filtered = remember(summaries, query, selectedCategory, startDate, endDate) {
        val q = query.trim().uppercase()
        summaries.filter { s ->
            val matchesQuery = q.isEmpty() ||
                s.vehicle.registrationNumber.contains(q) ||
                s.vehicle.category.label.uppercase().contains(q) ||
                s.vehicle.notes.uppercase().contains(q)
            val matchesCat = selectedCategory == null || s.vehicle.category == selectedCategory
            val matchesStart = startDate.isBlank() || s.lastVisitDate >= startDate
            val matchesEnd = endDate.isBlank() || s.lastVisitDate <= endDate
            matchesQuery && matchesCat && matchesStart && matchesEnd
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            LedgerCard(contentPadding = PaddingValues(14.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search by registration number...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vehicle_history_search_input"),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") },
                    )
                    VehicleCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat.shortLabel) },
                        )
                    }
                    FilterChip(
                        selected = showDateFilter || startDate.isNotBlank() || endDate.isNotBlank(),
                        onClick = { showDateFilter = !showDateFilter },
                        leadingIcon = { Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Dates") },
                    )
                }

                if (showDateFilter) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DatePickerField(
                            label = "From Date",
                            isoDate = startDate.ifBlank { FormatUtils.todayIso() },
                            onDateSelected = { startDate = it },
                            modifier = Modifier.weight(1f),
                        )
                        DatePickerField(
                            label = "To Date",
                            isoDate = endDate.ifBlank { FormatUtils.todayIso() },
                            onDateSelected = { endDate = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (startDate.isNotBlank() || endDate.isNotBlank()) {
                        TextButton(
                            onClick = { startDate = ""; endDate = "" },
                            modifier = Modifier.align(Alignment.End),
                        ) { Text("Clear date range") }
                    }
                }
            }
        }

        item {
            Text(
                text = "${filtered.size} vehicles found",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (filtered.isEmpty()) {
            item {
                LedgerCard {
                    EmptyStatePanel(
                        title = if (summaries.isEmpty()) "No vehicles registered yet" else "No matching vehicles",
                        message = if (summaries.isEmpty()) {
                            "Register visiting buses, vans, or other vehicles to track their full visit and payment history."
                        } else {
                            "Try clearing your search or category filter."
                        },
                        icon = Icons.Outlined.DirectionsBus,
                        actionLabel = if (summaries.isEmpty()) "Add Vehicle" else null,
                        onActionClick = if (summaries.isEmpty()) onNavigateToAddVehicle else null,
                    )
                }
            }
        } else {
            items(filtered, key = { it.vehicle.id }) { summary ->
                LedgerCard(onClick = { selectedVehicleId = summary.vehicle.id }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        VehiclePhotoThumb(
                            photoPath = summary.latestPhotoPath,
                            category = summary.vehicle.category,
                            size = 58.dp,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PlateBadge(plateNumber = summary.vehicle.registrationNumber, compact = true)
                                CategoryPill(category = summary.vehicle.category)
                            }
                            Text(
                                text = "Last visit: ${FormatUtils.formatDisplayDate(summary.lastVisitDate)} • ${summary.lastVisitTime}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MiniHistoryStat("Visits", summary.totalVisits.toString())
                        MiniHistoryStat("Parcels", FormatUtils.formatInt(summary.totalParcels))
                        MiniHistoryStat("Total Cash", FormatUtils.formatLkr(summary.totalCashLkr), highlight = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniHistoryStat(label: String, value: String, highlight: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun VehicleDetailView(
    summary: VehicleSummary,
    visits: List<com.example.data.model.VehicleVisitRecord>,
    payments: List<PaymentRecord>,
    onBack: () -> Unit,
    onAddPayment: () -> Unit,
    onUpdateVehicle: (String, VehicleCategory, String) -> Unit,
    onDeleteVehicle: () -> Unit,
    onUpdatePayment: (PaymentRecord) -> Unit,
    onDeletePayment: (String) -> Unit,
    onDeleteVisit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingVehicle by remember { mutableStateOf(false) }
    var confirmDeleteVehicle by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<PaymentRecord?>(null) }
    var deletePaymentId by remember { mutableStateOf<String?>(null) }
    var deleteVisitId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_navigate_back))
                Spacer(Modifier.width(6.dp))
                Text("Back to Vehicle History")
            }
        }

        item {
            LedgerCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    VehiclePhotoThumb(
                        photoPath = summary.latestPhotoPath,
                        category = summary.vehicle.category,
                        size = 76.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlateBadge(plateNumber = summary.vehicle.registrationNumber)
                        CategoryPill(category = summary.vehicle.category)
                        if (summary.vehicle.notes.isNotBlank()) {
                            Text(
                                text = summary.vehicle.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAddPayment,
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Payment", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { editingVehicle = true },
                        modifier = Modifier.weight(0.9f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit_record), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit", maxLines = 1)
                    }
                    IconButton(onClick = { confirmDeleteVehicle = true }) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_record),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricTile(label = "Visits", value = summary.totalVisits.toString(), modifier = Modifier.weight(1f))
                KpiMetricTile(label = "Parcels", value = FormatUtils.formatInt(summary.totalParcels), modifier = Modifier.weight(1f))
                KpiMetricTile(
                    label = "Total Cash",
                    value = FormatUtils.formatLkr(summary.totalCashLkr),
                    highlight = true,
                    modifier = Modifier.weight(1.4f),
                )
            }
        }

        item {
            LedgerCard {
                SectionHeader(title = "Payment & Parcel History (${payments.size})")
                Spacer(Modifier.height(8.dp))
                if (payments.isEmpty()) {
                    Text(
                        text = "No payments recorded for this vehicle yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    payments.forEachIndexed { idx, p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${FormatUtils.formatLkr(p.cashPaidLkr)}  •  ${p.parcelsGiven} parcels",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "${FormatUtils.formatDisplayDate(p.paymentDate)} • ${FormatUtils.formatDisplayTime(p.paymentTime)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (p.notes.isNotBlank()) {
                                    Text(p.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            IconButton(onClick = { editingPayment = p }) {
                                Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit_record))
                            }
                            IconButton(onClick = { deletePaymentId = p.id }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_record),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        if (idx < payments.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }

        item {
            LedgerCard {
                SectionHeader(title = "Arrival Log (${visits.size})")
                Spacer(Modifier.height(8.dp))
                if (visits.isEmpty()) {
                    Text(
                        text = "No arrival log entries.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    visits.forEachIndexed { idx, v ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            VehiclePhotoThumb(photoPath = v.photoPath, category = v.category, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${FormatUtils.formatDisplayDate(v.visitDate)} • ${FormatUtils.formatDisplayTime(v.arrivalTime)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                )
                                if (v.notes.isNotBlank()) {
                                    Text(
                                        text = v.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(onClick = { deleteVisitId = v.id }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_record),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (idx < visits.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }

    if (editingVehicle) {
        EditVehicleDialog(
            vehicle = summary.vehicle,
            onSave = { plate, cat, notes ->
                onUpdateVehicle(plate, cat, notes)
                editingVehicle = false
            },
            onDismiss = { editingVehicle = false },
        )
    }
    if (confirmDeleteVehicle) {
        ConfirmDeleteDialog(
            title = "Delete Vehicle?",
            message = "This will permanently delete ${summary.vehicle.registrationNumber} along with all its visit logs and payment records.",
            onConfirm = onDeleteVehicle,
            onDismiss = { confirmDeleteVehicle = false },
        )
    }
    editingPayment?.let { p ->
        EditPaymentDialog(
            record = p,
            onSave = {
                onUpdatePayment(it)
                editingPayment = null
            },
            onDismiss = { editingPayment = null },
        )
    }
    deletePaymentId?.let { id ->
        ConfirmDeleteDialog(
            title = "Delete Payment Record?",
            message = "This action cannot be undone and dashboard totals will recalculate immediately.",
            onConfirm = { onDeletePayment(id) },
            onDismiss = { deletePaymentId = null },
        )
    }
    deleteVisitId?.let { id ->
        ConfirmDeleteDialog(
            title = "Delete Arrival Entry?",
            message = "Remove this arrival timestamp from the vehicle log?",
            onConfirm = { onDeleteVisit(id) },
            onDismiss = { deleteVisitId = null },
        )
    }
}
