package com.example.myapplication
import com.primetalker.app.R
import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.LinearLayout

import android.widget.FrameLayout
import android.widget.ImageButton

import android.widget.TextView
import android.widget.Toast
import android.widget.ToggleButton
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.twilio.video.*
import com.twilio.voice.Call as VoiceCall
import com.twilio.voice.CallException
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean


import android.content.Context.RECEIVER_NOT_EXPORTED
import android.content.Context.RECEIVER_EXPORTED
import android.media.AudioFocusRequest
import android.util.Base64
import java.io.File
import android.media.MediaPlayer
import android.os.Build
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.core.view.WindowCompat


private lateinit var audioManager: AudioManager
private var focusRequest: AudioFocusRequest? = null



class CallScreenActivity : AppCompatActivity() {

    // UI
    private lateinit var txtCallerName: TextView
    private lateinit var txtCallTimer: TextView
    private lateinit var btnEndCall: ImageButton
    private lateinit var btnMute: ImageButton
    private lateinit var btnSpeaker: ImageButton
    private lateinit var btnUpgradeToVideo: ImageButton
    private lateinit var controlLayout: LinearLayout
    private lateinit var remoteContainer: FrameLayout
    private lateinit var localContainer: FrameLayout

    private lateinit var recyclerCaptions: androidx.recyclerview.widget.RecyclerView
    private lateinit var captionAdapter: LiveCaptionAdapter
    private val captionList = mutableListOf<LiveCaption>()



    // Twilio Video Views (created at runtime)
    private lateinit var remoteVideoView: VideoView
    private lateinit var localVideoView: VideoView

    // State
    private var mode = CallMode.PSTN_AUDIO

    // Voice (Twilio Voice SDK)
    private var voiceCall: VoiceCall? = null


    // Video
    private var room: Room? = null
    private var localAudio: LocalAudioTrack? = null
    private var localVideo: LocalVideoTrack? = null
    private var videoCapturer: VideoCapturer? = null


    private lateinit var toggleCaptions: ToggleButton
    private var captionsEnabled = true

    // Timer / notification sync
    private var timer: CountDownTimer? = null
    private var elapsed = 0L
    private var cleanedNumber = ""
    private val running = AtomicBoolean(false)

