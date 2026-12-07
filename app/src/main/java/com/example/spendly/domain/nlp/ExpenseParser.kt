package com.example.spendly.domain.nlp

import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.TransactionFilter
import com.example.spendly.domain.transaction.TransactionType
import java.time.LocalDate

enum class Confidence { HIGH, MEDIUM, LOW }

data class ParsedExpense(
    val amount: Long,
    /** Tên khoản đã bỏ phần tiền/ngày; null nếu không còn chữ nào có nghĩa. */
    val title: String?,
    /** Id danh mục đoán được; null nếu không đoán được (người dùng chọn). */
    val categoryId: String?,
    val type: TransactionType,
    val date: LocalDate,
    val confidence: Confidence,
) {
    /** Số tiền lớn: nên nhắc người dùng kiểm tra lại (nhận sai chữ số dễ gây lệch nhiều). */
    val isLarge: Boolean get() = amount >= LARGE_AMOUNT

    companion object { const val LARGE_AMOUNT = 1_000_000L }
}

/**
 * Tách số tiền, tên, danh mục, ngày từ một câu tiếng Việt như
 * "trưa nay ăn bún bò 45k", "ăn sáng bốn lăm nghìn", "một củ rưỡi tiền trọ".
 * Dựa trên quy tắc (không phải AI) nên luôn cần người dùng xác nhận trước khi lưu.
 */
object ExpenseParser {

    fun parse(text: String, today: LocalDate, book: CategoryBook = CategoryBook.DEFAULT): ParsedExpense? {
        val tokens = tokenize(text)
        if (tokens.isEmpty()) return null

        val dateInfo = DateReader.read(tokens, today)
        val skip = dateInfo.consumed.toMutableSet()

        val candidates = NumberReader.findAmounts(tokens, skip)
        val explicit = candidates.filter { it.explicit }
        val chosen = (explicit.ifEmpty { candidates }).firstOrNull() ?: return null
        for (i in chosen.start..chosen.end) skip.add(i)

        val confidence = when {
            explicit.size > 1 -> Confidence.LOW
            !chosen.explicit -> Confidence.MEDIUM
            else -> Confidence.HIGH
        }
        val amount = chosen.value
        if (amount <= 0L) return null

        val type = CategoryGuesser.guessType(tokens)
        return ParsedExpense(
            amount = amount,
            title = buildTitle(tokens, skip),
            categoryId = CategoryGuesser.guessCategory(tokens, type, book),
            type = type,
            date = dateInfo.date,
            confidence = confidence,
        )
    }

    internal data class Token(val raw: String, val folded: String)

    internal fun tokenize(text: String): List<Token> =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.map {
            val cleaned = it.trim('.', ',', ';', '!', '?', ':', '"', '“', '”', '(', ')')
            Token(cleaned, TransactionFilter.normalize(cleaned))
        }.filter { it.raw.isNotEmpty() }

    private val STOP = setOf(
        "tôi", "mình", "tớ", "em", "vừa", "đã", "ghi", "giúp", "hộ", "chi", "tiêu", "hết", "mất", "tốn",
        "với", "giá", "khoản", "thêm", "nhé", "nha", "ạ", "là", "khoảng", "tầm",
    )

    private fun buildTitle(tokens: List<Token>, skip: Set<Int>): String? {
        val words = tokens.withIndex().filter { (i, t) -> i !in skip && t.raw.lowercase() !in STOP }.map { it.value.raw }
        if (words.isEmpty()) return null
        val s = words.joinToString(" ").trim().take(60)
        return s.replaceFirstChar { it.uppercase() }.ifBlank { null }
    }
}

/** Ngày trong câu: "hôm qua", "tối qua", "ngày 5", "12/3". Mặc định hôm nay. */
internal object DateReader {
    data class Result(val date: LocalDate, val consumed: Set<Int>)

    private val DAY_PARTS = setOf("sang", "trua", "chieu", "toi", "dem")

