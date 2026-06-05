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


class SettingsActivity : AppCompatActivity() {



    private lateinit var spinnerLang: Spinner


    private lateinit var imgProfile: ImageView
    private lateinit var edtProfileName: EditText
    private lateinit var valueName: TextView
    private lateinit var launcher: ActivityResultLauncher<String>

    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout



    private val languages = listOf("English",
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
        "Spanish",
        "French",
        "German",
        "Italian",
        "Portuguese",
        "Arabic",
        "Japanese",
        "Korean",
        "Chinese"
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
        "Spanish" to "es",
        "French" to "fr",
        "German" to "de",
        "Italian" to "it",
        "Portuguese" to "pt",
        "Arabic" to "ar",
        "Japanese" to "ja",
        "Korean" to "ko",
        "Chinese" to "zh"
    )


    private val prefs by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }

    private var preferredLanguage: String
        get() = prefs.getString("preferred_language", "en") ?: "en"
        set(v) = prefs.edit().putString("preferred_language", v).apply()





    private var profileUri: String?
        get() = prefs.getString("profile_uri", null)
        set(v) = prefs.edit().putString("profile_uri", v).apply()

    private var profileName: String
        get() = prefs.getString("profile_name", "") ?: ""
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

        spinnerLang = findViewById(R.id.spinnerPreferredLang)


        imgProfile = findViewById(R.id.imgProfile)
        edtProfileName = findViewById(R.id.edtProfileName)
        valueName = findViewById(R.id.tvName)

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
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, languages) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                view.setTextColor(Color.BLACK)
                view.setBackgroundColor(Color.WHITE)
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getDropDownView(position, convertView, parent) as TextView
                view.setTextColor(Color.BLACK)
                view.setBackgroundColor(Color.WHITE)
                return view
            }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerLang.adapter = adapter
        spinnerLang.setSelection(languages.indexOfFirst { languageMap[it] == preferredLanguage }.coerceAtLeast(0))
        spinnerLang.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            var firstCall = true
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {

                if (firstCall) { firstCall = false; return }
                val selectedCode = languageMap[languages[position]] ?: "en"

                if (selectedCode != preferredLanguage) {
                    LangManager.setLanguage(this@SettingsActivity, selectedCode)
                    preferredLanguage = selectedCode

                }
                val identity = prefs.getString("identity", "")!!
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
            override fun onNothingSelected(parent: AdapterView<*>?) {}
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





        // Profile image
        launcher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {

                // 🔥 Persist permission (VERY IMPORTANT)
                try {
                    contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}

                imgProfile.setImageURI(it)
                profileUri = it.toString()
            }
        }

        imgProfile.setOnClickListener {
            showImagePreview()
        }

        profileUri?.let {
            try {
                imgProfile.setImageURI(Uri.parse(it))
            } catch (e: Exception) {
                imgProfile.setImageResource(R.drawable.ic_user_placeholder)
            }
        }

        // Profile name
        edtProfileName.setText(profileName)
        valueName.text = profileName

        findViewById<ImageView>(R.id.btnEditProfileTop).setOnClickListener {
            showEditProfileDialog()
        }

        // ✅ Display the logged-in phone number from SharedPreferences
        val userPhone = prefs.getString("user_phone", "N/A")
        findViewById<TextView>(R.id.valuePhone).text = userPhone


// Delete Account
        findViewById<Button>(R.id.btnDeleteAccount).setOnClickListener {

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
        findViewById<Button>(R.id.btnLogout).setOnClickListener {

            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue") { _, _ ->

                    prefs.edit().clear().apply()

                    startActivity(
                        Intent(this, LoginActivity::class.java).apply {
                            flags =
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                    )

                    finish()
                }
                .show()
        }


    }
    private fun showImagePreview() {

        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_image_preview)

        val img = dialog.findViewById<ImageView>(R.id.imgPreview)

        profileUri?.let {
            img.setImageURI(Uri.parse(it))
        } ?: img.setImageResource(R.drawable.ic_user_placeholder)

        dialog.show()

        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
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

        val dialog = android.app.Dialog(this)
        dialog.setContentView(R.layout.dialog_edit_profile)

        val img = dialog.findViewById<ImageView>(R.id.imgEditProfile)
        val edtName = dialog.findViewById<EditText>(R.id.edtEditName)
        val tvPhone = dialog.findViewById<TextView>(R.id.tvEditPhone)
        val btnSave = dialog.findViewById<Button>(R.id.btnSaveProfile)

        // Load data
        edtName.setText(profileName)
        tvPhone.text = prefs.getString("user_phone", "")

        profileUri?.let {
            img.setImageURI(Uri.parse(it))
        }

        // Change image
        img.setOnClickListener {
            launcher.launch("image/*")
        }

        // Save
        btnSave.setOnClickListener {
            profileName = edtName.text.toString()
            valueName.text = profileName
            edtProfileName.setText(profileName)
            dialog.dismiss()
        }

        dialog.show()

        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.9).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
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


}