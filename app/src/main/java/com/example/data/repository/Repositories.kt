package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.PaymentRecordEntity
import com.example.data.local.VehicleEntity
import com.example.data.local.VehicleVisitEntity
import com.example.data.model.PaymentRecord
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleVisitRecord
import com.example.data.util.FormatUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Repository contracts kept completely decoupled from Room/UI so a future
 * Firebase Firestore + Firebase Storage implementation can drop right in.
 */
interface VehicleRepository {
    val allVehicles: Flow<List<VehicleRecord>>
    val allVisits: Flow<List<VehicleVisitRecord>>

    suspend fun findByRegistrationNumber(rawRegNo: String): VehicleRecord?
    suspend fun registerVehicleVisit(
        rawRegNo: String,
        category: VehicleCategory,
        photoPath: String?,
        visitDate: String,
        arrivalTime: String,
        notes: String,
    ): Pair<VehicleRecord, VehicleVisitRecord>

    suspend fun updateVehicle(
        vehicleId: String,
        rawRegNo: String,
        category: VehicleCategory,
        photoPath: String?,
        notes: String,
    )

    suspend fun deleteVehicleAndRecords(vehicleId: String)
    suspend fun deleteVisit(visitId: String)
    suspend fun getSnapshot(): Pair<List<VehicleRecord>, List<VehicleVisitRecord>>
    suspend fun restoreSnapshot(vehicles: List<VehicleRecord>, visits: List<VehicleVisitRecord>)
}

interface PaymentRepository {
    val allPayments: Flow<List<PaymentRecord>>

    suspend fun addPaymentRecord(
        vehicle: VehicleRecord,
        visitId: String?,
        parcelsGiven: Int,
        cashPaidLkr: Double,
        paymentDate: String,
        paymentTime: String,
        notes: String,
        overridePhotoPath: String? = null,
    ): PaymentRecord

    suspend fun updatePaymentRecord(record: PaymentRecord)
    suspend fun deletePaymentRecord(paymentId: String)
    suspend fun getSnapshot(): List<PaymentRecord>
    suspend fun restoreSnapshot(payments: List<PaymentRecord>)
}

class LocalRoomVehicleRepository(
    private val database: AppDatabase,
) : VehicleRepository {
    private val vehicleDao = database.vehicleDao()
    private val visitDao = database.visitDao()
    private val paymentDao = database.paymentDao()

    override val allVehicles: Flow<List<VehicleRecord>> =
        vehicleDao.observeAllVehicles().map { list -> list.map { it.toDomain() } }

    override val allVisits: Flow<List<VehicleVisitRecord>> =
        visitDao.observeAllVisits().map { list -> list.map { it.toDomain() } }

    override suspend fun findByRegistrationNumber(rawRegNo: String): VehicleRecord? {
        val normalized = FormatUtils.normalizePlate(rawRegNo)
        if (normalized.isEmpty()) return null
        return vehicleDao.findByRegistrationNumber(normalized)?.toDomain()
    }

    override suspend fun registerVehicleVisit(
        rawRegNo: String,
        category: VehicleCategory,
        photoPath: String?,
        visitDate: String,
        arrivalTime: String,
        notes: String,
    ): Pair<VehicleRecord, VehicleVisitRecord> {
        val normalized = FormatUtils.normalizePlate(rawRegNo)
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val existing = vehicleDao.findByRegistrationNumber(normalized)
            val vehicleEntity = if (existing != null) {
                existing.copy(
                    category = category.name,
                    photoPath = photoPath ?: existing.photoPath,
                    notes = if (notes.isNotBlank()) notes.trim() else existing.notes,
                    updatedAt = now,
                ).also { vehicleDao.upsert(it) }
            } else {
                VehicleEntity(
                    id = UUID.randomUUID().toString(),
                    registrationNumber = normalized,
                    category = category.name,
                    photoPath = photoPath,
                    firstVisitDate = visitDate,
                    firstArrivalTime = arrivalTime,
                    notes = notes.trim(),
                    createdAt = now,
                    updatedAt = now,
                ).also { vehicleDao.upsert(it) }
            }

            // Always append a brand new visit record; never overwrite prior visits.
            val visitEntity = VehicleVisitEntity(
                id = UUID.randomUUID().toString(),
                vehicleId = vehicleEntity.id,
                registrationNumber = normalized,
                category = category.name,
                photoPath = photoPath ?: vehicleEntity.photoPath,
                visitDate = visitDate,
                arrivalTime = arrivalTime,
                notes = notes.trim(),
                createdAt = now,
            )
            visitDao.upsert(visitEntity)

            if (existing != null && existing.category != category.name) {
                visitDao.syncVehicleMeta(vehicleEntity.id, normalized, category.name)
                paymentDao.syncVehicleMeta(vehicleEntity.id, normalized, category.name)
            }

            vehicleEntity.toDomain() to visitEntity.toDomain()
        }
    }

    override suspend fun updateVehicle(
        vehicleId: String,
        rawRegNo: String,
        category: VehicleCategory,
        photoPath: String?,
        notes: String,
    ) {
        val normalized = FormatUtils.normalizePlate(rawRegNo)
        database.withTransaction {
            val existing = vehicleDao.findById(vehicleId) ?: return@withTransaction
            val duplicate = vehicleDao.findByRegistrationNumber(normalized)
            if (duplicate != null && duplicate.id != vehicleId) {
                throw IllegalArgumentException("Another vehicle with number $normalized already exists.")
            }
            val updated = existing.copy(
                registrationNumber = normalized,
                category = category.name,
                photoPath = photoPath ?: existing.photoPath,
                notes = notes.trim(),
                updatedAt = System.currentTimeMillis(),
            )
            vehicleDao.update(updated)
            visitDao.syncVehicleMeta(vehicleId, normalized, category.name)
            paymentDao.syncVehicleMeta(vehicleId, normalized, category.name)
        }
    }

    override suspend fun deleteVehicleAndRecords(vehicleId: String) {
        database.withTransaction {
            paymentDao.deleteByVehicleId(vehicleId)
            visitDao.deleteByVehicleId(vehicleId)
            vehicleDao.deleteById(vehicleId)
        }
    }

    override suspend fun deleteVisit(visitId: String) {
        visitDao.deleteById(visitId)
    }

    override suspend fun getSnapshot(): Pair<List<VehicleRecord>, List<VehicleVisitRecord>> {
        return vehicleDao.getAllSnapshot().map { it.toDomain() } to
            visitDao.getAllSnapshot().map { it.toDomain() }
    }

    override suspend fun restoreSnapshot(
        vehicles: List<VehicleRecord>,
        visits: List<VehicleVisitRecord>,
    ) {
        database.withTransaction {
            vehicleDao.upsertAll(vehicles.map { VehicleEntity.fromDomain(it) })
            visitDao.upsertAll(visits.map { VehicleVisitEntity.fromDomain(it) })
        }
    }
}

