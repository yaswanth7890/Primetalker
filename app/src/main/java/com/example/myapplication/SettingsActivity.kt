package com.example.myapplication
import com.primetalker.app.R

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import org.json.JSONObject
import androidx.appcompat.app.AlertDialog
import androidx.core.view.WindowCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.hdodenhof.circleimageview.CircleImageView
import com.yalantis.ucrop.UCrop
import java.io.File
import android.util.Log
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


class SettingsActivity : AppCompatActivity() {



    private lateinit var spinnerLang: Spinner


    private lateinit var imgProfile: ImageView

    private lateinit var valueName: TextView
    private lateinit var launcher: ActivityResultLauncher<String>
    private lateinit var cropLauncher: ActivityResultLauncher<Intent>

    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout



    private val languages = listOf(

        "English",
        "Hindi",
        "Telugu",
        "Tamil",
        "Kannada",
        "Malayalam",
        "Marathi",
        "Bengali",
        "Gujarati",
        "Punjabi",
        "Urdu",

        "Arabic",
        "Chinese",
        "Japanese",
        "Korean",

        "Spanish",
        "French",
        "German",
        "Italian",
        "Portuguese",

        "Russian",
        "Turkish",
        "Dutch",
        "Polish",

        "Indonesian",
        "Malay",
        "Thai",
        "Vietnamese",
        "Filipino",
        "Swahili",

        "Swedish",
        "Norwegian",
        "Danish",
        "Finnish",

        "Czech",
        "Slovak",
        "Romanian",
        "Hungarian",
        "Greek",

        "Ukrainian",
        "Hebrew",
        "Bulgarian",
        "Croatian",
        "Serbian",
        "Slovenian",

        "Lithuanian",
        "Latvian",
        "Estonian",

        "Catalan",
        "Basque",

        "Persian",
        "Nepali",
        "Sinhala",
        "Burmese",
        "Khmer",
        "Lao",
        "Mongolian",

        "Georgian",
        "Armenian",
        "Azerbaijani",
        "Kazakh",
        "Uzbek",

        "Afrikaans",
        "Albanian",
        "Icelandic",
        "Irish",
        "Welsh",
        "Maltese",
        "Macedonian",
        "Galician"
    )
    private val languageMap = mapOf(

        "English" to "en",
        "Hindi" to "hi",
        "Telugu" to "te",
        "Tamil" to "ta",
        "Kannada" to "kn",
        "Malayalam" to "ml",
        "Marathi" to "mr",
        "Bengali" to "bn",
        "Gujarati" to "gu",
        "Punjabi" to "pa",
        "Urdu" to "ur",

        "Arabic" to "ar",
        "Chinese" to "zh",
        "Japanese" to "ja",
        "Korean" to "ko",

        "Spanish" to "es",
        "French" to "fr",
        "German" to "de",
        "Italian" to "it",
        "Portuguese" to "pt",

        "Russian" to "ru",
        "Turkish" to "tr",
        "Dutch" to "nl",
        "Polish" to "pl",

        "Indonesian" to "id",
        "Malay" to "ms",
        "Thai" to "th",
        "Vietnamese" to "vi",
        "Filipino" to "fil",
        "Swahili" to "sw",

        "Swedish" to "sv",
        "Norwegian" to "no",
        "Danish" to "da",
        "Finnish" to "fi",

        "Czech" to "cs",
        "Slovak" to "sk",
        "Romanian" to "ro",
        "Hungarian" to "hu",
        "Greek" to "el",

        "Ukrainian" to "uk",
        "Hebrew" to "he",
        "Bulgarian" to "bg",
        "Croatian" to "hr",
        "Serbian" to "sr",
        "Slovenian" to "sl",

        "Lithuanian" to "lt",
        "Latvian" to "lv",
        "Estonian" to "et",

        "Catalan" to "ca",
        "Basque" to "eu",

        "Persian" to "fa",
        "Nepali" to "ne",
        "Sinhala" to "si",
        "Burmese" to "my",
        "Khmer" to "km",
        "Lao" to "lo",
        "Mongolian" to "mn",

        "Georgian" to "ka",
        "Armenian" to "hy",
        "Azerbaijani" to "az",
        "Kazakh" to "kk",
        "Uzbek" to "uz",

        "Afrikaans" to "af",
        "Albanian" to "sq",
        "Icelandic" to "is",
        "Irish" to "ga",
        "Welsh" to "cy",
        "Maltese" to "mt",
        "Macedonian" to "mk",
        "Galician" to "gl"
    )


