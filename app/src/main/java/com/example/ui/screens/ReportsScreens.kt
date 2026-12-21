package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AirportShuttle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ReportSummary
import com.example.data.util.FormatUtils
import com.example.ui.MainViewModel
import com.example.ui.components.CashBarChart
import com.example.ui.components.CategoryBreakdownList
import com.example.ui.components.CategoryPill
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.LedgerCard
import com.example.ui.components.MonthlyBarChart
import com.example.ui.components.PlateBadge
import com.example.ui.components.ReportExportBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.VehiclePhotoThumb
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyReportScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()

    val today = remember { FormatUtils.todayIso() }
    var isRangeMode by remember { mutableStateOf(false) }
    var selectedDate by remember { mutableStateOf(today) }
    var startDate by remember {
        mutableStateOf(FormatUtils.lastNDates(7, today).firstOrNull() ?: today)
    }
    var endDate by remember { mutableStateOf(today) }

    val report = remember(isRangeMode, selectedDate, startDate, endDate, visits, payments) {
        if (isRangeMode) viewModel.buildRangeReport(startDate, endDate)
        else viewModel.buildDailyReport(selectedDate)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            LedgerCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isRangeMode,
                        onClick = { isRangeMode = false },
                        label = { Text("Single Date") },
                    )
                    FilterChip(
                        selected = isRangeMode,
                        onClick = { isRangeMode = true },
                        label = { Text("Date Range") },
                    )
                }
                Spacer(Modifier.height(10.dp))

                if (!isRangeMode) {
                    DatePickerField(
                        label = "Select Report Date",
                        isoDate = selectedDate,
                        onDateSelected = { selectedDate = it },
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DatePickerField(
                            label = "From Date",
                            isoDate = startDate,
                            onDateSelected = { startDate = it },
                            modifier = Modifier.weight(1f),
                        )
                        DatePickerField(
                            label = "To Date",
                            isoDate = endDate,
                            onDateSelected = { endDate = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    QuickRangeChips(
                        today = today,
                        onSelectRange = { start, end ->
                            startDate = start
                            endDate = end
                        },
                    )
                }

                Spacer(Modifier.height(12.dp))
                ReportExportBar(
                    onExportPdf = { viewModel.exportReportPdf(report) },
                    onExportCsv = { viewModel.exportReportCsv(report) },
                    onPrint = { viewModel.printReport(context, report) },
                )
            }
        }

        item { ReportKpiGrid(report) }

        if (isRangeMode) {
            item {
                LedgerCard {
                    SectionHeader(title = "Daily Expenditure Trend", subtitle = report.periodLabel)
                    Spacer(Modifier.height(8.dp))
                    CashBarChart(points = report.dailyBreakdown)
                }
            }
        }

        item {
            LedgerCard {
                SectionHeader(title = "Category Breakdown", subtitle = report.periodLabel)
                Spacer(Modifier.height(10.dp))
                CategoryBreakdownList(breakdown = report.categoryBreakdown)
            }
        }

        if (isRangeMode) {
            item {
                DailyBreakdownListCard(report)
            }
        }

        item {
            LedgerCard {
                SectionHeader(title = "Vehicle Arrivals (${report.visits.size})")
                Spacer(Modifier.height(8.dp))
                if (report.visits.isEmpty()) {
                    Text(
                        text = "No vehicles recorded for ${report.periodLabel}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    report.visits.forEachIndexed { idx, v ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            VehiclePhotoThumb(photoPath = v.photoPath, category = v.category, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                PlateBadge(plateNumber = v.registrationNumber, compact = true)
                                Text(
                                    text = buildString {
                                        if (isRangeMode) {
                                            append(FormatUtils.formatShortDate(v.visitDate))
                                            append(" • ")
                                        }
                                        append(FormatUtils.formatDisplayTime(v.arrivalTime))
                                        if (v.notes.isNotBlank()) {
                                            append(" • ")
                                            append(v.notes)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            CategoryPill(category = v.category)
                        }
                        if (idx < report.visits.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }

        item { PaymentRecordsSection(report) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RangeReportScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()

    val today = remember { FormatUtils.todayIso() }
    var startDate by remember {
        mutableStateOf(FormatUtils.dateToIso(FormatUtils.currentYear(), FormatUtils.currentMonthIndex(), 1))
    }
    var endDate by remember { mutableStateOf(today) }

    val report = remember(startDate, endDate, visits, payments) {
        viewModel.buildRangeReport(startDate, endDate)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            LedgerCard {
                SectionHeader(
                    title = "Custom Date Range",
                    subtitle = report.periodLabel,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePickerField(
                        label = "From Date",
                        isoDate = startDate,
                        onDateSelected = { startDate = it },
                        modifier = Modifier.weight(1f),
                    )
                    DatePickerField(
                        label = "To Date",
                        isoDate = endDate,
                        onDateSelected = { endDate = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                QuickRangeChips(
                    today = today,
                    onSelectRange = { start, end ->
                        startDate = start
                        endDate = end
                    },
                )
                Spacer(Modifier.height(12.dp))
                ReportExportBar(
                    onExportPdf = { viewModel.exportReportPdf(report) },
                    onExportCsv = { viewModel.exportReportCsv(report) },
                    onPrint = { viewModel.printReport(context, report) },
                )
            }
        }

        item { ReportKpiGrid(report) }

        item {
            LedgerCard {
                SectionHeader(title = "Daily Expenditure Trend", subtitle = "LKR paid per day in selected range")
                Spacer(Modifier.height(8.dp))
                CashBarChart(points = report.dailyBreakdown)
            }
        }

        item {
            LedgerCard {
                SectionHeader(title = "Daily Breakdown")
                Spacer(Modifier.height(8.dp))
                val activeDays = report.dailyBreakdown.filter { it.visitCount > 0 || it.cashLkr > 0 || it.parcels > 0 }
                if (activeDays.isEmpty()) {
                    EmptyStatePanel(
                        title = "No activity in range",
                        message = "No vehicles or payments were recorded between the selected dates.",
                    )
                } else {
                    activeDays.reversed().forEachIndexed { idx, d ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = FormatUtils.formatDisplayDate(d.date),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = "${d.visitCount} arrivals • ${d.parcels} parcels",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = FormatUtils.formatLkr(d.cashLkr),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (idx < activeDays.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }

        item { PaymentRecordsSection(report) }
    }
}

@Composable
fun MonthlyYearlyReportScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()

    var isYearlyMode by remember { mutableStateOf(false) }
    var selectedYear by remember { mutableIntStateOf(FormatUtils.currentYear()) }
    var selectedMonth by remember { mutableIntStateOf(FormatUtils.currentMonthIndex()) }

    val report = remember(isYearlyMode, selectedYear, selectedMonth, visits, payments) {
        if (isYearlyMode) viewModel.buildYearlyReport(selectedYear)
        else viewModel.buildMonthlyReport(selectedYear, selectedMonth)
    }

    val yearlyComparison = remember(selectedYear, visits, payments) {
        viewModel.buildYearlyComparison(selectedYear)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            LedgerCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isYearlyMode,
                        onClick = { isYearlyMode = false },
                        label = { Text("Monthly Summary") },
                    )
                    FilterChip(
                        selected = isYearlyMode,
                        onClick = { isYearlyMode = true },
                        label = { Text("Yearly Summary") },
                    )
                }
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = {
                            if (isYearlyMode) {
                                selectedYear -= 1
                            } else if (selectedMonth == 0) {
                                selectedMonth = 11
                                selectedYear -= 1
                            } else {
                                selectedMonth -= 1
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous period")
                    }
                    Text(
                        text = if (isYearlyMode) "Year $selectedYear" else FormatUtils.formatMonthYear(selectedYear, selectedMonth),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(
                        onClick = {
                            if (isYearlyMode) {
                                selectedYear += 1
                            } else if (selectedMonth == 11) {
                                selectedMonth = 0
                                selectedYear += 1
                            } else {
                                selectedMonth += 1
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Next period")
                    }
                }

                Spacer(Modifier.height(10.dp))
                ReportExportBar(
                    onExportPdf = { viewModel.exportReportPdf(report) },
                    onExportCsv = { viewModel.exportReportCsv(report) },
                    onPrint = { viewModel.printReport(context, report) },
                )
            }
        }

        item { ReportKpiGrid(report) }

        item {
            LedgerCard {
                if (isYearlyMode) {
                    SectionHeader(title = "Monthly Comparison ($selectedYear)", subtitle = "Cash expenditure Jan–Dec (LKR)")
                    Spacer(Modifier.height(8.dp))
                    MonthlyBarChart(points = yearlyComparison)
                } else {
                    SectionHeader(title = "Daily Expenditure Trend", subtitle = report.periodLabel)
                    Spacer(Modifier.height(8.dp))
                    CashBarChart(points = report.dailyBreakdown)
                }
            }
        }

        item {
            LedgerCard {
                SectionHeader(title = "Vehicle Category Statistics", subtitle = report.periodLabel)
                Spacer(Modifier.height(10.dp))
                CategoryBreakdownList(breakdown = report.categoryBreakdown)
            }
        }

        if (isYearlyMode) {
            item {
                LedgerCard {
                    SectionHeader(title = "Month-by-Month Totals ($selectedYear)")
                    Spacer(Modifier.height(8.dp))
                    val activeMonths = yearlyComparison.filter { it.visitCount > 0 || it.cashLkr > 0 || it.parcels > 0 }
                    if (activeMonths.isEmpty()) {
                        Text(
                            text = "No transactions recorded in $selectedYear.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        activeMonths.forEachIndexed { idx, m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = FormatUtils.formatMonthYear(selectedYear, m.monthIndex),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = "${m.visitCount} arrivals • ${m.parcels} parcels",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatLkr(m.cashLkr),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (idx < activeMonths.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        } else {
            item {
                LedgerCard {
                    SectionHeader(title = "Monthly Comparison ($selectedYear)", subtitle = "Year-to-date cash paid (LKR)")
                    Spacer(Modifier.height(8.dp))
                    MonthlyBarChart(points = yearlyComparison)
                }
            }
        }
    }
}

@Composable
private fun ReportKpiGrid(report: ReportSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiMetricTile(
                label = "Total Cash Paid",
                value = FormatUtils.formatLkr(report.totalCashLkr),
                icon = Icons.Outlined.Payments,
                highlight = true,
                modifier = Modifier.weight(1f),
            )
            KpiMetricTile(
                label = "Total Parcels",
                value = FormatUtils.formatInt(report.totalParcels),
                icon = Icons.Outlined.Inventory2,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiMetricTile(
                label = "Total Arrivals",
                value = report.totalArrivals.toString(),
                caption = "${report.uniqueVehicles} unique vehicles",
                icon = Icons.Outlined.LocalShipping,
                modifier = Modifier.weight(1f),
            )
            KpiMetricTile(
                label = "Buses",
                value = report.busCount.toString(),
                icon = Icons.Outlined.DirectionsBus,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiMetricTile(
                label = "Vans",
                value = report.vanCount.toString(),
                icon = Icons.Outlined.AirportShuttle,
                modifier = Modifier.weight(1f),
            )
            KpiMetricTile(
                label = "Other Vehicles",
                value = report.otherCount.toString(),
                icon = Icons.Outlined.DirectionsCar,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PaymentRecordsSection(report: ReportSummary) {
    LedgerCard {
        SectionHeader(title = "Payment Records (${report.payments.size})")
        Spacer(Modifier.height(8.dp))
        if (report.payments.isEmpty()) {
            Text(
                text = "No payment records found for ${report.periodLabel}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            report.payments.forEachIndexed { idx, p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${p.registrationNumber} • ${p.category.shortLabel}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "${p.parcelsGiven} parcels • ${FormatUtils.formatDisplayDate(p.paymentDate)} ${p.paymentTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = FormatUtils.formatLkr(p.cashPaidLkr),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (idx < report.payments.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickRangeChips(
    today: String,
    onSelectRange: (String, String) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = false,
            onClick = { onSelectRange(today, today) },
            label = { Text("Today", style = MaterialTheme.typography.labelSmall) },
        )
        FilterChip(
            selected = false,
            onClick = {
                val start = FormatUtils.lastNDates(7, today).firstOrNull() ?: today
                onSelectRange(start, today)
            },
            label = { Text("Last 7 Days", style = MaterialTheme.typography.labelSmall) },
        )
        FilterChip(
            selected = false,
            onClick = {
                val start = FormatUtils.dateToIso(FormatUtils.currentYear(), FormatUtils.currentMonthIndex(), 1)
                onSelectRange(start, today)
            },
            label = { Text("This Month", style = MaterialTheme.typography.labelSmall) },
        )
        FilterChip(
            selected = false,
            onClick = {
                val curYear = FormatUtils.currentYear()
                val curMonth = FormatUtils.currentMonthIndex()
                val (prevYear, prevMonth) = if (curMonth == 0) (curYear - 1) to 11 else curYear to (curMonth - 1)
                val (first, last) = FormatUtils.monthBounds(prevYear, prevMonth)
                onSelectRange(first, last)
            },
            label = { Text("Last Month", style = MaterialTheme.typography.labelSmall) },
        )
    }
}

@Composable
private fun DailyBreakdownListCard(report: ReportSummary) {
    LedgerCard {
        SectionHeader(title = "Daily Breakdown", subtitle = "Sorted by date")
        Spacer(Modifier.height(8.dp))
        val activeDays = report.dailyBreakdown
            .filter { it.visitCount > 0 || it.cashLkr > 0 || it.parcels > 0 }
            .sortedBy { it.date }
        if (activeDays.isEmpty()) {
            EmptyStatePanel(
                title = "No activity in range",
                message = "No vehicles or payments were recorded between the selected dates.",
            )
        } else {
            activeDays.forEachIndexed { idx, d ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = FormatUtils.formatDisplayDate(d.date),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "${d.visitCount} arrivals • ${d.parcels} parcels",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = FormatUtils.formatLkr(d.cashLkr),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (idx < activeDays.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
