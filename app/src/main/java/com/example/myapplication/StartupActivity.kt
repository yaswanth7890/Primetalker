package com.example.myapplication

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle

class StartupActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs =
            getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        val identity =
            prefs.getString("identity", null)

        val refreshToken =
            prefs.getString("refresh_token", null)

        val intent =
            if (!identity.isNullOrBlank() &&
                !refreshToken.isNullOrBlank()
            ) {
                Intent(this, MainActivity::class.java)
            } else {
                Intent(this, LoginActivity::class.java)
            }

        startActivity(intent)

        finish()
    }
}