    private val prefs by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }

    private var preferredLanguage: String
        get() = prefs.getString("preferred_language", "en") ?: "en"
        set(v) = prefs.edit().putString("preferred_language", v).apply()





    private var profileUri: String?
        get() = prefs.getString("profile_uri", null)
        set(v) = prefs.edit().putString("profile_uri", v).apply()

    private var profileName: String
        get() {
            val name = prefs.getString("profile_name", "")?.trim()

            return if (
                name.isNullOrBlank() ||
                name.equals("null", ignoreCase = true)
            ) {
                ""
            } else {
                name
            }
        }
        set(v) = prefs.edit().putString("profile_name", v).apply()

    private lateinit var radioVoiceGroup: RadioGroup
    private lateinit var radioMale: RadioButton
    private lateinit var radioFemale: RadioButton

    private var voiceGender: String
        get() = prefs.getString("voice_gender", "female") ?: "female"
        set(v) = prefs.edit().putString("voice_gender", v).apply()

    override fun onCreate(savedInstanceState: Bundle?) {


        super.onCreate(savedInstanceState)
        LangManager.init(this)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_settings)

        val txtLanguage = findViewById<TextView>(R.id.spinnerPreferredLang)


        imgProfile = findViewById(R.id.imgProfile)

        valueName = findViewById(R.id.tvName)

// Show a safe default immediately.
// The server profile, if available, will replace this later.
        valueName.text =
            if (profileName.isNotBlank()) {
                profileName
            } else {
                "Add your name"
            }

        dockChats = findViewById(R.id.dock_chats_layout)
        dockTranslate = findViewById(R.id.dock_translate_layout)
        dockCalls = findViewById(R.id.dock_calls_layout)
        dockSettings = findViewById(R.id.dock_settings_layout)

        // Bottom dock
        highlightCurrentPage(dockSettings)
        dockChats.setOnClickListener { startActivity(Intent(this, ChatListActivity::class.java)) }
        dockCalls.setOnClickListener { startActivity(Intent(this, CallActivity::class.java)) }
        dockTranslate.setOnClickListener { startActivity(Intent(this, MainActivity::class.java)) }

        // Language spinner
        // Current language

        txtLanguage.text =
            languages.firstOrNull {
                languageMap[it] == preferredLanguage
            } ?: "English"


        findViewById<LinearLayout>(R.id.layoutLanguage).setOnClickListener {

            LanguagePickerDialog.show(

                this,

                "Select Call Language",

                languages

            ) { selectedLanguage ->

                txtLanguage.text = selectedLanguage

                val selectedCode =
                    languageMap[selectedLanguage] ?: "en"

                preferredLanguage = selectedCode

                val identity = prefs
                    .getString("identity", "")!!
                    .replace("[^0-9]".toRegex(), "")

                val json = JSONObject().apply {

                    put("identity", identity)

                    put("preferredLang", selectedCode)

                }

                httpPost(
                    "${NetworkConfig.BASE_URL}/set-preferred-language",
                    json
                ) { _, _, _ -> }

            }

        }


        radioVoiceGroup = findViewById(R.id.radioVoiceGroup)
        radioMale = findViewById(R.id.radioMale)
        radioFemale = findViewById(R.id.radioFemale)

