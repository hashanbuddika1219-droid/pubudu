package com.example.data.remote

import com.example.data.model.PaymentRecord
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleVisitRecord
import com.example.data.repository.PaymentRepository
import com.example.data.repository.VehicleRepository
import com.example.data.util.FormatUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreVehicleRepository(
    private val db: FirebaseFirestore,
    private val userId: String,
) : VehicleRepository {

    private val auth = Firebase.auth

    private fun vehiclesCol() = db.collection("users").document(userId).collection("vehicles")
    private fun visitsCol() = db.collection("users").document(userId).collection("visits")
    private fun paymentsCol() = db.collection("users").document(userId).collection("payments")

    private fun requireAuthorizedUid(): String {
        val current = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(current == userId) { "Signed-in account changed; refusing cross-user access." }
        return current
    }

    private fun sanitizeId(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isNotEmpty() && Regex("^[a-zA-Z0-9_\\-]+$").matches(trimmed) && trimmed.length <= 128) {
            trimmed
        } else {
            UUID.randomUUID().toString()
        }
    }

    override val allVehicles: Flow<List<VehicleRecord>> = vehiclesCol()
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(FsVehicle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toDomain() }
                .sortedByDescending { it.updatedAt }
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$userId/vehicles")
            }
            throw error
        }

    override val allVisits: Flow<List<VehicleVisitRecord>> = visitsCol()
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(FsVehicleVisit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toDomain() }
                .sortedByDescending { "${it.visitDate} ${it.arrivalTime} ${it.createdAt}" }
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$userId/visits")
            }
            throw error
        }

    override suspend fun findByRegistrationNumber(rawRegNo: String): VehicleRecord? {
        val normalized = FormatUtils.normalizePlate(rawRegNo)
        if (normalized.isEmpty()) return null
        return try {
            requireAuthorizedUid()
            val snap = vehiclesCol()
                .whereEqualTo("registrationNumber", normalized)
                .limit(1)
                .get()
                .await()
            snap.documents.firstOrNull()
                ?.toObject(FsVehicle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDomain()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$userId/vehicles")
            null
        }
    }

    override suspend fun registerVehicleVisit(
        rawRegNo: String,
        category: VehicleCategory,
        photoPath: String?,
        visitDate: String,
        arrivalTime: String,
        notes: String,
    ): Pair<VehicleRecord, VehicleVisitRecord> {
        val uid = requireAuthorizedUid()
        val normalized = FormatUtils.normalizePlate(rawRegNo).take(24)
        require(normalized.isNotEmpty()) { "Vehicle registration number cannot be empty." }
        val cleanNotes = notes.trim().take(500)
        val cleanPhoto = photoPath?.trim()?.takeIf { it.isNotEmpty() }?.take(600)

        val existing = findByRegistrationNumber(normalized)
        val vehicleId = existing?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val visitId = UUID.randomUUID().toString()
        val vehRef = vehiclesCol().document(vehicleId)
        val visitRef = visitsCol().document(visitId)

        val resolvedPhoto = cleanPhoto ?: existing?.photoPath

        return try {
            val batch = db.batch()
            if (existing != null) {
                val updates = mutableMapOf<String, Any>(
                    "registrationNumber" to normalized,
                    "category" to category.name,
                    "notes" to (if (cleanNotes.isNotBlank()) cleanNotes else existing.notes).take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (resolvedPhoto != null) updates["photoPath"] = resolvedPhoto
                batch.update(vehRef, updates)
            } else {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "registrationNumber" to normalized,
                    "category" to category.name,
                    "photoPath" to resolvedPhoto,
                    "firstVisitDate" to visitDate,
                    "firstArrivalTime" to arrivalTime,
                    "notes" to cleanNotes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                @Suppress("UNCHECKED_CAST")
                batch.set(vehRef, createPayload as Map<String, Any>)
            }

            val visitPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "vehicleId" to vehicleId,
                "registrationNumber" to normalized,
                "category" to category.name,
                "photoPath" to resolvedPhoto,
                "visitDate" to visitDate,
                "arrivalTime" to arrivalTime,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            @Suppress("UNCHECKED_CAST")
            batch.set(visitRef, visitPayload as Map<String, Any>)

            batch.commit().await()

            if (existing != null && existing.category != category) {
                syncDenormalizedMeta(vehicleId, normalized, category)
            }

            val nowMs = System.currentTimeMillis()
            val vehicleRecord = VehicleRecord(
                id = vehicleId,
                registrationNumber = normalized,
                category = category,
                photoPath = resolvedPhoto,
                firstVisitDate = existing?.firstVisitDate ?: visitDate,
                firstArrivalTime = existing?.firstArrivalTime ?: arrivalTime,
                notes = if (cleanNotes.isNotBlank()) cleanNotes else (existing?.notes ?: ""),
                createdAt = existing?.createdAt ?: nowMs,
                updatedAt = nowMs,
            )
            val visitRecord = VehicleVisitRecord(
                id = visitId,
                vehicleId = vehicleId,
                registrationNumber = normalized,
                category = category,
                photoPath = resolvedPhoto,
                visitDate = visitDate,
                arrivalTime = arrivalTime,
                notes = cleanNotes,
                createdAt = nowMs,
            )
            vehicleRecord to visitRecord
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/vehicles/$vehicleId")
            throw e
        }
    }

    override suspend fun updateVehicle(
        vehicleId: String,
        rawRegNo: String,
        category: VehicleCategory,
        photoPath: String?,
        notes: String,
    ) {
        val uid = requireAuthorizedUid()
        val normalized = FormatUtils.normalizePlate(rawRegNo).take(24)
        require(normalized.isNotEmpty()) { "Registration number cannot be empty." }
        val existingDup = findByRegistrationNumber(normalized)
        if (existingDup != null && existingDup.id != vehicleId) {
            throw IllegalArgumentException("Another vehicle with number $normalized already exists.")
        }
        val cleanNotes = notes.trim().take(500)
        val cleanPhoto = photoPath?.trim()?.takeIf { it.isNotEmpty() }?.take(600)
        val updates = mutableMapOf<String, Any>(
            "registrationNumber" to normalized,
            "category" to category.name,
            "notes" to cleanNotes,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (cleanPhoto != null) updates["photoPath"] = cleanPhoto

        try {
            vehiclesCol().document(vehicleId).update(updates).await()
            syncDenormalizedMeta(vehicleId, normalized, category)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/vehicles/$vehicleId")
            throw e
        }
    }

    private suspend fun syncDenormalizedMeta(vehicleId: String, normalized: String, category: VehicleCategory) {
        val batch = db.batch()
        val vSnap = visitsCol().whereEqualTo("vehicleId", vehicleId).get().await()
        vSnap.documents.forEach { doc ->
            batch.update(doc.reference, mapOf("registrationNumber" to normalized, "category" to category.name))
        }
        val pSnap = paymentsCol().whereEqualTo("vehicleId", vehicleId).get().await()
        pSnap.documents.forEach { doc ->
            batch.update(
                doc.reference,
                mapOf(
                    "registrationNumber" to normalized,
                    "category" to category.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        if (!vSnap.isEmpty || !pSnap.isEmpty) {
            batch.commit().await()
        }
    }

    override suspend fun deleteVehicleAndRecords(vehicleId: String) {
        val uid = requireAuthorizedUid()
        try {
            val batch = db.batch()
            visitsCol().whereEqualTo("vehicleId", vehicleId).get().await().documents.forEach {
                batch.delete(it.reference)
            }
            paymentsCol().whereEqualTo("vehicleId", vehicleId).get().await().documents.forEach {
                batch.delete(it.reference)
            }
            batch.delete(vehiclesCol().document(vehicleId))
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/vehicles/$vehicleId")
            throw e
        }
    }

    override suspend fun deleteVisit(visitId: String) {
        val uid = requireAuthorizedUid()
        try {
            visitsCol().document(visitId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/visits/$visitId")
            throw e
        }
    }

    override suspend fun getSnapshot(): Pair<List<VehicleRecord>, List<VehicleVisitRecord>> {
        val uid = requireAuthorizedUid()
        return try {
            val vList = vehiclesCol().get().await()
                .toObjects(FsVehicle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toDomain() }
                .sortedByDescending { it.updatedAt }
            val viList = visitsCol().get().await()
                .toObjects(FsVehicleVisit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toDomain() }
                .sortedByDescending { "${it.visitDate} ${it.arrivalTime}" }
            vList to viList
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$uid/vehicles")
            throw e
        }
    }

    override suspend fun restoreSnapshot(
        vehicles: List<VehicleRecord>,
        visits: List<VehicleVisitRecord>,
    ) {
        val uid = requireAuthorizedUid()
        try {
            vehicles.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { v ->
                    val docId = sanitizeId(v.id)
                    val payload = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "registrationNumber" to FormatUtils.normalizePlate(v.registrationNumber).take(24).ifEmpty { "UNKNOWN" },
                        "category" to v.category.name,
                        "photoPath" to v.photoPath?.takeIf { it.isNotBlank() }?.take(600),
                        "firstVisitDate" to (if (FormatUtils.isValidIsoDate(v.firstVisitDate)) v.firstVisitDate else FormatUtils.todayIso()),
                        "firstArrivalTime" to (if (FormatUtils.isValidTime(v.firstArrivalTime)) v.firstArrivalTime else "00:00"),
                        "notes" to v.notes.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                    @Suppress("UNCHECKED_CAST")
                    batch.set(vehiclesCol().document(docId), payload as Map<String, Any>)
                }
                batch.commit().await()
            }

            visits.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { v ->
                    val docId = sanitizeId(v.id)
                    val payload = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "vehicleId" to sanitizeId(v.vehicleId),
                        "registrationNumber" to FormatUtils.normalizePlate(v.registrationNumber).take(24).ifEmpty { "UNKNOWN" },
                        "category" to v.category.name,
                        "photoPath" to v.photoPath?.takeIf { it.isNotBlank() }?.take(600),
                        "visitDate" to (if (FormatUtils.isValidIsoDate(v.visitDate)) v.visitDate else FormatUtils.todayIso()),
                        "arrivalTime" to (if (FormatUtils.isValidTime(v.arrivalTime)) v.arrivalTime else "00:00"),
                        "notes" to v.notes.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                    @Suppress("UNCHECKED_CAST")
                    batch.set(visitsCol().document(docId), payload as Map<String, Any>)
                }
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/vehicles")
            throw e
        }
    }
}

class FirestorePaymentRepository(
    private val db: FirebaseFirestore,
    private val userId: String,
) : PaymentRepository {

    private val auth = Firebase.auth

    private fun paymentsCol() = db.collection("users").document(userId).collection("payments")

    private fun requireAuthorizedUid(): String {
        val current = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(current == userId) { "Signed-in account changed; refusing cross-user access." }
        return current
    }

    private fun sanitizeId(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isNotEmpty() && Regex("^[a-zA-Z0-9_\\-]+$").matches(trimmed) && trimmed.length <= 128) {
            trimmed
        } else {
            UUID.randomUUID().toString()
        }
    }

    override val allPayments: Flow<List<PaymentRecord>> = paymentsCol()
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(FsPaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toDomain() }
                .sortedByDescending { "${it.paymentDate} ${it.paymentTime} ${it.createdAt}" }
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$userId/payments")
            }
            throw error
        }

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
        val uid = requireAuthorizedUid()
        require(parcelsGiven in 0..100_000) { "Parcel count must be between 0 and 100,000." }
        require(cashPaidLkr > 0.0 && cashPaidLkr <= 100_000_000.0) { "Cash amount must be positive." }
        val paymentId = UUID.randomUUID().toString()
        val cleanPhoto = (overridePhotoPath ?: vehicle.photoPath)?.trim()?.takeIf { it.isNotEmpty() }?.take(600)
        val cleanNotes = notes.trim().take(500)
        val cleanVisitId = visitId?.trim()?.takeIf { it.isNotEmpty() && Regex("^[a-zA-Z0-9_\\-]+$").matches(it) }
        val regNo = FormatUtils.normalizePlate(vehicle.registrationNumber).take(24)

        val payload = mutableMapOf<String, Any?>(
            "userId" to uid,
            "vehicleId" to sanitizeId(vehicle.id),
            "visitId" to cleanVisitId,
            "registrationNumber" to regNo,
            "category" to vehicle.category.name,
            "photoPath" to cleanPhoto,
            "parcelsGiven" to parcelsGiven.toLong(),
            "cashPaidLkr" to cashPaidLkr,
            "paymentDate" to paymentDate,
            "paymentTime" to paymentTime,
            "notes" to cleanNotes,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

        return try {
            @Suppress("UNCHECKED_CAST")
            paymentsCol().document(paymentId).set(payload as Map<String, Any>).await()
            val nowMs = System.currentTimeMillis()
            PaymentRecord(
                id = paymentId,
                vehicleId = vehicle.id,
                visitId = cleanVisitId,
                registrationNumber = regNo,
                category = vehicle.category,
                photoPath = cleanPhoto,
                parcelsGiven = parcelsGiven,
                cashPaidLkr = cashPaidLkr,
                paymentDate = paymentDate,
                paymentTime = paymentTime,
                notes = cleanNotes,
                createdAt = nowMs,
                updatedAt = nowMs,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/payments/$paymentId")
            throw e
        }
    }

    override suspend fun updatePaymentRecord(record: PaymentRecord) {
        val uid = requireAuthorizedUid()
        require(record.parcelsGiven in 0..100_000) { "Parcel count must be between 0 and 100,000." }
        require(record.cashPaidLkr > 0.0 && record.cashPaidLkr <= 100_000_000.0) { "Cash amount must be positive." }
        val updates = mapOf(
            "registrationNumber" to FormatUtils.normalizePlate(record.registrationNumber).take(24),
            "category" to record.category.name,
            "parcelsGiven" to record.parcelsGiven.toLong(),
            "cashPaidLkr" to record.cashPaidLkr,
            "paymentDate" to record.paymentDate,
            "paymentTime" to record.paymentTime,
            "notes" to record.notes.trim().take(500),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        try {
            paymentsCol().document(record.id).update(updates).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/payments/${record.id}")
            throw e
        }
    }

    override suspend fun deletePaymentRecord(paymentId: String) {
        val uid = requireAuthorizedUid()
        try {
            paymentsCol().document(paymentId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/payments/$paymentId")
            throw e
        }
    }

    override suspend fun getSnapshot(): List<PaymentRecord> {
        val uid = requireAuthorizedUid()
        return try {
            paymentsCol().get().await()
                .toObjects(FsPaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toDomain() }
                .sortedByDescending { "${it.paymentDate} ${it.paymentTime}" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$uid/payments")
            throw e
        }
    }

    override suspend fun restoreSnapshot(payments: List<PaymentRecord>) {
        val uid = requireAuthorizedUid()
        try {
            payments.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { p ->
                    val docId = sanitizeId(p.id)
                    val safeCash = if (p.cashPaidLkr > 0.0) p.cashPaidLkr else 1.0
                    val safeParcels = p.parcelsGiven.coerceIn(0, 100_000).toLong()
                    val cleanVisitId = p.visitId?.trim()?.takeIf { it.isNotEmpty() && Regex("^[a-zA-Z0-9_\\-]+$").matches(it) }
                    val payload = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "vehicleId" to sanitizeId(p.vehicleId),
                        "visitId" to cleanVisitId,
                        "registrationNumber" to FormatUtils.normalizePlate(p.registrationNumber).take(24).ifEmpty { "UNKNOWN" },
                        "category" to p.category.name,
                        "photoPath" to p.photoPath?.takeIf { it.isNotBlank() }?.take(600),
                        "parcelsGiven" to safeParcels,
                        "cashPaidLkr" to safeCash,
                        "paymentDate" to (if (FormatUtils.isValidIsoDate(p.paymentDate)) p.paymentDate else FormatUtils.todayIso()),
                        "paymentTime" to (if (FormatUtils.isValidTime(p.paymentTime)) p.paymentTime else "00:00"),
                        "notes" to p.notes.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                    @Suppress("UNCHECKED_CAST")
                    batch.set(paymentsCol().document(docId), payload as Map<String, Any>)
                }
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/payments")
            throw e
        }
    }
}
