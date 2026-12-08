package com.tombad.tempmail.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tombad.tempmail.data.isGmail
import com.tombad.tempmail.service.TempMailAutofillService
import com.tombad.tempmail.ui.theme.AccentTeal
import com.tombad.tempmail.ui.theme.Background
import com.tombad.tempmail.ui.theme.DangerRed
import com.tombad.tempmail.ui.theme.Surface
import com.tombad.tempmail.ui.theme.TextMuted
import com.tombad.tempmail.ui.theme.TextPrimary
import com.tombad.tempmail.ui.theme.TextSecondary
import com.tombad.tempmail.work.NotificationHelper

@Composable
fun SettingsScreen(viewModel: MailViewModel) {
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Background)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
    ) {
        TextButton(onClick = { viewModel.closeSettings() }) {
            Text("رجوع", color = AccentTeal)
        }
        Text(
            text = "الإعدادات",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(16.dp))

        SettingsSection(title = "الإشعارات") {
            val granted = NotificationHelper.hasNotificationPermission(context)
            Text(
                text =
                    if (granted) {
                        "الإشعارات مفعّلة من إعدادات الهاتف — هيوصلك إشعار مع كل رسالة جديدة."
                    } else {
                        "الإشعارات متوقفة — فعّلها من إعدادات الهاتف."
                    },
                color = TextSecondary,
                fontSize = 14.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { openAppNotificationSettings(context) }) {
                Text("إعدادات الإشعارات في الهاتف", color = AccentTeal)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { openBatterySettings(context) }) {
                Text("السماح بالعمل في الخلفية (البطارية)", color = AccentTeal)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "لو التليفون بيقفل التطبيق في الخلفية، اختار 'بلا قيود' للبريد المؤقت من إعدادات البطارية.",
                color = TextMuted,
                fontSize = 13.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text =
                    "ملحوظة: التطبيق لازم يفضل شغال في الخلفية عشان يوصلك الإشعار — " +
                        "هتلاقي إشعار صغير ثابت إنه بستنى الرسايل، ده إجباري من أندرويد.",
                color = TextMuted,
                fontSize = 13.sp,
            )
        }

        SettingsSection(title = "التعبئة التلقائية في المتصفح") {
            Text(
                text =
                    if (viewModel.autofillEnabled) {
                        "مفعّلة — لما تدوس على خانة إيميل في أي متصفح، بريدك المؤقت الحالي هيطلعلك، دوسة واحدة ويتعبى."
                    } else {
                        "لما تفعّلها، دوسة واحدة على خانة الإيميل في أي متصفح تعبّي بريدك المؤقت الحالي — من غير ما ترجع للتطبيق وتنسخ."
                    },
                color = TextSecondary,
                fontSize = 14.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { openAutofillSettings(context) }) {
                Text(
                    text =
                        if (viewModel.autofillEnabled) {
                            "تغيير خدمة التعبئة"
                        } else {
                            "تفعيل التعبئة التلقائية"
                        },
                    color = AccentTeal,
                )
            }
        }

        SettingsSection(title = "البريد الموثوق (Gmail)") {
            if (viewModel.gmailSignedIn) {
                Text(
                    text = "مربوط: ${viewModel.gmailAccountEmail ?: ""}",
                    color = TextPrimary,
                    fontSize = 15.sp,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text =
                        "التطبيق بيقرا بس — ميقدرش يمسح أو يبعت أي حاجة. " +
                            "رسايل الألقاب بتتأرشف تلقائياً ومتظهرش في وارد الجيميل، " +
                            "وبريدك العادي مبيظهرش في التطبيق.",
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.signOutGmail() }) {
                    Text("تسجيل الخروج", color = DangerRed)
                }
            } else {
                Text(
                    text = "اربط جيميلك عشان تعمل بريد موثوق بيتقبل في كل المواقع — بصلاحية قراءة بس ومن غير باسورد.",
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.requestGmailSignIn() }) {
                    Text("تسجيل دخول بجيميل", color = AccentTeal)
                }
            }
        }

        SettingsSection(title = "إدارة البريد") {
            if (viewModel.allMailboxes.isEmpty()) {
                Text("لا يوجد بريد بعد", color = TextMuted, fontSize = 14.sp)
            } else {
                viewModel.allMailboxes.forEach { mailbox ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mailbox.address,
                                color = TextPrimary,
                                fontSize = 15.sp,
                            )
                            if (mailbox.id == viewModel.activeMailbox?.id) {
                                Text("نشط", color = AccentTeal, fontSize = 12.sp)
                            } else if (mailbox.isGmail) {
                                Text("موثوق", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                        if (mailbox.id != viewModel.activeMailbox?.id) {
                            TextButton(onClick = { viewModel.switchMailbox(mailbox) }) {
                                Text("تبديل", color = AccentTeal)
                            }
                        }
                        TextButton(onClick = { viewModel.askDeleteMailbox(mailbox) }) {
                            Text("حذف", color = DangerRed)
                        }
                    }
                }
            }
        }

        SettingsSection(title = "مدة الحذف التلقائي") {
            Text(
                text = "البريد مش هيتحذف إلا لو حددت مدة بنفسك:",
                color = TextSecondary,
                fontSize = 14.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0 to "بدون مدة", 1 to "يوم", 7 to "7 أيام", 30 to "30 يوم").forEach { (days, label) ->
                    OutlinedButton(
                        onClick = { viewModel.updateExpiryDays(days) },
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                containerColor =
                                    if (viewModel.expiryDays == days) {
                                        AccentTeal
                                    } else {
                                        Surface
                                    },
                                contentColor =
                                    if (viewModel.expiryDays == days) {
                                        Background
                                    } else {
                                        TextPrimary
                                    },
                            ),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text(label)
                    }
                }
            }
        }

        if (viewModel.activeMailbox?.isGmail != true) {
            SettingsSection(title = "حذف كل الرسايل") {
                OutlinedButton(
                    onClick = { viewModel.askDeleteAllMessages() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("مسح صندوق الوارد")
                }
            }
        }

        SettingsSection(title = "عن التطبيق") {
            Text("بريد مؤقت — الإصدار 1.4", color = TextSecondary, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text =
                    "الخدمة: mail.tm — الرسايل بتتمسح من عندهم بعد 7 أيام. " +
                        "البريد الموثوق: Gmail — رسايله بتفضل في الجيميل تحت الأرشيف.",
                color = TextMuted,
                fontSize = 13.sp,
            )
        }
    }
    DeleteMailboxDialog(viewModel)
    if (viewModel.showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { viewModel.cancelDeleteAllMessages() },
            title = { Text("مسح صندوق الوارد؟", color = TextPrimary) },
            text = {
                Text(
                    text = "هيتمسح كل رسايل ${viewModel.activeMailbox?.address} نهائياً.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmDeleteAllMessages() }) {
                    Text("مسح", color = DangerRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelDeleteAllMessages() }) {
                    Text("إلغاء", color = TextSecondary)
                }
            },
            containerColor = Surface,
        )
    }
}

private fun openAutofillSettings(context: Context) {
    val service = ComponentName(context, TempMailAutofillService::class.java)
    // MIUI does not implement the one-tap request dialog, so it can be
    // missing entirely — never crash on it, fall back step by step.
    val request =
        Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
            // Settings.EXTRA_AUTOFILL_SERVICE is a hidden API, so pass its
            // key as a raw string; the Settings app reads the same key.
            putExtra("autofill_service", service)
        }
    if (tryStart(context, request)) return
    // Raw autofill settings action: handled on some ROMs, absent on others.
    if (tryStart(context, Intent("android.settings.AUTOFILL_SETTINGS"))) return
    tryStart(context, Intent(Settings.ACTION_SETTINGS))
    Toast.makeText(
        context,
        "من الإعدادات ← إعدادات إضافية ← اللغات والإدخال ← خدمة التعبئة التلقائية ← اختار بريد مؤقت",
        Toast.LENGTH_LONG,
    ).show()
}

private fun tryStart(
    context: Context,
    intent: Intent,
): Boolean {
    return try {
        if (intent.resolveActivity(context.packageManager) == null) return false
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    context.startActivity(intent)
}

private fun openBatterySettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    context.startActivity(intent)
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Text(
        text = title,
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
}
