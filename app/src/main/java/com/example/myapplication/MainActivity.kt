package com.example.myapplication

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import java.io.IOException
import android.os.Handler
import android.os.Looper
import java.util.*
import android.util.Log
import android.view.View
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONObject
import androidx.work.*
import java.util.concurrent.TimeUnit
import com.primetalker.app.R
import androidx.core.view.WindowCompat
import android.content.ClipData
import android.content.ClipboardManager
import android.view.inputmethod.InputMethodManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.graphics.drawable.Drawable


class MainActivity : AppCompatActivity() {

    private lateinit var spinnerSource: Spinner
    private lateinit var spinnerTarget: Spinner
    private lateinit var inputEditText: EditText
    private lateinit var outputTextView: TextView
    private lateinit var txtCharCount: TextView
    private lateinit var btnTranslate: ImageButton
    private lateinit var btnSwap: ImageView

    private var tts: TextToSpeech? = null
    private var translator: Translator? = null
    private var currentTTSLocale: Locale? = null
    private var exitingApp = false


    private var isSpeaking = false
    private var ttsChunks: List<String> = emptyList()
    private var currentTtsChunkIndex = 0

    private var btnSpeakOut: ImageButton? = null
    private var originalSpeakDrawable: Drawable? = null

    // Dock icons
    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout

    private val languageItems = listOf(

        "English" to TranslateLanguage.ENGLISH,

        // Indian Languages
        "Hindi" to TranslateLanguage.HINDI,
        "Telugu" to TranslateLanguage.TELUGU,
        "Tamil" to TranslateLanguage.TAMIL,
        "Kannada" to TranslateLanguage.KANNADA,
        "Marathi" to TranslateLanguage.MARATHI,
        "Bengali" to TranslateLanguage.BENGALI,
        "Gujarati" to TranslateLanguage.GUJARATI,
        "Urdu" to TranslateLanguage.URDU,

        // Middle East
        "Arabic" to TranslateLanguage.ARABIC,

        // Asian Languages
        "Chinese" to TranslateLanguage.CHINESE,
        "Japanese" to TranslateLanguage.JAPANESE,
        "Korean" to TranslateLanguage.KOREAN,
        "Indonesian" to TranslateLanguage.INDONESIAN,
        "Thai" to TranslateLanguage.THAI,
        "Vietnamese" to TranslateLanguage.VIETNAMESE,

        // European Languages
        "Spanish" to TranslateLanguage.SPANISH,
        "French" to TranslateLanguage.FRENCH,
        "German" to TranslateLanguage.GERMAN,
        "Italian" to TranslateLanguage.ITALIAN,
        "Portuguese" to TranslateLanguage.PORTUGUESE,
        "Russian" to TranslateLanguage.RUSSIAN,
        "Dutch" to TranslateLanguage.DUTCH,
        "Polish" to TranslateLanguage.POLISH,
        "Turkish" to TranslateLanguage.TURKISH,

        // More Supported
        "Romanian" to TranslateLanguage.ROMANIAN,
        "Greek" to TranslateLanguage.GREEK,
        "Czech" to TranslateLanguage.CZECH,
        "Ukrainian" to TranslateLanguage.UKRAINIAN
    )

