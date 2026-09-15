package com.example.myapplication
import com.primetalker.app.R

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import android.view.WindowManager
import androidx.core.widget.NestedScrollView
import com.google.android.material.button.MaterialButton
import android.view.inputmethod.InputMethodManager
import android.text.Editable
import android.text.TextWatcher
import androidx.appcompat.app.AlertDialog


class LoginActivity : AppCompatActivity() {

    private lateinit var etPhone: TextInputEditText
    private lateinit var etOTP: TextInputEditText
    private lateinit var tilOTP: TextInputLayout
    private lateinit var btnSendOTP: Button
    private lateinit var btnVerifyOTP: Button
    private lateinit var tvTimer: TextView

    private lateinit var btnResendOTP: MaterialButton
    private lateinit var tvOtpSent: TextView
    private lateinit var tvChangeNumber: TextView
    private lateinit var tilPhone: TextInputLayout
    private lateinit var tvSubtitle: TextView

    private var countDownTimer: CountDownTimer? = null
    private val timerDuration: Long = 30_000 // 30 sec

    // private val BASE_URL ="https://nodical-earlie-unyieldingly.ngrok-free.dev"
    private val BASE_URL = "https://primtalker-fqc4cfeffmh0hne6.canadacentral-01.azurewebsites.net" // ✅ Update here when deployed

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        etPhone = findViewById(R.id.etPhone)
        etOTP = findViewById(R.id.etOTP)
        tilOTP = findViewById(R.id.tilOTP)
        btnSendOTP = findViewById(R.id.btnSendOTP)
        btnVerifyOTP = findViewById(R.id.btnVerifyOTP)
        btnVerifyOTP.isEnabled = false
        btnVerifyOTP.alpha = 0.45f
        etOTP.addTextChangedListener(object : TextWatcher {

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {
            }

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {

                val enabled = s?.length == 6

                btnVerifyOTP.isEnabled = enabled

                btnVerifyOTP.animate()
                    .alpha(if (enabled) 1f else 0.45f)
                    .setDuration(180)
                    .start()

                btnVerifyOTP.elevation =
                    if (enabled) 8f
                    else 1f

            }

            override fun afterTextChanged(s: Editable?) {}

        })
        tvTimer = findViewById(R.id.tvTimer)
        btnResendOTP=findViewById(R.id.btnResendOTP)
        tvOtpSent=findViewById(R.id.tvOtpSent)
        tvChangeNumber=findViewById(R.id.tvChangeNumber)
        if (tryAutoLogin()) return

        tilOTP.visibility = View.GONE
        btnVerifyOTP.visibility = View.GONE
        tvTimer.visibility = View.GONE
        tilPhone = findViewById(R.id.tilPhone)
        tvSubtitle = findViewById(R.id.tvSubtitle)
        btnSendOTP.setOnClickListener {



            val phone = ensureE164(etPhone.text?.toString())

            if (phone == null) {
                toast("Enter phone like +91XXXXXXXXXX")
                return@setOnClickListener
            }

            btnSendOTP.isEnabled = false
            btnSendOTP.text = "Sending..."
            hideKeyboard()
            sendRealOTP(phone)
        }

        tvChangeNumber.setOnClickListener {

            countDownTimer?.cancel()

            tilPhone.visibility = View.VISIBLE
            btnSendOTP.visibility = View.VISIBLE

            tvSubtitle.visibility = View.VISIBLE

            tvOtpSent.visibility = View.GONE
            tvChangeNumber.visibility = View.GONE

            tilOTP.visibility = View.GONE
            btnVerifyOTP.visibility = View.GONE
            tvTimer.visibility = View.GONE
            btnResendOTP.visibility = View.GONE

            etPhone.isEnabled = true
            etPhone.isFocusableInTouchMode = true
            etPhone.isCursorVisible = true

            etPhone.requestFocus()
        }

        btnResendOTP.setOnClickListener {

            val phone = ensureE164(etPhone.text.toString()) ?: return@setOnClickListener

            btnResendOTP.visibility = View.GONE

            startTimer()
            btnResendOTP.isEnabled = false

            btnResendOTP.text = "Sending..."
            sendRealOTP(phone)
        }

