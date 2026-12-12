package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.domain.model.DownloadOption
import com.example.domain.model.DownloadStatus
import com.example.domain.model.ExtractedMedia
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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

class CloudHistoryRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(
    context: Context
  ) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("کاربر باید با حساب گوگل وارد شده باشد.")
  }

  suspend fun ensureUserProfile(): Result<Unit> {
    val user = auth.currentUser ?: return Result.failure(IllegalStateException("Unauthenticated"))
    val uid = user.uid
    val path = "users/$uid"
    return try {
      val docRef = db.collection("users").document(uid)
      val existingDoc = docRef.get().await()
      val displayName =
        (user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "کاربر دکتر دانلودر")
          .take(100)
      val email = user.email?.takeIf { it.isNotBlank() }?.take(200)
      val photoUrl = user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.take(800)

      if (!existingDoc.exists()) {
        val createPayload =
          mapOf<String, Any?>(
              "userId" to uid,
              "displayName" to displayName,
              "email" to email,
              "photoUrl" to photoUrl,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
            .filterValues { it != null }
        docRef.set(createPayload).await()
      } else {
        val updatePayload =
          mapOf<String, Any?>(
              "displayName" to displayName,
              "email" to email,
              "photoUrl" to photoUrl,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
            .filterValues { it != null }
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

  fun observeHistory(userId: String): Flow<List<CloudHistoryItem>> = flow {
    if (userId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "users/$userId/history"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("history")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            CloudHistoryItem::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun addHistoryItem(
    userId: String,
    media: ExtractedMedia,
    option: DownloadOption,
    status: DownloadStatus = DownloadStatus.QUEUED,
  ): Result<String> {
    var docPath = "users/$userId/history"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user mismatch" }
      val docRef = db.collection("users").document(uid).collection("history").document()
      docPath = docRef.path

      val safeTitle = media.title.trim().ifBlank { "رسانه دانلود شده" }.take(250)
      val safeAuthor = media.author.trim().ifBlank { media.platform.name }.take(120)
      val safeQuality = option.qualityLabel.trim().ifBlank { "HD" }.take(40)
      val safeExt = option.formatExt.trim().ifBlank { "mp4" }.take(16)
      val safeUrl = media.normalizedUrl.trim().take(600)
      val safeThumb = media.thumbnailUrl?.trim()?.takeIf { it.isNotBlank() }?.take(800)

      val payload =
        mapOf<String, Any?>(
            "userId" to uid,
            "title" to safeTitle,
            "author" to safeAuthor,
            "platform" to media.platform.name,
            "qualityLabel" to safeQuality,
            "formatExt" to safeExt,
            "sourceUrl" to safeUrl,
            "thumbnailUrl" to safeThumb,
            "status" to status.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
          .filterValues { it != null }

      docRef.set(payload).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateHistoryStatus(
    userId: String,
    historyId: String,
    status: DownloadStatus,
  ): Result<Unit> {
    if (historyId.isBlank()) return Result.success(Unit)
    val path = "users/$userId/history/$historyId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user mismatch" }
      db.collection("users")
        .document(uid)
        .collection("history")
        .document(historyId)
        .update(
          mapOf(
            "status" to status.name,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteHistoryItem(userId: String, historyId: String): Result<Unit> {
    if (historyId.isBlank()) return Result.success(Unit)
    val path = "users/$userId/history/$historyId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user mismatch" }
      db.collection("users")
        .document(uid)
        .collection("history")
        .document(historyId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
}
