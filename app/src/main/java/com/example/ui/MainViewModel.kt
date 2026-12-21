package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.model.AppSettings
import com.example.data.model.BackupStats
import com.example.data.model.DashboardStats
import com.example.data.model.MonthlyTrendPoint
import com.example.data.model.PaymentRecord
import com.example.data.model.ReportSummary
import com.example.data.model.ThemeMode
import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleRecord
import com.example.data.model.VehicleSummary
import com.example.data.model.VehicleVisitRecord
import com.example.data.remote.FirestorePaymentRepository
import com.example.data.remote.FirestoreVehicleRepository
import com.example.data.repository.LocalRoomPaymentRepository
import com.example.data.repository.LocalRoomVehicleRepository
import com.example.data.repository.PaymentRepository
import com.example.data.repository.VehicleRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import com.example.data.service.ExportBackupService
import com.example.data.service.LocalFilePhotoStorageService
import com.example.data.service.MlKitPlateOcrService
import com.example.data.service.OcrPlateResult
import com.example.data.service.PhotoSaveResult
import com.example.data.service.PhotoStorageService
import com.example.data.service.PlateOcrService
import com.example.data.service.ReportCalculator
import com.example.data.util.FormatUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class PendingPaymentContext(
    val vehicle: VehicleRecord,
    val visitId: String?,
    val photoPath: String?,
    val date: String,
    val time: String,
)

data class VehicleRegistrationUiState(
    val isScanningOcr: Boolean = false,
    val isSaving: Boolean = false,
    val ocrResult: OcrPlateResult? = null,
    val savedPhotoPath: String? = null,
    val photoError: String? = null,
)

