package com.tombad.tempmail.work

import android.app.ActivityManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import com.tombad.tempmail.data.GmailAliasStore
import com.tombad.tempmail.data.GmailAuth
import com.tombad.tempmail.data.GmailRepository
import com.tombad.tempmail.data.MailTmRepository
import com.tombad.tempmail.data.Mailbox
import com.tombad.tempmail.data.MailboxExpiry
import com.tombad.tempmail.data.MailboxStore
import com.tombad.tempmail.data.SettingsStore
import com.tombad.tempmail.data.toMailbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import retrofit2.HttpException

class MailListenerService : Service() {
    private val repo = MailTmRepository()
    private val gmailRepo = GmailRepository(this)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private val sources = mutableListOf<EventSource>()
    private val handler = Handler(Looper.getMainLooper())
    private var reconnectPending = false

    private val gmailCheckRunnable: Runnable =
        Runnable {
            scope.launch {
                checkGmailNew()
                if (!MailboxExpiry.deleteExpired(this@MailListenerService)) {
                    stopSelf()
                }
            }
            handler.postDelayed(gmailCheckRunnable, GMAIL_CHECK_INTERVAL_MS)
        }

    // True while the user is looking at the app: no notification needed then,
    // the inbox is right in front of them. The mail is still recorded as
    // notified, so it never notifies later for mail already seen.
    private fun isAppInForeground(): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val processes = manager.runningAppProcesses ?: return false
        return processes.any {
            it.processName == packageName &&
                it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            startForeground(
                NotificationHelper.LISTENER_NOTIFICATION_ID,
                NotificationHelper.buildListenerNotification(this),
            )
        } catch (e: Exception) {
            stopSelf()
            return
        }
        startListening()
        startGmailCheck()
        scope.launch { checkGmailNew() }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        startListening()
        startGmailCheck()
        scope.launch { checkGmailNew() }
        return START_STICKY
    }

    override fun onDestroy() {
        sources.forEach { it.cancel() }
        sources.clear()
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startListening() {
        reconnectPending = false
        sources.forEach { it.cancel() }
        sources.clear()
        val mailboxes = MailboxStore(this).loadMailboxes()
        val aliases = GmailAliasStore(this).loadAliases()
        if (mailboxes.isEmpty() && aliases.isEmpty()) {
            stopSelf()
            return
        }
        val factory = EventSources.createFactory(client)
        for (mailbox in mailboxes) {
            val request =
                Request.Builder()
                    .url("https://mercure.mail.tm/.well-known/mercure?topic=/accounts/${mailbox.id}")
                    .header("Authorization", "Bearer ${mailbox.token}")
                    .build()
            sources.add(factory.newEventSource(request, MailboxListener(mailbox)))
        }
    }

    private fun startGmailCheck() {
        handler.removeCallbacks(gmailCheckRunnable)
        handler.postDelayed(gmailCheckRunnable, GMAIL_CHECK_INTERVAL_MS)
    }

    // Gmail has no live stream like mail.tm, so the app checks it every
    // 30 seconds while running in the background. The check only asks
    // for mail arrived since the last check, so it stays light.
    private suspend fun checkGmailNew() {
        val account = GmailAuth.lastSignedInAccount(this) ?: return
        val aliases = GmailAliasStore(this).loadAliases()
        if (aliases.isEmpty()) return
        val settings = SettingsStore(this)
        val nowSeconds = System.currentTimeMillis() / 1000
        val lastCheck = settings.lastGmailCheck
        if (lastCheck == 0L) {
            settings.lastGmailCheck = nowSeconds
            return
        }
        try {
            for (alias in aliases) {
                val mailbox = alias.toMailbox()
                val fresh = gmailRepo.fetchNewSince(account, alias, lastCheck)
                val notified = settings.notifiedIds(mailbox.id).toMutableSet()
                val foreground = isAppInForeground()
                for (message in fresh) {
                    if (message.id !in notified && !message.seen && !foreground) {
                        NotificationHelper.notifyMessage(this, mailbox, message)
                    }
                }
                notified.addAll(fresh.map { it.id })
                settings.setNotifiedIds(mailbox.id, notified)
            }
            settings.lastGmailCheck = nowSeconds
        } catch (e: Exception) {
            // Next check will retry; auth problems resolve on next app open.
        }
    }

    private fun scheduleReconnect() {
        if (reconnectPending) return
        reconnectPending = true
        handler.postDelayed({ startListening() }, RECONNECT_DELAY_MS)
    }

    private inner class MailboxListener(
        private val mailbox: Mailbox,
    ) : EventSourceListener() {
        override fun onEvent(
            eventSource: EventSource,
            id: String?,
            type: String?,
            data: String,
        ) {
            scope.launch { checkNewMessages(mailbox) }
        }

        override fun onClosed(eventSource: EventSource) {
            scheduleReconnect()
        }

        override fun onFailure(
            eventSource: EventSource,
            t: Throwable?,
            response: Response?,
        ) {
            if (response?.code == 401) {
                scope.launch {
                    try {
                        val store = MailboxStore(this@MailListenerService)
                        val fresh = repo.relogin(mailbox)
                        val all =
                            store.loadMailboxes().map {
                                if (it.id == mailbox.id) fresh else it
                            }
                        store.saveMailboxes(all)
                    } catch (e: Exception) {
                        // Keep the old token; the next reconnect will retry.
                    }
                    scheduleReconnect()
                }
            } else {
                scheduleReconnect()
            }
        }
    }

    private suspend fun checkNewMessages(mailbox: Mailbox) {
        val settings = SettingsStore(this)
        try {
            val messages = fetchWithRelogin(mailbox)
            val notified = settings.notifiedIds(mailbox.id).toMutableSet()
            val fresh = messages.filter { it.id !in notified && !it.seen }
            if (!isAppInForeground()) {
                for (message in fresh) {
                    NotificationHelper.notifyMessage(this, mailbox, message)
                }
            }
            notified.addAll(messages.map { it.id })
            settings.setNotifiedIds(mailbox.id, notified)
        } catch (e: Exception) {
            // Next event will retry.
        }
    }

    private suspend fun fetchWithRelogin(mailbox: Mailbox): List<com.tombad.tempmail.data.MailMessage> {
        return try {
            repo.fetchMessages(mailbox)
        } catch (e: HttpException) {
            if (e.code() == 401) {
                val store = MailboxStore(this)
                val fresh = repo.relogin(mailbox)
                val all =
                    store.loadMailboxes().map {
                        if (it.id == mailbox.id) fresh else it
                    }
                store.saveMailboxes(all)
                repo.fetchMessages(fresh)
            } else {
                throw e
            }
        }
    }

    companion object {
        private const val RECONNECT_DELAY_MS = 5_000L
        private const val GMAIL_CHECK_INTERVAL_MS = 30_000L

        fun start(context: Context) {
            val intent = Intent(context, MailListenerService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MailListenerService::class.java))
        }
    }
}
