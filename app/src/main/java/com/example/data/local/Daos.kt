package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleDao {
    @Query("SELECT * FROM vehicles ORDER BY updatedAt DESC")
    fun observeAllVehicles(): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles WHERE registrationNumber = :regNo LIMIT 1")
    suspend fun findByRegistrationNumber(regNo: String): VehicleEntity?

    @Query("SELECT * FROM vehicles WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): VehicleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VehicleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<VehicleEntity>)

    @Update
    suspend fun update(entity: VehicleEntity)

    @Query("DELETE FROM vehicles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM vehicles ORDER BY updatedAt DESC")
    suspend fun getAllSnapshot(): List<VehicleEntity>

    @Query("DELETE FROM vehicles")
    suspend fun clearAll()
}

@Dao
interface VisitDao {
    @Query("SELECT * FROM vehicle_visits ORDER BY visitDate DESC, arrivalTime DESC, createdAt DESC")
    fun observeAllVisits(): Flow<List<VehicleVisitEntity>>

    @Query("SELECT * FROM vehicle_visits WHERE vehicleId = :vehicleId ORDER BY visitDate DESC, arrivalTime DESC, createdAt DESC")
    fun observeVisitsForVehicle(vehicleId: String): Flow<List<VehicleVisitEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VehicleVisitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<VehicleVisitEntity>)

    @Query("UPDATE vehicle_visits SET registrationNumber = :regNo, category = :category WHERE vehicleId = :vehicleId")
    suspend fun syncVehicleMeta(vehicleId: String, regNo: String, category: String)

    @Query("DELETE FROM vehicle_visits WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM vehicle_visits WHERE vehicleId = :vehicleId")
    suspend fun deleteByVehicleId(vehicleId: String)

    @Query("SELECT * FROM vehicle_visits ORDER BY visitDate DESC, arrivalTime DESC")
    suspend fun getAllSnapshot(): List<VehicleVisitEntity>

    @Query("DELETE FROM vehicle_visits")
    suspend fun clearAll()
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payment_records ORDER BY paymentDate DESC, paymentTime DESC, createdAt DESC")
    fun observeAllPayments(): Flow<List<PaymentRecordEntity>>

    @Query("SELECT * FROM payment_records WHERE vehicleId = :vehicleId ORDER BY paymentDate DESC, paymentTime DESC, createdAt DESC")
    fun observePaymentsForVehicle(vehicleId: String): Flow<List<PaymentRecordEntity>>

    @Query("SELECT * FROM payment_records WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): PaymentRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PaymentRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PaymentRecordEntity>)

    @Update
    suspend fun update(entity: PaymentRecordEntity)

    @Query("UPDATE payment_records SET registrationNumber = :regNo, category = :category WHERE vehicleId = :vehicleId")
    suspend fun syncVehicleMeta(vehicleId: String, regNo: String, category: String)

    @Query("DELETE FROM payment_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM payment_records WHERE vehicleId = :vehicleId")
    suspend fun deleteByVehicleId(vehicleId: String)

    @Query("SELECT * FROM payment_records ORDER BY paymentDate DESC, paymentTime DESC")
    suspend fun getAllSnapshot(): List<PaymentRecordEntity>

    @Query("DELETE FROM payment_records")
    suspend fun clearAll()
}
