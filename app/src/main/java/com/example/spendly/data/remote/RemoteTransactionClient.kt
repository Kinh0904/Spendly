package com.example.spendly.data.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.Worth
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.Executors

class RemoteTransactionClient(context: Context) {

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun fetchAll(onResult: (List<Transaction>?) -> Unit) {
        val token = RemoteSessionStore.getToken(appContext)
        if (token.isNullOrBlank()) {
            mainHandler.post { onResult(null) }
            return
        }
        executor.execute {
            val res = request("GET", "/v1/transactions", token, null)
            val list = res?.let { parseTransactionList(it) }
            mainHandler.post { onResult(list) }
        }
    }

    fun syncBatch(transactions: List<Transaction>, onResult: (List<Transaction>?) -> Unit) {
        val token = RemoteSessionStore.getToken(appContext)
        if (token.isNullOrBlank()) {
            mainHandler.post { onResult(null) }
            return
        }
        executor.execute {
            val arr = JSONArray().apply {
                transactions.forEach { put(toJson(it)) }
            }
            val body = JSONObject().put("transactions", arr)
            val res = request("POST", "/v1/transactions/sync", token, body)
            val list = res?.let { parseTransactionList(it) }
            mainHandler.post { onResult(list) }
        }
    }

    fun create(tx: Transaction, onCreated: (Long?) -> Unit) {
        val token = RemoteSessionStore.getToken(appContext) ?: return
        executor.execute {
            val res = request("POST", "/v1/transactions", token, toJson(tx))
            val serverId = res?.optJSONObject("transaction")?.optLong("id", -1L)?.takeIf { it > 0L }
            onCreated(serverId)
        }
    }

    fun update(tx: Transaction) {
        val token = RemoteSessionStore.getToken(appContext) ?: return
        executor.execute {
            request("PUT", "/v1/transactions/${tx.id}", token, toJson(tx))
        }
    }

    fun delete(txId: Long) {
        val token = RemoteSessionStore.getToken(appContext) ?: return
        executor.execute {
            request("DELETE", "/v1/transactions/$txId", token, null)
        }
    }

    private fun toJson(tx: Transaction) = JSONObject().apply {
        put("type", tx.type.dbValue)
        put("amount", tx.amount)
        put("category_id", tx.categoryId)
        put("title", tx.title)
        put("note", tx.note)
        put("date_epoch_day", tx.date.toEpochDay())
        put("worth", tx.worth.dbValue)
        put("worth_reasons", tx.worthReasons)
    }

    private fun parseTransactionList(json: JSONObject): List<Transaction> {
        val arr = json.optJSONArray("transactions") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    Transaction(
                        id = o.getLong("id"),
                        userId = o.getString("user_id"),
                        type = TransactionType.fromDb(o.getString("type")),
                        amount = o.getLong("amount"),
                        categoryId = o.getString("category_id"),
                        title = o.getString("title"),
                        note = o.optString("note", ""),
                        date = LocalDate.ofEpochDay(o.getLong("date_epoch_day")),
                        worth = Worth.fromDb(o.optString("worth", "none")),
                        worthReasons = o.optString("worth_reasons", ""),
                    ),
                )
            }
        }
    }

    private fun request(
        method: String,
        path: String,
        token: String,
        payload: JSONObject?,
    ): JSONObject? {
        val baseUrl = ReportAiConfig.getBaseUrl(appContext)
        val apiKey = ReportAiConfig.getApiKey(appContext)
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("X-API-Key", apiKey)
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("ngrok-skip-browser-warning", "true")
                if (payload != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
            }
            if (payload != null) {
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(text)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}