package com.example.myapplication
import com.primetalker.app.R

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.NotificationCompat
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

class IncomingCallService : Service() {

    private var ringtone: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var timeoutRunnable: Runnable? = null
    private val timeoutHandler = Handler(Looper.getMainLooper())
    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        Log.e(
            "CALL_TRACE",
            "STEP-9 IncomingCallService Started"
        )

        val caller = intent?.getStringExtra("from") ?: "Unknown"
        val isVideo = intent?.getBooleanExtra("kind", false) ?: false

        // 🔥 MUST start foreground immediately (Android 12+ requirement)
        try {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

                startForeground(
                    9002,
                    buildNotification(caller, isVideo)
                )
            }

        } catch (e: Exception) {

            android.util.Log.e(
                "IncomingCallService",
                "Foreground blocked: ${e.message}"
            )

            stopSelf()

            return START_NOT_STICKY
        }

        if (CallStateManager.state != CallStateManager.State.INCOMING){
            stopSelf()
            return START_NOT_STICKY
        }



        if (CallStateManager.isCallEnded) {
            stopSelf()
            return START_NOT_STICKY
        }

        startRingtone()
        startVibration()

// ⏱️ AUTO END CALL AFTER 30s IF NOT ANSWERED
        timeoutRunnable = Runnable {

            if (CallStateManager.state == CallStateManager.State.INCOMING &&
                CallStateManager.currentCall == null &&
                !CallStateManager.isCallEnded) {

                android.util.Log.e("CALL_TIMEOUT", "❌ Missed call → auto ending")
                val callerNumber = CallStateManager.caller ?: "Unknown"

                val callerName =
                    PhoneUtils.getDisplayName(
                        this,
                        callerNumber
                    )

                val isVideo =
                    CallStateManager.isVideoCall
                CallStateManager.endCall(this)

                MissedCallManager.onMissedCall(
                    context = this,
                    callerNumber = callerNumber,
                    isVideo = isVideo
                )
                notifyBackendEndCallSafely()
                val i = Intent("ACTION_FORCE_END_CALL").apply {
                    putExtra("reason", "timeout")
                    `package` = packageName
                }

                // 🔥 1. Cancel notifications immediately
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(9999)   // incoming call
                nm.cancel(9002)   // service notification

// 🔥 2. Send broadcast FIRST
                sendBroadcast(i)

// 🔥 3. Stop service
                stopSelf()

            }
        }

        timeoutHandler.postDelayed(timeoutRunnable!!, 30000)

        // 🛑 Safety: cancel timeout if state changes
        if (CallStateManager.state != CallStateManager.State.INCOMING) {
            timeoutHandler.removeCallbacksAndMessages(null)
        }
        return START_STICKY
    }

    private fun buildNotification(caller: String, isVideo: Boolean): Notification {

        return NotificationCompat.Builder(this, "incoming_call_channel")
            .setSmallIcon(R.drawable.call_img)
            .setContentTitle("")
            .setContentText("")
            .setSilent(true)
            .setOngoing(true)
            .build()
    }



    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                "incoming_call_channel",
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            )
            ch.lightColor = Color.GREEN
            ch.enableLights(true)
            ch.enableVibration(true)

            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(ch)
        }
    }


    private fun startRingtone() {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

            audioManager.mode = AudioManager.MODE_NORMAL
            audioManager.isSpeakerphoneOn = false

            ringtone = MediaPlayer()
            ringtone?.setAudioStreamType(AudioManager.STREAM_RING)
            ringtone?.setDataSource(this, android.provider.Settings.System.DEFAULT_RINGTONE_URI)
            ringtone?.isLooping = true
            ringtone?.prepare()
            ringtone?.start()

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun startVibration() {
        vibrator = getSystemService(Vibrator::class.java)
        val pattern = longArrayOf(0, 800, 800)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }


    private fun notifyBackendEndCallSafely() {
        try {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val identity = prefs.getString("identity", "") ?: ""


            val fromIdentity = prefs.getString("identity", "") ?: ""
            val toIdentity = CallStateManager.caller ?: ""

            val json = org.json.JSONObject().apply {
                put("fromIdentity", fromIdentity)
                put("toIdentity", toIdentity)
            }

            val client = okhttp3.OkHttpClient()
            val body = json.toString()
                .toRequestBody("application/json".toMediaType())

            val request = okhttp3.Request.Builder()
                .url("${NetworkConfig.BASE_URL}/end-call")
                .post(body)
                .build()

            client.newCall(request).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {}
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    response.close()
                }
            })

        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        try { ringtone?.stop(); ringtone?.release() } catch (_: Exception) {}
        try { vibrator?.cancel() } catch (_: Exception) {}
        timeoutHandler.removeCallbacksAndMessages(null)
        timeoutRunnable?.let {
            timeoutHandler.removeCallbacks(it)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}