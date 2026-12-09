package com.example.firebase

import android.content.Context
import androidx.annotation.Keep
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import com.google.firebase.firestore.DocumentId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudVideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val activeStyleId: String = "style_01_amber_anamorphic",
    val durationMs: Long = 0L,
    val clipCount: Long = 0L,
    val timelineJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudFilmStyle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val slug: String = "",
    val name: String = "",
    val category: String = "",
    val description: String? = null,
    val styleJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreCloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must sign in with Google before accessing Firestore.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(120)
            .ifBlank { "item_${System.currentTimeMillis()}" }

    fun observeCloudProjects(userId: String): Flow<List<CloudVideoProject>> = flow {
        require(userId.isNotBlank()) { "Authenticated userId required to observe cloud projects." }
        val path = "users/$userId/cloudProjects"
        emitAll(
            db.collection("users").document(userId).collection("cloudProjects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudVideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCustomStyles(userId: String): Flow<List<CloudFilmStyle>> = flow {
        require(userId.isNotBlank()) { "Authenticated userId required to observe custom styles." }
        val path = "users/$userId/customStyles"
        emitAll(
            db.collection("users").document(userId).collection("customStyles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudFilmStyle::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated UID mismatch." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = (user.displayName ?: "Studio Creator").trim().take(80).ifBlank { "Studio Creator" }
            val photoUrl = user.photoUrl?.toString()?.take(500)?.takeIf { it.isNotBlank() }

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "photoUrl" to photoUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to safeName,
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCloudProject(project: TimelineProject, activeStyleId: String): Result<Unit> {
        val docId = sanitizeId(project.projectId)
        val uidPreview = auth.currentUser?.uid ?: "unauthenticated"
        var path = "users/$uidPreview/cloudProjects/$docId"
        return try {
            val uid = requireUserId()
            val safeTitle = project.title.trim().take(120).ifBlank { "Untitled Studio Project" }
            val safeStyle = activeStyleId.trim().take(120).ifBlank { "style_01_amber_anamorphic" }
            val serialized = json.encodeToString(project)
            require(serialized.length in 2..400_000) {
                "Timeline JSON exceeds Firestore 400KB safety bound."
            }
            val durationMs = (project.totalDurationUs / 1_000L).coerceIn(0L, 3_600_000L)
            val clipCount = project.tracks.sumOf { it.clips.size }.toLong().coerceIn(0L, 500L)

            val docRef = db.collection("users").document(uid).collection("cloudProjects").document(docId)
            path = docRef.path
            val existingSnap = docRef.get().await()

            if (!existingSnap.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "projectId" to docId,
                    "title" to safeTitle,
                    "activeStyleId" to safeStyle,
                    "durationMs" to durationMs,
                    "clipCount" to clipCount,
                    "timelineJson" to serialized,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "title" to safeTitle,
                    "activeStyleId" to safeStyle,
                    "durationMs" to durationMs,
                    "clipCount" to clipCount,
                    "timelineJson" to serialized,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        val docId = sanitizeId(projectId)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudProjects/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("cloudProjects").document(docId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCloudStyle(style: FilmStyleDefinition): Result<Unit> {
        val docId = sanitizeId(style.id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customStyles/$docId"
        return try {
            val uid = requireUserId()
            val serialized = json.encodeToString(style)
            require(serialized.length in 2..20_000) { "Style JSON exceeds 20KB safety bound." }
            val docRef = db.collection("users").document(uid).collection("customStyles").document(docId)
            path = docRef.path
            val existingSnap = docRef.get().await()

            val safeSlug = style.slug.ifBlank { docId }.take(100)
            val safeName = style.name.ifBlank { "Custom Style" }.take(80)
            val safeCategory = style.category.name.take(40)
            val safeDesc = style.description.take(400).takeIf { it.isNotBlank() }

            if (!existingSnap.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "slug" to safeSlug,
                    "name" to safeName,
                    "category" to safeCategory,
                    "description" to safeDesc,
                    "styleJson" to serialized,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "slug" to safeSlug,
                    "name" to safeName,
                    "category" to safeCategory,
                    "description" to safeDesc,
                    "styleJson" to serialized,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun decodeTimelineJson(rawJson: String): TimelineProject =
        json.decodeFromString(rawJson)
}
