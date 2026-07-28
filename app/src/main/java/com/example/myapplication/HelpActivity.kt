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

            Toast.makeText(
                this,
                "FAQs coming soon",
                Toast.LENGTH_SHORT
            ).show()

        }

    }


}