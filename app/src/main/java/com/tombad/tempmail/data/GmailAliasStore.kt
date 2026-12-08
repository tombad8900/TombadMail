package com.tombad.tempmail.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class GmailAlias(
    val address: String,
    // "dots" or "plus"
    val kind: String,
    val tag: String?,
    val createdAt: String,
    // Epoch millis when this alias deletes itself from the app; null = never.
    val expiresAt: Long? = null,
)

fun GmailAlias.toMailbox(): Mailbox =
    Mailbox(
        id = "gmail:$address",
        address = address,
        password = "",
        token = "",
        createdAt = createdAt,
        kind = "gmail",
        expiresAt = expiresAt,
    )

class GmailAliasStore(context: Context) {
    private val prefs = context.getSharedPreferences("tempmail_gmail", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadAliases(): List<GmailAlias> {
        val json = prefs.getString(KEY_ALIASES, null) ?: return emptyList()
        val type = object : TypeToken<List<GmailAlias>>() {}.type
        return try {
            gson.fromJson<List<GmailAlias>>(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveAliases(aliases: List<GmailAlias>) {
        prefs.edit().putString(KEY_ALIASES, gson.toJson(aliases)).apply()
    }

    companion object {
        private const val KEY_ALIASES = "gmail_aliases"

        fun randomDotsVariant(
            baseLocal: String,
            existing: List<String>,
        ): String {
            val letters = baseLocal.replace(".", "")
            val gaps = (1 until letters.length).toList()
            repeat(20) {
                val dots = gaps.shuffled().take((1..2).random()).sorted()
                val local =
                    buildString {
                        var pos = 0
                        for (i in letters.indices) {
                            if (pos < dots.size && dots[pos] == i) {
                                append('.')
                                pos++
                            }
                            append(letters[i])
                        }
                    }
                val address = "$local@gmail.com"
                if (address !in existing) return address
            }
            val mid = letters.length / 2
            return letters.substring(0, mid) + "." + letters.substring(mid) + "@gmail.com"
        }

        fun plusAddress(
            baseLocal: String,
            tag: String,
        ): String {
            val clean = tag.trim().lowercase().filter { it.isLetterOrDigit() || it in "._-" }
            return "$baseLocal+$clean@gmail.com"
        }
    }
}
