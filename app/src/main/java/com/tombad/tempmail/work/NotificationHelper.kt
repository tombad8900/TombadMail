package com.tombad.tempmail.work

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tombad.tempmail.MainActivity
import com.tombad.tempmail.data.MailMessage
import com.tombad.tempmail.data.Mailbox
import com.tombad.tempmail.data.OtpExtractor

object NotificationHelper {
    const val CHANNEL_ID = "mail_channel"
    const val LISTENER_CHANNEL_ID = "mail_listener"
    const val LISTENER_NOTIFICATION_ID = 1001

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                "رسائل جديدة",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    fun ensureListenerChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel =
            NotificationChannel(
                LISTENER_CHANNEL_ID,
                "مراقبة البريد",
                NotificationManager.IMPORTANCE_LOW,
            )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    fun buildListenerNotification(context: Context): Notification {
        ensureListenerChannel(context)
        return NotificationCompat.Builder(context, LISTENER_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("بريد مؤقت")
            .setContentText("بستنى رسايل جديدة")
            .setOngoing(true)
            .build()
    }

    fun notifyMessage(
        context: Context,
        mailbox: Mailbox,
        message: MailMessage,
    ) {
        ensureChannel(context)
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra("mailbox_id", mailbox.id)
                putExtra("message_id", message.id)
            }
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                message.id.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val sender = message.from.name?.takeIf { it.isNotBlank() } ?: message.from.address
        val code = OtpExtractor.extractCode(message.subject, message.intro)
        val builder =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(sender)
                .setContentText(
                    if (code != null) "كود التحقق: $code" else message.subject.ifBlank { "(بدون عنوان)" },
                )
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
        if (code != null) {
            val copyIntent =
                Intent(context, CopyCodeReceiver::class.java).apply {
                    putExtra("code", code)
                }
            val copyPendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    code.hashCode(),
                    copyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            builder.addAction(android.R.drawable.ic_menu_edit, "نسخ الكود", copyPendingIntent)
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(message.id.hashCode(), builder.build())
    }
}