    private val languageLocaleMap = mapOf(
        TranslateLanguage.ENGLISH to Locale.ENGLISH,
        TranslateLanguage.HINDI to Locale("hi"),
        TranslateLanguage.TELUGU to Locale("te"),
        TranslateLanguage.FRENCH to Locale.FRENCH,
        TranslateLanguage.SPANISH to Locale("es"),
        TranslateLanguage.GERMAN to Locale.GERMAN,
        TranslateLanguage.CHINESE to Locale.CHINESE,
        TranslateLanguage.JAPANESE to Locale.JAPANESE,
        TranslateLanguage.KOREAN to Locale.KOREAN,
        TranslateLanguage.ARABIC to Locale("ar"),
        TranslateLanguage.RUSSIAN to Locale("ru"),
        TranslateLanguage.TAMIL to Locale("ta"),
        TranslateLanguage.KANNADA to Locale("kn"),
        TranslateLanguage.MARATHI to Locale("mr"),
        TranslateLanguage.BENGALI to Locale("bn"),
        TranslateLanguage.GUJARATI to Locale("gu"),
        TranslateLanguage.URDU to Locale("ur"),
        TranslateLanguage.ITALIAN to Locale.ITALIAN,
        TranslateLanguage.PORTUGUESE to Locale("pt"),
        TranslateLanguage.INDONESIAN to Locale("id"),
        TranslateLanguage.THAI to Locale("th"),
        TranslateLanguage.VIETNAMESE to Locale("vi"),
        TranslateLanguage.RUSSIAN to Locale("ru"),
        TranslateLanguage.DUTCH to Locale("nl"),
        TranslateLanguage.POLISH to Locale("pl"),
        TranslateLanguage.TURKISH to Locale("tr"),
        TranslateLanguage.ROMANIAN to Locale("ro"),
        TranslateLanguage.GREEK to Locale("el"),
        TranslateLanguage.CZECH to Locale("cs"),
        TranslateLanguage.UKRAINIAN to Locale("uk")
    )

    private val transliterationMap = mapOf(
        TranslateLanguage.HINDI to "hi-t-i0-und",
        TranslateLanguage.TELUGU to "te-t-i0-und",
        TranslateLanguage.TAMIL to "ta-t-i0-und",
        TranslateLanguage.KANNADA to "kn-t-i0-und",
        TranslateLanguage.MARATHI to "mr-t-i0-und",
        TranslateLanguage.BENGALI to "bn-t-i0-und",
        TranslateLanguage.GUJARATI to "gu-t-i0-und",
        TranslateLanguage.URDU to "ur-t-i0-und",


    )