    fun read(tokens: List<ExpenseParser.Token>, today: LocalDate): Result {
        val consumed = mutableSetOf<Int>()
        var date = today
        var found = false
        var i = 0
        while (i < tokens.size) {
            val f = tokens[i].folded
            val next = tokens.getOrNull(i + 1)?.folded
            val dm = Regex("^(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?$").find(tokens[i].raw)
            when {
                dm != null && !found -> {
                    val d = dm.groupValues[1].toInt(); val m = dm.groupValues[2].toInt()
                    val y = dm.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
                    safeDate(y ?: today.year, m, d)?.let {
                        // Không có năm mà ngày rơi vào tương lai thì hiểu là năm trước.
                        date = if (y == null && it.isAfter(today)) safeDate(today.year - 1, m, d) ?: it else it
                        found = true; consumed.add(i)
                    }
                }
                f == "ngay" && next != null && next.all { it.isDigit() } && next.length <= 2 && !found -> {
                    val d = next.toInt()
                    var cand = safeDate(today.year, today.monthValue, d)
                    if (cand != null && cand.isAfter(today)) cand = safeDate(today.minusMonths(1).year, today.minusMonths(1).monthValue, d)
                    if (cand != null) { date = cand; found = true; consumed.add(i); consumed.add(i + 1) }
                }
                (f == "hom" || f in DAY_PARTS) && next != null && next in setOf("nay", "qua", "kia") -> {
                    if (!found) {
                        when {
                            next == "qua" -> date = today.minusDays(1)
                            next == "kia" && f == "hom" -> date = today.minusDays(2)
                        }
                    }
                    consumed.add(i); consumed.add(i + 1)
                    i++
                }
            }
            i++
        }
        return Result(date, consumed)
    }

    private fun safeDate(y: Int, m: Int, d: Int): LocalDate? = try { LocalDate.of(y, m, d) } catch (_: Exception) { null }
}

internal data class AmountCandidate(val value: Long, val start: Int, val end: Int, val explicit: Boolean)

/** Đọc số tiền: chữ số ("45k", "1,5tr", "45.000") lẫn chữ ("bốn lăm nghìn", "một triệu rưỡi", "hai củ"). */
internal object NumberReader {

    private sealed class Atom {
        data class Digit(val d: Int) : Atom()
        object Ten : Atom()          // "mười" = 10
        object Tens : Atom()         // "mươi" sau chữ số: ba mươi
        object Hundred : Atom()
        object Linh : Atom()         // linh / lẻ
        data class Unit(val mult: Double) : Atom()
        object Half : Atom()
        data class Num(val v: Double) : Atom()          // chữ số trần: 45, 1.5
        data class Amount(val v: Double) : Atom()       // chữ số kèm đơn vị: 45k, 1tr2
        object Currency : Atom()                        // đ, đồng, vnd
    }

    private val DIGITS = mapOf(
        "mot" to 1, "hai" to 2, "ba" to 3, "bon" to 4, "tu" to 4, "nam" to 5, "lam" to 5,
        "sau" to 6, "bay" to 7, "tam" to 8, "chin" to 9,
    )
    private val UNITS = mapOf(
        "nghin" to 1e3, "ngan" to 1e3, "k" to 1e3, "trieu" to 1e6, "tr" to 1e6, "cu" to 1e6, "ty" to 1e9,
    )
    private val CURRENCY = setOf("d", "dong", "vnd")

    private val NUM_UNIT = Regex("^(\\d+(?:[.,]\\d+)?)(k|tr|trieu|nghin|ngan|cu|ty)?$")
    private val NUM_CURRENCY = Regex("^(\\d[\\d.,]*)(d|dong|vnd)$") // 45.000đ
    private val GROUPED = Regex("^\\d{1,3}(?:[.,]\\d{3})+$")
    private val TR_DIGIT = Regex("^(\\d+)(tr|trieu|cu|m)(\\d{1,2})$") // 1tr2 = 1,2 triệu

    private fun classify(tok: ExpenseParser.Token, prev: Atom?): Atom? {
        val f = tok.folded
        TR_DIGIT.find(f)?.let {
            val whole = it.groupValues[1].toDouble()
            val frac = it.groupValues[3]
            return Atom.Amount((whole + frac.toDouble() / Math.pow(10.0, frac.length.toDouble())) * 1e6)
        }
        NUM_CURRENCY.find(f)?.let { m ->
            val inner = m.groupValues[1]
            return Atom.Amount(if (GROUPED.matches(inner)) inner.filter { c -> c.isDigit() }.toDouble() else inner.replace(',', '.').toDouble())
        }
        if (GROUPED.matches(f)) return Atom.Amount(f.filter { c -> c.isDigit() }.toDouble())
        NUM_UNIT.find(f)?.let { m ->
            val num = m.groupValues[1].replace(',', '.').toDouble()
            val unit = m.groupValues[2]
            return when {
                unit.isEmpty() -> Atom.Num(num)
                else -> Atom.Amount(num * (UNITS[unit] ?: 1.0))
            }
        }
        DIGITS[f]?.let { return Atom.Digit(it) }
        return when (f) {
            "muoi" -> if (prev is Atom.Digit) Atom.Tens else Atom.Ten
            "tram" -> Atom.Hundred
            "linh", "le" -> Atom.Linh
            "ruoi" -> Atom.Half
            in CURRENCY -> Atom.Currency
            else -> UNITS[f]?.let { Atom.Unit(it) }
        }
    }

