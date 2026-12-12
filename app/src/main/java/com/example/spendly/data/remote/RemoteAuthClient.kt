package com.example.spendly.data.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.spendly.data.auth.AuthError
import com.example.spendly.data.auth.UserAccount
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class RemoteAuthClient(context: Context) {

    sealed class RemoteAuthOutcome {
        data class Success(val user: UserAccount, val accessToken: String?) : RemoteAuthOutcome()
        data class Failure(val error: AuthError, val detailMessage: String? = null) : RemoteAuthOutcome()
    }

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun register(
        fullName: String,
        email: String,
        phone: String?,
        password: String,
        onResult: (RemoteAuthOutcome) -> Unit,
    ) {
        val body = JSONObject().apply {
            put("full_name", fullName)
            put("email", email)
            put("phone", phone?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            put("password", password)
        }
        postAuth("/v1/auth/register", body, onResult)
    }

    fun login(
        identifier: String,
        password: String,
        onResult: (RemoteAuthOutcome) -> Unit,
    ) {
        val body = JSONObject().apply {
            put("identifier", identifier)
            put("password", password)
        }
        postAuth("/v1/auth/login", body, onResult)
    }

    fun resetPassword(
        email: String,
        proof: String,
        newPassword: String,
        onResult: (RemoteAuthOutcome) -> Unit,
    ) {
        val body = JSONObject().apply {
            put("email", email)
            put("proof", proof)
            put("new_password", newPassword)
        }
        postAuth("/v1/auth/reset-password", body, onResult)
    }

    private fun postAuth(
        path: String,
        payload: JSONObject,
        onResult: (RemoteAuthOutcome) -> Unit,
    ) {
        val baseUrl = ReportAiConfig.getBaseUrl(appContext)
        val apiKey = ReportAiConfig.getApiKey(appContext)

        executor.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 20_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("X-API-Key", apiKey)
                    setRequestProperty("ngrok-skip-browser-warning", "true")
                }

                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

                if (code in 200..299) {
                    val json = JSONObject(text)
                    val u = json.getJSONObject("user")
                    val account = UserAccount(
                        id = u.getString("id"),
                        fullName = u.getString("full_name"),
                        email = u.getString("email"),
                        phone = if (u.isNull("phone")) null else u.getString("phone"),
                        passwordHash = "",
                        salt = "",
                        iterations = 0,
                        createdAt = u.getLong("created_at"),
                    )
                    val token = if (json.has("access_token") && !json.isNull("access_token")) {
                        json.getString("access_token")
                    } else {
                        null
                    }
                    mainHandler.post { onResult(RemoteAuthOutcome.Success(account, token)) }
                } else {
                    val errCode = runCatching {
                        JSONObject(text).getJSONObject("detail").optString("error_code")
                    }.getOrDefault("")
                    val mapped = when (errCode) {
                        "EMAIL_TAKEN" -> AuthError.EMAIL_TAKEN
                        "PHONE_TAKEN" -> AuthError.PHONE_TAKEN
                        "INVALID_CREDENTIALS" -> AuthError.INVALID_CREDENTIALS
                        "INVALID_INPUT" -> AuthError.INVALID_INPUT
                        else -> AuthError.STORAGE_FAILED
                    }
                    mainHandler.post { onResult(RemoteAuthOutcome.Failure(mapped, "HTTP $code")) }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    onResult(RemoteAuthOutcome.Failure(AuthError.STORAGE_FAILED, e.message))
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun shutdown() {
        executor.shutdown()
    }
}