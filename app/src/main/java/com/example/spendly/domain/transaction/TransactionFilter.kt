package com.example.spendly.domain.transaction

enum class TypeFilter { ALL, EXPENSE, INCOME }

/** Lọc/tìm kiếm danh sách ở màn Lịch sử. Giữ nguyên thứ tự đầu vào. */
object TransactionFilter {

    fun apply(list: List<Transaction>, filter: TypeFilter, query: String): List<Transaction> {
        val q = normalize(query)
        return list.filter { tx ->
            val typeOk = when (filter) {
                TypeFilter.ALL -> true
                TypeFilter.EXPENSE -> tx.type == TransactionType.EXPENSE
                TypeFilter.INCOME -> tx.type == TransactionType.INCOME
            }
            typeOk && (q.isEmpty() || matches(tx, q))
        }
    }

    private fun matches(tx: Transaction, q: String): Boolean {
        val categoryName = Categories.byId(tx.categoryId)?.name ?: ""
        return normalize(tx.title).contains(q) ||
            normalize(tx.note).contains(q) ||
            normalize(categoryName).contains(q)
    }

    /** Bỏ dấu tiếng Việt và hoa/thường để gõ "an uong" vẫn tìm ra "Ăn uống". */
    fun normalize(s: String): String {
        val d = java.text.Normalizer.normalize(s.trim().lowercase(), java.text.Normalizer.Form.NFD)
        return d.replace(Regex("\\p{M}+"), "").replace('đ', 'd')
    }
}
