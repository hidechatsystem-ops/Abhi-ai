package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "HolidayDataService"

data class OfficialHolidayRecord(
    val date: String,
    val localName: String,
    val name: String,
    val global: Boolean,
    val types: List<String>
)

data class CountryHolidayFetchResult(
    val countryName: String,
    val countryCode: String,
    val year: Int,
    val sourceUrl: String,
    val holidays: List<OfficialHolidayRecord>
)

/**
 * Fetches official public holiday records from the free Nager.Date Public Holiday API
 * whenever a query asks about festivals/holidays for a supported country & year.
 * Returns null cleanly when unsupported or unreachable so Google Search grounding handles it.
 */
class HolidayDataService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val festivalKeywords = listOf(
        "festival", "holiday", "holidays", "chhath", "diwali", "deepawali", "holi",
        "eid", "durga puja", "saraswati", "christmas", "thanksgiving", "lunar",
        "new year", "hanukkah", "pohela", "baisakhi", "pongal", "onam", "bihu",
        "त्योहार", "त्यौहार", "छुट्टी", "छठ", "दिवाली", "होली", "पर्व", "अवकाश",
        "पाबनि", "चौरचन", "सामा", "जुड़शीतल", "त्योहारों"
    )

    private val countryMap: Map<String, Pair<String, String>> = mapOf(
        "india" to ("IN" to "India"),
        "bharat" to ("IN" to "India"),
        "भारत" to ("IN" to "India"),
        "bihar" to ("IN" to "India (Bihar)"),
        "बिहार" to ("IN" to "India (Bihar)"),
        "mithilanchal" to ("IN" to "India (Mithilanchal, Bihar)"),
        "mithila" to ("IN" to "India (Mithilanchal, Bihar)"),
        "मिथिला" to ("IN" to "India (Mithilanchal, Bihar)"),
        "nepal" to ("NP" to "Nepal"),
        "नेपाल" to ("NP" to "Nepal"),
        "bangladesh" to ("BD" to "Bangladesh"),
        "बांग्लादेश" to ("BD" to "Bangladesh"),
        "united states" to ("US" to "United States"),
        "usa" to ("US" to "United States"),
        "america" to ("US" to "United States"),
        "अमेरिका" to ("US" to "United States"),
        "united kingdom" to ("GB" to "United Kingdom"),
        "britain" to ("GB" to "United Kingdom"),
        "england" to ("GB" to "United Kingdom"),
        "uk" to ("GB" to "United Kingdom"),
        "japan" to ("JP" to "Japan"),
        "जापान" to ("JP" to "Japan"),
        "china" to ("CN" to "China"),
        "चीन" to ("CN" to "China"),
        "france" to ("FR" to "France"),
        "फ्रांस" to ("FR" to "France"),
        "germany" to ("DE" to "Germany"),
        "जर्मनी" to ("DE" to "Germany"),
        "canada" to ("CA" to "Canada"),
        "australia" to ("AU" to "Australia"),
        "singapore" to ("SG" to "Singapore"),
        "uae" to ("AE" to "United Arab Emirates"),
        "sri lanka" to ("LK" to "Sri Lanka")
    )

    fun detectHolidayQuery(prompt: String, defaultYear: Int): Triple<String, String, Int>? {
        val lower = prompt.lowercase(Locale.ENGLISH)
        val hasFestivalSignal = festivalKeywords.any { it in lower }
        if (!hasFestivalSignal) return null

        val yearMatch = Regex("\\b(20\\d{2})\\b").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val year = yearMatch ?: defaultYear

        for ((keyword, codeAndName) in countryMap) {
            if (lower.contains(keyword)) {
                return Triple(codeAndName.first, codeAndName.second, year)
            }
        }
        return null
    }

    suspend fun fetchOfficialHolidaysIfRelevant(
        prompt: String,
        defaultYear: Int
    ): CountryHolidayFetchResult? = withContext(Dispatchers.IO) {
        val target = detectHolidayQuery(prompt, defaultYear) ?: return@withContext null
        val (countryCode, countryName, year) = target
        val apiUrl = "https://date.nager.at/api/v3/PublicHolidays/$year/$countryCode"
        val webSourceUrl = "https://date.nager.at/PublicHolidays/$countryCode/$year"

        try {
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "AbhiAI-Android/1.0")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.d(TAG, "Nager.Date returned HTTP ${response.code} for $countryCode/$year")
                    return@withContext null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null
                val array = JSONArray(body)
                if (array.length() == 0) return@withContext null

                val records = buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val typesJson = obj.optJSONArray("types")
                        val types = buildList {
                            if (typesJson != null) {
                                for (j in 0 until typesJson.length()) {
                                    typesJson.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                        add(
                            OfficialHolidayRecord(
                                date = obj.optString("date"),
                                localName = obj.optString("localName"),
                                name = obj.optString("name"),
                                global = obj.optBoolean("global", true),
                                types = types
                            )
                        )
                    }
                }
                if (records.isEmpty()) return@withContext null
                CountryHolidayFetchResult(
                    countryName = countryName,
                    countryCode = countryCode,
                    year = year,
                    sourceUrl = webSourceUrl,
                    holidays = records
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Holiday API lookup skipped: ${e.message}")
            null
        }
    }

    fun formatAsPromptContext(result: CountryHolidayFetchResult): String = buildString {
        appendLine("OFFICIAL PUBLIC HOLIDAY REFERENCE DATA (${result.countryName}, Year ${result.year}, Source: ${result.sourceUrl}):")
        result.holidays.take(25).forEach { h ->
            val scope = if (h.global) "Nationwide" else "Regional"
            val kind = h.types.joinToString(", ").ifBlank { "Public" }
            appendLine("- ${h.date}: ${h.name} (Local: ${h.localName}) [$scope | $kind]")
        }
        appendLine("Note: Regional religious & lunar-calendar observances not listed above should be verified via live Google Search and lunar dates marked as tentative if lunar-dependent.")
    }.trim()
}
