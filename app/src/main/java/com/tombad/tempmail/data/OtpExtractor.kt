package com.tombad.tempmail.data

object OtpExtractor {
    private val arabicDigits =
        mapOf(
            '٠' to '0',
            '١' to '1',
            '٢' to '2',
            '٣' to '3',
            '٤' to '4',
            '٥' to '5',
            '٦' to '6',
            '٧' to '7',
            '٨' to '8',
            '٩' to '9',
        )

    // Words that strongly mean "this number IS the code".
    private val strongKeywords =
        listOf("رمز", "كود", "otp", "passcode", "code", "verification")

    // Words that often appear near codes, but also in subjects and URLs
    // ("confirm" is in almost every activation link), so they only count
    // for numbers that are not years.
    private val weakKeywords = listOf("تحقق", "تأكيد", "confirm")

    // A code is only returned when the mail actually talks about a code.
    // A bare number with no code word nearby is NEVER a code: guessing
    // wrong is worse than showing nothing, and the number is still visible
    // in the message body itself.
    fun extractCode(vararg texts: String?): String? {
        val combined = texts.filterNotNull().joinToString("\n").ifBlank { return null }
        val normalized = combined.map { arabicDigits[it] ?: it }.joinToString("")
        val lower = normalized.lowercase()
        val candidates = Regex("(?<!\\d)\\d{4,8}(?!\\d)").findAll(normalized).toList()
        for (match in candidates) {
            if (nearby(lower, normalized, match, strongKeywords)) return match.value
        }
        for (match in candidates) {
            if (!isYearLike(match.value) &&
                nearby(lower, normalized, match, weakKeywords)
            ) {
                return match.value
            }
        }
        val spaced = Regex("(\\d{3})[ -](\\d{3})").find(normalized)
        if (spaced != null &&
            nearby(lower, normalized, spaced, strongKeywords + weakKeywords)
        ) {
            return spaced.groupValues[1] + spaced.groupValues[2]
        }
        return null
    }

    private fun nearby(
        lower: String,
        normalized: String,
        match: MatchResult,
        keywords: List<String>,
    ): Boolean {
        val start = maxOf(0, match.range.first - 40)
        val end = minOf(normalized.length, match.range.last + 40)
        val window = lower.substring(start, end)
        return keywords.any { window.contains(it) }
    }

    private fun isYearLike(value: String): Boolean {
        if (value.length != 4) return false
        val year = value.toIntOrNull() ?: return false
        return year in 1900..2099
    }
}
