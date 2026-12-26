package com.example.spendly.presentation.history

import com.example.spendly.utils.ThemeColors
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentHistoryBinding
import com.example.spendly.databinding.ItemTransactionBinding
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionFilter
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TypeFilter
import com.example.spendly.domain.transaction.Worth
import com.example.spendly.presentation.transaction.TransactionActions
import com.example.spendly.presentation.transaction.TransactionActions.mark
import com.example.spendly.presentation.transaction.TransactionUi
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import com.example.spendly.utils.NavigationHelper
import java.time.LocalDate
import com.example.spendly.utils.HasBottomToolbar

class HistoryFragment : Fragment(), HasBottomToolbar {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    private var allTransactions: List<Transaction> = emptyList()
    private var book: CategoryBook = CategoryBook.DEFAULT
    private var typeFilter = TypeFilter.ALL
    private val adapter = TransactionAdapter(
        onClick = { tx -> (activity as? MainActivity)?.navigateToFragment(ExpenseEntryFragment.newEdit(tx.id)) },
        onLong = { tx -> mark(tx) },
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        NavigationHelper.setupBottomToolbar(binding.viewToolbar, NavigationHelper.Destination.HISTORY, binding.historyScroll)
        binding.rvTransactionHistory.adapter = adapter

        val user = AuthRepository.getInstance(requireContext()).currentUser()
        allTransactions = if (user == null) emptyList()
        else TransactionRepository.getInstance(requireContext()).getAll(user.id)
        book = if (user == null) CategoryBook.DEFAULT else CategoryRepository.getInstance(requireContext()).load(user.id)
        adapter.book = book

        setupFilters()
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = render()
        })
        render()
    }
    private fun mark(tx: Transaction) {
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        TransactionActions.mark(requireContext(), user.id, tx) { reload() }
    }

    private fun reload() {
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        allTransactions = TransactionRepository.getInstance(requireContext()).getAll(user.id)
        render()
    }
    private fun setupFilters() {
        binding.btnFilterAll.setOnClickListener { selectFilter(TypeFilter.ALL) }
        binding.btnFilterExpense.setOnClickListener { selectFilter(TypeFilter.EXPENSE) }
        binding.btnFilterIncome.setOnClickListener { selectFilter(TypeFilter.INCOME) }
    }

    private fun selectFilter(filter: TypeFilter) {
        typeFilter = filter
        render()
    }

    private fun render() {
        stylePill(binding.btnFilterAll, typeFilter == TypeFilter.ALL)
        stylePill(binding.btnFilterExpense, typeFilter == TypeFilter.EXPENSE)
        stylePill(binding.btnFilterIncome, typeFilter == TypeFilter.INCOME)
        //Ô nhập
        val query = binding.etSearch.text?.toString().orEmpty()
        val shown = TransactionFilter.apply(allTransactions, typeFilter, query, book)
        adapter.submit(shown)

        val isEmpty = shown.isEmpty()
        binding.tvHistoryEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.rvTransactionHistory.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.tvHistoryEmpty.setText(
            if (allTransactions.isEmpty()) R.string.history_empty_all else R.string.history_empty_search,
        )

        // Dòng tổng cho đúng phần đang xem (theo bộ lọc/tìm kiếm).
        val spent = shown.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val earned = shown.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        binding.tvHistorySummary.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.tvHistorySummary.text = getString(R.string.history_summary, MoneyFormat.vnd(spent), MoneyFormat.vnd(earned))
    }

    private fun stylePill(tv: TextView, active: Boolean) {
        if (active) {
            tv.setBackgroundResource(R.drawable.bg_statistics_pill_active)
            tv.setTextColor(ThemeColors.text(requireContext()))
            tv.setTypeface(null, Typeface.BOLD)
        } else {
            tv.background = null
            tv.setTextColor(ThemeColors.muted(requireContext()))
            tv.setTypeface(null, Typeface.NORMAL)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    class TransactionAdapter(
        private val onClick: (Transaction) -> Unit,
        private val onLong: (Transaction) -> Unit = {},
    ) : RecyclerView.Adapter<TransactionAdapter.ViewHolder>() {

        private var items: List<Transaction> = emptyList()
        var book: CategoryBook = CategoryBook.DEFAULT

        class ViewHolder(val binding: ItemTransactionBinding) : RecyclerView.ViewHolder(binding.root)

        fun submit(list: List<Transaction>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemTransactionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(binding)

        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val tx = items[position]
            val cat = book.byIdOrOther(tx.categoryId, tx.type)
            val b = holder.binding
            b.tvTxTitle.text = tx.title
            val worthTag = if (tx.worth == Worth.NONE) "" else " • ${tx.worth.label}"
            b.tvTxDateCategory.text = "${cat.name} • ${DateLabels.relative(tx.date, LocalDate.now())}$worthTag"
            b.tvTxAmount.text = MoneyFormat.signed(tx.amount, tx.type)
            b.tvTxAmount.setTextColor(TransactionUi.amountColor(b.root.context, tx.type))
            b.ivTxIcon.setImageResource(TransactionUi.iconRes(cat.id))
            b.ivTxIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(cat.colorHex))
            b.ivTxIcon.backgroundTintList = ColorStateList.valueOf(TransactionUi.softColor(cat.colorHex))
            b.root.setOnClickListener { onClick(tx)
                b.root.setOnLongClickListener { onLong(tx); true
                }}
        }

        override fun getItemCount() = items.size
    }
}
