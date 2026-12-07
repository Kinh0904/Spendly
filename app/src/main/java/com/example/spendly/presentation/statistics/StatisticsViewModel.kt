package com.example.spendly.presentation.statistics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.StatisticsCalculator
import java.time.LocalDate

class StatisticsViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableLiveData<StatisticsUiState>()
    val uiState: LiveData<StatisticsUiState> = _uiState

    private var period = Period.WEEK
    private var chartType = ChartType.BAR

    init {
        reload()
    }

    fun setPeriod(newPeriod: Period) {
        period = newPeriod
        reload()
    }

    fun setChartType(newType: ChartType) {
        chartType = newType
        reload()
    }

    /** Đọc lại dữ liệu (sau khi đổi kỳ, đổi loại biểu đồ hoặc chỉnh ngân sách). */
    fun reload() {
        val app = getApplication<Application>()
        val user = AuthRepository.getInstance(app).currentUser()
        val transactions = if (user == null) emptyList() else TransactionRepository.getInstance(app).getAll(user.id)
        val budget = if (user == null) null else BudgetStore.getInstance(app).getMonthly(user.id)
        val stats = StatisticsCalculator.compute(transactions, period, LocalDate.now())
        val book = if (user == null) CategoryBook.DEFAULT else CategoryRepository.getInstance(app).load(user.id)
        _uiState.value = StatisticsPresenter.present(stats, budget, chartType, book)
    }

    fun setMonthlyBudget(amount: Long?) {
        val user = AuthRepository.getInstance(getApplication()).currentUser() ?: return
        BudgetStore.getInstance(getApplication()).setMonthly(user.id, amount)
        reload()
    }
}
