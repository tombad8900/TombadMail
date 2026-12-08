package com.tombad.tempmail.data

import android.content.Context

// Deletes mailboxes whose self-destruct time arrived, plus mail.tm mailboxes
// older than the user-set auto-delete duration. Runs from the ViewModel
// (app open / refresh) and from the listener service (every 2-minute round),
// so an expired mailbox disappears even if the app was closed — as soon as
// either one runs. Returns true if any mailbox or alias remains.
object MailboxExpiry {
    suspend fun deleteExpired(context: Context): Boolean {
        val store = MailboxStore(context)
        val gmailStore = GmailAliasStore(context)
        val settings = SettingsStore(context)
        val repo = MailTmRepository()
        val now = System.currentTimeMillis()
        val days = settings.expiryDays
        var mailboxes = store.loadMailboxes()
        var aliases = gmailStore.loadAliases()
        val expiredMailTm =
            mailboxes.filter { mailbox ->
                (mailbox.expiresAt != null && mailbox.expiresAt <= now) ||
                    (days != 0 && repo.isExpired(mailbox, days))
            }
        for (mailbox in expiredMailTm) {
            try {
                repo.deleteMailbox(mailbox)
            } catch (e: Exception) {
                // Server delete failed, still remove it locally.
            }
            settings.clearNotifiedIds(mailbox.id)
        }
        val expiredGmail =
            aliases.filter { alias -> alias.expiresAt != null && alias.expiresAt <= now }
        for (alias in expiredGmail) {
            val mailbox = alias.toMailbox()
            settings.clearNotifiedIds(mailbox.id)
            settings.setSeenGmailIds(mailbox.id, emptySet())
        }
        if (expiredMailTm.isNotEmpty() || expiredGmail.isNotEmpty()) {
            mailboxes = mailboxes - expiredMailTm.toSet()
            aliases = aliases - expiredGmail.toSet()
            store.saveMailboxes(mailboxes)
            gmailStore.saveAliases(aliases)
            val remainingIds =
                mailboxes.map { it.id } + aliases.map { it.toMailbox().id }
            if (store.activeId() !in remainingIds) {
                store.setActiveId(remainingIds.firstOrNull())
            }
        }
        return mailboxes.isNotEmpty() || aliases.isNotEmpty()
    }
}
