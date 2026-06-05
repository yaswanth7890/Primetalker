package com.example.myapplication

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class CallBroadcastReceiver : BroadcastReceiver() {
    //Launch incoming call UI
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null || context == null) return


        // ✅ Only block if truly busy (active call)
        if (CallStateManager.state == CallStateManager.State.CONNECTED ||
            CallStateManager.state == CallStateManager.State.OUTGOING ||
            CallStateManager.state == CallStateManager.State.VIDEO_CONNECTED) {

            Log.e("CALL_BLOCK", "❌ Busy → ignoring invite")
            return
        }
        val callerNumber = intent.getStringExtra("caller_number") ?: "Unknown"
        val callType = intent.getStringExtra("call_type") ?: "Audio"

        Log.d("CallBroadcastReceiver", "Incoming call from: $callerNumber")

        val incomingIntent = Intent(context, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("caller_number", callerNumber)
            putExtra("call_type", callType)
        }
        context.startActivity(incomingIntent)
    }
}
