package com.example.spendly.domain.receipt

import java.text.Normalizer
import java.time.LocalDate

/**
 * Kết quả đọc hóa đơn từ chữ nhận dạng (OCR). Mọi trường đều có thể null nếu không đọc được.
 * [confident] = true khi số tiền lấy từ dòng "Tổng cộng / Thanh toán"; false khi chỉ đoán số lớn nhất.
 */
data class ReceiptResult(
    val amount: Long?,
    val date: LocalDate?,
    val merchant: String?,
    val categoryId: String?,
    val confident: Boolean,
)

/**
 * Đọc số tiền tổng, ngày và tên cửa hàng từ văn bản OCR của hóa đơn (tiếng Việt hoặc tiếng Anh).
 * Chỉ là gợi ý: người dùng luôn được xem lại trong form nhập chi tiêu trước khi lưu.
 */
object ReceiptParser {

    const val MIN_AMOUNT = 1_000L
    const val MAX_AMOUNT = 999_999_999L

    // Số có dấu ngăn cách hàng nghìn (125.000 / 1,250,000) hoặc số liền từ 4 chữ số trở lên.
    private val AMOUNT = Regex("""(?<![\d.,/-])(\d{1,3}(?:[.,]\d{3})+|\d{4,9})(?![\d/-]|[.,]\d)""")
    private val DATE_DMY = Regex("""(?<!\d)(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{4}|\d{2})(?!\d)""")
    private val DATE_YMD = Regex("""(?<!\d)(\d{4})[/.\-](\d{1,2})[/.\-](\d{1,2})(?!\d)""")

    private val STRONG_TOTAL = listOf("tong thanh toan", "tong cong", "grand total", "total due", "amount due", "tong so tien")
    private val MEDIUM_TOTAL = listOf("tong tien", "total", "thanh toan", "tong")
    private val WEAK_TOTAL = listOf("thanh tien")
    private val NOT_TOTAL = listOf(
        "khach dua", "tien thua", "tra lai", "change", "cash", "tien mat", "giam gia", "discount",
        "vat", "thue", "tax", "so luong", "don gia", "diem", "point", "tel", "sdt", "hotline", "dt:", "mst",
    )
    private val NOT_MERCHANT = listOf(
        "hoa don", "bill", "receipt", "dia chi", "address", "tel", "sdt", "mst", "ma so thue", "www", "http", "@", "phieu",
    )

    private val CATEGORY_KEYWORDS: List<Pair<String, List<String>>> = listOf(
        "transport" to listOf("grab", "gojek", "xanh sm", "taxi", "xang", "petrolimex", "gui xe", "parking", "ve xe", "bus"),
        "bills" to listOf("dien luc", "tien dien", "tien nuoc", "internet", "viettel", "vnpt", "fpt", "mobifone", "vinaphone", "hoc phi", "nha thuoc", "pharmacity", "long chau", "benh vien", "phong kham"),
        "entertainment" to listOf("cgv", "lotte cinema", "galaxy cinema", "rap phim", "karaoke", "game", "netflix", "spotify"),
        "food" to listOf(
            "cafe", "coffee", "ca phe", "tra sua", "nha hang", "quan an", "restaurant", "pho ", "bun ", "com ", "banh", "pizza",
            "highlands", "starbucks", "kfc", "lotteria", "phuc long", "the coffee house", "burger", "an uong", "tra ",
        ),
        "shopping" to listOf("winmart", "vinmart", "co.op", "coopmart", "bach hoa xanh", "circle k", "familymart", "ministop", "lotte mart", "big c", "go!", "aeon", "sieu thi", "mart", "shop", "store", "uniqlo"),
    )

    fun parse(text: String, today: LocalDate): ReceiptResult {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ReceiptResult(null, null, null, null, false)
        val folded = lines.map(::fold)
        val (amount, confident) = findAmount(lines, folded)
        return ReceiptResult(
            amount = amount,
            date = findDate(text, today),
            merchant = findMerchant(lines, folded),
            categoryId = guessCategory(folded.joinToString("\n")),
            confident = confident,
        )
    }

