package com.example.spendly.data.remote

import android.content.Context
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TxCategory
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object RemoteCategoryClient {

    private const val TIMEOUT_MS = 15_000

    fun fetchCategories(context: Context, token: String): List<TxCategory>? {
        val url = URL("${ReportAiConfig.getBaseUrl(context)}/v1/categories")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("X-API-Key", ReportAiConfig.getApiKey(context))
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("ngrok-skip-browser-warning", "true")
        }

        return try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).optJSONArray("categories") ?: return emptyList()
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TxCategory(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    type = TransactionType.fromDb(o.getString("type")),
                    colorHex = o.getString("color"),
                    emoji = o.optString("emoji", ""),
                )
            }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    fun pushCategories(context: Context, token: String, categories: List<TxCategory>): Boolean {
        val url = URL("${ReportAiConfig.getBaseUrl(context)}/v1/categories")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-API-Key", ReportAiConfig.getApiKey(context))
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("ngrok-skip-browser-warning", "true")
        }

        return try {
            val arr = JSONArray()
            for (c in categories) {
                arr.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("type", c.type.dbValue)
                        .put("color", c.colorHex)
                        .put("emoji", c.emoji),
                )
            }
            val payload = JSONObject().put("categories", arr)
            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }

    fun resetCategories(context: Context, token: String): Boolean {
        val url = URL("${ReportAiConfig.getBaseUrl(context)}/v1/categories")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("X-API-Key", ReportAiConfig.getApiKey(context))
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("ngrok-skip-browser-warning", "true")
        }

        return try {
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }
}