    // Permissions
    private val REQ_PERMS = 101
    private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)


    private val prefs by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }







    companion object {
        var isActive = false
        var isRunning = false
    }

    // Broadcast receivers
    private val endCallReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {

            val reason = intent?.getStringExtra("reason")

            if (reason == "timeout") {
                Toast.makeText(
                    this@CallScreenActivity,
                    "No response from user",
                    Toast.LENGTH_SHORT
                ).show()
            }
            if (!CallStateManager.isCallEnded) {
                CallStateManager.endCall(this@CallScreenActivity)
            }
            releaseAudioResources()
            finish()
        }
    }

    private val reconnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            txtCallTimer.text = "Reconnecting..."
        }
    }

    private val restoredReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // timer resumes automatically (you already have handler)
        }
    }

    override fun onResume() {
        super.onResume()

    }

    private val calleeAnsweredReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            Log.d(TAG, "CALLEE_ANSWERED broadcast received — starting timer")



            CallNotificationService.startOngoing(
                this@CallScreenActivity,
                cleanedNumber,
                mode == CallMode.APP_VIDEO
            )
        }
    }






    // Twilio Video listeners
    private val roomListener = object : Room.Listener {
        override fun onConnected(room: Room) {

            CallStateManager.state = CallStateManager.State.VIDEO_CONNECTED
            runOnUiThread {
                Log.d(TAG, "Video room connected")

                // 🔥 FIX: Attach existing participants (callee side fix)
                for (participant in room.remoteParticipants) {
                    attachRemoteListener(participant, remoteListener)
                }

                startTimerIfNeeded()

                CallNotificationService.startOngoing(
                    this@CallScreenActivity,
                    cleanedNumber,
                    true
                )
            }
        }

        override fun onParticipantConnected(room: Room, participant: RemoteParticipant) {
            CallStateManager.state = CallStateManager.State.VIDEO_CONNECTED
            attachRemoteListener(participant, remoteListener)
            runOnUiThread {

            }
        }

        override fun onConnectFailure(room: Room, e: TwilioException) {
            runOnUiThread {
                Toast.makeText(this@CallScreenActivity, "Video connect failed: ${e.message}", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        override fun onDisconnected(room: Room, e: TwilioException?) {
            runOnUiThread {

                Log.e("CALL_FIX", "🔥 VIDEO DISCONNECTED → notifying backend")

                finishCallGracefully()
                stopTimer()
                CallNotificationService.stopService(this@CallScreenActivity)

                if (!CallStateManager.isCallEnded) {
                    CallStateManager.endCall(this@CallScreenActivity)
                }

                // ✅🔥 ADD THIS LINE (CRITICAL)
                notifyBackendEndCallSafely()
            }
        }



        override fun onRecordingStarted(room: Room) {}
        override fun onRecordingStopped(room: Room) {}
        override fun onParticipantDisconnected(room: Room, participant: RemoteParticipant) {}
        override fun onDominantSpeakerChanged(room: Room, remoteParticipant: RemoteParticipant?) {}
        override fun onReconnecting(room: Room, e: TwilioException) {}
        override fun onReconnected(room: Room) {}
    }

    private val remoteListener = object : RemoteParticipant.Listener {
        override fun onVideoTrackSubscribed(p: RemoteParticipant, pub: RemoteVideoTrackPublication, track: RemoteVideoTrack) {
            runOnUiThread {
                track.addSink(remoteVideoView)
                remoteVideoView.visibility = View.VISIBLE
            }
        }

        override fun onVideoTrackUnsubscribed(p: RemoteParticipant, pub: RemoteVideoTrackPublication, track: RemoteVideoTrack) {
            runOnUiThread {
                track.removeSink(remoteVideoView)
                remoteVideoView.visibility = View.GONE
            }
        }

        override fun onAudioTrackSubscribed(p: RemoteParticipant, pub: RemoteAudioTrackPublication, track: RemoteAudioTrack) {}
        override fun onAudioTrackUnsubscribed(p: RemoteParticipant, pub: RemoteAudioTrackPublication, track: RemoteAudioTrack) {}
        override fun onDataTrackSubscribed(p: RemoteParticipant, pub: RemoteDataTrackPublication, track: RemoteDataTrack) {}
        override fun onDataTrackUnsubscribed(p: RemoteParticipant, pub: RemoteDataTrackPublication, track: RemoteDataTrack) {}
        override fun onVideoTrackPublished(p: RemoteParticipant, pub: RemoteVideoTrackPublication) {}
        override fun onVideoTrackUnpublished(p: RemoteParticipant, pub: RemoteVideoTrackPublication) {}
        override fun onAudioTrackPublished(p: RemoteParticipant, pub: RemoteAudioTrackPublication) {}
        override fun onAudioTrackUnpublished(p: RemoteParticipant, pub: RemoteAudioTrackPublication) {}
        override fun onDataTrackPublished(p: RemoteParticipant, pub: RemoteDataTrackPublication) {}
        override fun onDataTrackUnpublished(p: RemoteParticipant, pub: RemoteDataTrackPublication) {}
        override fun onDataTrackSubscriptionFailed(remoteParticipant: RemoteParticipant, remoteDataTrackPublication: RemoteDataTrackPublication, twilioException: TwilioException) {}
        override fun onAudioTrackSubscriptionFailed(p: RemoteParticipant, pub: RemoteAudioTrackPublication, e: TwilioException) {}
        override fun onVideoTrackSubscriptionFailed(p: RemoteParticipant, pub: RemoteVideoTrackPublication, e: TwilioException) {}
        override fun onAudioTrackEnabled(p: RemoteParticipant, pub: RemoteAudioTrackPublication) {}
        override fun onAudioTrackDisabled(p: RemoteParticipant, pub: RemoteAudioTrackPublication) {}
        override fun onVideoTrackEnabled(p: RemoteParticipant, pub: RemoteVideoTrackPublication) {}
        override fun onVideoTrackDisabled(p: RemoteParticipant, pub: RemoteVideoTrackPublication) {}
        override fun onNetworkQualityLevelChanged(remoteParticipant: RemoteParticipant, networkQualityLevel: NetworkQualityLevel) {}
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK

        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightStatusBars = false
        CallHolder.callEnded = false
// 🔥 prevent duplicate call screens



        try {
            stopService(Intent(this, IncomingCallService::class.java))
        } catch (_: Exception) {}

        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_call_screen)

        CallHolder.captionHistory.clear()


        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager


        bindViews()
        updateCallControls()
        restoreCaptions()

// 🔥 Restore timer from service if call already running
        if (CallStateManager.currentCall != null) {
            elapsed = CallNotificationService.globalSeconds
            txtCallTimer.text = String.format("%02d:%02d", elapsed / 60, elapsed % 60)
        }
        val rawNumber =
            PhoneUtils.sanitizePhoneNumber(
                CallHolder.callerDisplayName
                    ?: CallStateManager.caller
                    ?: intent.getStringExtra("display_name")
                    ?: "Unknown"
            )
        cleanedNumber = rawNumber
        val contactName =
            PhoneUtils.getContactName(this, cleanedNumber)

        val formattedNumber =
            PhoneUtils.formatInternational(cleanedNumber)

// Reject fake "contact names" that are actually numbers
        val isRealContact =
            !contactName.isNullOrBlank() &&
                    !contactName.matches(Regex("[+0-9\\s-]+"))

        txtCallerName.text =
            if (isRealContact) {

                "$contactName\n$formattedNumber"

            } else {

                formattedNumber
            }
        mode = CallMode.valueOf(intent.getStringExtra("call_mode") ?: CallMode.PSTN_AUDIO.name)
        updateCallControls()
        if (mode == CallMode.APP_VIDEO) {
            toggleCaptions.visibility = View.GONE
            recyclerCaptions.visibility = View.GONE
        }
        if (intent?.action == "ACTION_ACCEPT_FROM_NOTIFICATION") {

            if (mode == CallMode.PSTN_AUDIO) {
                acceptInviteDirectly()
            }

            // ❌ DO NOTHING FOR VIDEO
        }
        // 🔥 FIX: FORCE VIDEO CONNECT WHEN OPENED FROM NOTIFICATION
        if (mode == CallMode.APP_VIDEO) {

            val roomName = intent.getStringExtra("room_name")
            val token = intent.getStringExtra("access_token")

            Log.d("CALL_FIX", "Opening video from notification: room=$roomName")

            if (!roomName.isNullOrEmpty() && !token.isNullOrEmpty()) {

                // 🔥 Ensure clean state before connecting
                CallStateManager.isVideoCall = true
                CallStateManager.videoRoom = roomName
                CallStateManager.videoToken = token

            }
        }
        val showBusy = intent.getBooleanExtra("show_busy", false)

        if (showBusy) {

            txtCallTimer.text = "User Busy"

            btnEndCall.setOnClickListener {
                finish()
            }

            Handler(Looper.getMainLooper()).postDelayed({
                finish()
            }, 30000)

            return
        }
        btnEndCall.setOnClickListener {

            Log.d("CALL_FIX", "🔴 USER PRESSED END")
            releaseAudioResources()
            finishCallGracefully()
            CallStateManager.endCall(this)
            notifyBackendEndCallSafely()

        }

        btnSpeaker.setOnClickListener { toggleSpeaker() }
        btnMute.setOnClickListener { toggleMute() }

        if (mode == CallMode.APP_VIDEO) {
            btnUpgradeToVideo.visibility = View.VISIBLE
            btnUpgradeToVideo.setOnClickListener { toggleVideo() }
        } else {
            btnUpgradeToVideo.visibility = View.GONE
        }

        btnSpeaker.setOnClickListener { toggleSpeaker() }
        btnMute.setOnClickListener { toggleMute() }
        btnUpgradeToVideo.setOnClickListener { toggleVideo() }



        // Register receivers (safe registration)



        registerSafeReceiver(uiSyncReceiver, CallNotificationService.ACTION_SYNC_UI)

        registerSafeReceiver(endCallReceiver, "ACTION_FORCE_END_CALL")
        registerSafeReceiver(calleeAnsweredReceiver, "ACTION_CALLEE_ANSWERED")
        registerSafeReceiver(captionReceiver, "ACTION_LIVE_CAPTION")
        registerSafeReceiver(userBusyReceiver, "ACTION_USER_BUSY")
        registerSafeReceiver(videoEndReceiver, "ACTION_END_VIDEO_CALL")
        registerSafeReceiver(reconnectReceiver, "ACTION_CALL_RECONNECTING")
        registerSafeReceiver(restoredReceiver, "ACTION_CALL_RESTORED")




        // Handle immediate force_end request (rare)
        if (intent.getBooleanExtra("force_end", false)) {
            finishCallGracefully()
            return
        }

        if (mode == CallMode.PSTN_AUDIO) {
            setupForPstnAudio()
        } else {

            // 🔥 EXTRA SAFETY FOR NOTIFICATION FLOW
            Handler(Looper.getMainLooper()).post {
                setupForAppVideo()
            }
        }
    }

    private fun setupBluetoothAudio() {

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        am.mode = AudioManager.MODE_IN_COMMUNICATION

        // 🔥 Bluetooth headset connected
        if (am.isBluetoothScoAvailableOffCall ||
            am.isBluetoothA2dpOn){

            try {

                am.startBluetoothSco()
                am.isBluetoothScoOn = true

                Log.d(TAG, "🎧 Bluetooth SCO enabled")

            } catch (e: Exception) {

                Log.e(TAG, "Bluetooth SCO failed: ${e.message}")
            }
        }
    }



    private fun releaseAudioResources() {


        // 🔥 VIDEO FIX START
        try {
            room?.disconnect()
            room = null
        } catch (_: Exception) {}

        try {
            localVideo?.release()
            localVideo = null
        } catch (_: Exception) {}

        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {}

        try {
            localAudio?.release()
            localAudio = null
        } catch (_: Exception) {}
        // 🔥 VIDEO FIX END

        try {
            CallStateManager.localAudioTrack?.release()
            CallStateManager.localAudioTrack = null
        } catch (_: Exception) {}

        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.stopBluetoothSco()
            audioManager.isBluetoothScoOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
            audioManager.isMicrophoneMute = false
            audioManager.isSpeakerphoneOn = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }

        } catch (_: Exception) {}
    }

    private fun restoreCaptions() {

        captionList.clear()

        captionList.addAll(CallHolder.captionHistory)

        captionAdapter.notifyDataSetChanged()

        if (captionList.isNotEmpty()) {
            recyclerCaptions.scrollToPosition(captionList.size - 1)
        }
    }
    private fun acceptInviteDirectly() {

        Log.d("CALL_FLOW", "🔥 Accept from notification (activity)")

        // 🔥 VERY IMPORTANT: accept BEFORE UI logic
        CallStateManager.acceptCall(applicationContext)


    }


    private fun registerSafeReceiver(receiver: BroadcastReceiver, action: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, IntentFilter(action), RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, IntentFilter(action))
        }
    }



    private fun bindViews() {
        txtCallerName = findViewById(R.id.txtCallerName)
        txtCallTimer = findViewById(R.id.txtCallTimer)
        btnEndCall = findViewById(R.id.btnEndCall)
        btnMute = findViewById(R.id.btnMute)
        btnSpeaker = findViewById(R.id.btnSpeaker)
        btnUpgradeToVideo = findViewById(R.id.btnUpgradeToVideo)
        remoteContainer = findViewById(R.id.remoteVideoContainer)
        localContainer = findViewById(R.id.localVideoContainer)
        controlLayout = findViewById(R.id.controlLayout)
        recyclerCaptions = findViewById(R.id.recyclerCaptions)
        captionAdapter = LiveCaptionAdapter(captionList)
        recyclerCaptions.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }

        recyclerCaptions.adapter = captionAdapter


        remoteVideoView = VideoView(this)
        localVideoView = VideoView(this)
        remoteContainer.addView(remoteVideoView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        localContainer.addView(localVideoView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        updateMuteIcon()
        updateSpeakerIcon()


        toggleCaptions = findViewById(R.id.toggleCaptions)
        captionsEnabled = false
        toggleCaptions.isChecked = false
        recyclerCaptions.visibility = View.GONE
        toggleCaptions.setOnCheckedChangeListener { _, isChecked ->
            captionsEnabled = isChecked

            if (!isChecked) {

                recyclerCaptions.visibility = View.GONE

            } else {

                recyclerCaptions.visibility = View.VISIBLE
                restoreCaptions()

            }
        }

    }





    // PSTN (Twilio Voice)
    private fun setupForPstnAudio() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {

            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQ_PERMS
            )
            return
        }
        showVideo(false)
        btnUpgradeToVideo.visibility = View.GONE
        txtCallTimer.text = "Ringing…"
        Handler(Looper.getMainLooper()).postDelayed({

            voiceCall = CallStateManager.currentCall

            Log.d(TAG, "DELAYED ActiveCall state: ${voiceCall?.state}")

            if (voiceCall == null) {

                txtCallTimer.text = "Connecting..."

                Handler(Looper.getMainLooper()).postDelayed({
                    setupForPstnAudio()
                }, 1000)

                return@postDelayed
            }

            attachVoiceListener(voiceCall!!, object : VoiceCall.Listener {

                override fun onRinging(call: VoiceCall) {
                    runOnUiThread { txtCallTimer.text = "Ringing…" }
                }

                override fun onConnected(call: VoiceCall) {

                    CallHolder.callEnded = false
                    CallHolder.isSpeakerOn = false
                    CallHolder.isMuted = false

                    setAudioMode(true)
                    setupBluetoothAudio()

                    runOnUiThread {
                        startTimerIfNeeded()
                    }
                }

                override fun onDisconnected(call: VoiceCall, error: CallException?) {

                    runOnUiThread {
                        stopTimer()
                        CallNotificationService.stopService(this@CallScreenActivity)
                        releaseAudioResources()
                        finishCallGracefully()
                    }
                }

                override fun onConnectFailure(call: VoiceCall, error: CallException) {
                    runOnUiThread {
                        Toast.makeText(
                            this@CallScreenActivity,
                            "Connect failed: ${error.message}",
                            Toast.LENGTH_LONG
                        ).show()
                        finish()
                    }
                }

                override fun onReconnecting(call: VoiceCall, callException: CallException) {}
                override fun onReconnected(call: VoiceCall) {}
            })

        }, 1000)




        // Poll state as an extra fallback (non-blocking)
        val handler = Handler(Looper.getMainLooper())
        handler.post(object : Runnable {
            override fun run() {
                try {
                    val state = CallStateManager.currentCall?.state
                    if (state == VoiceCall.State.CONNECTED) {
                        startTimerIfNeeded()
                        return
                    }
                } catch (e: Exception) { Log.w(TAG, "poll error: ${e.message}") }
                handler.postDelayed(this, 800)
            }

        })


    }




    // Video
    private fun setupForAppVideo() {
        if (CallStateManager.isCallEnded) {
            Log.e("CALL_FIX", "🚫 Preventing video setup — call already ended")
            finish()
            return
        }
        if (!checkPermissions()) return
        btnUpgradeToVideo.visibility = View.VISIBLE
        val token = intent.getStringExtra("access_token")
        val roomName = intent.getStringExtra("room_name")
        if (token.isNullOrEmpty() || roomName.isNullOrEmpty()) {
            txtCallTimer.text = "Connected (audio only)"
            return
        }
        connectVideo(token, roomName)
    }

    private fun connectVideo(token: String, roomName: String) {
        showVideo(true)
        txtCallTimer.text = "Ringing…"
        setAudioMode(true)
        setupBluetoothAudio()
        videoCapturer = buildCamera2Capturer()
        localVideo = LocalVideoTrack.create(this, true, videoCapturer!!)
        localAudio = LocalAudioTrack.create(this, true)
        CallStateManager.localAudioTrack = localAudio
        localVideo?.addSink(localVideoView)

        val options = ConnectOptions.Builder(token)
            .roomName(roomName)
            .audioTracks(listOfNotNull(localAudio))
            .videoTracks(listOfNotNull(localVideo))
            .build()

        room = Video.connect(this, options, roomListener)

    }

    private fun buildCamera2Capturer(): VideoCapturer {
        val cameraId = findFrontCameraId() ?: "0"
        return Camera2Capturer(this, cameraId)
    }

    private fun findFrontCameraId(): String? {
        return try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_FRONT) return id
            }
            null
        } catch (e: Exception) { null }
    }

    // Helpers to attach listeners compatibly
    private fun attachRemoteListener(participant: RemoteParticipant, listener: RemoteParticipant.Listener) {
        try {
            val m = participant.javaClass.getMethod("setListener", RemoteParticipant.Listener::class.java)
            m.invoke(participant, listener); return
        } catch (_: Exception) { }
        try {
            val m = participant.javaClass.getMethod("addListener", RemoteParticipant.Listener::class.java)
            m.invoke(participant, listener)
        } catch (_: Exception) { }
    }

    private fun attachVoiceListener(call: VoiceCall, listener: VoiceCall.Listener) {
        try {
            val m = call.javaClass.getMethod("setListener", VoiceCall.Listener::class.java)
            m.invoke(call, listener); return
        } catch (_: Exception) { }
        try {
            val m = call.javaClass.getMethod("addListener", VoiceCall.Listener::class.java)
            m.invoke(call, listener)
        } catch (_: Exception) { }
    }

    // Timer & notification sync
    private fun startTimerIfNeeded() {

        if (timer != null) return

        timer = object : CountDownTimer(Long.MAX_VALUE, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                elapsed++
                txtCallTimer.text = String.format("%02d:%02d", elapsed / 60, elapsed % 60)
            }

            override fun onFinish() {}
        }.start()

        CallNotificationService.startOngoing(
            this,
            cleanedNumber,
            mode == CallMode.APP_VIDEO
        )
    }




    private fun stopTimer() {
        timer?.cancel()
        timer = null
    }

    private fun beginTimerSafely() {
        runOnUiThread {
            if (!::txtCallTimer.isInitialized) return@runOnUiThread
            if (timer == null) {

                // 🔥 Restore from service BEFORE starting timer
                elapsed = CallNotificationService.globalSeconds

                txtCallTimer.text =
                    String.format("%02d:%02d", elapsed / 60, elapsed % 60)


            }
        }
    }



    // UI controls
    private val uiSyncReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateMuteIcon()
            updateSpeakerIcon()
        }
    }
    private fun updateSpeakerIcon() {
        if (CallHolder.isSpeakerOn) {
            btnSpeaker.setImageResource(android.R.drawable.ic_lock_silent_mode_off)
        } else {
            btnSpeaker.setImageResource(android.R.drawable.ic_lock_silent_mode)
        }
    }

    private fun toggleSpeaker() {

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        am.mode = AudioManager.MODE_IN_COMMUNICATION

        CallHolder.isSpeakerOn = !CallHolder.isSpeakerOn

        // ✅ API 31+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            val bluetoothDevice =
                am.availableCommunicationDevices.firstOrNull {

                    it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                }

            if (bluetoothDevice != null) {

                am.setCommunicationDevice(bluetoothDevice)

                Log.d(TAG, "🎧 Using Bluetooth device")

            } else {

                if (CallHolder.isSpeakerOn) {

                    val speakerDevice =
                        am.availableCommunicationDevices.firstOrNull {

                            it.type ==
                                    android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                        }

                    speakerDevice?.let {
                        am.setCommunicationDevice(it)
                    }

                } else {

                    val earpiece =
                        am.availableCommunicationDevices.firstOrNull {

                            it.type ==
                                    android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                        }

                    if (earpiece != null) {
                        am.setCommunicationDevice(earpiece)
                    } else {
                        am.clearCommunicationDevice()
                    }
                }
            }

        } else {

            // ✅ API 24–30 fallback

            if (am.isBluetoothScoAvailableOffCall) {

                try {
                    am.startBluetoothSco()
                    am.isBluetoothScoOn = true

                    Log.d(TAG, "🎧 Bluetooth SCO enabled (legacy)")

                } catch (e: Exception) {
                    Log.e(TAG, "Bluetooth SCO failed: ${e.message}")
                }
            }

            am.isSpeakerphoneOn = CallHolder.isSpeakerOn
        }

        updateSpeakerIcon()

        val intent = Intent(CallNotificationService.ACTION_SYNC_UI)
        intent.setPackage(packageName)
        sendBroadcast(intent)
    }


    private fun toggleMute() {

        CallHolder.isMuted = !CallHolder.isMuted

        try {
            // 🔥 AUDIO CALL (Twilio Voice)
            voiceCall?.mute(CallHolder.isMuted)

            // 🔥 VIDEO CALL (Twilio Video)
            localAudio?.enable(!CallHolder.isMuted)

            // 🔥 SYSTEM LEVEL (extra safety)
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMicrophoneMute = CallHolder.isMuted

        } catch (e: Exception) {
            Log.e(TAG, "Mute failed: ${e.message}")
        }

        updateMuteIcon()

        val intent = Intent(CallNotificationService.ACTION_SYNC_UI)
        intent.setPackage(packageName)
        sendBroadcast(intent)
    }


    private fun updateMuteIcon() {
        if (CallHolder.isMuted) {
            btnMute.setImageResource(R.drawable.ic_mic_off)
        } else {
            btnMute.setImageResource(R.drawable.ic_mic_on)
        }
    }



    private fun toggleVideo() {
        // If no video tracks yet -> enable camera and publish
        if (localVideo == null) {
            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                Toast.makeText(
                    this,
                    "Microphone permission required",
                    Toast.LENGTH_LONG
                ).show()

                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.RECORD_AUDIO),
                    REQ_PERMS
                )

                return
            }
            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.CAMERA
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                Toast.makeText(
                    this,
                    "Camera permission required",
                    Toast.LENGTH_LONG
                ).show()

                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.CAMERA),
                    REQ_PERMS
                )

                return
            }
            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.CAMERA
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                Toast.makeText(
                    this,
                    "Camera permission required",
                    Toast.LENGTH_LONG
                ).show()

                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.CAMERA),
                    REQ_PERMS
                )

                return
            }
            try {
                videoCapturer = buildCamera2Capturer()
                localVideo = LocalVideoTrack.create(this, true, videoCapturer!!)
                localVideo?.addSink(localVideoView)
                showVideo(true)
                room?.localParticipant?.publishTrack(localVideo!!)
                btnUpgradeToVideo.setImageResource(android.R.drawable.presence_video_online)
                Toast.makeText(this, "Video On", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e(TAG, "Enable camera failed: ${e.message}")
            }
            return
        }

        // Turn off camera
        try {
            localVideo?.removeSink(localVideoView)
            room?.localParticipant?.unpublishTrack(localVideo!!)
            localVideo?.release()
            localVideo = null
            showVideo(false)
            btnUpgradeToVideo.setImageResource(android.R.drawable.ic_menu_camera)
            Toast.makeText(this, "Video Off", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "Disable camera failed: ${e.message}")
        }
    }

    private fun showVideo(show: Boolean) {
        localContainer.visibility = if (show) View.VISIBLE else View.GONE
        remoteContainer.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) remoteVideoView.visibility = View.GONE
    }

    private fun updateCallControls() {

        if (mode == CallMode.PSTN_AUDIO) {

            // VOICE CALL
            // Hide video button
            btnUpgradeToVideo.visibility = View.GONE

            // Three buttons should occupy the entire width
            controlLayout.weightSum = 3f

            (btnEndCall.layoutParams as LinearLayout.LayoutParams).weight = 1f
            (btnMute.layoutParams as LinearLayout.LayoutParams).weight = 1f
            (btnSpeaker.layoutParams as LinearLayout.LayoutParams).weight = 1f

        } else {

            // VIDEO CALL
            // Show video button
            btnUpgradeToVideo.visibility = View.VISIBLE

            // Four buttons should occupy the entire width
            controlLayout.weightSum = 4f

            (btnEndCall.layoutParams as LinearLayout.LayoutParams).weight = 1f
            (btnMute.layoutParams as LinearLayout.LayoutParams).weight = 1f
            (btnSpeaker.layoutParams as LinearLayout.LayoutParams).weight = 1f
            (btnUpgradeToVideo.layoutParams as LinearLayout.LayoutParams).weight = 1f
        }

        btnEndCall.requestLayout()
        btnMute.requestLayout()
        btnSpeaker.requestLayout()
        btnUpgradeToVideo.requestLayout()
        controlLayout.requestLayout()
    }

    private fun setAudioMode(inCall: Boolean) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        if (inCall) {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isMicrophoneMute = false
        } else {
            // 🔥 RESET EVERYTHING (THIS FIXES GREEN DOT)
            am.mode = AudioManager.MODE_NORMAL
            am.isMicrophoneMute = false
            am.isSpeakerphoneOn = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            }
        }
    }


    private fun checkPermissions(): Boolean {
        val missing = REQUIRED_PERMISSIONS.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        return if (missing.isEmpty()) true else {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQ_PERMS)
            false
        }
    }

    private fun ensureCameraPermission(): Boolean {
        val ok = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!ok) ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQ_PERMS)
        return ok
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERMS) {
            val ok = grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (ok) {
                if (mode == CallMode.APP_VIDEO) setupForAppVideo()
                else toggleVideo()
            } else {
                Toast.makeText(this, "Permissions denied", Toast.LENGTH_SHORT).show()
            }
        }
    }


    private val captionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!captionsEnabled) return
            val original = intent?.getStringExtra("original") ?: ""
            val translated = intent?.getStringExtra("translated") ?: ""
            val english = intent?.getStringExtra("english") ?: ""
            val from = intent?.getStringExtra("from") ?: return

            val myId = prefs.getString("identity", "")!!
                .replace("\\D".toRegex(), "")

            val isMine = from == myId

