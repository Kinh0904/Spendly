package com.example.spendly.data.remote

import android.content.Context

object ReportAiConfig {
    private const val PREF_NAME = "spendly_ai_prefs"
    private const val KEY_BASE_URL = "ai_base_url"
    private const val KEY_API_KEY = "ai_api_key"

    const val DEFAULT_BASE_URL = "https://prenuptial-unsternly-myrna.ngrok-free.dev"
    const val DEFAULT_API_KEY = "spendly-dev-key-2026"

    fun getBaseUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_BASE_URL, null)?.trim().orEmpty()
        return if (saved.startsWith("https://") || saved.startsWith("http://")) {
            saved.trimEnd('/')
        } else {
            DEFAULT_BASE_URL
        }
    }

    fun getApiKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_API_KEY, null)?.trim().orEmpty()
        return saved.ifEmpty { DEFAULT_API_KEY }
    }

    fun saveConfig(context: Context, baseUrl: String, apiKey: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE_URL, baseUrl.trim().trimEnd('/'))
            .putString(KEY_API_KEY, apiKey.trim())
            .apply()
    }
}