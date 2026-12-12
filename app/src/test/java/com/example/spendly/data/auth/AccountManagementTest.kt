package com.example.spendly.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeStore : AccountStore {
    var accounts: List<UserAccount> = emptyList()
    var failWrites = false
    override fun loadAccounts() = accounts
    override fun saveAccounts(accounts: List<UserAccount>): Boolean {
        if (failWrites) return false
        this.accounts = accounts
        return true
    }
    override fun getPersistedSessionId(): String? = null
    override fun setPersistedSessionId(id: String?) {}
}

class AccountManagementTest {

    private lateinit var store: FakeStore
    private lateinit var repo: AuthRepository
    private var n = 0

    @Before
    fun setUp() {
        store = FakeStore()
        n = 0
        repo = AuthRepository(store, PasswordHasher(), { 1L }, { "id-${n++}" })
        repo.register("Nguyễn Minh Kinh", "kinh@example.com", "0901234567", "matkhau123")
        repo.register("Trần Thu Hà", "ha@example.com", null, "matkhau456")
    }

    private fun failure(r: AuthResult) = (r as AuthResult.Failure).error

    // ---- đổi mật khẩu ----

    @Test
    fun changePassword_with_correct_current_password_works_and_old_one_stops_working() {
        assertTrue(repo.changePassword("id-0", "matkhau123", "matkhaumoi9") is AuthResult.Success)
        assertTrue(repo.login("kinh@example.com", "matkhaumoi9", false) is AuthResult.Success)
        assertEquals(AuthError.INVALID_CREDENTIALS, failure(repo.login("kinh@example.com", "matkhau123", false)))
    }

    @Test
    fun changePassword_rejects_wrong_current_password_and_keeps_old_one() {
        assertEquals(AuthError.WRONG_PASSWORD, failure(repo.changePassword("id-0", "saimatkhau1", "matkhaumoi9")))
        assertTrue(repo.login("kinh@example.com", "matkhau123", false) is AuthResult.Success)
    }

    @Test
    fun changePassword_rejects_weak_new_password() {
        assertEquals(AuthError.INVALID_INPUT, failure(repo.changePassword("id-0", "matkhau123", "abc")))
        assertEquals(AuthError.INVALID_INPUT, failure(repo.changePassword("id-0", "matkhau123", "chuvakhongso")))
    }

    @Test
    fun changePassword_uses_a_new_salt() {
        val before = store.accounts.first { it.id == "id-0" }
        repo.changePassword("id-0", "matkhau123", "matkhaumoi9")
        val after = store.accounts.first { it.id == "id-0" }
        assertTrue(before.salt != after.salt)
        assertTrue(before.passwordHash != after.passwordHash)
    }

    @Test
    fun changePassword_does_not_touch_other_accounts() {
        repo.changePassword("id-0", "matkhau123", "matkhaumoi9")
        assertTrue(repo.login("ha@example.com", "matkhau456", false) is AuthResult.Success)
    }

    @Test
    fun changePassword_reports_storage_failure() {
        store.failWrites = true
        assertEquals(AuthError.STORAGE_FAILED, failure(repo.changePassword("id-0", "matkhau123", "matkhaumoi9")))
    }

    // ---- quên mật khẩu ----

    @Test
    fun resetPassword_with_email_and_phone_works_even_with_phone_formatting() {
        assertTrue(repo.resetPassword("KINH@example.com", "090 123 4567", "matkhaumoi9") is AuthResult.Success)
        assertTrue(repo.login("kinh@example.com", "matkhaumoi9", false) is AuthResult.Success)
    }

    @Test
    fun resetPassword_accepts_plus84_phone() {
        assertTrue(repo.resetPassword("kinh@example.com", "+84901234567", "matkhaumoi9") is AuthResult.Success)
    }

    @Test
    fun resetPassword_for_account_without_phone_uses_full_name() {
        assertTrue(repo.resetPassword("ha@example.com", "trần thu hà", "matkhaumoi9") is AuthResult.Success)
    }

    @Test
    fun resetPassword_wrong_proof_and_unknown_email_give_the_same_error() {
        val wrongProof = failure(repo.resetPassword("kinh@example.com", "0999999999", "matkhaumoi9"))
        val unknown = failure(repo.resetPassword("khong@co.com", "0901234567", "matkhaumoi9"))
        assertEquals(AuthError.RECOVERY_MISMATCH, wrongProof)
        assertEquals(wrongProof, unknown)
        assertTrue(repo.login("kinh@example.com", "matkhau123", false) is AuthResult.Success)
    }

    @Test
    fun resetPassword_phone_account_does_not_accept_full_name_as_proof() {
        assertEquals(
            AuthError.RECOVERY_MISMATCH,
            failure(repo.resetPassword("kinh@example.com", "Nguyễn Minh Kinh", "matkhaumoi9")),
        )
    }

    @Test
    fun resetPassword_rejects_weak_password() {
        assertEquals(AuthError.INVALID_INPUT, failure(repo.resetPassword("kinh@example.com", "0901234567", "123")))
    }

    // ---- sửa hồ sơ ----

    @Test
    fun updateProfile_changes_name_email_and_phone_normalized() {
        val r = repo.updateProfile("id-0", "  Nguyễn   Kinh ", "NEW@Example.com", "+84 912 345 678")
        val user = (r as AuthResult.Success).user
        assertEquals("Nguyễn Kinh", user.fullName)
        assertEquals("new@example.com", user.email)
        assertEquals("0912345678", user.phone)
        assertTrue(repo.login("new@example.com", "matkhau123", false) is AuthResult.Success)
    }

    @Test
    fun updateProfile_can_clear_the_phone_number() {
        val user = (repo.updateProfile("id-0", "Nguyễn Minh Kinh", "kinh@example.com", "") as AuthResult.Success).user
        assertEquals(null, user.phone)
    }

    @Test
    fun updateProfile_keeping_own_email_and_phone_is_not_a_duplicate() {
        assertTrue(repo.updateProfile("id-0", "Nguyễn Kinh", "kinh@example.com", "0901234567") is AuthResult.Success)
    }

    @Test
    fun updateProfile_rejects_email_or_phone_used_by_another_account() {
        assertEquals(AuthError.EMAIL_TAKEN, failure(repo.updateProfile("id-0", "Nguyễn Kinh", "HA@example.com", null)))
        repo.updateProfile("id-1", "Trần Thu Hà", "ha@example.com", "0988888888")
        assertEquals(AuthError.PHONE_TAKEN, failure(repo.updateProfile("id-0", "Nguyễn Kinh", "kinh@example.com", "0988888888")))
    }

    @Test
    fun updateProfile_rejects_invalid_input_and_unknown_user() {
        assertEquals(AuthError.INVALID_INPUT, failure(repo.updateProfile("id-0", "A", "kinh@example.com", null)))
        assertEquals(AuthError.INVALID_INPUT, failure(repo.updateProfile("id-0", "Nguyễn Kinh", "khong-phai-email", null)))
        assertEquals(AuthError.INVALID_INPUT, failure(repo.updateProfile("id-9", "Nguyễn Kinh", "kinh@example.com", null)))
    }
}
