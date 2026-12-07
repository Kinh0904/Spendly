package com.example.spendly.domain.transaction

enum class CategoryError { NAME_EMPTY, NAME_TOO_LONG, NAME_DUPLICATE, LAST_OF_TYPE, NOT_FOUND, SAME_TARGET }

/**
 * Danh sách danh mục của một người dùng (mặc định + do họ thêm/sửa).
 * Bất biến: mỗi thao tác trả về [CategoryBook] mới để dễ kiểm thử.
 */
class CategoryBook(val categories: List<TxCategory>) {

    fun forType(type: TransactionType): List<TxCategory> = categories.filter { it.type == type }

    fun byId(id: String): TxCategory? = categories.firstOrNull { it.id == id }

    /** Danh mục đã bị xóa/hỏng thì rơi về danh mục cuối cùng của loại đó (thường là "Khác"), không crash. */
    fun byIdOrOther(id: String, type: TransactionType): TxCategory =
        byId(id) ?: forType(type).lastOrNull() ?: Categories.byIdOrOther(id, type)

    fun validateName(name: String, type: TransactionType, excludeId: String? = null): CategoryError? {
        val n = name.trim()
        if (n.isEmpty()) return CategoryError.NAME_EMPTY
        if (n.length > MAX_NAME) return CategoryError.NAME_TOO_LONG
        val key = TransactionFilter.normalize(n)
        val dup = forType(type).any { it.id != excludeId && TransactionFilter.normalize(it.name) == key }
        return if (dup) CategoryError.NAME_DUPLICATE else null
    }

    fun withAdded(id: String, name: String, type: TransactionType, colorHex: String, emoji: String): Result<CategoryBook> {
        validateName(name, type)?.let { return Result.failure(CategoryException(it)) }
        val cat = TxCategory(id, name.trim(), type, colorHex, emoji.trim().take(4))
        // Chèn trước mục cuối ("Khác") để "Khác" luôn nằm cuối danh sách của loại đó.
        val same = forType(type)
        val list = categories.toMutableList()
        val lastIndex = if (same.isEmpty()) list.size else list.indexOf(same.last())
        val insertAt = if (same.isNotEmpty() && isOtherLike(same.last())) lastIndex else lastIndex + 1
        list.add(insertAt, cat)
        return Result.success(CategoryBook(list))
    }

    fun withUpdated(id: String, name: String, colorHex: String, emoji: String): Result<CategoryBook> {
        val old = byId(id) ?: return Result.failure(CategoryException(CategoryError.NOT_FOUND))
        validateName(name, old.type, excludeId = id)?.let { return Result.failure(CategoryException(it)) }
        return Result.success(CategoryBook(categories.map {
            if (it.id == id) it.copy(name = name.trim(), colorHex = colorHex, emoji = emoji.trim().take(4)) else it
        }))
    }

    /** Xóa [id]; giao dịch của nó phải được chuyển sang [targetId] cùng loại (do tầng dữ liệu làm). */
    fun withRemoved(id: String, targetId: String): Result<CategoryBook> {
        val c = byId(id) ?: return Result.failure(CategoryException(CategoryError.NOT_FOUND))
        if (id == targetId) return Result.failure(CategoryException(CategoryError.SAME_TARGET))
        val t = byId(targetId)
        if (t == null || t.type != c.type) return Result.failure(CategoryException(CategoryError.NOT_FOUND))
        if (forType(c.type).size <= 1) return Result.failure(CategoryException(CategoryError.LAST_OF_TYPE))
        return Result.success(CategoryBook(categories.filter { it.id != id }))
    }

    private fun isOtherLike(c: TxCategory) = c.id == "other" || c.id == "other_income"

    companion object {
        const val MAX_NAME = 20
        val DEFAULT = CategoryBook(Categories.all)

        /** Bảng màu để chọn khi tạo danh mục. */
        val PALETTE = listOf("#FF7675", "#FDCB6E", "#00B894", "#74B9FF", "#A29BFE", "#FD79A8", "#E17055", "#636E72")

        fun newId(nowMillis: Long) = "c$nowMillis"
    }
}

class CategoryException(val error: CategoryError) : Exception(error.name)
