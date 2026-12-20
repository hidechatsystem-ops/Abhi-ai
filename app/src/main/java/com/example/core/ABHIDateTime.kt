package com.example.core

import android.os.Build
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Live IANA timezone date & time provider for ABHI AI.
 * Always reads real system clock + IANA time zones; never guesses dates or times.
 */
object ABHIDateTime {

    private val locationToZoneAliases: Map<String, String> = mapOf(
        "india" to "Asia/Kolkata",
        "bharat" to "Asia/Kolkata",
        "bihar" to "Asia/Kolkata",
        "patna" to "Asia/Kolkata",
        "mithilanchal" to "Asia/Kolkata",
        "darbhanga" to "Asia/Kolkata",
        "madhubani" to "Asia/Kolkata",
        "delhi" to "Asia/Kolkata",
        "new delhi" to "Asia/Kolkata",
        "mumbai" to "Asia/Kolkata",
        "kolkata" to "Asia/Kolkata",
        "ist" to "Asia/Kolkata",
        "nepal" to "Asia/Kathmandu",
        "kathmandu" to "Asia/Kathmandu",
        "janakpur" to "Asia/Kathmandu",
        "bangladesh" to "Asia/Dhaka",
        "dhaka" to "Asia/Dhaka",
        "united states" to "America/New_York",
        "usa" to "America/New_York",
        "us" to "America/New_York",
        "new york" to "America/New_York",
        "washington" to "America/New_York",
        "california" to "America/Los_Angeles",
        "los angeles" to "America/Los_Angeles",
        "san francisco" to "America/Los_Angeles",
        "chicago" to "America/Chicago",
        "united kingdom" to "Europe/London",
        "uk" to "Europe/London",
        "london" to "Europe/London",
        "england" to "Europe/London",
        "japan" to "Asia/Tokyo",
        "tokyo" to "Asia/Tokyo",
        "china" to "Asia/Shanghai",
        "beijing" to "Asia/Shanghai",
        "shanghai" to "Asia/Shanghai",
        "france" to "Europe/Paris",
        "paris" to "Europe/Paris",
        "germany" to "Europe/Berlin",
        "berlin" to "Europe/Berlin",
        "dubai" to "Asia/Dubai",
        "uae" to "Asia/Dubai",
        "saudi arabia" to "Asia/Riyadh",
        "riyadh" to "Asia/Riyadh",
        "singapore" to "Asia/Singapore",
        "australia" to "Australia/Sydney",
        "sydney" to "Australia/Sydney",
        "canada" to "America/Toronto",
        "toronto" to "America/Toronto",
        "russia" to "Europe/Moscow",
        "moscow" to "Europe/Moscow",
        "pakistan" to "Asia/Karachi",
        "sri lanka" to "Asia/Colombo",
        "utc" to "UTC",
        "gmt" to "GMT"
    )

    fun getCurrentDateTime(
        zone: String = "Asia/Kolkata"
    ): String {
        val resolvedZone = resolveZoneId(zone)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val time = ZonedDateTime.now(ZoneId.of(resolvedZone))
            val date = time.format(
                DateTimeFormatter.ofPattern(
                    "EEEE, dd MMMM yyyy",
                    Locale.ENGLISH
                )
            )
            val clock = time.format(
                DateTimeFormatter.ofPattern(
                    "hh:mm:ss a",
                    Locale.ENGLISH
                )
            )
            """
                Date: $date
                Time: $clock
                Timezone: $resolvedZone
            """.trimIndent()
        } else {
            val tz = TimeZone.getTimeZone(resolvedZone)
            val now = Date()
            val dateFmt = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).apply {
                timeZone = tz
            }
            val clockFmt = SimpleDateFormat("hh:mm:ss a", Locale.ENGLISH).apply {
                timeZone = tz
            }
            """
                Date: ${dateFmt.format(now)}
                Time: ${clockFmt.format(now)}
                Timezone: ${tz.id}
            """.trimIndent()
        }
    }

    fun resolveZoneId(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "Asia/Kolkata"

        val alias = locationToZoneAliases[trimmed.lowercase(Locale.ENGLISH)]
        if (alias != null) return alias

        val available = TimeZone.getAvailableIDs()
        val exact = available.firstOrNull { it.equals(trimmed, ignoreCase = true) }
        if (exact != null) return exact

        val cityToken = trimmed.replace(' ', '_')
        val cityMatch = available.firstOrNull {
            it.endsWith("/$cityToken", ignoreCase = true)
        }
        return cityMatch ?: "Asia/Kolkata"
    }

    fun buildLiveTimeContextForPrompt(userPrompt: String): String {
        val lower = userPrompt.lowercase(Locale.ENGLISH)
        val deviceZone = TimeZone.getDefault().id
        val matchedZones = linkedSetOf("Asia/Kolkata", "UTC", deviceZone)

        locationToZoneAliases.forEach { (keyword, ianaZone) ->
            val regex = Regex("\\b${Regex.escape(keyword)}\\b")
            if (regex.containsMatchIn(lower)) {
                matchedZones.add(ianaZone)
            }
        }

        // Also match explicit IANA zone mentions like America/New_York or Europe/London
        Regex("\\b[A-Za-z]+/[A-Za-z_]+\\b").findAll(userPrompt).forEach { match ->
            val candidate = match.value
            if (TimeZone.getAvailableIDs().any { it.equals(candidate, ignoreCase = true) }) {
                matchedZones.add(resolveZoneId(candidate))
            }
        }

        val currentYear = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ZonedDateTime.now(ZoneId.of("Asia/Kolkata")).year
        } else {
            SimpleDateFormat("yyyy", Locale.ENGLISH).apply {
                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            }.format(Date()).toIntOrNull() ?: 2026
        }

        return buildString {
            appendLine("LIVE VERIFIED SYSTEM DATE & TIME (Use exact values below — NEVER guess date, day, year, or time):")
            appendLine("Current Year: $currentYear")
            appendLine("Device Local Zone: $deviceZone")
            matchedZones.take(6).forEach { zoneId ->
                val formatted = getCurrentDateTime(zoneId).replace("\n", " | ")
                appendLine("- $formatted")
            }
        }.trim()
    }
}