    /** Chữ thường, bỏ dấu tiếng Việt để so khớp từ khóa. */
    internal fun fold(raw: String): String {
        val noMarks = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return noMarks.replace('đ', 'd')
    }

    internal fun amountsIn(line: String): List<Long> =
        AMOUNT.findAll(line).mapNotNull { toAmount(it.groupValues[1]) }.toList()

    private fun toAmount(token: String): Long? {
        val value = token.filter { it.isDigit() }.toLongOrNull() ?: return null
        return value.takeIf { it in MIN_AMOUNT..MAX_AMOUNT }
    }

    private fun scoreOf(folded: String): Int = when {
        STRONG_TOTAL.any { it in folded } -> 3
        MEDIUM_TOTAL.any { it in folded } -> 2
        WEAK_TOTAL.any { it in folded } -> 1
        else -> 0
    }

    private fun findAmount(lines: List<String>, folded: List<String>): Pair<Long?, Boolean> {
        var best: Long? = null
        var bestScore = 0
        for (i in lines.indices) {
            val score = scoreOf(folded[i])
            if (score == 0 || NOT_TOTAL.any { it in folded[i] }) continue
            // Số tiền nằm cùng dòng; nếu OCR tách nhãn và số ra hai dòng thì lấy dòng ngay sau.
            val here = amountsIn(lines[i])
            val found = here.lastOrNull()
                ?: lines.getOrNull(i + 1)?.takeIf { next -> scoreOf(folded[i + 1]) == 0 }?.let(::amountsIn)?.lastOrNull()
            if (found != null && score >= bestScore) { // >= : khi bằng điểm, lấy dòng nằm sau (tổng nằm cuối hóa đơn)
                best = found
                bestScore = score
            }
        }
        if (best != null) return best to true

        // Không có dòng "Tổng": đoán số lớn nhất ở những dòng không phải thuế/tiền thừa/số điện thoại.
        val guess = lines.indices
            .filter { i -> NOT_TOTAL.none { it in folded[i] } && !DATE_DMY.containsMatchIn(lines[i]) }
            .flatMap { amountsIn(lines[it]) }
            .maxOrNull()
        return guess to false
    }

    private fun findDate(text: String, today: LocalDate): LocalDate? {
        val earliest = today.minusYears(3)
        val candidates = ArrayList<LocalDate>()
        DATE_DMY.findAll(text).forEach { m ->
            val day = m.groupValues[1].toInt()
            val month = m.groupValues[2].toInt()
            var year = m.groupValues[3].toInt()
            if (m.groupValues[3].length == 2) year += 2000
            candidates.addIfValid(year, month, day)
        }
        DATE_YMD.findAll(text).forEach { m ->
            candidates.addIfValid(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        // Ngày hợp lý: không ở tương lai và không quá 3 năm trước; nếu có nhiều thì lấy ngày xuất hiện đầu tiên.
        return candidates.firstOrNull { it <= today && it >= earliest }
    }

    private fun MutableList<LocalDate>.addIfValid(year: Int, month: Int, day: Int) {
        try {
            add(LocalDate.of(year, month, day))
        } catch (e: Exception) {
            // ngày không tồn tại (ví dụ 31/02) -> bỏ qua
        }
    }

    private fun findMerchant(lines: List<String>, folded: List<String>): String? {
        for (i in lines.take(6).indices) {
            val line = lines[i]
            val letters = line.count { it.isLetter() }
            val digits = line.count { it.isDigit() }
            if (letters < 3 || digits > letters) continue
            if (NOT_MERCHANT.any { it in folded[i] }) continue
            return line.take(40).trim()
        }
        return null
    }

    private fun guessCategory(foldedText: String): String? {
        val padded = " $foldedText "
        return CATEGORY_KEYWORDS.firstOrNull { (_, words) -> words.any { it in padded } }?.first
    }
}
