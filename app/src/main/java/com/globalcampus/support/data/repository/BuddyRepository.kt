package com.globalcampus.support.data.repository

import com.globalcampus.support.data.model.AppNotification
import com.globalcampus.support.data.model.BuddyProfile
import com.globalcampus.support.data.model.BuddyRequest
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class BuddyRepository {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val uid get() = auth.currentUser?.uid ?: ""

    suspend fun getBuddyProfiles(): Result<List<BuddyProfile>> {
        return try {
            val snap = db.collection("users").get().await()
            val list = snap.documents.mapNotNull { doc ->
                val u = doc.toObject(BuddyProfile::class.java)?.copy(uid = doc.id)
                if (u != null && u.uid != uid && u.name.isNotBlank()) u else null
            }
            Result.success(list)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun sendBuddyRequest(receiverUid: String): Result<Unit> {
        return try {
            val ref = db.collection("buddy_requests").document()
            val senderEmail = auth.currentUser?.email?.substringBefore("@") ?: "Student"
            val req = BuddyRequest(
                id = ref.id,
                senderUid = uid,
                receiverUid = receiverUid,
                status = "pending"
            )
            ref.set(req).await()

            // Dispatch Notification to Target Receiver
            val notifRef = db.collection("notifications").document()
            val notif = AppNotification(
                id = notifRef.id,
                userId = receiverUid,
                title = "Buddy Connection Request",
                message = "$senderEmail sent you a Buddy request. Tap Accept below!",
                isRead = false,
                requestSenderUid = uid,
                timestamp = System.currentTimeMillis()
            )
            notifRef.set(notif).await()

            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun acceptBuddyConnection(senderUid: String): Result<Unit> = try {
        if (uid.isNotBlank() && senderUid.isNotBlank()) {
            // User B (receiver / acceptor = 'uid'): gains 1 follower (User A) and 1 following (User A)
            db.collection("users").document(uid).update(
                "followers", FieldValue.arrayUnion(senderUid),
                "following", FieldValue.arrayUnion(senderUid)
            ).await()

            // User A (sender / requested user = 'senderUid'): gains 1 following (User B) and 1 follower (User B)
            db.collection("users").document(senderUid).update(
                "following", FieldValue.arrayUnion(uid),
                "followers", FieldValue.arrayUnion(uid)
            ).await()

            // Mark request as accepted in Firestore 'buddy_requests'
            val reqSnap = db.collection("buddy_requests")
                .whereEqualTo("senderUid", senderUid)
                .whereEqualTo("receiverUid", uid)
                .get().await()

            for (doc in reqSnap.documents) {
                db.collection("buddy_requests").document(doc.id).update("status", "accepted").await()
            }

            // Send notification back to User A
            val notifRef = db.collection("notifications").document()
            notifRef.set(
                AppNotification(
                    id = notifRef.id,
                    userId = senderUid,
                    title = "Buddy Request Accepted! 🎉",
                    message = "Your buddy request was accepted! You are now connected.",
                    isRead = false,
                    timestamp = System.currentTimeMillis()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: Exception) { Result.failure(e) }
}