    private val voiceInputLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val list = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spoken = list?.firstOrNull().orEmpty()
                inputEditText.setText(spoken)
                if (spoken.isNotEmpty()) detectLanguage(spoken)
            }
        }
    private fun isInternetAvailable(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun updateSpeakButton() {

        if (isSpeaking) {

            btnSpeakOut?.setImageResource(
                android.R.drawable.ic_media_pause
            )

        } else {

            // Restore the exact original Speak icon from XML
            btnSpeakOut?.setImageDrawable(
                originalSpeakDrawable
            )
        }
    }

    private fun setTranslateButtonEnabled(enabled: Boolean) {

        btnTranslate.isEnabled = enabled

        btnTranslate.alpha =
            if (enabled) 1f else 0.5f

        btnTranslate.contentDescription =
            if (enabled) "Translate" else "Translating"
    }

    private suspend fun isServerAlive(): Boolean {

        return try {
            val client = OkHttpClient.Builder()
                .connectTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                .build()

            val request = Request.Builder()
                .url("${NetworkConfig.BASE_URL}/health")
                .build()

            val response = client.newCall(request).execute()

            val body = response.body?.string().orEmpty()

            // ✅ STRICT VALIDATION
            response.isSuccessful && body.contains("ok")

        } catch (e: Exception) {
            false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_main)

        val workRequest =
            PeriodicWorkRequestBuilder<PendingMessageWorker>(
                15, TimeUnit.MINUTES
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "retry_pending_messages",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
        triggerImmediateRetry()
        if (!isInternetAvailable()) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show()
        }

        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val identity = prefs.getString("identity", null)


        val root = findViewById<View>(android.R.id.content)
        root.alpha = 0f
        root.animate()
            .alpha(1f)
            .setDuration(400)
            .start()


        val refreshToken =
            prefs.getString("refresh_token", null)

        if (identity.isNullOrBlank() ||
            refreshToken.isNullOrBlank()
        ) {

            Log.w(
                "MainActivity",
                "❌ No active login credentials → opening LoginActivity"
            )

            startActivity(
                Intent(this, LoginActivity::class.java)
            )

            finish()
            return
        }

        Log.d(
            "MainActivity",
            "✅ Active login credentials found"
        )
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->

                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val identity = prefs.getString("identity", null)

                if (identity == null) return@addOnSuccessListener

                // 🔥 ONLY SEND IF INTERNET AVAILABLE
                if (!isInternetAvailable()) return@addOnSuccessListener

                val json = JSONObject().apply {
                    put("identity", identity)
                    put("phone", identity)
                    put("fcm_token", token)
                }

                val body = json.toString()
                    .toRequestBody("application/json".toMediaType())

                val req = Request.Builder()
                    .url("${NetworkConfig.BASE_URL}/register")
                    .post(body)
                    .build()

                OkHttpClient().newCall(req).enqueue(object: Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        Log.e("FCM", "❌ Server not reachable")
                    }

                    override fun onResponse(call: Call, response: Response) {
                        Log.d("FCM", "✅ Registered")
                    }
                })
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "FCM failed: ${e.message}")
        }
        lifecycleScope.launch {

            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)

            val identity = PhoneUtils.normalizeIdentity(
                prefs.getString("identity", "")!!
            )

            if (!isInternetAvailable()) {
                Log.w("MainActivity", "⚠️ No internet → skip sync")
                return@launch
            }

            val serverAlive = isServerAlive()

            if (!serverAlive) {
                Log.w("MainActivity", "⚠️ Server down → skip sync")
                return@launch
            }

            try {
                ChatHistorySync.sync(this@MainActivity, identity)
            } catch (e: Exception) {
                Log.e("MainActivity", "❌ Sync failed safely")
            }
        }






        // Translation UI
        spinnerSource = findViewById(R.id.spinnerSource)
        spinnerTarget = findViewById(R.id.spinnerTarget)
        inputEditText = findViewById(R.id.inputEditText)
        outputTextView = findViewById(R.id.outputTextView)
        txtCharCount = findViewById(R.id.txtCharCount)
        val btnVoice = findViewById<ImageButton>(R.id.btnVoice)
        btnTranslate = findViewById(R.id.btnTranslate)
        btnSpeakOut = findViewById(R.id.btnSpeakOut)
        originalSpeakDrawable = btnSpeakOut?.drawable
        val btnCopy = findViewById<ImageButton>(R.id.btnCopy)
        btnSwap = findViewById(R.id.btnSwap)



        // Dock icons
        dockChats = findViewById(R.id.dock_chats_layout)
        dockTranslate = findViewById(R.id.dock_translate_layout)
        dockCalls = findViewById(R.id.dock_calls_layout)
        dockSettings = findViewById(R.id.dock_settings_layout)

        setupDock()
        setupKeyboardDockHandling()
        val names = languageItems.map { it.first }

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            names
        )

        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        spinnerSource.adapter = adapter
        spinnerTarget.adapter = adapter
        spinnerSource.setSelection(names.indexOf("English").coerceAtLeast(0))
        spinnerTarget.setSelection(names.indexOf("Hindi").coerceAtLeast(0))

//temporary translation history
        val statePrefs =
            getSharedPreferences(
                "translation_state",
                MODE_PRIVATE
            )

        spinnerSource.setSelection(
            statePrefs.getInt("source_lang", 0)
        )

        spinnerTarget.setSelection(
            statePrefs.getInt("target_lang", 1)
        )

        spinnerSource.animate()
            .alpha(0.7f)
            .setDuration(80)
            .withEndAction {

                spinnerSource.animate()
                    .alpha(1f)
                    .duration = 80
            }

        spinnerTarget.animate()
            .alpha(0.7f)
            .setDuration(80)
            .withEndAction {

                spinnerTarget.animate()
                    .alpha(1f)
                    .duration = 80
            }

        inputEditText.setText(
            statePrefs.getString(
                "input_text",
                ""
            )
        )

