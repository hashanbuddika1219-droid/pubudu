package com.example.data.service

import com.example.data.model.CategoryBreakdown
import com.example.data.model.DailyTrendPoint
import com.example.data.model.DashboardStats
import com.example.data.model.MonthlyTrendPoint
import com.example.data.model.PaymentRecord
import com.example.data.model.ReportSummary
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleSummary
import com.example.data.model.VehicleVisitRecord
import com.example.data.util.FormatUtils

object ReportCalculator {

    fun buildDashboardStats(
        vehicles: List<VehicleRecord>,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
        todayIso: String = FormatUtils.todayIso(),
    ): DashboardStats {
        val monthPrefix = todayIso.take(7)

        val todayVisits = visits.filter { it.visitDate == todayIso }
        val todayPayments = payments.filter { it.paymentDate == todayIso }
        val monthVisits = visits.filter { it.visitDate.startsWith(monthPrefix) }
        val monthPayments = payments.filter { it.paymentDate.startsWith(monthPrefix) }

        val todayBuses = todayVisits.count { it.category == VehicleCategory.BUS }
        val todayVans = todayVisits.count { it.category == VehicleCategory.VAN }
        val todayOthers = todayVisits.size - todayBuses - todayVans

        val last7Dates = FormatUtils.lastNDates(7, todayIso)
        val trend = last7Dates.map { date ->
            val vCount = visits.count { it.visitDate == date }
            val pList = payments.filter { it.paymentDate == date }
            DailyTrendPoint(
                date = date,
                label = FormatUtils.formatShortDate(date),
                visitCount = vCount,
                cashLkr = pList.sumOf { it.cashPaidLkr },
                parcels = pList.sumOf { it.parcelsGiven },
            )
        }

        return DashboardStats(
            todayDate = todayIso,
            currentMonthPrefix = monthPrefix,
            todayVehicles = todayVisits.size,
            todayBuses = todayBuses,
            todayVans = todayVans,
            todayOthers = todayOthers,
            todayCashLkr = todayPayments.sumOf { it.cashPaidLkr },
            todayParcels = todayPayments.sumOf { it.parcelsGiven },
            monthVehicles = monthVisits.size,
            monthCashLkr = monthPayments.sumOf { it.cashPaidLkr },
            monthParcels = monthPayments.sumOf { it.parcelsGiven },
            totalRegisteredVehicles = vehicles.size,
            categoryBreakdownToday = buildCategoryBreakdown(todayVisits, todayPayments),
            categoryBreakdownMonth = buildCategoryBreakdown(monthVisits, monthPayments),
            last7DaysTrend = trend,
            recentVisits = visits.take(6),
            recentPayments = payments.take(6),
        )
    }

    fun buildVehicleSummaries(
        vehicles: List<VehicleRecord>,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): List<VehicleSummary> {
        val visitsByVehicle = visits.groupBy { it.vehicleId }
        val paymentsByVehicle = payments.groupBy { it.vehicleId }

        return vehicles.map { vehicle ->
            val vVisits = visitsByVehicle[vehicle.id].orEmpty()
            val vPayments = paymentsByVehicle[vehicle.id].orEmpty()
            val latestVisit = vVisits.maxByOrNull { "${it.visitDate} ${it.arrivalTime}" }
            val latestPayment = vPayments.maxByOrNull { "${it.paymentDate} ${it.paymentTime}" }

            val lastDate = listOfNotNull(latestVisit?.visitDate, latestPayment?.paymentDate, vehicle.firstVisitDate)
                .maxOrNull() ?: vehicle.firstVisitDate
            val lastTime = when {
                latestVisit != null && latestVisit.visitDate == lastDate -> latestVisit.arrivalTime
                latestPayment != null && latestPayment.paymentDate == lastDate -> latestPayment.paymentTime
                else -> vehicle.firstArrivalTime
            }

            VehicleSummary(
                vehicle = vehicle,
                totalVisits = maxOf(vVisits.size, vPayments.size),
                totalParcels = vPayments.sumOf { it.parcelsGiven },
                totalCashLkr = vPayments.sumOf { it.cashPaidLkr },
                lastVisitDate = lastDate,
                lastVisitTime = lastTime,
                latestPhotoPath = latestVisit?.photoPath ?: vehicle.photoPath ?: latestPayment?.photoPath,
            )
        }.sortedByDescending { "${it.lastVisitDate} ${it.lastVisitTime}" }
    }

    fun buildDailyReport(
        dateIso: String,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): ReportSummary {
        val filteredVisits = visits.filter { it.visitDate == dateIso }
        val filteredPayments = payments.filter { it.paymentDate == dateIso }
        return assembleReport(
            title = "Daily Business Report",
            periodLabel = FormatUtils.formatDisplayDate(dateIso),
            visits = filteredVisits,
            payments = filteredPayments,
            datesForTrend = listOf(dateIso),
        )
    }

