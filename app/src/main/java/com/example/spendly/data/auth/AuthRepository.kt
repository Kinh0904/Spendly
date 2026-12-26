package com.example.spendly.data.auth

import android.content.Context
import com.example.spendly.domain.auth.AuthValidator
import java.util.UUID

enum class AuthError {
    /** Dữ liệu không qua kiểm tra (fragment đã kiểm tra, đây là lớp bảo vệ thứ hai). */
    INVALID_INPUT,
    EMAIL_TAKEN,
    PHONE_TAKEN,
    INVALID_CREDENTIALS,
    STORAGE_FAILED,

    /** Mật khẩu hiện tại nhập sai khi đổi mật khẩu. */
    WRONG_PASSWORD,

    /** Thông tin xác minh khi đặt lại mật khẩu không khớp (không nói rõ sai ở đâu để khỏi lộ tài khoản). */
    RECOVERY_MISMATCH,
}

sealed class AuthResult {
    data class Success(val user: UserAccount) : AuthResult()
    data class Failure(val error: AuthError) : AuthResult()
}

/**
 * Đăng ký, đăng nhập và quản lý phiên, dữ liệu lưu cục bộ trên thiết bị.
 *
 * Phiên đăng nhập luôn được giữ trong bộ nhớ khi ứng dụng còn chạy; chỉ khi người dùng
 * tick "Lưu đăng nhập" thì mã tài khoản mới được ghi xuống để lần mở sau vào thẳng Trang chủ.
 */
