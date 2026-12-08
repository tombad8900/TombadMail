package com.tombad.tempmail.data

import android.content.Context
import android.os.Build
import android.text.Html
import android.util.Base64
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class GmailRepository(
    private val context: Context,
    private val api: GmailApi = GmailClient.api,
) {
    private suspend fun <T> withTokenRetry(
        account: GoogleSignInAccount,
        block: suspend (String) -> T,
    ): T {
        var auth = "Bearer ${GmailAuth.accessToken(context, account)}"
        return try {
            block(auth)
        } catch (e: HttpException) {
            if (e.code() == 401) {
                GmailAuth.invalidateToken(context, auth.removePrefix("Bearer "))
                auth = "Bearer ${GmailAuth.accessToken(context, account)}"
                block(auth)
            } else {
                throw e
            }
        }
    }

    suspend fun fetchAliasMessages(
        account: GoogleSignInAccount,
        alias: GmailAlias,
    ): List<MailMessage> {
        return withTokenRetry(account) { auth ->
            val list = api.listMessages(auth, "to:${alias.address}", 20)
            list.messages.orEmpty().mapNotNull { ref ->
                try {
                    api.getMessage(auth, ref.id, "metadata", listOf("From", "Subject", "Date"))
                        .toMailMessage(alias)
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    suspend fun fetchNewSince(
        account: GoogleSignInAccount,
        alias: GmailAlias,
        afterEpochSeconds: Long,
    ): List<MailMessage> {
        return withTokenRetry(account) { auth ->
            val list =
                api.listMessages(auth, "to:${alias.address} after:$afterEpochSeconds", 20)
            list.messages.orEmpty().mapNotNull { ref ->
                try {
                    api.getMessage(auth, ref.id, "metadata", listOf("From", "Subject", "Date"))
                        .toMailMessage(alias)
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    suspend fun fetchMessageDetail(
        account: GoogleSignInAccount,
        alias: GmailAlias,
        id: String,
    ): MessageDetail {
        return withTokenRetry(account) { auth ->
            api.getMessage(auth, id, "full").toMessageDetail(alias)
        }
    }

    suspend fun createArchiveFilter(
        account: GoogleSignInAccount,
        alias: GmailAlias,
    ) {
        try {
            withTokenRetry(account) { auth ->
                api.createFilter(
                    auth,
                    GmailFilterRequest(
                        GmailFilterCriteria(alias.address),
                        GmailFilterAction(listOf("INBOX")),
                    ),
                )
            }
        } catch (e: Exception) {
            // Best effort: the filter only hides alias mail from the Gmail inbox.
        }
    }
}

private fun GmailMessage.header(name: String): String? = payload?.headers?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value

private fun GmailMessage.isoCreatedAt(): String {
    val dateHeader = header("Date")
    if (dateHeader != null) {
        for (pattern in listOf("EEE, d MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss Z")) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.US).parse(dateHeader)
                if (parsed != null) return formatUtcIso(parsed)
            } catch (e: Exception) {
                // Try the next pattern.
            }
        }
    }
    val epoch = internalDate?.toLongOrNull()
    if (epoch != null) return formatUtcIso(Date(epoch))
    return formatUtcIso(Date())
}

private fun formatUtcIso(date: Date): String {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    format.timeZone = TimeZone.getTimeZone("UTC")
    return format.format(date)
}

private fun parseFrom(raw: String?): Address {
    if (raw.isNullOrBlank()) return Address("", null)
    val lt = raw.indexOf('<')
    val gt = raw.indexOf('>')
    if (lt >= 0 && gt > lt) {
        val name = raw.substring(0, lt).trim().trim('"').ifBlank { null }
        return Address(raw.substring(lt + 1, gt).trim(), name)
    }
    return Address(raw.trim(), null)
}

private fun findPart(
    payload: GmailPayload?,
    mime: String,
): GmailPayload? {
    if (payload == null) return null
    if (payload.mimeType == mime) return payload
    return payload.parts?.firstNotNullOfOrNull { findPart(it, mime) }
}

private fun decodeBase64Url(data: String): String? {
    return try {
        val padded = data.padEnd(((data.length + 3) / 4) * 4, '=')
        String(Base64.decode(padded, Base64.URL_SAFE), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }
}

private fun stripHtml(html: String): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString()
    } else {
        @Suppress("DEPRECATION")
        Html.fromHtml(html).toString()
    }
}

private fun GmailMessage.bodyText(): String? {
    val plain = findPart(payload, "text/plain")?.body?.data?.let { decodeBase64Url(it) }
    if (!plain.isNullOrBlank()) return plain.trim()
    val html = findPart(payload, "text/html")?.body?.data?.let { decodeBase64Url(it) }
    if (!html.isNullOrBlank()) return stripHtml(html).trim()
    return null
}

private fun GmailMessage.toMailMessage(alias: GmailAlias): MailMessage {
    val seen = labelIds?.contains("UNREAD") != true
    val createdAt = isoCreatedAt()
    return MailMessage(
        id = id,
        accountId = alias.address,
        msgid = id,
        from = parseFrom(header("From")),
        to = listOf(Address(alias.address, null)),
        subject = header("Subject") ?: "",
        intro = snippet ?: "",
        seen = seen,
        isDeleted = false,
        hasAttachments = false,
        size = 0,
        downloadUrl = null,
        createdAt = createdAt,
        updatedAt = createdAt,
    )
}

private fun GmailMessage.toMessageDetail(alias: GmailAlias): MessageDetail {
    val text = bodyText()
    val htmlPart = findPart(payload, "text/html")?.body?.data?.let { decodeBase64Url(it) }
    val createdAt = isoCreatedAt()
    return MessageDetail(
        id = id,
        accountId = alias.address,
        msgid = id,
        from = parseFrom(header("From")),
        to = listOf(Address(alias.address, null)),
        subject = header("Subject") ?: "",
        intro = snippet,
        seen = labelIds?.contains("UNREAD") != true,
        hasAttachments = false,
        size = 0,
        downloadUrl = null,
        createdAt = createdAt,
        text = text,
        html = htmlPart?.let { listOf(it) },
        cc = emptyList(),
        bcc = emptyList(),
    )
}
