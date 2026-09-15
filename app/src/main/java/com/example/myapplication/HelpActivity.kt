package com.example.myapplication

import com.primetalker.app.R
import android.os.Bundle
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.TextView
import android.widget.Toast

class HelpActivity : AppCompatActivity() {

    private val SUPPORT_EMAIL = "primecontact@primetalker.com"


    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(com.primetalker.app.R.layout.activity_help)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener {

            finish()

        }

        findViewById<TextView>(R.id.rowContact).setOnClickListener {

            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {

                data = Uri.parse("mailto:")

                putExtra(
                    Intent.EXTRA_EMAIL,
                    arrayOf(SUPPORT_EMAIL)
                )

                putExtra(
                    Intent.EXTRA_SUBJECT,
                    "PrimeTalker Support"
                )

                putExtra(
                    Intent.EXTRA_TEXT,
                    """
Hello PrimeTalker Team,

Phone:

Device: ${Build.MANUFACTURER} ${Build.MODEL}

Android: ${Build.VERSION.RELEASE}

Please describe your issue below:



            """.trimIndent()
                )
            }

            startActivity(Intent.createChooser(emailIntent, "Contact Support"))
        }


        findViewById<TextView>(R.id.rowBug).setOnClickListener {

            val intent = Intent(Intent.ACTION_SENDTO).apply {

                data = Uri.parse("mailto:")

                putExtra(
                    Intent.EXTRA_EMAIL,
                    arrayOf(SUPPORT_EMAIL)
                )

                putExtra(
                    Intent.EXTRA_SUBJECT,
                    "PrimeTalker Bug Report"
                )

                putExtra(
                    Intent.EXTRA_TEXT,
                    """
Phone:

Device: ${Build.MANUFACTURER} ${Build.MODEL}

Android: ${Build.VERSION.RELEASE}

App Version: 1.0.0

Bug Description:


Steps to Reproduce:


Expected Result:


Actual Result:


            """.trimIndent()
                )
            }

            startActivity(Intent.createChooser(intent, "Report Bug"))
        }


        findViewById<TextView>(R.id.rowFeature).setOnClickListener {

            val intent = Intent(Intent.ACTION_SENDTO).apply {

                data = Uri.parse("mailto:")

                putExtra(
                    Intent.EXTRA_EMAIL,
                    arrayOf(SUPPORT_EMAIL)
                )

                putExtra(
                    Intent.EXTRA_SUBJECT,
                    "PrimeTalker Feature Request"
                )

                putExtra(
                    Intent.EXTRA_TEXT,
                    """
Hello PrimeTalker Team,

I would like to suggest the following feature:



Thank you!
            """.trimIndent()
                )
            }

            startActivity(Intent.createChooser(intent, "Suggest Feature"))
        }

        findViewById<TextView>(R.id.rowFaq).setOnClickListener {

            val faqText = """
1. What is PrimeTalker?

PrimeTalker is a communication app for text messaging, voice calls, and video calls. It provides real-time translation for text messages and voice calls, helping you communicate with people who speak a different language without switching between apps.


2. I didn't receive my OTP. What should I do?

Check that you selected the correct country code and entered correct mobile number.Confirm you have signal, then wait 30 seconds and tap Resend. If it still doesn't arrive, your carrier may be filtering the message.


3. Can I change my preferred language later?

Yes — Settings → Live Call Language lets you change your preferred language. This language is used for translated voice calls.


4. Can I change the voice used for translated speech?

Yes — Settings → Voice Type lets you choose a female or male voice for translated speech during voice calls.


5. Why does it need Microphone and Camera access?

Microphone access is required for voice calls and voice translation. Camera access is required for video calls. These permissions are used for their respective communication features.


6. How do I contact support?

Email us at primecontact@primetalker.com or use Settings → Help & Support inside the app.


7. How does live translation work?

PrimeTalker provides real-time translation for text messages and voice calls. In chats, messages can be translated into your preferred language. During voice calls, spoken conversation is translated in real time so both participants can communicate more comfortably in different languages. Video calls currently work as normal video calls without live translation.


8. Why does PrimeTalker need Contacts permission?

Contacts permission is used to show you which of your contacts are on PrimeTalker and to let you select a number from the dialer. You can decline this permission and still use the app by entering numbers manually.


9. Call quality is poor or the call keeps dropping.

Video calls and translated voice calls need a stable internet connection. Try switching between Wi-Fi and mobile data, move closer to your router, and close other apps using bandwidth. On a weak connection, turning video off can improve audio quality.


10. I'm not receiving message or call notifications.

Check that notifications are enabled for PrimeTalker in your phone's settings and that battery optimisation isn't restricting the app in the background. On some devices, you may need to allow unrestricted background activity for calls and message notifications to work reliably.
""".trimIndent()

            // Create styled FAQ text
            val styledText = android.text.SpannableString(faqText)

            val questionPattern = Regex(
                """(?m)^\d+\.\s.*$"""
            )

            questionPattern.findAll(faqText).forEach { match ->

                styledText.setSpan(
                    android.text.style.StyleSpan(
                        android.graphics.Typeface.BOLD
                    ),
                    match.range.first,
                    match.range.last + 1,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )

                styledText.setSpan(
                    android.text.style.RelativeSizeSpan(1.03f),
                    match.range.first,
                    match.range.last + 1,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }

            val textView = TextView(this).apply {

                text = styledText

                textSize = 15f

                setTextColor(
                    android.graphics.Color.rgb(17, 24, 39)
                )

                setPadding(
                    24,
                    20,
                    24,
                    20
                )

                setLineSpacing(
                    4f,
                    1f
                )

                setTextIsSelectable(true)
            }

            val scrollView = android.widget.ScrollView(this).apply {

                addView(textView)

                isFillViewport = true
            }

            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Frequently Asked Questions")
                .setView(scrollView)
                .setPositiveButton("Close", null)
                .show()
        }

    }


}