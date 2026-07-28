
package com.example.myapplication
import com.primetalker.app.R

import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import androidx.annotation.RequiresApi
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import androidx.lifecycle.lifecycleScope
import com.example.myapplication.db.ChatEntity
import kotlinx.coroutines.launch
import com.example.myapplication.db.DbProvider
import com.google.mlkit.nl.languageid.LanguageIdentification
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.util.UUID
import androidx.work.*
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit
import androidx.core.view.WindowCompat


class ChatActivity : AppCompatActivity() {
    private val client = OkHttpClient()
    private var suppressAutoScroll = false
    companion object {
        const val ACTION_CHAT_MESSAGE = "ACTION_CHAT_MESSAGE"
    }


    // Chat UI
    private lateinit var chatContainer: LinearLayout
    private lateinit var inputMessage: EditText

    private lateinit var spinnerTarget: Spinner
    private lateinit var myIdentity: String

    private lateinit var chatScroll: ScrollView


    private lateinit var tvMicLang: TextView


    private var isTtsEnabled = true

    private lateinit var speechRecognizer: android.speech.SpeechRecognizer
    private lateinit var speechIntent: Intent
    private var isListening = false


    // Receiver

    private var receiverIdentity: String? = null



    private var selectionMode = false

    private val selectedMessages = mutableSetOf<ChatMessage>()

    private lateinit var tvTitle: TextView

    private lateinit var btnDeleteSelected: ImageButton

    private lateinit var btnCloseSelection: ImageButton

    data class ChatMessage(
        val messageId: String,
        val from: String,
        val original: String,
        val container: LinearLayout,
        val englishView: TextView,
        val targetView: TextView?,
        var englishText: String? = null,
        var targetTranslations: MutableMap<String, String> = mutableMapOf(),
        var originalLang: String? = null,
        var dbId: Long? = null,
        var statusView: TextView? = null,
        var currentStatus: String = "PENDING"
    )



    private val receivedMessages = mutableListOf<ChatMessage>()



    // Dock
    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout

    data class LanguageConfig(
        val label: String,          // Spinner label
        val translateCode: String,  // ML Kit Translate code
        val sttLocale: String       // Android STT locale
    )

    private val languages = listOf(
        LanguageConfig("English", "en", "en-IN"),
        LanguageConfig("Hindi", "hi", "hi-IN"),
        LanguageConfig("Telugu", "te", "te-IN"),
        LanguageConfig("Tamil", "ta", "ta-IN"),
        LanguageConfig("Kannada", "kn", "kn-IN"),
        LanguageConfig("Malayalam", "ml", "ml-IN"),
        LanguageConfig("Marathi", "mr", "mr-IN"),
        LanguageConfig("Gujarati", "gu", "gu-IN"),
        LanguageConfig("Punjabi", "pa", "pa-IN"),
        LanguageConfig("Urdu", "ur", "ur-IN"),
        LanguageConfig("Bengali", "bn", "bn-IN"),
        LanguageConfig("Spanish", "es", "es-ES"),
        LanguageConfig("French", "fr", "fr-FR"),
        LanguageConfig("German", "de", "de-DE"),
        LanguageConfig("Italian", "it", "it-IT"),
        LanguageConfig("Portuguese", "pt", "pt-PT"),
        LanguageConfig("Arabic", "ar", "ar-SA"),
        LanguageConfig("Japanese", "ja", "ja-JP"),
        LanguageConfig("Korean", "ko", "ko-KR"),
        LanguageConfig("Chinese", "zh", "zh-CN")
    )


    private fun langPrefKey(peer: String) = "chat_lang_$peer"

    private fun saveSelectedLanguage(langCode: String) {
        getSharedPreferences("app_prefs", MODE_PRIVATE)
            .edit()
            .putString(langPrefKey(receiverIdentity!!), langCode)
            .apply()
    }

