package com.example.myapplication
import com.primetalker.app.R
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.db.DbProvider
import kotlinx.coroutines.launch
import android.widget.ImageButton
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import com.example.myapplication.db.ChatListItem
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import android.view.ViewGroup
import androidx.core.view.WindowCompat
import org.json.JSONArray
import org.json.JSONObject
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.view.View
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog


class ChatListActivity : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: ChatListAdapter
    private lateinit var myIdentity: String

    // Dock
    private lateinit var dockChats: LinearLayout
    private lateinit var dockTranslate: LinearLayout
    private lateinit var dockCalls: LinearLayout
    private lateinit var dockSettings: LinearLayout
    private var fullChatList: List<ChatListItem> = listOf()
    private var fullContactList: List<String> = listOf()

    private var emptyToastShown = false
    private val httpClient = okhttp3.OkHttpClient()

    private fun deleteConversationFromServer(peer: String) {

        val json = JSONObject().apply {
            put("me", myIdentity)
            put("peer", PhoneUtils.normalizeIdentity(peer))
        }

        val body =
            json.toString()
                .toRequestBody("application/json".toMediaType())

        val request =
            okhttp3.Request.Builder()
                .url("${NetworkConfig.BASE_URL}/chat/deleteConversation")
                .post(body)
                .build()

        httpClient.newCall(request).enqueue(
            object : okhttp3.Callback {

                override fun onFailure(
                    call: okhttp3.Call,
                    e: java.io.IOException
                ) {
                    runOnUiThread {
                        Toast.makeText(
                            this@ChatListActivity,
                            "Failed to delete chat from server",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                override fun onResponse(
                    call: okhttp3.Call,
                    response: okhttp3.Response
                ) {
                    response.use {

                        if (!it.isSuccessful) {
                            runOnUiThread {
                                Toast.makeText(
                                    this@ChatListActivity,
                                    "Failed to delete chat from server",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            }
        )
    }
    private val refreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadChats()
        }
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_chat_list)

        recycler = findViewById(R.id.chatListRecycler)

        recycler.layoutManager = LinearLayoutManager(this)

        recycler.setHasFixedSize(true)
        recycler.setItemViewCacheSize(20)

        // -------- Dock --------
        dockChats = findViewById(R.id.dock_chats_layout)
        dockTranslate = findViewById(R.id.dock_translate_layout)
        dockCalls = findViewById(R.id.dock_calls_layout)
        dockSettings = findViewById(R.id.dock_settings_layout)

        setupDock()
        setupSearchKeyboardDock()

        findViewById<ImageButton>(R.id.btnNewChat).setOnClickListener {

            if (
                ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.READ_CONTACTS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {

                showNewChatDialog()

            } else {

                requestPermissions(
                    arrayOf(android.Manifest.permission.READ_CONTACTS),
                    5001
                )
            }
        }





        adapter = ChatListAdapter(
            onClick = { peer ->

                val isExistingChat = fullChatList.any {
                    it.peerIdentity == peer
                }

                if (isExistingChat) {
                    // open existing chat
                    val i = Intent(this, ChatActivity::class.java)
                    i.putExtra("peer_identity", PhoneUtils.normalizeIdentity(peer))
                    startActivity(i)
                } else {
                    // new contact → check like callactivity
                    checkUserRegisteredForChat(peer)
                }
            },
            onLongPress = { peer ->

                val isExistingChat = fullChatList.any {
                    PhoneUtils.normalizeIdentity(it.peerIdentity) ==
                            PhoneUtils.normalizeIdentity(peer)
                }

                if (isExistingChat) {
                    confirmDeleteChat(peer)
                }
            }
        )


        recycler.adapter = adapter

        (recycler.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)
            ?.supportsChangeAnimations = false
        val etSearch = findViewById<EditText>(R.id.etSearch)

        etSearch.addTextChangedListener { text ->

            val query = text.toString().trim()

            if (query.isEmpty()) {
                adapter.submitList(fullChatList)
                return@addTextChangedListener
            }

            val queryLower = query.lowercase()
            val queryDigits = digitsOnly(query)

            // ✅ STEP 1: FILTER CHATS
            val chatResults = fullChatList.filter { item ->

                val name = PhoneUtils.getDisplayName(this, item.peerIdentity)

                val nameMatch = name.contains(query, ignoreCase = true)

                val numberMatch =
                    queryDigits.isNotEmpty() &&
                            digitsOnly(item.peerIdentity).contains(queryDigits)

                nameMatch || numberMatch
            }

            // ✅ STEP 2: FILTER CONTACTS (same logic as CallActivity)
            val contactResults = fullContactList.filter { contact ->

                val parts = contact.split("|")
                val name = parts.getOrNull(0) ?: ""
                val number = parts.getOrNull(1) ?: ""

                val nameMatch = name.contains(query, ignoreCase = true)

                val numberMatch =
                    queryDigits.isNotEmpty() &&
                            digitsOnly(number).contains(queryDigits)

                nameMatch || numberMatch
            }

            // ✅ STEP 3: CONVERT CONTACTS → CHAT ITEMS
            val existingNumbers = fullChatList.map { it.peerIdentity }.toSet()

            val newContacts = contactResults
                .map {
                    val parts = it.split("|")

                    ChatListItem(
                        peerIdentity = parts[1],
                        lastMessage = "Start new chat",
                        unreadCount = 0,
                        lastTime = 0L
                    )
                }
                .filter { !existingNumbers.contains(it.peerIdentity) }

            // ✅ STEP 4: FINAL LIST (clean like WhatsApp)
            val finalList = chatResults + newContacts

            adapter.submitList(finalList)
        }


        myIdentity = PhoneUtils.normalizeIdentity(
            getSharedPreferences("app_prefs", MODE_PRIVATE)
                .getString("identity", "")!!
        )

        loadChats()
        if (
            ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.READ_CONTACTS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {

            fullContactList = loadContacts()

        } else {

            fullContactList = emptyList()
        }
    }


    private fun digitsOnly(input: String): String {
        return input.replace("[^0-9]".toRegex(), "")
    }

    // ================= Dock =================

    private fun setupDock() {
        highlightCurrentPage(dockChats)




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

    private fun setupSearchKeyboardDock() {

        val bottomDock = findViewById<View>(R.id.bottomDock)
        val etSearch = findViewById<EditText>(R.id.etSearch)

        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->

            val keyboardVisible =
                insets.isVisible(WindowInsetsCompat.Type.ime())

            if (keyboardVisible && etSearch.hasFocus()) {
                // Search keyboard is open → completely hide bottom dock
                bottomDock.visibility = View.GONE

            } else if (!keyboardVisible) {
                // Keyboard closed → restore bottom dock
                bottomDock.visibility = View.VISIBLE
            }

            insets
        }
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

        if (requestCode == 5001) {

            if (
                grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {

                showNewChatDialog()

            } else {

                if (
                    !shouldShowRequestPermissionRationale(
                        android.Manifest.permission.READ_CONTACTS
                    )
                ) {

                    AlertDialog.Builder(this)
                        .setTitle("Contacts Permission Required")
                        .setMessage(
                            "Please enable Contacts permission in Settings to start a new chat."
                        )
                        .setPositiveButton("Open Settings") { _, _ ->

                            val intent = Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                            )

                            intent.data = android.net.Uri.fromParts(
                                "package",
                                packageName,
                                null
                            )

                            startActivity(intent)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()

                } else {

                    Toast.makeText(
                        this,
                        "Contacts permission is required to start a new chat",
                        Toast.LENGTH_LONG
                    ).show()
                }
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
                    img.setColorFilter(0xFFFFA500.toInt())
                    text.setTextColor(0xFFFFA500.toInt())
                } else {
                    img.setColorFilter(0xFFFFFFFF.toInt())
                    text.setTextColor(0xFFFFFFFF.toInt())
                }
            } catch (_: Exception) { }
        }
    }



    private fun loadContacts(): List<String> {

        val list = mutableListOf<String>()

        // Permission denied → return empty list
        if (
            ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.READ_CONTACTS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return list
        }

        try {

            val cursor = contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )

            cursor?.use {

                while (it.moveToNext()) {

                    val name = it.getString(0)
                    val number = PhoneUtils.normalizeIdentity(
                        it.getString(1)
                    )

                    list.add("$name|$number|contact")
                }
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }

        return list
    }





    private fun showNewChatDialog() {
        var selectedNumber: String? = null
        val dialogView = layoutInflater.inflate(R.layout.dialog_new_chat, null)

        val etSearch = dialogView.findViewById<EditText>(R.id.etSearch)
        val recycler = dialogView.findViewById<RecyclerView>(R.id.recyclerContacts)

        recycler.layoutManager = LinearLayoutManager(this)

        val contactList = loadContacts()

        val adapter = ContactsAdapter(
            contactList,
            onAudioClick = { },
            onVideoClick = { },
            onDeleteClick = {},
            onItemClick = { number ->



                // 🔥 DIRECT CHECK WHEN CLICKED
                selectedNumber = PhoneUtils.normalizeIdentity(number)

                if (
                    RegisteredUserCache.isRegistered(
                        this@ChatListActivity,
                        selectedNumber!!
                    )
                ) {

                    checkUserRegisteredForChat(selectedNumber!!)

                }
            },
            showCallIcons = false
        )

        recycler.adapter = adapter

        // search filtering
        etSearch.addTextChangedListener { text ->

            val query = text.toString().lowercase()

            val filtered = contactList.filter { item ->
                item.lowercase().contains(query)
            }

            adapter.updateList(filtered)
        }
        val btnStart = dialogView.findViewById<TextView>(R.id.btnStart)
        val btnCancel = dialogView.findViewById<TextView>(R.id.btnCancel)

        val dialog = BottomSheetDialog(this)

        dialog.setContentView(dialogView)

        dialog.setOnShowListener {

            val bottomSheet = dialog.findViewById<View>(
                com.google.android.material.R.id.design_bottom_sheet
            )

            bottomSheet?.let {

                val behavior = BottomSheetBehavior.from(it)

                behavior.isDraggable = true
                behavior.isHideable = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }

        dialog.show()
        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnStart.setOnClickListener {

            val input = etSearch.text.toString().trim()

            if (input.isEmpty() && selectedNumber == null) {
                Toast.makeText(this, "Enter name or number", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (selectedNumber != null) {
                checkUserRegisteredForChat(selectedNumber!!)
                dialog.dismiss()
                return@setOnClickListener
            }

            val queryLower = input.lowercase()
            val queryDigits = digitsOnly(input)

            val matched = contactList.firstOrNull { item ->
                val parts = item.split("|")
                val name = parts.getOrNull(0)?.lowercase() ?: ""
                val number = parts.getOrNull(1) ?: ""

                name.contains(queryLower) ||
                        (queryDigits.isNotEmpty() && digitsOnly(number).contains(queryDigits))
            }

            if (matched != null) {
                val number = matched.split("|")[1]
                checkUserRegisteredForChat(
                    PhoneUtils.normalizeIdentity(number)
                )
                dialog.dismiss()
            } else {
                Toast.makeText(this, "Contact not found", Toast.LENGTH_SHORT).show()
            }
        }

    }



    override fun onResume() {
        super.onResume()
        if (
            ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.READ_CONTACTS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            fullContactList = loadContacts()

        }
        lifecycleScope.launch {

            loadChats()

        }
    }

    private fun loadChats() {
        lifecycleScope.launch {
            val chats = DbProvider.db.chatDao().getChatList(myIdentity)
            fullChatList = chats
            val cleanList = chats.map {

                val cleanText = try {

                    val text = it.lastMessage.trim()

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

                it.copy(lastMessage = cleanText)
            }

            adapter.submitList(cleanList)

            if (chats.isEmpty()) {

                if (!emptyToastShown) {

                    emptyToastShown = true

                    Toast.makeText(
                        this@ChatListActivity,
                        "No chats yet. Tap + to start one",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } else {

                emptyToastShown = false
            }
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

    private fun confirmDeleteChat(peer: String) {
        AlertDialog.Builder(this)
            .setTitle("Delete chat?")
            .setMessage(
                "This will delete all messages with ${
                    PhoneUtils.getDisplayName(this, peer)
                }"
            )
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    DbProvider.db.chatDao().deleteChat(myIdentity, peer)
                    loadChats()
                }

                deleteConversationFromServer(peer)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }



    private fun checkUserRegisteredForChat(number: String) {

        val normalized = PhoneUtils.normalizeIdentity(number)

        val json = JSONObject().apply {
            put("numbers", JSONArray().apply {
                put(normalized)
            })
        }

        val body = json.toString()
            .toRequestBody("application/json".toMediaType())

        val request = okhttp3.Request.Builder()
            .url("${NetworkConfig.BASE_URL}/registered-users")
            .post(body)
            .build()

        httpClient.newCall(request).enqueue(object : okhttp3.Callback {

            override fun onFailure(
                call: okhttp3.Call,
                e: java.io.IOException
            ) {
                runOnUiThread {
                    Toast.makeText(
                        this@ChatListActivity,
                        "Network error",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onResponse(
                call: okhttp3.Call,
                response: okhttp3.Response
            ) {

                val responseBody = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    runOnUiThread {
                        Toast.makeText(
                            this@ChatListActivity,
                            "Failed to check contact",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    return
                }

                try {

                    val jsonResponse = JSONObject(responseBody)
                    val registeredArray =
                        jsonResponse.optJSONArray("registered")

                    var isRegistered = false

                    if (registeredArray != null) {
                        for (i in 0 until registeredArray.length()) {

                            val registeredNumber =
                                PhoneUtils.normalizeIdentity(
                                    registeredArray.getString(i)
                                )

                            if (registeredNumber == normalized) {
                                isRegistered = true
                                break
                            }
                        }
                    }

                    runOnUiThread {

                        if (isRegistered) {

                            // ONLY OPEN CHAT
                            val intent =
                                Intent(
                                    this@ChatListActivity,
                                    ChatActivity::class.java
                                )

                            intent.putExtra(
                                "peer_identity",
                                normalized
                            )

                            startActivity(intent)

                        } else {

                            // User is not registered
                            InviteUtils.invite(
                                this@ChatListActivity,
                                number
                            )
                        }
                    }

                } catch (e: Exception) {

                    runOnUiThread {
                        Toast.makeText(
                            this@ChatListActivity,
                            "Invalid server response",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        })
    }

    override fun onStart() {
        super.onStart()

        val filter = IntentFilter(ChatActions.ACTION_REFRESH_CHATLIST)

        ContextCompat.registerReceiver(
            this,
            refreshReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleScope.launch {
            ChatHistorySync.sync(this@ChatListActivity, myIdentity)
        }
    }





    override fun onStop() {
        super.onStop()
        try {

            unregisterReceiver(refreshReceiver)

        } catch (_: IllegalArgumentException) {
        }
    }



}