    fun findAmounts(tokens: List<ExpenseParser.Token>, skip: Set<Int>): List<AmountCandidate> {
        val result = mutableListOf<AmountCandidate>()
        var i = 0
        while (i < tokens.size) {
            if (i in skip) { i++; continue }
            val start = i
            val atoms = mutableListOf<Atom>()
            while (i < tokens.size && i !in skip) {
                val atom = classify(tokens[i], atoms.lastOrNull()) ?: break
                // Đơn vị/rưỡi/tiền tệ chỉ có nghĩa khi đứng sau một con số; "củ cải", "ba" (bố)... đứng một mình là chữ thường.
                if ((atom is Atom.Unit || atom is Atom.Half || atom is Atom.Currency) && atoms.isEmpty()) break
                // Số kèm đơn vị (45k) luôn là một khối riêng; số trần không dính liền sau chữ số đọc bằng chữ ("từ 45" = "từ" + 45).
                val prev = atoms.lastOrNull()
                if (atom is Atom.Amount && prev != null) break
                if (atom is Atom.Num && (prev is Atom.Digit || prev is Atom.Ten || prev is Atom.Tens || prev is Atom.Hundred || prev is Atom.Linh || prev is Atom.Num)) break
                atoms.add(atom); i++
                if (atom is Atom.Amount) break
            }
            if (atoms.isEmpty()) { i = start + 1; continue }
            evaluate(atoms)?.let { (value, explicit) ->
                result.add(AmountCandidate(value, start, i - 1, explicit))
            }
        }
        return result
    }

    /** @return (số tiền đồng, có đơn vị rõ ràng) hoặc null nếu không đọc được. */
    private fun evaluate(atoms: List<Atom>): Pair<Long, Boolean>? {
        // Chữ số đơn lẻ như "lăm", "ba" (trùng với từ thường: làm, ba/bố...) không đủ để coi là tiền.
        if (atoms.size == 1 && (atoms[0] is Atom.Digit || atoms[0] is Atom.Ten || atoms[0] is Atom.Hundred || atoms[0] is Atom.Linh)) return null
        atoms.singleOrNull()?.let { if (it is Atom.Amount) return Math.round(it.v) to true }

        var total = 0.0
        var lastUnit: Double? = null
        var explicit = false
        val cur = mutableListOf<Atom>()
        for (a in atoms) {
            when (a) {
                is Atom.Amount -> { // ví dụ "1tr2" đứng cạnh các atom khác: coi như đã đủ
                    if (cur.isNotEmpty() || total != 0.0) return null
                    total = a.v; explicit = true
                }
                is Atom.Unit -> {
                    if (cur.isEmpty()) return null
                    val g = group(cur) ?: return null
                    total += g * a.mult; lastUnit = a.mult; explicit = true; cur.clear()
                }
                is Atom.Half -> {
                    if (cur.isEmpty()) {
                        val u = lastUnit ?: return null
                        total += u / 2
                    } else {
                        val g = group(cur) ?: return null
                        if (lastUnit == null && g >= 100 && g % 100 == 0.0) total += g + 50
                        else return null
                        cur.clear()
                    }
                }
                is Atom.Currency -> explicit = true
                else -> cur.add(a)
            }
        }
        if (cur.isNotEmpty()) {
            val g = group(cur) ?: return null
            val u = lastUnit
            total += if (u == null) g else when {
                g >= 100 -> g * u / 1000   // "một triệu hai trăm" = 1,2 triệu
                g < 10 -> g * u / 10       // "một triệu hai" = 1,2 triệu
                else -> g * u / 100        // "một triệu hai lăm" = 1,25 triệu
            }
        }
        if (total <= 0.0) return null
        if (!explicit && total >= 1000) explicit = true   // 45.000 / 45000 viết liền là số tiền đầy đủ
        val value = if (!explicit && total < 1000) total * 1000 else total // "ăn trưa 45" => 45.000 (thói quen nói tắt)
        return Math.round(value) to explicit
    }

