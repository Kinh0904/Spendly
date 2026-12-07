package com.example.spendly.domain.transaction

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TransactionFilterTest {
    private val d = LocalDate.of(2024, 3, 12)
    private fun tx(id: Long, type: TransactionType, title: String, cat: String, note: String = "") =
        Transaction(id, "u", type, 1000, cat, title, note, d)

    private val list = listOf(
        tx(1, TransactionType.EXPENSE, "Ăn trưa", "food"),
        tx(2, TransactionType.EXPENSE, "Đi xe bus", "transport"),
        tx(3, TransactionType.INCOME, "Lương tháng 3", "salary", "công ty ABC"),
        tx(4, TransactionType.EXPENSE, "Cà phê", "food", "với bạn"),
    )

    @Test fun filterByType() {
        assertEquals(listOf(1L, 2L, 3L, 4L), TransactionFilter.apply(list, TypeFilter.ALL, "").map { it.id })
        assertEquals(listOf(1L, 2L, 4L), TransactionFilter.apply(list, TypeFilter.EXPENSE, "").map { it.id })
        assertEquals(listOf(3L), TransactionFilter.apply(list, TypeFilter.INCOME, "").map { it.id })
    }

    @Test fun searchIgnoresDiacriticsAndCase() {
        assertEquals(listOf(1L), TransactionFilter.apply(list, TypeFilter.ALL, "an trua").map { it.id })
        assertEquals(listOf(2L), TransactionFilter.apply(list, TypeFilter.ALL, "ĐI XE").map { it.id })
        assertEquals(listOf(1L, 4L), TransactionFilter.apply(list, TypeFilter.ALL, "an uong").map { it.id }) // theo tên danh mục
        assertEquals(listOf(3L), TransactionFilter.apply(list, TypeFilter.ALL, "abc").map { it.id })        // theo ghi chú
        assertEquals(listOf(4L), TransactionFilter.apply(list, TypeFilter.ALL, "ban").map { it.id })
    }

    @Test fun searchCombinesWithTypeFilter() {
        assertEquals(emptyList<Long>(), TransactionFilter.apply(list, TypeFilter.INCOME, "an uong").map { it.id })
    }

    @Test fun blankQueryMatchesEverything() {
        assertEquals(4, TransactionFilter.apply(list, TypeFilter.ALL, "   ").size)
    }
}
