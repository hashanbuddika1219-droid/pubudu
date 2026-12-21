package com.example.data.model

enum class VehicleCategory(val label: String, val shortLabel: String) {
    BUS("Bus", "Bus"),
    VAN("Van", "Van"),
    LORRY("Lorry", "Lorry"),
    CAR("Car", "Car"),
    THREE_WHEELER("Three Wheeler", "3-Whl"),
    OTHER("Other", "Other");

    companion object {
        fun fromName(name: String): VehicleCategory =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) || it.label.equals(name, ignoreCase = true) }
                ?: OTHER
    }
}

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System Default");

    companion object {
        fun fromName(name: String): ThemeMode =
            entries.firstOrNull { it.name == name } ?: LIGHT
    }
}

data class VehicleRecord(
    val id: String,
    val registrationNumber: String,
    val category: VehicleCategory,
    val photoPath: String?,
    val firstVisitDate: String,
    val firstArrivalTime: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
)

data class VehicleVisitRecord(
    val id: String,
    val vehicleId: String,
    val registrationNumber: String,
    val category: VehicleCategory,
    val photoPath: String?,
    val visitDate: String,
    val arrivalTime: String,
    val notes: String,
    val createdAt: Long,
)

data class PaymentRecord(
    val id: String,
    val vehicleId: String,
    val visitId: String?,
    val registrationNumber: String,
    val category: VehicleCategory,
    val photoPath: String?,
    val parcelsGiven: Int,
    val cashPaidLkr: Double,
    val paymentDate: String,
    val paymentTime: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
)

data class VehicleSummary(
    val vehicle: VehicleRecord,
    val totalVisits: Int,
    val totalParcels: Int,
    val totalCashLkr: Double,
    val lastVisitDate: String,
    val lastVisitTime: String,
    val latestPhotoPath: String?,
)

data class CategoryBreakdown(
    val category: VehicleCategory,
    val visitCount: Int,
    val vehicleCount: Int,
    val parcels: Int,
    val cashLkr: Double,
)

data class DailyTrendPoint(
    val date: String,
    val label: String,
    val visitCount: Int,
    val cashLkr: Double,
    val parcels: Int,
)

data class MonthlyTrendPoint(
    val monthIndex: Int, // 0..11
    val label: String,
    val visitCount: Int,
    val cashLkr: Double,
    val parcels: Int,
)

data class DashboardStats(
    val todayDate: String,
    val currentMonthPrefix: String,
    val todayVehicles: Int,
    val todayBuses: Int,
    val todayVans: Int,
    val todayOthers: Int,
    val todayCashLkr: Double,
    val todayParcels: Int,
    val monthVehicles: Int,
    val monthCashLkr: Double,
    val monthParcels: Int,
    val totalRegisteredVehicles: Int,
    val categoryBreakdownToday: List<CategoryBreakdown>,
    val categoryBreakdownMonth: List<CategoryBreakdown>,
    val last7DaysTrend: List<DailyTrendPoint>,
    val recentVisits: List<VehicleVisitRecord>,
    val recentPayments: List<PaymentRecord>,
)

data class ReportSummary(
    val title: String,
    val periodLabel: String,
    val totalArrivals: Int,
    val uniqueVehicles: Int,
    val busCount: Int,
    val vanCount: Int,
    val otherCount: Int,
    val totalParcels: Int,
    val totalCashLkr: Double,
    val categoryBreakdown: List<CategoryBreakdown>,
    val dailyBreakdown: List<DailyTrendPoint>,
    val visits: List<VehicleVisitRecord>,
    val payments: List<PaymentRecord>,
    val fileSlug: String = "",
)

data class AppSettings(
    val shopName: String = "Galewela Pubudu Sweets House",
    val shopSubtitle: String = "Vehicle & Payment Management System",
    val shopAddress: String = "Galewela, Matale District, Sri Lanka",
    val shopPhone: String = "",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
)

data class BackupStats(
    val vehiclesImported: Int,
    val visitsImported: Int,
    val paymentsImported: Int,
)
