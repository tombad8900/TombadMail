package com.tombad.tempmail.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class Mailbox(
    val id: String,
    val address: String,
    val password: String,
    val token: String,
    val createdAt: String? = null,
    // null = mail.tm mailbox, "gmail" = trusted Gmail alias.
    val kind: String? = null,
    // Epoch millis when this mailbox deletes itself; null = never.
    val expiresAt: Long? = null,
)

val Mailbox.isGmail: Boolean
    get() = kind == "gmail"

class MailboxStore(context: Context) {
    private val prefs =
        EncryptedSharedPreferences.create(
            context,
            "tempmail_secure",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    private val gson = Gson()

    fun loadMailboxes(): List<Mailbox> {
        val json = prefs.getString(KEY_MAILBOXES, null) ?: return emptyList()
        val type = object : TypeToken<List<Mailbox>>() {}.type
        return try {
            gson.fromJson<List<Mailbox>>(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveMailboxes(mailboxes: List<Mailbox>) {
        prefs.edit().putString(KEY_MAILBOXES, gson.toJson(mailboxes)).apply()
    }

    fun activeId(): String? = prefs.getString(KEY_ACTIVE_ID, null)

    fun setActiveId(id: String?) {
        prefs.edit().putString(KEY_ACTIVE_ID, id).apply()
    }

    companion object {
        private const val KEY_MAILBOXES = "mailboxes"
        private const val KEY_ACTIVE_ID = "active_mailbox_id"
    }
}
