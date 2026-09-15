package com.example.myapplication

import android.content.Context
import android.util.Log

object MissedCallManager {

    data class MissedCallInfo(
        val number: String,
        var name: String,
        var isVideo: Boolean,
        var count: Int,
        var lastTime: Long
    )

    private val missedCalls = linkedMapOf<String, MissedCallInfo>()

    private var lastNumber = ""
    private var lastTime = 0L

    fun onMissedCall(
        context: Context,
        callerNumber: String,
        isVideo: Boolean
    ) {
        Log.e(
            "MISSED_TEST",
            "onMissedCall() called\n" +
                    "state=${CallStateManager.state}\n" +
                    "number=$callerNumber\n" +
                    "video=$isVideo"
        )
        if (CallStateManager.state == CallStateManager.State.CONNECTED ||
            CallStateManager.state == CallStateManager.State.VIDEO_CONNECTED) {
            return
        }

        val now = System.currentTimeMillis()

        // Prevent duplicate notifications within 2 seconds
        if (callerNumber == lastNumber &&
            now - lastTime < 2000
        ) {
            return
        }

        lastNumber = callerNumber
        lastTime = now

        val callerName =
            PhoneUtils.getDisplayName(
                context,
                callerNumber
            )

        val item = missedCalls[callerNumber]

        if (item == null) {

            missedCalls[callerNumber] =
                MissedCallInfo(
                    number = callerNumber,
                    name = callerName,
                    isVideo = isVideo,
                    count = 1,
                    lastTime = now
                )

        } else {

            item.count++
            item.lastTime = now
            item.isVideo = isVideo

            if (item.name.isBlank()) {
                item.name = callerName
            }
        }

        MissedCallNotification.show(
            context = context,
            missedCalls = missedCalls.values.toList()
        )
    }

    fun clearNotifications(
        context: Context
    ) {

        val manager =
            context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as android.app.NotificationManager

        manager.cancel(7001)

    }

    fun clearMissedNumber(
        context: Context,
        number: String
    ) {

        missedCalls.remove(number)

        if (missedCalls.isEmpty()) {

            clearNotifications(context)

        } else {

            MissedCallNotification.show(
                context,
                missedCalls.values.toList()
            )

        }
    }

    fun clearAll(
        context: Context
    ) {

        missedCalls.clear()

        clearNotifications(context)

    }
}