package com.example.cargo.db.fb

import android.graphics.Bitmap
import android.util.Base64
import com.example.cargo.model.AbandonedReport
import com.example.cargo.model.Car
import com.example.cargo.model.POINTS_ABANDONED
import com.example.cargo.model.POINTS_NEW_MODEL
import com.example.cargo.model.MyRank
import com.example.cargo.model.RANKING_LIMIT
import com.example.cargo.model.RankingEntry
import com.example.cargo.model.RecognitionStatus
import com.example.cargo.model.ReportStatus
import com.example.cargo.model.WEEKLY_BONUS
import com.example.cargo.model.WeeklyBonus
import com.example.cargo.util.REPORT_COOLDOWN_MS
import com.example.cargo.util.ReportCell
import com.example.cargo.util.Week
import com.example.cargo.util.decodePreview
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.firestore
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.tasks.await

class FBDatabase {

    interface Listener {
        fun onUserLoaded(user: FBUser)
        fun onUserUpdated(user: FBUser)
        fun onUserSignOut()
        fun onCarAdded(car: FBCar)
        fun onCarUpdated(car: FBCar)
        fun onCarRemoved(car: FBCar)
        fun onDiscoveryAdded(discovery: FBDiscovery)
        fun onError(message: String)
    }

    companion object {
        @Volatile
        var registrationInProgress = false
    }

    private val auth = Firebase.auth
    private val db = Firebase.firestore
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var userReg: ListenerRegistration? = null
    private var carsReg: ListenerRegistration? = null
    private var discoveriesReg: ListenerRegistration? = null
    private var userLoaded = false
    private var listener: Listener? = null

    fun setListener(listener: Listener) {
        this.listener = listener
        if (authListener != null) return

        authListener = FirebaseAuth.AuthStateListener { auth ->
            removeSnapshots()
            val current = auth.currentUser
            if (current == null) {
                this.listener?.onUserSignOut()
                return@AuthStateListener
            }
            val refCurrUser = db.collection("users").document(current.uid)

            userReg = refCurrUser.addSnapshotListener { snapshot, ex ->
                if (ex != null) {
                    this.listener?.onError(readableError(ex))
                    return@addSnapshotListener
                }
                val fbUser = snapshot?.toObject(FBUser::class.java) ?: FBUser()
                if (fbUser.uid == null) fbUser.uid = current.uid
                if (fbUser.email == null) fbUser.email = current.email
                if (!userLoaded) {
                    userLoaded = true
                    this.listener?.onUserLoaded(fbUser)
                } else {
                    this.listener?.onUserUpdated(fbUser)
                }
            }

            carsReg = db.collection("catalogo_carros")
                .addSnapshotListener { snapshots, ex ->
                    if (ex != null) {
                        this.listener?.onError(readableError(ex))
                        return@addSnapshotListener
                    }
                    snapshots?.documentChanges?.forEach { change ->
                        val fbCar = runCatching { change.document.toObject(FBCar::class.java) }
                            .getOrNull() ?: return@forEach
                        fbCar.id = change.document.id
                        if (change.type == DocumentChange.Type.ADDED) {
                            this.listener?.onCarAdded(fbCar)
                        } else if (change.type == DocumentChange.Type.MODIFIED) {
                            this.listener?.onCarUpdated(fbCar)
                        } else if (change.type == DocumentChange.Type.REMOVED) {
                            this.listener?.onCarRemoved(fbCar)
                        }
                    }
                }

            discoveriesReg = refCurrUser.collection("discoveries")
                .addSnapshotListener { snapshots, ex ->
                    if (ex != null) return@addSnapshotListener
                    snapshots?.documentChanges?.forEach { change ->
                        if (change.type == DocumentChange.Type.ADDED) {
                            val fbDiscovery = change.document.toObject(FBDiscovery::class.java)
                            this.listener?.onDiscoveryAdded(fbDiscovery)
                        }
                    }
                }
        }
        auth.addAuthStateListener(authListener!!)
    }
    fun release() {
        removeSnapshots()
        authListener?.let { auth.removeAuthStateListener(it) }
        authListener = null
        listener = null
    }