// restore saved value
        if (voiceGender == "male") {
            radioMale.isChecked = true
        } else {
            radioFemale.isChecked = true
        }

        radioVoiceGroup.setOnCheckedChangeListener { _, checkedId ->
            val selected = if (checkedId == R.id.radioMale) "male" else "female"
            voiceGender = selected

            val identity = prefs.getString("identity", "")!!
                .replace("[^0-9]".toRegex(), "")

            val json = JSONObject().apply {
                put("identity", identity)
                put("preferredLang", preferredLanguage)
                put("voiceGender", selected)
            }

            httpPost("${NetworkConfig.BASE_URL}/set-preferred-language", json) { _, _, _ -> }
        }


        cropLauncher =
            registerForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->

                if (result.resultCode == RESULT_OK) {

                    val resultUri =
                        com.yalantis.ucrop.UCrop
                            .getOutput(result.data!!)

                    resultUri?.let {

                        imgProfile.setImageURI(it)

                        profileUri = it.toString()
                    }
                }
            }

        findViewById<TextView>(R.id.rowHelp).setOnClickListener {

            startActivity(
                Intent(this, HelpActivity::class.java)
            )

        }

        findViewById<TextView>(R.id.rowRate).setOnClickListener {

            try {

                startActivity(

                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("market://details?id=$packageName")
                    )

                )

            } catch (e: Exception) {

                startActivity(

                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(
                            "https://play.google.com/store/apps/details?id=$packageName"
                        )
                    )

                )

            }

        }


        findViewById<TextView>(R.id.rowPrivacy).setOnClickListener {

            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://sites.google.com/view/prime-talker-privacy-policy/home")
            )

            startActivity(intent)

        }


        findViewById<TextView>(R.id.rowTerms).setOnClickListener {

            startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://sites.google.com/view/prime-talker-privacy-policy/terms-conditions")
                )
            )

        }


        findViewById<TextView>(R.id.rowAbout).setOnClickListener {

            startActivity(
                Intent(this, AboutActivity::class.java)
            )

        }


        // Profile image
        launcher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {

                val destinationUri = Uri.fromFile(
                    File(
                        cacheDir,
                        "profile_crop.jpg"
                    )
                )

                val options = UCrop.Options()

                options.setCircleDimmedLayer(true)
                options.setShowCropFrame(false)
                options.setShowCropGrid(false)
                options.setHideBottomControls(true)

                options.setToolbarTitle("Crop Photo")

                options.setToolbarColor(Color.WHITE)
                options.setStatusBarColor(Color.WHITE)
                options.setToolbarWidgetColor(Color.BLACK)

                options.setRootViewBackgroundColor(Color.BLACK)

                val intent =
                    UCrop.of(it, destinationUri)
                        .withAspectRatio(1f, 1f)
                        .withMaxResultSize(800, 800)
                        .withOptions(options)
                        .getIntent(this)

                intent.setClass(this, MyUCropActivity::class.java)

                cropLauncher.launch(intent)

            }
        }

        imgProfile.setOnClickListener {
            showProfileImageOptions()
        }

        profileUri?.let {
            try {
                imgProfile.setImageURI(Uri.parse(it))
            } catch (e: Exception) {
                imgProfile.setImageResource(R.drawable.ic_user_placeholder)
            }
        }


        loadProfileFromServer()

        findViewById<ImageView>(R.id.btnEditProfileTop).setOnClickListener {
            showEditProfileDialog()
        }

        // ✅ Display the logged-in phone number from SharedPreferences
        val userPhone = prefs.getString("user_phone", "N/A")
        findViewById<TextView>(R.id.valuePhone).text = userPhone


