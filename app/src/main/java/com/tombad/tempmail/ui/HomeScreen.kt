package com.tombad.tempmail.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.text.Html
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tombad.tempmail.data.Mailbox
import com.tombad.tempmail.data.MessageDetail
import com.tombad.tempmail.data.OtpExtractor
import com.tombad.tempmail.data.isGmail
import com.tombad.tempmail.data.toMailbox
import com.tombad.tempmail.ui.theme.AccentTeal
import com.tombad.tempmail.ui.theme.Background
import com.tombad.tempmail.ui.theme.DangerRed
import com.tombad.tempmail.ui.theme.Surface
import com.tombad.tempmail.ui.theme.SurfaceElevated
import com.tombad.tempmail.ui.theme.TextMuted
import com.tombad.tempmail.ui.theme.TextPrimary
import com.tombad.tempmail.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(viewModel: MailViewModel) {
    val context = LocalContext.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val selected = viewModel.selectedMessage
        if (selected != null) {
            MessageDetailScreen(
                message = selected,
                onBack = { viewModel.closeMessage() },
            )
            return@CompositionLocalProvider
        }
        if (viewModel.showSettings) {
            SettingsScreen(viewModel)
            return@CompositionLocalProvider
        }
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Background)
                    .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "بريد مؤقت",
                    color = TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = { viewModel.refresh() }) {
                    Text("تحديث", color = AccentTeal)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (viewModel.allMailboxes.size > 1) {
                MailboxSwitcher(viewModel)
                Spacer(modifier = Modifier.height(12.dp))
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("بريدك الحالي", color = TextSecondary, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = viewModel.activeMailbox?.address ?: "لا يوجد بريد بعد",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    viewModel.activeMailbox?.expiresAt?.let { expiresAt ->
                        selfDestructText(expiresAt)?.let { label ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(label, color = TextMuted, fontSize = 13.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { viewModel.copyAddress(context) },
                            enabled = viewModel.activeMailbox != null,
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = AccentTeal,
                                    contentColor = Background,
                                ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) { Text("نسخ") }
                        OutlinedButton(
                            onClick = { viewModel.askDeleteMailbox(viewModel.activeMailbox) },
                            enabled = viewModel.activeMailbox != null,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) { Text("حذف") }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = viewModel.nameInput,
                    onValueChange = { viewModel.onNameInputChange(it) },
                    placeholder = {
                        Text(
                            text =
                                when (viewModel.createKind) {
                                    CreateKind.MAILTM -> "اختر اسم الإيميل"
                                    CreateKind.GMAIL_PLUS -> "اسم اللقب (مثلاً: فيسبوك)"
                                    CreateKind.GMAIL_DOTS -> "بيتولد من النقط تلقائياً"
                                },
                            color = TextMuted,
                        )
                    },
                    enabled = viewModel.createKind != CreateKind.GMAIL_DOTS,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
                Button(
                    onClick = { viewModel.createMailbox(random = false) },
                    enabled = !viewModel.isLoading,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = AccentTeal,
                            contentColor = Background,
                        ),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("إنشاء") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("نوع البريد:", color = TextSecondary, fontSize = 14.sp)
                TextButton(onClick = { viewModel.openDomainPicker() }) {
                    Text(viewModel.createTargetLabel, color = AccentTeal)
                }
            }
            if (viewModel.createKind != CreateKind.MAILTM && !viewModel.gmailSignedIn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "البريد الموثوق محتاج تسجيل دخول بجيميل",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                    TextButton(onClick = { viewModel.requestGmailSignIn() }) {
                        Text("تسجيل دخول", color = AccentTeal)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("يمسح نفسه بعد:", color = TextSecondary, fontSize = 14.sp)
                Row(
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        null to "أبداً",
                        1 to "ساعة",
                        6 to "6 ساعات",
                        24 to "يوم",
                    ).forEach { (hours, label) ->
                        OutlinedButton(
                            onClick = { viewModel.selectSelfDestruct(hours) },
                            colors =
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor =
                                        if (viewModel.selfDestructHours == hours) {
                                            AccentTeal
                                        } else {
                                            Surface
                                        },
                                    contentColor =
                                        if (viewModel.selfDestructHours == hours) {
                                            Background
                                        } else {
                                            TextPrimary
                                        },
                                ),
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            Text(label, fontSize = 13.sp)
                        }
                    }
                }
            }
            TextButton(onClick = { viewModel.createMailbox(random = true) }) {
                Text("عشوائي", color = AccentTeal)
            }
            viewModel.error?.let {
                Text(
                    text = it,
                    color = DangerRed,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "صندوق الوارد",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
            ) {
                when {
                    viewModel.allMailboxes.isEmpty() -> {
                        Text(
                            text = "أنشئ بريد أولاً عشان تستقبل رسايل",
                            color = TextMuted,
                            fontSize = 15.sp,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    viewModel.isLoading && viewModel.visibleMessages.isEmpty() -> {
                        CircularProgressIndicator(
                            color = AccentTeal,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    viewModel.visibleMessages.isEmpty() -> {
                        Text(
                            text = "لا توجد رسائل بعد",
                            color = TextMuted,
                            fontSize = 15.sp,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(viewModel.visibleMessages, key = { it.message.id }) { item ->
                                MessageRow(
                                    item = item,
                                    showMailbox = viewModel.inboxFilter == null,
                                    onClick = { viewModel.openMessage(item) },
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                Text("الرئيسية", color = AccentTeal, fontWeight = FontWeight.Bold)
                Text(
                    text = "الإعدادات",
                    color = TextMuted,
                    modifier = Modifier.clickable { viewModel.openSettings() },
                )
            }
        }
        DeleteMailboxDialog(viewModel)
        if (viewModel.showDomainPicker) {
            AlertDialog(
                onDismissRequest = { viewModel.closeDomainPicker() },
                title = { Text("اختر نوع البريد", color = TextPrimary) },
                text = {
                    Column {
                        Text("بريد موثوق (Gmail) — يقبله كل المواقع", color = TextSecondary, fontSize = 14.sp)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.selectCreateKind(CreateKind.GMAIL_DOTS) }
                                    .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("طبيعي — نقط", color = TextPrimary, fontSize = 16.sp)
                            if (viewModel.createKind == CreateKind.GMAIL_DOTS) {
                                Text("✓", color = AccentTeal, fontSize = 16.sp)
                            }
                        }
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.selectCreateKind(CreateKind.GMAIL_PLUS) }
                                    .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("مسمّى — +اسم", color = TextPrimary, fontSize = 16.sp)
                            if (viewModel.createKind == CreateKind.GMAIL_PLUS) {
                                Text("✓", color = AccentTeal, fontSize = 16.sp)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("بريد مؤقت (mail.tm)", color = TextSecondary, fontSize = 14.sp)
                        if (viewModel.domains.isEmpty()) {
                            Text("جاري تحميل الدومينات...", color = TextSecondary)
                        } else {
                            viewModel.domains.forEach { domain ->
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.selectDomain(domain.domain) }
                                            .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("@${domain.domain}", color = TextPrimary, fontSize = 16.sp)
                                    if (domain.domain == viewModel.selectedDomain &&
                                        viewModel.createKind == CreateKind.MAILTM
                                    ) {
                                        Text("✓", color = AccentTeal, fontSize = 16.sp)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { viewModel.closeDomainPicker() }) {
                        Text("إلغاء", color = TextSecondary)
                    }
                },
                containerColor = Surface,
            )
        }
    }
}

@Composable
fun DeleteMailboxDialog(viewModel: MailViewModel) {
    val mailbox = viewModel.mailboxToDelete ?: return
    AlertDialog(
        onDismissRequest = { viewModel.cancelDeleteMailbox() },
        title = { Text("حذف البريد؟", color = TextPrimary) },
        text = {
            Text(
                text =
                    if (mailbox.isGmail) {
                        "هيتشال البريد ${mailbox.address} من التطبيق بس، ورسايله هتفضل محفوظة في الجيميل."
                    } else {
                        "هيتمسح البريد ${mailbox.address} نهائياً مع كل رسايله."
                    },
                color = TextSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = { viewModel.confirmDeleteMailbox() }) {
                Text("حذف", color = DangerRed)
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.cancelDeleteMailbox() }) {
                Text("إلغاء", color = TextSecondary)
            }
        },
        containerColor = SurfaceElevated,
    )
}

@Composable
private fun MailboxSwitcher(viewModel: MailViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val showingAll = viewModel.inboxFilter == null
    val active = viewModel.activeMailbox
    val buttonLabel =
        if (showingAll) {
            "كل البريد"
        } else {
            active?.address ?: "اختر بريد"
        }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
        ) {
            Text(
                text = buttonLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("▾", color = AccentTeal, fontSize = 16.sp)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(),
        ) {
            DropdownMenuItem(
                text = { Text("كل البريد", color = TextPrimary, fontSize = 15.sp) },
                onClick = {
                    viewModel.showAllMailboxes()
                    expanded = false
                },
                trailingIcon =
                    if (showingAll) {
                        { Text("✓", color = AccentTeal, fontWeight = FontWeight.Bold) }
                    } else {
                        null
                    },
            )
            val dotsAliases = viewModel.gmailAliases.filter { it.kind == "dots" }
            val plusAliases = viewModel.gmailAliases.filter { it.kind == "plus" }
            if (dotsAliases.isNotEmpty() || plusAliases.isNotEmpty()) {
                MenuHeader("بريد موثوق (Gmail)")
                if (dotsAliases.isNotEmpty()) {
                    MenuHeader("منقّط", small = true)
                    dotsAliases.forEach { alias ->
                        val mailbox = alias.toMailbox()
                        MailboxMenuItem(
                            mailbox = mailbox,
                            checked = !showingAll && active?.id == mailbox.id,
                            onClick = {
                                viewModel.switchMailbox(mailbox)
                                expanded = false
                            },
                        )
                    }
                }
                if (plusAliases.isNotEmpty()) {
                    MenuHeader("مسمّى", small = true)
                    plusAliases.forEach { alias ->
                        val mailbox = alias.toMailbox()
                        MailboxMenuItem(
                            mailbox = mailbox,
                            checked = !showingAll && active?.id == mailbox.id,
                            onClick = {
                                viewModel.switchMailbox(mailbox)
                                expanded = false
                            },
                        )
                    }
                }
            }
            if (viewModel.mailboxes.isNotEmpty()) {
                MenuHeader("بريد مؤقت (mail.tm)")
                viewModel.mailboxes.forEach { mailbox ->
                    MailboxMenuItem(
                        mailbox = mailbox,
                        checked = !showingAll && active?.id == mailbox.id,
                        onClick = {
                            viewModel.switchMailbox(mailbox)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.MenuHeader(
    text: String,
    small: Boolean = false,
) {
    Text(
        text = text,
        color = if (small) TextSecondary else AccentTeal,
        fontSize = if (small) 12.sp else 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun MailboxMenuItem(
    mailbox: Mailbox,
    checked: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = mailbox.address,
                color = TextPrimary,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = onClick,
        trailingIcon =
            if (checked) {
                { Text("✓", color = AccentTeal, fontWeight = FontWeight.Bold) }
            } else {
                null
            },
    )
}

@Composable
private fun MessageRow(
    item: InboxItem,
    showMailbox: Boolean,
    onClick: () -> Unit,
) {
    val message = item.message
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = if (message.seen) Surface else SurfaceElevated,
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(AccentTeal),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = message.from.address.firstOrNull()?.uppercase() ?: "?",
                    color = Background,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = message.from.name?.takeIf { it.isNotBlank() } ?: message.from.address,
                    color = TextPrimary,
                    fontWeight = if (message.seen) FontWeight.Normal else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = message.subject.ifBlank { "(بدون عنوان)" },
                    color = TextSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showMailbox) {
                    Text(
                        text = "إلى: ${item.mailbox.address}",
                        color = TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = formatMessageTime(message.createdAt),
                color = TextMuted,
                fontSize = 12.sp,
            )
            if (!message.seen) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier =
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AccentTeal),
                )
            }
        }
    }
}

@Composable
private fun MessageDetailScreen(
    message: MessageDetail,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val bodyText = messageBodyText(message)
    val code = OtpExtractor.extractCode(message.subject, bodyText)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Background)
                .padding(16.dp),
    ) {
        TextButton(onClick = onBack) {
            Text("رجوع", color = AccentTeal)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message.subject.ifBlank { "(بدون عنوان)" },
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "من: ${message.from.address}",
            color = TextSecondary,
            fontSize = 14.sp,
        )
        Text(
            text = formatMessageTime(message.createdAt),
            color = TextMuted,
            fontSize = 13.sp,
        )
        if (code != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("كود التحقق", color = TextSecondary, fontSize = 14.sp)
                        Text(
                            text = code,
                            color = TextPrimary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Button(
                        onClick = {
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("code", code))
                            Toast.makeText(context, "تم نسخ الكود", Toast.LENGTH_SHORT).show()
                        },
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = AccentTeal,
                                contentColor = Background,
                            ),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("نسخ الكود") }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        SelectionContainer {
            val annotatedBody = linkifiedBody(bodyText)
            val uriHandler = LocalUriHandler.current
            ClickableText(
                text = annotatedBody,
                style = TextStyle(color = TextPrimary, fontSize = 15.sp),
                onClick = { offset ->
                    annotatedBody.getStringAnnotations("URL", offset, offset)
                        .firstOrNull()?.let { uriHandler.openUri(it.item) }
                },
            )
        }
    }
}

private fun selfDestructText(expiresAt: Long): String? {
    val remaining = expiresAt - System.currentTimeMillis()
    if (remaining <= 0) return null
    val minutes = remaining / 60_000
    return when {
        minutes < 60 -> "هيمسح نفسه بعد $minutes دقيقة"
        minutes < 60 * 24 -> "هيمسح نفسه بعد ${minutes / 60} ساعات"
        else -> "هيمسح نفسه بعد ${minutes / (60 * 24)} يوم"
    }
}

private val urlRegex = Regex("(https?://[^\\s<>\"]+|www\\.[^\\s<>\"]+)")
private val trailingUrlPunctuation = setOf('.', ',', ';', ':', '!', '?', ')', ']', '>', '"', '\'')

// Turns raw URLs in the message body into tappable links that open in the
// browser (a separate tab), so activation links work straight from the app.
// (Compose 1.7 has no LinkAnnotation click handling in Text, so this uses
// ClickableText with string annotations.)
private fun linkifiedBody(text: String): AnnotatedString {
    val builder = AnnotatedString.Builder(text)
    for (match in urlRegex.findAll(text)) {
        var url = match.value
        while (url.isNotEmpty() && url.last() in trailingUrlPunctuation) {
            url = url.dropLast(1)
        }
        if (url.isBlank()) continue
        val start = match.range.first
        val end = start + url.length
        val target = if (url.startsWith("www.")) "https://$url" else url
        builder.addStyle(
            SpanStyle(color = AccentTeal, textDecoration = TextDecoration.Underline),
            start,
            end,
        )
        builder.addStringAnnotation("URL", target, start, end)
    }
    return builder.toAnnotatedString()
}

private fun messageBodyText(detail: MessageDetail): String {
    detail.text?.takeIf { it.isNotBlank() }?.let { return it.trim() }
    val html = detail.html?.joinToString("\n").orEmpty()
    if (html.isBlank()) return "لا يوجد محتوى"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString().trim()
    } else {
        @Suppress("DEPRECATION")
        Html.fromHtml(html).toString().trim()
    }
}

private fun formatMessageTime(iso: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())
        val date: Date = parser.parse(iso) ?: return iso
        val dayFormat = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val sameDay = dayFormat.format(date) == dayFormat.format(Date())
        if (sameDay) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
        } else {
            SimpleDateFormat("dd/MM", Locale.getDefault()).format(date)
        }
    } catch (e: Exception) {
        iso
    }
}