// Update character count after restoring the saved text
        val restoredTextLength = inputEditText.text.length

        txtCharCount.text = "$restoredTextLength / 5000"

        when {
            restoredTextLength >= 5000 ->
                txtCharCount.setTextColor(
                    getColor(android.R.color.holo_red_dark)
                )

            restoredTextLength >= 4500 ->
                txtCharCount.setTextColor(
                    getColor(android.R.color.holo_orange_dark)
                )

            else ->
                txtCharCount.setTextColor(
                    getColor(R.color.text_secondary)
                )
        }

        outputTextView.text =
            statePrefs.getString(
                "output_text",
                "Ready to translate"
            )

        tts = TextToSpeech(this) { status ->

            if (status == TextToSpeech.SUCCESS) {

                tts?.language = Locale.ENGLISH
                currentTTSLocale = Locale.ENGLISH

                tts?.setOnUtteranceProgressListener(
                    object : android.speech.tts.UtteranceProgressListener() {

                        override fun onStart(
                            utteranceId: String?
                        ) {
                            // Speech started
                        }

                        override fun onDone(
                            utteranceId: String?
                        ) {

                            runOnUiThread {

                                if (isSpeaking) {
                                    speakNextChunk()
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(
                            utteranceId: String?
                        ) {

                            runOnUiThread {
                                stopSpeaking()
                            }
                        }
                    }
                )
            }
        }





        btnVoice.setOnClickListener {

            if (
                checkSelfPermission(
                    Manifest.permission.RECORD_AUDIO
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                requestPermissions(
                    arrayOf(Manifest.permission.RECORD_AUDIO),
                    2001
                )

                Toast.makeText(
                    this,
                    "Microphone permission required",
                    Toast.LENGTH_LONG
                ).show()

                return@setOnClickListener
            }

            startVoiceInput()
        }
        btnTranslate.setOnClickListener {

            val imm =
                getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager

            imm.hideSoftInputFromWindow(
                inputEditText.windowToken,
                0
            )

            inputEditText.clearFocus()

            doTranslate()
        }
        btnSpeakOut?.setOnClickListener {

            if (isSpeaking) {
                stopSpeaking()
            } else {
                speakOut()
            }
        }

        btnCopy.setOnClickListener {
            if (
                outputTextView.text.toString() ==
                "Translation will appear here"
            ) {

                Toast.makeText(
                    this,
                    "Nothing to copy.",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }
            val clipboard =
                getSystemService(CLIPBOARD_SERVICE) as ClipboardManager

            val clip = ClipData.newPlainText(
                "Translated Text",
                outputTextView.text.toString()
            )

            clipboard.setPrimaryClip(clip)

            Toast.makeText(
                this,
                "Copied to clipboard",
                Toast.LENGTH_SHORT
            ).show()
        }


        btnSwap.setOnClickListener {

            val srcPos = spinnerSource.selectedItemPosition
            val tgtPos = spinnerTarget.selectedItemPosition

            spinnerSource.setSelection(tgtPos)
            spinnerTarget.setSelection(srcPos)

            val translatedText = outputTextView.text.toString()

            if (
                translatedText.isNotBlank() &&
                translatedText != "Translation will appear here"
            ) {

                inputEditText.setText(translatedText)

                inputEditText.post {
                    inputEditText.setSelection(
                        inputEditText.text.length
                    )
                }

                btnSwap.animate()
                    .rotationBy(180f)
                    .setDuration(220)
                    .withEndAction {

                        btnSwap.rotation = 0f

                    }
                    .start()

                outputTextView.text = "Translating..."

                doTranslate()
            }
        }



        inputEditText.addTextChangedListener(object : TextWatcher {
            private var isUpdating = false
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val count = s?.length ?: 0
                txtCharCount.text = "$count / 5000"

                when {
                    count >= 5000 ->
                        txtCharCount.setTextColor(getColor(android.R.color.holo_red_dark))

                    count >= 4500 ->
                        txtCharCount.setTextColor(getColor(android.R.color.holo_orange_dark))

                    else ->
                        txtCharCount.setTextColor(getColor(R.color.text_secondary))
                }
                if (isUpdating) return
                val text = s.toString()
                if (text.isBlank()) return
                val srcCode = languageItems[spinnerSource.selectedItemPosition].second
                val translitCode = transliterationMap[srcCode]
                if (translitCode != null) {
                    transliterateText(text, translitCode) { transliterated ->
                        if (transliterated != text) {
                            isUpdating = true
                            inputEditText.setText(transliterated)
                            inputEditText.setSelection(transliterated.length)
                            isUpdating = false
                        }
                    }
                }
            }
        })


        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {

                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {

                requestPermissions(
                    arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT),
                    1002
                )
            }
        }
        askBatteryOptimizationPermission()
        askBackgroundPermission()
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
    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {

                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
    }
    private fun askBatteryOptimizationPermission() {

        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val alreadyAsked = prefs.getBoolean("battery_permission_asked", false)

        if (alreadyAsked) return

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return

        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager

        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            prefs.edit().putBoolean("battery_permission_asked", true).apply()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Allow Background Activity")
            .setMessage("For calls and messages to work properly, please disable battery optimization.")
            .setPositiveButton("Allow") { _, _ ->

                prefs.edit().putBoolean("battery_permission_asked", true).apply()

                val intent = Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
            .setNegativeButton("Cancel") { _, _ ->
                prefs.edit().putBoolean("battery_permission_asked", true).apply()
            }
            .show()
    }
    private fun askBackgroundPermission() {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        val activityManager =
            getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager

        // ✅ already unrestricted
        if (activityManager.isBackgroundRestricted.not()) {
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Allow Background Activity")
            .setMessage(
                "Allow unrestricted background activity for proper incoming calls and notifications."
            )
            .setPositiveButton("Open Settings") { _, _ ->

                val intent =
                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)

                intent.data = android.net.Uri.parse("package:$packageName")

                startActivity(intent)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // --- Dock setup ---
    private fun setupDock() {
        highlightCurrentPage(dockTranslate)

        dockChats.setOnClickListener {
            startActivity(Intent(this, ChatListActivity::class.java))
        }
        dockCalls.setOnClickListener {
            startActivity(Intent(this, CallActivity::class.java))
        }
        dockSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun setupKeyboardDockHandling() {

        // All four dock items are inside the same dock container.
        val dockContainer = dockChats.parent as? View

        if (dockContainer == null) {
            Log.e("MainActivity", "Dock container not found")
            return
        }

        val root = findViewById<View>(android.R.id.content)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->

            val keyboardVisible =
                insets.isVisible(WindowInsetsCompat.Type.ime())

            if (keyboardVisible) {
                // Keyboard is open → completely hide bottom dock
                dockContainer.visibility = View.GONE
            } else {
                // Keyboard is closed → show dock normally
                dockContainer.visibility = View.VISIBLE
            }

            insets
        }

        ViewCompat.requestApplyInsets(root)
    }

    private fun highlightCurrentPage(current: LinearLayout) {
        val docks = listOf(dockChats, dockTranslate, dockCalls, dockSettings)
        docks.forEach { dock ->
            val img = dock.getChildAt(0) as ImageView
            val text = dock.getChildAt(1) as TextView
            if (dock == current) {
                img.setColorFilter(resources.getColor(android.R.color.holo_orange_light))
                text.setTextColor(resources.getColor(android.R.color.holo_orange_light))
            } else {
                img.setColorFilter(resources.getColor(android.R.color.white))
                text.setTextColor(resources.getColor(android.R.color.white))
            }
        }
    }

    private fun startVoiceInput() {

        try {

            val intent = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {

                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )

                val srcCode =
                    languageItems[
                        spinnerSource.selectedItemPosition
                    ].second

                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    srcCode
                )
            }

            voiceInputLauncher.launch(intent)

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "Voice input isn't available on this device.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun detectLanguage(text: String) {
        val languageIdentifier = LanguageIdentification.getClient()
        languageIdentifier.identifyLanguage(text)
            .addOnSuccessListener { langCode ->
                if (langCode != "und") {
                    val index = languageItems.indexOfFirst { it.second == langCode }
                    if (index != -1) spinnerSource.setSelection(index)
                }
            }
    }

    private fun doTranslate() {
        val text = inputEditText.text.toString().trim()
        if (text.isEmpty()) {
            Toast.makeText(this, "Enter or speak some text", Toast.LENGTH_SHORT).show()
            return
        }
        val srcCode = languageItems[spinnerSource.selectedItemPosition].second
        val tgtCode = languageItems[spinnerTarget.selectedItemPosition].second
        setTranslateButtonEnabled(false)

        runTranslation(text, srcCode, tgtCode)
    }

    private fun runTranslation(
        text: String,
        srcCode: String,
        tgtCode: String
    ) {

        // ---------------------------------
        // STEP 1: CHECK INTERNET FIRST
        // ---------------------------------

        if (!isInternetAvailable()) {

            outputTextView.text =
                "Model download failed. Check your internet connection.Once downloaded you can use offline"

            Toast.makeText(
                this,
                "No internet connection. Unable to download the language model.",
                Toast.LENGTH_LONG
            ).show()

            setTranslateButtonEnabled(true)

            return
        }

        // Close previous translator
        translator?.close()

        // Create translator
        translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(srcCode)
                .setTargetLanguage(tgtCode)
                .build()
        )

        val conditions =
            DownloadConditions.Builder()
                .build()

        outputTextView.text =
            "Preparing translation..."

        Log.d(
            "TRANSLATION_MODEL",
            "Starting model check/download: $srcCode -> $tgtCode"
        )

        setTranslateButtonEnabled(false)

        // ---------------------------------
        // STEP 2: DOWNLOAD TIMEOUT
        // ---------------------------------

        var downloadFinished = false

        val handler = Handler(Looper.getMainLooper())

        val timeoutRunnable = Runnable {

            if (!downloadFinished) {
                downloadFinished = true
                Log.e(
                    "TRANSLATION_MODEL",
                    "Model download timed out"
                )

                outputTextView.text =
                    "Model download failed. Please check your internet connection."

                Toast.makeText(
                    this,
                    "Model download failed or is taking too long. Please check your internet connection and try again.",
                    Toast.LENGTH_LONG
                ).show()

                setTranslateButtonEnabled(true)
            }
        }

        // Wait maximum 30 seconds
        handler.postDelayed(
            timeoutRunnable,
            30_000
        )


        // ---------------------------------
        // STEP 3: DOWNLOAD MODEL
        // ---------------------------------

        translator!!.downloadModelIfNeeded(conditions)
            .addOnSuccessListener {

                downloadFinished = true

                handler.removeCallbacks(
                    timeoutRunnable
                )

                Log.d(
                    "TRANSLATION_MODEL",
                    "Model ready/download successful: $srcCode -> $tgtCode"
                )

                outputTextView.text =
                    "Translating..."

                translator!!.translate(text)

                    .addOnSuccessListener { translated ->

                        outputTextView.text =
                            translated

                        setTranslateButtonEnabled(true)

                        inputEditText.requestFocus()

                        inputEditText.setSelection(
                            inputEditText.text.length
                        )
                    }

                    .addOnFailureListener { exception ->

                        Log.e(
                            "TRANSLATION",
                            "Translation failed",
                            exception
                        )

                        outputTextView.text =
                            "Unable to translate. Please try again."

                        setTranslateButtonEnabled(true)
                    }
            }

            .addOnFailureListener { exception ->

                downloadFinished = true

                handler.removeCallbacks(
                    timeoutRunnable
                )

                Log.e(
                    "TRANSLATION_MODEL",
                    "Model download failed: $srcCode -> $tgtCode",
                    exception
                )

                outputTextView.text =
                    "Model download failed. Check your internet connection."

                Toast.makeText(
                    this,
                    "Model download failed. Check your internet connection and try again.",
                    Toast.LENGTH_LONG
                ).show()

                setTranslateButtonEnabled(true)
            }
    }

    private fun transliterateText(input: String, langCode: String, callback: (String) -> Unit) {
        val client = OkHttpClient()
        val url = "https://inputtools.google.com/request?itc=$langCode&num=1&cp=0&cs=1&ie=utf-8&oe=utf-8&app=demopage"
        val mediaType = "application/x-www-form-urlencoded".toMediaType()
        val body = "text=$input".toRequestBody(mediaType)
        val request = Request.Builder().url(url).post(body).build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { runOnUiThread { callback(input) } }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val res = it.body?.string()
                    try {
                        val arr = JSONArray(res)
                        val inner = arr.getJSONArray(1).getJSONArray(0).getJSONArray(1)
                        val transliterated = inner.getString(0)
                        runOnUiThread { callback(transliterated) }
                    } catch (e: Exception) { runOnUiThread { callback(input) } }
                }
            }
        })
    }

    private fun speakOut() {

        val text = outputTextView.text.toString().trim()

        if (
            text.isBlank() ||
            text == "Translation will appear here" ||
            text == "Ready to translate"
        ) {

            Toast.makeText(
                this,
                "Nothing to read.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val tgtCode =
            languageItems[
                spinnerTarget.selectedItemPosition
            ].second

        val targetLocale =
            languageLocaleMap[tgtCode] ?: Locale.ENGLISH

        if (currentTTSLocale != targetLocale) {

            val result =
                tts?.isLanguageAvailable(targetLocale)
                    ?: TextToSpeech.LANG_NOT_SUPPORTED

            if (
                result == TextToSpeech.LANG_AVAILABLE ||
                result == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            ) {

                tts?.language = targetLocale
                currentTTSLocale = targetLocale

            } else {

                Toast.makeText(
                    this,
                    "Speech output not available for this language",
                    Toast.LENGTH_SHORT
                ).show()

                return
            }
        }

        // Split long text into safe TTS chunks
        ttsChunks = splitTextForTts(text)

        currentTtsChunkIndex = 0
        isSpeaking = true
        updateSpeakButton()

        speakNextChunk()
    }

    private fun splitTextForTts(
        text: String
    ): List<String> {

        val maxChunkLength = 3500

        val chunks = mutableListOf<String>()

        var remaining = text.trim()

        while (remaining.length > maxChunkLength) {

            var splitIndex =
                remaining.lastIndexOf(
                    ".",
                    maxChunkLength
                )

            if (splitIndex <= 0) {
                splitIndex =
                    remaining.lastIndexOf(
                        " ",
                        maxChunkLength
                    )
            }

            // No suitable sentence or space found
            if (splitIndex <= 0) {
                splitIndex = maxChunkLength
            }

            val chunk =
                remaining
                    .substring(0, splitIndex + 1)
                    .trim()

            if (chunk.isNotBlank()) {
                chunks.add(chunk)
            }

            remaining =
                remaining
                    .substring(splitIndex + 1)
                    .trim()
        }

        if (remaining.isNotBlank()) {
            chunks.add(remaining)
        }

        return chunks
    }


    private fun speakNextChunk() {

        if (!isSpeaking) {
            return
        }

        if (currentTtsChunkIndex >= ttsChunks.size) {

            isSpeaking = false
            currentTtsChunkIndex = 0
            updateSpeakButton()
            return
        }

        val chunk =
            ttsChunks[currentTtsChunkIndex]

        val utteranceId =
            "tts_chunk_$currentTtsChunkIndex"

        val result =
            tts?.speak(
                chunk,
                TextToSpeech.QUEUE_FLUSH,
                null,
                utteranceId
            )

        if (result == TextToSpeech.SUCCESS) {
            currentTtsChunkIndex++
        } else {
            stopSpeaking()
        }
    }

    private fun stopSpeaking() {

        isSpeaking = false

        ttsChunks = emptyList()
        currentTtsChunkIndex = 0

        tts?.stop()
        updateSpeakButton()
    }



    override fun onResume() {
        super.onResume()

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

        if (requestCode == 2001) {

            if (
                grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {

                startVoiceInput()

            } else {

                Toast.makeText(
                    this,
                    "Microphone permission denied",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }


    override fun onPause() {
        super.onPause()

        if (exitingApp) return

        getSharedPreferences("translation_state", MODE_PRIVATE)
            .edit()
            .putString(
                "input_text",
                inputEditText.text.toString()
            )
            .putString(
                "output_text",
                outputTextView.text.toString()
            )
            .putInt(
                "source_lang",
                spinnerSource.selectedItemPosition
            )
            .putInt(
                "target_lang",
                spinnerTarget.selectedItemPosition
            )
            .apply()
    }

    override fun onDestroy() {


        translator?.close()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    // --- BACK BUTTON OVERRIDE ---


    @SuppressLint("MissingSuperCall")
    override fun onBackPressed() {

        AlertDialog.Builder(this)
            .setTitle("Exit App")
            .setMessage("Do you want to exit?")
            .setPositiveButton("Yes") { _, _ ->

                exitingApp = true

                getSharedPreferences(
                    "translation_state",
                    MODE_PRIVATE
                )
                    .edit()
                    .clear()
                    .apply()

                finishAffinity()
            }
            .setNegativeButton("No", null)
            .show()
    }






}
