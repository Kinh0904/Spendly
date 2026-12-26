package com.example.spendly.data.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class ReportAiClient(context: Context) {

    data class ChatHistoryItem(
        val role: String,
        val content: String
    )

    interface Callback {
        fun onSuccess(answer: String)
        fun onError(message: String)
        fun onQuotaExceeded(message: String) {}
    }

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun askReport(
        userId: String,
        question: String,
        reportData: JSONObject,
        history: List<ChatHistoryItem> = emptyList(),
        isGuest: Boolean = false,
        callback: Callback
    ) {
        val baseUrl = ReportAiConfig.getBaseUrl(appContext)
        val apiKey = ReportAiConfig.getApiKey(appContext)
        val token = RemoteSessionStore.getToken(appContext)
        val deviceId = if (isGuest) AiGuestQuotaStore.getOrCreateDeviceId(appContext) else null

        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("$baseUrl/v1/report/ask")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 180_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("X-API-Key", apiKey)
                    setRequestProperty("ngrok-skip-browser-warning", "true")
                    if (!isGuest && !token.isNullOrBlank()) {
                        setRequestProperty("Authorization", "Bearer $token")
                    }
                    if (!deviceId.isNullOrBlank()) {
                        setRequestProperty("X-Device-Id", deviceId)
                    }
                }

                val historyArray = JSONArray().apply {
                    history.takeLast(6).forEach { item ->
                        put(JSONObject().apply {
                            put("role", item.role)
                            put("content", item.content)
                        })
                    }
                }

                val payload = JSONObject().apply {
                    put("user_id", userId)
                    put("question", question)
                    put("report_data", reportData)
                    put("history", historyArray)
                }

                connection.outputStream.use { os ->
                    os.write(payload.toString().toByteArray(Charsets.UTF_8))
                }

                val statusCode = connection.responseCode
                val stream = if (statusCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

                when {
                    statusCode in 200..299 -> {
                        val answer = JSONObject(responseText).getString("answer")
                        mainHandler.post { callback.onSuccess(answer) }
                    }
                    statusCode == 403 || statusCode == 429 -> {
                        mainHandler.post {
                            callback.onQuotaExceeded("Bạn đã dùng hết lượt AI miễn phí.")
                        }
                    }
                    else -> {
                        mainHandler.post { callback.onError("Lỗi server ($statusCode): $responseText") }
                    }
                }
            } catch (e: Exception) {
                mainHandler.post { callback.onError(e.message ?: "Không kết nối được AI server") }
            } finally {
                connection?.disconnect()
            }
        }
    }

    fun shutdown() {
        executor.shutdown()
    }
}