class MainViewModel(
    private val vehicleRepository: VehicleRepository,
    private val paymentRepository: PaymentRepository,
    private val localVehicleRepository: VehicleRepository,
    private val localPaymentRepository: PaymentRepository,
    private val settingsDataStore: SettingsDataStore,
    val photoStorageService: PhotoStorageService,
    private val plateOcrService: PlateOcrService,
    private val exportBackupService: ExportBackupService,
    val currentUserId: String,
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val _isMigratingLocal = MutableStateFlow(false)
    val isMigratingLocal: StateFlow<Boolean> = _isMigratingLocal.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val vehicles: StateFlow<List<VehicleRecord>> = vehicleRepository.allVehicles
        .catch { error ->
            handleStreamError("vehicles", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val visits: StateFlow<List<VehicleVisitRecord>> = vehicleRepository.allVisits
        .catch { error ->
            handleStreamError("visits", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val payments: StateFlow<List<PaymentRecord>> = paymentRepository.allPayments
        .catch { error ->
            handleStreamError("payments", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun clearSyncError() {
        _syncError.value = null
    }

    private fun handleStreamError(source: String, error: Throwable) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        Log.w("MainViewModel", "Error observing $source", root)
        _syncError.value = root.localizedMessage ?: "Unable to sync $source from cloud."
    }

    fun importLocalRoomRecordsToCloud() {
        if (_isMigratingLocal.value) return
        viewModelScope.launch {
            _isMigratingLocal.value = true
            try {
                val (localVehicles, localVisits) = localVehicleRepository.getSnapshot()
                val localPayments = localPaymentRepository.getSnapshot()
                if (localVehicles.isEmpty() && localVisits.isEmpty() && localPayments.isEmpty()) {
                    _toastMessage.tryEmit("No previous local records found on this device.")
                } else {
                    vehicleRepository.restoreSnapshot(localVehicles, localVisits)
                    paymentRepository.restoreSnapshot(localPayments)
                    _toastMessage.tryEmit(
                        "Synced ${localVehicles.size} vehicles & ${localPayments.size} payments to cloud."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastMessage.tryEmit("Cloud sync failed: ${e.localizedMessage}")
            } finally {
                _isMigratingLocal.value = false
            }
        }
    }

    val dashboardStats: StateFlow<DashboardStats> = combine(vehicles, visits, payments) { v, vi, p ->
        ReportCalculator.buildDashboardStats(v, vi, p)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ReportCalculator.buildDashboardStats(emptyList(), emptyList(), emptyList()),
    )

    val vehicleSummaries: StateFlow<List<VehicleSummary>> = combine(vehicles, visits, payments) { v, vi, p ->
        ReportCalculator.buildVehicleSummaries(v, vi, p)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _pendingPayment = MutableStateFlow<PendingPaymentContext?>(null)
    val pendingPayment: StateFlow<PendingPaymentContext?> = _pendingPayment.asStateFlow()

    private val _regState = MutableStateFlow(VehicleRegistrationUiState())
    val regState: StateFlow<VehicleRegistrationUiState> = _regState.asStateFlow()

    private var lastSubmitFingerprint: String? = null
    private var lastSubmitTimeMs: Long = 0L

    fun processPickedPhoto(uri: Uri, onResult: (String, OcrPlateResult) -> Unit) {
        viewModelScope.launch {
            _regState.value = _regState.value.copy(isScanningOcr = true, ocrResult = null, photoError = null)
            when (val result = photoStorageService.saveUniquePhotoFromUri(uri)) {
                is PhotoSaveResult.Duplicate -> {
                    _regState.value = _regState.value.copy(
                        isScanningOcr = false,
                        photoError = result.message,
                    )
                    _toastMessage.tryEmit("Duplicate photo blocked — please use a new photo.")
                }
                is PhotoSaveResult.Error -> {
                    _regState.value = _regState.value.copy(
                        isScanningOcr = false,
                        photoError = result.message,
                    )
                    _toastMessage.tryEmit(result.message)
                }
                is PhotoSaveResult.Success -> {
                    val previousDraft = _regState.value.savedPhotoPath
                    if (previousDraft != null && previousDraft != result.path && !isPhotoReferenced(previousDraft)) {
                        photoStorageService.deletePhotoIfExists(previousDraft)
                    }
                    val ocr = plateOcrService.recognizeFromFilePath(result.path)
                    _regState.value = _regState.value.copy(
                        isScanningOcr = false,
                        savedPhotoPath = result.path,
                        ocrResult = ocr,
                        photoError = null,
                    )
                    onResult(result.path, ocr)
                }
            }
        }
    }

    fun processCapturedPhoto(tempFile: File, onResult: (String, OcrPlateResult) -> Unit) {
        viewModelScope.launch {
            _regState.value = _regState.value.copy(isScanningOcr = true, ocrResult = null, photoError = null)
            when (val result = photoStorageService.saveUniquePhotoFromFile(tempFile)) {
                is PhotoSaveResult.Duplicate -> {
                    _regState.value = _regState.value.copy(
                        isScanningOcr = false,
                        photoError = result.message,
                    )
                    _toastMessage.tryEmit("Duplicate photo blocked — please take a new photo.")
                }
                is PhotoSaveResult.Error -> {
                    _regState.value = _regState.value.copy(
                        isScanningOcr = false,
                        photoError = result.message,
                    )
                    _toastMessage.tryEmit(result.message)
                }
                is PhotoSaveResult.Success -> {
                    val previousDraft = _regState.value.savedPhotoPath
                    if (previousDraft != null && previousDraft != result.path && !isPhotoReferenced(previousDraft)) {
                        photoStorageService.deletePhotoIfExists(previousDraft)
                    }
                    val ocr = plateOcrService.recognizeFromFilePath(result.path)
                    _regState.value = _regState.value.copy(
                        isScanningOcr = false,
                        savedPhotoPath = result.path,
                        ocrResult = ocr,
                        photoError = null,
                    )
                    onResult(result.path, ocr)
                }
            }
        }
    }

    fun rescanCurrentPhoto(photoPath: String, onResult: (OcrPlateResult) -> Unit) {
        viewModelScope.launch {
            _regState.value = _regState.value.copy(isScanningOcr = true)
            val ocr = plateOcrService.recognizeFromFilePath(photoPath)
            _regState.value = _regState.value.copy(isScanningOcr = false, ocrResult = ocr)
            onResult(ocr)
        }
    }

    fun clearPhotoError() {
        _regState.value = _regState.value.copy(photoError = null)
    }

    fun clearRegistrationDraft() {
        val draftPath = _regState.value.savedPhotoPath
        if (draftPath != null && !isPhotoReferenced(draftPath)) {
            photoStorageService.deletePhotoIfExists(draftPath)
        }
        _regState.value = VehicleRegistrationUiState()
    }

    private fun isPhotoReferenced(path: String): Boolean {
        return vehicles.value.any { it.photoPath == path } ||
            visits.value.any { it.photoPath == path } ||
            payments.value.any { it.photoPath == path }
    }

    fun clearPendingPayment() {
        _pendingPayment.value = null
    }

    fun selectVehicleForPayment(vehicle: VehicleRecord) {
        _pendingPayment.value = PendingPaymentContext(
            vehicle = vehicle,
            visitId = null,
            photoPath = vehicle.photoPath,
            date = FormatUtils.todayIso(),
            time = FormatUtils.nowTime(),
        )
    }

    fun registerVehicle(
        rawRegNo: String,
        category: VehicleCategory,
        photoPath: String?,
        visitDate: String,
        arrivalTime: String,
        notes: String,
        goToPayment: Boolean,
        onSaved: (VehicleRecord, Boolean) -> Unit,
    ) {
        val plate = FormatUtils.normalizePlate(rawRegNo)
        if (plate.isEmpty()) {
            _toastMessage.tryEmit("Vehicle registration number cannot be empty.")
            return
        }
        if (!FormatUtils.isValidIsoDate(visitDate)) {
            _toastMessage.tryEmit("Please select a valid arrival date.")
            return
        }
        if (!FormatUtils.isValidTime(arrivalTime)) {
            _toastMessage.tryEmit("Time must be in 24-hour HH:mm format.")
            return
        }
        if (isDuplicateSubmit("VEH|$plate|$category|$visitDate|$arrivalTime")) {
            _toastMessage.tryEmit("Duplicate submission prevented.")
            return
        }

        viewModelScope.launch {
            _regState.value = _regState.value.copy(isSaving = true)
            try {
                val (vehicle, visit) = vehicleRepository.registerVehicleVisit(
                    rawRegNo = plate,
                    category = category,
                    photoPath = photoPath,
                    visitDate = visitDate,
                    arrivalTime = arrivalTime,
                    notes = notes,
                )
                if (goToPayment) {
                    _pendingPayment.value = PendingPaymentContext(
                        vehicle = vehicle,
                        visitId = visit.id,
                        photoPath = visit.photoPath ?: vehicle.photoPath,
                        date = visitDate,
                        time = arrivalTime,
                    )
                }
                _regState.value = VehicleRegistrationUiState()
                _toastMessage.tryEmit("Vehicle $plate visit recorded.")
                onSaved(vehicle, goToPayment)
            } catch (e: Exception) {
                _regState.value = _regState.value.copy(isSaving = false)
                _toastMessage.tryEmit("Could not save vehicle: ${e.localizedMessage}")
            }
        }
    }

    fun savePayment(
        vehicle: VehicleRecord?,
        manualPlate: String,
        manualCategory: VehicleCategory,
        visitId: String?,
        parcelsText: String,
        cashText: String,
        paymentDate: String,
        paymentTime: String,
        notes: String,
        overridePhotoPath: String?,
        onSaved: () -> Unit,
    ) {
        val normalizedPlate = FormatUtils.normalizePlate(vehicle?.registrationNumber ?: manualPlate)
        if (normalizedPlate.isEmpty()) {
            _toastMessage.tryEmit("Please select or enter a vehicle registration number.")
            return
        }
        val parcels = parcelsText.trim().toIntOrNull()
        if (parcels == null || parcels < 0) {
            _toastMessage.tryEmit("Parcel quantity must be a whole number (0 or more).")
            return
        }
        val cash = cashText.trim().replace(",", "").toDoubleOrNull()
        if (cash == null || cash <= 0.0) {
            _toastMessage.tryEmit("Cash amount must be a valid positive number (LKR).")
            return
        }
        if (!FormatUtils.isValidIsoDate(paymentDate)) {
            _toastMessage.tryEmit("Please enter a valid date.")
            return
        }
        if (!FormatUtils.isValidTime(paymentTime)) {
            _toastMessage.tryEmit("Time must be in 24-hour HH:mm format.")
            return
        }
        if (isDuplicateSubmit("PAY|$normalizedPlate|$parcels|$cash|$paymentDate|$paymentTime")) {
            _toastMessage.tryEmit("Duplicate payment submission prevented.")
            return
        }

        viewModelScope.launch {
            try {
                val targetVehicle = vehicle
                    ?: vehicleRepository.findByRegistrationNumber(normalizedPlate)
                    ?: vehicleRepository.registerVehicleVisit(
                        rawRegNo = normalizedPlate,
                        category = manualCategory,
                        photoPath = overridePhotoPath,
                        visitDate = paymentDate,
                        arrivalTime = paymentTime,
                        notes = "Auto-created from payment entry",
                    ).first

                val resolvedVisitId = visitId ?: if (vehicle == null) null else null
                paymentRepository.addPaymentRecord(
                    vehicle = targetVehicle,
                    visitId = resolvedVisitId,
                    parcelsGiven = parcels,
                    cashPaidLkr = cash,
                    paymentDate = paymentDate,
                    paymentTime = paymentTime,
                    notes = notes,
                    overridePhotoPath = overridePhotoPath ?: targetVehicle.photoPath,
                )
                _pendingPayment.value = null
                _toastMessage.tryEmit("Saved: $normalizedPlate • $parcels parcels • ${FormatUtils.formatLkr(cash)}")
                onSaved()
            } catch (e: Exception) {
                _toastMessage.tryEmit("Error saving record: ${e.localizedMessage}")
            }
        }
    }

    fun updatePayment(record: PaymentRecord, onDone: () -> Unit = {}) {
        if (record.cashPaidLkr <= 0.0) {
            _toastMessage.tryEmit("Cash amount must be greater than zero.")
            return
        }
        if (record.parcelsGiven < 0) {
            _toastMessage.tryEmit("Parcel count cannot be negative.")
            return
        }
        viewModelScope.launch {
            paymentRepository.updatePaymentRecord(record)
            _toastMessage.tryEmit("Payment record updated.")
            onDone()
        }
    }

    fun deletePayment(paymentId: String) {
        viewModelScope.launch {
            paymentRepository.deletePaymentRecord(paymentId)
            _toastMessage.tryEmit("Payment record deleted.")
        }
    }

    fun updateVehicle(
        vehicleId: String,
        newPlate: String,
        newCategory: VehicleCategory,
        newNotes: String,
        onDone: () -> Unit = {},
    ) {
        val plate = FormatUtils.normalizePlate(newPlate)
        if (plate.isEmpty()) {
            _toastMessage.tryEmit("Registration number cannot be empty.")
            return
        }
        viewModelScope.launch {
            try {
                vehicleRepository.updateVehicle(vehicleId, plate, newCategory, null, newNotes)
                _toastMessage.tryEmit("Vehicle $plate updated.")
                onDone()
            } catch (e: Exception) {
                _toastMessage.tryEmit(e.localizedMessage ?: "Failed to update vehicle.")
            }
        }
    }

    fun deleteVehicleAndHistory(vehicleId: String) {
        viewModelScope.launch {
            val vehiclePhotos = buildSet {
                vehicles.value.filter { it.id == vehicleId }.mapNotNullTo(this) { it.photoPath }
                visits.value.filter { it.vehicleId == vehicleId }.mapNotNullTo(this) { it.photoPath }
                payments.value.filter { it.vehicleId == vehicleId }.mapNotNullTo(this) { it.photoPath }
            }
            vehicleRepository.deleteVehicleAndRecords(vehicleId)
            vehiclePhotos.forEach { photoStorageService.deletePhotoIfExists(it) }
            _toastMessage.tryEmit("Vehicle and related records deleted.")
        }
    }

    fun deleteVisit(visitId: String) {
        viewModelScope.launch {
            val visitPhoto = visits.value.firstOrNull { it.id == visitId }?.photoPath
            vehicleRepository.deleteVisit(visitId)
            if (visitPhoto != null &&
                vehicles.value.none { it.photoPath == visitPhoto } &&
                payments.value.none { it.photoPath == visitPhoto } &&
                visits.value.none { it.id != visitId && it.photoPath == visitPhoto }
            ) {
                photoStorageService.deletePhotoIfExists(visitPhoto)
            }
            _toastMessage.tryEmit("Arrival record deleted.")
        }
    }

    fun updateSettings(updated: AppSettings) {
        viewModelScope.launch {
            settingsDataStore.updateSettings(updated)
            _toastMessage.tryEmit("Settings saved.")
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsDataStore.updateThemeMode(mode)
        }
    }

    fun buildDailyReport(dateIso: String): ReportSummary =
        ReportCalculator.buildDailyReport(dateIso, visits.value, payments.value)

    fun buildRangeReport(startIso: String, endIso: String): ReportSummary =
        ReportCalculator.buildRangeReport(startIso, endIso, visits.value, payments.value)

    fun buildMonthlyReport(year: Int, monthZeroBased: Int): ReportSummary =
        ReportCalculator.buildMonthlyReport(year, monthZeroBased, visits.value, payments.value)

    fun buildYearlyComparison(year: Int): List<MonthlyTrendPoint> =
        ReportCalculator.buildYearlyComparison(year, visits.value, payments.value)

    fun buildYearlyReport(year: Int): ReportSummary =
        ReportCalculator.buildYearlyReport(year, visits.value, payments.value)

    fun exportReportPdf(report: ReportSummary) {
        viewModelScope.launch {
            try {
                val file = exportBackupService.generateReportPdf(report, settings.value)
                val savedAt = exportBackupService.saveFileToDownloads(file, "application/pdf")
                if (savedAt != null) {
                    _toastMessage.tryEmit("Saved to $savedAt")
                }
                exportBackupService.shareFile(file, "application/pdf", "${report.title} - ${report.periodLabel}")
            } catch (e: Exception) {
                _toastMessage.tryEmit("PDF export failed: ${e.localizedMessage}")
            }
        }
    }

    fun exportReportCsv(report: ReportSummary) {
        viewModelScope.launch {
            try {
                val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                val file = exportBackupService.generateExcelReport(report, settings.value)
                val savedAt = exportBackupService.saveFileToDownloads(file, mime)
                if (savedAt != null) {
                    _toastMessage.tryEmit("Excel saved: $savedAt")
                } else {
                    _toastMessage.tryEmit("Excel report ready: ${file.name}")
                }
                exportBackupService.shareFile(file, mime, "${report.title} (${report.periodLabel})")
            } catch (e: Exception) {
                _toastMessage.tryEmit("Excel export failed: ${e.localizedMessage}")
            }
        }
    }

    fun printReport(activityContext: Context, report: ReportSummary) {
        viewModelScope.launch {
            try {
                val file = exportBackupService.generateReportPdf(report, settings.value)
                exportBackupService.printPdfFile(activityContext, file, "${settings.value.shopName} - ${report.title}")
            } catch (e: Exception) {
                _toastMessage.tryEmit("Print failed: ${e.localizedMessage}")
            }
        }
    }

    fun suggestedBackupFileName(): String = exportBackupService.backupFileName()

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val (vSnap, viSnap) = vehicleRepository.getSnapshot()
                val pSnap = paymentRepository.getSnapshot()
                val json = exportBackupService.buildBackupJson(settings.value, vSnap, viSnap, pSnap)
                exportBackupService.writeUriText(uri, json)
                _toastMessage.tryEmit("Backup exported (${vSnap.size} vehicles, ${pSnap.size} payments).")
            } catch (e: Exception) {
                _toastMessage.tryEmit("Backup failed: ${e.localizedMessage}")
            }
        }
    }

    fun importBackupFromUri(uri: Uri, onComplete: (BackupStats) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val text = exportBackupService.readUriText(uri)
                val (vList, viList, pList) = exportBackupService.parseBackupJson(text)
                vehicleRepository.restoreSnapshot(vList, viList)
                paymentRepository.restoreSnapshot(pList)
                val stats = BackupStats(vList.size, viList.size, pList.size)
                _toastMessage.tryEmit("Restored ${stats.vehiclesImported} vehicles & ${stats.paymentsImported} payments.")
                onComplete(stats)
            } catch (e: Exception) {
                _toastMessage.tryEmit("Invalid backup file: ${e.localizedMessage}")
            }
        }
    }

    fun exportFullBackupCsv() {
        val report = ReportCalculator.buildRangeReport(
            startIso = "2000-01-01",
            endIso = "2099-12-31",
            visits = visits.value,
            payments = payments.value,
        ).copy(
            title = "Complete Business Ledger Export",
            periodLabel = "All Recorded Dates",
        )
        exportReportCsv(report)
    }

    private fun isDuplicateSubmit(fingerprint: String): Boolean {
        val now = System.currentTimeMillis()
        val isDup = fingerprint == lastSubmitFingerprint && (now - lastSubmitTimeMs) < 3_000L
        if (!isDup) {
            lastSubmitFingerprint = fingerprint
            lastSubmitTimeMs = now
        }
        return isDup
    }

    class Factory(
        private val context: Context,
        private val userId: String,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appContext = context.applicationContext
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(databaseId)
            val localDb = AppDatabase.getInstance(appContext)
            return MainViewModel(
                vehicleRepository = FirestoreVehicleRepository(firestore, userId),
                paymentRepository = FirestorePaymentRepository(firestore, userId),
                localVehicleRepository = LocalRoomVehicleRepository(localDb),
                localPaymentRepository = LocalRoomPaymentRepository(localDb),
                settingsDataStore = SettingsDataStore(appContext),
                photoStorageService = LocalFilePhotoStorageService(appContext),
                plateOcrService = MlKitPlateOcrService(),
                exportBackupService = ExportBackupService(appContext),
                currentUserId = userId,
            ) as T
        }
    }
}
