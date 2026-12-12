package com.example.spendly.data.remote

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object AiChatHistoryStore {
    private const val PREF_NAME = "spendly_ai_prefs"
    private const val KEY_PREFIX = "chat_history_"
    private const val MAX_STORED_MESSAGES = 40

    fun load(context: Context, userId: String): List<ReportAiClient.ChatHistoryItem> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString("$KEY_PREFIX$userId", null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()

        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ReportAiClient.ChatHistoryItem(
                            role = obj.getString("role"),
                            content = obj.getString("content"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun append(context: Context, userId: String, role: String, content: String) {
        val updated = (load(context, userId) + ReportAiClient.ChatHistoryItem(role, content))
            .takeLast(MAX_STORED_MESSAGES)

        val arr = JSONArray().apply {
            updated.forEach { item ->
                put(JSONObject().apply {
                    put("role", item.role)
                    put("content", item.content)
                })
            }
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_PREFIX$userId", arr.toString())
            .apply()
    }

    fun clear(context: Context, userId: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_PREFIX$userId")
            .apply()
    }
}