        btnVerifyOTP.setOnClickListener {
            if (!btnVerifyOTP.isEnabled) return@setOnClickListener
            val code = etOTP.text?.toString()?.trim().orEmpty()
            if (code.isEmpty()) {
                toast("Enter OTP")
                return@setOnClickListener
            }

            val phone = ensureE164(etPhone.text?.toString())
            if (phone == null) {
                toast("Enter phone like +91XXXXXXXXXX")
                return@setOnClickListener
            }
            btnVerifyOTP.isEnabled = false
            btnVerifyOTP.text = "Verifying..."
            verifyRealOTP(phone, code)
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun ensureE164(input: String?): String? {
        val cleaned = input?.trim()?.replace(" ", "")?.replace("-", "")
        return if (cleaned != null && cleaned.startsWith("+") && cleaned.length >= 8) cleaned else null
    }

    private fun generateDeviceId(): String {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        var id = prefs.getString("device_id", null)
        if (id == null) {
            id = UUID.randomUUID().toString()
            prefs.edit().putString("device_id", id).apply()
        }
        return id
    }


    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.windowToken?.let {
            imm.hideSoftInputFromWindow(it, 0)
        }
    }

    private fun showKeyboard(view: View) {
        view.requestFocus()

        view.post {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun showOtpInputs() {

        tilPhone.visibility = View.GONE

        btnSendOTP.visibility = View.GONE

        tvSubtitle.visibility = View.GONE

        tvOtpSent.text = "OTP sent to\n${etPhone.text}"
        tvOtpSent.visibility = View.VISIBLE

        tvChangeNumber.visibility = View.VISIBLE

        tilOTP.visibility = View.VISIBLE

        tvTimer.visibility = View.VISIBLE

        btnVerifyOTP.visibility = View.VISIBLE

        btnResendOTP.visibility = View.GONE

        showKeyboard(etOTP)
    }

    private fun startTimer() {

        tvTimer.visibility = View.VISIBLE
        btnResendOTP.visibility = View.GONE

        countDownTimer?.cancel()

        countDownTimer = object : CountDownTimer(timerDuration,1000){

            override fun onTick(ms: Long) {

                val sec = ms/1000

                tvTimer.text = "Resend OTP in 00:${if(sec<10)"0$sec" else sec}"
            }

            override fun onFinish() {

                tvTimer.visibility = View.GONE

                btnResendOTP.visibility = View.VISIBLE
            }

        }.start()
    }

    private fun openMainActivity() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onDestroy() {
        countDownTimer?.cancel()
        super.onDestroy()
    }

    // ================== ✅ OTP Request ==================
    private fun sendRealOTP(phone: String) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                postJson("$BASE_URL/auth/request-otp", JSONObject().apply {
                    put("phone", phone)
                    put("device_id", generateDeviceId())
                })
            }
            if (result.ok) {

                val existingOtherDevice =
                    result.existing_other_device ?: false

                if (existingOtherDevice) {

                    AlertDialog.Builder(this@LoginActivity)
                        .setTitle("Account already logged in")
                        .setMessage(
                            "This account is currently logged in on another device.\n\n" +
                                    "Do you want to log out that device and continue here?"
                        )
                        .setNegativeButton("Cancel") { _, _ ->

                            btnSendOTP.text = "Send OTP"
                            btnSendOTP.isEnabled = true
                        }
                        .setPositiveButton("Continue") { _, _ ->

                            sendOTPAfterConfirmation(phone)
                        }
                        .setOnCancelListener {

                            btnSendOTP.text = "Send OTP"
                            btnSendOTP.isEnabled = true
                        }
                        .show()

                } else {

                    toast(result.message ?: "OTP Sent")
                    showOtpInputs()

                    startTimer()

                    btnSendOTP.text = "Send OTP"
                    btnSendOTP.isEnabled = true

                    btnResendOTP.isEnabled = true
                    btnResendOTP.text = "Resend OTP"
                }
            }
            else {

                countDownTimer?.cancel()

                tilOTP.visibility = View.GONE
                btnVerifyOTP.visibility = View.GONE
                tvTimer.visibility = View.GONE

                findViewById<View>(R.id.topAppBar).visibility = View.VISIBLE
                findViewById<View>(R.id.tvSubtitle).visibility = View.VISIBLE

                btnSendOTP.visibility = View.VISIBLE
                btnSendOTP.text = "Send OTP"
                btnSendOTP.isEnabled = true

                btnResendOTP.isEnabled = true

                btnResendOTP.text = "Resend OTP"
                etPhone.isEnabled = true
                etPhone.isFocusableInTouchMode = true
                etPhone.isCursorVisible = true

                val rawError = result.error ?: ""

                val message = when {

                    rawError.contains("Invalid parameter", true) ||
                            rawError.contains("To:", true) ->
                        "Please enter a valid phone number with country code."

                    rawError.contains("Unable to resolve host", true) ->
                        "No internet connection."

                    rawError.contains("timeout", true) ->
                        "The server is taking too long to respond."

                    rawError.contains("404") ->
                        "Service is temporarily unavailable. Please try again later."

                    rawError.contains("400") ->
                        "Unable to process your request. Please try again."

                    rawError.contains("429") ->
                        "Too many OTP requests. Please wait before trying again."

                    else ->
                        "Unable to send OTP. Please try again."
                }

                toast(message)
            }
        }
    }

    private fun sendOTPAfterConfirmation(phone: String) {

        lifecycleScope.launch {

            btnSendOTP.isEnabled = false
            btnSendOTP.text = "Sending..."

            val result = withContext(Dispatchers.IO) {

                postJson(
                    "$BASE_URL/auth/request-otp",
                    JSONObject().apply {
                        put("phone", phone)
                        put("device_id", generateDeviceId())
                        put("confirmed_existing_device", true)
                    }
                )
            }

            if (result.ok) {

                toast(result.message ?: "OTP Sent")

                showOtpInputs()

                startTimer()

                btnSendOTP.text = "Send OTP"
                btnSendOTP.isEnabled = true

                btnResendOTP.isEnabled = true
                btnResendOTP.text = "Resend OTP"

            } else {

                btnSendOTP.text = "Send OTP"
                btnSendOTP.isEnabled = true

                val rawError = result.error ?: ""

                val message = when {

                    rawError.contains("Unable to resolve host", true) ->
                        "No internet connection."

                    rawError.contains("timeout", true) ->
                        "The server is taking too long to respond."

                    rawError.contains("429") ->
                        "Too many OTP requests. Please wait before trying again."

                    else ->
                        "Unable to send OTP. Please try again."
                }

                toast(message)
            }
        }
    }


    // ================== ✅ OTP Verification ==================
    private fun verifyRealOTP(phone: String, code: String) {
        val deviceId = generateDeviceId()
        // Canonical identities
        val normalizedDisplay = if (phone.startsWith("+")) phone else "+${phone.filter { it.isDigit() }}"
        val twilioIdentity = normalizedDisplay.replace("+", "").filter { it.isDigit() }


        FirebaseMessaging.getInstance().token.addOnSuccessListener { fcmToken ->
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    postJson("$BASE_URL/auth/verify-otp", JSONObject().apply {
                        put("phone", phone)
                        put("code", code)
                        put("device_id", deviceId)
                        put("fcm_token", fcmToken)
                        put("identity", twilioIdentity)
                    })
                }

                if (result.ok) {
                    val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

                    // Preserve this device's permanent ID.
                    // It must survive logout/login and app restarts.
                    val savedDeviceId = prefs.getString("device_id", null)

                    // Clear stale login/account data only.
                    prefs.edit().clear().apply()

                    // Restore the same physical-device ID.
                    if (!savedDeviceId.isNullOrBlank()) {
                        prefs.edit()
                            .putString("device_id", savedDeviceId)
                            .apply()
                    }

                    // 🧩 2️⃣ Re-save the fresh, correct identity and tokens
                    val access = result.access_token ?: result.token
                    val mins = result.access_expires_in_minutes ?: 60

                    // --- NORMALIZE & SAVE IDENTITIES (do this right after login success) ---
                    val normalizedDisplay = if (phone.startsWith("+")) phone else "+${phone.filter { it.isDigit() }}"


                    prefs.edit()
                        .putString("access_token", access)
                        .putString("refresh_token", result.refresh_token)
                        .putLong("access_expiry_epoch", System.currentTimeMillis() + mins * 60_000L)
                        // identity variants:
                        .putString("identity", twilioIdentity)            // canonical digits-only identity used across app storage
                        .putString("twilio_identity", twilioIdentity)     // explicit key used by FCM / server (digits only)
                        .putString("identity_display", normalizedDisplay) // +E.164 for UI and server phone field
                        .putString("user_phone", normalizedDisplay)       // keep for VoiceApp.normalize fallback
                        .apply()

                    Log.d("LoginActivity", "Saved identities: twilio=$twilioIdentity display=$normalizedDisplay")


                    // ✅ 3️⃣ Immediately register for FCM & Twilio Voice
                    lifecycleScope.launch(Dispatchers.IO) {
                        try {
                            val json = JSONObject().apply {
                                put("identity", twilioIdentity)   // digits-only
                                put("phone", normalizedDisplay)   // +E164
                                put("fcm_token", fcmToken)
                            }
                            postJson("$BASE_URL/register", json)


                            withContext(Dispatchers.Main) {
                                val app = applicationContext as VoiceApp
                                app.registerTwilioVoice(twilioIdentity)   // prefer digits-only

                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                    toast("Login success")

                    lifecycleScope.launch {

                        ChatHistorySync.sync(
                            this@LoginActivity,
                            twilioIdentity
                        )

                        openMainActivity()
                    }
                }
                else {

                    btnVerifyOTP.text = "Verify OTP"
                    btnVerifyOTP.isEnabled = true

                    etOTP.requestFocus()

                    etOTP.selectAll()

                    toast(result.error ?: "Invalid OTP")
                }

            }
        }
    }


    // ================== ✅ Auto Login ==================
    private fun tryAutoLogin(): Boolean {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)

        val refresh = prefs.getString("refresh_token", null)

        // No refresh token = user must login again.
        if (refresh.isNullOrBlank()) {
            return false
        }

        // IMPORTANT:
        // Never trust only the locally stored access-token expiry.
        // The server decides whether this device's session is still active.
        val deviceId = generateDeviceId()

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                postJson(
                    "$BASE_URL/auth/refresh",
                    JSONObject().apply {
                        put("device_id", deviceId)
                        put("refresh_token", refresh)
                    }
                )
            }

            if (result.ok) {
                val newAccess = result.access_token ?: result.token

                if (newAccess.isNullOrBlank()) {
                    Log.e("Login", "Refresh succeeded but access token missing")
                    return@launch
                }

                val mins = result.access_expires_in_minutes ?: 60

                prefs.edit()
                    .putString("access_token", newAccess)
                    .putString(
                        "refresh_token",
                        result.refresh_token ?: refresh
                    )
                    .putLong(
                        "access_expiry_epoch",
                        System.currentTimeMillis() + mins * 60_000L
                    )
                    .apply()

                Log.d("Login", "✅ Server session still active")

                openMainActivity()

            } else {
                // VERY IMPORTANT:
                // This includes "Session revoked".
                Log.w(
                    "Login",
                    "❌ Server rejected session: ${result.error}"
                )

                // Clear login/session data.
                // Preserve device_id.
                val savedDeviceId =
                    prefs.getString("device_id", null)

                prefs.edit().clear().apply()

                if (!savedDeviceId.isNullOrBlank()) {
                    prefs.edit()
                        .putString("device_id", savedDeviceId)
                        .apply()
                }

                runOnUiThread {
                    toast("Your account was signed in on another device.")
                }
            }
        }

        // We are waiting for the server.
        return true
    }



    // ================== ✅ Network Helper ==================
    data class ApiResult(
        val ok: Boolean,
        val message: String? = null,
        val error: String? = null,
        val token: String? = null,
        val access_token: String? = null,
        val access_expires_in_minutes: Int? = null,
        val refresh_token: String? = null,
        val existing_other_device: Boolean? = null
    )

    private fun postJson(urlStr: String, body: JSONObject): ApiResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 15000
                doInput = true
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            BufferedWriter(OutputStreamWriter(conn.outputStream, Charsets.UTF_8)).use { w ->
                w.write(body.toString())
                w.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = BufferedReader(InputStreamReader(stream)).use { it.readText() }
            val json = try { JSONObject(respText) } catch (_: Exception) { JSONObject() }

            ApiResult(
                ok = json.optBoolean("ok", code in 200..299),
                message = json.optString("message", null),
                error = json.optString("error", if (code in 200..299) null else "HTTP $code"),
                token = json.optString("token", null),
                access_token = json.optString("access_token", null),
                access_expires_in_minutes = json.optInt("access_expires_in_minutes", 0)
                    .let { if (it == 0) null else it },
                refresh_token = json.optString("refresh_token", null),

                // ADD THIS
                existing_other_device =
                    if (json.has("existing_other_device"))
                        json.optBoolean("existing_other_device")
                    else
                        null
            )
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }
}