    fun buildRangeReport(
        startIso: String,
        endIso: String,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): ReportSummary {
        val safeStart = if (startIso <= endIso) startIso else endIso
        val safeEnd = if (startIso <= endIso) endIso else startIso
        val filteredVisits = visits.filter { it.visitDate in safeStart..safeEnd }
        val filteredPayments = payments.filter { it.paymentDate in safeStart..safeEnd }
        val allDates = FormatUtils.datesInRange(safeStart, safeEnd, maxDays = 62)
        return assembleReport(
            title = "Custom Date Range Report",
            periodLabel = "${FormatUtils.formatDisplayDate(safeStart)} – ${FormatUtils.formatDisplayDate(safeEnd)}",
            visits = filteredVisits,
            payments = filteredPayments,
            datesForTrend = allDates,
        )
    }

    fun buildMonthlyReport(
        year: Int,
        monthZeroBased: Int,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): ReportSummary {
        val prefix = FormatUtils.monthPrefix(year, monthZeroBased)
        val (first, last) = FormatUtils.monthBounds(year, monthZeroBased)
        val filteredVisits = visits.filter { it.visitDate.startsWith(prefix) }
        val filteredPayments = payments.filter { it.paymentDate.startsWith(prefix) }
        return assembleReport(
            title = "Monthly Summary Report",
            periodLabel = FormatUtils.formatMonthYear(year, monthZeroBased),
            visits = filteredVisits,
            payments = filteredPayments,
            datesForTrend = FormatUtils.datesInRange(first, last, maxDays = 31),
        )
    }

    fun buildYearlyComparison(
        year: Int,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): List<MonthlyTrendPoint> {
        return (0..11).map { monthIdx ->
            val prefix = FormatUtils.monthPrefix(year, monthIdx)
            val mVisits = visits.filter { it.visitDate.startsWith(prefix) }
            val mPayments = payments.filter { it.paymentDate.startsWith(prefix) }
            MonthlyTrendPoint(
                monthIndex = monthIdx,
                label = FormatUtils.formatMonthShort(monthIdx),
                visitCount = mVisits.size,
                cashLkr = mPayments.sumOf { it.cashPaidLkr },
                parcels = mPayments.sumOf { it.parcelsGiven },
            )
        }
    }

    fun buildYearlyReport(
        year: Int,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): ReportSummary {
        val prefix = "$year-"
        val filteredVisits = visits.filter { it.visitDate.startsWith(prefix) }
        val filteredPayments = payments.filter { it.paymentDate.startsWith(prefix) }
        return assembleReport(
            title = "Yearly Summary Report",
            periodLabel = "Year $year",
            visits = filteredVisits,
            payments = filteredPayments,
            datesForTrend = emptyList(),
        )
    }

    private fun assembleReport(
        title: String,
        periodLabel: String,
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
        datesForTrend: List<String>,
    ): ReportSummary {
        val busCount = visits.count { it.category == VehicleCategory.BUS }
        val vanCount = visits.count { it.category == VehicleCategory.VAN }
        val otherCount = visits.size - busCount - vanCount
        val uniqueVehicles = (visits.map { it.registrationNumber } + payments.map { it.registrationNumber })
            .toSet().size

        val trendPoints = datesForTrend.map { d ->
            val dv = visits.count { it.visitDate == d }
            val dp = payments.filter { it.paymentDate == d }
            DailyTrendPoint(
                date = d,
                label = FormatUtils.formatShortDate(d),
                visitCount = dv,
                cashLkr = dp.sumOf { it.cashPaidLkr },
                parcels = dp.sumOf { it.parcelsGiven },
            )
        }

        return ReportSummary(
            title = title,
            periodLabel = periodLabel,
            totalArrivals = visits.size,
            uniqueVehicles = uniqueVehicles,
            busCount = busCount,
            vanCount = vanCount,
            otherCount = otherCount,
            totalParcels = payments.sumOf { it.parcelsGiven },
            totalCashLkr = payments.sumOf { it.cashPaidLkr },
            categoryBreakdown = buildCategoryBreakdown(visits, payments),
            dailyBreakdown = trendPoints,
            visits = visits,
            payments = payments,
        )
    }

    private fun buildCategoryBreakdown(
        visits: List<VehicleVisitRecord>,
        payments: List<PaymentRecord>,
    ): List<CategoryBreakdown> {
        return VehicleCategory.entries.map { cat ->
            val cv = visits.filter { it.category == cat }
            val cp = payments.filter { it.category == cat }
            CategoryBreakdown(
                category = cat,
                visitCount = cv.size,
                vehicleCount = (cv.map { it.registrationNumber } + cp.map { it.registrationNumber }).toSet().size,
                parcels = cp.sumOf { it.parcelsGiven },
                cashLkr = cp.sumOf { it.cashPaidLkr },
            )
        }.filter { it.visitCount > 0 || it.cashLkr > 0 || it.parcels > 0 }
            .sortedByDescending { it.cashLkr + it.visitCount }
    }
}