    private fun removeSnapshots() {
        userReg?.remove()
        carsReg?.remove()
        discoveriesReg?.remove()
        userReg = null
        carsReg = null
        discoveriesReg = null
        userLoaded = false
    }

    fun register(name: String, username: String, email: String, password: String, onResult: (String?) -> Unit) {
        val cleanName = name.trim()
        val cleanUsername = username.trim()
        val normalized = cleanUsername.lowercase(Locale.ROOT)
        val cleanEmail = email.trim()

        if (cleanName.length !in 2..50) {
            onResult("O nome deve ter entre 2 e 50 caracteres.")
            return
        }
        if (!normalized.matches(Regex("^[a-z0-9._]{3,20}$"))) {
            onResult("Use de 3 a 20 caracteres no usuário: letras, números, ponto ou underline.")
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            onResult("Informe um e-mail válido.")
            return
        }
        if (password.length < 6) {
            onResult("A senha precisa ter pelo menos 6 caracteres.")
            return
        }

        registrationInProgress = true
        auth.createUserWithEmailAndPassword(cleanEmail, password)
            .addOnFailureListener { e ->
                registrationInProgress = false
                onResult(readableError(e))
            }
            .addOnSuccessListener { result ->
                val firebaseUser = result.user!!
                val uid = firebaseUser.uid
                val now = System.currentTimeMillis()
                val userRef = db.collection("users").document(uid)
                val usernameRef = db.collection("usernames").document(normalized)
                val profile = hashMapOf<String, Any?>(
                    "uid" to uid,
                    "displayName" to cleanName,
                    "username" to cleanUsername,
                    "email" to cleanEmail,
                    "photoUrl" to null,
                    "pointsTotal" to 0,
                    "createdAt" to now,
                    "updatedAt" to now
                )
                db.runTransaction { tx ->
                    if (tx.get(usernameRef).exists()) throw UsernameAlreadyTakenException()
                    tx.set(usernameRef, mapOf("uid" to uid))
                    tx.set(userRef, profile)
                    true
                }.addOnSuccessListener {
                    registrationInProgress = false
                    onResult(null)
                }.addOnFailureListener { e ->
                    firebaseUser.delete().addOnCompleteListener {
                        auth.signOut()
                        registrationInProgress = false
                        onResult(readableError(e))
                    }
                }
            }
    }

    suspend fun loadUnknownCount(uid: String): Int {
        val snapshot = db.collection("users").document(uid).collection("captures")
            .whereEqualTo("recordType", "CAR")
            .get().await()
        return snapshot.documents.count { it.getString("carId") == null }
    }

    suspend fun loadCapturePhotoHash(uid: String, captureId: String): String? =
        db.collection("users").document(uid).collection("captures").document(captureId)
            .get().await().getString("photoHash")

