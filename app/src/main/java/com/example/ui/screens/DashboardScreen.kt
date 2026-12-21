package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AirportShuttle
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.DashboardStats
import com.example.data.util.FormatUtils
import com.example.ui.components.CashBarChart
import com.example.ui.components.CategoryBreakdownList
import com.example.ui.components.CategoryPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.LedgerCard
import com.example.ui.components.PlateBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.VehiclePhotoThumb
import com.example.ui.navigation.AppDestination
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DashboardScreen(
    stats: DashboardStats,
    settings: AppSettings,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Minimalist Header Banner
        item {
            LedgerCard(contentPadding = PaddingValues(0.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Image(
                        painter = painterResource(R.drawable.dashboard_banner_art_1797850765617),
                        contentDescription = stringResource(R.string.cd_banner_art),
                        contentScale = ContentScale.Crop,
                        alpha = 0.88f,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    ) {
                        Text(
                            text = FormatUtils.formatDisplayDate(stats.todayDate),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = settings.shopName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Today's live vehicle arrivals, parcel dispatch, and LKR cash ledger",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onNavigate(AppDestination.ADD_VEHICLE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_add_vehicle_btn"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                        ) {
                            Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Vehicle", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onNavigate(AppDestination.ADD_PAYMENT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_add_payment_btn"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                        ) {
                            Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Payment", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Today's Activity KPIs
        item {
            SectionHeader(
                title = "Today's Activity Summary",
                subtitle = FormatUtils.formatDisplayDate(stats.todayDate),
                actionLabel = "Daily Report",
                onActionClick = { onNavigate(AppDestination.DAILY_REPORTS) },
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricTile(
                        label = "Cash Paid Today",
                        value = FormatUtils.formatLkr(stats.todayCashLkr),
                        caption = "${stats.recentPayments.count { it.paymentDate == stats.todayDate }} payment entries",
                        icon = Icons.Outlined.Payments,
                        highlight = true,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricTile(
                        label = "Parcels Today",
                        value = FormatUtils.formatInt(stats.todayParcels),
                        caption = "Food parcels given",
                        icon = Icons.Outlined.Inventory2,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricTile(
                        label = "Vehicles Today",
                        value = stats.todayVehicles.toString(),
                        icon = Icons.Outlined.LocalShipping,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricTile(
                        label = "Buses",
                        value = stats.todayBuses.toString(),
                        icon = Icons.Outlined.DirectionsBus,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricTile(
                        label = "Vans",
                        value = stats.todayVans.toString(),
                        icon = Icons.Outlined.AirportShuttle,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricTile(
                        label = "Other Vehicles",
                        value = stats.todayOthers.toString(),
                        icon = Icons.Outlined.DirectionsCar,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // This Month Summary Strip
        item {
            LedgerCard {
                SectionHeader(
                    title = "This Month Summary",
                    subtitle = FormatUtils.formatMonthYear(FormatUtils.currentYear(), FormatUtils.currentMonthIndex()),
                    actionLabel = "Monthly",
                    onActionClick = { onNavigate(AppDestination.MONTHLY_REPORTS) },
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MonthMiniStat(
                        label = "Arrivals",
                        value = FormatUtils.formatInt(stats.monthVehicles),
                        modifier = Modifier.weight(1f),
                    )
                    MonthMiniStat(
                        label = "Parcels",
                        value = FormatUtils.formatInt(stats.monthParcels),
                        modifier = Modifier.weight(1f),
                    )
                    MonthMiniStat(
                        label = "Cash (LKR)",
                        value = FormatUtils.formatLkr(stats.monthCashLkr, "Rs. "),
                        modifier = Modifier.weight(1.4f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${stats.totalRegisteredVehicles} unique vehicles saved in local registry",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 7-Day Cash Expenditure Chart
        item {
            LedgerCard {
                SectionHeader(
                    title = "7-Day Payment Trend",
                    subtitle = "Daily cash paid to drivers (LKR)",
                    actionLabel = "Range",
                    onActionClick = { onNavigate(AppDestination.RANGE_REPORTS) },
                )
                Spacer(Modifier.height(8.dp))
                CashBarChart(points = stats.last7DaysTrend)
            }
        }

        // Category Breakdown
        item {
            LedgerCard {
                SectionHeader(
                    title = "Vehicle Category Breakdown",
                    subtitle = "Current month distribution",
                )
                Spacer(Modifier.height(12.dp))
                CategoryBreakdownList(breakdown = stats.categoryBreakdownMonth)
            }
        }

        // Recent Vehicle Registrations
        item {
            LedgerCard {
                SectionHeader(
                    title = "Recent Vehicle Arrivals",
                    actionLabel = "History",
                    onActionClick = { onNavigate(AppDestination.VEHICLE_HISTORY) },
                )
                Spacer(Modifier.height(8.dp))
                if (stats.recentVisits.isEmpty()) {
                    EmptyStatePanel(
                        title = "No vehicles recorded yet",
                        message = "Capture a vehicle photo with OCR plate detection or enter a number manually to start your ledger.",
                        actionLabel = "Register First Vehicle",
                        onActionClick = { onNavigate(AppDestination.ADD_VEHICLE) },
                    )
                } else {
                    stats.recentVisits.forEachIndexed { idx, visit ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            VehiclePhotoThumb(photoPath = visit.photoPath, category = visit.category, size = 46.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                PlateBadge(plateNumber = visit.registrationNumber, compact = true)
                                Text(
                                    text = "${FormatUtils.formatDisplayDate(visit.visitDate)} • ${FormatUtils.formatDisplayTime(visit.arrivalTime)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            CategoryPill(category = visit.category)
                        }
                        if (idx < stats.recentVisits.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }

        // Recent Payments
        item {
            LedgerCard {
                SectionHeader(
                    title = "Recent Payment Entries",
                    actionLabel = "All Ledger",
                    onActionClick = { onNavigate(AppDestination.ALL_TRANSACTIONS) },
                )
                Spacer(Modifier.height(8.dp))
                if (stats.recentPayments.isEmpty()) {
                    EmptyStatePanel(
                        title = "No payment records yet",
                        message = "Record food parcels and LKR cash payments for visiting drivers.",
                        icon = Icons.Outlined.Assessment,
                        actionLabel = "Add Payment & Parcels",
                        onActionClick = { onNavigate(AppDestination.ADD_PAYMENT) },
                    )
                } else {
                    stats.recentPayments.forEachIndexed { idx, p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = p.registrationNumber,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    CategoryPill(category = p.category)
                                }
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
                        if (idx < stats.recentPayments.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthMiniStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
