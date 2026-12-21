package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TableChart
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.PaymentRecord
import com.example.data.model.VehicleCategory
import com.example.data.service.ReportCalculator
import com.example.data.util.FormatUtils
import com.example.ui.MainViewModel
import com.example.ui.components.CategoryPill
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DatePickerField
import com.example.ui.components.EditPaymentDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LedgerCard
import com.example.ui.components.PlateBadge
import com.example.ui.components.VehiclePhotoThumb
import com.example.ui.theme.JetBrainsMonoFontFamily

private enum class TransactionSort(val label: String) {
    NEWEST("Newest"),
    CASH_HIGH("Highest Cash"),
    PARCELS_HIGH("Most Parcels"),
    PLATE_AZ("Plate A–Z"),
}

@Composable
fun AllTransactionsScreen(
    viewModel: MainViewModel,
    onAddPayment: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val payments by viewModel.payments.collectAsStateWithLifecycle()
    val visits by viewModel.visits.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<VehicleCategory?>(null) }
    var sortBy by remember { mutableStateOf(TransactionSort.NEWEST) }
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var filterDate by remember { mutableStateOf("") }
    var minCashText by remember { mutableStateOf("") }
    var minParcelsText by remember { mutableStateOf("") }

    var editingPayment by remember { mutableStateOf<PaymentRecord?>(null) }
    var deletingPaymentId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(payments, query, selectedCategory, sortBy, filterDate, minCashText, minParcelsText) {
        val q = query.trim().uppercase()
        val minCash = minCashText.toDoubleOrNull()
        val minParcels = minParcelsText.toIntOrNull()
        val base = payments.filter { p ->
            val matchesQuery = q.isEmpty() ||
                p.registrationNumber.contains(q) ||
                p.category.label.uppercase().contains(q) ||
                p.notes.uppercase().contains(q) ||
                p.paymentDate.contains(q) ||
                p.cashPaidLkr.toInt().toString().contains(q) ||
                p.parcelsGiven.toString() == q
            val matchesCat = selectedCategory == null || p.category == selectedCategory
            val matchesDate = filterDate.isBlank() || p.paymentDate == filterDate
            val matchesCash = minCash == null || p.cashPaidLkr >= minCash
            val matchesParcels = minParcels == null || p.parcelsGiven >= minParcels
            matchesQuery && matchesCat && matchesDate && matchesCash && matchesParcels
        }
        when (sortBy) {
            TransactionSort.NEWEST -> base.sortedByDescending { "${it.paymentDate} ${it.paymentTime} ${it.createdAt}" }
            TransactionSort.CASH_HIGH -> base.sortedByDescending { it.cashPaidLkr }
            TransactionSort.PARCELS_HIGH -> base.sortedByDescending { it.parcelsGiven }
            TransactionSort.PLATE_AZ -> base.sortedBy { it.registrationNumber }
        }
    }

    val totalFilteredCash = remember(filtered) { filtered.sumOf { it.cashPaidLkr } }
    val totalFilteredParcels = remember(filtered) { filtered.sumOf { it.parcelsGiven } }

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
                    placeholder = { Text("Search plate, date, cash, parcels, or notes...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = showAdvancedFilters || filterDate.isNotBlank() || minCashText.isNotBlank() || minParcelsText.isNotBlank(),
                        onClick = { showAdvancedFilters = !showAdvancedFilters },
                        leadingIcon = { Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Filters") },
                    )
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All Types") },
                    )
                    VehicleCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat.shortLabel) },
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TransactionSort.entries.forEach { s ->
                        FilterChip(
                            selected = sortBy == s,
                            onClick = { sortBy = s },
                            label = { Text(s.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                if (showAdvancedFilters) {
                    Spacer(Modifier.height(10.dp))
                    DatePickerField(
                        label = "Exact Date Filter",
                        isoDate = filterDate.ifBlank { FormatUtils.todayIso() },
                        onDateSelected = { filterDate = it },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minCashText,
                            onValueChange = { minCashText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Min Cash (LKR)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = minParcelsText,
                            onValueChange = { minParcelsText = it.filter { c -> c.isDigit() } },
                            label = { Text("Min Parcels") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    TextButton(
                        onClick = {
                            filterDate = ""
                            minCashText = ""
                            minParcelsText = ""
                            selectedCategory = null
                            query = ""
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("Reset all filters") }
                }
            }
        }

        item {
            LedgerCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "${filtered.size} transactions",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${FormatUtils.formatInt(totalFilteredParcels)} parcels • ${FormatUtils.formatLkr(totalFilteredCash)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (filtered.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                val report = ReportCalculator.buildRangeReport(
                                    startIso = "2000-01-01",
                                    endIso = "2099-12-31",
                                    visits = visits,
                                    payments = filtered,
                                ).copy(
                                    title = "Filtered Transactions Export",
                                    periodLabel = "${filtered.size} Matching Records",
                                )
                                viewModel.exportReportCsv(report)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  Excel", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                LedgerCard {
                    EmptyStatePanel(
                        title = if (payments.isEmpty()) "No transactions recorded yet" else "No matching transactions",
                        message = if (payments.isEmpty()) {
                            "Every food parcel and cash payment given to drivers will be listed here."
                        } else {
                            "Adjust your search term or clear active filters."
                        },
                        icon = Icons.Outlined.ReceiptLong,
                        actionLabel = if (payments.isEmpty()) "Add Payment" else null,
                        onActionClick = if (payments.isEmpty()) onAddPayment else null,
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { p ->
                LedgerCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        VehiclePhotoThumb(photoPath = p.photoPath, category = p.category, size = 48.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PlateBadge(plateNumber = p.registrationNumber, compact = true)
                                CategoryPill(category = p.category)
                            }
                            Text(
                                text = "${FormatUtils.formatDisplayDate(p.paymentDate)} • ${FormatUtils.formatDisplayTime(p.paymentTime)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = FormatUtils.formatLkr(p.cashPaidLkr),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${p.parcelsGiven} parcels",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (p.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = p.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(onClick = { editingPayment = p }) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.cd_edit_record), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { deletingPaymentId = p.id }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_record),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    editingPayment?.let { record ->
        EditPaymentDialog(
            record = record,
            onSave = {
                viewModel.updatePayment(it)
                editingPayment = null
            },
            onDismiss = { editingPayment = null },
        )
    }
    deletingPaymentId?.let { id ->
        ConfirmDeleteDialog(
            title = "Delete Transaction?",
            message = "This payment record will be permanently removed and all report totals will update automatically.",
            onConfirm = { viewModel.deletePayment(id) },
            onDismiss = { deletingPaymentId = null },
        )
    }
}
