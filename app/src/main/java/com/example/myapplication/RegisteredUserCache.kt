package com.example.myapplication

import android.content.Context

object RegisteredUserCache {

    private const val PREF_NAME = "registered_users_cache"
    private const val KEY_USERS = "users"

    fun save(context: Context, users: Set<String>) {

        context.getSharedPreferences(
            PREF_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putStringSet(KEY_USERS, users)
            .apply()
    }

    fun get(context: Context): Set<String> {

        return context
            .getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
            )
            .getStringSet(KEY_USERS, emptySet()) ?: emptySet()

    }

    fun isRegistered(
        context: Context,
        identity: String
    ): Boolean {

        return get(context).contains(
            PhoneUtils.normalizeIdentity(identity)
        )

    }

    fun clear(context: Context) {

        context.getSharedPreferences(
            PREF_NAME,
            Context.MODE_PRIVATE
        ).edit().clear().apply()

    }

}