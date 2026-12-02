package com.example.cargo.ui

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cargo.api.VehicleRecognitionService
import com.example.cargo.db.fb.FBCar
import com.example.cargo.db.fb.FBDatabase
import com.example.cargo.db.fb.FBDiscovery
import com.example.cargo.db.fb.FBUser
import com.example.cargo.db.fb.ReportAlreadyExistsException
import com.example.cargo.db.local.LocalDatabase
import com.example.cargo.model.AbandonedReport
import com.example.cargo.model.Capture
import com.example.cargo.model.Car
import com.example.cargo.model.MyRank
import com.example.cargo.model.RankingEntry
import com.example.cargo.model.RecognitionStatus
import com.example.cargo.model.User
import com.example.cargo.model.VehicleRecognition
import com.example.cargo.ui.nav.Route
import com.example.cargo.util.DeviceLocation
import com.example.cargo.util.REPORT_MIN_DISTANCE_M
import com.example.cargo.util.ReportCell
import com.example.cargo.util.Week
import com.example.cargo.util.sha256
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainViewModel(
    private val db: FBDatabase,
    private val service: VehicleRecognitionService,
    private val appContext: Context
) : ViewModel(),
    FBDatabase.Listener {

    private val _user = mutableStateOf<User?>(null)

    val user: User?
        get() = _user.value

    // Catálogo: vem do Firestore (catalogo_carros) em tempo real.
    private val _cars = mutableStateMapOf<String, Car>()

    val cars: List<Car> by derivedStateOf {
        _cars.values.toList().sortedWith(compareBy({ it.rarity.ordinal }, { it.name }))
    }

    private val _discoveredIds = mutableStateMapOf<String, Boolean>()

    val discoveredIds: Set<String> by derivedStateOf {
        _discoveredIds.keys.toSet()
    }

    val localCaptures = mutableStateListOf<Capture>()

    private var _page = mutableStateOf<Route>(Route.Capture)

    var page: Route
        get() = _page.value
        set(tmp) {
            _page.value = tmp
        }

    var abandonedReports by mutableStateOf<List<AbandonedReport>>(emptyList())
        private set
    var ranking by mutableStateOf<List<RankingEntry>>(emptyList())
        private set
    var weeklyRanking by mutableStateOf<List<RankingEntry>>(emptyList())
        private set
    var myRank by mutableStateOf<MyRank?>(null)
        private set
    var myWeeklyRank by mutableStateOf<MyRank?>(null)
        private set
    var unknownCaptureCount by mutableStateOf(0)
        private set

    var initialLoading by mutableStateOf(true)
        private set
    var rankingLoading by mutableStateOf(false)
        private set
    var mapLoading by mutableStateOf(false)
        private set

    var infoMessage by mutableStateOf<String?>(null)
        private set
    var cloudError by mutableStateOf<String?>(null)
        private set
    var rankingError by mutableStateOf<String?>(null)
        private set
    var mapError by mutableStateOf<String?>(null)
        private set

    private var localDb: LocalDatabase? = null
    private var sessionJob: Job? = null

    private val uid: String
        get() = user?.uid ?: error("Usuário ainda não carregado.")

    private val username: String
        get() = user?.username ?: "motorista"

    init {
        db.setListener(this)
    }

    override fun onCleared() {
        db.release()
        super.onCleared()
    }

    // ------------------------------------------------------------ FBDatabase.Listener

    override fun onUserLoaded(user: FBUser) {
        val loaded = user.toUser()
        _user.value = loaded
        val local = LocalDatabase(appContext, loaded.uid)
        localDb = local
        localCaptures.clear()
        localCaptures.addAll(local.load())
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch { startSession(loaded) }
    }

    override fun onUserUpdated(user: FBUser) {
        _user.value = user.toUser()
    }

    override fun onUserSignOut() {
        sessionJob?.cancel()
        _user.value = null
        localDb = null
        localCaptures.clear()
        _cars.clear()
        _discoveredIds.clear()
        abandonedReports = emptyList()
        ranking = emptyList()
        weeklyRanking = emptyList()
        myRank = null
        myWeeklyRank = null
        unknownCaptureCount = 0
    }

    override fun onCarAdded(car: FBCar) {
        if (car.active == false) return
        _cars[car.id!!] = car.toCar()
    }

    override fun onCarUpdated(car: FBCar) {
        if (car.active == false) {
            _cars.remove(car.id!!)
        } else {
            _cars[car.id!!] = car.toCar()
        }
    }

    override fun onCarRemoved(car: FBCar) {
        _cars.remove(car.id!!)
    }

    override fun onDiscoveryAdded(discovery: FBDiscovery) {
        discovery.carId?.let { _discoveredIds[it] = true }
    }

    override fun onError(message: String) {
        cloudError = message
    }

    private suspend fun startSession(user: User) {
        initialLoading = true
        cloudError = null
        unknownCaptureCount = localCaptures.count { it.carId == null }
        try {
            db.ensureRanking(user.uid)
            runCatching { db.processWeeklyBonus(user.uid, user.username) }.getOrNull()?.let { b ->
                infoMessage =
                    "Semana ${b.weekId}: você ficou em #${b.rank} no ranking semanal! +${b.bonus} pontos de bônus."
            }
            unknownCaptureCount = db.loadUnknownCount(user.uid)
            loadReports()
            loadRanking()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cloudError = e.localizedMessage ?: "Não foi possível sincronizar com o Firebase."
        } finally {
            initialLoading = false
        }
    }

    private suspend fun loadRanking() {
        rankingLoading = true
        rankingError = null
        try {
            ranking = db.loadRanking()
            weeklyRanking = db.loadWeeklyRanking(Week.id())
            // A posição própria é um extra: se falhar, o Top continua aparecendo.
            myRank = runCatching { db.loadMyRank(uid) }.getOrNull()
            myWeeklyRank = runCatching { db.loadMyWeeklyRank(uid, Week.id()) }.getOrNull()
        } catch (e: Exception) {
            rankingError = e.localizedMessage ?: "Não foi possível carregar o ranking."
        } finally {
            rankingLoading = false
        }
    }

    private suspend fun loadReports() {
        mapLoading = true
        mapError = null
        try {
            abandonedReports = db.loadAbandoned()
        } catch (e: Exception) {
            mapError = e.localizedMessage ?: "Não foi possível carregar os relatos."
        } finally {
            mapLoading = false
        }
    }

    fun refreshRanking() {
        viewModelScope.launch { loadRanking() }
    }

    fun refreshReports() {
        viewModelScope.launch { loadReports() }
    }

    suspend fun recognize(file: File, checkAbandonment: Boolean = false): VehicleRecognition =
        service.recognize(file, cars, checkAbandonment)

    suspend fun saveDiscovery(file: File, car: Car?, recognizedBrandId: String?, status: RecognitionStatus): Int {
        val local = localDb ?: error("Usuário ainda não carregado.")
        if (car != null && localCaptures.any { it.carId == car.id }) {
            file.delete()
            return 0
        }
        val now = System.currentTimeMillis()
        val captureId = "capture_${file.nameWithoutExtension}"
        val photoHash = sha256(file)
        val photoPath = local.importPhoto(file)
        val awarded = try {
            db.registerDiscovery(
                uid,
                username,
                car,
                status,
                now,
                brandId = recognizedBrandId ?: car?.brandId,
                captureId = captureId,
                photoHash = photoHash
            )
        } catch (error: Exception) {
            File(photoPath).delete()
            throw error
        }
        file.delete()

        val brandId = recognizedBrandId ?: car?.brandId
        localCaptures.add(
            0,
            Capture(
                id = now,
                description = car?.name
                    ?: brandId?.let { "$it — modelo não identificado" }
                    ?: "Veículo não identificado",
                photoPath = photoPath,
                points = awarded,
                capturedAt = now,
                carId = car?.id,
                brandId = brandId,
                identificationStatus = status,
                captureId = captureId
            )
        )
        local.save(localCaptures)
        unknownCaptureCount = runCatching { db.loadUnknownCount(uid) }.getOrDefault(unknownCaptureCount)
        loadRanking()
        return awarded
    }

    suspend fun reanalyze(capture: Capture): String {
        val local = localDb ?: error("Usuário ainda não carregado.")
        val file = File(capture.photoPath)
        if (!file.exists()) return "A foto deste registro não está mais neste aparelho."

        // Trava anti-troca: a foto precisa ser exatamente a que foi registrada na nuvem.
        val storedHash = capture.captureId?.let { db.loadCapturePhotoHash(uid, it) }
            ?: return "Este registro é antigo e não pode ser reanalisado. Fotografe o carro de novo."
        if (storedHash != sha256(file)) {
            return "A foto deste registro foi alterada e não pode ser reanalisada."
        }

        val result = service.recognize(file, cars)
        val car = result.carId?.let { id -> cars.firstOrNull { it.id == id } }
        if (result.status != RecognitionStatus.IDENTIFIED || car == null) {
            return if (result.status == RecognitionStatus.BAD_PHOTO) {
                "Esta foto não é boa para identificar o modelo. ${result.explanation}".trim()
            } else {
                "Ainda não foi possível identificar este veículo no catálogo."
            }
        }

        var alreadyHave = car.id in discoveredIds || localCaptures.any { it.carId == car.id }
        var awarded = 0
        if (!alreadyHave) {
            awarded = db.registerDiscovery(
                uid,
                username,
                car,
                RecognitionStatus.IDENTIFIED,
                capture.capturedAt,
                captureId = "reanalysis_${capture.id}",
                brandId = car.brandId,
                photoHash = storedHash
            )
            if (awarded == 0) alreadyHave = true
        }

        val index = localCaptures.indexOfFirst { it.id == capture.id }
        if (alreadyHave) {
            if (index >= 0) localCaptures.removeAt(index)
            local.save(localCaptures)
            file.delete()
            return "Identificado como ${car.name}, que você já tem: sem pontos. O registro desconhecido foi removido."
        }

        if (index >= 0) {
            localCaptures[index] = capture.copy(
                description = car.name,
                points = awarded,
                carId = car.id,
                brandId = car.brandId,
                identificationStatus = RecognitionStatus.IDENTIFIED
            )
            local.save(localCaptures)
        }
        loadRanking()
        return "Identificado como ${car.name}: +$awarded pontos!"
    }

    suspend fun submitAbandoned(file: File, description: String, car: Car?, recognizedBrandId: String?) {
        val location = DeviceLocation.getFreshLocation(appContext)
        val precision = if (DeviceLocation.hasFinePermission(appContext)) 3 else 2
        val lat = DeviceLocation.publicCoordinate(location.latitude, precision)
        val lon = DeviceLocation.publicCoordinate(location.longitude, precision)
        loadReports()
        if (abandonedReports.any { ReportCell.distanceMeters(lat, lon, it.latitude, it.longitude) < REPORT_MIN_DISTANCE_M }) {
            throw ReportAlreadyExistsException()
        }
        val locality = DeviceLocation.locality(appContext, lat, lon)
        db.sendAbandonedReport(
            uid, username, description, lat, lon, locality, file,
            brandId = recognizedBrandId ?: car?.brandId,
            carId = car?.id,
            carName = car?.name
        )
        file.delete()
        loadReports()
        loadRanking()
    }

    suspend fun submitModelSuggestion(file: File, brandName: String, modelName: String) {
        db.sendModelSuggestion(uid, username, brandName, modelName, file)
    }

    fun markResolved(reportId: String) {
        viewModelScope.launch {
            try {
                db.markAbandonedResolved(uid, reportId)
                loadReports()
            } catch (e: Exception) {
                mapError = e.localizedMessage ?: "Não foi possível atualizar o relato."
            }
        }
    }
}