    private fun loadSelectedLanguage(): String {
        return getSharedPreferences("app_prefs", MODE_PRIVATE)
            .getString(
                langPrefKey(receiverIdentity!!),
              "en"
            )!!
    }





    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_chat)

        // -------- Bind Views --------
        chatContainer = findViewById(R.id.chatContainer)
        inputMessage = findViewById(R.id.inputMessage)
        val btnSend = findViewById<ImageButton>(R.id.btnSend)

        inputMessage.addTextChangedListener(object : android.text.TextWatcher {

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {

                val enable = !s.isNullOrBlank()

                btnSend.isEnabled = enable
                btnSend.alpha = if (enable) 1f else 0.5f
            }

            override fun afterTextChanged(
                s: android.text.Editable?
            ) {}
        })
        speechRecognizer = android.speech.SpeechRecognizer.createSpeechRecognizer(this)

        speechIntent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        findViewById<ImageButton>(R.id.btnMic).setOnClickListener {

            if (
                androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.RECORD_AUDIO
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {

                requestPermissions(
                    arrayOf(android.Manifest.permission.RECORD_AUDIO),
                    6001
                )

                return@setOnClickListener
            }

            if (!isListening) {
                startChatSTT()
            } else {
                stopChatSTT()
            }
        }

        tvMicLang = findViewById(R.id.tvMicLang)


        spinnerTarget = findViewById(R.id.spinnerTarget)


        // -------- Dock --------
        dockChats = findViewById(R.id.dock_chats_layout)
        dockTranslate = findViewById(R.id.dock_translate_layout)
        dockCalls = findViewById(R.id.dock_calls_layout)
        dockSettings = findViewById(R.id.dock_settings_layout)

        chatScroll = findViewById(R.id.chatScroll)



        setupDock()
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        myIdentity = PhoneUtils.normalizeIdentity(
            prefs.getString("identity", "") ?: ""
        )




        receiverIdentity = intent.getStringExtra("peer_identity")
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        receiverIdentity?.let {
            nm.cancel(it.hashCode())
        }
        tvTitle = findViewById(R.id.tvTitle)

        btnDeleteSelected = findViewById(R.id.btnDeleteSelected)

        btnCloseSelection = findViewById(R.id.btnCloseSelection)

        btnCloseSelection.setOnClickListener {

            exitSelectionMode()

        }

        btnDeleteSelected.setOnClickListener {

            if (selectedMessages.isEmpty()) return@setOnClickListener

            MaterialAlertDialogBuilder(this)
                .setTitle(
                    if (selectedMessages.size == 1)
                        "Delete message?"
                    else
                        "Delete ${selectedMessages.size} messages?"
                )
                .setMessage(
                    "This action cannot be undone."
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete") { _, _ ->

                    lifecycleScope.launch {

                        val dao = DbProvider.db.chatDao()

                        val deleting = selectedMessages.toList()

                        deleting.forEach { msg ->

                            dao.deleteMessage(msg.messageId)

                            deleteMessageFromServer(msg.messageId)

                            runOnUiThread {

                                chatContainer.removeView(msg.container)

                                receivedMessages.remove(msg)

                            }
                        }

                        runOnUiThread {

                            exitSelectionMode()

                        }

                    }

                }
                .show()

        }

        receiverIdentity?.let {

            val name = PhoneUtils.getDisplayName(this, it)

            val number = PhoneUtils.formatInternational(it)

            if (name == number) {
                tvTitle.text = number
            } else {
                tvTitle.text = "$name\n$number"
            }
        }


        if (receiverIdentity == null) {
            finish()   // cannot open chat without peer
            return
        }

        loadStoredMessages()
        lifecycleScope.launch {

            val dao = DbProvider.db.chatDao()

            // 1️⃣ Get all unread messages from this peer
            val unreadMessages = dao.getConversation(myIdentity, receiverIdentity!!)
                .filter { it.fromIdentity != myIdentity && it.status != "READ" }

            // 2️⃣ Mark locally as READ
            dao.markChatRead(myIdentity, receiverIdentity!!)

            // 3️⃣ Notify backend for EACH message
            unreadMessages.forEach {

                try {

                    val json = JSONObject().apply {
                        put("messageId", it.messageId)
                    }

                    val body = json.toString()
                        .toRequestBody("application/json".toMediaType())

                    val req = Request.Builder()
                        .url("${NetworkConfig.BASE_URL}/chat/read")
                        .post(body)
                        .build()

                    client.newCall(req).execute()

                } catch (e: Exception) {
                    // ignore → worker will retry if needed
                }
            }
        }


        lifecycleScope.launch {
            ChatHistorySync.sync(this@ChatActivity, myIdentity)
        }

        lifecycleScope.launch {

            val dao = DbProvider.db.chatDao()
            val messages = dao.getConversation(myIdentity, receiverIdentity!!)

            messages.forEach {


            }
        }





        // -------- Language spinners --------
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            languages.map { it.label }
        )


        spinnerTarget.adapter = adapter

        val savedLang = loadSelectedLanguage()
        val index = languages.indexOfFirst { it.translateCode == savedLang }
        spinnerTarget.setSelection(if (index >= 0) index else 0)






        spinnerTarget.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {


                    if (isListening) {
                        Toast.makeText(
                            this@ChatActivity,
                            "Stop microphone before changing language",
                            Toast.LENGTH_SHORT
                        ).show()

                        spinnerTarget.setSelection(
                            languages.indexOfFirst {
                                it.translateCode == loadSelectedLanguage()
                            }
                        )
                        return
                    }
                    val lang = languages[position].translateCode
                    saveSelectedLanguage(lang)

                    val currentScroll = chatScroll.scrollY

                    suppressAutoScroll = true

                    for (msg in receivedMessages) {
                        translateMessageForDisplay(msg)
                    }

                    applyReceiverVisibility()

                    chatScroll.postDelayed({

                        chatScroll.scrollTo(0, currentScroll)

                        suppressAutoScroll = false

                    },300)

                    tvMicLang.text = languages[position].translateCode.uppercase()
                }


                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }


        // -------- Send Message --------
        btnSend.setOnClickListener {
            if (!btnSend.isEnabled) return@setOnClickListener

            btnSend.isEnabled = false
            btnSend.alpha = 0.5f
            val text = inputMessage.text.toString().trim()
            if (receiverIdentity == null) {
                Toast.makeText(this, "Select a user first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (text.isNotEmpty()) {

                val messageId = UUID.randomUUID().toString()

                val msg = createSenderMessage(messageId, text)
                updateMessageStatus(msg, "PENDING")
                receivedMessages.add(msg)
                detectOriginalLanguage(msg)


                translate(text, "en") { translated ->
                    msg.englishText = translated
                    msg.englishView.text = translated
                    applyReceiverVisibility()
                }


                lifecycleScope.launch {

                    DbProvider.db.chatDao().insert(
                        ChatEntity(
                            messageId = messageId,
                            myIdentity = myIdentity,
                            peerIdentity = receiverIdentity!!,
                            fromIdentity = myIdentity,
                            originalText = text,
                            timestamp = System.currentTimeMillis(),
                            isRead = true,
                            status = "PENDING"
                        )
                    )

                    // ✅ Send ONLY AFTER Room insert succeeds
                    sendToBackend(messageId, text)

                }


                inputMessage.setText("")
                btnSend.isEnabled = false
                btnSend.alpha = 0.5f

            }
        }




        val btnTts = findViewById<ImageButton>(R.id.btnTtsToggle)

        btnTts.setOnClickListener {
            isTtsEnabled = !isTtsEnabled

            btnTts.setImageResource(
                if (isTtsEnabled)
                    android.R.drawable.ic_lock_silent_mode_off
                else
                    android.R.drawable.ic_lock_silent_mode
            )
        }


    }

    private fun looksEncrypted(text: String): Boolean {
        return try {
            val decoded = android.util.Base64.decode(text, android.util.Base64.NO_WRAP)
            decoded.size > 20
        } catch (e: Exception) {
            false
        }
    }
    override fun onResume() {
        super.onResume()


        val peer = intent.getStringExtra("peer_identity") ?: return

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // ✅ remove this chat notification
        nm.cancel(peer.hashCode())

        // ✅ clear stored messages
        MyFirebaseMessagingService.clearChatNotifications(peer)




    }


    private fun triggerImmediateRetry() {

        val workRequest =
            OneTimeWorkRequestBuilder<PendingMessageWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

        WorkManager.getInstance(this).enqueue(workRequest)
    }

    private fun schedulePendingRetry() {

        val request = OneTimeWorkRequestBuilder<PendingMessageWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                10,
                TimeUnit.SECONDS
            )
            .build()

        WorkManager.getInstance(this)
            .enqueueUniqueWork(
                "pending_chat_retry",
                ExistingWorkPolicy.REPLACE,
                request
            )
    }

    private fun formatPhoneNumber(number: String): String {
        val clean = number.replace("\\D".toRegex(), "")

        return when {
            clean.startsWith("91") && clean.length == 12 ->
                "+91 ${clean.substring(2, 7)} ${clean.substring(7)}"
            clean.length == 10 ->
                "+91 ${clean.substring(0, 5)} ${clean.substring(5)}"
            else -> clean
        }
    }



    private fun startChatSTT() {
        if (
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.RECORD_AUDIO
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        tvMicLang.visibility = View.VISIBLE
        tvMicLang.alpha = 0f
        tvMicLang.scaleX = 0.8f
        tvMicLang.scaleY = 0.8f

        tvMicLang.text = languages[spinnerTarget.selectedItemPosition]
            .translateCode.uppercase()

        tvMicLang.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200)
            .start()


        isListening = true

        speechRecognizer.setRecognitionListener(object :
            android.speech.RecognitionListener {

            override fun onReadyForSpeech(params: Bundle?) {}

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                isListening = false
                hideMicBadge()
            }


            override fun onError(error: Int) {
                isListening = false
                hideMicBadge()
            }

            override fun onResults(results: Bundle) {
                isListening = false
                hideMicBadge()
                val matches =
                    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)

                if (!matches.isNullOrEmpty()) {

                    val spokenText = matches[0]

                    LanguageIdentification.getClient()
                        .identifyLanguage(spokenText)
                        .addOnSuccessListener { detected ->

                            val selectedLang =
                                languages[spinnerTarget.selectedItemPosition].translateCode

                            if (detected != "und" && detected != selectedLang) {
                                Toast.makeText(
                                    this@ChatActivity,
                                    "Detected language differs from selected.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                    inputMessage.setText(spokenText)
                    inputMessage.setSelection(spokenText.length)
                }
            }


            override fun onPartialResults(partialResults: Bundle) {
                val partial =
                    partialResults.getStringArrayList(
                        android.speech.SpeechRecognizer.RESULTS_RECOGNITION
                    )
                if (!partial.isNullOrEmpty()) {
                    inputMessage.setText(partial[0])
                    inputMessage.setSelection(inputMessage.text.length)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        speechIntent.putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        )

        val selected = languages[spinnerTarget.selectedItemPosition]

        speechIntent.putExtra(
            RecognizerIntent.EXTRA_LANGUAGE,
            selected.sttLocale
        )

        speechIntent.putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
            selected.sttLocale
        )




        speechRecognizer.startListening(speechIntent)
        tvMicLang.postDelayed({

            if (isFinishing || isDestroyed) return@postDelayed

            if (isListening) {
                stopChatSTT()
            }

        }, 6000) // 6 seconds timeout

    }

    private fun hideMicBadge() {
        tvMicLang.animate()
            .alpha(0f)
            .setDuration(150)
            .withEndAction {
                tvMicLang.visibility = View.GONE
            }
            .start()
    }


    private fun stopChatSTT() {
        tvMicLang.animate()
            .alpha(0f)
            .setDuration(150)
            .withEndAction {
                tvMicLang.visibility = View.GONE
            }
            .start()

        isListening = false
        speechRecognizer.stopListening()
    }


    private fun playTtsAudio(base64: String) {

        val audioBytes = Base64.decode(base64, Base64.DEFAULT)

        val tempFile = File.createTempFile("tts", ".mp3", cacheDir)
        tempFile.writeBytes(audioBytes)

        val mediaPlayer = MediaPlayer().apply {
            setDataSource(tempFile.absolutePath)
            prepare()
            start()
        }

        mediaPlayer.setOnCompletionListener {
            it.release()
            tempFile.delete()
        }
    }






    private fun loadStoredMessages() {
        chatContainer.removeAllViews()
        receivedMessages.clear()

        val me = myIdentity
        val peer = receiverIdentity ?: return


        lifecycleScope.launch {
            val msgs = DbProvider.db.chatDao()
                .getConversation(me, peer)

            msgs.forEach { entity ->

                val cleanText = try {

                    val text = entity.originalText.trim()

                    if (looksEncrypted(text)) {
                        try {
                            CryptoUtils.decrypt(text)
                        } catch (e: Exception) {
                            "Unsupported message"
                        }
                    } else {
                        text
                    }

                } catch (e: Exception) {
                    "Unsupported message"
                }
                val msg = if (entity.fromIdentity == me) {
                    createSenderMessage(entity.messageId, cleanText)
                } else {
                    createReceiverMessage(entity.messageId, entity.fromIdentity, cleanText)
                }

                msg.dbId = entity.id
                receivedMessages.add(msg)
                val safeStatus = when (entity.status) {
                    "PENDING",
                    "FAILED",
                    "SENT",
                    "DELIVERED",
                    "READ" -> entity.status
                    else -> "PENDING"
                }

                if (entity.fromIdentity == myIdentity) {

                    updateMessageStatus(msg, entity.status)


                } else {

                    updateMessageStatus(msg, entity.status)
                }


                // Detect language
                LanguageIdentification.getClient()
                    .identifyLanguage(cleanText)
                    .addOnSuccessListener { lang ->
                        msg.originalLang =
                            if (lang == "und" || lang.isBlank()) "en" else lang

                        // After detecting language → translate
                        translateMessageForDisplay(msg)
                    }
            }
            chatScroll.post {
                if (!suppressAutoScroll) {
                    scrollToBottom()
                }
            }
        }

    }


    private fun isInternetAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun detectOriginalLanguage(msg: ChatMessage) {
        LanguageIdentification.getClient()
            .identifyLanguage(msg.original)
            .addOnSuccessListener { lang ->
                msg.originalLang = if (lang == "und" || lang.isNullOrBlank()) {
                    "en"
                } else {
                    lang
                }
                applyReceiverVisibility()
            }
            .addOnFailureListener {
                msg.originalLang = "en"
                applyReceiverVisibility()
            }
    }

    private fun translateMessageForDisplay(msg: ChatMessage) {

        val selectedLang = languages[spinnerTarget.selectedItemPosition].translateCode
        val originalLang = msg.originalLang ?: "en"

        // --- ENGLISH CACHE ---
        if (originalLang != "en" && msg.englishText == null) {
            translate(msg.original, "en") { en ->
                msg.englishText = en
                msg.englishView.text = en
                applyReceiverVisibility()
            }
        }

        // --- TARGET CACHE ---
        if (selectedLang != "en" && selectedLang != originalLang &&
            !msg.targetTranslations.containsKey(selectedLang)
        ) {
            translate(msg.original, selectedLang) { translated ->
                msg.targetTranslations[selectedLang] = translated
                msg.targetView?.text = translated
                applyReceiverVisibility()
            }
        }

        applyReceiverVisibility()
    }





    private fun applyReceiverVisibility() {

        val selectedLang = languages[spinnerTarget.selectedItemPosition].translateCode

        for (msg in receivedMessages) {

            val originalView = msg.container.getChildAt(0) as TextView
            val englishView = msg.englishView
            val targetView = msg.targetView
            val originalLang = msg.originalLang ?: "en"

            originalView.visibility = View.GONE
            englishView.visibility = View.GONE
            targetView?.visibility = View.GONE

            val isSender = msg.from == myIdentity

            if (isSender) {
                originalView.visibility = View.VISIBLE

                if (originalLang != "en" && msg.englishText != null) {
                    englishView.visibility = View.VISIBLE
                    englishView.text = msg.englishText
                }

            } else {
                originalView.visibility = View.VISIBLE

                if (originalLang != "en" && msg.englishText != null) {
                    englishView.visibility = View.VISIBLE
                    englishView.text = msg.englishText
                }

                if (selectedLang != "en" &&
                    selectedLang != originalLang &&
                    msg.targetTranslations.containsKey(selectedLang)
                ) {
                    targetView?.visibility = View.VISIBLE
                    targetView?.text = msg.targetTranslations[selectedLang]
                }
            }
        }
    }







    private fun sameText(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return a.trim().equals(b.trim(), ignoreCase = true)
    }

    // ================= Dock =================

    private fun setupDock() {
        highlightCurrentPage(dockChats)

        dockChats.setOnClickListener {
            startActivity(Intent(this, ChatListActivity::class.java))
            finish()
        }


        dockTranslate.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        dockCalls.setOnClickListener {
            startActivity(Intent(this, CallActivity::class.java))
            finish()
        }

        dockSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
            finish()
        }
    }

    private fun highlightCurrentPage(current: LinearLayout) {
        val docks = listOf(dockChats, dockTranslate, dockCalls, dockSettings)
        docks.forEach { dock ->
            try {
                val img = dock.getChildAt(0) as ImageView
                val text = dock.getChildAt(1) as TextView
                if (dock == current) {
                    img.setColorFilter(0xFFFFA500.toInt())
                    text.setTextColor(0xFFFFA500.toInt())
                } else {
                    img.setColorFilter(0xFFFFFFFF.toInt())
                    text.setTextColor(0xFFFFFFFF.toInt())
                }
            } catch (_: Exception) { }
        }
    }

    private fun scrollToBottom() {
        chatScroll.post {
            if (!suppressAutoScroll) {
                scrollToBottom()
            }
        }
    }



    private fun sendToBackend(messageId: String, original: String){

        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val from = prefs.getString("identity", "") ?: return
        val to = receiverIdentity ?: return

        val json = JSONObject().apply {
            put("messageId", messageId)
            put("from", from)
            put("to", to)
            put("original", original)
        }

        val body = json.toString()
            .toRequestBody("application/json".toMediaType())

        val req = Request.Builder()
            .url("${NetworkConfig.BASE_URL}/chat/send")
            .post(body)
            .build()

        client.newCall(req).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {
                Log.d("Retry", "Initial send failed")
                schedulePendingRetry()
            }

            override fun onResponse(call: Call, response: Response) {

                response.use {

                    val bodyStr = it.body?.string() ?: "{}"

                    if (it.isSuccessful) {

                        CoroutineScope(Dispatchers.IO).launch {

                            DbProvider.db.chatDao().advanceStatus(
                                messageId,
                                "SENT"
                            )

                            Log.d("CHAT_STATUS", "$messageId -> SENT")

                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                receivedMessages
                                    .find { msg -> msg.messageId == messageId }
                                    ?.let { msg ->

                                        updateMessageStatus(msg, "SENT")

                                    }

                            }

                        }

                    }

                }

            }
        })
    }






    private val chatReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {


            val from = intent?.getStringExtra("from") ?: return
            val original = intent?.getStringExtra("original") ?: return

            if (original.isEmpty()) return

            val cleanOriginal = try {

                if (looksEncrypted(original)) {
                    CryptoUtils.decrypt(original)
                } else {
                    original
                }

            } catch (e: Exception) {

                "Unsupported message"
            }

            val fromNorm = PhoneUtils.normalizeIdentity(from)
            if (fromNorm == myIdentity) return

            val messageId = intent?.getStringExtra("messageId") ?: UUID.randomUUID().toString()

            // 🔥 Prevent duplicate messages
            if (receivedMessages.any { it.messageId == messageId }) {
                return
            }

            val msg =
                createReceiverMessage(
                    messageId,
                    from,
                    cleanOriginal
                )
            receivedMessages.add(msg)
            detectOriginalLanguage(msg)





            // English (store once)
            translate(cleanOriginal, "en") { translated ->
                msg.englishText = translated
                msg.englishView.text = translated
                applyReceiverVisibility()

                val selectedLang =
                    languages[spinnerTarget.selectedItemPosition].translateCode

                if (isTtsEnabled && selectedLang == "en") {
                    requestTts(translated, "en")
                }
            }


            val selectedLang =
                languages[spinnerTarget.selectedItemPosition].translateCode


            if (selectedLang != "en") {
                translate(cleanOriginal, selectedLang) { translated ->
                    msg.targetTranslations[selectedLang] = translated
                    msg.targetView?.text = translated
                    applyReceiverVisibility()

                    if (isTtsEnabled) {
                        requestTts(translated, selectedLang)
                    }
                }
            }





        }

    }

    private val deliveredReceiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context?, intent: Intent?) {

            val messageId = intent?.getStringExtra("messageId") ?: return

            receivedMessages.find { it.messageId == messageId }?.let {
                Log.d("CHAT_STATUS", "$messageId -> DELIVERED")
                updateMessageStatus(it, "DELIVERED")

                lifecycleScope.launch {
                    DbProvider.db.chatDao().advanceStatus(
                        messageId,
                        "DELIVERED"
                    )
                }
            }
        }
    }

    private val readReceiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context?, intent: Intent?) {
                val messageId = intent?.getStringExtra("messageId") ?: return
                receivedMessages.forEach {

                    if (it.messageId == messageId && it.from == myIdentity) {
                        Log.d("CHAT_STATUS", "$messageId -> READ")
                        updateMessageStatus(it, "READ")

                        lifecycleScope.launch {
                            DbProvider.db.chatDao().advanceStatus(
                                it.messageId,
                                "READ"
                            )
                        }
                    }
                }

        }
    }


    private fun requestTts(text: String, lang: String) {

        val json = JSONObject().apply {
            put("text", text)
            put("lang", lang)
            put("gender", "female")
        }

        val body = json.toString()
            .toRequestBody("application/json".toMediaType())

        val req = Request.Builder()
            .url("${NetworkConfig.BASE_URL}/chat/tts")
            .post(body)
            .build()

        client.newCall(req).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {}

            override fun onResponse(call: Call, response: Response) {

                response.use {

                    val result = it.body?.string() ?: return

                    val audio = JSONObject(result).optString("audio")

                    if (audio.isNotEmpty()) {

                        runOnUiThread {
                            playTtsAudio(audio)
                        }

                    }

                }

            }
        })
    }


    // ================= UI Bubble =================





    @RequiresApi(Build.VERSION_CODES.O)
    override fun onStart() {
        super.onStart()
        AppVisibility.currentChatPeer = receiverIdentity
        val filter = IntentFilter(ACTION_CHAT_MESSAGE)

        registerReceiver(
            chatReceiver,
            filter,
            Context.RECEIVER_NOT_EXPORTED
        )

        registerReceiver(
            deliveredReceiver,
            IntentFilter("ACTION_MESSAGE_DELIVERED"),
            Context.RECEIVER_NOT_EXPORTED
        )

        registerReceiver(
            readReceiver,
            IntentFilter("ACTION_MESSAGE_READ"),
            Context.RECEIVER_NOT_EXPORTED
        )

        lifecycleScope.launch {

            val dao = DbProvider.db.chatDao()
            val messages = dao.getConversation(myIdentity, receiverIdentity!!)

            messages.forEach {

                if (
                    it.fromIdentity != myIdentity &&
                    !it.readSynced &&
                    it.status == "DELIVERED"
                ) {





                    notifyMessageReadToServer(it.messageId)


                }
            }
        }
    }

    private fun notifyMessageReadToServer(messageId: String) {

        val json = JSONObject().apply {
            put("messageId", messageId)
            put("reader", myIdentity)
        }

        val body = json.toString()
            .toRequestBody("application/json".toMediaType())

        val req = Request.Builder()
            .url("${NetworkConfig.BASE_URL}/chat/read")
            .post(body)
            .build()

        client.newCall(req).enqueue(object : Callback {

            override fun onFailure(
                call: Call,
                e: IOException
            ) {

                CoroutineScope(Dispatchers.IO).launch {

                    DbProvider.db.chatDao()
                        .markReadUnsynced(messageId)

                }
            }

            override fun onResponse(call: Call, response: Response) {

                response.use {

                    if (it.isSuccessful) {

                        CoroutineScope(Dispatchers.IO).launch {
                            DbProvider.db.chatDao().markReadSynced(messageId)
                        }

                    }

                }
            }
            })
    }

    private fun createSenderMessage(messageId: String, message: String): ChatMessage{

        // Full-width row (used for selection highlight)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

// Actual message bubble
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(40, 8, 8, 8)
            }
        }

        val originalView = TextView(this).apply {
            text = message
            setTextColor(Color.WHITE)
            setPadding(24, 14, 24, 14)
            background = getDrawable(R.drawable.bg_original_sender)
        }
        val statusView = TextView(this).apply {
            text = "⏳"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.END
        }

        val englishView = TextView(this).apply {
            text = "Translating..."
            setTextColor(Color.WHITE)
            setPadding(20, 10, 20, 10)
            background = getDrawable(R.drawable.bg_translated_sender)
        }

        container.addView(originalView)
        container.addView(englishView)
        container.addView(statusView)
        row.addView(container)
        chatContainer.addView(row)

        row.isClickable = true
        row.isFocusable = true

        // ✅ CREATE msg FIRST
        val msg = ChatMessage(
            messageId = messageId,
            from = myIdentity,
            original = message,
            container = container,
            englishView = englishView,
            targetView = null
        )

        msg.statusView = statusView

        // ✅ NOW msg is available
        row.setOnLongClickListener {

            if (!selectionMode) {

                enterSelectionMode()

            }

            if (selectedMessages.contains(msg)) {

                selectedMessages.remove(msg)

                row.setBackgroundColor(Color.TRANSPARENT)

            } else {

                selectedMessages.add(msg)

               row.setBackgroundColor(0x2233B5E5)

            }

            tvTitle.text = "${selectedMessages.size} selected"

            if (selectedMessages.isEmpty()) {

                exitSelectionMode()

            }

            true
        }

       row.setOnClickListener {

            if (!selectionMode) return@setOnClickListener

            if (selectedMessages.contains(msg)) {

                selectedMessages.remove(msg)

                row.setBackgroundColor(Color.TRANSPARENT)

            } else {

                selectedMessages.add(msg)

              row.setBackgroundColor(0x2233B5E5)

            }

            tvTitle.text = "${selectedMessages.size} selected"

            if (selectedMessages.isEmpty()) {

                exitSelectionMode()
            }
        }

        return msg
    }


    private fun updateMessageStatus(
        msg: ChatMessage,
        newStatus: String
    ) {

        val order = mapOf(
            "PENDING" to 0,
            "FAILED" to 0,
            "SENT" to 1,
            "DELIVERED" to 2,
            "READ" to 3
        )

        val current =
            order[msg.currentStatus] ?: 0

        val incoming =
            order[newStatus] ?: 0

        // ❌ Ignore older updates
        if (incoming < current) {
            android.util.Log.d(
                "CHAT_STATUS",
                "Ignoring ${msg.currentStatus} -> $newStatus"
            )
            return
        }
        if (incoming == current) {
            return
        }
        msg.currentStatus = newStatus

        val view = msg.statusView ?: return

        when (newStatus) {

            "PENDING" -> {
                view.text = "⏳"
                view.setTextColor(Color.GRAY)
            }

            "FAILED" -> {
                view.text = "❌"
                view.setTextColor(Color.RED)
            }

            "SENT" -> {
                view.text = "✓"
                view.setTextColor(Color.GRAY)
            }

            "RECEIVED",
            "DELIVERED" -> {
                view.text = "✓✓"
                view.setTextColor(Color.GRAY)
            }

            "READ" -> {
                view.text = "✓✓"
                view.setTextColor(Color.BLUE)
            }
        }

        android.util.Log.d(
            "CHAT_STATUS",
            "${msg.messageId} UI -> $newStatus"
        )
    }

    private fun createReceiverMessage(messageId: String, from: String, message: String): ChatMessage {

        // Full-width row
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

// Bubble
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(8, 8, 40, 8)
            }
        }

        val originalView = TextView(this).apply {
            text = message
            setPadding(24, 14, 24, 14)
            background = getDrawable(R.drawable.bg_original_receiver)
        }

        val englishView = TextView(this).apply {
            text = "Translating..."
            setPadding(20, 10, 20, 10)
            background = getDrawable(R.drawable.bg_translated_receiver)
        }

        val targetView = TextView(this).apply {
            text = "Translating..."
            setPadding(20, 10, 20, 10)
            background = getDrawable(R.drawable.bg_translated_receiver)
        }

        container.addView(originalView)
        container.addView(englishView)
        container.addView(targetView)
        row.addView(container)
        chatContainer.addView(row)

        row.isClickable = true
        row.isFocusable = true

        // ✅ CREATE msg FIRST
        val msg = ChatMessage(
            messageId = messageId,
            from = from,
            original = message,
            container = container,
            englishView = englishView,
            targetView = targetView
        )

        // ✅ NOW msg exists
        row.setOnLongClickListener {

            if (!selectionMode) {

                enterSelectionMode()

            }

            if (selectedMessages.contains(msg)) {

                selectedMessages.remove(msg)

              row.setBackgroundColor(Color.TRANSPARENT)

            } else {

                selectedMessages.add(msg)

                row.setBackgroundColor(0x2233B5E5)

            }

            tvTitle.text = "${selectedMessages.size} selected"

            if (selectedMessages.isEmpty()) {

                exitSelectionMode()

            }

            true
        }

       row.setOnClickListener {

            if (!selectionMode) return@setOnClickListener

            if (selectedMessages.contains(msg)) {

                selectedMessages.remove(msg)

               row.setBackgroundColor(Color.TRANSPARENT)

            } else {

                selectedMessages.add(msg)

                row.setBackgroundColor(0x2233B5E5)

            }

            tvTitle.text = "${selectedMessages.size} selected"

            if (selectedMessages.isEmpty()) {

                exitSelectionMode()
            }
        }

        return msg
    }

    private fun translate(
        text: String,
        target: String,
        onResult: (String) -> Unit
    ) {

        val json = JSONObject().apply {
            put("text", text)
            put("targetLang", target)
        }

        val body = json.toString()
            .toRequestBody("application/json".toMediaType())

        val req = Request.Builder()
            .url("${NetworkConfig.BASE_URL}/chat/translate")
            .post(body)
            .build()

        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    onResult(text) }
            }

            override fun onResponse(call: Call, response: Response) {

                response.use {

                    val result = it.body?.string()

                    val translatedRaw =
                        JSONObject(result ?: "{}")
                            .optString("translated", text)

                    val translated = try {

                        if (looksEncrypted(translatedRaw)) {
                            CryptoUtils.decrypt(translatedRaw)
                        } else {
                            translatedRaw
                        }

                    } catch (e: Exception) {

                        "Translation unavailable"

                    }

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        onResult(translated)

                    }

                }

            }
        })
    }






    private fun deleteMessageFromServer(messageId: String) {

        val json = JSONObject().apply {
            put("messageId", messageId)
        }

        val body = json.toString()
            .toRequestBody("application/json".toMediaType())

        val req = Request.Builder()
            .url("${NetworkConfig.BASE_URL}/chat/delete")
            .post(body)
            .build()

        client.newCall(req).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {}

            override fun onResponse(call: Call, response: Response) {

                response.use {
                    // nothing
                }

            }
        })
    }


    private fun enterSelectionMode() {

        selectionMode = true

        spinnerTarget.visibility = View.GONE

        findViewById<ImageButton>(R.id.btnTtsToggle).visibility = View.GONE

        btnDeleteSelected.visibility = View.VISIBLE

        btnCloseSelection.visibility = View.VISIBLE

        tvTitle.text = "${selectedMessages.size} selected"

    }


    private fun exitSelectionMode() {

        selectionMode = false
        selectedMessages.forEach {

            it.container.setBackgroundColor(Color.TRANSPARENT)

        }
        selectedMessages.clear()

        spinnerTarget.visibility = View.VISIBLE

        findViewById<ImageButton>(R.id.btnTtsToggle).visibility = View.VISIBLE

        btnDeleteSelected.visibility = View.GONE

        btnCloseSelection.visibility = View.GONE

        receiverIdentity?.let {

            val name = PhoneUtils.getDisplayName(this, it)

            val number = PhoneUtils.formatInternational(it)

            if (name == number)
                tvTitle.text = number
            else
                tvTitle.text = "$name\n$number"

        }

    }



    override fun onStop() {
        super.onStop()
        AppVisibility.currentChatPeer = null
        // 🔥 FORCE MARK READ WHEN LEAVING CHAT
        lifecycleScope.launch {
            DbProvider.db.chatDao()
                .markChatRead(myIdentity, receiverIdentity!!)
        }
        unregisterReceiver(chatReceiver)
        unregisterReceiver(deliveredReceiver)
        unregisterReceiver(readReceiver)
    }


    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == 6001) {

            if (
                grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {

                startChatSTT()

            } else {

                Toast.makeText(
                    this,
                    "Microphone permission is required for voice input",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer.destroy()
    }


}