// ---------- SMART DISPLAY LOGIC ----------
            val textBuilder = StringBuilder()

            if (isMine) {

                // 🔵 RIGHT SIDE (What I speak)
                textBuilder.append(original)

                // Add English only if different
                if (english.isNotBlank() &&
                    english != original) {
                    textBuilder.append("\n").append(english)
                }

            } else {

                // 🔴 LEFT SIDE (Other person speaks)
                textBuilder.append(original)

                // Add translated (my language)
                if (translated.isNotBlank() &&
                    translated != original) {
                    textBuilder.append("\n").append(translated)
                }

                // Add English if different from both
                if (english.isNotBlank() &&
                    english != original &&
                    english != translated) {
                    textBuilder.append("\n").append(english)
                }
            }

            val caption = LiveCaption(
                from = from,
                original = textBuilder.toString(),
                translated = "",
                isMine = isMine
            )
            runOnUiThread {
                CallHolder.captionHistory.add(caption)

                if (CallHolder.captionHistory.size > 200) {
                    CallHolder.captionHistory.removeAt(0)
                }
                captionList.add(caption)

                // limit to last 100 messages
                if (captionList.size > 100) {
                    captionList.removeAt(0)
                }

                captionAdapter.notifyItemInserted(captionList.size - 1)
                recyclerCaptions.scrollToPosition(captionList.size - 1)
            }
        }
    }


    private val userBusyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {

            runOnUiThread {

                txtCallTimer.text = "User Busy"

                Handler(Looper.getMainLooper()).postDelayed({
                    finishCallGracefully()
                }, 3000)
            }

        }
    }
    // finish call - safe & graceful
    private fun finishCallGracefully() {
        if (CallHolder.callEnded && CallHolder.activeCall == null) {
            return
        }

        // 🔥 DO NOT BLOCK VIDEO CLEANUP
        if (mode == CallMode.PSTN_AUDIO && CallStateManager.currentCall == null) {
            finish()
            return
        }

        CallStateManager.videoRoom = null
        CallStateManager.videoToken = null
        CallStateManager.isVideoCall = false
        CallStateManager.state = CallStateManager.State.IDLE
        try {
// ✅ FINAL CLEAN VIDEO CLEANUP (WORKS ALL DEVICES)


            // ✅ STEP 1: Unpublish FIRST (IMPORTANT)
            try {
                room?.localParticipant?.let { participant ->
                    localVideo?.let { participant.unpublishTrack(it) }
                    localAudio?.let { participant.unpublishTrack(it) }
                }// ✅ FULL VIDEO CLEANUP (REQUIRED)

                try {
                    room?.disconnect()
                    room = null
                } catch (_: Exception) {}

                try {
                    localVideo?.release()
                    localVideo = null
                } catch (_: Exception) {}

                try {
                    localAudio?.release()
                    localAudio = null
                } catch (_: Exception) {}

                try {
                    videoCapturer?.stopCapture()
                    videoCapturer = null
                } catch (_: Exception) {}
            } catch (_: Exception) {}

            // ✅ STEP 5: Release VideoViews (FIX GREEN DOT)
            try {
                localVideoView.visibility = View.GONE
                remoteVideoView.visibility = View.GONE

                localVideoView.release()
                remoteVideoView.release()
            } catch (_: Exception) {}

            isActive = false

        } catch (e: Exception) {
            Log.e(TAG, "finishCallGracefully error: ${e.message}")
        } finally {
            runOnUiThread {

                CallNotificationService.stopService(this@CallScreenActivity)
                stopTimer()
                setAudioMode(false)
                CallHolder.isMuted = false
                CallHolder.isSpeakerOn = false
                if (isTaskRoot) {
                    val intent = Intent(this@CallScreenActivity, MainActivity::class.java)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    startActivity(intent)
                }
                CallHolder.captionHistory.clear()
                captionList.clear()
                captionAdapter.notifyDataSetChanged()

                // 🔥 RESET TIMER FOR NEXT CALL
                elapsed = 0L
                CallNotificationService.globalSeconds = 0L
                finish()
                stopService(Intent(this, CallForegroundService::class.java))

            }
        }
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager

            am.mode = AudioManager.MODE_NORMAL
            am.isSpeakerphoneOn = false
            am.isMicrophoneMute = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            }

            // 🔥 THIS LINE WAS MISSING EFFECTIVELY
            am.abandonAudioFocus(null)

        } catch (e: Exception) {
            Log.e("CALL_FIX", "Audio reset failed: ${e.message}")
        }

        Handler(Looper.getMainLooper()).postDelayed({

            try {
                Log.d("CALL_DEBUG", "🔥 FINAL GC CLEANUP")

                System.gc()
                System.runFinalization()

            } catch (_: Exception) {}

        }, 1000)

        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager

            am.mode = AudioManager.MODE_NORMAL
            am.isMicrophoneMute = true   // 🔥 FORCE CUT MIC
            am.isSpeakerphoneOn = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            }

            am.abandonAudioFocus(null)

        } catch (e: Exception) {
            Log.e("CALL_FIX", "Audio hard reset failed: ${e.message}")
        }

    }

    private val videoEndReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            Log.d("CALL_FIX", "🔥 VIDEO END RECEIVED")
            finishCallGracefully()
        }
    }


    override fun onBackPressed() {
        super.onBackPressed()
        moveTaskToBack(true)
    }
    private fun notifyBackendEndCallSafely() {

        try {
            val stored = prefs.getString("identity", "") ?: ""
            val fromDigits = stored.replace("[^0-9]".toRegex(), "")
            val toCandidate = intent.getStringExtra("to_identity")
                ?: intent.getStringExtra("callee_number")
                ?: intent.getStringExtra("display_name")
                ?: CallHolder.callerDisplayName
                ?: ""
            val toE164 = normalizeE164(toCandidate)
            val toDigits = toE164.replace("[^0-9]".toRegex(), "")

            val payload = JSONObject().apply {
                put("fromIdentity", fromDigits)
                put("toIdentity", toDigits)
            }
            val body = payload.toString().toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url("${NetworkConfig.BASE_URL}/end-call").post(body).build()
            OkHttpClient().newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { Log.w(TAG, "END_CALL notify failed: ${e.message}") }
                override fun onResponse(call: Call, response: Response) { response.close(); Log.d(TAG, "END_CALL notified: ${response.code}") }
            })
        } catch (e: Exception) {
            Log.w(TAG, "notifyBackendEndCallSafely exception: ${e.message}")
        }
    }

    // helper normalizer
    private fun normalizeE164(num: String?): String {
        if (num.isNullOrBlank()) return ""
        var cleaned = num.trim().replace("client:", "")
        if (!cleaned.startsWith("+")) cleaned = "+${cleaned.filter { it.isDigit() }}"
        return cleaned
    }

    // backend probe for whether callee answered (fast fallback)
    private fun checkIfCalleeAnswered(callback: (Boolean) -> Unit) {
        try {
            val myId = prefs.getString("identity", "") ?: ""
            val url = "${NetworkConfig.BASE_URL}/check-answer?caller=${myId.replace("[^0-9]".toRegex(), "")}"
            OkHttpClient().newCall(Request.Builder().url(url).get().build()).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    Log.w(TAG, "checkIfCalleeAnswered failed: ${e.message}")
                    callback(false)
                }

                override fun onResponse(call: Call, response: Response) {
                    val body = response.body?.string()?.trim().orEmpty()
                    val answered = body.contains("true", true)
                    Log.d(TAG, "checkIfCalleeAnswered -> $answered")
                    callback(answered)
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "checkIfCalleeAnswered exception: ${e.message}")
            callback(false)
        }
    }



    override fun onDestroy() {


        super.onDestroy()
        try { unregisterReceiver(endCallReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(calleeAnsweredReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(captionReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(uiSyncReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(userBusyReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(videoEndReceiver) } catch (_: Exception) {}
        isActive = false

        isRunning = false
        stopTimer()
        setAudioMode(false)




    }

    private fun beginTimerSafelyForTest() { beginTimerSafely() } // small helper if you want to call it externally

    // small constant(s)
    private val TAG = "CallScreen"

}