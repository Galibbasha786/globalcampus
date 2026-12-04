package com.globalcampus.support.ui.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.globalcampus.support.data.model.ExpenseItem
import com.globalcampus.support.data.repository.BudgetRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class BudgetState(
    val loading: Boolean = true,
    val monthlyLimit: Double = 15000.0,
    val expenses: List<ExpenseItem> = emptyList(),
    val adding: Boolean = false,
    val message: String? = null
) {
    val totalSpent: Double get() = expenses.sumOf { it.amount }
    val remaining: Double get() = monthlyLimit - totalSpent
}

class BudgetViewModel : ViewModel() {
    private val repo = BudgetRepository()
    private val _state = MutableStateFlow(BudgetState())
    val state: StateFlow<BudgetState> = _state

    init {
        listenToExpenses()
        listenToLimit()
    }

    private fun listenToExpenses() {
        viewModelScope.launch {
            repo.getRealtimeExpenses().collect { expList ->
                _state.value = _state.value.copy(loading = false, expenses = expList)
            }
        }
    }

    private fun listenToLimit() {
        viewModelScope.launch {
            repo.getRealtimeBudgetLimit().collect { limit ->
                _state.value = _state.value.copy(monthlyLimit = limit)
            }
        }
    }

    fun saveGoal(limit: Double) {
        viewModelScope.launch {
            repo.saveBudgetLimit(limit)
            _state.value = _state.value.copy(message = "Monthly budget goal saved! Target: ₹${limit.toInt()}")
        }
    }

    fun addExpense(title: String, amount: Double, category: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(adding = true)
            repo.addExpense(title, amount, category)
            _state.value = _state.value.copy(adding = false, message = "Expense recorded! -₹${amount.toInt()}")
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch {
            repo.deleteExpense(id)
            _state.value = _state.value.copy(message = "Expense removed")
        }
    }

    fun clearMessage() { _state.value = _state.value.copy(message = null) }
}
