package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val route: String,
    val title: String,
    val shortTitle: String,
    val section: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DASHBOARD(
        route = "dashboard",
        title = "Dashboard",
        shortTitle = "Home",
        section = "Overview",
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
    ),
    ADD_VEHICLE(
        route = "add_vehicle",
        title = "Add Vehicle",
        shortTitle = "Vehicle",
        section = "Operations",
        selectedIcon = Icons.Filled.AddCircle,
        unselectedIcon = Icons.Outlined.AddCircleOutline,
    ),
    ADD_PAYMENT(
        route = "add_payment",
        title = "Add Payment & Parcels",
        shortTitle = "Payment",
        section = "Operations",
        selectedIcon = Icons.Filled.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet,
    ),
    VEHICLE_HISTORY(
        route = "vehicle_history",
        title = "Vehicle History",
        shortTitle = "History",
        section = "Records",
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History,
    ),
    ALL_TRANSACTIONS(
        route = "all_transactions",
        title = "All Transactions",
        shortTitle = "Ledger",
        section = "Records",
        selectedIcon = Icons.Filled.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong,
    ),
    DAILY_REPORTS(
        route = "daily_reports",
        title = "Daily Reports",
        shortTitle = "Daily",
        section = "Reports",
        selectedIcon = Icons.Filled.Assessment,
        unselectedIcon = Icons.Outlined.Assessment,
    ),
    RANGE_REPORTS(
        route = "date_range_reports",
        title = "Date Range Reports",
        shortTitle = "Range",
        section = "Reports",
        selectedIcon = Icons.Filled.DateRange,
        unselectedIcon = Icons.Outlined.DateRange,
    ),
    MONTHLY_REPORTS(
        route = "monthly_reports",
        title = "Monthly Reports",
        shortTitle = "Monthly",
        section = "Reports",
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
    ),
    SETTINGS(
        route = "settings",
        title = "Settings",
        shortTitle = "Settings",
        section = "System",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
    );

    companion object {
        val bottomBarItems = listOf(DASHBOARD, ADD_VEHICLE, ADD_PAYMENT, VEHICLE_HISTORY, DAILY_REPORTS)
    }
}