class AuthRepository(
    private val store: AccountStore,
    private val hasher: PasswordHasher = PasswordHasher(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {

    @Volatile
    private var sessionUserId: String? = null

    /** Tạo tài khoản mới. Không tự đăng nhập: người dùng được chuyển về màn hình đăng nhập. */
    @Synchronized
    fun register(fullName: String, email: String, phone: String?, password: String): AuthResult {
        val normalizedPhone = phone?.takeIf { it.isNotBlank() }?.let(AuthValidator::normalizePhone)
        val invalid = AuthValidator.validateName(fullName) != null ||
            AuthValidator.validateEmail(email) != null ||
            AuthValidator.validateOptionalPhone(phone.orEmpty()) != null ||
            AuthValidator.validateNewPassword(password) != null
        if (invalid) return AuthResult.Failure(AuthError.INVALID_INPUT)

        val normalizedEmail = AuthValidator.normalizeEmail(email)
        val accounts = store.loadAccounts()
        if (accounts.any { it.email == normalizedEmail }) {
            return AuthResult.Failure(AuthError.EMAIL_TAKEN)
        }
        if (normalizedPhone != null && accounts.any { it.phone == normalizedPhone }) {
            return AuthResult.Failure(AuthError.PHONE_TAKEN)
        }

        val hashed = hasher.hash(password)
        val account = UserAccount(
            id = idGenerator(),
            fullName = AuthValidator.normalizeName(fullName),
            email = normalizedEmail,
            phone = normalizedPhone,
            passwordHash = hashed.hash,
            salt = hashed.salt,
            iterations = hashed.iterations,
            createdAt = clock(),
        )
        return if (store.saveAccounts(accounts + account)) {
            AuthResult.Success(account)
        } else {
            AuthResult.Failure(AuthError.STORAGE_FAILED)
        }
    }

    /**
     * Đăng nhập bằng email hoặc số điện thoại.
     * Sai tài khoản hay sai mật khẩu đều trả cùng một lỗi để không lộ tài khoản nào tồn tại.
     */
    @Synchronized
    fun login(identifier: String, password: String, remember: Boolean): AuthResult {
        val key = AuthValidator.normalizeIdentifier(identifier)
            ?: return AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        val account = store.loadAccounts().firstOrNull { it.email == key || it.phone == key }
            ?: return AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        if (!hasher.verify(password, account.passwordHash, account.salt, account.iterations)) {
            return AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        }

        sessionUserId = account.id
        store.setPersistedSessionId(if (remember) account.id else null)
        return AuthResult.Success(account)
    }

    /** Người dùng đang đăng nhập, hoặc null nếu chưa đăng nhập / tài khoản không còn tồn tại. */
    @Synchronized
    fun currentUser(): UserAccount? {
        val id = sessionUserId ?: store.getPersistedSessionId() ?: return null
        val user = store.loadAccounts().firstOrNull { it.id == id }
        if (user == null) {
            sessionUserId = null
            store.setPersistedSessionId(null)
        } else {
            sessionUserId = id
        }
        return user
    }

    /**
     * Đổi mật khẩu cho tài khoản đang đăng nhập. Phải nhập đúng mật khẩu hiện tại.
     * Mật khẩu mới được băm lại với salt mới.
     */
    @Synchronized
    fun changePassword(userId: String, currentPassword: String, newPassword: String): AuthResult {
        if (AuthValidator.validateNewPassword(newPassword) != null) {
            return AuthResult.Failure(AuthError.INVALID_INPUT)
        }
        val accounts = store.loadAccounts()
        val account = accounts.firstOrNull { it.id == userId }
            ?: return AuthResult.Failure(AuthError.INVALID_INPUT)
        if (!hasher.verify(currentPassword, account.passwordHash, account.salt, account.iterations)) {
            return AuthResult.Failure(AuthError.WRONG_PASSWORD)
        }
        return saveWithPassword(accounts, account, newPassword)
    }

    /**
     * Đặt lại mật khẩu khi quên. Ứng dụng chưa có máy chủ nên không gửi được email/SMS;
     * người dùng chứng minh là chủ tài khoản bằng email cùng số điện thoại đã đăng ký
     * (hoặc họ tên đầy đủ nếu tài khoản không có số điện thoại).
     * Mọi trường hợp sai đều trả cùng một lỗi [AuthError.RECOVERY_MISMATCH].
     */
    @Synchronized
    fun resetPassword(email: String, proof: String, newPassword: String): AuthResult {
        if (AuthValidator.validateEmail(email) != null ||
            AuthValidator.validateNewPassword(newPassword) != null
        ) {
            return AuthResult.Failure(AuthError.INVALID_INPUT)
        }
        val accounts = store.loadAccounts()
        val key = AuthValidator.normalizeEmail(email)
        val account = accounts.firstOrNull { it.email == key }
            ?: return AuthResult.Failure(AuthError.RECOVERY_MISMATCH)
        val proofOk = if (account.phone != null) {
            AuthValidator.normalizePhone(proof) == account.phone
        } else {
            AuthValidator.normalizeName(proof).equals(account.fullName, ignoreCase = true)
        }
        if (!proofOk) return AuthResult.Failure(AuthError.RECOVERY_MISMATCH)
        return saveWithPassword(accounts, account, newPassword)
    }

    /** Sửa họ tên, email, số điện thoại. Email và số điện thoại không được trùng tài khoản khác. */
    @Synchronized
    fun updateProfile(userId: String, fullName: String, email: String, phone: String?): AuthResult {
        val invalid = AuthValidator.validateName(fullName) != null ||
            AuthValidator.validateEmail(email) != null ||
            AuthValidator.validateOptionalPhone(phone.orEmpty()) != null
        if (invalid) return AuthResult.Failure(AuthError.INVALID_INPUT)

        val accounts = store.loadAccounts()
        val account = accounts.firstOrNull { it.id == userId }
            ?: return AuthResult.Failure(AuthError.INVALID_INPUT)
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        val normalizedPhone = phone?.takeIf { it.isNotBlank() }?.let(AuthValidator::normalizePhone)
        val others = accounts.filter { it.id != userId }
        if (others.any { it.email == normalizedEmail }) return AuthResult.Failure(AuthError.EMAIL_TAKEN)
        if (normalizedPhone != null && others.any { it.phone == normalizedPhone }) {
            return AuthResult.Failure(AuthError.PHONE_TAKEN)
        }

        val updated = account.copy(
            fullName = AuthValidator.normalizeName(fullName),
            email = normalizedEmail,
            phone = normalizedPhone,
        )
        return if (store.saveAccounts(accounts.map { if (it.id == userId) updated else it })) {
            AuthResult.Success(updated)
        } else {
            AuthResult.Failure(AuthError.STORAGE_FAILED)
        }
    }

    private fun saveWithPassword(accounts: List<UserAccount>, account: UserAccount, newPassword: String): AuthResult {
        val hashed = hasher.hash(newPassword)
        val updated = account.copy(passwordHash = hashed.hash, salt = hashed.salt, iterations = hashed.iterations)
        return if (store.saveAccounts(accounts.map { if (it.id == account.id) updated else it })) {
            AuthResult.Success(updated)
        } else {
            AuthResult.Failure(AuthError.STORAGE_FAILED)
        }
    }

    @Synchronized
    fun saveRemoteSession(account: UserAccount, remember: Boolean) {
        val updated = store.loadAccounts().filterNot { it.id == account.id } + account
        store.saveAccounts(updated)
        sessionUserId = account.id
        store.setPersistedSessionId(if (remember) account.id else null)
    }
    @Synchronized
    fun logout() {
        sessionUserId = null
        store.setPersistedSessionId(null)
    }
    fun activeUserId(): String = currentUser()?.id ?: GUEST_USER_ID



    companion object {
        const val GUEST_USER_ID = "guest_local"

        @Volatile
        private var instance: AuthRepository? = null

        fun getInstance(context: Context): AuthRepository =
            instance ?: synchronized(this) {
                instance ?: AuthRepository(SharedPrefsAccountStore(context)).also { instance = it }
            }
    }
}
