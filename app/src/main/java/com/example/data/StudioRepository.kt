package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class StudioRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, OperationType.GET, path, uid) }
        )
    }

    fun observeProjects(): Flow<List<StudioProject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            userDoc(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StudioProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeRightsLedger(): Flow<List<RightsLedgerEntry>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/rights_ledger"
        emitAll(
            userDoc(uid).collection("rights_ledger")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RightsLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeConsentLogs(): Flow<List<ConsentLog>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/consent_logs"
        emitAll(
            userDoc(uid).collection("consent_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConsentLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeCostRecords(): Flow<List<CostMeteringRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/cost_metering"
        emitAll(
            userDoc(uid).collection("cost_metering")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CostMeteringRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeEntitlements(): Flow<List<Entitlement>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/entitlements"
        emitAll(
            userDoc(uid).collection("entitlements")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Entitlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun upsertUserProfile(profile: UserProfile): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val snapshot = ref.get().await()
            if (snapshot.exists()) {
                ref.update(profile.toUpdateMap()).await()
            } else {
                ref.set(profile.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProject(project: StudioProject): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("projects")
            if (project.id.isBlank()) {
                val docRef = col.document()
                path = docRef.path
                docRef.set(project.toCreateMap()).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(project.id)
                path = docRef.path
                val existing = docRef.get().await()
                if (existing.exists()) {
                    docRef.update(project.toUpdateMap()).await()
                } else {
                    docRef.set(project.toCreateMap()).await()
                }
                Result.success(project.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID cannot be blank" }
            val ref = userDoc(uid).collection("projects").document(projectId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun appendRightsEntry(entry: RightsLedgerEntry): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/rights_ledger"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("rights_ledger").document()
            path = docRef.path
            docRef.set(entry.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun appendConsentLog(logEntry: ConsentLog): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/consent_logs"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("consent_logs").document()
            path = docRef.path
            docRef.set(logEntry.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun appendCostRecord(record: CostMeteringRecord): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cost_metering"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("cost_metering").document()
            path = docRef.path
            docRef.set(record.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * India DPDP Act: Machine-readable JSON export of all user-authored Firestore records.
     */
    suspend fun exportUserDataJson(): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val root = userDoc(uid)
            path = root.path

            val profileSnap = root.get().await()
            val projectsSnap = root.collection("projects").get().await()
            val rightsSnap = root.collection("rights_ledger").get().await()
            val consentsSnap = root.collection("consent_logs").get().await()
            val costsSnap = root.collection("cost_metering").get().await()

            val payload = JSONObject().apply {
                put("exportStandard", "India_DPDP_Act_Data_Portability_v1")
                put("userId", uid)
                put("profile", JSONObject(profileSnap.data ?: emptyMap<String, Any>()))
                put("projects", JSONArray(projectsSnap.documents.map { JSONObject(it.data ?: emptyMap<String, Any>()).put("id", it.id) }))
                put("rightsLedger", JSONArray(rightsSnap.documents.map { JSONObject(it.data ?: emptyMap<String, Any>()).put("id", it.id) }))
                put("consentLogs", JSONArray(consentsSnap.documents.map { JSONObject(it.data ?: emptyMap<String, Any>()).put("id", it.id) }))
                put("costMetering", JSONArray(costsSnap.documents.map { JSONObject(it.data ?: emptyMap<String, Any>()).put("id", it.id) }))
            }
            Result.success(payload.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * India DPDP Act: Cascading right-to-erasure across client-writable user subcollections and profile.
     */
    suspend fun deleteAllUserData(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val root = userDoc(uid)
            path = root.path
            val writableCollections = listOf("projects", "rights_ledger", "consent_logs", "cost_metering")
            for (colName in writableCollections) {
                val snap = root.collection(colName).get().await()
                for (doc in snap.documents) {
                    doc.reference.delete().await()
                }
            }
            root.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }
}
