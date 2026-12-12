package com.example.spendly.domain.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReceiptParserTest {

    private val today = LocalDate.of(2026, 12, 12)

    private fun parse(text: String) = ReceiptParser.parse(text.trimIndent(), today)

    @Test
    fun coffee_shop_receipt_vietnamese() {
        val r = parse(
            """
            HIGHLANDS COFFEE
            Đ/c: 12 Nguyễn Văn Linh, Đà Nẵng
            HÓA ĐƠN THANH TOÁN
            Ngày: 05/12/2026 14:32
            Cà phê sữa đá   2   90.000
            Bánh mì que     1   25.000
            Tổng cộng       115.000
            Tiền khách đưa  200.000
            Tiền thừa       85.000
            """,
        )
        assertEquals(115_000L, r.amount)
        assertTrue(r.confident)
        assertEquals(LocalDate.of(2026, 12, 5), r.date)
        assertEquals("HIGHLANDS COFFEE", r.merchant)
        assertEquals("food", r.categoryId)
    }

    @Test
    fun total_wins_over_larger_cash_and_over_tax_lines() {
        val r = parse(
            """
            WINMART
            Sữa tươi   35.000
            Gạo        180.000
            VAT 8%     17.200
            Thanh toán 232.200
            Tiền mặt   500.000
            """,
        )
        assertEquals(232_200L, r.amount)
        assertEquals("shopping", r.categoryId)
    }

    @Test
    fun english_total_with_comma_thousands() {
        val r = parse(
            """
            Starbucks Reserve
            Subtotal 118,000
            Total 129,800
            """,
        )
        assertEquals(129_800L, r.amount)
        assertEquals("food", r.categoryId)
    }

    @Test
    fun label_and_value_on_separate_lines() {
        val r = parse(
            """
            Cửa hàng Minh Anh
            TỔNG CỘNG
            86.500đ
            """,
        )
        assertEquals(86_500L, r.amount)
        assertTrue(r.confident)
    }

    @Test
    fun last_total_line_is_used_when_there_are_several_of_same_strength() {
        val r = parse(
            """
            Quán A
            Tổng cộng 90.000
            Giảm giá 10.000
            Tổng cộng 80.000
            """,
        )
        assertEquals(80_000L, r.amount)
    }

    @Test
    fun strong_total_beats_weak_line_total_even_if_weak_is_later() {
        val r = parse(
            """
            Shop X
            Tổng cộng 150.000
            Thành tiền 150.000
            Điểm tích lũy 1.500
            """,
        )
        assertEquals(150_000L, r.amount)
    }

    @Test
    fun without_total_keyword_guesses_largest_amount_and_flags_low_confidence() {
        val r = parse(
            """
            Tiệm tạp hóa
            Nước suối 12.000
            Mì gói 45.000
            """,
        )
        assertEquals(45_000L, r.amount)
        assertFalse(r.confident)
    }

    @Test
    fun phone_numbers_and_dates_are_not_amounts() {
        val r = parse(
            """
            Quán Cơm Tấm
            SĐT: 0905123456
            Ngày 03/12/2026
            """,
        )
        assertNull(r.amount)
    }

    @Test
    fun nothing_readable_gives_empty_result() {
        val r = ReceiptParser.parse("", today)
        assertNull(r.amount)
        assertNull(r.date)
        assertNull(r.merchant)
        assertFalse(r.confident)
        assertNull(ReceiptParser.parse("   \n  \n", today).amount)
    }

    // ---- ngày ----

    @Test
    fun date_formats() {
        assertEquals(LocalDate.of(2026, 3, 7), parse("Shop\n07-03-2026").date)
        assertEquals(LocalDate.of(2026, 3, 7), parse("Shop\n7.3.26").date)
        assertEquals(LocalDate.of(2026, 3, 7), parse("Shop\n2026/03/07 10:00").date)
    }

    @Test
    fun invalid_future_or_ancient_dates_are_ignored() {
        assertNull(parse("Shop\n31/02/2026").date)
        assertNull(parse("Shop\n25/12/2026").date) // sau hôm nay
        assertNull(parse("Shop\n01/01/2019").date) // quá 3 năm
    }

    @Test
    fun first_valid_date_is_used() {
        assertEquals(LocalDate.of(2026, 11, 20), parse("Shop\nNgày in 20/11/2026\nHạn dùng 20/11/2027").date)
    }

    // ---- tên cửa hàng, danh mục ----

    @Test
    fun merchant_skips_receipt_title_address_and_number_lines() {
        val r = parse(
            """
            HÓA ĐƠN BÁN HÀNG
            MST: 0301234567
            0905 123 456
            Siêu thị Bách Hóa Xanh
            Tổng cộng 55.000
            """,
        )
        assertEquals("Siêu thị Bách Hóa Xanh", r.merchant)
        assertEquals("shopping", r.categoryId)
    }

    @Test
    fun category_guesses() {
        assertEquals("transport", parse("Grab\nTổng cộng 45.000").categoryId)
        assertEquals("transport", parse("Petrolimex\nTổng cộng 200.000").categoryId)
        assertEquals("entertainment", parse("CGV Cinemas\nTổng cộng 180.000").categoryId)
        assertEquals("bills", parse("Tiền điện tháng 11\nTổng cộng 650.000").categoryId)
        assertNull(parse("Cửa hàng ABC\nTổng cộng 50.000").categoryId)
    }

    @Test
    fun amount_limits() {
        assertEquals(emptyList<Long>(), ReceiptParser.amountsIn("Số 999"))
        assertEquals(listOf(1_250_000L), ReceiptParser.amountsIn("Tổng 1.250.000đ"))
        assertEquals(listOf(1_250_000L), ReceiptParser.amountsIn("Total 1,250,000"))
        assertEquals(emptyList<Long>(), ReceiptParser.amountsIn("0905123456")) // 10 chữ số liền
    }
}
