package com.tombad.tempmail.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tombad.tempmail.data.GmailAliasStore
import com.tombad.tempmail.data.MailboxStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (MailboxStore(context).loadMailboxes().isNotEmpty() ||
                GmailAliasStore(context).loadAliases().isNotEmpty()
            ) {
                try {
                    MailListenerService.start(context)
                } catch (e: Exception) {
                    // System may refuse a background start; the service starts on next app open.
                }
            }
        }
    }
}
