package com.example.myapplication
import com.primetalker.app.R
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.twilio.voice.Call as VoiceCall
import com.twilio.voice.CallException
import com.twilio.voice.ConnectOptions
import com.twilio.voice.Voice
import okhttp3.Call as OkHttpCall
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import android.util.Log
import android.view.MotionEvent
import android.widget.ImageButton
import android.widget.ImageView
import android.os.Handler
import android.os.Looper
import androidx.core.view.WindowCompat
import org.json.JSONArray


data class ContactItem(
    val name: String,
    val number: String
)
class CallActivity : AppCompatActivity() {

    private lateinit var edtPhoneNumber: EditText
    private lateinit var spinnerCountryCode: Spinner

    private var isCalling = false
    private lateinit var searchBar: EditText
    private lateinit var btnAudioCall: ImageButton
    private lateinit var btnVideoCall: ImageButton
    private lateinit var btnPickContact: ImageView
    private lateinit var btnDeleteNumber: ImageView

    private lateinit var dialerPanel: LinearLayout
    private lateinit var fabDialer: ImageView
    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout
    private var searchPermissionToastShown = false
    private var callTimeoutHandler: Handler? = null
    private fun startOutgoingTimeout() {

        callTimeoutHandler?.removeCallbacksAndMessages(null)

        callTimeoutHandler = Handler(Looper.getMainLooper())

        callTimeoutHandler?.postDelayed({

            val call = CallStateManager.currentCall

            val isAudioConnected =
                call?.state == VoiceCall.State.CONNECTED

            val isVideoConnected =
                CallStateManager.state ==
                        CallStateManager.State.VIDEO_CONNECTED

            if (!(isAudioConnected || isVideoConnected)
                && !CallStateManager.isCallEnded) {

                CallStateManager.endCall(this@CallActivity)

                notifyBackendEndCallSafely()

                val i = Intent("ACTION_FORCE_END_CALL").apply {
                    putExtra("reason", "timeout")
                    `package` = packageName
                }

                sendBroadcast(i)

                runOnUiThread {

                    Toast.makeText(
                        this@CallActivity,
                        "No response from user",
                        Toast.LENGTH_SHORT
                    ).show()

                    finish()
                }
            }

        },30000)
    }
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }
    private val REQUEST_CONTACT = 100
    private lateinit var recyclerAdapter: ContactsAdapter
    private val contactsList = mutableListOf<ContactItem>()
    private val countryCodes = listOf("+1", "+91", "+44", "+81", "+61", "+49")



    private val prefs by lazy { getSharedPreferences("app_prefs", MODE_PRIVATE) }
    private val CURRENT_USER_ID: String
        get() = prefs.getString("identity", "") ?: ""

    private val AUDIO_PERMISSION_CODE = 991

    private val CONTACT_PERMISSION_CODE = 992
    private val CAMERA_PERMISSION_CODE = 993

    private fun hasCameraPermission(): Boolean {
        return checkSelfPermission(
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun requestCameraPermission() {
        requestPermissions(
            arrayOf(android.Manifest.permission.CAMERA),
            CAMERA_PERMISSION_CODE
        )
    }
    private var isSearching = false
    private fun hasAudioPermission(): Boolean {
        return checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioPermission() {
        requestPermissions(
            arrayOf(android.Manifest.permission.RECORD_AUDIO),
            AUDIO_PERMISSION_CODE
        )
    }

    private fun normalizePhoneWithCountry(number: String): String {
        var cleaned = number.trim().replace(" ", "").replace("-", "")

        // If number already starts with + and digits → valid E.164
        if (cleaned.startsWith("+")) return cleaned

        // Get the selected country code from spinner (e.g. "+91")
        val countryCode = spinnerCountryCode.selectedItem.toString()

        // Remove leading zeros if present
        cleaned = cleaned.trimStart('0')

        // Combine country code + digits
        return countryCode + cleaned
    }


    private fun toE164(number: String): String? {
        return try {
            val phoneUtil = com.google.i18n.phonenumbers.PhoneNumberUtil.getInstance()

            val region = phoneUtil.getRegionCodeForCountryCode(
                spinnerCountryCode.selectedItem.toString().replace("+", "").toInt()
            )

            val parsed = phoneUtil.parse(number, region)

            phoneUtil.format(
                parsed,
                com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat.E164
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun formatInternational(number: String): String {
        return try {
            val phoneUtil = com.google.i18n.phonenumbers.PhoneNumberUtil.getInstance()
            val parsed = phoneUtil.parse(number, null)
            phoneUtil.format(
                parsed,
                com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL
            )
        } catch (e: Exception) {
            number
        }
    }

    private val voiceListener = object : VoiceCall.Listener {

        override fun onRinging(call: VoiceCall) {
            Log.d("CallActivity", "📞 Ringing")
        }

        override fun onConnected(call: VoiceCall) {
            Log.d("CallActivity", "✅ Caller connected")

            CallStateManager.setOutgoing(call)
            CallStateManager.caller =
                normalizePhoneWithCountry(
                    edtPhoneNumber.text.toString()
                )
            CallStateManager.state = CallStateManager.State.CONNECTED

            callTimeoutHandler?.removeCallbacksAndMessages(null)
            val serviceIntent = Intent(this@CallActivity, CallNotificationService::class.java).apply {
                action = "START_ONGOING"
                putExtra("caller", CallHolder.callerDisplayName ?: "Unknown")
                putExtra("isVideo", false)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            callTimeoutHandler?.removeCallbacksAndMessages(null)



        }

        override fun onDisconnected(call: VoiceCall, error: CallException?) {

            isCalling = false

            Log.d("CallActivity", "📴 Caller disconnected")

            callTimeoutHandler?.removeCallbacksAndMessages(null)

            runOnUiThread {
                finish()
            }
        }

        override fun onConnectFailure(call: VoiceCall, error: CallException) {
            isCalling = false
            callTimeoutHandler?.removeCallbacksAndMessages(null)
            Log.e("CallActivity", "❌ Call failed: ${error.message}")
            CallStateManager.endCall(this@CallActivity)
            runOnUiThread {
                Toast.makeText(this@CallActivity, "Call failed", Toast.LENGTH_SHORT).show()
            }
        }

        override fun onReconnecting(call: VoiceCall, error: CallException) {
            Log.w("CallActivity", "🔄 Reconnecting")

            val i = Intent("ACTION_CALL_RECONNECTING").apply {
                `package` = packageName
            }
            sendBroadcast(i)
        }

        override fun onReconnected(call: VoiceCall) {
            Log.d("CallActivity", "🔁 Reconnected")

            val i = Intent("ACTION_CALL_RESTORED").apply {
                `package` = packageName
            }
            sendBroadcast(i)
        }
    }


    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_call)

        edtPhoneNumber = findViewById(R.id.edtPhoneNumber)
        spinnerCountryCode = findViewById(R.id.spinnerCountryCode)
        searchBar = findViewById(R.id.searchBar)
        btnAudioCall = findViewById(R.id.btnAudioCall)
        btnVideoCall = findViewById(R.id.btnVideoCall)
        btnPickContact = findViewById(R.id.btnPickContact)
        btnDeleteNumber = findViewById(R.id.btnDeleteNumber)
        dialerPanel = findViewById(R.id.dialerPanel)
        fabDialer = findViewById(R.id.fabDialer)




        val dragView = dialerPanel // 🔥 entire panel draggable
        dialerPanel.isClickable = true
        dialerPanel.isFocusable = true
        dragView.setOnTouchListener(object : View.OnTouchListener {

            private var lastY = 0f

            override fun onTouch(v: View?, event: MotionEvent): Boolean {

                when (event.actionMasked) {

                    MotionEvent.ACTION_DOWN -> {
                        lastY = event.rawY
                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dy = event.rawY - lastY

                        // 🔥 move instantly (no lag)
                        val newY = dialerPanel.translationY + dy

                        // limit upward movement
                        if (newY >= 0) {
                            dialerPanel.translationY = newY
                        }

                        lastY = event.rawY
                        return true
                    }

                    MotionEvent.ACTION_UP -> {

                        val shouldClose = dialerPanel.translationY > dialerPanel.height * 0.25

                        if (shouldClose) {
                            dialerPanel.animate()
                                .translationY(dialerPanel.height.toFloat())
                                .setDuration(120)
                                .withEndAction {
                                    dialerPanel.visibility = View.GONE
                                    dialerPanel.translationY = 0f
                                    fabDialer.setImageResource(R.drawable.ic_dialpad)
                                    findViewById<View>(R.id.bottomDock).visibility = View.VISIBLE
                                }
                                .start()
                        } else {
                            dialerPanel.animate()
                                .translationY(0f)
                                .setDuration(120)
                                .start()
                        }

                        return true
                    }
                }
                return false
            }
        })

        val arrow = findViewById<ImageView>(R.id.imgArrow) // give id to arrow

        arrow.setOnClickListener {
            spinnerCountryCode.performClick()
        }

        val countryAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            countryCodes
        )
        countryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCountryCode.adapter = countryAdapter
        spinnerCountryCode.setSelection(countryCodes.indexOf("+91"))

        recyclerAdapter = ContactsAdapter(
            emptyList(),
            onAudioClick = { number -> startSmartVoiceCall(number) },
            onVideoClick = { number -> startAppVideoCall(number) },
            onDeleteClick = { peer -> deleteHistory(peer) },
            onItemClick = { number ->
                // ✅ SAME behavior as clicking call button
                startSmartVoiceCall(number)
            }
        )
        val recyclerView = findViewById<RecyclerView>(R.id.recyclerMixed)
        recyclerView.adapter = recyclerAdapter
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerAdapter.updateList(listOf("No contact found"))
        if (hasContactPermission()) {

            loadPhoneContacts()

            // 🔥 LOAD OFFLINE CACHE IMMEDIATELY
            loadCachedHistory()

            // 🔥 THEN REFRESH FROM SERVER
            loadCallHistory()
        }

        searchBar.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                // 🔥 AUTO CLOSE DIALER WHEN SEARCHING
                if (s.toString().isNotEmpty() && dialerPanel.visibility == View.VISIBLE) {
                    dialerPanel.visibility = View.GONE
                    fabDialer.setImageResource(R.drawable.ic_dialpad)
                    findViewById<View>(R.id.bottomDock).visibility = View.VISIBLE
                }

                val query = s.toString().trim()

                isSearching = query.isNotEmpty()
                if (isSearching && !hasContactPermission()) {

                    if (!searchPermissionToastShown) {

                        Toast.makeText(
                            this@CallActivity,
                            "Contacts permission required to search contacts",
                            Toast.LENGTH_SHORT
                        ).show()

                        searchPermissionToastShown = true
                    }

                    recyclerAdapter.updateList(
                        listOf("Allow Contacts permission to search contacts")
                    )

                    return
                }
                if (!isSearching) {
                    loadCallHistory()
                    return
                }

                val queryLower = query.lowercase()
                val queryDigits = digitsOnly(query)

                val filteredContacts = contactsList.filter {

                    val nameMatch = it.name.contains(query, ignoreCase = true)

                    val numberMatch =
                        queryDigits.isNotEmpty() &&
                                digitsOnly(it.number).contains(queryDigits)

                    nameMatch || numberMatch
                }

                val displayList = filteredContacts.map {
                    "${it.name}|${it.number}|contact"
                }

                recyclerAdapter.updateList(
                    if (displayList.isEmpty()) listOf("No contact found")
                    else displayList
                )
            }
        })

        dockChats = findViewById(R.id.dock_chats_layout)
        dockTranslate = findViewById(R.id.dock_translate_layout)
        dockCalls = findViewById(R.id.dock_calls_layout)
        dockSettings = findViewById(R.id.dock_settings_layout)
        highlightCurrentPage(dockCalls)

        dockChats.setOnClickListener { startActivity(Intent(this, ChatListActivity::class.java)) }
        dockSettings.setOnClickListener {
            startActivity(
                Intent(
                    this,
                    SettingsActivity::class.java
                )
            )
        }
        dockTranslate.setOnClickListener { startActivity(Intent(this, MainActivity::class.java)) }

        btnPickContact.setOnClickListener {

            if (!hasContactPermission()) {

                requestContactPermission()

                Toast.makeText(
                    this,
                    "Contacts permission required",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            val intent = Intent(
                Intent.ACTION_PICK,
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            )

            startActivityForResult(intent, REQUEST_CONTACT)
        }

        btnDeleteNumber.setOnClickListener {
            val text = edtPhoneNumber.text.toString()
            if (text.isNotEmpty()) edtPhoneNumber.setText(text.dropLast(1))

        }

        val dialerGrid = findViewById<GridLayout>(R.id.dialerGrid)
        for (i in 0 until dialerGrid.childCount) {
            val child = dialerGrid.getChildAt(i)
            if (child is Button) child.setOnClickListener { edtPhoneNumber.append(child.text) }
        }

        btnAudioCall.setOnClickListener {
            val fullNumber = normalizePhoneWithCountry(edtPhoneNumber.text.toString())
            if (fullNumber.isNotEmpty()) startSmartVoiceCall(fullNumber)
            else Toast.makeText(this, "Enter a phone number", Toast.LENGTH_SHORT).show()
        }


        btnVideoCall.setOnClickListener {
            val peer = edtPhoneNumber.text.toString().trim()
            if (peer.isNotEmpty()) startAppVideoCall(peer)
            else Toast.makeText(this, "Enter a user/identity", Toast.LENGTH_SHORT).show()
        }

        val bottomDock = findViewById<View>(R.id.bottomDock)

        fabDialer.setOnClickListener {
            if (dialerPanel.visibility == View.GONE) {
                dialerPanel.visibility = View.VISIBLE
                fabDialer.setImageResource(R.drawable.ic_backspace)

                bottomDock.visibility = View.GONE   // 🔥 hide dock

            } else {
                dialerPanel.visibility = View.GONE
                fabDialer.setImageResource(R.drawable.ic_dialpad)

                bottomDock.visibility = View.VISIBLE // 🔥 show dock back
            }
        }


    }


    override fun onResume() {
        super.onResume()

        // Only reload history if search bar is empty
        if (searchBar.text.toString().trim().isEmpty()) {

            // 🔥 SHOW CACHE FIRST
            loadCachedHistory()

            // 🔥 THEN TRY SERVER
            loadCallHistory()
        }

        if (hasContactPermission()) {

            if (searchBar.text.toString().isEmpty()) {
                loadCallHistory()
            }

            loadPhoneContacts()
            downloadRegisteredUsers()
        }
    }

    private fun deleteHistory(peer: String) {

        val identity = prefs.getString("identity", "")!!
            .replace("[^0-9]".toRegex(), "")

        val json = JSONObject().apply {
            put("identity", identity)
            put("peer", peer.replace("[^0-9]".toRegex(), ""))
        }

        httpPost("${NetworkConfig.BASE_URL}/delete-call-history", json) { ok, _, _ ->
            if (ok) {
                runOnUiThread { loadCallHistory() }
            }
        }
    }

    private fun toggleDialer() {
        if (dialerPanel.visibility == View.VISIBLE) {
            dialerPanel.visibility = View.GONE
            fabDialer.setImageResource(R.drawable.ic_dialpad)
        } else {
            dialerPanel.visibility = View.VISIBLE
            fabDialer.setImageResource(R.drawable.ic_backspace)
        }
    }


    private fun getFullPhoneNumber(): String {
        val number = edtPhoneNumber.text.toString().trim()
        return if (number.isNotEmpty()) normalizePhoneWithCountry(number) else ""
    }


    // ---------- Outgoing PSTN (audio) via Twilio Voice ----------
    private fun startPstnCall(e164Number: String) {
        CallHolder.isOutgoing = true   // ✅ mark early

        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val idDigits = prefs.getString("identity", CURRENT_USER_ID)?.replace("[^0-9]".toRegex(), "")
            ?: CURRENT_USER_ID
        httpGet("${NetworkConfig.BASE_URL}/voice-token?identity=$idDigits") { ok, json, err ->
            if (!ok) {
                runOnUiThread {
                    Toast.makeText(this, "Voice token error: $err", Toast.LENGTH_SHORT).show()
                }
                return@httpGet
            }
            val token = json.optString("token")
            if (token.isNullOrEmpty()) {
                runOnUiThread {
                    Toast.makeText(this, "Missing Voice token", Toast.LENGTH_SHORT).show()
                }
                return@httpGet
            }

            val options = ConnectOptions.Builder(token)
                .params(mapOf("To" to e164Number))
                .build()


            val activeCall: VoiceCall = Voice.connect(this, options, object : VoiceCall.Listener {
                override fun onConnected(call: VoiceCall) {}
                override fun onDisconnected(call: VoiceCall, error: CallException?) {}
                override fun onConnectFailure(call: VoiceCall, error: CallException) {
                    runOnUiThread {
                        Toast.makeText(
                            this@CallActivity,
                            "Connect failed: ${error.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                override fun onRinging(call: VoiceCall) {}
                override fun onReconnecting(call: VoiceCall, error: CallException) {}
                override fun onReconnected(call: VoiceCall) {}
            })


            val i = Intent(this, CallScreenActivity::class.java).apply {
                putExtra("call_mode", CallMode.PSTN_AUDIO.name)
                putExtra("display_name", e164Number)
            }
            startActivity(i)
        }
    }


    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == AUDIO_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                Toast.makeText(this, "Permission granted. Please try calling again.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Microphone permission is required for calls.", Toast.LENGTH_LONG).show()
            }
        }

        if (requestCode == CAMERA_PERMISSION_CODE) {

            if (
                grantResults.isNotEmpty() &&
                grantResults[0] ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {

                Toast.makeText(
                    this,
                    "Camera permission granted. Please try again.",
                    Toast.LENGTH_SHORT
                ).show()

            } else {

                Toast.makeText(
                    this,
                    "Camera permission is required for video calls.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        if (requestCode == CONTACT_PERMISSION_CODE) {

            if (
                grantResults.isNotEmpty() &&
                grantResults[0] ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {

                loadPhoneContacts()
                loadCallHistory()

            } else {

                Toast.makeText(
                    this,
                    "Contacts permission is required to pick contacts",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }



    private fun hasContactPermission(): Boolean {
        return checkSelfPermission(android.Manifest.permission.READ_CONTACTS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun requestContactPermission() {
        requestPermissions(
            arrayOf(android.Manifest.permission.READ_CONTACTS),
            CONTACT_PERMISSION_CODE
        )
    }


    private fun loadPhoneContacts() {
        if (!hasContactPermission()) {
            return
        }

        contactsList.clear()


        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )

        cursor?.use {
            while (it.moveToNext()) {

                val name = it.getString(0) ?: continue
                val numberRaw = it.getString(1) ?: continue

                val phoneUtil = com.google.i18n.phonenumbers.PhoneNumberUtil.getInstance()

                try {

                    val parsed = phoneUtil.parse(numberRaw, null)

                    val e164 = phoneUtil.format(
                        parsed,
                        com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat.E164
                    )

                    val identity = e164.replace("+", "")

                    contactsList.add(
                        ContactItem(
                            name = name,
                            number = identity
                        )
                    )

                } catch (e: Exception) {

                    val identity = PhoneUtils.normalizeIdentity(numberRaw)

                    contactsList.add(
                        ContactItem(
                            name = name,
                            number = identity
                        )
                    )
                }
            }
        }

        Log.d("DEBUG", "Loaded contacts: ${contactsList.size}")
    }


    private fun downloadRegisteredUsers() {

        if (contactsList.isEmpty()) return

        val json = JSONObject()

        val arr = JSONArray()

        contactsList.forEach {

            arr.put(
                PhoneUtils.normalizeIdentity(it.number)
            )

        }

        json.put("numbers", arr)

        httpPost(
            "${NetworkConfig.BASE_URL}/registered-users",
            json
        ) { ok, response, _ ->

            if (!ok) return@httpPost

            try {

                val registeredArray =
                    response.getJSONArray("registered")

                val registeredSet = mutableSetOf<String>()

                for (i in 0 until registeredArray.length()) {

                    registeredSet.add(
                        PhoneUtils.normalizeIdentity(
                            registeredArray.getString(i)
                        )
                    )

                }

                RegisteredUserCache.save(
                    this,
                    registeredSet
                )

                android.util.Log.d(
                    "REGISTERED_USERS",
                    registeredSet.toString()
                )

                runOnUiThread {

                    if (searchBar.text.toString().trim().isNotEmpty()) {

                        searchBar.setText(searchBar.text)

                    }

                }

            } catch (e: Exception) {

                e.printStackTrace()

            }

        }

    }


    private fun digitsOnly(number: String): String {
        return number.replace("[^0-9]".toRegex(), "")
    }



    private fun startSmartVoiceCall(targetNumber: String) {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val active = cm.activeNetworkInfo

        if (active == null || !active.isConnected) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show()
            return
        }
        if (isCalling || CallStateManager.state != CallStateManager.State.IDLE) {
            Toast.makeText(this, "Call already in progress", Toast.LENGTH_SHORT).show()
            return
        }

        isCalling = true
        CallStateManager.isCallEnded = false


        if (!hasAudioPermission()) {
            isCalling = false
            requestAudioPermission()
            return
        }
        // 0️⃣ Get caller identity FIRST
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val fromDigits = prefs.getString("identity", "")!!
            .replace("[^0-9]".toRegex(), "")


        // 1️⃣ Get Voice token
        httpGet("${NetworkConfig.BASE_URL}/voice-token?identity=$fromDigits") { ok, json, err ->

            if (!ok) {
                isCalling = false

                runOnUiThread {
                    Toast.makeText(
                        this@CallActivity,
                        "Server is down",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                return@httpGet
            }


            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(Intent(this, CallForegroundService::class.java))
            } else {
                startService(Intent(this, CallForegroundService::class.java))
            }


            val token = json.optString("token")


            // 3️⃣ Ask backend to call callee
            httpPost(
                "${NetworkConfig.BASE_URL}/call-user",
                JSONObject().apply {
                    put("fromIdentity", fromDigits)
                    put("toIdentity", targetNumber.replace("[^0-9]".toRegex(), ""))
                }
            ) { ok, json, err ->

                if (!ok) {
                    isCalling = false

                    runOnUiThread {
                        Toast.makeText(
                            this@CallActivity,
                            "Server is down",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    return@httpPost
                }

                val status = json.optString("status")
                if (status == "not_registered") {

                    runOnUiThread {

                        InviteUtils.invite(
                            this@CallActivity,
                            PhoneUtils.normalizeIdentity(targetNumber)
                        )

                    }

                    isCalling = false
                    return@httpPost
                }

                if (status == "busy") {
                    runOnUiThread {
                        startActivity(
                            Intent(this, CallScreenActivity::class.java).apply {
                                putExtra("call_mode", "PSTN_AUDIO")
                                putExtra("display_name", targetNumber)
                                putExtra("show_busy", true)
                            }
                        )
                    }
                    isCalling = false
                    return@httpPost
                }

                // Create Twilio call FIRST
                val options = ConnectOptions.Builder(token)
                    .params(mapOf("To" to "+${PhoneUtils.normalizeIdentity(targetNumber)}"))
                    .build()

                val call = Voice.connect(this, options, voiceListener)
                startOutgoingTimeout()
                callTimeoutHandler = Handler(Looper.getMainLooper())


                callTimeoutHandler = Handler(Looper.getMainLooper())
                callTimeoutHandler?.removeCallbacksAndMessages(null)
                CallStateManager.state = CallStateManager.State.OUTGOING

                CallStateManager.setOutgoing(call)


                runOnUiThread {

                    val serviceIntent = Intent(this, CallNotificationService::class.java).apply {
                        action = "START_ONGOING"
                        putExtra("caller", targetNumber)
                        putExtra("isVideo", false)
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }

                    CallHolder.callerDisplayName = targetNumber

                    startActivity(
                        Intent(this, CallScreenActivity::class.java).apply {
                            putExtra("call_mode", "PSTN_AUDIO")
                            putExtra("display_name", targetNumber)
                            putExtra("start_timer_now", false)
                        }
                    )
                }

                isCalling = false
            }
        }

        callTimeoutHandler = Handler(Looper.getMainLooper())


    }




    private fun notifyBackendEndCall() {
        try {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val from = prefs.getString("identity", "") ?: ""
            val to = edtPhoneNumber.text.toString()

            val json = JSONObject().apply {
                put("fromIdentity", from)
                put("toIdentity", to)
            }

            val body = json.toString()
                .toRequestBody("application/json".toMediaType())

            val req = Request.Builder()
                .url("${NetworkConfig.BASE_URL}/end-call")
                .post(body)
                .build()

            httpClient.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: okhttp3.Call, e: IOException) {}
                override fun onResponse(call: okhttp3.Call, response: Response) {}
            })

        } catch (_: Exception) {}
    }


    // ---------- Outgoing App↔App video via Twilio Video ----------
    private fun startAppVideoCall(peerIdentity: String) {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val active = cm.activeNetworkInfo

        if (active == null || !active.isConnected) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show()
            return
        }
        if (isCalling) {
            Log.d("CallActivity", "Call already in progress")
            return
        }

        isCalling = true
        CallStateManager.isCallEnded = false
        if (!hasAudioPermission()) {

            isCalling = false

            requestAudioPermission()

            Toast.makeText(
                this,
                "Microphone permission required for video calls",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        if (!hasCameraPermission()) {

            isCalling = false

            requestCameraPermission()

            Toast.makeText(
                this,
                "Camera permission required for video calls",
                Toast.LENGTH_LONG
            ).show()

            return
        }
        startOutgoingTimeout()
        // ✅ Always prepend country code if missing
        val selectedCode = spinnerCountryCode.selectedItem.toString()
        val normalized = PhoneUtils.normalizeIdentity(peerIdentity)


        // ✅ Get stored Twilio identity (do not use CURRENT_USER_ID)
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val fromIdentity = prefs.getString("identity", null)
        if (fromIdentity.isNullOrEmpty()) {
            runOnUiThread {
                Toast.makeText(
                    this,
                    "No Twilio identity found — please re-login.",
                    Toast.LENGTH_LONG
                ).show()
                isCalling = false
            }
            return
        }

        if (fromIdentity == null) {
            runOnUiThread {
                Toast.makeText(
                    this,
                    "No Twilio identity found — please re-login.",
                    Toast.LENGTH_LONG
                ).show()
            }
            isCalling = false
            return
        }

        val call = CallHolder.activeCall

        if (call != null) {
            val state = call.state
            Log.d("VideoCall", "🟡 ActiveCall state = $state")

            // TRUE active call → block video
            if (state == VoiceCall.State.CONNECTING ||
                state == VoiceCall.State.RINGING ||
                state == VoiceCall.State.CONNECTED ||
                state == VoiceCall.State.RECONNECTING
            ) {

                Toast.makeText(
                    this,
                    "Voice call in progress — can’t start video.",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            // If DISCONNECTED → clean ghost call
            if (state == VoiceCall.State.DISCONNECTED) {
                Log.d("VideoCall", "🧹 Cleaning ghost/disconnected call")
                CallHolder.activeCall = null
            }
        }


        val payload = JSONObject().apply {
            put("fromIdentity", fromIdentity)
            put("toIdentity", normalized)
        }

        Log.d("VideoCall", "🎥 Sending video invite: $fromIdentity ➡️ $normalized")

        httpPost("${NetworkConfig.BASE_URL}/video-invite", payload) { ok, json, err ->
            if (!ok) {
                isCalling = false

                runOnUiThread {
                    Toast.makeText(
                        this@CallActivity,
                        "Server is down",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                return@httpPost
            }

            val status = json.optString("status")

            if (status == "not_registered") {

                runOnUiThread {

                    InviteUtils.invite(
                        this@CallActivity,
                        PhoneUtils.normalizeIdentity(normalized)
                    )

                }

                isCalling = false
                return@httpPost
            }


            val token = json.optString("token")
            val room = json.optString("room")
            if (token.isNullOrEmpty() || room.isNullOrEmpty()) {
                runOnUiThread {
                    Toast.makeText(this, "Invalid server response", Toast.LENGTH_LONG).show()
                }
                isCalling = false
                return@httpPost
            }
            CallStateManager.state = CallStateManager.State.VIDEO_OUTGOING
            CallStateManager.isCallEnded = false
            // ✅ Start video call UI (does not touch Voice SDK)
            val i = Intent(this, CallScreenActivity::class.java).apply {
                putExtra("call_mode", CallMode.APP_VIDEO.name)
                putExtra("display_name", normalized)
                putExtra("room_name", room)
                putExtra("access_token", token)
            }
            runOnUiThread {
                startActivity(i)
            }
            CallStateManager.state = CallStateManager.State.VIDEO_OUTGOING
            CallStateManager.startOutgoingVideo(
                this,
                room,
                token,
                normalized
            )
            // 🔥 ADD THIS EXACTLY BELOW startOutgoingVideo()
            callTimeoutHandler = Handler(Looper.getMainLooper())
            callTimeoutHandler?.removeCallbacksAndMessages(null)

            isCalling = false
        }

        loadCallHistory()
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
            } catch (_: Exception) {
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_CONTACT && resultCode == Activity.RESULT_OK) {

            val uri = data?.data ?: return

            val cursor = contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )

            cursor?.use {
                if (it.moveToFirst()) {

                    val rawNumber = it.getString(0)

                    // Use libphonenumber to parse correctly
                    try {
                        val phoneUtil = com.google.i18n.phonenumbers.PhoneNumberUtil.getInstance()

                        val parsed = phoneUtil.parse(rawNumber, null)

                        val e164 = phoneUtil.format(
                            parsed,
                            com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat.E164
                        )

                        // Extract country code
                        val countryCode = "+${parsed.countryCode}"

                        // Set spinner automatically
                        val index = countryCodes.indexOf(countryCode)
                        if (index >= 0) {
                            spinnerCountryCode.setSelection(index)
                        }

                        // Set number WITHOUT country code
                        val national = parsed.nationalNumber.toString()
                        edtPhoneNumber.setText(national)


                    } catch (e: Exception) {
                        edtPhoneNumber.setText(rawNumber.replace("[^0-9]".toRegex(), ""))
                    }
                }
            }
        }
    }

    // ----- HTTP helpers (labels fixed; OkHttp types explicit) -----
    private fun httpGet(url: String, cb: (ok: Boolean, json: JSONObject, err: String?) -> Unit) {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: OkHttpCall, e: IOException) =
                cb(false, JSONObject(), e.message)

            override fun onResponse(call: OkHttpCall, response: Response) {
                response.use {
                    val body = it.body?.string().orEmpty()

                    try {
                        val jsonResp = if (body.isNotEmpty()) JSONObject(body) else JSONObject()
                        cb(it.isSuccessful, jsonResp, if (it.isSuccessful) null else it.message)
                    } catch (e: Exception) {
                        cb(false, JSONObject(), "Invalid server response")
                    }
                }
            }
        })
    }

    private fun httpPost(
        url: String,
        json: JSONObject,
        cb: (ok: Boolean, json: JSONObject, err: String?) -> Unit
    ) {
        val body = json.toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url(url).post(body).build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                cb(false, JSONObject(), e.message)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    val b = it.body?.string().orEmpty()

                    try {
                        val jsonResp = if (b.isNotEmpty()) JSONObject(b) else JSONObject()
                        cb(it.isSuccessful, jsonResp, if (it.isSuccessful) null else it.message)
                    } catch (e: Exception) {
                        cb(false, JSONObject(), "Invalid server response")
                    }
                }
            }
        })
    }


    private fun isLikelyJson(contentType: String?): Boolean =
        contentType?.lowercase()?.contains("application/json") == true

    private fun tryParseJsonOrNull(raw: String): JSONObject? = try {
        JSONObject(raw)
    } catch (_: Exception) {
        null
    }




    private fun loadCachedHistory() {
        val cached = prefs.getString("call_history_cache", null)

        if (cached != null) {
            val list = cached.split("||")
            recyclerAdapter.updateList(list)
        } else {
            recyclerAdapter.updateList(listOf("No calls yet"))
        }
    }
    private fun loadCallHistory() {
        if (isSearching) return
        val identity = prefs.getString("identity", "")!!
            .replace("[^0-9]".toRegex(), "")
        Log.d("DEBUG", "Contacts size: ${contactsList.size}")
        httpGet("${NetworkConfig.BASE_URL}/call-history?identity=$identity") { ok, json, _ ->
            if (!ok) {
                runOnUiThread { loadCachedHistory() }
                return@httpGet
            }

            val list = mutableListOf<String>()
            val arr = json.getJSONArray("history")

            for (i in 0 until arr.length()) {

                val obj = arr.getJSONObject(i)

                val peer = obj.optString("peer", "")
                val totalCalls = obj.optInt("total_calls", 0)
                val lastRaw = obj.optString("last_called", "")
                val direction = obj.optString("last_direction", "outgoing")

                if (peer.isEmpty() || lastRaw.isEmpty()) continue

                try {

                    // Parse ISO time safely
                    val parser = java.text.SimpleDateFormat(
                        "yyyy-MM-dd'T'HH:mm:ss",
                        java.util.Locale.getDefault()
                    )

                    parser.timeZone = java.util.TimeZone.getTimeZone("UTC")

                    val date = parser.parse(lastRaw.substring(0, 19))

                    val formatter = java.text.SimpleDateFormat(
                        "dd MMM yyyy • hh:mm a",
                        java.util.Locale.getDefault()
                    )

                    val formattedTime = formatter.format(date!!)

                    val peerDigits = digitsOnly(peer)

                    val savedContact = contactsList.firstOrNull {
                        digitsOnly(it.number).endsWith(peerDigits) ||
                                peerDigits.endsWith(digitsOnly(it.number))
                    }

                    val displayName = savedContact?.name ?: formatInternational(peer)

                    list.add("$displayName|$peer|$totalCalls|$formattedTime|$direction")

                } catch (e: Exception) {
                    Log.e("CallHistory", "Date parse failed: $lastRaw")
                }
            }
            // SAVE CACHE
            prefs.edit().putString("call_history_cache", list.joinToString("||")).apply()

            runOnUiThread {
                recyclerAdapter.updateList(
                    if (list.isEmpty()) listOf("No calls yet")
                    else list
                )
            }
        }
    }



    override fun onDestroy() {
        super.onDestroy()
        callTimeoutHandler?.removeCallbacksAndMessages(null)
    }

    private fun notifyBackendEndCallSafely() {

        try {
            val json = JSONObject().apply {
                val cleanId = CURRENT_USER_ID.replace("[^0-9]".toRegex(), "")

                val json = JSONObject().apply {
                    put("fromIdentity", cleanId)
                    put("toIdentity", PhoneUtils.normalizeIdentity(CallStateManager.caller ?: ""))
                }
            }

            httpPost("${NetworkConfig.BASE_URL}/end-call", json) { _, _, _ -> }

        } catch (e: Exception) {
            Log.e("END_CALL", "Failed to notify backend")
        }
    }
}