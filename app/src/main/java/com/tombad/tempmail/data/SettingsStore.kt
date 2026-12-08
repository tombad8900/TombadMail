package com.tombad.tempmail.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("tempmail_settings", Context.MODE_PRIVATE)

    var expiryDays: Int
        get() = prefs.getInt(KEY_EXPIRY_DAYS, 0)
        set(value) = prefs.edit().putInt(KEY_EXPIRY_DAYS, value).apply()

    fun notifiedIds(mailboxId: String): Set<String> {
        return prefs.getStringSet(KEY_NOTIFIED_PREFIX + mailboxId, emptySet()) ?: emptySet()
    }

    fun setNotifiedIds(
        mailboxId: String,
        ids: Set<String>,
    ) {
        prefs.edit().putStringSet(KEY_NOTIFIED_PREFIX + mailboxId, ids).apply()
    }

    fun clearNotifiedIds(mailboxId: String) {
        prefs.edit().remove(KEY_NOTIFIED_PREFIX + mailboxId).apply()
    }

    // Last Gmail background check, epoch seconds. 0 = never checked.
    var lastGmailCheck: Long
        get() = prefs.getLong(KEY_LAST_GMAIL_CHECK, 0)
        set(value) = prefs.edit().putLong(KEY_LAST_GMAIL_CHECK, value).apply()

    // Gmail messages are read-only in the app, so "seen" is tracked locally.
    fun seenGmailIds(mailboxId: String): Set<String> {
        return prefs.getStringSet(KEY_SEEN_GMAIL_PREFIX + mailboxId, emptySet()) ?: emptySet()
    }

    fun setSeenGmailIds(
        mailboxId: String,
        ids: Set<String>,
    ) {
        prefs.edit().putStringSet(KEY_SEEN_GMAIL_PREFIX + mailboxId, ids).apply()
    }

    companion object {
        private const val KEY_EXPIRY_DAYS = "expiry_days"
        private const val KEY_NOTIFIED_PREFIX = "notified_ids_"
        private const val KEY_LAST_GMAIL_CHECK = "last_gmail_check"
        private const val KEY_SEEN_GMAIL_PREFIX = "seen_gmail_ids_"
    }
}
