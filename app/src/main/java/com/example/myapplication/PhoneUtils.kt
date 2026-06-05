package com.example.myapplication

import android.content.Context
import android.provider.ContactsContract
import com.google.i18n.phonenumbers.PhoneNumberUtil
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

object PhoneUtils {

    private fun digitsOnly(num: String): String {
        return num.replace("[^0-9]".toRegex(), "")
    }

    fun normalizeIdentity(number: String): String {

        val digits = digitsOnly(number)

        // If number already has country code (11-15 digits)
        if (digits.length > 10) return digits

        // If local 10 digit number → assume India
        if (digits.length == 10) return "91$digits"

        return digits
    }

    fun sanitizePhoneNumber(raw: String?): String {

        if (raw.isNullOrBlank()) return ""

        val digits = raw
            .replace("client:", "")
            .replace("[^0-9]".toRegex(), "")

        // 🔥 NEW FIX FOR OLD OPPO DUPLICATE IDs
        if (digits.length >= 20) {

            val first10 = digits.takeLast(10)

            return "+91$first10"
        }

        return when {

            // already with country code
            digits.length == 12 &&
                    digits.startsWith("91") -> {
                "+$digits"
            }

            // local indian number
            digits.length == 10 -> {
                "+91$digits"
            }

            else -> {
                "+$digits"
            }
        }
    }

    fun formatInternational(number: String): String {
        return try {
            val util = PhoneNumberUtil.getInstance()
            val parsed = util.parse(number, null)
            util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL)
        } catch (e: Exception) {
            number
        }
    }

    fun getContactName(context: Context, number: String): String? {

        // ✅ Permission denied → don't crash
        if (
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val digits = digitsOnly(number)

        return try {

            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )

            cursor?.use {

                while (it.moveToNext()) {

                    val name = it.getString(0)
                    val contactNumber = digitsOnly(it.getString(1))

                    if (
                        contactNumber.endsWith(digits) ||
                        digits.endsWith(contactNumber)
                    ) {
                        return name
                    }
                }
            }

            null

        } catch (e: Exception) {

            e.printStackTrace()
            null
        }
    }

    fun getDisplayName(context: Context, number: String): String {

        val contactName = getContactName(context, number)

        return if (contactName != null) {
            contactName
        } else {
            formatInternational(number)
        }
    }

}