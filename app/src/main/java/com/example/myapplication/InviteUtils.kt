package com.example.myapplication

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.view.View
import com.primetalker.app.R

object InviteUtils {

    private val inviteMessage = """
👋 Hi!

Let's chat and talk in our own languages with PrimeTalker.

🌍 Real-time voice call translation
💬 Instant multilingual chat translation
📞 Crystal-clear audio & video calls

Download PrimeTalker:
https://play.google.com/store/apps/details?id=com.primetalker.app

Looking forward to connecting with you! 😊
    """.trimIndent()


    fun invite(
        context: Context,
        phoneNumber: String
    ) {

        val items = arrayOf(

            "🟢 WhatsApp",
            "🔵 Telegram",
            "💬  SMS",
            "📧  Email",
            "...  More Apps"

        )

        val dialog =
            com.google.android.material.bottomsheet.BottomSheetDialog(context)

        val view = android.view.LayoutInflater
            .from(context)
            .inflate(
                R.layout.dialog_invite,
                null
            )


        view.findViewById<View>(R.id.whatsapp).setOnClickListener {
            openWhatsapp(context, phoneNumber)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.telegram).setOnClickListener {
            openTelegram(context)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.sms).setOnClickListener {
            openSms(context, phoneNumber)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.email).setOnClickListener {
            openEmail(context)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.more).setOnClickListener {
            openShareSheet(context)
            dialog.dismiss()
        }


        dialog.setContentView(view)
        dialog.window?.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                android.graphics.Color.TRANSPARENT
            )
        )

        dialog.show()

    }

    private fun openWhatsapp(
        context: Context,
        phone: String
    ){

        try{

            val intent = Intent(Intent.ACTION_VIEW)

            intent.data = Uri.parse(
                "https://wa.me/$phone?text=" +
                        Uri.encode(inviteMessage)
            )

            intent.setPackage("com.whatsapp")

            context.startActivity(intent)

        }catch(e:Exception){

            Toast.makeText(
                context,
                "WhatsApp not installed",
                Toast.LENGTH_SHORT
            ).show()

        }

    }

    private fun openTelegram(
        context: Context
    ){

        try{

            val intent = Intent(Intent.ACTION_SEND)

            intent.type="text/plain"

            intent.setPackage("org.telegram.messenger")

            intent.putExtra(
                Intent.EXTRA_TEXT,
                inviteMessage
            )

            context.startActivity(intent)

        }catch(e:Exception){

            Toast.makeText(
                context,
                "Telegram not installed",
                Toast.LENGTH_SHORT
            ).show()

        }

    }

    private fun openSms(
        context: Context,
        phone:String
    ){

        val intent=Intent(Intent.ACTION_SENDTO)

        intent.data=Uri.parse("smsto:$phone")

        intent.putExtra(
            "sms_body",
            inviteMessage
        )

        context.startActivity(intent)

    }

    private fun openEmail(
        context: Context
    ){

        val intent=Intent(Intent.ACTION_SENDTO)

        intent.data=Uri.parse("mailto:")

        intent.putExtra(
            Intent.EXTRA_SUBJECT,
            "Try PrimeTalker"
        )

        intent.putExtra(
            Intent.EXTRA_TEXT,
            inviteMessage
        )

        context.startActivity(intent)

    }

    private fun openShareSheet(
        context: Context
    ){

        val intent=Intent(Intent.ACTION_SEND)

        intent.type="text/plain"

        intent.putExtra(
            Intent.EXTRA_TEXT,
            inviteMessage
        )

        context.startActivity(

            Intent.createChooser(
                intent,
                "Invite using"
            )

        )

    }

}