    /** Đọc một nhóm 1..999 từ các atom: "ba mươi lăm", "hai trăm năm", "bốn lăm" (đọc rời từng chữ số). */
    private fun group(atoms: List<Atom>): Double? {
        atoms.singleOrNull()?.let { if (it is Atom.Num) return it.v }
        if (atoms.size >= 2 && atoms.all { it is Atom.Digit }) {
            return atoms.joinToString("") { (it as Atom.Digit).d.toString() }.toDouble()
        }
        var i = 0
        var value = 0
        fun peek() = atoms.getOrNull(i)
        val first = peek()
        if (first is Atom.Digit && atoms.getOrNull(i + 1) is Atom.Hundred) {
            value += first.d * 100; i += 2
            if (peek() is Atom.Linh) { // một trăm linh năm
                i++
                val d = peek() as? Atom.Digit ?: return null
                value += d.d; i++
                return if (i == atoms.size) value.toDouble() else null
            }
            if (i == atoms.size) return value.toDouble()
        }
        when (val p = peek()) {
            is Atom.Ten -> { value += 10; i++; (peek() as? Atom.Digit)?.let { value += it.d; i++ } }
            is Atom.Digit -> {
                if (atoms.getOrNull(i + 1) is Atom.Tens) {
                    value += p.d * 10; i += 2
                    (peek() as? Atom.Digit)?.let { value += it.d; i++ }
                } else {
                    // "hai trăm năm" = 250 (số lẻ ngầm hiểu là hàng chục); đứng riêng là hàng đơn vị.
                    value += if (value >= 100) p.d * 10 else p.d
                    i++
                }
            }
            null -> {}
            else -> return null
        }
        return if (i == atoms.size && value > 0) value.toDouble() else null
    }
}

/** Đoán loại (chi/thu) và danh mục theo từ khóa. */
internal object CategoryGuesser {

    private val INCOME_WORDS = listOf("luong", "thuong", "li xi", "lixi", "duoc tang", "nhan tien", "thu nhap", "tien lai", "hoan tien")

    private fun joined(tokens: List<ExpenseParser.Token>) = " " + tokens.joinToString(" ") { it.folded } + " "

    fun guessType(tokens: List<ExpenseParser.Token>): TransactionType {
        val t = joined(tokens)
        return if (INCOME_WORDS.any { " $it " in t }) TransactionType.INCOME else TransactionType.EXPENSE
    }

    private val EXPENSE_KEYWORDS: List<Pair<String, List<String>>> = listOf(
        // Hóa đơn đứng trước để "tiền nước", "tiền điện" không bị hiểu là đồ uống.
        "bills" to listOf("tien dien", "tien nuoc", "tien nha", "tien tro", "thue nha", "tro", "internet", "wifi", "dien thoai", "4g", "hoa don", "tien net", "phi chung cu"),
        "transport" to listOf("xang", "do xang", "grab", "gojek", "taxi", "xe bus", "bus", "buyt", "gui xe", "ve xe", "ve tau", "ve may bay", "cau duong", "xe om", "di lai", "sua xe", "rua xe"),
        "food" to listOf("an", "uong", "com", "pho", "bun", "banh", "mi", "hu tieu", "ca phe", "cafe", "cf", "tra sua", "tra", "nuoc ep", "sinh to", "bia", "nhau", "lau", "nuong", "nuoc", "nha hang", "an sang", "an trua", "an toi", "do an"),
        "entertainment" to listOf("phim", "xem phim", "game", "nap game", "netflix", "spotify", "karaoke", "du lich", "choi", "nhac", "concert", "billiards", "bida", "cinema"),
        "shopping" to listOf("mua", "sam", "quan", "ao", "giay", "dep", "sach", "giao trinh", "shopee", "lazada", "tiki", "do dung", "my pham", "tui", "balo"),
    )

    private val INCOME_KEYWORDS = listOf(
        "salary" to listOf("luong"),
        "bonus" to listOf("thuong"),
        "gift" to listOf("li xi", "lixi", "duoc tang", "qua tang"),
    )

    fun guessCategory(tokens: List<ExpenseParser.Token>, type: TransactionType, book: CategoryBook): String? {
        val t = joined(tokens)
        // 1) Tên danh mục (kể cả danh mục tự tạo) xuất hiện trong câu.
        book.forType(type).filter { it.id != "other" && it.id != "other_income" }
            .sortedByDescending { it.name.length }
            .firstOrNull { c ->
                val n = TransactionFilter.normalize(c.name)
                n.length >= 3 && " $n " in t
            }?.let { return it.id }
        // 2) Từ khóa có sẵn, chỉ nhận danh mục còn tồn tại trong sổ danh mục của người dùng.
        val table = if (type == TransactionType.INCOME) INCOME_KEYWORDS else EXPENSE_KEYWORDS
        for ((id, words) in table) {
            if (book.byId(id) != null && words.any { " $it " in t }) return id
        }
        return null
    }
}