// Delete Account
        findViewById<TextView>(R.id.btnDeleteAccount).setOnClickListener {

            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Delete Account")
                .setMessage(
                    "This will permanently delete your account, chats, calls and data."
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue") { _, _ ->

                    val identity = prefs
                        .getString("identity", "")!!
                        .replace("[^0-9]".toRegex(), "")

                    val json = JSONObject().apply {
                        put("identity", identity)
                    }

                    httpPost(
                        "${NetworkConfig.BASE_URL}/delete-account",
                        json
                    ) { success, _, _ ->

                        runOnUiThread {

                            if (success) {

                                Toast.makeText(
                                    this,
                                    "Account deleted",
                                    Toast.LENGTH_LONG
                                ).show()

                                prefs.edit().clear().apply()

                                deleteDatabase("chat_db")

                                cacheDir.deleteRecursively()
                                filesDir.deleteRecursively()

                                startActivity(
                                    Intent(this, LoginActivity::class.java).apply {
                                        flags =
                                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                                    Intent.FLAG_ACTIVITY_CLEAR_TASK
                                    }
                                )

                                finish()

                            } else {

                                Toast.makeText(
                                    this,
                                    "Delete failed",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }

                }
                .show()
        }
        // Logout
        findViewById<TextView>(R.id.btnLogout).setOnClickListener {

            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue") { _, _ ->

                    // Capture credentials BEFORE clearing preferences.
                    val refreshToken =
                        prefs.getString("refresh_token", null)

                    val deviceId =
                        prefs.getString("device_id", null)

                    lifecycleScope.launch {

                        // Revoke the server session first.
                        if (!refreshToken.isNullOrBlank() &&
                            !deviceId.isNullOrBlank()
                        ) {

                            try {
                                withContext(Dispatchers.IO) {

                                    val json = JSONObject().apply {
                                        put("device_id", deviceId)
                                        put("refresh_token", refreshToken)
                                    }

                                    httpPost(
                                        "${NetworkConfig.BASE_URL}/auth/logout",
                                        json
                                    ) { _, _, _ ->
                                        // Nothing required here.
                                    }
                                }

                                Log.d(
                                    "SettingsActivity",
                                    "✅ Server logout request completed"
                                )

                            } catch (e: Exception) {

                                Log.e(
                                    "SettingsActivity",
                                    "⚠️ Server logout failed",
                                    e
                                )
                            }
                        }

                        /*
                         * Preserve device_id.
                         *
                         * device_id belongs to this installation/device,
                         * not to the login session.
                         */
                        val savedDeviceId =
                            prefs.getString("device_id", null)

                        prefs.edit()
                            .clear()
                            .apply()

                        if (!savedDeviceId.isNullOrBlank()) {
                            prefs.edit()
                                .putString("device_id", savedDeviceId)
                                .apply()
                        }

                        // Return to LoginActivity and remove SettingsActivity
                        // and the previous activity stack.
                        startActivity(
                            Intent(
                                this@SettingsActivity,
                                LoginActivity::class.java
                            ).apply {
                                flags =
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                            }
                        )

                        finish()
                    }
                }
                .show()
        }


    }
    private fun showImagePreview() {

        val dialog = Dialog(this)

        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)

        dialog.setContentView(R.layout.dialog_image_preview)

        dialog.window?.apply {

            setBackgroundDrawableResource(android.R.color.transparent)

            setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val root =
            dialog.findViewById<FrameLayout>(R.id.previewRoot)

        val img =
            dialog.findViewById<CircleImageView>(R.id.imgPreview)

        profileUri?.let {
            img.setImageURI(Uri.parse(it))
        } ?: img.setImageResource(R.drawable.ic_user_placeholder)

        root.setOnClickListener {
            dialog.dismiss()
        }

        img.setOnClickListener {
            // do nothing
        }

        dialog.show()
    }


    private fun showProfileImageOptions() {

        val options = arrayOf(
            "View Photo",
            "Change Photo",
            "Remove Photo"
        )

        MaterialAlertDialogBuilder(this)
            .setTitle("Profile Photo")
            .setItems(options) { _, which ->

                when(which) {

                    0 -> showImagePreview()

                    1 -> launcher.launch("image/*")

                    2 -> {

                        profileUri = null

                        imgProfile.setImageResource(
                            R.drawable.ic_user_placeholder
                        )

                        Toast.makeText(
                            this,
                            "Profile photo removed",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .show()
    }

    private fun loadProfileFromServer() {

        val identity =
            prefs.getString("identity", "")!!
                .replace("[^0-9]".toRegex(), "")

        if (identity.isBlank()) {
            return
        }

        httpGet(
            "${NetworkConfig.BASE_URL}/profile?identity=$identity"
        ) { success, response ->

            if (!success || response == null) {
                return@httpGet
            }

            try {

                val json = JSONObject(response)

                if (json.getBoolean("ok")) {

                    val profile =
                        json.getJSONObject("profile")

                    val name =
                        profile.optString(
                            "display_name",
                            ""
                        ).trim()

                    val validName =
                        name.isNotBlank() &&
                                !name.equals("null", ignoreCase = true)

                    if (validName) {

                        profileName = name
                        valueName.text = name

                    } else {

                        valueName.text =
                            if (
                                profileName.isNotBlank() &&
                                !profileName.equals("null", ignoreCase = true)
                            ) {
                                profileName
                            } else {
                                "Add your name"
                            }
                    }
                }

            } catch (_: Exception) {
                // Keep the currently displayed local/default name.
            }
        }
    }





    private fun highlightCurrentPage(current: LinearLayout) {
        val docks = listOf(dockChats, dockTranslate, dockCalls, dockSettings)
        docks.forEach { dock ->
            try {
                val img = dock.getChildAt(0) as ImageView
                val text = dock.getChildAt(1) as TextView
                if (dock == current) {
                    img.setColorFilter(Color.parseColor("#FFA500"))
                    text.setTextColor(Color.parseColor("#FFA500"))
                } else {
                    img.setColorFilter(Color.WHITE)
                    text.setTextColor(Color.WHITE)
                }
            } catch (_: Exception) {}
        }
    }

    private fun showEditProfileDialog() {

        val dialog = Dialog(this)

        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.setContentView(R.layout.dialog_edit_profile)
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.9).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)

            setLayout(
                (resources.displayMetrics.widthPixels * 0.9).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val edtName =
            dialog.findViewById<EditText>(R.id.edtEditName)

        val btnSave =
            dialog.findViewById<Button>(R.id.btnSaveProfile)

        edtName.setText(profileName)

        btnSave.setOnClickListener {

            val newName =
                edtName.text.toString().trim()

            // Do not allow empty names or spaces-only names.
            if (newName.isBlank()) {

                edtName.error = "Please enter your name"
                edtName.requestFocus()

                return@setOnClickListener
            }

            val identity =
                prefs.getString("identity", "")!!
                    .replace("[^0-9]".toRegex(), "")

            if (identity.isBlank()) {

                Toast.makeText(
                    this,
                    "Unable to identify user",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            val json = JSONObject().apply {

                put(
                    "identity",
                    identity
                )

                put(
                    "displayName",
                    newName
                )

                put(
                    "profileImgUrl",
                    ""
                )
            }

            // Prevent multiple clicks while updating.
            btnSave.isEnabled = false

            httpPost(
                "${NetworkConfig.BASE_URL}/profile/update",
                json
            ) { success, _, _ ->

                btnSave.isEnabled = true

                if (success) {

                    // Save locally ONLY after successful update.
                    profileName = newName
                    valueName.text = newName

                    Toast.makeText(
                        this,
                        "Profile updated",
                        Toast.LENGTH_SHORT
                    ).show()

                    dialog.dismiss()

                } else {

                    Toast.makeText(
                        this,
                        "Update failed. Please try again",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        dialog.show()
    }

    private fun httpPost(
        url: String,
        body: JSONObject,
        callback: (success: Boolean, code: Int, response: String?) -> Unit
    ) {
        Thread {
            try {
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true

                conn.outputStream.use { os ->
                    os.write(body.toString().toByteArray(Charsets.UTF_8))
                }

                val code = conn.responseCode
                val stream =
                    if (code in 200..299) conn.inputStream else conn.errorStream

                val response = stream?.bufferedReader()?.readText()
                runOnUiThread {
                    callback(code in 200..299, code, response)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    callback(false, -1, e.message)
                }
            }
        }.start()
    }


    private fun httpGet(
        url: String,
        callback: (success: Boolean, response: String?) -> Unit
    ) {
        Thread {
            try {

                val conn =
                    java.net.URL(url).openConnection()
                            as java.net.HttpURLConnection

                conn.requestMethod = "GET"

                val code = conn.responseCode

                val stream =
                    if (code in 200..299)
                        conn.inputStream
                    else
                        conn.errorStream

                val response =
                    stream?.bufferedReader()?.readText()

                runOnUiThread {
                    callback(
                        code in 200..299,
                        response
                    )
                }

            } catch (e: Exception) {

                runOnUiThread {
                    callback(
                        false,
                        null
                    )
                }
            }
        }.start()
    }


}