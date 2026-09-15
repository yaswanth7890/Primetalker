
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
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlin.coroutines.resume
import androidx.activity.OnBackPressedCallback


class ChatActivity : AppCompatActivity() {
    private val client = OkHttpClient()
    private var suppressAutoScroll = false

    private var isChatAtBottom = true
    private var isInitialChatLoad = true
    private var initialChatPositioned = false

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
    private var chatNetworkCallback: ConnectivityManager.NetworkCallback? = null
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
        val row: LinearLayout,
        val container: LinearLayout,
        val englishView: TextView,
        val targetView: TextView?,
        var englishText: String? = null,
        var targetTranslations: MutableMap<String, String> = mutableMapOf(),
        var originalLang: String? = null,
        var dbId: Long? = null,
        var statusView: TextView? = null,
        var currentStatus: String? = null
    )



    private val receivedMessages = mutableListOf<ChatMessage>()



    // Dock
    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout
    private lateinit var bottomDock: View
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
        bottomDock = findViewById(R.id.bottomDock)
        chatScroll = findViewById(R.id.chatScroll)

        chatScroll.setOnScrollChangeListener { _, _, _, _, _ ->
            if (suppressAutoScroll) return@setOnScrollChangeListener
            isChatAtBottom = isScrollAtBottom()
        }
        keepChatBottomAnchored()
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->

            val keyboardVisible =
                insets.isVisible(WindowInsetsCompat.Type.ime())

            bottomDock.visibility =
                if (keyboardVisible) {
                    View.GONE
                } else {
                    View.VISIBLE
                }

            insets
        }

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
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {

            override fun handleOnBackPressed() {

                if (btnCloseSelection.visibility == View.VISIBLE) {

                    // Selection mode is active.
                    // Run the same logic as pressing Cancel/Close.
                    btnCloseSelection.performClick()

                } else {

                    // No messages are selected, so close the activity normally.
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })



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

                                chatContainer.removeView(msg.row)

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
                    tvMicLang.text = lang.uppercase()

                    val currentScroll = chatScroll.scrollY
                    suppressAutoScroll = true

                    lifecycleScope.launch {

                        // Resolve every message's translation for the NEW
                        // language in parallel, off the main thread, before
                        // touching any view.
                        val resolved = coroutineScope {
                            receivedMessages.map { msg ->
                                async(Dispatchers.IO) {
                                    val isSender = msg.from == myIdentity
                                    val originalLang = msg.originalLang
                                        ?: identifyLanguageAwait(msg.original).also { msg.originalLang = it }

                                    val english = msg.englishText
                                        ?: if (originalLang != "en") translateAwait(msg.original, "en") else null

                                    val target = msg.targetTranslations[lang]
                                        ?: if (!isSender && lang != "en" && lang != originalLang) {
                                            translateAwait(msg.original, lang)
                                        } else null

                                    Triple(msg, english, target)
                                }
                            }.awaitAll()
                        }

                        if (isFinishing || isDestroyed) return@launch

                        resolved.forEach { (msg, english, target) ->
                            english?.let { msg.englishText = it }
                            target?.let { msg.targetTranslations[lang] = it }
                        }

                        applyReceiverVisibility()

                        chatScroll.scrollTo(0, currentScroll)
                        suppressAutoScroll = false
                    }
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
                // Immediately show the newly sent message
                isChatAtBottom = true
                scrollToBottom(force = true)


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

        registerChatNetworkCallback()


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

        suppressAutoScroll = true

        lifecycleScope.launch {

            val msgs = DbProvider.db.chatDao().getConversation(me, peer)
            val targetLang = languages[spinnerTarget.selectedItemPosition].translateCode

            val cleaned = msgs.map { entity ->
                val text = entity.originalText.trim()
                val clean = try {
                    if (looksEncrypted(text)) {
                        try { CryptoUtils.decrypt(text) } catch (e: Exception) { "Unsupported message" }
                    } else text
                } catch (e: Exception) { "Unsupported message" }
                entity to clean
            }

            // Resolve ALL messages' language + translations in parallel, off
            // the main thread, BEFORE a single view is created. This is what
            // removes the staggered bubble growth that caused the flicker.
            val resolvedList = coroutineScope {
                cleaned.map { (entity, clean) ->
                    async(Dispatchers.IO) {
                        val isSender = entity.fromIdentity == me
                        Triple(entity, clean, resolveMessage(clean, isSender, targetLang))
                    }
                }.awaitAll()
            }

            if (isFinishing || isDestroyed) return@launch

            resolvedList.forEach { (entity, clean, r) ->
                val msg = if (entity.fromIdentity == me) {
                    createSenderMessage(entity.messageId, clean)
                } else {
                    createReceiverMessage(entity.messageId, entity.fromIdentity, clean)
                }

                msg.dbId = entity.id
                msg.originalLang = r.originalLang
                msg.englishText = r.englishText
                r.targetText?.let { msg.targetTranslations[targetLang] = it }

                receivedMessages.add(msg)
                updateMessageStatus(msg, entity.status)
            }

            // Single visibility pass for the whole conversation — not one per message.
            applyReceiverVisibility()

            chatScroll.post {
                isInitialChatLoad = true
                isChatAtBottom = true
                suppressAutoScroll = false
                scrollToBottom(force = true)

                chatScroll.postDelayed({
                    isInitialChatLoad = false
                }, 500)
            }
        }
    }


    private fun isInternetAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerChatNetworkCallback() {

        val cm =
            getSystemService(Context.CONNECTIVITY_SERVICE)
                    as ConnectivityManager

        if (chatNetworkCallback != null) return

        chatNetworkCallback =
            object : ConnectivityManager.NetworkCallback() {

                override fun onAvailable(network: Network) {
                    super.onAvailable(network)

                    runOnUiThread {

                        if (isFinishing || isDestroyed) return@runOnUiThread

                        Log.d(
                            "CHAT_NETWORK",
                            "Internet restored - retrying translations"
                        )

                        receivedMessages.forEach { msg ->
                            translateMessageForDisplay(msg)
                        }
                    }
                }
            }

        val request =
            NetworkRequest.Builder()
                .addCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                )
                .build()

        cm.registerNetworkCallback(
            request,
            chatNetworkCallback!!
        )
    }

    private fun unregisterChatNetworkCallback() {

        val cm =
            getSystemService(Context.CONNECTIVITY_SERVICE)
                    as ConnectivityManager

        chatNetworkCallback?.let { callback ->

            try {
                cm.unregisterNetworkCallback(callback)
            } catch (e: Exception) {
                Log.w(
                    "CHAT_NETWORK",
                    "Network callback already unregistered"
                )
            }
        }

        chatNetworkCallback = null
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

                if (en == null) {
                    msg.englishText = null
                    msg.englishView.text = ""
                    msg.englishView.visibility = View.GONE
                    return@translate
                }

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

                if (translated == null) {
                    msg.targetTranslations.remove(selectedLang)
                    msg.targetView?.text = ""
                    msg.targetView?.visibility = View.GONE
                    return@translate
                }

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

    private fun keepChatBottomAnchored() {

        chatContainer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->

            if (suppressAutoScroll) return@addOnLayoutChangeListener

            if (isInitialChatLoad || isChatAtBottom) {
                chatScroll.post {
                    chatScroll.fullScroll(ScrollView.FOCUS_DOWN)
                    isChatAtBottom = true
                }
            }
        }
    }

    private fun scrollToBottom(force: Boolean = false) {
        if (suppressAutoScroll) return

        if (!force && !isChatAtBottom) return

        chatScroll.post {
            chatScroll.fullScroll(ScrollView.FOCUS_DOWN)
            isChatAtBottom = true
        }
    }

    private fun isScrollAtBottom(): Boolean {
        val child = chatScroll.getChildAt(0) ?: return true

        val viewportBottom =
            chatScroll.scrollY + chatScroll.height

        return viewportBottom >= child.height - 24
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

// Only auto-scroll if the user was already at the bottom.
            scrollToBottom()




            // English (store once)
            translate(cleanOriginal, "en") { translated ->

                if (translated == null) {
                    msg.englishText = null
                    msg.englishView.text = ""
                    msg.englishView.visibility = View.GONE
                    applyReceiverVisibility()
                    return@translate
                }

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

                    if (translated == null) {
                        msg.targetTranslations.remove(selectedLang)
                        msg.targetView?.text = ""
                        msg.targetView?.visibility = View.GONE
                        applyReceiverVisibility()
                        return@translate
                    }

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
            text = ""
            setTextColor(Color.WHITE)
            setPadding(20, 10, 20, 10)
            background = getDrawable(R.drawable.bg_translated_sender)
            visibility = View.GONE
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
            row = row,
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

        val current = msg.currentStatus

        // First status ever applied to this ChatMessage instance.
        // Always apply it directly — there is nothing to compare against yet.
        if (current == null) {
            msg.currentStatus = newStatus
            renderStatusIcon(msg, newStatus)
            android.util.Log.d("CHAT_STATUS", "${msg.messageId} UI -> $newStatus (first)")
            return
        }

        val currentRank = order[current] ?: 0
        val incomingRank = order[newStatus] ?: 0

        // ❌ Ignore strictly older updates
        if (incomingRank < currentRank) {
            android.util.Log.d(
                "CHAT_STATUS",
                "Ignoring $current -> $newStatus"
            )
            return
        }
        if (incomingRank == currentRank && current == newStatus) {
            return
        }

        msg.currentStatus = newStatus
        renderStatusIcon(msg, newStatus)

        android.util.Log.d(
            "CHAT_STATUS",
            "${msg.messageId} UI -> $newStatus"
        )
    }

    private fun renderStatusIcon(msg: ChatMessage, status: String) {

        val view = msg.statusView ?: return

        when (status) {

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
            text = ""
            setPadding(20, 10, 20, 10)
            background = getDrawable(R.drawable.bg_translated_receiver)
            visibility = View.GONE
        }

        val targetView = TextView(this).apply {
            text = ""
            setPadding(20, 10, 20, 10)
            background = getDrawable(R.drawable.bg_translated_receiver)
            visibility = View.GONE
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
            row = row,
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
        onResult: (String?) -> Unit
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

                    // Translation failed.
                    // Do NOT use the original text as translated text.
                    onResult(null)
                }
            }

            override fun onResponse(call: Call, response: Response) {

                response.use {

                    val result = it.body?.string()

                    if (!it.isSuccessful) {
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            onResult(null)
                        }
                        return
                    }

                    val translatedRaw =
                        JSONObject(result ?: "{}")
                            .optString("translated", "")
                    if (translatedRaw.isBlank()) {
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            onResult(null)
                        }
                        return
                    }
                    val translated = try {

                        if (looksEncrypted(translatedRaw)) {
                            CryptoUtils.decrypt(translatedRaw)
                        } else {
                            translatedRaw
                        }

                    } catch (e: Exception) {

                        null

                    }

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        onResult(translated)

                    }

                }

            }
        })
    }


    private data class ResolvedMsg(
        val originalLang: String,
        val englishText: String?,
        val targetText: String?
    )

    /** Coroutine wrapper around ML Kit language ID — lets us await it instead of using a callback. */
    private suspend fun identifyLanguageAwait(text: String): String =
        suspendCancellableCoroutine { cont ->
            LanguageIdentification.getClient()
                .identifyLanguage(text)
                .addOnSuccessListener { lang ->
                    if (cont.isActive) cont.resume(if (lang == "und" || lang.isBlank()) "en" else lang)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume("en")
                }
        }

    /** Coroutine wrapper around your existing /chat/translate call. */
    private suspend fun translateAwait(text: String, target: String): String? =
        suspendCancellableCoroutine { cont ->
            val json = JSONObject().apply {
                put("text", text)
                put("targetLang", target)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url("${NetworkConfig.BASE_URL}/chat/translate")
                .post(body)
                .build()

            val call = client.newCall(req)
            cont.invokeOnCancellation { call.cancel() }

            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        val result = it.body?.string()
                        val translatedRaw = JSONObject(result ?: "{}").optString("translated", " ")
                        if (translatedRaw.isBlank()) {
                            if (cont.isActive) {
                                cont.resume(null)
                            }
                            return
                        }
                        val translated = try {
                            if (looksEncrypted(translatedRaw)) CryptoUtils.decrypt(translatedRaw) else translatedRaw
                        } catch (e: Exception) {
                            null
                        }
                        if (cont.isActive) cont.resume(translated)
                    }
                }
            })
        }

    /** Resolves language + English + target translation for ONE message, fully, before any view exists. */
    private suspend fun resolveMessage(
        text: String,
        isSender: Boolean,
        targetLang: String
    ): ResolvedMsg {
        val lang = identifyLanguageAwait(text)
        val english = if (lang != "en") translateAwait(text, "en") else null
        val needsTarget = !isSender && targetLang != "en" && targetLang != lang
        val target = if (needsTarget) translateAwait(text, targetLang) else null
        return ResolvedMsg(lang, english, target)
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
            it.row.setBackgroundColor(Color.TRANSPARENT)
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
        unregisterChatNetworkCallback()
        super.onDestroy()
        speechRecognizer.destroy()
    }


}
