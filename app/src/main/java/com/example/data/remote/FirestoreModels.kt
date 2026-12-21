package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.model.PaymentRecord
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleVisitRecord
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FsVehicle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val registrationNumber: String = "",
    val category: String = VehicleCategory.OTHER.name,
    val photoPath: String? = null,
    val firstVisitDate: String = "",
    val firstArrivalTime: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): VehicleRecord = VehicleRecord(
        id = id,
        registrationNumber = registrationNumber,
        category = VehicleCategory.fromName(category),
        photoPath = photoPath?.takeIf { it.isNotBlank() },
        firstVisitDate = firstVisitDate,
        firstArrivalTime = firstArrivalTime,
        notes = notes,
        createdAt = createdAt?.toDate()?.time ?: 0L,
        updatedAt = updatedAt?.toDate()?.time ?: createdAt?.toDate()?.time ?: 0L,
    )
}

@Keep
@IgnoreExtraProperties
data class FsVehicleVisit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val registrationNumber: String = "",
    val category: String = VehicleCategory.OTHER.name,
    val photoPath: String? = null,
    val visitDate: String = "",
    val arrivalTime: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toDomain(): VehicleVisitRecord = VehicleVisitRecord(
        id = id,
        vehicleId = vehicleId,
        registrationNumber = registrationNumber,
        category = VehicleCategory.fromName(category),
        photoPath = photoPath?.takeIf { it.isNotBlank() },
        visitDate = visitDate,
        arrivalTime = arrivalTime,
        notes = notes,
        createdAt = createdAt?.toDate()?.time ?: 0L,
    )
}

@Keep
@IgnoreExtraProperties
data class FsPaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val visitId: String? = null,
    val registrationNumber: String = "",
    val category: String = VehicleCategory.OTHER.name,
    val photoPath: String? = null,
    val parcelsGiven: Long = 0L,
    val cashPaidLkr: Double = 0.0,
    val paymentDate: String = "",
    val paymentTime: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): PaymentRecord = PaymentRecord(
        id = id,
        vehicleId = vehicleId,
        visitId = visitId?.takeIf { it.isNotBlank() },
        registrationNumber = registrationNumber,
        category = VehicleCategory.fromName(category),
        photoPath = photoPath?.takeIf { it.isNotBlank() },
        parcelsGiven = parcelsGiven.toInt().coerceAtLeast(0),
        cashPaidLkr = cashPaidLkr,
        paymentDate = paymentDate,
        paymentTime = paymentTime,
        notes = notes,
        createdAt = createdAt?.toDate()?.time ?: 0L,
        updatedAt = updatedAt?.toDate()?.time ?: createdAt?.toDate()?.time ?: 0L,
    )
}