    suspend fun ensureRanking(uid: String) {
        val user = db.collection("users").document(uid).get().await()
        val username = user.getString("username") ?: user.getString("displayName") ?: "motorista"
        val points = (user.getLong("pointsTotal") ?: 0L).toInt()
        db.collection("ranking_publico").document(uid).set(
            mapOf(
                "uid" to uid,
                "username" to username,
                "pointsTotal" to points,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun loadRanking(limit: Long = RANKING_LIMIT): List<RankingEntry> {
        val snapshot = db.collection("ranking_publico")
            .orderBy("pointsTotal", Query.Direction.DESCENDING)
            .limit(limit)
            .get().await()
        return snapshot.documents.mapNotNull { d ->
            val uid = d.getString("uid") ?: d.id
            val username = d.getString("username") ?: return@mapNotNull null
            RankingEntry(uid, username, (d.getLong("pointsTotal") ?: 0L).toInt())
        }
    }

    suspend fun loadWeeklyRanking(weekId: String = Week.id(), limit: Long = RANKING_LIMIT): List<RankingEntry> {
        val snapshot = db.collection("ranking_semanal").document(weekId).collection("entries")
            .orderBy("weekPoints", Query.Direction.DESCENDING)
            .limit(limit)
            .get().await()
        return snapshot.documents.mapNotNull { d ->
            val username = d.getString("username") ?: return@mapNotNull null
            RankingEntry(d.getString("uid") ?: d.id, username, (d.getLong("weekPoints") ?: 0L).toInt())
        }
    }

    suspend fun loadMyRank(uid: String): MyRank? {
        val me = db.collection("ranking_publico").document(uid).get().await()
        val points = me.getLong("pointsTotal")?.toInt() ?: return null
        val ahead = db.collection("ranking_publico")
            .whereGreaterThan("pointsTotal", points)
            .count().get(AggregateSource.SERVER).await().count
        return MyRank(ahead.toInt() + 1, points)
    }

    suspend fun loadMyWeeklyRank(uid: String, weekId: String = Week.id()): MyRank? {
        val entries = db.collection("ranking_semanal").document(weekId).collection("entries")
        val points = entries.document(uid).get().await().getLong("weekPoints")?.toInt() ?: return null
        val ahead = entries.whereGreaterThan("weekPoints", points)
            .count().get(AggregateSource.SERVER).await().count
        return MyRank(ahead.toInt() + 1, points)
    }

    // Sem Cloud Functions, os pontos são calculados aqui (não é antifraude).
    suspend fun registerDiscovery(
        uid: String,
        username: String,
        car: Car?,
        status: RecognitionStatus,
        capturedAt: Long,
        captureId: String = UUID.randomUUID().toString(),
        brandId: String? = car?.brandId,
        photoHash: String
    ): Int {
        val userRef = db.collection("users").document(uid)
        val discoveryRef = car?.let { userRef.collection("discoveries").document(it.id) }
        val captureRef = userRef.collection("captures").document(captureId)
        val rankingRef = db.collection("ranking_publico").document(uid)

        return db.runTransaction { tx ->
            if (tx.get(captureRef).exists()) return@runTransaction 0
            val discovery = discoveryRef?.let { tx.get(it) }
            val user = tx.get(userRef)
            if (car != null && discovery?.exists() == true) return@runTransaction 0
            val awarded = if (car == null) 0 else car.points + POINTS_NEW_MODEL

            if (car != null && discoveryRef != null) {
                tx.set(
                    discoveryRef,
                    mapOf(
                        "carId" to car.id,
                        "brandId" to car.brandId,
                        "identificationStatus" to status.name,
                        "firstCapturedAt" to capturedAt
                    )
                )
            }
            tx.set(
                captureRef,
                mapOf(
                    "recordType" to "CAR",
                    "carId" to car?.id,
                    "brandId" to (car?.brandId ?: brandId),
                    "identificationStatus" to status.name,
                    "capturedAt" to capturedAt,
                    "pointsAwarded" to awarded,
                    "photoLocalOnly" to true,
                    // Impressão digital da foto: o Reanalisar só aceita o arquivo original.
                    "photoHash" to photoHash
                )
            )
            if (awarded > 0) applyPoints(tx, userRef, rankingRef, uid, username, user, awarded)
            awarded
        }.await()
    }

    suspend fun sendAbandonedReport(
        uid: String,
        username: String,
        description: String,
        latitude: Double,
        longitude: Double,
        locality: String,
        photoFile: File,
        brandId: String? = null,
        carId: String? = null,
        carName: String? = null
    ): String {
        val thumbnail = createThumbnailBase64(photoFile)
        val now = System.currentTimeMillis()
        val reportId = ReportCell.key(latitude, longitude, now)
        val userRef = db.collection("users").document(uid)
        val reportRef = db.collection("abandonados").document(reportId)
        val rankingRef = db.collection("ranking_publico").document(uid)

        db.runTransaction { tx ->
            val existing = tx.get(reportRef)
            val user = tx.get(userRef)
            if (existing.exists()) throw ReportAlreadyExistsException()
            val sinceLast = now - (user.getLong("lastReportAt") ?: 0L)
            if (sinceLast < REPORT_COOLDOWN_MS) {
                throw ReportCooldownException(((REPORT_COOLDOWN_MS - sinceLast) / 60000L + 1).toInt())
            }
            tx.set(
                reportRef,
                mapOf(
                    "userId" to uid,
                    "username" to username,
                    "brandId" to brandId,
                    "carId" to carId,
                    "carName" to carName?.take(80),
                    "description" to description.take(220),
                    "approximateLatitude" to latitude,
                    "approximateLongitude" to longitude,
                    "locality" to locality.take(100),
                    "createdAt" to now,
                    "status" to "REPORTED",
                    "thumbnailJpegBase64" to thumbnail,
                    "cellKey" to reportId
                )
            )
            applyPoints(tx, userRef, rankingRef, uid, username, user, POINTS_ABANDONED, lastReportAt = now)
        }.await()
        return reportId
    }

    suspend fun loadAbandoned(limit: Long = 50): List<AbandonedReport> {
        val snapshot = db.collection("abandonados")
            .whereEqualTo("status", "REPORTED")
            .limit(limit)
            .get().await()
        return snapshot.documents.mapNotNull { d ->
            val lat = d.getDouble("approximateLatitude") ?: return@mapNotNull null
            val lon = d.getDouble("approximateLongitude") ?: return@mapNotNull null
            AbandonedReport(
                id = d.id,
                userId = d.getString("userId") ?: "",
                username = d.getString("username") ?: "usuário",
                brandId = d.getString("brandId"),
                carId = d.getString("carId"),
                carName = d.getString("carName"),
                description = d.getString("description") ?: "Relato de possível abandono",
                latitude = lat,
                longitude = lon,
                locality = d.getString("locality") ?: "Localização aproximada",
                createdAt = d.getLong("createdAt") ?: 0L,
                status = ReportStatus.REPORTED,
                thumbnailJpegBase64 = d.getString("thumbnailJpegBase64")
            )
        }.sortedByDescending { it.createdAt }
    }

    suspend fun markAbandonedResolved(uid: String, reportId: String) {
        val ref = db.collection("abandonados").document(reportId)
        val snapshot = ref.get().await()
        require(snapshot.getString("userId") == uid) {
            "Somente quem criou o relato pode marcá-lo como resolvido."
        }
        ref.update("status", "RESOLVED", "updatedAt", System.currentTimeMillis()).await()
    }

    suspend fun sendModelSuggestion(
        uid: String,
        username: String,
        brandName: String,
        modelName: String,
        photoFile: File
    ): String {
        val brand = brandName.trim().take(60)
        val model = modelName.trim().take(80)
        require(brand.length >= 2) { "Informe uma marca válida." }
        require(model.length >= 2) { "Informe o modelo que você acredita ter encontrado." }
        val document = db.collection("sugestoes_modelos").add(
            mapOf(
                "userId" to uid,
                "username" to username,
                "brandName" to brand,
                "modelName" to model,
                "photoPreviewBase64" to createThumbnailBase64(photoFile),
                "status" to "PENDING",
                "createdAt" to System.currentTimeMillis()
            )
        ).await()
        return document.id
    }
    suspend fun processWeeklyBonus(uid: String, username: String): WeeklyBonus? {
        val prev = Week.previousId()
        val userRef = db.collection("users").document(uid)
        val awardRef = userRef.collection("weeklyAwards").document(prev)
        if (awardRef.get().await().exists()) return null

        val resultRef = db.collection("ranking_semanal_resultados").document(prev)
        var result = resultRef.get().await()
        if (!result.exists()) {
            val top = db.collection("ranking_semanal").document(prev).collection("entries")
                .whereGreaterThan("weekPoints", 0)
                .orderBy("weekPoints", Query.Direction.DESCENDING)
                .limit(3).get().await()
                .documents.mapNotNull { d ->
                    val name = d.getString("username") ?: return@mapNotNull null
                    mapOf(
                        "uid" to (d.getString("uid") ?: d.id),
                        "username" to name,
                        "points" to (d.getLong("weekPoints") ?: 0L)
                    )
                }

            runCatching {
                resultRef.set(
                    mapOf(
                        "weekId" to prev,
                        "top" to top,
                        "weekEndMillis" to Week.startMillis(),
                        "createdAt" to System.currentTimeMillis()
                    )
                ).await()
            }
            result = resultRef.get().await()
        }
        val topList = result.get("top") as? List<*> ?: return null
        val index = topList.indexOfFirst { (it as? Map<*, *>)?.get("uid") == uid }
        if (index !in WEEKLY_BONUS.indices) return null
        val rank = index + 1
        val bonus = WEEKLY_BONUS[index]
        val rankingRef = db.collection("ranking_publico").document(uid)

        val paid = db.runTransaction { tx ->
            if (tx.get(awardRef).exists()) return@runTransaction 0
            val user = tx.get(userRef)
            val now = System.currentTimeMillis()
            val total = (user.getLong("pointsTotal") ?: 0L).toInt() + bonus
            tx.set(awardRef, mapOf("weekId" to prev, "rank" to rank, "bonus" to bonus, "awardedAt" to now))
            tx.update(userRef, mapOf("pointsTotal" to total, "updatedAt" to now))
            tx.set(
                rankingRef,
                mapOf("uid" to uid, "username" to username, "pointsTotal" to total, "updatedAt" to now)
            )
            bonus
        }.await()
        return if (paid > 0) WeeklyBonus(prev, rank, bonus) else null
    }

    private fun applyPoints(
        tx: Transaction,
        userRef: DocumentReference,
        rankingRef: DocumentReference,
        uid: String,
        username: String,
        user: DocumentSnapshot,
        awarded: Int,
        lastReportAt: Long? = null
    ): Int {
        val now = System.currentTimeMillis()
        val week = Week.id(now)
        val newTotal = (user.getLong("pointsTotal") ?: 0L).toInt() + awarded
        val sameWeek = user.getString("weekId") == week
        val newWeekPoints = (if (sameWeek) (user.getLong("weekPoints") ?: 0L).toInt() else 0) + awarded
        val userUpdates = mutableMapOf<String, Any>(
            "pointsTotal" to newTotal,
            "weekId" to week,
            "weekPoints" to newWeekPoints,
            "updatedAt" to now
        )
        if (lastReportAt != null) userUpdates["lastReportAt"] = lastReportAt
        tx.update(userRef, userUpdates)
        tx.set(
            rankingRef,
            mapOf("uid" to uid, "username" to username, "pointsTotal" to newTotal, "updatedAt" to now)
        )
        tx.set(
            db.collection("ranking_semanal").document(week).collection("entries").document(uid),
            mapOf("uid" to uid, "username" to username, "weekPoints" to newWeekPoints, "updatedAt" to now)
        )
        return newTotal
    }

    private fun createThumbnailBase64(file: File): String {
        val source = decodePreview(file, 640)
            ?: error("Não foi possível ler a fotografia capturada.")
        val maxSide = 320
        val ratio = maxSide.toFloat() / max(source.width, source.height).toFloat()
        val thumb = if (ratio < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * ratio).toInt().coerceAtLeast(1),
                (source.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
        try {
            for (quality in listOf(42, 36, 30, 24)) {
                val output = ByteArrayOutputStream()
                thumb.compress(Bitmap.CompressFormat.JPEG, quality, output)
                val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= 60_000) return encoded
            }
        } finally {
            if (thumb !== source) thumb.recycle()
            source.recycle()
        }
        error("A miniatura ficou grande demais. Tente fotografar novamente.")
    }
}
