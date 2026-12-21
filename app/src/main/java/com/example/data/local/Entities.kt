package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.PaymentRecord
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleVisitRecord

@Entity(
    tableName = "vehicles",
    indices = [
        Index(value = ["registrationNumber"], unique = true),
    ]
)
data class VehicleEntity(
    @PrimaryKey val id: String,
    val registrationNumber: String,
    val category: String,
    val photoPath: String?,
    val firstVisitDate: String,
    val firstArrivalTime: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toDomain(): VehicleRecord = VehicleRecord(
        id = id,
        registrationNumber = registrationNumber,
        category = VehicleCategory.fromName(category),
        photoPath = photoPath,
        firstVisitDate = firstVisitDate,
        firstArrivalTime = firstArrivalTime,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        fun fromDomain(record: VehicleRecord): VehicleEntity = VehicleEntity(
            id = record.id,
            registrationNumber = record.registrationNumber,
            category = record.category.name,
            photoPath = record.photoPath,
            firstVisitDate = record.firstVisitDate,
            firstArrivalTime = record.firstArrivalTime,
            notes = record.notes,
            createdAt = record.createdAt,
            updatedAt = record.updatedAt,
        )
    }
}

@Entity(
    tableName = "vehicle_visits",
    indices = [
        Index(value = ["vehicleId"]),
        Index(value = ["visitDate"]),
        Index(value = ["registrationNumber"]),
    ]
)
data class VehicleVisitEntity(
    @PrimaryKey val id: String,
    val vehicleId: String,
    val registrationNumber: String,
    val category: String,
    val photoPath: String?,
    val visitDate: String,
    val arrivalTime: String,
    val notes: String,
    val createdAt: Long,
) {
    fun toDomain(): VehicleVisitRecord = VehicleVisitRecord(
        id = id,
        vehicleId = vehicleId,
        registrationNumber = registrationNumber,
        category = VehicleCategory.fromName(category),
        photoPath = photoPath,
        visitDate = visitDate,
        arrivalTime = arrivalTime,
        notes = notes,
        createdAt = createdAt,
    )

    companion object {
        fun fromDomain(record: VehicleVisitRecord): VehicleVisitEntity = VehicleVisitEntity(
            id = record.id,
            vehicleId = record.vehicleId,
            registrationNumber = record.registrationNumber,
            category = record.category.name,
            photoPath = record.photoPath,
            visitDate = record.visitDate,
            arrivalTime = record.arrivalTime,
            notes = record.notes,
            createdAt = record.createdAt,
        )
    }
}

@Entity(
    tableName = "payment_records",
    indices = [
        Index(value = ["vehicleId"]),
        Index(value = ["paymentDate"]),
        Index(value = ["registrationNumber"]),
    ]
)
data class PaymentRecordEntity(
    @PrimaryKey val id: String,
    val vehicleId: String,
    val visitId: String?,
    val registrationNumber: String,
    val category: String,
    val photoPath: String?,
    val parcelsGiven: Int,
    val cashPaidLkr: Double,
    val paymentDate: String,
    val paymentTime: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toDomain(): PaymentRecord = PaymentRecord(
        id = id,
        vehicleId = vehicleId,
        visitId = visitId,
        registrationNumber = registrationNumber,
        category = VehicleCategory.fromName(category),
        photoPath = photoPath,
        parcelsGiven = parcelsGiven,
        cashPaidLkr = cashPaidLkr,
        paymentDate = paymentDate,
        paymentTime = paymentTime,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        fun fromDomain(record: PaymentRecord): PaymentRecordEntity = PaymentRecordEntity(
            id = record.id,
            vehicleId = record.vehicleId,
            visitId = record.visitId,
            registrationNumber = record.registrationNumber,
            category = record.category.name,
            photoPath = record.photoPath,
            parcelsGiven = record.parcelsGiven,
            cashPaidLkr = record.cashPaidLkr,
            paymentDate = record.paymentDate,
            paymentTime = record.paymentTime,
            notes = record.notes,
            createdAt = record.createdAt,
            updatedAt = record.updatedAt,
        )
    }
}
