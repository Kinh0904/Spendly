package com.example.spendly.data.remote

import android.content.Context

object RemoteSessionStore {
    private const val PREF_NAME = "spendly_ai_prefs"
    private const val KEY_ACCESS_TOKEN = "server_access_token"

    fun saveToken(context: Context, token: String?) {
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .apply {
                if (token.isNullOrBlank()) remove(KEY_ACCESS_TOKEN) else putString(KEY_ACCESS_TOKEN, token)
            }
            .apply()
    }

    fun getToken(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACCESS_TOKEN, null)

    fun isLoggedIn(context: Context): Boolean = !getToken(context).isNullOrBlank()
}