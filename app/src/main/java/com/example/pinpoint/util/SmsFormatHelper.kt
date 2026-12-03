package com.example.pinpoint.util

import com.example.pinpoint.data.model.DEFAULT_CITY

/** Matches the deployed Edge Function parser (supabase/functions/_shared/sms.mjs) exactly. */
object SmsFormatHelper {
    val categoryCodes: Map<String, String> = linkedMapOf(
        "Road Damage" to "ROAD",
        "Streetlight" to "LIGHT",
        "Flooding" to "FLOOD",
        "Garbage" to "GARBAGE",
        "Water Interruption" to "WATER",
        "Other" to "OTHER"
    )
    private val basic = "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà".toSet()
    private val extended = "^{}\\[~]|€".toSet()

    fun buildMessage(categoryCode: String, barangay: String, description: String): String {
        val code = categoryCode.trim().uppercase().ifBlank { "ROAD" }
        val area = barangay.trim().ifBlank { DEFAULT_CITY }
        val details = stripPinPrefix(description).replace(';', ',')
        return "PIN $code;$area;$details"
    }

    private val pinPrefix = Regex("""^\s*PIN\s+[A-Za-z]+\s*[;,]\s*[^;,]*[;,]\s*""", RegexOption.IGNORE_CASE)

    /** Someone who types or pastes a whole "PIN ROAD;Alangilan;text" message into the details box must not get the prefix twice. */
    fun stripPinPrefix(description: String): String = description.replaceFirst(pinPrefix, "").trim()

    /** Returns the GSM-7 septet count, or -1 if the text contains non-GSM characters. */
    fun gsm7Septets(text: String): Int {
        var total = 0
        for (c in text) {
            total += when {
                c in extended -> 2
                c in basic -> 1
                else -> return -1
            }
        }
        return total
    }
}
