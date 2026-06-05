package com.example.myapplication

import android.Manifest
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


class MainActivity : AppCompatActivity() {

    private lateinit var spinnerSource: Spinner
    private lateinit var spinnerTarget: Spinner
    private lateinit var inputEditText: EditText
    private lateinit var outputTextView: TextView
    private lateinit var btnTranslate: Button
    private lateinit var btnSwap: ImageView
    private lateinit var btnOpenCall: Button
    private var tts: TextToSpeech? = null
    private var translator: Translator? = null
    private var currentTTSLocale: Locale? = null

    // Dock icons
    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout

    private val languageItems = listOf(
        "English" to TranslateLanguage.ENGLISH,
        "Hindi" to TranslateLanguage.HINDI,
        "Telugu" to TranslateLanguage.TELUGU,
        "French" to TranslateLanguage.FRENCH,
        "Spanish" to TranslateLanguage.SPANISH,
        "German" to TranslateLanguage.GERMAN,
        "Chinese (Simplified)" to TranslateLanguage.CHINESE,
        "Japanese" to TranslateLanguage.JAPANESE,
        "Korean" to TranslateLanguage.KOREAN,
        "Arabic" to TranslateLanguage.ARABIC,
        "Russian" to TranslateLanguage.RUSSIAN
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
        TranslateLanguage.RUSSIAN to Locale("ru")
    )

    private val transliterationMap = mapOf(
        TranslateLanguage.HINDI to "hi-t-i0-und",
        TranslateLanguage.TELUGU to "te-t-i0-und"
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
        } else {
            if (!isInternetAvailable()) {
                Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show()
            }
        }
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val identity = prefs.getString("identity", null)


        val root = findViewById<View>(android.R.id.content)
        root.alpha = 0f
        root.animate()
            .alpha(1f)
            .setDuration(400)
            .start()

// 🔥 IMPORTANT: Allow offline usage if already logged in
        if (identity == null) {
            // 🔴 User not logged in → require internet ONLY for login
            if (!isInternetAvailable()) {
                Toast.makeText(this, "No internet. Please connect once to login.", Toast.LENGTH_LONG).show()
                finish()
                return
            }

            // 👉 OPEN LOGIN ACTIVITY (if you have one)
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
// ✅ User already logged in → ALWAYS allow app open
        Log.d("MainActivity", "✅ App opened (offline-safe)")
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
        val btnVoice = findViewById<FloatingActionButton>(R.id.btnVoice)
        btnTranslate = findViewById(R.id.btnTranslate)
        val btnSpeakOut = findViewById<Button>(R.id.btnSpeakOut)
        btnSwap = findViewById(R.id.btnSwap)
        btnOpenCall = findViewById(R.id.btnOpenCall)

        // Dock icons
        dockChats = findViewById(R.id.dock_chats_layout)
        dockTranslate = findViewById(R.id.dock_translate_layout)
        dockCalls = findViewById(R.id.dock_calls_layout)
        dockSettings = findViewById(R.id.dock_settings_layout)

        setupDock()

        val names = languageItems.map { it.first }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, names).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerSource.adapter = adapter
        spinnerTarget.adapter = adapter
        spinnerSource.setSelection(names.indexOf("English").coerceAtLeast(0))
        spinnerTarget.setSelection(names.indexOf("Hindi").coerceAtLeast(0))

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.ENGLISH
                currentTTSLocale = Locale.ENGLISH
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
        btnTranslate.setOnClickListener { doTranslate() }
        btnSpeakOut.setOnClickListener { speakOut() }

        btnSwap.setOnClickListener {
            val srcPos = spinnerSource.selectedItemPosition
            val tgtPos = spinnerTarget.selectedItemPosition
            spinnerSource.setSelection(tgtPos)
            spinnerTarget.setSelection(srcPos)
            val inputText = inputEditText.text.toString()
            val outputText = outputTextView.text.toString()
            inputEditText.setText(outputText)
            outputTextView.text = inputText
        }

        btnOpenCall.setOnClickListener {
            startActivity(Intent(this, CallActivity::class.java))
        }

        inputEditText.addTextChangedListener(object : TextWatcher {
            private var isUpdating = false
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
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

                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    Locale.getDefault()
                )
            }

            voiceInputLauncher.launch(intent)

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "Speech recognition unavailable",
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
        runTranslation(text, srcCode, tgtCode)
    }

    private fun runTranslation(text: String, srcCode: String, tgtCode: String) {
        translator?.close()
        translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(srcCode).setTargetLanguage(tgtCode).build()
        )
        val conditions = DownloadConditions.Builder().build()
        translator!!.downloadModelIfNeeded(conditions)
            .addOnSuccessListener {
                translator!!.translate(text)
                    .addOnSuccessListener { translated -> outputTextView.text = translated }
                    .addOnFailureListener { e -> outputTextView.text = "Translation failed: ${e.message}" }
            }
            .addOnFailureListener { e -> outputTextView.text = "Model download failed: ${e.message}" }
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
        val text = outputTextView.text.toString()
        if (text.isBlank()) {
            Toast.makeText(this, "Nothing to read", Toast.LENGTH_SHORT).show()
            return
        }
        val tgtCode = languageItems[spinnerTarget.selectedItemPosition].second
        val targetLocale = languageLocaleMap[tgtCode] ?: Locale.ENGLISH
        if (currentTTSLocale != targetLocale) {
            if (tts?.isLanguageAvailable(targetLocale) == TextToSpeech.LANG_AVAILABLE) {
                tts?.language = targetLocale
                currentTTSLocale = targetLocale
            }
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tts-translate")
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

    override fun onDestroy() {
        translator?.close()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    // --- BACK BUTTON OVERRIDE ---

    override fun onBackPressed() {
        super.onBackPressed()
        AlertDialog.Builder(this)
            .setTitle("Exit App")
            .setMessage("Do you want to exit?")
            .setPositiveButton("Yes") { _, _ ->
                finishAffinity()
            }
            .setNegativeButton("No", null)
            .show()
    }






}
