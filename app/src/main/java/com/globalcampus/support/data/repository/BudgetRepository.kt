package com.globalcampus.support.data.repository

import com.globalcampus.support.data.model.ExpenseItem
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class BudgetRepository {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val uid get() = auth.currentUser?.uid ?: ""

    private val defaultExpenses = listOf(
        ExpenseItem("e1", "Mess Fees & Groceries", 4500.0, "Food"),
        ExpenseItem("e2", "Hostel Electricity", 800.0, "Housing"),
        ExpenseItem("e3", "Local E-Rickshaw Fare", 350.0, "Transport"),
        ExpenseItem("e4", "Study Books & Stationery", 600.0, "Supplies")
    )

    // Real-Time Flow for Expenses
    fun getRealtimeExpenses(): Flow<List<ExpenseItem>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(defaultExpenses)
            close()
            return@callbackFlow
        }

        val listener: ListenerRegistration = db.collection("users")
            .document(uid)
            .collection("expenses")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    trySend(defaultExpenses)
                    return@addSnapshotListener
                }

                if (snap.isEmpty) {
                    defaultExpenses.forEach { item ->
                        db.collection("users").document(uid).collection("expenses").document(item.id).set(item)
                    }
                    trySend(defaultExpenses)
                } else {
                    val list = snap.documents.mapNotNull { doc ->
                        doc.toObject(ExpenseItem::class.java)?.copy(id = doc.id)
                    }.sortedByDescending { it.date }
                    trySend(list)
                }
            }
        awaitClose { listener.remove() }
    }

    // Real-Time Flow for Monthly Budget Goal
    fun getRealtimeBudgetLimit(): Flow<Double> = callbackFlow {
        if (uid.isBlank()) {
            trySend(15000.0)
            close()
            return@callbackFlow
        }

        val listener: ListenerRegistration = db.collection("users")
            .document(uid)
            .collection("budget_config")
            .document("goal")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null || !snap.exists()) {
                    trySend(15000.0)
                    return@addSnapshotListener
                }
                val limit = snap.getDouble("monthlyLimit") ?: 15000.0
                trySend(limit)
            }
        awaitClose { listener.remove() }
    }

    // Save Monthly Budget Goal to Firestore
    suspend fun saveBudgetLimit(limit: Double): Result<Unit> = try {
        if (uid.isNotBlank()) {
            db.collection("users").document(uid)
                .collection("budget_config")
                .document("goal")
                .set(mapOf("monthlyLimit" to limit))
                .await()
        }
        Result.success(Unit)
    } catch (e: Exception) { Result.failure(e) }

    // Add Expense to Firestore
    suspend fun addExpense(title: String, amount: Double, category: String): Result<Unit> = try {
        if (uid.isNotBlank()) {
            val ref = db.collection("users").document(uid).collection("expenses").document()
            val item = ExpenseItem(
                id = ref.id,
                title = title,
                amount = amount,
                category = category,
                date = System.currentTimeMillis()
            )
            ref.set(item).await()
        }
        Result.success(Unit)
    } catch (e: Exception) { Result.failure(e) }

    // Delete Expense from Firestore
    suspend fun deleteExpense(id: String): Result<Unit> = try {
        if (uid.isNotBlank()) {
            db.collection("users").document(uid).collection("expenses").document(id).delete().await()
        }
        Result.success(Unit)
    } catch (e: Exception) { Result.failure(e) }
}
