package com.example.myapplication

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.primetalker.app.R

object MissedCallNotification {

    private const val CHANNEL_ID = "missed_call_channel"

    fun show(
        context: Context,
        missedCalls: List<MissedCallManager.MissedCallInfo>
    ){
        Log.e("MISSED_TEST", "Updating missed call notification")

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Missed Calls",
                NotificationManager.IMPORTANCE_DEFAULT
            )

            channel.description = "PrimeTalker missed calls"

            notificationManager.createNotificationChannel(channel)
        }

        val latest =
            missedCalls.maxByOrNull { it.lastTime }!!

        val openIntent = Intent(
            context,
            CallActivity::class.java
        ).apply {

            putExtra("openDialPad", true)
            putExtra("phoneNumber", latest.number)

        }

        val pendingIntent =
            PendingIntent.getActivity(
                context,
                7001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
            )

        val title: String
        val message: String

        val totalMissed =
            missedCalls.sumOf { it.count }

        if (totalMissed == 1) {

            title =
                if (latest.isVideo)
                    "Missed video call"
                else
                    "Missed voice call"

            message = latest.name

        } else {

            title = "$totalMissed Missed calls"

            message =
                if (missedCalls.size == 1) {
                    latest.name
                } else {
                    "${missedCalls.size} contacts"
                }

        }

        val expanded = StringBuilder()

        missedCalls.forEach {

            // Show contact name if available.
            // Otherwise show the phone number.
            if (it.name == it.number) {

                expanded.append(it.number)

            } else {

                expanded.append(it.name)

            }

            expanded.append("\n\n")
        }

        val notification =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.call_img)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(expanded.toString())
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

        notificationManager.notify(
            7001,
            notification
        )
    }
}