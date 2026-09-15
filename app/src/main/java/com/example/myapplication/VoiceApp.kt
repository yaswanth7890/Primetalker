package com.example.myapplication

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.myapplication.db.DbProvider
import com.google.firebase.messaging.FirebaseMessaging
import com.twilio.voice.LogLevel
import com.twilio.voice.RegistrationException
import com.twilio.voice.RegistrationListener
import com.twilio.voice.Voice
import okhttp3.*
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import androidx.work.*
import com.google.firebase.messaging.BuildConfig
import java.util.concurrent.TimeUnit
class VoiceApp : Application() {
    private val registering = AtomicBoolean(false)
    private var lastIdentity: String = ""
    private var lastFCM: String = ""

    private val PREF_ACCESS_TOKEN = "twilio_access_token"

    var isTwilioReady = false

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }
    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) {
            Voice.setLogLevel(LogLevel.ALL)
        } else {
            Voice.setLogLevel(LogLevel.ERROR)
        }

        DbProvider.init(this)
        startPendingWorker()
        startTwilioRegistrationWorker()

        val prefs =
            getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        var identity =
            prefs.getString("identity", null)

        val refreshToken =
            prefs.getString("refresh_token", null)

        if (identity.isNullOrBlank() ||
            refreshToken.isNullOrBlank()
        ) {
            Log.w(
                "VoiceApp",
                "⚠️ No active login credentials. Skipping Twilio auto-register"
            )
            return
        }

        // Clean digits only
        identity = identity.replace("\\D".toRegex(), "")

        Log.d("VoiceApp", "📱 Auto-registering Twilio Voice for identity=$identity")

        Handler(Looper.getMainLooper()).postDelayed({
            registerTwilioVoice(
                identity!!,
                force = true
            )
        }, 1500)
    }


    private fun startPendingWorker() {

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request =
            PeriodicWorkRequestBuilder<PendingMessageWorker>(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(
                "pendingMessages",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
    }


    private fun startTwilioRegistrationWorker() {

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request =
            PeriodicWorkRequestBuilder<TwilioRegistrationWorker>(
                30,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(
                TWILIO_REFRESH_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
    }


    class TwilioRegistrationWorker(
        context: Context,
        params: WorkerParameters
    ) : Worker(context, params) {

        override fun doWork(): Result {

            val prefs =
                applicationContext.getSharedPreferences(
                    "app_prefs",
                    Context.MODE_PRIVATE
                )

            val identity =
                prefs.getString("identity", null)
                    ?.replace("\\D".toRegex(), "")

            val refreshToken =
                prefs.getString("refresh_token", null)

            if (identity.isNullOrBlank() || refreshToken.isNullOrBlank()) {
                return Result.success()
            }

            val app = applicationContext as VoiceApp

            app.registerTwilioVoice(
                rawIdentity = identity,
                force = true
            )

            return Result.success()
        }
    }


    companion object {
        private var currentToken: String? = null
        private const val TWILIO_REFRESH_WORK = "twilio_voice_registration_refresh"
        fun setCurrentToken(token: String) { currentToken = token }
        fun getCurrentToken(): String = currentToken ?: ""


    }

    private fun isInternetAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun registerTwilioVoice(
        rawIdentity: String,
        force: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null) {
        if (!isInternetAvailable()) {
            Log.w("VoiceApp", "⚠️ No internet, skipping Twilio registration")
            onDone?.invoke(false)
            return
        }
        val identity = rawIdentity.replace("\\D".toRegex(), "")

        // BLOCK duplicate attempts
        if (!force &&
            lastIdentity.isNotEmpty() &&
            lastIdentity == identity
        ) {
            Log.w("VoiceApp", "⏳ Already registered for $identity – ignoring")
            onDone?.invoke(true)
            return
        }

        if (!registering.compareAndSet(false, true)) {
            Log.w("VoiceApp", "⏳ Registration already running – ignoring")
            onDone?.invoke(false)
            return
        }

        Log.d("VoiceApp", "🔗 Registering Twilio for identity=$identity")

        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)


        val url = "${NetworkConfig.BASE_URL}/voice-token?identity=$identity"

        client.newCall(Request.Builder().url(url).get().build())
            .enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    Log.e("VoiceApp", "❌ Backend down")

                    isTwilioReady = false

                    Handler(Looper.getMainLooper()).post {

                        if (AppVisibility.isForeground(this@VoiceApp)) {

                            Toast.makeText(
                                this@VoiceApp,
                                "Server offline - Calls disabled",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    registering.set(false)
                    onDone?.invoke(false)
                }

                override fun onResponse(call: Call, response: Response) {

                    val bodyString = response.body?.string().orEmpty()

                    // 🔥 IMPORTANT: Check response validity
                    if (!response.isSuccessful || !bodyString.trim().startsWith("{")) {

                        Log.e("VoiceApp", "❌ Invalid backend response (server down)")

                        isTwilioReady = false

                        Handler(Looper.getMainLooper()).post {

                            if (AppVisibility.isForeground(this@VoiceApp)) {

                                Toast.makeText(
                                    this@VoiceApp,
                                    "Server offline - Calls disabled",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        registering.set(false)
                        onDone?.invoke(false)
                        return
                    }

                    try {
                        val token = JSONObject(bodyString).optString("token")

                        if (token.isBlank()) {
                            Log.e("VoiceApp", "❌ Empty token")
                            registering.set(false)
                            onDone?.invoke(false)
                            return
                        }

                        FirebaseMessaging.getInstance().token.addOnSuccessListener { fcm ->

                            if (!force &&
                                lastIdentity == identity &&
                                lastFCM == fcm
                            ) {
                                Log.d("VoiceApp", "🔁 Already registered")
                                registering.set(false)
                                onDone?.invoke(true)
                                return@addOnSuccessListener
                            }

                            Voice.register(
                                token,
                                Voice.RegistrationChannel.FCM,
                                fcm,
                                object : RegistrationListener {

                                    override fun onRegistered(accessToken: String, fcmToken: String) {
                                        Log.d("VoiceApp", "✅ Twilio Registered")

                                        currentToken = accessToken
                                        lastIdentity = identity
                                        lastFCM = fcm

                                        prefs.edit()
                                            .putString(PREF_ACCESS_TOKEN, accessToken)
                                            .apply()

                                        isTwilioReady = true
                                        registering.set(false)
                                        onDone?.invoke(true)
                                    }

                                    override fun onError(
                                        error: RegistrationException,
                                        accessToken: String,
                                        fcmToken: String
                                    ) {
                                        Log.e("VoiceApp", "❌ Twilio failed: ${error.message}")
                                        registering.set(false)
                                        onDone?.invoke(false)
                                    }
                                }
                            )
                        }

                    } catch (e: Exception) {
                        Log.e("VoiceApp", "❌ JSON parse failed")

                        isTwilioReady = false

                        Handler(Looper.getMainLooper()).post {

                            if (AppVisibility.isForeground(this@VoiceApp)) {

                                Toast.makeText(
                                    this@VoiceApp,
                                    "Server offline - Calls disabled",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        registering.set(false)
                        onDone?.invoke(false)
                    }
                }
            })
    }



}