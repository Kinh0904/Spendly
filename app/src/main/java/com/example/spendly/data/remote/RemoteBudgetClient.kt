package com.example.spendly.data.remote

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemoteBudgetData(
    val monthlyBudget: Long?,
    val categoryLimits: Map<String, Long>,
)

object RemoteBudgetClient {

    private const val TIMEOUT_MS = 15_000

    fun fetchBudgets(context: Context, token: String): RemoteBudgetData? {
        val url = URL("${ReportAiConfig.getBaseUrl(context)}/v1/budgets")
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
            val json = JSONObject(body)

            val monthly = if (json.isNull("monthly_budget")) {
                null
            } else {
                json.optLong("monthly_budget", 0L).takeIf { it > 0L }
            }

            val limits = LinkedHashMap<String, Long>()
            val limitsObj = json.optJSONObject("category_limits")
            if (limitsObj != null) {
                val keys = limitsObj.keys()
                while (keys.hasNext()) {
                    val catId = keys.next()
                    val amount = limitsObj.optLong(catId, 0L)
                    if (amount > 0L) limits[catId] = amount
                }
            }

            RemoteBudgetData(monthlyBudget = monthly, categoryLimits = limits)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    fun pushBudgets(
        context: Context,
        token: String,
        monthlyBudget: Long?,
        categoryLimits: Map<String, Long>,
    ): Boolean {
        val url = URL("${ReportAiConfig.getBaseUrl(context)}/v1/budgets")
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
            val limitsJson = JSONObject()
            categoryLimits.forEach { (catId, amount) ->
                if (amount > 0L) limitsJson.put(catId, amount)
            }

            val payload = JSONObject().apply {
                put("monthly_budget", monthlyBudget?.takeIf { it > 0L } ?: JSONObject.NULL)
                put("category_limits", limitsJson)
            }

            conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }
}