class LocalRoomPaymentRepository(
    private val database: AppDatabase,
) : PaymentRepository {
    private val paymentDao = database.paymentDao()
    private val vehicleDao = database.vehicleDao()

    override val allPayments: Flow<List<PaymentRecord>> =
        paymentDao.observeAllPayments().map { list -> list.map { it.toDomain() } }

    override suspend fun addPaymentRecord(
        vehicle: VehicleRecord,
        visitId: String?,
        parcelsGiven: Int,
        cashPaidLkr: Double,
        paymentDate: String,
        paymentTime: String,
        notes: String,
        overridePhotoPath: String?,
    ): PaymentRecord {
        val now = System.currentTimeMillis()
        val entity = PaymentRecordEntity(
            id = UUID.randomUUID().toString(),
            vehicleId = vehicle.id,
            visitId = visitId,
            registrationNumber = vehicle.registrationNumber,
            category = vehicle.category.name,
            photoPath = overridePhotoPath ?: vehicle.photoPath,
            parcelsGiven = parcelsGiven,
            cashPaidLkr = cashPaidLkr,
            paymentDate = paymentDate,
            paymentTime = paymentTime,
            notes = notes.trim(),
            createdAt = now,
            updatedAt = now,
        )
        database.withTransaction {
            paymentDao.upsert(entity)
            vehicleDao.findById(vehicle.id)?.let { existing ->
                vehicleDao.update(existing.copy(updatedAt = now))
            }
        }
        return entity.toDomain()
    }

    override suspend fun updatePaymentRecord(record: PaymentRecord) {
        val updated = record.copy(updatedAt = System.currentTimeMillis())
        paymentDao.update(PaymentRecordEntity.fromDomain(updated))
    }

    override suspend fun deletePaymentRecord(paymentId: String) {
        paymentDao.deleteById(paymentId)
    }

    override suspend fun getSnapshot(): List<PaymentRecord> {
        return paymentDao.getAllSnapshot().map { it.toDomain() }
    }

    override suspend fun restoreSnapshot(payments: List<PaymentRecord>) {
        paymentDao.upsertAll(payments.map { PaymentRecordEntity.fromDomain(it) })
    }
}
